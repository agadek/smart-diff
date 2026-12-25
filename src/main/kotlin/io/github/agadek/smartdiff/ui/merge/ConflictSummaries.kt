package io.github.agadek.smartdiff.ui.merge

import com.intellij.diff.comparison.ComparisonManager
import com.intellij.diff.comparison.ComparisonPolicy
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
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
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.treeStructure.treetable.TreeTable
import com.intellij.util.concurrency.AppExecutorUtil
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
import java.awt.event.WindowEvent
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JTree
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreeCellRenderer

/**
 * The conflict summaries on the file rows of the platform's Conflicts dialog (merge/10-conflicts-dialog-summaries). The
 * platform has no extension point for that dialog, so the summaries attach to its file tree, found by its class name,
 * when its window opens; everything runs under [ApiGuard], and a dialog whose tree is not found shows as usual (R9).
 */
internal object ConflictSummaries {

    private const val TREE_TABLE_CLASS = "MergeConflictsTreeTable"
    private const val WRAPPED = "smartdiff.conflicts.summaries"

    private val installed = AtomicBoolean(false)

    /** Each file's summary once computed; an empty string means none (R7). */
    private val summaries = ConcurrentHashMap<VirtualFile, String>()

    /** The files queued or being summarized. */
    private val queued: MutableSet<VirtualFile> = ConcurrentHashMap.newKeySet()

    /** One file at a time (R6). */
    private val executor by lazy { AppExecutorUtil.createBoundedApplicationPoolExecutor("SMART Diff conflict summaries", 1) }

    /** Starts watching for the Conflicts dialog, once per IDE session. */
    fun install() {
        if (!installed.compareAndSet(false, true)) return
        ApiGuard.run(GuardedFeature.CONFLICTS_DIALOG, {}) {
            Toolkit.getDefaultToolkit().addAWTEventListener({ event ->
                if (event.id == WindowEvent.WINDOW_OPENED) (event.source as? Window)?.let(::attach)
            }, AWTEvent.WINDOW_EVENT_MASK)
        }
    }

    /** Wraps the file tree's renderer of a Conflicts dialog in [window]; anything else is left alone (R8, R9). */
    private fun attach(window: Window) {
        if (!ApiGuard.isOn(GuardedFeature.CONFLICTS_DIALOG)) return
        ApiGuard.run(GuardedFeature.CONFLICTS_DIALOG, {}) {
            val table = find(window) ?: return@run
            val tree = table.tree
            if (tree.getClientProperty(WRAPPED) == true) return@run
            tree.putClientProperty(WRAPPED, true)
            // A new session's dialog starts again: its files' versions may have changed since.
            summaries.clear()
            val original = tree.cellRenderer
            tree.cellRenderer = TreeCellRenderer { t, value, selected, expanded, leaf, row, focus ->
                val component = original.getTreeCellRendererComponent(t, value, selected, expanded, leaf, row, focus)
                file(value)?.let { file -> summaryFor(file, t) }?.takeIf { it.isNotEmpty() }?.let { text ->
                    (component as? SimpleColoredComponent)?.append("  $text", SimpleTextAttributes.GRAYED_ATTRIBUTES)
                }
                component
            }
            tree.repaint()
        }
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
        if (queued.add(file)) {
            executor.execute {
                try {
                    summaries[file] = summarize(file).orEmpty()
                } finally {
                    queued.remove(file)
                }
                ApplicationManager.getApplication().invokeLater({ tree.repaint() }, ModalityState.any())
            }
        }
        return null
    }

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
        return text(conflicts.size, rows(project, file, base, left, right, conflicts), clean)
    }

    /** The titles of the rows the conflicts mark, or null when the file's language has no engine or the comparison fails. */
    private fun rows(project: Project, file: VirtualFile, base: String, left: String, right: String, conflicts: List<MergeConflict>): List<String>? {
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
        return MergeConflictSteps.rows(model.items).map { it.title }
    }

    /** The summary text (R1 to R5); [rows] is null when no engine ran. */
    fun text(conflicts: Int, rows: List<String>?, clean: Int): String = buildString {
        append(if (conflicts == 1) "1 conflict" else "$conflicts conflicts")
        when {
            rows == null -> Unit
            rows.size == 1 -> append(" in ${rows.single()}")
            rows.size > 1 -> append(" in ${rows.size} declarations")
            else -> append(" outside declarations")
        }
        if (clean > 0) append(" · ${if (clean == 1) "1 change merges" else "$clean changes merge"} cleanly")
    }

    private fun text(bytes: ByteArray, charset: Charset): String = StringUtil.convertLineSeparators(String(bytes, charset))
}

/** Installs the Conflicts dialog's summaries when the first project opens (merge/10). */
internal class ConflictSummariesStartup : ProjectActivity {
    override suspend fun execute(project: Project) = ConflictSummaries.install()
}
