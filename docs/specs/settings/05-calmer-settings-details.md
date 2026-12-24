# Calmer settings: details

Status: implemented, 2026-12-24

**Feature:** [Calmer settings](05-calmer-settings.md)

## Design

### Presets

`SettingsPresets.SWITCHES` lists each switch a preset sets as a `PresetSwitch`: the `SmartDiffSettings` property and its value in "Minimal", "Reviewer" and "Everything" (R5). "Reviewer" is written out rather than read from a fresh `SettingsState`, and a test checks that it equals the defaults. Switches that the code host sees ("Mark fully reviewed files as viewed in pull requests"), that change what is compared (the "Analysis" page, "Summarize generated files in the Changes tree") or that are choices rather than switches are not listed (R6).

"Minimal" keeps the four "Main" switches and the switches whose "on" is the quieter state: "Minimize the outline in narrow diff windows", "Quieter outline rows", "Find in the outline", "Highlight changed tokens in the SMART Diff viewer", "Show apply arrows only where you point" and "Mark generated files".

A preset button writes every switch at once through the settings' setters, publishes `SmartDiffSettings.CHANGED` and calls `SmartDiffSettingsPage.resetOpenPages()` (R2). The pages register in `createPanel` and unregister in `disposeUIResources`, so a reset reaches each page whose controls exist. Writing right away, instead of on Apply, keeps a child page that the dialog applies after the parent from writing its old values back; the cost is that Cancel does not undo a preset, which is why the row has "Undo" (R3). The snapshot for "Undo" is taken before each click and lives as long as the parent page.

The label after the buttons is set on each reset from `SettingsPresets.matching`, which compares the stored values with each preset (R1).

### Pages

The parent page's "Main" and "SMART Diff Viewer Only" groups take their settings from the "In the Code", "Review" and "Changes Tree and Git Log" pages (R7, R8). "Word highlight contrast" and "Change colors…" move with "Color changes by kind", because a row can follow only a checkbox on its own page (settings/04 details). The "Advanced" groups are the DSL's `collapsibleGroup`, collapsed by default; their checkboxes stay in the component tree, so the help and page tests find them (R9). "Group relationship markers in the editor gutter" stays a setting, in "Advanced", because turning it off still brings back the separate moved-code icons of [outline/13](../outline/13-moved-code-markers.md).

### Folded settings

`SettingsState.mentionHiddenUnreviewed` and `SettingsState.reviewThreadDetails` are removed; a stored value is ignored when the settings load. The outline counts hidden unreviewed changes whenever it builds the last message or the end-of-review panel, and reads review threads whenever comment marks are on (R10).

## Tests

| Requirement | Test |
| --- | --- |
| R1 to R4 | `SettingsPresetsTest` `test settings 05 R1 to R4 the buttons apply a preset to every open page, and Undo puts it back` |
| R2, R5, R6 | `SettingsPresetsTest` `test settings 05 R5 Reviewer is the defaults, Everything turns every switch on`, `test settings 05 R2 R6 a preset sets its switches and nothing else` |
| R7 to R9, R11, R13 | `SmartDiffConfigurableTest` `test settings 04 R2 R3 each page holds its settings`; `SettingsPresetsTest` `test settings 05 R8 the viewer group says how to pick the viewer`, `test settings 05 R9 the Advanced groups start collapsed` |
| R10 | `CommentMarksEditorTest` outline/29 tests; `OutlineIntegrationTest` outline/16 R20 and outline/53 R7 tests |
| R12 | `OutlineIntegrationTest` view switcher test |
