package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAwareAction

/**
 * An action that steps through the outline's change rows (outline/16 R7, R9). It finds the outline from the editor it is
 * used in, or from the diff the focus is in, and is hidden without one, with the setting off, and while the outline shows
 * no change row (R14).
 */
abstract class ReviewNavigationAction : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = target(e) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        target(e)?.let(::perform)
    }

    protected abstract fun perform(controller: OutlineController)

    private fun target(e: AnActionEvent): OutlineController? {
        if (!SmartDiffSettings.getInstance().reviewNavigation) return null
        val controller = e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
        return controller?.takeIf { it.panel.hasChangeRows() }
    }
}

/** "Mark Reviewed and Go to Next Unreviewed" (outline/16 R2 to R4). */
class MarkReviewedAndNextAction : ReviewNavigationAction() {
    override fun perform(controller: OutlineController) = controller.markAndNext()
}

/** "Next Change" (outline/16 R5). */
class NextChangeAction : ReviewNavigationAction() {
    override fun perform(controller: OutlineController) = controller.goToChange(forward = true)
}

/** "Previous Change" (outline/16 R5). */
class PreviousChangeAction : ReviewNavigationAction() {
    override fun perform(controller: OutlineController) = controller.goToChange(forward = false)
}
