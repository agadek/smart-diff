package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import io.github.agadek.smartdiff.ui.CompareWithOriginal
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.MovedCodeChain
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import javax.swing.JTree

/**
 * The moves and extractions of the selected rows of a Changes tree or review tree (relationships/12 R4 to R7), read from
 * the notes the rows already carry, so nothing is compared (R15).
 */
internal object MovedCodeSelection {

    /** The chain of the selected rows, and where it opens. */
    class Selection(val entries: List<CrossFileLink>, val index: Int)

    /** The selected rows of [tree], as nodes. */
    fun selectedNodes(tree: JTree?): List<ChangesBrowserNode<*>> =
        tree?.selectionPaths.orEmpty().mapNotNull { it.lastPathComponent as? ChangesBrowserNode<*> }

    /** The links of [node]: of its declaration row and the rows under it, of its file's rows, or of the files under it (R5). */
    private fun linksOf(node: ChangesBrowserNode<*>, found: MutableList<CrossFileLink>) {
        when (node) {
            is DeclarationNode -> found += MovedCodeChain.linksOf(listOf(node.item))
            is SummaryChangeNode -> node.fileSummary?.let { found += MovedCodeChain.linksOf(it.items) }
            is ReviewSummaryNode -> node.fileSummary?.let { found += MovedCodeChain.linksOf(it.items) }
            else -> node.children().asSequence().filterIsInstance<ChangesBrowserNode<*>>().forEach { linksOf(it, found) }
        }
    }

    /** The chain of [nodes] (R4, R9, R10), opened at the one selected declaration row's move or extraction (R7). */
    fun of(nodes: List<ChangesBrowserNode<*>>): Selection {
        if (!SmartDiffSettings.getInstance().linkCrossFileMoves) return Selection(emptyList(), 0)
        val found = mutableListOf<CrossFileLink>()
        nodes.forEach { linksOf(it, found) }
        val entries = MovedCodeChain.entries(found)
        val start = (nodes.singleOrNull() as? DeclarationNode)?.item?.crossFileLinks?.firstOrNull()
        return Selection(entries, MovedCodeChain.indexOf(entries, start))
    }

    /** Whether [nodes] have a move or extraction, stopping at the first (R6, R16). */
    fun hasLinks(nodes: List<ChangesBrowserNode<*>>): Boolean {
        if (!SmartDiffSettings.getInstance().linkCrossFileMoves) return false
        fun has(node: ChangesBrowserNode<*>): Boolean = when (node) {
            is DeclarationNode -> MovedCodeChain.hasLinks(listOf(node.item))
            is SummaryChangeNode -> node.fileSummary?.let { MovedCodeChain.hasLinks(it.items) } == true
            is ReviewSummaryNode -> node.fileSummary?.let { MovedCodeChain.hasLinks(it.items) } == true
            else -> node.children().asSequence().filterIsInstance<ChangesBrowserNode<*>>().any(::has)
        }
        return nodes.any(::has)
    }
}

/** "Compare Moved Code" in the trees' context menus: one diff window over the selection's moved code (relationships/12 R4 to R7). */
class CompareMovedCodeAction : DumbAwareAction(
    CompareWithOriginal.COMPARE_MOVED_CODE,
    "Step through the declarations of the selected files moved or extracted to another file",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree
        e.presentation.isEnabledAndVisible = e.project != null && MovedCodeSelection.hasLinks(MovedCodeSelection.selectedNodes(tree))
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tree = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree ?: return
        val selection = MovedCodeSelection.of(MovedCodeSelection.selectedNodes(tree))
        CompareWithOriginal.showChain(project, selection.entries, selection.index) { link, own -> CrossFileMoveService.sideText(link, own) }
    }
}
