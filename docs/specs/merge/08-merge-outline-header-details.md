# Merge outline header and filter: details

Status: implemented, 2026-12-25; R19 implemented 2026-12-31

Feature: [Merge outline header and filter](08-merge-outline-header.md)

## Design

### The merge filter (R1 to R5)

`SmartDiffSettings` gains `mergeHiddenChangeTypes`, stored as comma-separated `ChangeType` names like `hiddenChangeTypes`, empty by default. Nothing migrates the shared filter into it, so an upgrade starts with nothing hidden in merges (R1). `clearFilter()` and the presets (settings/05) touch only the shared filter, and the merge outline reads only its own (R2). `MergeOutlineController.setHidden` writes `mergeHiddenChangeTypes`; it still publishes `SmartDiffSettings.CHANGED`, so other merge outlines rebuild, while two-sided outlines and the Changes tree compare their own snapshot and stay as they are.

`MergeOutlineController.clearFilter()` empties `mergeHiddenChangeTypes` and sets `mergeHideBothSides` to false (R4). The panel's filter group is named `SMART Diff Filter`, starts with a `Separator("Hide Change Types")`, then the type entries, the "Changed on both sides" entry and, after a separator, `Clear Filter` (R3). Its `update` sets `DotIcon.FILTER` and the tooltip `SMART Diff Filter: some changes are hidden` while either part of the filter is on (R5), as the outline's filter does (outline/32 R4).

### Header (R6 to R10)

The header's first row holds the summary label and, after it, two `ActionLink`s in a `FlowLayout` line: `Show all` while `hiddenCount > 0` (R6), and `N note(s)` while the controller has warnings (R8). The model's summary already ends with `N hidden`; the panel adds ` · ` before the link. The notes are the former banner's parts, kept in `MergeOutlineState.Shown.notes` (a list); the link's tooltip and accessible name join them with `; `, and a click shows a balloon (`JBPopupFactory.createHtmlTextBalloonBuilder`, `MessageType.WARNING`) under the link (R9).

The empty text "The filter hides every change" gets the secondary text `Clear Filter` as a link through `StatusText.appendSecondaryText` (R7).

The toolbar gains a legend action built like `OutlinePanel.legendAction`: `DotIcon.HELP` while `labelLegendHintShown` is false, `LabelLegend.popup` under the button, `labelLegendHintShown = true` after opening, hidden while `labelLegend` is off (R10).

### Side names (R11 to R16)

`MergeOutlineItem` gains `sideNames: Boolean = true`. `MergeOutlineModel.grouped` builds the rows of every group with `sideNames = false`; the "Changed on both sides" and `Conflicts` headings get ` · <left> | <right>` with the sides' display names (R11). `appendMergeItem` draws a row without side names as the left value (or `–`), ` | `, the right value (or `–`) when the row is in a two-sided group, and only the present side's value otherwise (R12 to R14). `MergeOutlineItem.twoSided` says which: true for the both-sides and `Conflicts` groups.

`label` and `accessibleName` keep the names, so screen readers and tests that read them are unchanged (R15). The renderer's tooltip for a row without names is `rowTooltip`: each present side as `<full title>: <value>`, joined with ` · `. The container tree and three-sided diffs in the container layout build rows with `sideNames = true` (R16). The base-mismatch lists set `sideNames = false`, since their headings name the side (R14).

### Frame colour (R17)

`SMARTDIFF_SELECTION_FRAME`'s effect colour in the bundled schemes becomes the platform's accent blue: `#3574f0` in Default, `#548af7` in Dark and Darcula, `#1aebff` in High contrast. Users who changed the colour keep theirs. The merge window's conflicts and `changed since review` keep their orange and amber.

### Header layout (R18)

`MergeOutlinePanel`'s header uses `HeaderLayout`: the summary line and the buttons share one row when the summary line's preferred width and the buttons' fit the header's width; otherwise the buttons keep the first row on the right and the summary line takes the next row across the whole width. The conflict line stays under both. Before, the summary line was the center of a `BorderLayout` and a long one was cut off under the buttons.

### Hide button (R19)

`MergeOutlinePanel.hideAction`, a `DumbAwareAction` "Hide" with `AllIcons.General.HideToolWindow`, is the toolbar's last action, after `OpenSmartDiffSettingsAction`, as `OutlinePanel.hideAction` is in the two-sided outline. It calls `MergeOutlineController.setOutlineVisible(false)`, the outline toggle's own path, so the toggle shows the outline again. The merge outline has no overflow menu, so Hide is a plain button.

## Tests

| Test | Checks |
| --- | --- |
| `MergeOutlineModelTest` | R11 to R16: headings with both names, rows built without names, tooltips, container tree with names |
| `MergeOutlineIntegrationTest` | R1, R2 (shared filter leaves the merge outline as it is), R4, R6 (`Show all` clears, ` · ` before the notes link), R7 (empty text and its `Clear Filter` link, which clears the merge filter), R8, R9 (notes link instead of a banner), R12 to R14 (rows drawn through `appendMergeItem`: `changed | changed`, `–` for an empty side, no side name in one-side and base-mismatch rows) |
| `SmartDiffSettingsTest` | R1, R2: `mergeHiddenChangeTypes` defaults to empty and survives `clearFilter` |
| `MergeOutlineIntegrationTest` `test merge 08 R19 the Hide button ends the toolbar and hides the outline` | R19: in a three-sided diff and the merge window, Hide is the toolbar's last action, has the Hide icon, and turns the outline off and out of the window |
| `MergeHeaderLayoutTest` | R18: a summary that fits shares the row with the buttons; a longer one goes below them, full width, and the header grows by its height |
| Manual check | R3, R5, R10 menu and dots; R17 frame colour in Light, Darcula and High contrast |
