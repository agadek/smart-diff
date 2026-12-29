package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.project.DumbAwareAction

/**
 * An action that steps through the outline's change rows (outline/16 R7, R9). It finds the outline from the editor it is
 * used in, or from the diff the focus is in, and is hidden without one, with the setting off, and while the outline shows
 * no change row (R14). Where no outline shows a change row, it goes to the next or previous file of the diff window
 * while review across files is on and the window has one (outline/21 R10). "Mark Reviewed and Next" in a viewer with the
 * review bar marks the file first (outline/60 R11).
 */
abstract class ReviewNavigationAction internal constructor(private val step: ReviewStep) : DumbAwareAction() {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = target(e) != null || reviewBar(e) != null || otherFile(e) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val controller = target(e)
        if (controller != null) {
            perform(controller)
            return
        }
        reviewBar(e)?.let {
            it.markAndNext()
            return
        }
        val context = e.getData(DiffDataKeys.DIFF_CONTEXT) ?: return
        otherFile(e)?.let {
            ReviewAcrossFiles.go(context, it, step, passed = 0, source = e.getData(DiffDataKeys.DIFF_VIEWER))
        }
    }

    protected abstract fun perform(controller: OutlineController)

    private fun target(e: AnActionEvent): OutlineController? {
        if (!SmartDiffSettings.getInstance().reviewNavigation) return null
        val controller = e.getData(CommonDataKeys.EDITOR)?.getUserData(OutlineController.EDITOR_KEY)
            ?: OutlineController.of(e.getData(DiffDataKeys.DIFF_VIEWER))
        return controller?.takeIf { it.panel.hasChangeRows() }
    }

    /** For "Mark Reviewed and Next", the review bar of a viewer without an outline whose file has a change to mark (outline/60 R11). */
    private fun reviewBar(e: AnActionEvent): ReviewBar? =
        if (step == ReviewStep.MARK_AND_NEXT) ReviewBar.of(e.getData(DiffDataKeys.DIFF_VIEWER))?.takeIf { it.canMark() } else null

    /** The diff window's file list, while it has a file in this action's direction and the setting is on (outline/21 R10). */
    private fun otherFile(e: AnActionEvent): DiffWindowFiles.Steps? {
        if (!ReviewAcrossFiles.enabled() || e.getData(DiffDataKeys.DIFF_CONTEXT) == null) return null
        val component = e.getData(DiffDataKeys.DIFF_VIEWER)?.component ?: e.getData(PlatformCoreDataKeys.CONTEXT_COMPONENT)
        return DiffWindowFiles.of(component)?.takeIf { it.canGo(step.forward) }
    }
}

/** "Mark Reviewed and Next" (outline/16 R2 to R4). */
class MarkReviewedAndNextAction : ReviewNavigationAction(ReviewStep.MARK_AND_NEXT) {
    override fun perform(controller: OutlineController) = controller.markAndNext()
}

/** "Next Change" (outline/16 R5). */
class NextChangeAction : ReviewNavigationAction(ReviewStep.NEXT) {
    override fun perform(controller: OutlineController) = controller.goToChange(forward = true)
}

/** "Previous Change" (outline/16 R5). */
class PreviousChangeAction : ReviewNavigationAction(ReviewStep.PREVIOUS) {
    override fun perform(controller: OutlineController) = controller.goToChange(forward = false)
}
