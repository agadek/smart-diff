# Riskiest changes first

Status: implemented, 2026-12-09; `renamed` ([relationships/04](../relationships/04-rename-grouping.md) R25) counted as quiet, 2026-12-22

**Description:** An optional order for the [structural outline](../../GLOSSARY.md#structural-outline): inside each [container](../../GLOSSARY.md#container), rows with a [behaviour change](../../GLOSSARY.md#behaviour-change) come before rows with only quieter [labels](../../GLOSSARY.md#label), such as `moved`, `formatting-only`, `rewrite-only` or `comment-only`. A setting, off by default, turns it on.

**Use case:** A reviewer opens a class where a refactoring moved six methods, reformatted three and changed the logic of one. In file order the changed method is the eighth row. With the riskiest changes first it is the first row of the class, so they read it first and can stop once only quieter rows are left.

## Requirements

- **R1** "List behaviour changes first", in the "Interface" group of the settings page, is off by default.
- **R2** While it is on, the [container tree](../../GLOSSARY.md#container-tree) lists, among the declaration and file region rows of each container, the rows with a behaviour change before the other rows.
- **R3** A row has a behaviour change when it has one of the labels `changed`, `signature changed`, `added`, `removed`, `rename candidate`, `uncertain` or `unanalyzed`.
- **R4** A row also has a behaviour change when one of the declaration or file region rows under it has one, such as a moved class with a changed method.
- **R5** Among the rows with a behaviour change, and among the other rows, file order is kept.
- **R6** The order applies inside each container and never moves a row out of its container.
- **R7** The "Formatting-only", "Uncertain" and "Unanalyzed" groups and the moved code rows keep their places after the declaration rows.
- **R8** In the [refactorings view](../../GLOSSARY.md#refactorings-view), the rows under "Other changes" follow the same order, and the relationship rows keep their order.
- **R9** "Next Change", "Previous Change" and "Mark Reviewed and Go to Next Unreviewed" step through the rows in the order shown.
- **R10** The [summary line](../../GLOSSARY.md#summary-line), the labels, the [change type filter](../../GLOSSARY.md#change-type-filter) and the [reviewed marks](../../GLOSSARY.md#reviewed-mark) are the same with the setting on and off.
- **R11** With the setting off, the outline lists rows in the order it did before this feature.
- **R12** Changing the setting updates open outlines without reopening the diff and without comparing again, and keeps the selected row selected.

## Out of scope

- A toolbar control next to the change type filter, which waits for the [usability study](06-usability-validation.md).
- Flattening the tree into one list across containers.
- The Changes tree, the review trees, Copy Structural Summary and the merge outline, which keep file order.
- Ranking behaviour changes among themselves, for example by size.

## References

- [Details: design and tests](23-riskiest-changes-first-details.md)
- [UI idea 3](../../UI-IDEAS.md#3-riskiest-changes-first)
- [Structural outline](01-structural-outline.md), [change type filter](03-change-type-filter.md), [review navigation](16-review-navigation.md), [refactorings view](../relationships/06-refactorings-view.md)
- [Settings page](../settings/01-settings-page.md) R40
