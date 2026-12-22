package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.openapi.wm.WindowManager
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.awt.datatransfer.StringSelection
import java.util.Collections
import java.util.IdentityHashMap
import javax.swing.JTree

/** One file selected for copying, before a pending [summary] is computed (changes-tree/10 R2, R4). */
internal class CopyFile(
    val node: ChangesBrowserNode<*>,
    val change: Change,
    val summary: FileSummary?,
)

/** Selection, background collection and clipboard helpers of "Copy Structural Summary" (changes-tree/10). */
internal object StructuralSummaryCopy {

    /** The selected file rows in tree order; a directory or change-list row contributes its file descendants (R2, R4). */
    fun selectedFiles(tree: JTree?): List<CopyFile> {
        val selected = tree?.selectionPaths ?: return emptyList()
        val review = (tree as? ChangesTree)?.let(ReviewTreeSummaries::of)
        val nodes = Collections.newSetFromMap(IdentityHashMap<ChangesBrowserNode<*>, Boolean>())
        fun file(node: ChangesBrowserNode<*>): CopyFile? = when (node) {
            is SummaryChangeNode -> CopyFile(node, node.userObject, node.fileSummary)
            is ReviewSummaryNode -> CopyFile(node, node.change, node.fileSummary)
            is ChangesBrowserChangeNode -> CopyFile(node, node.userObject, null)
            else -> review?.adapter?.changeOf(review.tree, node)?.let { CopyFile(node, it, null) }
        }
        fun visit(node: ChangesBrowserNode<*>) {
            val found = file(node)
            if (found != null) {
                nodes += node
                return
            }
            node.children().asSequence().filterIsInstance<ChangesBrowserNode<*>>().forEach(::visit)
        }
        selected.mapNotNull { it.lastPathComponent as? ChangesBrowserNode<*> }.forEach(::visit)
        val root = tree.model.root as? ChangesBrowserNode<*> ?: return emptyList()
        val order = IdentityHashMap<ChangesBrowserNode<*>, Int>()
        root.depthFirstEnumeration().asSequence().filterIsInstance<ChangesBrowserNode<*>>()
            .forEachIndexed { index, node -> order[node] = index }
        return nodes.mapNotNull(::file).sortedBy { copy -> order[copy.node] ?: Int.MAX_VALUE }
    }

    /** Cheap enabled check: stop at the first file in the selected rows, without sorting or walking the whole tree. */
    fun hasSelectedFile(tree: JTree?): Boolean {
        val selected = tree?.selectionPaths ?: return false
        val review = (tree as? ChangesTree)?.let(ReviewTreeSummaries::of)
        fun isFile(node: ChangesBrowserNode<*>): Boolean = when (node) {
            is SummaryChangeNode, is ReviewSummaryNode, is ChangesBrowserChangeNode -> true
            else -> review?.adapter?.changeOf(review.tree, node) != null
        }
        return selected.mapNotNull { it.lastPathComponent as? ChangesBrowserNode<*> }.any { selectedNode ->
            isFile(selectedNode) || selectedNode.depthFirstEnumeration().asSequence()
                .filterIsInstance<ChangesBrowserNode<*>>().drop(1).any(::isFile)
        }
    }

    /**
     * Gets the first 500 files' summaries, awaiting pending ones through the service on this background thread (R4,
     * R14). Files past the limit need no summary because the formatter omits them whole.
     */
    fun entries(project: Project, tree: JTree, selected: List<CopyFile>, cancellation: Cancellation): List<SummaryMarkdown.FileEntry> {
        val summaries = summaries(project, tree, selected, cancellation)
        // R9: `high` confidence is copied exactly when the outline shows it, as the outline's own copy does.
        val quietRows = SmartDiffSettings.getInstance().quieterOutlineRows
        return selected.mapIndexed { index, file ->
            // Entries past 500 are placeholders used only to make the formatter count omitted files.
            val summary = summaries.getOrNull(index)
            SummaryMarkdown.FileEntry(
                path = path(project, file.change),
                summary = summary?.text ?: changeType(file.change),
                items = summary?.items.orEmpty(),
                quietRows = quietRows,
            )
        }
    }

