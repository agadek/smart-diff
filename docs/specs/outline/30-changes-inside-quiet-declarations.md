# Changes inside quiet declarations

Status: implemented, 2026-12-22; R2 includes `renamed` ([relationships/04](../relationships/04-rename-grouping.md) R25), 2026-12-22; R1 renamed from "quiet" to "minor", implemented 2026-12-24

**Description:** A declaration whose own labels are all minor, such as a class that was only reformatted, and that holds changed, added or removed declarations ends its row with their number, such as `formatting-only, 7 changes inside`, in the outline, the Changes tree and the review trees. A setting turns it off.

**Use case:** A reviewer skims the Commit tool window. `class OrderService  formatting-only` is collapsed, so it reads as safe to skip, although seven of its methods changed, were added or were removed. With this feature the row says `formatting-only, 7 changes inside`, and the reviewer opens it.

## Requirements

- **R1** "Show changes inside minor declarations" in the "Interface" group of the settings page is on by default.
- **R2** While it is on, a declaration row whose every [label](../../GLOSSARY.md#label) is `formatting-only`, `comment-only`, `rewrite-only`, `moved`, `renamed`, `rename candidate` or `usages renamed` gets a count of the changes inside it.
- **R3** The count is the number of rows under the declaration, at any depth, with the label `changed`, `signature changed`, `added` or `removed`.
- **R4** The count follows the row's own labels, in the color of `changed`, as `1 change inside` or `N changes inside`.
- **R5** A declaration with no such row inside it, or with a label that is not minor, gets no count.
- **R6** A row hidden by the change type filter, by "Hide Reviewed" or by another filter of the view does not count.
- **R7** Changing the setting updates open outlines and trees without comparing any file again.
- **R8** Find in the outline matches the count's text.
- **R9** With the setting off, the outline and the trees are the same as before this feature.

## Out of scope

- "Copy Structural Summary", which lists every changed row under its declaration.
- The summary line, which already counts every change of the file.
- The merge outline.

## References

- [Details: design and tests](30-changes-inside-quiet-declarations-details.md)
- [Structural outline](01-structural-outline.md) R8, R13
- [Change labels](../declarations/06-change-labels.md)
- [Settings page](../settings/01-settings-page.md) R47
