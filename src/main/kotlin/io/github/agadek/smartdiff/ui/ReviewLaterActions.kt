package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAwareAction

/**
 * "Review Later" and "Remove Review Later" on the outline's selected row (outline/26 R16, R21). Each finds the outline
 * from the editor it is used in, or from the diff the focus is in, and is shown only while the selected row has a change
 * it can flag or unflag. The context menu lists both; anywhere else "Review Later" is one key for both ways, so on a row
 * whose changes are all flagged it takes the flag off (outline/54 R8).
 */
abstract class ReviewLaterActionBase internal constructor(private val flag: Boolean) : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val controller = target(e)
        val item = controller?.panel?.selectedItem()
        val unflagged = item != null && controller.hasUnflagged(item)
        val flagged = item != null && controller.hasFlagged(item)
        val removes = flag && !unflagged && flagged && !e.isFromContextMenu
        e.presentation.isEnabledAndVisible = if (flag) unflagged || removes else flagged
        if (flag) e.presentation.text = if (removes) REMOVE else templatePresentation.text
    }

    override fun actionPerformed(e: AnActionEvent) {
        val controller = target(e) ?: return
        val item = controller.panel.selectedItem() ?: return
        controller.flagSelected(flag && controller.hasUnflagged(item))
    }

    private fun target(e: AnActionEvent): OutlineController? =
        e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
}

private const val REMOVE = "Remove Review Later"

/** "Review Later": flags the selected row's changes for later (outline/26 R21). */
class ReviewLaterAction : ReviewLaterActionBase(flag = true)

/** "Remove Review Later": takes the flag off the selected row's changes (outline/26 R21). */
class RemoveReviewLaterAction : ReviewLaterActionBase(flag = false)
