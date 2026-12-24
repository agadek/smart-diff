package io.github.agadek.smartdiff.ui.changes

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareToggleAction
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.SmartDiffSettings

/** The Changes tree's "Structural Summary" toggle (changes-tree/04 R2, R3, R5). */
class ChangesTreeStructuralSummaryAction : DumbAwareToggleAction(
    "Structural Summary",
    "Show the SMART Diff summary after each changed file",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().showChangesSummary

    override fun setSelected(e: AnActionEvent, state: Boolean) {
        SmartDiffSettings.getInstance().showChangesSummary = state
        notifyChangesTreeSettingsChanged()
    }
}

/** The Changes tree's "Declarations" toggle (changes-tree/04 R2, R4, R5). */
class ChangesTreeDeclarationsAction : DumbAwareToggleAction(
    "Declarations",
    "Show changed declarations under each file in the Changes tree",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().showChangesDeclarations

    override fun setSelected(e: AnActionEvent, state: Boolean) {
        SmartDiffSettings.getInstance().showChangesDeclarations = state
        notifyChangesTreeSettingsChanged()
    }
}

/** The Changes tree's "Follow Caret" toggle, the settings page's "Follow the caret in the Changes tree" (changes-tree/05 R14). */
class ChangesTreeFollowCaretAction : DumbAwareToggleAction(
    "Follow Caret",
    "Select the changed declaration, or the file, under the editor's caret in the Changes tree",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().followChangesTreeCaret

    override fun setSelected(e: AnActionEvent, state: Boolean) {
        SmartDiffSettings.getInstance().followChangesTreeCaret = state
        notifyChangesTreeSettingsChanged()
    }
}

/** The "Hide Change Types" submenu of the filter the tree shares with the outline (changes-tree/04 R7 to R12, R19, R20). */
class ChangesTreeHideChangeTypesGroup : DefaultActionGroup("Hide Change Types", true) {
    init {
        templatePresentation.description = "Hide types of changes from the Changes tree and the structural outline"
        templatePresentation.icon = AllIcons.General.Filter
        ChangeType.withoutCommentOnly.forEach { add(HideChangeTypeAction(it)) }
        // changes-tree/09 R16: the outline's Hide Reviewed, the same setting.
        addSeparator()
        add(HideReviewedAction())
        // outline/26 R33: the outline's Show Only Review Later, the same setting.
        add(OnlyReviewLaterAction())
    }

    private class OnlyReviewLaterAction : DumbAwareToggleAction(ONLY_REVIEW_LATER) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().onlyReviewLater

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            SmartDiffSettings.getInstance().onlyReviewLater = state
            notifyChangesTreeSettingsChanged()
        }
    }

    private class HideReviewedAction : DumbAwareToggleAction(HIDE_REVIEWED) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().hideReviewed

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            SmartDiffSettings.getInstance().hideReviewed = state
            notifyChangesTreeSettingsChanged()
        }
    }

    companion object {
        const val HIDE_REVIEWED = "Hide Reviewed"
        const val ONLY_REVIEW_LATER = "Show Only Review Later"
    }

    private class HideChangeTypeAction(private val type: ChangeType) : DumbAwareToggleAction(type.text) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun isSelected(e: AnActionEvent): Boolean = type in SmartDiffSettings.getInstance().hiddenChangeTypes

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            val settings = SmartDiffSettings.getInstance()
            settings.hiddenChangeTypes =
                if (state) settings.hiddenChangeTypes + type else settings.hiddenChangeTypes - type
            notifyChangesTreeSettingsChanged()
        }
    }
}

/**
 * Puts the tree's actions into the eye-icon View Options menu. Both target IDEs, 2025.1 and 2026.3, expose the public
 * `ChangesView.ViewOptions` group; a build without that group falls back to the same group in `ChangesViewToolbar`
 * (changes-tree/04 R1). The placement is idempotent and never wraps the tree.
 */
internal object ChangesTreeActions {
    const val GROUP_ID = "SmartDiff.ChangesTree"
    const val VIEW_OPTIONS_GROUP_ID = "ChangesView.ViewOptions"
    const val TOOLBAR_GROUP_ID = "ChangesViewToolbar"

    /** Installs the actions once the platform has registered its action groups, on the UI thread. */
    fun install() {
        val application = ApplicationManager.getApplication()
        if (application.isDispatchThread) installNow() else application.invokeLater { installNow() }
    }

    /** Installs the actions now; safe to call more than once and from tests. */
    internal fun installNow(actionManager: ActionManager = ActionManager.getInstance()) {
        val group = actionManager.getAction(GROUP_ID) as? DefaultActionGroup ?: return
        val viewOptions = actionManager.getAction(VIEW_OPTIONS_GROUP_ID) as? DefaultActionGroup
        val toolbar = actionManager.getAction(TOOLBAR_GROUP_ID) as? DefaultActionGroup
        place(group, viewOptions, toolbar)
    }

    /**
     * Adds [group] to the View Options group, or to the toolbar when that group is absent or rejects it. Returns whether
     * a parent was found.
     */
    internal fun place(group: DefaultActionGroup, viewOptions: DefaultActionGroup?, toolbar: DefaultActionGroup?): Boolean {
        if (viewOptions != null && add(viewOptions, group)) return true
        return toolbar != null && add(toolbar, group)
    }

    private fun add(parent: DefaultActionGroup, group: DefaultActionGroup): Boolean = try {
        if (!parent.containsAction(group)) parent.add(group)
        true
    } catch (e: Exception) {
        false
    }
}

/** Rebuilds every open Changes tree and outline after a tree toggle or the shared filter changes (changes-tree/04 R6, R18, R20). */
internal fun notifyChangesTreeSettingsChanged() {
    ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
}
