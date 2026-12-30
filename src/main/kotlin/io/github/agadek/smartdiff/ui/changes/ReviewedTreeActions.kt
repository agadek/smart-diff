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
import io.github.agadek.smartdiff.ui.ClearMarks
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.RatingPrompt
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
        return paths.mapNotNull { targetOf(it.lastPathComponent) }
    }

    /** The target of one row: a file row stands for its whole file, a declaration row for its own nodes; null without any. */
    fun targetOf(node: Any?): ReviewTarget? {
        val target = when (node) {
            is DeclarationNode -> {
                val review = node.reviewRow?.review ?: return null
                val index = review.index ?: return null
                ReviewTarget(review, index, nodesOf(node.item, index.markable), isFileRow = false)
            }
            is ReviewFileNode -> {
                val review = node.review ?: return null
                val index = review.index ?: return null
                ReviewTarget(review, index, index.markable, isFileRow = true)
            }
            else -> null
        }
        return target?.takeIf { it.nodes.isNotEmpty() }
    }

    fun canMark(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it !in t.review.progress.reviewed } }

    fun canUnmark(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it in t.review.progress.reviewed } }

    /** Whether a selected file has a mark or a review-later flag to clear (R8, outline/26 R36). */
    fun canClear(targets: List<ReviewTarget>): Boolean =
        targets.any { it.isFileRow && (it.review.progress.reviewed.isNotEmpty() || it.review.progress.later.isNotEmpty()) }

    /** Whether a selected row has a change that is not flagged for later (outline/26 R32). */
    fun canFlag(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it !in t.review.progress.later } }

    /** Whether a selected row has a change flagged for later (outline/26 R32). */
    fun canUnflag(targets: List<ReviewTarget>): Boolean = targets.any { t -> t.nodes.any { it in t.review.progress.later } }

    /** Whether every node of [target] is reviewed, so its button shows the toggled state (outline/26 R30, R9). */
    fun allReviewed(target: ReviewTarget): Boolean = target.nodes.all { it in target.review.progress.reviewed }

    /** Whether every node of [target] is flagged for later (outline/26 R30, R9). */
    fun allLater(target: ReviewTarget): Boolean = target.nodes.all { it in target.review.progress.later }

    /** Marks every node of [targets] that is not reviewed yet; nothing is compared again (R12). */
    fun mark(project: Project, targets: List<ReviewTarget>) =
        put(project, targets, ReviewedMark.REVIEWED) { t, node -> node !in t.review.progress.reviewed }

    /**
     * Flags every node of [targets] that is not flagged yet; a reviewed node loses its reviewed mark, as in the outline
     * (outline/26 R17, R32).
     */
    fun flag(project: Project, targets: List<ReviewTarget>) =
        put(project, targets, ReviewedMark.LATER) { t, node -> node !in t.review.progress.later }

    /** Unmarks every node of [targets], whatever text it was marked on, as the outline does (outline/12 R2). */
    fun unmark(project: Project, targets: List<ReviewTarget>) = remove(project, targets, ReviewedMark.REVIEWED)

    /** Takes the review-later flag off every node of [targets] (outline/26 R32). */
    fun unflag(project: Project, targets: List<ReviewTarget>) = remove(project, targets, ReviewedMark.LATER)

    /** Stores a mark in [state] for the nodes of [targets] that [missing] picks; the other state's mark of a node goes. */
    private fun put(project: Project, targets: List<ReviewTarget>, state: String, missing: (ReviewTarget, ChangeNode) -> Boolean) {
        for ((index, group) in byFile(targets)) {
            val nodes = group.flatMapTo(identitySetOf()) { t -> t.nodes.filter { missing(t, it) } }
            val marks = index.marksOf(nodes, state)
            if (marks.isEmpty()) continue
            val key = index.fileKey
            if (key != null) {
                ReviewedMarks.getInstance(project).add(key, marks, state)
            } else {
                val scope = group.first().review.scope
                // settings/06 R1: a mark kept only in the review tree counts too.
                RatingPrompt.reviewed(
                    project,
                    RatingPrompt.newlyReviewed(RatingPrompt.LOCAL_KEY_PREFIX + index.localKey, scope.localMarks[index.localKey].orEmpty(), marks, state),
                )
                val keys = marks.mapTo(HashSet()) { it.path to it.fingerprint }
                scope.localMarks.merge(index.localKey, marks) { old, new -> old.filterNot { it.path to it.fingerprint in keys } + new }
                scope.rebuild()
            }
        }
    }

    private fun remove(project: Project, targets: List<ReviewTarget>, state: String) {
        for ((index, group) in byFile(targets)) {
            val paths = group.flatMap { t -> t.nodes.mapNotNull { index.paths[it] } }.toSet()
            val key = index.fileKey
            if (key != null) {
                removeStored(project, key, index, group.flatMap { it.nodes }, state)
            } else {
                val scope = group.first().review.scope
                scope.localMarks.computeIfPresent(index.localKey) { _, old -> old.filterNot { it.path in paths && it.state == state } }
                scope.rebuild()
            }
        }
    }

    /**
     * Removes the marks in [state] of [nodes] of the file of [index], stored under [key]; a mark of another review goes only
     * when [index] has its text (outline/12 R18). The review bar unmarks its file this way too (outline/60 R9).
     */
    fun removeStored(project: Project, key: String, index: ReviewIndex, nodes: Collection<ChangeNode>, state: String) {
        val paths = nodes.mapNotNullTo(HashSet()) { index.paths[it] }
        val shown = nodes.mapNotNullTo(HashSet()) { node ->
            val path = index.paths[node]
            val fingerprint = index.fingerprints[node]
            if (path != null && fingerprint != null) path to fingerprint else null
        }
        ReviewedMarks.getInstance(project).removePaths(key, paths, state, index.context, shown)
    }

    /**
     * Removes every mark and review-later flag of the selected files (R8, outline/26 R36), and returns what puts them back
     * (outline/54 R16).
     */
    fun clear(project: Project, targets: List<ReviewTarget>): () -> Unit {
        val restore = mutableListOf<() -> Unit>()
        for ((index, group) in byFile(targets.filter { it.isFileRow })) {
            val key = index.fileKey
            if (key != null) {
                val marks = ReviewedMarks.getInstance(project)
                val removed = marks.clear(key)
                restore += { marks.restore(key, removed) }
            } else {
                val scope = group.first().review.scope
                val removed = scope.localMarks.remove(index.localKey).orEmpty()
                scope.rebuild()
                restore += {
                    if (!scope.isDisposed) {
                        scope.localMarks.merge(index.localKey, removed) { now, old -> now + ReviewedMarks.missing(now, old) }
                        scope.rebuild()
                    }
                }
            }
        }
        return { restore.forEach { it() } }
    }

    /** The names of the selected files that have something to clear. */
    fun clearedFiles(targets: List<ReviewTarget>): List<String> =
        byFile(targets.filter { canClear(listOf(it)) }).keys.map { (it.fileKey ?: it.localKey).substringAfterLast('/') }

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
        val tree = ReviewedTreeMarks.tree(e)
        run(project, tree, ReviewedTreeMarks.targets(tree))
    }

    /** Runs on the rows selected in [tree]. */
    internal open fun run(project: Project, tree: JTree?, targets: List<ReviewTarget>) = run(project, targets)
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

