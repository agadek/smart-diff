package io.github.agadek.smartdiff.ui.merge

import com.intellij.diff.comparison.ComparisonManager
import com.intellij.diff.comparison.ComparisonPolicy
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.progress.DumbProgressIndicator
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectLocator
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vcs.ProjectLevelVcsManager
import com.intellij.openapi.vcs.merge.MergeData
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.ScreenUtil
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.treeStructure.treetable.TreeTable
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.containers.ContainerUtil
import com.intellij.util.ui.JBUI
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.registry.EngineLanguage
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import io.github.agadek.smartdiff.merge.MergeComparison
import io.github.agadek.smartdiff.merge.MergeTexts
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.AWTEventListener
import java.awt.event.WindowEvent
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.plaf.basic.BasicTreeUI
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreeCellRenderer

/**
 * The conflict summaries on the file rows of the platform's Conflicts dialog (merge/10-conflicts-dialog-summaries). The
 * platform has no extension point for that dialog, so the summaries attach to its file tree, found by its class name,
 * when its window opens; everything runs under [ApiGuard], and a dialog whose tree is not found shows as usual (R9).
 * An application service, so unloading the plugin removes the listener, stops the executor and gives open dialogs their
 * own renderer back, as [io.github.agadek.smartdiff.ui.changes.ReviewTreeWatcher] does.
 */
@Service(Service.Level.APP)
internal class ConflictSummaries : Disposable {

    private val installed = AtomicBoolean(false)

    /** Each file's summary once computed; an empty string means none (R7). */
    private val summaries = ConcurrentHashMap<VirtualFile, String>()

    /** The files queued or being summarized. */
    private val queued: MutableSet<VirtualFile> = ConcurrentHashMap.newKeySet()

    /** The trees whose renderer is wrapped, with their own renderer, to give back on dispose. */
    private val wrapped = ContainerUtil.createWeakMap<JTree, TreeCellRenderer>()

    /** One file at a time (R6). */
    private val executor = AppExecutorUtil.createBoundedApplicationPoolExecutor("SMART Diff conflict summaries", 1)

    private val listener = AWTEventListener { event ->
        if (event.id == WindowEvent.WINDOW_OPENED) (event.source as? Window)?.let(::attach)
    }

