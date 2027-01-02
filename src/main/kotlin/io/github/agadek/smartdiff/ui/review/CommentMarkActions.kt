package io.github.agadek.smartdiff.ui.review

import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopupFactory
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.ReviewNavigation

/**
 * An action on the outline's comment marks (outline/28 R9 to R15, details §5). It finds the outline from the editor it is
 * used in or from the diff the focus is in, as the review navigation actions do, and is shown only while that outline
 * shows comment marks: in a review diff, with "Show review comments in the outline" on (R14, R17).
 */
abstract class CommentMarkAction internal constructor() : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val controller = controller(e)
        e.presentation.isVisible = controller != null
        e.presentation.isEnabled = controller != null && isEnabled(e, controller)
    }

    override fun actionPerformed(e: AnActionEvent) {
        controller(e)?.let { perform(e, it) }
    }

    internal abstract fun isEnabled(e: AnActionEvent, controller: OutlineController): Boolean

    internal abstract fun perform(e: AnActionEvent, controller: OutlineController)

    /** Whether the action needs thread details, so it is shown only while the outline has them (outline/29 R19). */
    internal open val needsThreadDetails: Boolean get() = false

    internal fun controller(e: AnActionEvent): OutlineController? {
        val controller = e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
        return controller?.takeIf { if (needsThreadDetails) it.showsThreadDetails else it.showsCommentMarks }
    }

    /** The selected row with a comment mark, or else the marked row at the caret of the editor the action is used in. */
    internal fun markedRow(e: AnActionEvent, controller: OutlineController): OutlineItem? {
        val marks = controller.panel.commentMarks()
        controller.panel.selectedItem()?.takeIf { marks.count(it) > 0 }?.let { return it }
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return null
        val side = when {
            editor === controller.newEditor -> OutlineController.CaretSide.NEW
            editor === controller.oldEditor -> OutlineController.CaretSide.OLD
            else -> return null
        }
        val item = controller.rowAt(side, editor.caretModel.offset) ?: return null
        // The marks are kept for the rows the tree shows, which may be other objects for the same row.
        val rows = controller.panel.changeRows()
        val shown = ReviewNavigation.find(rows, item)?.let { rows[it].item } ?: return null
        return shown.takeIf { marks.count(it) > 0 }
    }
}

/** "Next Commented Change" (outline/28 R9). */
class NextCommentedChangeAction : CommentMarkAction() {
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = controller.panel.commentMarks().rows.isNotEmpty()
    override fun perform(e: AnActionEvent, controller: OutlineController) = controller.goToCommentedChange(forward = true)
}

/** "Previous Commented Change" (outline/28 R9). */
class PreviousCommentedChangeAction : CommentMarkAction() {
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = controller.panel.commentMarks().rows.isNotEmpty()
    override fun perform(e: AnActionEvent, controller: OutlineController) = controller.goToCommentedChange(forward = false)
}

/** "Next Unresolved Comment" (outline/29 R13, R14, R19, R20; details §7). */
class NextUnresolvedCommentAction : CommentMarkAction() {
    override val needsThreadDetails: Boolean get() = true
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = controller.panel.commentMarks().hasUnresolved
    override fun perform(e: AnActionEvent, controller: OutlineController) = controller.goToCommentedChange(forward = true, unresolvedOnly = true)
}

/** "Previous Unresolved Comment" (outline/29 R13, R14, R19, R20; details §7). */
class PreviousUnresolvedCommentAction : CommentMarkAction() {
    override val needsThreadDetails: Boolean get() = true
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = controller.panel.commentMarks().hasUnresolved
    override fun perform(e: AnActionEvent, controller: OutlineController) = controller.goToCommentedChange(forward = false, unresolvedOnly = true)
}

/** "Show Review Threads" on the selected row, or on the row at the caret of the editor it is used in (outline/28 R12, R15). */
class ShowReviewThreadsAction : CommentMarkAction() {
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = markedRow(e, controller) != null
    override fun perform(e: AnActionEvent, controller: OutlineController) {
        markedRow(e, controller)?.let(controller::showReviewThreads)
    }
}

/**
 * "Reply or Resolve Threads": the thread popup of the selected row, or of the row at the caret, at the caret of the
 * editor it is used in or below the row (outline/64 R2, R3, R21; details §3).
 */
class ReplyOrResolveThreadsAction : CommentMarkAction() {
    override val needsThreadDetails: Boolean get() = true
    override fun isEnabled(e: AnActionEvent, controller: OutlineController) = markedRow(e, controller) != null
    override fun perform(e: AnActionEvent, controller: OutlineController) {
        val item = markedRow(e, controller) ?: return
        val editor = e.getData(CommonDataKeys.EDITOR)?.takeIf { it === controller.oldEditor || it === controller.newEditor }
        val point = editor?.let { JBPopupFactory.getInstance().guessBestPopupLocation(it) } ?: controller.panel.markPoint(item)
            ?: JBPopupFactory.getInstance().guessBestPopupLocation(e.dataContext)
        controller.showThreadPopup(item, point)
    }
}
