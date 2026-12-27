# Kind of change and reviewed mark in code labels: details

Status: implemented, 2026-12-27

**Feature:** [Kind of change and reviewed mark in code labels](58-kind-and-reviewed-in-code-labels.md)

## Design

### Targets (R1, R3)

`CodeLabels.targets(items)` now also takes a declaration row whose only labels are those the diff colours show, and a row with the reviewed mark: a row is taken when `CodeLabels.framedText(item)` is not empty or `item.reviewed` is set, and it has a range. Each `CodeLabelTarget` carries, besides outline/24's `text` and `fullText`:

- `framedText`: every tag of the row in the outline's order, then its note, without parameter lists and cut to 80 characters like `text`; and `framedFullText`, the same in full, for the tooltip (R1, R5).
- `reviewed`: the row's `reviewed` flag, true only when every markable node of the row and its children is reviewed (outline/12 R5) (R3).

`target.text(framed)` gives `framedText` or `text`, and `target.showsAnything(framed)` says whether the target has a label or a `reviewed` chip to show. A row with neither is still left out, so a container shown only for its children still gets nothing.

### The framed declaration (R1, R2)

`OutlineNavigator` takes an `onFramed` callback. `select(item)` calls it with the item, or null for no item, right after it removes the old highlighters and before it scrolls; `clear()` calls it with null. `OutlineController` passes `codeLabels.frame(item)`.

`CodeLabels.frame(item)` treats a group or a row without a range as no frame, keeps the framed row's old and new ranges and, when they change while labels are shown, places the labels again with the kept targets. A target is framed when both its ranges equal the kept ones, so the match survives the refactorings view, whose rows are rebuilt from the same result, and a new result for the same text. Placing the labels before the navigator scrolls keeps the scroll right when the framed label goes on a line of its own (outline/24 R15) and adds a block inlay above the header.

### Placing and drawing (R3, R4, R6)

`CodeLabels.add` skips a target that shows nothing before it claims its line, so a declaration with nothing to show leaves the line to the next one listed (R6). `CodeLabelRenderer` and `CodeLabelBlockRenderer` read the target's `reviewed` flag: `CodeLabelRenderer.chipsWidth` is the label's chip, when it has text, plus 4 scaled pixels and a chip for `reviewed`; `drawAll` draws the label's chip in its kind's tint and then the `reviewed` chip in `CodeLabelKind.QUIET`'s tint (R4). The R15 width check uses the width of both chips, so they move to a line of their own together. The whole inlay after the gap counts as the chip for clicks and the tooltip, as before.

### Tooltip (R5)

`CodeLabels.tooltipText(target, framed)` joins `framedFullText` or `fullText`, when not empty, and `reviewed`, when the target has that chip, with `, `, then adds outline/43's click hint.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R5 | `CodeLabelsTest` `test outline 58 R1 a framed declaration's label also names the kinds the diff colours show` |
| R1, R2 | `CodeLabelsEditorTest` `test outline 58 R1 R2 the framed declaration's label names its kind until the frame leaves it` |
| R3, R5 | `CodeLabelsTest` `test outline 58 R3 a reviewed declaration gets a reviewed chip` |
| R3, R4 | `CodeLabelsEditorTest` `test outline 58 R3 a reviewed declaration gets a reviewed chip` |
| R6 | The outline/24 and outline/43 tests, unchanged apart from the new target fields |
| R4 | Manual check: a reviewed method in the light and dark themes shows a grey `reviewed` chip that reads on its faded line |
