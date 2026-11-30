# Find in the outline

Status: implemented, 2026-11-30; R16 is checked once [review navigation](16-review-navigation.md) is merged too

**Description:** The platform's Find shortcut, pressed in the [structural outline](../../GLOSSARY.md#structural-outline), opens a find field that keeps only the rows whose text matches and the rows above them, highlights the matches and closes with Esc. A setting turns it off.

**Use case:** A reviewer reads a diff with forty changed declarations and wants the one about TLS. They press Ctrl+F in the outline, type `tls`, and the outline shows the three matching rows, ready to step through.

## Requirements

- **R1** "Find in the outline" on the settings page is on by default.
- **R2** While it is on, the Find action's shortcut with the focus in the outline opens a find field at the top of the outline.
- **R3** Typing in the outline tree does not open the find field.
- **R4** While the field has text, the outline shows only rows whose title or labels match it, and the rows above them.
- **R5** Matching ignores case and also matches camel-case initials.
- **R6** The matching parts of each row are highlighted.
- **R7** The field shows how many rows match.
- **R8** Up and Down in the field select the previous or next matching row and show it in the editors as a click does.
- **R9** Enter moves the focus to the outline with the selected row kept.
- **R10** Esc clears and closes the field and shows every row again, with the selection kept.
- **R11** The find text never changes the [summary line](../../GLOSSARY.md#summary-line), the [change type filter](../../GLOSSARY.md#change-type-filter) or Hide Reviewed.
- **R12** When the outline gets a new result while the field is open, the find text applies to the new rows.
- **R13** The field works the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view).
- **R14** With the setting off, the Find shortcut in the outline does what it did before this feature and no field exists.
- **R15** Changing the setting updates open outlines without reopening the diff and without comparing again.
- **R16** Review navigation's actions step through the rows the field leaves shown ([outline/16](16-review-navigation.md) R16).
- **R17** Hiding or minimising the outline closes the field.
- **R18** Following the caret never selects a row the field hides, and a click on a marker of a hidden row closes the field and selects the row.

## Out of scope

- Searching the code in the editors.
- Searching across files or in the Changes tree.
- The merge outline.

## References

- [Details: design and tests](18-find-in-outline-details.md)
- [Change type filter](03-change-type-filter.md), [reviewed marks](12-reviewed-marks.md) R2, [outline caret follow](07-outline-caret-follow.md)
- [Settings page](../settings/01-settings-page.md) R32
- [Product scope](../README.md#product-scope) P8