/** "Review Later" in a tree's context menu, after "Unmark Reviewed" (outline/26 R32). */
class ReviewLaterInTreeAction : ReviewedTreeAction("Review Later") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canFlag(targets)
    override fun run(project: Project, targets: List<ReviewTarget>) = ReviewedTreeMarks.flag(project, targets)
}

/** "Remove Review Later" in a tree's context menu (outline/26 R32). */
class RemoveReviewLaterInTreeAction : ReviewedTreeAction("Remove Review Later") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canUnflag(targets)
    override fun run(project: Project, targets: List<ReviewTarget>) = ReviewedTreeMarks.unflag(project, targets)
}

/** "Clear Reviewed Marks…" on a file row (changes-tree/09 R8), which asks first and can be undone (outline/54 R15, R16). */
class ClearReviewedInTreeAction : ReviewedTreeAction("Clear Reviewed Marks…") {
    override fun enabled(targets: List<ReviewTarget>) = ReviewedTreeMarks.canClear(targets)
    override fun run(project: Project, tree: JTree?, targets: List<ReviewTarget>) =
        ClearMarks.ask(project, tree, ReviewedTreeMarks.clearedFiles(targets)) { ReviewedTreeMarks.clear(project, targets) }
    override fun run(project: Project, targets: List<ReviewTarget>) = run(project, null, targets)
}

/**
 * Adds the reviewed actions to the context menus of the trees that exist in the running IDE (changes-tree/09 details,
 * Actions). A menu that does not exist is skipped; adding twice does nothing.
 */
internal object ReviewedTreeMenus {
    /** The group that defines the reviewed mark actions; no menu holds it (changes-tree/13 R1). */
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

    /** The group added to each tree's context menu: the reviewed marks and the "SMART Diff" submenu (changes-tree/13 R1). */
    const val MENU_GROUP_ID = "SmartDiff.ChangesTree.Menu"

    /** The "SMART Diff" submenu, with the copy, compare, review-later and comment actions (changes-tree/13 R2, R3). */
    const val SUBMENU_ID = "SmartDiff.ChangesTree.Submenu"

    internal fun installNow(actionManager: ActionManager = ActionManager.getInstance()) {
        addToMenus(actionManager, MENU_GROUP_ID)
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
