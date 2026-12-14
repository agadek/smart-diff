package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAwareAction

/**
 * "Review Later" and "Remove Review Later" on the outline's selected row (outline/26 R16, R21). Each finds the outline
 * from the editor it is used in, or from the diff the focus is in, and is shown only while the selected row has a change
 * it can flag or unflag.
 */
abstract class ReviewLaterActionBase internal constructor(private val flag: Boolean) : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val controller = target(e)
        val item = controller?.panel?.selectedItem()
        e.presentation.isEnabledAndVisible = item != null &&
            if (flag) controller.hasUnflagged(item) else controller.hasFlagged(item)
    }

    override fun actionPerformed(e: AnActionEvent) {
        target(e)?.flagSelected(flag)
    }

    private fun target(e: AnActionEvent): OutlineController? =
        e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
}

/** "Review Later": flags the selected row's changes for later (outline/26 R21). */
class ReviewLaterAction : ReviewLaterActionBase(flag = true)

/** "Remove Review Later": takes the flag off the selected row's changes (outline/26 R21). */
class RemoveReviewLaterAction : ReviewLaterActionBase(flag = false)
