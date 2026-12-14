package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.identitySetOf
import io.github.agadek.smartdiff.ui.nodesOf
import javax.swing.JTree

/** One selected row's file and the markable nodes it stands for (changes-tree/09 R7). */
internal class ReviewTarget(val review: FileReview, val index: ReviewIndex, val nodes: Set<ChangeNode>, val isFileRow: Boolean)

/** The reviewed actions' view of a tree selection, and the writes they make (changes-tree/09 R6 to R10, R12, R19). */
internal object ReviewedTreeMarks {

    /** The targets of the rows selected in [tree]: a file row stands for its whole file, a declaration row for its own nodes. */
    fun targets(tree: JTree?): List<ReviewTarget> {
        val paths = tree?.selectionPaths ?: return emptyList()
        return paths.mapNotNull { path ->
            when (val node = path.lastPathComponent) {
                is DeclarationNode -> {
                    val review = node.reviewRow?.review ?: return@mapNotNull null
                    val index = review.index ?: return@mapNotNull null
                    ReviewTarget(review, index, nodesOf(node.item, index.markable), isFileRow = false)
                }
                is ReviewFileNode -> {
                    val review = node.review ?: return@mapNotNull null
                    val index = review.index ?: return@mapNotNull null
                    ReviewTarget(review, index, index.markable, isFileRow = true)
                }
                else -> null
            }
        }.filter { it.nodes.isNotEmpty() }
    }

    fun canMark(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it !in t.review.progress.reviewed } }

    fun canUnmark(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it in t.review.progress.reviewed } }

    fun canClear(targets: List<ReviewTarget>): Boolean = targets.any { it.isFileRow && it.review.progress.reviewed.isNotEmpty() }

    /** Marks every node of [targets] that is not reviewed yet; nothing is compared again (R12). */
    fun mark(project: Project, targets: List<ReviewTarget>) {
        for ((index, group) in byFile(targets)) {
            val nodes = group.flatMapTo(identitySetOf()) { t -> t.nodes.filter { it !in t.review.progress.reviewed } }
            val marks = index.marksOf(nodes)
            val key = index.fileKey
            if (key != null) {
                ReviewedMarks.getInstance(project).add(key, marks)
            } else {
                val scope = group.first().review.scope
                scope.localMarks.merge(index.localKey, marks) { old, new -> old + new }
                scope.rebuild()
            }
        }
    }

    /** Unmarks every node of [targets], whatever text it was marked on, as the outline does (outline/12 R2). */
    fun unmark(project: Project, targets: List<ReviewTarget>) {
        for ((index, group) in byFile(targets)) {
            val paths = group.flatMap { t -> t.nodes.mapNotNull { index.paths[it] } }.toSet()
            val key = index.fileKey
            if (key != null) {
                ReviewedMarks.getInstance(project).removePaths(key, paths)
            } else {
                val scope = group.first().review.scope
                scope.localMarks.computeIfPresent(index.localKey) { _, old -> old.filterNot { it.path in paths } }
                scope.rebuild()
            }
        }
    }

    /** Removes every mark of the selected files (R8). */
    fun clear(project: Project, targets: List<ReviewTarget>) {
        for ((index, group) in byFile(targets.filter { it.isFileRow })) {
            val key = index.fileKey
            if (key != null) {
                ReviewedMarks.getInstance(project).clear(key)
            } else {
                val scope = group.first().review.scope
                scope.localMarks.remove(index.localKey)
                scope.rebuild()
            }
        }
    }

    private fun byFile(targets: List<ReviewTarget>): Map<ReviewIndex, List<ReviewTarget>> = targets.groupBy { it.index }

    fun tree(e: AnActionEvent): JTree? = e.getData(PlatformDataKeys.CONTEXT_COMPONENT) as? JTree
}

/** Base of the three tree actions: enabled from the selected rows, run on the event dispatch thread. */
abstract class ReviewedTreeAction(text: String) : DumbAwareAction(text) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    internal abstract fun enabled(targets: List<ReviewTarget>): Boolean

    internal abstract fun run(project: Project, targets: List<ReviewTarget>)

    override fun update(e: AnActionEvent) {
        val targets = ReviewedTreeMarks.targets(ReviewedTreeMarks.tree(e))
        // R10: no action on a row without a summary, with a reason or with nothing to mark.
        e.presentation.isVisible = e.project != null
        e.presentation.isEnabled = e.project != null && enabled(targets)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        run(project, ReviewedTreeMarks.targets(ReviewedTreeMarks.tree(e)))
    }
}

/** "Mark as Reviewed" in a tree's context menu (changes-tree/09 R6). */
class MarkReviewedInTreeAction : ReviewedTreeAction("Mark as Reviewed") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canMark(targets)
    override fun run(project: Project, targets: List<ReviewTarget>) = ReviewedTreeMarks.mark(project, targets)
}

/** "Unmark Reviewed" in a tree's context menu (changes-tree/09 R6). */
class UnmarkReviewedInTreeAction : ReviewedTreeAction("Unmark Reviewed") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canUnmark(targets)
    override fun run(project: Project, targets: List<ReviewTarget>) = ReviewedTreeMarks.unmark(project, targets)
}

/** "Clear Reviewed Marks" on a file row (changes-tree/09 R8). */
class ClearReviewedInTreeAction : ReviewedTreeAction("Clear Reviewed Marks") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canClear(targets)
    override fun run(project: Project, targets: List<ReviewTarget>) = ReviewedTreeMarks.clear(project, targets)
}

/**
 * Adds the reviewed actions to the context menus of the trees that exist in the running IDE (changes-tree/09 details,
 * Actions). A menu that does not exist is skipped; adding twice does nothing.
 */
internal object ReviewedTreeMenus {
    const val GROUP_ID = "SmartDiff.ChangesTree.Reviewed"

    val MENU_IDS = listOf(
        "ChangesViewPopupMenu",
        "Vcs.Log.ChangesBrowser.Popup",
        "Github.PullRequest.Changes.Popup",
        "GitLab.Merge.Request.Changes.Popup",
    )

    fun install() {
        val application = ApplicationManager.getApplication()
        if (application.isDispatchThread) installNow() else application.invokeLater { installNow() }
    }

    /** "Comment on This Change" on a declaration row of a pull or merge request tree (outline/27 R11). */
    const val REVIEW_COMMENTS_GROUP_ID = "SmartDiff.ReviewComments"

    /** The pull and merge request trees' context menus. */
    val REVIEW_MENU_IDS = listOf("Github.PullRequest.Changes.Popup", "GitLab.Merge.Request.Changes.Popup")

    internal fun installNow(actionManager: ActionManager = ActionManager.getInstance()) {
        addToMenus(actionManager, GROUP_ID)
        addToMenus(actionManager, REVIEW_COMMENTS_GROUP_ID, REVIEW_MENU_IDS)
    }

    /** Adds the group [groupId] to each of [menuIds] that exists and does not hold it yet. */
    internal fun addToMenus(actionManager: ActionManager, groupId: String, menuIds: List<String> = MENU_IDS) {
        val group = actionManager.getAction(groupId) as? DefaultActionGroup ?: return
        for (id in menuIds) {
            val menu = actionManager.getAction(id) as? DefaultActionGroup ?: continue
            try {
                if (!menu.containsAction(group)) menu.add(group)
            } catch (e: Exception) {
                continue
            }
        }
    }
}
