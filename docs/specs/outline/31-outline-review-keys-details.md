# Review keys in the outline: details

Status: implemented, 2026-12-22

**Feature:** [Review keys in the outline](31-outline-review-keys.md)

## Design

### Where it plugs in

The outline's tree has no speed search (outline/18 R3), so its existing `KeyAdapter` in `OutlinePanel` already sees plain letters, and already handles Space (outline/12 R2) and Enter. `OutlineKeys` maps a key event to one of its `Key` entries; the adapter runs the entry and consumes the event. Nothing is registered in Keymap or as a custom shortcut set, so the actions' own shortcuts stay as they are (R7) and no other component gets the keys (R5).

### Running a key

- Shift+Space, J, K, C, N and Shift+N call the outline controller's methods behind `SmartDiff.MarkReviewedAndNext`, `SmartDiff.NextChange`, `SmartDiff.PreviousChange`, `SmartDiff.CommentOnChange`, `SmartDiff.NextUnresolvedComment` and `SmartDiff.PreviousUnresolvedComment`, after the same checks as each action's update, so a key does nothing where the action is hidden (R3): review navigation off, no comment marks, no pull request. The controller's review navigation continues into the next file (outline/21) as the action does. `ActionManager.tryToExecute` is not used because it runs the action only once the focus has settled, after the key event.
- E calls `OutlineController.expandDeclaration` on the selected row when `ExpandDeclaration.wouldExpand` says it would expand, the check of Expand Declaration's update.
- Shift+Space with review navigation off falls through to the Space branch, which toggles the mark (R12).
- L calls `OutlineController.toggleLater` on the selected row while the row has a change a flag can be put on, the same call the review button makes, so it flags or unflags (R2).

`OutlineKeys.of` accepts an event only without Ctrl, Alt and Meta, and with Shift exactly where the entry has it (R4). Space without Shift still toggles the reviewed mark, and Enter still jumps to the code (R11); with the setting off, Shift+Space toggles the mark as it did before.

`?` is a typed character, not a key code, so `keyTyped` handles it and keyboard layouts that put `?` elsewhere work too (R6). The popup is a `JBPopup` built from `OutlineKeys.help()`, shown in the middle of the tree through the `keysShower` test seam.

### Tooltips and the status line

`RowButtons` takes a `singleKeys` function; while it returns true, the Review Later and Comment buttons' tooltips end with `(L)` and `(C)` (R8). The status line's hint list comes from `OutlineKeys.statusHints()` while the setting is on (R9), and from Keymap as before while it is off (R11). Shift+Space is written with `KeymapUtil.getKeystrokeText`, so macOS shows `⇧Space`.

### The setting

`SmartDiffSettings.singleKeyReview`, on by default (R1). The adapter, the tooltips and the status line read it when used, and the controller's `settingsChanged` already calls `updateStatusLine`, so open outlines follow a change without comparing again (R10). It is not in the display or tree snapshots, as it changes no row.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SettingHelpTest` checks the new toggle's help like every other |
| R2, R4 | `OutlineKeysTest` (pure): each key maps to its entry; J with Ctrl, Alt or Meta, Shift+J and Space without Shift map to none |
| R2, R3, R11, R12 | `OutlineIntegrationTest`: J and K move the selection, L flags and unflags the selected row, Shift+Space marks and moves; with review navigation off K does nothing and Shift+Space toggles the mark; with the setting off L does nothing and Shift+Space only toggles the mark |
| R6 | `OutlineIntegrationTest`: typing `?` shows the popup through the seam, and its text lists Shift+Space and L |
| R8 | `RowButtonsTest`: the Review Later and Comment tooltips end with `(L)` and `(C)` while single keys are on |
| R9, R10 | `OutlineIntegrationTest`: the status line shows the single-key hints, and the Keymap shortcuts once the setting is turned off |
| R5, R7 | Manual check: typing J in the find field and in an editor types the letter, and Ctrl+Alt+Shift+Period still works |
