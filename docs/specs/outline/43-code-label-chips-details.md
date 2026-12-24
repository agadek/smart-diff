# Code labels as chips: details

Status: implemented, 2026-12-23

**Feature:** [Code labels as chips](43-code-label-chips.md)

## Design

### Drawing (R1, R2)

`CodeLabelRenderer` and `CodeLabelBlockRenderer` keep their inlays and their places from outline/24. Both draw through `CodeLabelRenderer.draw`, which fills a rounded rectangle of the line's height less one scaled pixel at the top and bottom, with an 8-pixel arc, and draws the text 5 scaled pixels in from its left edge. `chipWidth` is the text's width plus both paddings. After the line's text, the inlay's width is the two-space gap plus the chip, and `fits` (outline/24 R15) decides with that width.

`CodeLabelKind` names the change kind a chip is tinted by, or none for `LINK`, extracted or inlined code, which has the key "Extracted or inlined code" ([outline/51](51-one-color-per-kind-details.md)). The fill is `WordColor.of` that key's color at a contrast of 10, read from the editor's own scheme, and the text is `ReadableColor.of` the fill at 4.5:1. `CodeLabels.kind(row)` picks `LINK` when the row's node has `extractedFrom`, `extractedTo`, `inlinedFrom` or `inlinedInto`, then `MOVE` for the `moved` tag or a node with `codeMovedTo`, then the kind of the row's labels as in outline/41 R4, a kind that needs reading first; a row without a node is judged by its note's fixed start (`extracted from `, `code extracted to `, `code inlined from `, `inlined into ` for `LINK`; `code moved to `, `moved code `, `moved unchanged `, `moved with `, `from ` for `MOVE`) (R2). `CodeLabels.onChip` starts the chip after `CodeLabelRenderer.gap`, or after a block label's indent, and both the click and the tooltip check it (R4, R5).

### Text (R3, R4)

`CodeLabels.fullText(row)` is outline/24's text before the cut. `CodeLabels.text(row)` removes from it every parenthesised list right after a name, a `>` or a `]`, one nesting level deep, and then cuts at 80 characters (R3; outline/24 R7). Each `CodeLabelTarget` carries its `kind`, its `fullText` and the `OutlinePath` of its row in the container tree.

A mouse motion listener on both editors shows an `IdeTooltip` with `tooltipText(target)` while the pointer is over a chip, and hides it when the pointer leaves the chip or the editor, or when the labels are replaced (R4).

### Click (R5)

A mouse listener on both editors handles a press on a chip's inlay: `click(inlay)` passes the target's path to `OutlineController.revealFromMarker`, the moved-code marker's path to the row, and consumes the event, so the editor does not also place the caret where the chip was pressed. Selecting the row scrolls both editors to it as a row click does, which puts the caret at the declaration's first line (R5). The listeners are added with the labels' width listener and removed with it, so an editor without labels has none.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `CodeLabelsEditorTest` `test outline 43 R1 R2 a chip is wider than its text by its padding and has its kind`; `CodeLabelsTest` `test outline 43 R2 a chip is tinted by the kind of change`, `test outline 43 R2 a name in a note does not decide the tint` |
| R2 | Manual check: the README demo diff in the light and dark themes and at 200 % scale |
| R3, R4 | `CodeLabelsTest` `test outline 43 R3 R4 the chip drops parameter lists and the tooltip keeps them` |
| R5 | `CodeLabelsEditorTest` `test outline 43 R5 clicking a chip selects its row and goes to it`; `test outline 43 R5 a press in the gap before a chip is not a chip click`; `CodeLabelsTest` `test outline 43 R5 a chip knows its row` |
| R6 | The outline/24 tests, unchanged apart from comparing targets without their paths |
