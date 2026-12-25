# Overview of a change set by kind

Status: proposed, 2026-12-25

**Description:** One list for a whole pull request, merge request or commit that groups its changes by kind across files: behaviour changes first, then moves and renames, then [minor changes](../../GLOSSARY.md#minor-change), each row opening its file's diff at the [declaration](../../GLOSSARY.md#declaration).

**Use case:** A reviewer opens a fifteen-file pull request and asks what kind of change it is and where to start. The overview says `Behaviour changes · 12`, `Moves and renames · 9` and `Minor · 31`, with the review progress of the whole set, and they start with the behaviour changes.

## Requirements

- **R1** "Show Overview" in the trees' "SMART Diff" submenu opens the overview of the tree's [change set](../../GLOSSARY.md#change-set).
- **R2** The overview has three groups, in this order: `Behaviour changes` (changed, added and removed declarations), `Moves and renames` (moved, renamed and extracted ones), and `Minor` (formatting-only, comment-only and rewrite-only ones), each with its count.
- **R3** A row names its declaration with its file, such as `OrderService.total(Order)`, and its [label](../../GLOSSARY.md#label), drawn as in the outline.
- **R4** The `Minor` group starts collapsed to one row that counts its changes and files.
- **R5** Double-click or Enter on a row opens its file's diff with the declaration selected, as a declaration row of the tree does.
- **R6** The overview's header shows the set's review progress as [changes-tree/16](16-change-set-total.md) R2 counts it, and reviewed rows are shown as in the outline.
- **R7** The overview follows the tree: new summaries and new marks update it.
- **R8** Files the tree does not summarize are listed at the end, by name, with their reason.

## Out of scope

- Reviewing in the overview itself, beyond showing the marks.
- Change sets larger than the trees' limit of 500 files.

## References

- [Details: design and open questions](17-change-set-overview-details.md)
- [UI ideas, idea 5](../../UI-IDEAS.md#5-overview-by-change-type-across-files)
- [Total in the review trees](16-change-set-total.md)
