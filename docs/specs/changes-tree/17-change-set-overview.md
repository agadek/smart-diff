# Overview of a change set by kind

Status: implemented, 2027-01-01

**Description:** One list for a whole pull request, merge request, commit or set of local changes that groups its changes by kind across files: [behaviour changes](../../GLOSSARY.md#behaviour-change) first, then moves and renames, then the other [minor changes](../../GLOSSARY.md#minor-change), then docs and imports. Each group lists its files with how many changes of that kind each has; expanding a file lists those changes by short name. It opens in a tool window of its own, and each change opens its file's diff at the [declaration](../../GLOSSARY.md#declaration).

**Use case:** A reviewer opens a fifteen-file pull request and asks what kind of change it is and where to start. The overview says `Behaviour changes 12 in 5 files`, `Moves and renames 9 in 3 files` and `Other minor changes 31 in 11 files`, with the review progress of the whole set, and under behaviour changes `OrderService.java 2 changed · 1 added`. They open the behaviour changes file by file and come back to the list after each diff.

## Requirements

- **R1** "Show Overview" in the trees' "SMART Diff" submenu opens the [overview](../../GLOSSARY.md#overview) of the tree's [change set](../../GLOSSARY.md#change-set) in the `SMART Diff Overview` tool window.
- **R2** The overview has four groups, in this order: `Behaviour changes`, `Moves and renames` (extracted, inlined, moved, renamed and usages renamed declarations, and [cross-file moves](../../GLOSSARY.md#cross-file-move)), `Other minor changes` (formatting-only, comment-only and rewrite-only ones) and `Docs and imports` (R18), each followed in grey by its count of changes and of files, such as `12 in 5 files` or `1 in 1 file`.
- **R3** *(retired: one row per change with its file's name; replaced by R19 and R20)*
- **R4** The `Behaviour changes` and `Moves and renames` groups start expanded, `Other minor changes` and `Docs and imports` start collapsed, and every file row starts collapsed.
- **R5** Double-click or Enter on a change row opens its file's diff with the declaration selected, as a declaration row of the tree does; on a file row it opens the file's diff with its first change in that group selected.
- **R6** The overview's first line shows the set's review progress as [changes-tree/16](16-change-set-total.md) R2 counts it; reviewed change rows are drawn as in the outline, and a file row is drawn reviewed when all its changes in that group that can be marked are, so an unanalyzed range does not keep it unreviewed.
- **R7** The overview follows the tree it was opened from: new summaries, new marks and a new set, such as another commit selected in the Git log, update it within 1 s, keeping its expanded groups and files and its selection where the row is still there.
- **R8** Files without a summary are listed in a last group, `Not summarized`, which starts expanded, by name with their reason, such as `generated`, `binary` or `computing…`.
- **R9** Except for R18's rows, a change with labels of two groups is in the earlier group, so a declaration that is moved and changed, in its file or to another file, is a behaviour change; an [unanalyzed](../../GLOSSARY.md#unanalyzed) range is a behaviour change.
- **R10** A cross-file move is one change, at its new place, with its `moved from` note; its removed end is not listed.
- **R11** The overview counts and lists every declaration row, [file region](../../GLOSSARY.md#file-region) row and unanalyzed range of each file's outline that has a label of its own, whatever the change type filter hides; a [container](../../GLOSSARY.md#container) shown only for its changed members is not listed, its members are, and code moved inside a declaration is not listed apart from that declaration.
- **R12** The file rows of a group are in the tree's file order, and the change rows of a file in outline order.
- **R13** A group with no changes is not shown; when every summarized file has no change, the overview says `No structural changes` above the `Not summarized` group, and while no file is summarized yet it shows only that group.
- **R14** Showing the overview from another tree replaces the one shown, and the tool window's tab names the set's kind, such as `Pull request`.
- **R15** When the tree it follows is closed, the overview says `The list of changes was closed` and keeps no rows; when the tree stops showing summaries because both summary settings are off, it says `Structural summaries are off` and keeps no rows.
- **R16** Typing in the overview searches its file and change rows by name, as in the tree, expanding the file row of a change it finds.
- **R17** The overview compares no file itself: it shows the summaries the tree already has.
- **R18** An imports row, and every change of a Markdown file ([languages/14](../languages/14-markdown.md)), is in `Docs and imports`, whatever its labels.
- **R19** Under a group, each file with changes in it has a file row: its name, with its folder in grey when two files of the group have the same name (the fewest last folders that tell them apart, such as `legacy` for `src/legacy/Cart.java` beside `src/Cart.java`), then, after a gap, in grey, its changes in that group counted by [label](../../GLOSSARY.md#label) as the tree's file row counts them, such as `2 changed · 1 added` or `2 sections changed`; an imports row shows as `imports`, with no number, after the counts.
- **R20** Expanding a file row lists its changes in that group. A change row names its declaration with the declarations that contain it, without its kind or parameters, such as `SettingsState.treeSignature`, or a renamed one as `total → sum`. It leaves out the file's top-level declaration when that declaration has the file's name, but keeps it when it is the row's own declaration; a Markdown file's headings are all kept, since the summary does not say how many top-level headings the file has. A declaration whose own name starts with `test ` leaves out that word. A row that is not a declaration keeps its outline title. Its labels and note follow, drawn as in the outline.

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