    /** Starts watching for the Conflicts dialog, once per IDE session. */
    fun install() {
        if (!installed.compareAndSet(false, true)) return
        ApiGuard.run(GuardedFeature.CONFLICTS_DIALOG, {}) {
            Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK)
        }
    }

    override fun dispose() {
        Toolkit.getDefaultToolkit().removeAWTEventListener(listener)
        executor.shutdownNow()
        val trees = synchronized(wrapped) { wrapped.entries.map { it.key to it.value }.also { wrapped.clear() } }
        val restore = Runnable {
            trees.forEach { (tree, original) ->
                tree.cellRenderer = original
                tree.putClientProperty(WRAPPED, null)
                tree.putClientProperty(TABLE, null)
                tree.repaint()
            }
        }
        val application = ApplicationManager.getApplication()
        if (application.isDispatchThread) restore.run() else application.invokeLater(restore, ModalityState.any())
    }

    /** Wraps the file tree's renderer of a Conflicts dialog in [window]; anything else is left alone (R8, R9). */
    private fun attach(window: Window) {
        if (!ApiGuard.isOn(GuardedFeature.CONFLICTS_DIALOG)) return
        ApiGuard.run(GuardedFeature.CONFLICTS_DIALOG, {}) {
            val table = find(window) ?: return@run
            val tree = table.tree
            if (tree.getClientProperty(WRAPPED) == true) return@run
            tree.putClientProperty(WRAPPED, true)
            // A tree table's tree is its cell renderer, not its child, so the table can't be found from the tree later.
            tree.putClientProperty(TABLE, table)
            // A new session's dialog starts again: its files' versions may have changed since.
            summaries.clear()
            val original = tree.cellRenderer
            synchronized(wrapped) { wrapped[tree] = original }
            tree.cellRenderer = TreeCellRenderer { t, value, selected, expanded, leaf, row, focus ->
                val component = original.getTreeCellRendererComponent(t, value, selected, expanded, leaf, row, focus)
                // R9: the added text runs at paint time, so it is guarded too; the dialog's own component always returns.
                if (ApiGuard.isOn(GuardedFeature.CONFLICTS_DIALOG)) {
                    try {
                        ApiGuard.run(GuardedFeature.CONFLICTS_DIALOG, {}) { appendSummary(component, value, t) }
                    } catch (e: Exception) {
                        // Such as a RejectedExecutionException: never out of the dialog's own painting.
                        ApiGuard.turnOff(GuardedFeature.CONFLICTS_DIALOG, e)
                    }
                }
                component
            }
            tree.repaint()
            // R6: every file's summary starts now, not when its row is first painted, which can be much later.
            queueAll(tree)
        }
    }

    /** Queues the summary of every file row of [tree]. */
    private fun queueAll(tree: JTree) {
        val root = tree.model.root as? DefaultMutableTreeNode ?: return
        val nodes = root.depthFirstEnumeration()
        while (nodes.hasMoreElements()) file(nodes.nextElement())?.let { summaryFor(it, tree) }
    }

    private fun appendSummary(component: Component, value: Any?, tree: JTree) {
        val text = file(value)?.let { summaryFor(it, tree) }?.takeIf { it.isNotEmpty() } ?: return
        (component as? SimpleColoredComponent)?.append("  $text", SimpleTextAttributes.GRAYED_ATTRIBUTES)
    }

    private fun find(component: Component): TreeTable? {
        if (component is TreeTable && component.javaClass.simpleName == TREE_TABLE_CLASS) return component
        if (component is Container) component.components.forEach { child -> find(child)?.let { return it } }
        return null
    }

    private fun file(value: Any?): VirtualFile? = (value as? DefaultMutableTreeNode)?.userObject as? VirtualFile

    /** The summary if ready; otherwise queues it and repaints [tree] when it is (R6). */
    private fun summaryFor(file: VirtualFile, tree: JTree): String? {
        summaries[file]?.let { return it }
        if (queued.add(file) && !executor.isShutdown) {
            executor.execute {
                try {
                    summaries[file] = summarize(file).orEmpty()
                } finally {
                    queued.remove(file)
                }
                ApplicationManager.getApplication().invokeLater({ relayout(tree) }, ModalityState.any())
            }
        }
        return null
    }

    /**
     * Repaints [tree] with its rows measured again: the tree keeps each row's width from its first paint, before the
     * summary, and would cut the summary off at that width (R1).
     */
    private fun relayout(tree: JTree) {
        (tree.ui as? BasicTreeUI)?.let { it.leftChildIndent = it.leftChildIndent }
        tree.revalidate()
        tree.repaint()
        val table = tree.getClientProperty(TABLE) as? TreeTable
        if (table == null) {
            tree.parent?.repaint()
            return
        }
        widenWindow(table, tree)
        table.repaint()
    }

    /** Where row [row] of [tree] ends with its summary, as its renderer draws it now. */
    private fun rowWidth(tree: JTree, row: Int): Int {
        val path = tree.getPathForRow(row) ?: return 0
        val bounds = tree.getRowBounds(row) ?: return 0
        val value = path.lastPathComponent
        val component = tree.cellRenderer.getTreeCellRendererComponent(
            tree, value, false, tree.isExpanded(row), tree.model.isLeaf(value), row, false,
        )
        return bounds.x + component.preferredSize.width
    }

    /**
     * Makes the dialog wider, within its screen, so the first column, which holds the tree, fits the longest row with its
     * summary (R10). The dialog sizes its own columns on every layout and gives the first one the rest of the width, so
     * the window, not the column, is what can grow.
     */
    private fun widenWindow(table: TreeTable, tree: JTree) {
        val columns = table.columnModel
        if (columns.columnCount < 1) return
        // The tree measures its rows again only at its next layout, so each row's width comes from the renderer itself.
        val needed = (0 until tree.rowCount).maxOfOrNull { row -> rowWidth(tree, row) } ?: return
        val missing = needed + JBUI.scale(NAME_MARGIN) - columns.getColumn(0).width
        if (missing <= 0) return
        val window = SwingUtilities.getWindowAncestor(table) ?: return
        val screen = ScreenUtil.getScreenRectangle(java.awt.Point(window.x + window.width / 2, window.y + window.height / 2))
        val width = minOf(window.width + missing, screen.width)
        if (width <= window.width) return
        val x = window.x.coerceAtMost(screen.x + screen.width - width).coerceAtLeast(screen.x)
        window.setBounds(x, window.y, width, window.height)
        window.validate()
    }

    companion object {
        private const val TREE_TABLE_CLASS = "MergeConflictsTreeTable"

        /** Room after the longest row's text in the first column. */
        private const val NAME_MARGIN = 8
        private const val WRAPPED = "smartdiff.conflicts.summaries"
        private const val TABLE = "smartdiff.conflicts.table"

        fun getInstance(): ConflictSummaries = service()

        /** The summary of one file in conflict, or null when its versions cannot be read or compared (R7). */
        fun summarize(file: VirtualFile): String? = try {
            val project = ProjectLocator.getInstance().guessProjectForFile(file)
            val provider = project?.let { ProjectLevelVcsManager.getInstance(it).getVcsFor(file)?.mergeProvider }
            val data = provider?.loadRevisions(file)
            if (project == null || data == null) null else summarize(project, file, data)
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            null
        }

        private fun summarize(project: Project, file: VirtualFile, data: MergeData): String? {
            val charset = file.charset
            val base = text(data.ORIGINAL, charset)
            val left = text(data.CURRENT, charset)
            val right = text(data.LAST, charset)
            val conflicts = MergeWindowSupport.conflicts(left, base, right) ?: return null
            if (conflicts.isEmpty()) return null
            val ranges = ComparisonManager.getInstance()
                .mergeLines(left, base, right, ComparisonPolicy.DEFAULT, DumbProgressIndicator.INSTANCE).size
            val clean = (ranges - conflicts.size).coerceAtLeast(0)
            val rows = rows(project, file, base, left, right, conflicts)
            return text(conflicts.size, rows?.first, clean, rows?.second ?: 0)
        }

        /**
         * The titles of the declaration rows the conflicts mark, and how many conflicts touch no declaration; null when the file's language has
         * no engine or the comparison fails.
         */
        private fun rows(project: Project, file: VirtualFile, base: String, left: String, right: String, conflicts: List<MergeConflict>): Pair<List<String>, Int>? {
            val language = EngineLanguage.of((file.fileType as? LanguageFileType)?.language?.id, file.name) ?: return null
            val engine = EngineRegistry.getInstance(project).select(language).selected ?: return null
            val settings = SmartDiffSettings.getInstance()
            val texts = MergeTexts(base, left, right, language, file.name, settings.limits, settings.confidence, settings.useStructureViewFallback)
            val deadline = System.nanoTime() + texts.limits.timeoutMillis * 1_000_000
            val cancellation = Cancellation { if (System.nanoTime() - deadline > 0) throw ProcessCanceledException() }
            val joined = try {
                MergeComparison.compare(engine, texts, cancellation, AppExecutorUtil.getAppExecutorService())
            } catch (e: ProcessCanceledException) {
                return null
            }
            val model = MergeOutlineModel.build(
                joined, base, left, right,
                MergeSideName("left", "left"), MergeSideName("right", "right"),
                MergeOutlineLayout.GROUPED_BY_SIDE,
                conflicts = conflicts,
            )
            // The file region's row is no declaration: its conflicts are the ones counted outside (R4).
            val declarations = MergeConflictSteps.rows(model.items).filter { it.kind != MergeOutlineItem.Kind.FILE_REGION }
            return declarations.map { it.title } to MergeOutlineModel.conflictsOutsideRows(joined, conflicts)
        }

        /**
         * The summary text (R1 to R5); [rows] is null when no engine ran, and [outside] counts the conflicts that touch no
         * row (R4), named apart when others lie in declarations.
         */
        fun text(conflicts: Int, rows: List<String>?, clean: Int, outside: Int = 0): String = buildString {
            append(if (conflicts == 1) "1 conflict" else "$conflicts conflicts")
            val inside = conflicts - outside
            val where = when {
                rows.isNullOrEmpty() -> null
                rows.size == 1 -> "in ${rows.single()}"
                else -> "in ${rows.size} declarations"
            }
            when {
                rows == null -> Unit
                where == null -> append(" outside declarations")
                outside <= 0 -> append(" $where")
                else -> append(": $inside $where, $outside outside declarations")
            }
            if (clean > 0) append(" · ${if (clean == 1) "1 change merges" else "$clean changes merge"} cleanly")
        }

        private fun text(bytes: ByteArray, charset: Charset): String = StringUtil.convertLineSeparators(String(bytes, charset))
    }
}

/** Installs the Conflicts dialog's summaries when the first project opens (merge/10). */
internal class ConflictSummariesStartup : ProjectActivity {
    override suspend fun execute(project: Project) = ConflictSummaries.getInstance().install()
}
