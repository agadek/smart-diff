# Labels in the code

Status: implemented, 2026-12-13; R15 implemented 2026-12-22; R8 drawn as a chip by [code labels as chips](43-code-label-chips.md), 2026-12-23; R2 and R4 amended by [kind of change and reviewed mark in code labels](58-kind-and-reviewed-in-code-labels.md), 2026-12-27

**Description:** Each [declaration](../../GLOSSARY.md#declaration) whose outline row has a quieter [label](../../GLOSSARY.md#label), such as `moved`, `formatting-only` or `rename candidate`, or a note such as `extracted from summary`, gets a [code label](../../GLOSSARY.md#code-label) with the same words at the end of its header line in each editor of the diff. A setting turns it off.

**Use case:** A reviewer scrolls through a long file in the diff instead of the outline. The diff colours show that a method's lines differ, but not that the method was only moved or only reformatted. With code labels the method's header line ends with `moved` or `formatting-only`, so the reviewer knows what they are reading without looking at the outline.

## Requirements

- **R1** "Show change labels in the editors", in the "Interface" group of the settings page, is on by default.
- **R2** While it is on, each declaration row of the [container tree](../../GLOSSARY.md#container-tree) that the [change type filter](../../GLOSSARY.md#change-type-filter) shows has a code label when the row has a label other than `changed`, `signature changed`, `added` and `removed`, or a note; outline/58 R1 adds the framed declaration.
- **R3** The code label shows those labels and then the row's note, in the outline's wording and order, separated by commas.
- **R4** The code label leaves out `changed`, `signature changed`, `added`, `removed` and the `reviewed` mark, except for the framed declaration and the `reviewed` chip of [outline/58](58-kind-and-reviewed-in-code-labels.md) R1, R3.
- **R5** The code label is at the end of the line with the declaration's name, after any doc comment or annotation above it, in each editor where the declaration has a range; when the name is not found outside comments, it is at the end of the range's first line.
- **R6** A line has at most one code label: when two declarations start on it, the one listed first in the container tree keeps its label.
- **R7** A code label longer than 80 characters is cut to 79 characters and `…`.
- **R8** The code label is drawn as a chip ([outline/43](43-code-label-chips.md) R1, R2), after the line's text or above it (R15), and cannot be selected, copied or edited; the document and the line numbers stay the same.
- **R9** The code label is readable in light and dark themes and on high-density screens.
- **R10** In the [refactorings view](../../GLOSSARY.md#refactorings-view) the code labels are those of the container tree, with the same filter.
- **R11** An edit in either editor removes the code labels until the next comparison shows its result.
- **R12** The [relationship markers](../../GLOSSARY.md#relationship-marker), the [moved-code markers](../../GLOSSARY.md#moved-code-marker) and the diff's own highlights are the same with the setting on and off.
- **R13** With the setting off, the editors are the same as before this feature.
- **R14** Changing the setting updates open diffs without comparing again.
- **R15** A code label that would run past the visible width of its editor is shown whole on a line of its own above the header line, indented as the header's code, and goes back after the line's text when the editor is wide enough again.

## Out of scope

- Folding moved, renamed and formatting-only declarations in the editors, the second step of the roadmap item: [fold quiet declarations](25-fold-quiet-declarations.md).
- The unified diff viewer, the merge window and three-sided diffs.
- Clicking a code label, and a tooltip on it: added by [code labels as chips](43-code-label-chips.md).

## References

- [Details: design and tests](24-labels-in-the-code-details.md)
- [Structural outline](01-structural-outline.md), [change type filter](03-change-type-filter.md), [relationship gutter marker](19-relationship-gutter-marker.md), [moved-code markers](13-moved-code-markers.md)
- [Settings page](../settings/01-settings-page.md) R41
