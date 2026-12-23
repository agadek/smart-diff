# Hide and show the key hints: details

Status: implemented, 2026-12-23

**Feature:** [Hide and show the key hints](35-key-hints-toggle.md)

## Design

### The setting

`SmartDiffSettings.showKeyHints`, on by default (R1). It is a display setting: it is not in the analysis or tree signatures, so changing it compares nothing again (R7). The settings page binds it on the "Review" page after "Single-key review shortcuts in the outline", enabled only while "Review navigation in the outline" is selected (R8).

### The status line

`OutlinePanel.updateStatusLine` leaves the hint list empty while the setting is off (R2), and builds it as before while it is on (R9). The line is visible only while its text is not empty, so a line with no progress and no hints takes no room. `showStatusMessage` asks whether the outline has a status line at all (review navigation on and a change shown), not whether the label is visible, so a message still shows in the line, and the line hides again when the message's timer ends (R2).

### Switching it

`OutlinePanel.setShowKeyHints` stores the setting and publishes `SmartDiffSettings.CHANGED`; each open outline's controller already calls `updateStatusLine` from `settingsChanged`, so every outline follows (R7). The settings page publishes the same event when applied.

- `showKeyHintsAction`, a `DumbAwareToggleAction` named "Show Key Hints", sits in the compact header's More menu after "SMART Diff Settings" (R4) and is the only entry of a `PopupHandler` menu on the status line label (R5). Its update hides it while review navigation is off (R8).
- The `?` popup's content is the key table with a `HyperlinkLabel` under it, shown only while review navigation is on (R8). Its text follows the setting when the popup opens; a click switches the setting and cancels the popup (R6).

Nothing touches `OutlineKeys` or Keymap, so the keys and shortcuts work as before (R3).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R7 | `SmartDiffSettingsTest`: on by default, a stored false value is read back, and a change moves neither revision |
| R1, R8 | `SmartDiffConfigurableTest`: the checkbox follows "Single-key review shortcuts in the outline" on the Review page, is disabled while review navigation is off, and applying stores it; `SettingHelpTest` checks its help like every other toggle |
| R2, R3, R4, R7, R9 | `OutlineIntegrationTest`: with the hints on the line shows them; unticking `showKeyHintsAction` hides them in an open outline, the line keeps the progress once a change is marked, a status message still shows, and J still moves the selection |
| R6 | `OutlineIntegrationTest`: the `?` popup's link reads "Hide key hints", a click hides the hints and closes the popup, and the next popup's link reads "Show key hints" |
| R5 | Manual check: a right-click on the status line opens a menu with "Show Key Hints" ticked |
