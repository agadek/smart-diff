package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.ide.DataManager
import com.intellij.lang.Language
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.observable.properties.AtomicBooleanProperty
import com.intellij.openapi.options.ex.Settings
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.dsl.builder.BottomGap
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindIntValue
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.selected
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import java.awt.Component
import javax.swing.SwingConstants

/**
 * Settings | Tools | SMART Diff (technical specification §11): the overview page with the presets, the main settings,
 * the SMART Diff viewer's settings and a link to each child page (settings/04 R1, R2; settings/05).
 */
class SmartDiffConfigurable : SmartDiffSettingsPage("SMART Diff") {

    /** The switches as they were before the last preset button, so "Undo" can put them back (settings/05 R3). */
    private var beforePreset: Map<PresetSwitch, Boolean>? = null

    /** True while a preset button or Undo stores the switches, so their own notice does not drop [beforePreset]. */
    private var presetting = false

    /** Listens to applied settings while the page's controls exist (settings/05 R2, R3). */
    private var listening: Disposable? = null

    override fun Panel.content() {
        // platform/02 R1 to R6: the features turned off in this IDE come first, where people look for a missing one.
        val turnedOff = ApiGuard.turnedOff()
        val ide = TurnedOffFeatures.ide()
        TurnedOffFeatures.html(turnedOff, ide)?.let { text ->
            row {
                cell(JBLabel(text, AllIcons.General.Warning, SwingConstants.LEADING).apply { name = TURNED_OFF_NAME })
            }
            row {
                link(TurnedOffFeatures.REPORT_PROBLEM) {
                    BrowserUtil.browse(TurnedOffFeatures.reportUrl(turnedOff, ide, FallbackReport.pluginVersion()))
                }
            }.bottomGap(BottomGap.SMALL)
        }
        // settings/07 R1 to R3: the plugin that owns Markdown diffs, while it is on.
        if (MarkdownReviewNotice.installed() && !MarkdownReviewNotice.disabled()) {
            row(MARKDOWN_REVIEW_LINE) {
                link(MARKDOWN_REVIEW_LINK) { event -> openPage(event.source as? Component, MARKDOWN_REVIEW_PAGE_ID) }
            }.bottomGap(BottomGap.SMALL)
        }
        // settings/05 R1 to R3: presets set the switches of every page at once.
        val matches = JBLabel().apply { foreground = UIUtil.getContextHelpForeground() }
        val undoShown = AtomicBooleanProperty(false)
        fun refreshMatch() {
            matches.text = SettingsPresets.matching(settings)?.let { matchesText(it) } ?: CUSTOM
        }
        row(START_FROM) {
            for (preset in SettingsPreset.entries) {
                button(preset.text) {
                    beforePreset = SettingsPresets.snapshot(settings)
                    SettingsPresets.apply(settings, preset)
                    settingsApplied()
                    undoShown.set(true)
                }
            }
            cell(matches)
            link(UNDO) {
                beforePreset?.let { SettingsPresets.restore(settings, it) }
                beforePreset = null
                settingsApplied()
                undoShown.set(false)
            }.visibleIf(undoShown)
        }.rowComment(PRESETS_HELP)
        onReset { refreshMatch() }
        // settings/05 R2, R3: any applied change renames the match, and a change after a preset ends its Undo.
        listening?.let(Disposer::dispose)
        val connection = Disposer.newDisposable("SMART Diff presets").also { listening = it }
        ApplicationManager.getApplication().messageBus.connect(connection)
            .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener {
                refreshMatch()
                if (!presetting) {
                    beforePreset = null
                    undoShown.set(false)
                }
            })
        group(MAIN_GROUP) {
            row {
                toggle("Show structural outline automatically")
                    .bindSelected(settings::showOutline)
                    .comment("When off, the outline starts hidden; the toolbar button in each diff still shows it.")
            }
            buttonsGroup("Outline view:") {
                row { radioButton(OutlinePanel.TREE_VIEW, OutlineView.CONTAINER_TREE) }
                row { radioButton(OutlinePanel.REFACTORINGS_VIEW, OutlineView.REFACTORINGS) }
            }.bind(settings::outlineView)
            // settings/01 R41, outline/24 R1.
            row {
                toggle("Show change labels in the editors")
                    .bindSelected(settings::labelsInCode)
                    .comment("A declaration that was moved, reformatted, renamed or extracted shows the outline's label, such as moved or formatting-only, at the end of its header line in the diff.")
            }
            // settings/01 R43, outline/26 R1.
            row {
                toggle("Show review buttons on changes")
                    .bindSelected(settings::showReviewButtons)
                    .comment("While the pointer is over a change in the outline, buttons mark it as reviewed or flag it to review later. The editors show them while the outline is minimized.")
            }
            row {
                toggle("Show structural summary in the Changes tree")
                    .bindSelected(settings::showChangesSummary)
                    .comment("Each changed file in Local Changes and the Commit tool window shows a summary such as \"2 changed · 1 added\".")
            }
            row {
                toggle("Show label legend and first-run hint")
                    .bindSelected(settings::labelLegend)
                    .comment("A help button in the outline explains each label, and has a dot until you open it once.")
            }
        }
        // settings/05 R8: the settings that show only in the SMART Diff viewer, under a line that says how to pick it.
        group(VIEWER_GROUP) {
            row { comment(VIEWER_HINT) }
            // settings/01 R54, outline/41 R1.
            lateinit var byKind: Cell<JBCheckBox>
            row {
                byKind = toggle(COLOR_BY_KIND)
                    .bindSelected(settings::colorChangesByKind)
                    .comment("Each change is drawn in the color of its kind: changed, added and removed strong, moved, renamed, rewritten, comment and formatting changes faint.")
            }
            indent {
                // settings/01 R55, outline/41 R2.
                row(CONTRAST) {
                    spinner(0..WordColor.MAX_CONTRAST)
                        .bindIntValue(settings::wordHighlightContrast)
                        .gap(RightGap.SMALL)
                    label("lightness points")
                }.rowComment(CONTRAST_HELP).enabledIf(byKind.selected)
                // settings/01 R56, outline/41 R3.
                row {
                    link(CHANGE_COLORS) { event ->
                        KindColors.opener(DataManager.getInstance().getDataContext(event.source as? Component))
                    }
                }.enabledIf(byKind.selected)
            }
            row {
                // settings/01 R61, outline/47 R1
                toggle("Label the sides Before and After")
                    .bindSelected(settings::sideTitleTags)
                    .comment("The title above the left code starts with \"Before\" and the one above the right code with \"After\". Diffs opened from now on follow it.")
            }
            row {
                // settings/01 R23, declarations/10 R1
                toggle("Highlight changed tokens in the SMART Diff viewer")
                    .bindSelected(settings::highlightChangedTokens)
                    .comment("Inside changed declarations, highlight only the tokens that changed, so reformatted code is not highlighted.")
            }
            row {
                // settings/01 R58, outline/44 R1
                toggle("Show apply arrows only where you point")
                    .bindSelected(settings::arrowsWherePointing)
                    .comment("The arrows that apply or revert a change show only on the change under the pointer and the change with the caret.")
            }
            // settings/01 R60, outline/46 R1.
            row {
                toggle("Count the outline's changes in the toolbar")
                    .bindSelected(settings::outlineCountInToolbar)
                    .comment("The toolbar counts the changes the outline lists instead of the differences in the text.")
            }
        }
        group("More Settings") {
            for ((title, id, summary) in CHILD_PAGES) {
                row {
                    link(title) { event -> openPage(event.source as? Component, id) }
                    comment(summary)
                }
            }
            // outline/56 R8: the first-run tips and offers come back, all at once.
            row {
                link(RESET_TIPS) { FirstRunTips.reset() }
                comment(RESET_TIPS_HELP)
            }
            // settings/06 R8: the plugin's reviews page, always here.
            row {
                link(RatingPrompt.SETTINGS_LINK) { RatingPrompt.rate() }
                comment(RatingPrompt.SETTINGS_LINK_HELP)
            }
        }
    }

    /** Tells open diffs that the switches changed and shows the new values on every open SMART Diff page (settings/05 R2). */
    private fun settingsApplied() {
        presetting = true
        try {
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        } finally {
            presetting = false
        }
        SmartDiffSettingsPage.resetOpenPages()
    }

    override fun disposeUIResources() {
        listening?.let(Disposer::dispose)
        listening = null
        super.disposeUIResources()
    }

    /** Shows the child page in the open Settings dialog; outside the dialog there is nothing to select. */
    private fun openPage(source: Component?, id: String) {
        val dialog = source?.let { Settings.KEY.getData(DataManager.getInstance().getDataContext(it)) } ?: return
        dialog.find(id)?.let { dialog.select(it) }
    }

    companion object {
        const val RESET_TIPS = "Reset tips and notices"
        const val MARKDOWN_REVIEW_LINE = "Markdown and AsciiDoc diffs:"
        const val MARKDOWN_REVIEW_LINK = "Markdown Review"
        /** Markdown Review's settings page id in its plugin.xml (settings/07 R2). */
        const val MARKDOWN_REVIEW_PAGE_ID = "pl.mdreview.settings"
        const val RESET_TIPS_HELP = "Shows the first-run tips and offers again, such as the notice about the SMART Diff viewer and the offer to mark files Viewed."
        /** The name of the list of turned-off features, for tests (platform/02 R1). */
        const val TURNED_OFF_NAME = "smartdiff.settings.turnedOff"
        const val START_FROM = "Start from:"
        const val UNDO = "Undo"
        const val CUSTOM = "Now: your own choice"
        const val PRESETS_HELP = "Sets the switches on every SMART Diff page at once, right away. Each switch can still be changed after. Filters, rules, engines and limits stay as they are."
        const val MAIN_GROUP = "Main"
        const val VIEWER_GROUP = "SMART Diff Viewer Only"
        const val VIEWER_HINT = "These show only in the \"${FilteringDiffTool.NAME}\". Pick it from the viewer menu at the top left of a diff."
        const val COLOR_BY_KIND = "Color changes by kind"
        const val CONTRAST = "Word highlight contrast:"
        const val CHANGE_COLORS = "Change colors…"
        const val CONTRAST_HELP = "How much lighter (dark theme) or darker (light theme) a changed word is than its line. Higher is easier to spot; above 10, text on highlights can get hard to read in dark themes."

        /** The line after the preset buttons while the switches match [preset] (settings/05 R1). */
        fun matchesText(preset: SettingsPreset): String = "Now: ${preset.text}"

        /** Each child page in the order of the Settings tree: title, id and what it holds (settings/04 R2). */
        val CHILD_PAGES: List<Triple<String, String, String>> = listOf(
            Triple(OutlineSettingsPage.TITLE, SmartDiffSettingsPage.OUTLINE_ID, "Rows, labels and the change type filter"),
            Triple(CodeSettingsPage.TITLE, SmartDiffSettingsPage.CODE_ID, "Folding, reviewed code and moved-code markers"),
            Triple(ReviewSettingsPage.TITLE, SmartDiffSettingsPage.REVIEW_ID, "Review navigation, review keys and pull request comments"),
            Triple(ChangesTreeSettingsPage.TITLE, SmartDiffSettingsPage.CHANGES_TREE_ID, "Summaries, declarations, generated files and refactoring-only commits"),
            Triple(MergeSettingsPage.TITLE, SmartDiffSettingsPage.MERGE_ID, "How the merge outline opens"),
            Triple(AnalysisSettingsPage.TITLE, SmartDiffSettingsPage.ANALYSIS_ID, "Languages, moves, default engines and limits"),
        )

        /** Each registered language that at least one engine supports, with those engines, sorted by display name. */
        fun languagesWithEngines(engines: List<ComparisonEngine>): List<Pair<Language, List<ComparisonEngine>>> =
            Language.getRegisteredLanguages()
                .filter { it != Language.ANY }
                .map { language -> language to engines.filter { it.supports(language.id) } }
                .filter { (_, candidates) -> candidates.isNotEmpty() }
                .sortedBy { (language, _) -> language.displayName.lowercase() }
    }
}
