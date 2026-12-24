package io.github.agadek.smartdiff.ui

import com.intellij.ide.DataManager
import com.intellij.lang.Language
import com.intellij.openapi.options.ex.Settings
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindSelected
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import java.awt.Component

/**
 * Settings | Tools | SMART Diff (technical specification §11): the overview page with the settings a reviewer meets first
 * and a link to each child page (settings/04 R1, R2).
 */
class SmartDiffConfigurable : SmartDiffSettingsPage("SMART Diff") {

    override fun Panel.content() {
        row {
            toggle("Show structural outline automatically")
                .bindSelected(settings::showOutline)
                .comment("When off, the outline starts hidden; the toolbar button in each diff still shows it.")
        }
        buttonsGroup("Outline view:") {
            row { radioButton("Container tree", OutlineView.CONTAINER_TREE) }
            row { radioButton("Refactorings", OutlineView.REFACTORINGS) }
        }.bind(settings::outlineView)
        row {
            toggle("Show label legend and first-run hint")
                .bindSelected(settings::labelLegend)
                .comment("A help button in the outline explains each label, and has a dot until you open it once.")
        }
        group("More Settings") {
            for ((title, id, summary) in CHILD_PAGES) {
                row {
                    link(title) { event -> openPage(event.source as? Component, id) }
                    comment(summary)
                }
            }
        }
    }

    /** Shows the child page in the open Settings dialog; outside the dialog there is nothing to select. */
    private fun openPage(source: Component?, id: String) {
        val dialog = source?.let { Settings.KEY.getData(DataManager.getInstance().getDataContext(it)) } ?: return
        dialog.find(id)?.let { dialog.select(it) }
    }

    companion object {
        /** Each child page in the order of the Settings tree: title, id and what it holds (settings/04 R2). */
        val CHILD_PAGES: List<Triple<String, String, String>> = listOf(
            Triple(OutlineSettingsPage.TITLE, SmartDiffSettingsPage.OUTLINE_ID, "Header, rows, labels and the change type filter"),
            Triple(CodeSettingsPage.TITLE, SmartDiffSettingsPage.CODE_ID, "Labels, folding, moved-code markers and changed tokens in the editors"),
            Triple(ReviewSettingsPage.TITLE, SmartDiffSettingsPage.REVIEW_ID, "Review navigation, review buttons and pull request comments"),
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
