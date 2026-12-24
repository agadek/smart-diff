package io.github.agadek.smartdiff.ui

import kotlin.reflect.KMutableProperty1

/** A starting point for the SMART Diff switches, offered on the parent settings page (settings/05 R1). */
enum class SettingsPreset(val text: String) {
    MINIMAL("Minimal"),
    REVIEWER("Reviewer"),
    EVERYTHING("Everything"),
}

/** One switch a preset sets, with its value in each preset (settings/05 R4, R5). */
class PresetSwitch(
    val setting: KMutableProperty1<SmartDiffSettings, Boolean>,
    val minimal: Boolean,
    val reviewer: Boolean,
    val everything: Boolean,
) {
    fun value(preset: SettingsPreset): Boolean = when (preset) {
        SettingsPreset.MINIMAL -> minimal
        SettingsPreset.REVIEWER -> reviewer
        SettingsPreset.EVERYTHING -> everything
    }
}

/**
 * The switches the presets set (settings/05 R4 to R6). "Reviewer" is each switch's default; "Minimal" keeps the outline,
 * its labels in the editors, the review buttons and the Changes tree summary, plus the switches that make things
 * calmer; "Everything" turns every listed switch on. Filters, rules, engines, limits, the merge outline's choices, what
 * is analyzed, and "Mark fully reviewed files as viewed in pull requests", which writes to the code host, are not listed.
 */
object SettingsPresets {

    val SWITCHES: List<PresetSwitch> = listOf(
        // The parent page.
        PresetSwitch(SmartDiffSettings::showOutline, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::labelsInCode, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::showReviewButtons, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::showChangesSummary, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::labelLegend, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::colorChangesByKind, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::sideTitleTags, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::highlightChangedTokens, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::arrowsWherePointing, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::outlineCountInToolbar, minimal = false, reviewer = true, everything = true),
        // Outline.
        PresetSwitch(SmartDiffSettings::riskiestChangesFirst, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::markCommentOnly, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::markRewriteOnly, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::minimiseOutlineWhenNarrow, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::quieterOutlineRows, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::showOldSignature, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::showChangesInside, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::findInOutline, minimal = true, reviewer = true, everything = true),
        // In the Editors.
        PresetSwitch(SmartDiffSettings::foldQuietDeclarations, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::fadeReviewedCode, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::markMovedCode, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::followMovedCode, minimal = false, reviewer = true, everything = true),
        // Review.
        PresetSwitch(SmartDiffSettings::reviewNavigation, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::endOfReviewPanel, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::reviewAcrossFiles, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::showKeyHints, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::singleKeyReview, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::reviewCommentMarks, minimal = false, reviewer = true, everything = true),
        // Changes Tree and Git Log.
        PresetSwitch(SmartDiffSettings::showChangesDeclarations, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::showReviewTreeDeclarations, minimal = false, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::followChangesTreeCaret, minimal = false, reviewer = false, everything = true),
        PresetSwitch(SmartDiffSettings::markGeneratedFiles, minimal = true, reviewer = true, everything = true),
        PresetSwitch(SmartDiffSettings::markRefactoringOnlyCommits, minimal = false, reviewer = true, everything = true),
    )

    /** The values of every listed switch now, so a preset can be undone (settings/05 R3). */
    fun snapshot(settings: SmartDiffSettings): Map<PresetSwitch, Boolean> = SWITCHES.associateWith { it.setting.get(settings) }

    /** Sets every listed switch to its value in [preset] (settings/05 R2). */
    fun apply(settings: SmartDiffSettings, preset: SettingsPreset) {
        for (switch in SWITCHES) switch.setting.set(settings, switch.value(preset))
    }

    /** Puts back the values of a [snapshot] (settings/05 R3). */
    fun restore(settings: SmartDiffSettings, snapshot: Map<PresetSwitch, Boolean>) {
        for ((switch, value) in snapshot) switch.setting.set(settings, value)
    }

    /** The preset every listed switch matches, or null when they match none (settings/05 R1). */
    fun matching(settings: SmartDiffSettings): SettingsPreset? =
        SettingsPreset.entries.firstOrNull { preset -> SWITCHES.all { it.setting.get(settings) == it.value(preset) } }
}
