# Code labels as chips

Status: implemented, 2026-12-23; R2 amended 2026-12-24

**Description:** Each [code label](../../GLOSSARY.md#code-label) of [labels in the code](24-labels-in-the-code.md) is drawn as a small rounded chip, tinted by the kind of change, so it can't be mistaken for code or a comment. The chip names other declarations without their parameter lists, its tooltip gives the full text, and clicking it selects its row in the outline.

**Use case:** A reviewer reads `summary(Order)`, whose header line ends with `code extracted to describeItems(Order,StringBuilder)` in grey inlay text. It reads like a trailing comment, it is cut off in the narrow editor, and it can't be clicked. As a purple chip saying `code extracted to describeItems`, it stands out from the code, fits, and one click selects the row, which frames the method in both editors.

## Requirements

- **R1** A code label is drawn as a chip: a rounded fill, inset from the top and bottom of its line, with the label's text in the editor's font inside it. After the line's text the chip keeps the gap of outline/24; on a line of its own (outline/24 R15) it starts where the header's code starts.
- **R2** The chip is tinted by kind: in the color of extracted or inlined code when the row's change was extracted or inlined, else in that of the moved kind when the row is moved or its code moved, else in that of the [change kind](../../GLOSSARY.md#change-kind) of its labels ([outline/51](51-one-color-per-kind.md) R1, R3). The kind comes from the change itself, or for a row without one from the fixed start of its note (such as `extracted from ` or `code moved to `), never from a word inside a declaration's name. The fill is stronger than the kind's line color, so the chip shows on a line of its own kind, and its text has a contrast of at least 4.5:1 on it.
- **R3** The chip's text leaves out the parameter list after each name it gives, such as `describeItems` for `describeItems(Order, StringBuilder)`; a qualified name keeps its container, such as `Outer.summary`.
- **R4** Hovering the chip itself, not the gap before it, shows a tooltip with the label's full text, parameter lists included and never cut, and says that a click selects its row.
- **R5** Clicking a chip selects its row in the outline, restoring a minimized outline and closing the find field when the field hides the row, as clicking a moved-code marker does ([outline/13](13-moved-code-markers.md) R7). Like a click on the row, it scrolls both editors to the declaration and puts the caret at its first line; the press itself does not place the caret at the chip. A press in the gap between the line's end and the chip is the editor's, not a chip click.
- **R6** Everything else stays as outline/24 sets it: which declarations get a label, its words and order, the 80-character cut, one label per line, and the setting.

## Out of scope

- A click that goes to the other end of a move or an extraction instead of selecting the row.
- Shortening a chip that does not fit to its icon and first word: outline/24 R15 already moves it to a line of its own.
- Code labels in the unified diff viewer and the merge window.

## References

- [Details: design and tests](43-code-label-chips-details.md)
- [Labels in the code](24-labels-in-the-code.md), whose R8 drawing this replaces
- [Moved-code markers](13-moved-code-markers.md)
