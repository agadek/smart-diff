# Consistent action names: details

Status: implemented, 2026-12-22

**Feature:** [Consistent action names](34-consistent-action-names.md)

## Design

The names are changed in the action's registration (`plugin.xml` for `SmartDiff.MarkReviewedAndNext`, `OutlinePanel.minimiseAction` for Minimize) and in every string and spec that quotes them (R1, R2). Code identifiers such as `outlineMinimised` and `setMinimised` keep their spelling: the setting's stored name is part of the saved state, and renaming the code would change no text a user sees (R3). The Insert Refactorings icon is `icons/insertRefactorings.svg` with an `_dark` variant, which the platform picks for dark themes, drawn on the 16 px grid of `smartDiffViewer.svg` (R4).

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `OutlineIntegrationTest` outline/15 toolbar tests list "Minimize" |
| R2 | `OutlineIntegrationTest` `test outline 16 R12 R13 the status line shows progress and shortcuts` reads the status line with the new name |
| R3 | `SmartDiffSettingsTest` `test outline 02 R14 the minimised state is stored`; `OutlineIntegrationTest` `test outline 16 R7 R8 the actions are registered and their shortcuts do not clash` |
| R4 | `RefactoringsActionsTest` `test outline 34 R4 Insert Refactorings has the plugin's own icon` |
