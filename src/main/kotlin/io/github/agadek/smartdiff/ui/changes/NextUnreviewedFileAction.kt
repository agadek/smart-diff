package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.util.ui.tree.TreeUtil
import javax.swing.JTree
import javax.swing.tree.TreePath

/**
 * "Next Unreviewed File" in the trees' "SMART Diff" submenu (changes-tree/16 R5 to R8): selects the next file row after
 * the selection that still needs a look, going round to the first one, and passes fully reviewed and generated files.
 */
class NextUnreviewedFileAction : DumbAwareAction("Next Unreviewed File") {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val tree = ReviewedTreeMarks.tree(e)
        e.presentation.isVisible = project != null && tree != null
        e.presentation.isEnabled = project != null && tree != null && next(project, tree) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tree = ReviewedTreeMarks.tree(e) ?: return
        val node = next(project, tree) ?: return
        TreeUtil.selectPath(tree, TreePath(node.path))
    }

    companion object {
        /** The file row [NextUnreviewedFileAction] selects in [tree], or null when no other file needs a look (R7). */
        internal fun next(project: Project, tree: JTree): ChangesBrowserNode<*>? {
            val root = tree.model.root as? ChangesBrowserNode<*> ?: return null
            val rows = fileRows(project, tree, root)
            if (rows.isEmpty()) return null
            val selected = tree.selectionPath?.lastPathComponent
            // From a declaration row, the file it is under is where the search starts.
            val from = generateSequence(selected as? ChangesBrowserNode<*>) { it.parent as? ChangesBrowserNode<*> }
                .firstNotNullOfOrNull { node -> rows.indexOfFirst { it.first === node }.takeIf { it >= 0 } } ?: -1
            val sets = ChangeSets.getInstance(project)
            val set = ChangeSet("", rows.map { it.second })
            for (step in 1..rows.size) {
                val at = (from + step).mod(rows.size)
                if (at == from) break
                if (set.needsReview(rows[at].second, sets::marksOf)) return rows[at].first
            }
            return null
        }

        /** Every file row under [root] in the tree's order, with what [ChangeSet] needs to know of it. */
        private fun fileRows(project: Project, tree: JTree, root: ChangesBrowserNode<*>): List<Pair<ChangesBrowserNode<*>, ChangeSetFile>> {
            val review = ReviewTreeSummaries.of(tree)
            val changesTree = tree as? ChangesTree
            val service = ChangesSummaryService.getInstance(project)
            val scope = review?.scope ?: service.changesScope
            // A plain row is a file only when it holds a change, which leaves out unversioned and ignored files.
            fun changeOf(node: ChangesBrowserNode<*>): com.intellij.openapi.vcs.changes.Change? =
                if (review != null && changesTree != null) review.adapter.changeOf(changesTree, node)
                else (node as? ChangesBrowserChangeNode)?.userObject
            // A plain row's summary may still be coming, or be final with nothing to show, such as a file without an engine.
            fun isPending(change: com.intellij.openapi.vcs.changes.Change): Boolean = service.pending(listOf(change), scope).single()
            val rows = mutableListOf<Pair<ChangesBrowserNode<*>, ChangeSetFile>>()
            val all = root.depthFirstEnumeration()
            while (all.hasMoreElements()) {
                val node = all.nextElement() as? ChangesBrowserNode<*> ?: continue
                when {
                    node is ReviewFileNode -> {
                        val text = (node as? ReviewSummaryNode)?.summary ?: (node as? SummaryChangeNode)?.summary.orEmpty()
                        rows += node to ChangeSetFile(node.review?.index, node.review?.scope, isGenerated(text))
                    }
                    node is DeclarationNode || node is RefactoringOnlyNode || node is ChangeSetProgressNode -> Unit
                    node.isLeaf -> changeOf(node)?.let { change ->
                        rows += node to ChangeSetFile(null, null, generated = false, pending = isPending(change))
                    }
                }
            }
            return rows
        }

        internal fun isGenerated(summary: String): Boolean =
            summary == ChangesSummaryService.GENERATED || summary.startsWith(ChangesSummaryService.GENERATED + " ·")
    }
}