    /**
     * The summaries of the first 500 of [selected], in order: a file row's own summary, or one awaited through the
     * tree's scope on this background thread (changes-tree/10 R14, changes-tree/11 R21). Null where there is none.
     */
    fun summaries(project: Project, tree: JTree, selected: List<CopyFile>, cancellation: Cancellation): List<FileSummary?> {
        val service = ChangesSummaryService.getInstance(project)
        val included = selected.take(SummaryMarkdown.MAX_FILES)
        val pending = included.filter { it.summary == null }
        val scope = (tree as? ChangesTree)?.let(ReviewTreeSummaries::of)?.scope
        val computed = if (pending.isEmpty()) emptyMap() else {
            val changes = pending.map { it.change }
            val summaries = if (scope == null) service.awaitSummaries(changes, cancellation)
            else service.awaitSummaries(changes, scope, cancellation)
            pending.zip(summaries).associate { it.first.node to it.second }
        }
        return included.map { file -> file.summary ?: computed[file.node] }
    }

    /** Project-relative path where possible; a file outside the project falls back to the path it carries (R5). */
    fun path(project: Project, change: Change): String {
        val path = (change.afterRevision ?: change.beforeRevision)?.file?.path?.replace('\\', '/') ?: "unknown"
        return ReviewedMarks.keyOf(path, project.basePath) ?: path
    }

    /** Conservative summary for a file the tree cannot summarize (R6). */
    fun changeType(change: Change): String = when (change.type) {
        Change.Type.NEW -> "added"
        Change.Type.DELETED -> "deleted"
        else -> "modified"
    }

    /** Test seams for the two UI effects; production writes plain text and one status-bar line (R12, R16). */
    internal var clipboardWriter: (String) -> Unit = { CopyPasteManager.getInstance().setContents(StringSelection(it)) }
    internal var statusWriter: (Project, String) -> Unit = { project, text -> WindowManager.getInstance().getStatusBar(project)?.info = text }

    /** Copies [output] as plain text and reports its included-file count in the status bar (R12, R16). */
    fun copy(project: Project, output: SummaryMarkdown.Output) {
        if (output.text.isEmpty()) return
        clipboardWriter(output.text)
        val noun = if (output.files == 1) "file" else "files"
        statusWriter(project, "Structural summary copied (${output.files} $noun)")
    }
}

/** Copy the selected files' unfiltered structural summary as Markdown (changes-tree/10 R1, R2, R12 to R16). */
class CopyStructuralSummaryAction : DumbAwareAction(
    "Copy Structural Summary",
    "Copy the selected files' structural summary as Markdown",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree
        e.presentation.isEnabledAndVisible = e.project != null && StructuralSummaryCopy.hasSelectedFile(tree)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree ?: return
        val selected = StructuralSummaryCopy.selectedFiles(tree)
        if (selected.isEmpty()) return
        var output: SummaryMarkdown.Output? = null
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Copying Structural Summary", true) {
            override fun run(indicator: ProgressIndicator) {
                val cancellation = Cancellation { indicator.checkCanceled() }
                output = SummaryMarkdown.format(StructuralSummaryCopy.entries(project, tree, selected, cancellation))
            }

            override fun onSuccess() {
                output?.let { StructuralSummaryCopy.copy(project, it) }
            }
        })
    }
}

/** Copy the current outline's unfiltered structural summary without comparing again (changes-tree/10 R3, R10). */
class CopyOutlineSummaryAction(private val controller: OutlineController) : DumbAwareAction(
    "Copy Structural Summary",
    "Copy this file's structural summary as Markdown",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = controller.canCopyStructuralSummary()
    }

    override fun actionPerformed(e: AnActionEvent) {
        val entry = controller.summaryMarkdownEntry() ?: return
        StructuralSummaryCopy.copy(controller.project, SummaryMarkdown.format(listOf(entry)))
    }
}

/** Adds the plugin's group, with the copy action in its "SMART Diff" submenu, to every supported tree's context menu, once (changes-tree/10 R1, changes-tree/13 R2). */
internal object CopySummaryMenus {
    /** The group that defines the copy and compare actions; no menu holds it (changes-tree/13 R2). */
    const val GROUP_ID = "SmartDiff.ChangesTree.CopySummary"

    fun install() {
        val application = com.intellij.openapi.application.ApplicationManager.getApplication()
        if (application.isDispatchThread) installNow() else application.invokeLater { installNow() }
    }

    /** The copy actions are in the trees' "SMART Diff" submenu (changes-tree/13 R2), which the reviewed marks' group adds. */
    internal fun installNow(actionManager: ActionManager = ActionManager.getInstance()) =
        ReviewedTreeMenus.installNow(actionManager)
}
