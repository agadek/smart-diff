# Overview of a change set by kind

Status: implemented, 2027-01-01

**Description:** One list for a whole pull request, merge request, commit or set of local changes that groups its changes by kind across files: [behaviour changes](../../GLOSSARY.md#behaviour-change) first, then moves and renames, then the other [minor changes](../../GLOSSARY.md#minor-change). It opens in a tool window of its own, and each row opens its file's diff at the [declaration](../../GLOSSARY.md#declaration).

**Use case:** A reviewer opens a fifteen-file pull request and asks what kind of change it is and where to start. The overview says `Behaviour changes 12`, `Moves and renames 9` and `Other minor changes 31 in 11 files`, with the review progress of the whole set. They open the behaviour changes one by one and come back to the list after each diff.

## Requirements

- **R1** "Show Overview" in the trees' "SMART Diff" submenu opens the [overview](../../GLOSSARY.md#overview) of the tree's [change set](../../GLOSSARY.md#change-set) in the `SMART Diff Overview` tool window.
- **R2** The overview has three groups, in this order: `Behaviour changes`, `Moves and renames` (extracted, inlined, moved, renamed and usages renamed declarations, and [cross-file moves](../../GLOSSARY.md#cross-file-move)), and `Other minor changes` (formatting-only, comment-only and rewrite-only ones), each followed in grey by its count of rows.
- **R3** A row names its declaration with the declarations that contain it and without its kind, such as `OrderService.total(Order)`, or a renamed one as `OrderService.total → sum(Order)`, then shows its [labels](../../GLOSSARY.md#label) and note drawn as in the outline, then its file's name in grey.
- **R4** The `Other minor changes` group starts collapsed, and its count reads `N in F files`; the other groups start expanded.
- **R5** Double-click or Enter on a row opens its file's diff with the declaration selected, as a declaration row of the tree does.
- **R6** The overview's first line shows the set's review progress as [changes-tree/16](16-change-set-total.md) R2 counts it, and reviewed rows are drawn as in the outline.
- **R7** The overview follows the tree it was opened from: new summaries, new marks and a new set, such as another commit selected in the Git log, update it within 1 s, keeping its expanded groups and its selection where the row is still there.
- **R8** Files without a summary are listed in a last group, `Not summarized`, by name with their reason, such as `generated`, `binary` or `computing…`.
- **R9** A row with labels of two groups is in the earlier group, so a declaration that is moved and changed, in its file or to another file, is a behaviour change; an [unanalyzed](../../GLOSSARY.md#unanalyzed) range is a behaviour change.
- **R10** A cross-file move is one row, at its new place, with its `moved from` note; its removed end is not listed.
- **R11** The overview lists every declaration row, [file region](../../GLOSSARY.md#file-region) row and unanalyzed range of each file's outline that has a label of its own, whatever the change type filter hides; a [container](../../GLOSSARY.md#container) shown only for its changed members is not listed, its members are, and code moved inside a declaration is not listed apart from that declaration.
- **R12** The rows of a group are in the tree's file order, and in outline order within a file.
- **R13** A group with no rows is not shown; when every summarized file has no change, the overview says `No structural changes` above the `Not summarized` group, and while no file is summarized yet it shows only that group.
- **R14** Showing the overview from another tree replaces the one shown, and the tool window's tab names the set's kind, such as `Pull request`.
- **R15** When the tree it follows is closed, the overview says `The list of changes was closed` and keeps no rows; when the tree stops showing summaries because both summary settings are off, it says `Structural summaries are off` and keeps no rows.
- **R16** Typing in the overview searches its rows by name, as in the tree.
- **R17** The overview compares no file itself: it shows the summaries the tree already has.

## Out of scope

- Marking rows reviewed or for later in the overview itself.
- Change sets larger than the trees' limit of 500 files; the files past it are not listed.
- Three-way merges and three-sided diffs.
- Grouping several moves from one class into one row ([roadmap](../../ROADMAP.md#code-moved-or-extracted-to-another-file)).

## References

- [Details: design and tests](17-change-set-overview-details.md)
- [Total in the review trees](16-change-set-total.md)
- [A SMART Diff submenu in the trees' context menus](13-smart-diff-submenu.md) R2
- [Moves across files](../relationships/09-moves-across-files.md)
