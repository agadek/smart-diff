package io.github.agadek.smartdiff.ui.changes

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.DumbAwareToggleAction
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.DotIcon
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.ShowOnly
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

/**
 * The tree's "SMART Diff Filter" submenu, the filter the tree shares with the outline, with the outline's name, sections and
 * entries (changes-tree/04 R12, R19, R20, R24). What only an outline can hide, relationship kinds and changes without
 * unresolved comments, stays in the outline's menu.
 */
class ChangesTreeFilterGroup : DefaultActionGroup(OutlinePanel.FILTER, true) {
    init {
        templatePresentation.description = DESCRIPTION
        templatePresentation.icon = AllIcons.General.Filter
        add(Separator(OutlinePanel.CHANGE_TYPES_SECTION))
        ChangeType.entries.forEach { add(HideChangeTypeAction(it)) }
        // changes-tree/09 R16: the outline's Hide Reviewed, the same setting.
        add(Separator(OutlinePanel.REVIEW_STATE_SECTION))
        add(HideReviewedAction())
        // outline/26 R33, outline/39 R5: the outline's Show choices, the same setting.
        add(Separator(OutlinePanel.SHOW_ONLY_SECTION))
        ShowOnly.entries.forEach { add(ShowOnlyAction(it)) }
        add(Separator(SHARED))
        add(ClearFilterAction())
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    // As the outline's filter button (outline/32 R4): a dot and a description that says so while the filter hides rows.
    override fun update(e: AnActionEvent) {
        super.update(e)
        val active = isActive()
        e.presentation.icon = if (active) DotIcon.FILTER else AllIcons.General.Filter
        e.presentation.description = if (active) OutlinePanel.FILTER_ACTIVE else DESCRIPTION
    }

    private class ClearFilterAction : DumbAwareAction(OutlinePanel.CLEAR_FILTER, "Show every change again", null) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = isActive()
        }

        override fun actionPerformed(e: AnActionEvent) {
            SmartDiffSettings.getInstance().clearFilter()
            notifyChangesTreeSettingsChanged()
        }
    }

    private class ShowOnlyAction(private val only: ShowOnly) : DumbAwareToggleAction(OutlinePanel.showOnlyText(only)) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().showOnly == only

        // Choosing the selected one again keeps it: one of them is always on.
        override fun setSelected(e: AnActionEvent, state: Boolean) {
            if (!state) return
            SmartDiffSettings.getInstance().showOnly = only
            notifyChangesTreeSettingsChanged()
        }
    }

    private class HideReviewedAction : DumbAwareToggleAction(OutlinePanel.HIDE_REVIEWED) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        override fun isSelected(e: AnActionEvent): Boolean = SmartDiffSettings.getInstance().hideReviewed

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            SmartDiffSettings.getInstance().hideReviewed = state
            notifyChangesTreeSettingsChanged()
        }
    }

    private class HideChangeTypeAction(private val type: ChangeType) : DumbAwareToggleAction(type.text) {
        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

        // Offered only while the outline marks them (outline/11 R9, declarations/08 R14).
        override fun update(e: AnActionEvent) {
            super.update(e)
            e.presentation.isEnabledAndVisible = type in offeredTypes()
        }

        override fun isSelected(e: AnActionEvent): Boolean = type in SmartDiffSettings.getInstance().hiddenChangeTypes

        override fun setSelected(e: AnActionEvent, state: Boolean) {
            val settings = SmartDiffSettings.getInstance()
            settings.hiddenChangeTypes =
                if (state) settings.hiddenChangeTypes + type else settings.hiddenChangeTypes - type
            notifyChangesTreeSettingsChanged()
        }
    }

    companion object {
        /** The header above "Clear Filter", which says where else the filter applies (changes-tree/04 R24). */
        const val SHARED = "Shared with the Outline"
        private const val DESCRIPTION = "Hide changes from the Changes tree and the structural outline"

        private fun offeredTypes(): List<ChangeType> =
            SmartDiffSettings.getInstance().let { ChangeType.forOutline(it.markCommentOnly, it.markRewriteOnly) }

        /** Whether the filter hides rows of the trees. */
        internal fun isActive(): Boolean {
            val settings = SmartDiffSettings.getInstance()
            return offeredTypes().any { it in settings.hiddenChangeTypes } || settings.hideReviewed || settings.showOnly != ShowOnly.ALL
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
