# Reviewed code fades in the editors: details

Status: implemented, 2026-12-23

**Feature:** [Reviewed code fades in the editors](37-reviewed-code-fades.md)

## Design

### Which rows fade

`OutlineController.showResult` builds the [container tree](../../GLOSSARY.md#container-tree) without the filter and without "Hide Reviewed" whenever folding (outline/25) or fading needs it, so a row hidden in the outline still fades (R5). `ReviewedFades.targets` walks it: a `CHANGE`, `FILE_REGION` or `CODE_MOVE` row with `reviewed` set and a range is taken whole and its children are skipped, and every other row, groups included, is walked into (R2, R4). `OutlineItem.reviewed` is already true only when every markable node of the row and its children is reviewed (outline/12 R5), so a container fades only when everything inside it is reviewed.

The tree is built only while the setting is on and at least one change of the file is reviewed (R10).

### Drawing

`ReviewedFades` adds one `RangeHighlighter` per side and row to the editor's markup model, from the row's first character that is not whitespace to its end:

- The key "Reviewed code" (`SMARTDIFF_REVIEWED_CODE`, [outline/51](51-one-color-per-kind.md) R8), a foreground colour only, at `HighlighterLayer.SELECTION - 1`. It is above the syntax and diff layers, so the text turns grey, and below the selection, so a selection keeps its own colours. No background is set, so the diff's fill stays (R6).
- A `GutterIconRenderer` with `AllIcons.Actions.Checked`, aligned right, so it sits next to the line numbers and apart from the moved-code and relationship markers on the left. Its tooltip is `<row title>: reviewed` (R3).

`show` replaces every highlighter it added before, and `clear` removes them, so nothing else in the editors changes (R6, R10).

### When it updates

- Marking and unmarking go through `rebuild()`, which calls `showResult` with the kept result: no new comparison (R7).
- The setting is in the controller's display snapshot, so a change rebuilds from the kept result (R8).
- `documentChanged`, `show` of any other state, `hideOutline` and `dispose` clear the fades next to the review buttons (R9).

### Edge cases

- **A reviewed row on one side only,** such as an added method: only its side has a range, so only that editor fades.
- **A reviewed container with a member that is not reviewed:** the container is not shown reviewed, so only its reviewed members fade (R4).
- **A line with a moved-code or relationship marker:** no check mark; the marker says it ([outline/54](54-one-key-per-action-details.md)).
- **Two rows on the same first line:** the first gets the check mark, as a line has one icon at most (outline/54 R13).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R8 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` page order; `SettingHelpTest` checks the toggle's help like every other |
| R2, R4 | `ReviewedFadesTest` (pure): a reviewed container is one target; a reviewed member of a container that is not reviewed is its own target; groups are walked into; rows that are not reviewed give none |
| R2, R3, R5, R7, R9, R10 | `EditorReviewButtonsTest` editor tests: marking a method fades its range on both sides with a check mark and the grey foreground; "Hide Reviewed" keeps the fade; unmarking removes it without a new comparison; the setting off removes it; hiding the outline removes it |
| R6 | Manual check in light and dark themes with the README demo project |
