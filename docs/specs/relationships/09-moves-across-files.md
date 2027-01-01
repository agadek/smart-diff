# Moves across files

Status: implemented, 2026-12-04; R26 added 2026-12-24; R7 extended by relationships/14, proposed 2027-01-01

**Description:** Links a [declaration](../../GLOSSARY.md#declaration) removed from one file of a [change set](../../GLOSSARY.md#change-set) to the same declaration added in another file of it, as a [cross-file move](../../GLOSSARY.md#cross-file-move). Both rows say where the code went or came from, lead to the other file's diff, and offer "Compare with Original", a side-by-side preview of the old and the new code. A setting turns it off.

**Use case:** A reviewer reads a commit that moves `findByCustomer` from `OrderService.java` to a new `OrderRepository.java`. Today the outline of `OrderService.java` shows a removed method and the outline of `OrderRepository.java` an added one, with nothing linking them. With this feature the removed row says `moved to OrderRepository.java`, the added row says `moved from OrderService.java`, and "Compare with Original" shows in one popup that the method came over unchanged.

## Requirements

- **R1** "Link code moved or extracted to another file" on the settings page is on by default.
- **R2** While it is on, a diff of a file in a change set compares the removed declarations of every analyzed file of the change set with the added declarations of every other analyzed file of it, not only with the files open in the diff window.
- **R3** The change set of a diff opened from the [Changes tree](../../GLOSSARY.md#changes-tree) or a [review tree](../../GLOSSARY.md#review-tree) is every file that tree shows, at most 500 files.
- **R4** The change set of a diff of a local change opened elsewhere is the files of the local change list that holds it, at most 500 files.
- **R5** A diff that is in no change set shows no cross-file moves.
- **R6** A removed declaration and an added declaration in two different files are a cross-file move when they have the same [kind](../../GLOSSARY.md#kind), name, [signature](../../GLOSSARY.md#signature) and receiver, and at least 70% of their tokens are the same.
- **R7** A declaration is not part of a cross-file move when another removed or added declaration of the change set has the same kind, name, signature and receiver, unless [pull up and push down](14-pull-up-and-push-down.md) R4 or R5 links it.
- **R8** A declaration of fewer than 10 tokens is never part of a cross-file move.
- **R9** A declaration inside a container that is part of a cross-file move is not matched on its own.
- **R10** The removed declaration keeps its `removed` [label](../../GLOSSARY.md#label) and gets the note `moved to <file>`; [relationships/11](11-edits-in-moved-code.md) adds whether the code changed.
- **R11** The added declaration keeps its `added` label and gets the note `moved from <file>`; [relationships/11](11-edits-in-moved-code.md) adds whether the code changed.
- **R12** The note names the other file by its name, or by its path when another file of the change set has the same name.
- **R13** The Changes tree's and the review trees' declaration rows show the same notes.
- **R14** "Go to Moved Declaration" in the row's context menu opens the other file's diff with the other declaration selected in its outline.
- **R15** "Compare with Original" in the row's context menu opens a popup with a side-by-side diff of the removed declaration on the left and the added declaration on the right.
- **R16** Each side of the popup is titled with its file name and the declaration's lines in that file.
- **R17** A cross-file move whose code came over unchanged shows no difference in the popup.
- **R18** The popup's "Open in Diff Window" button shows the same comparison in a diff window.
- **R19** "Go to Moved Declaration" and "Compare with Original" work the same from the removed and from the added declaration.
- **R20** While "Group relationship markers in the editor gutter" is on, a declaration that is part of a cross-file move has a [relationship marker](../../GLOSSARY.md#relationship-marker) on its side, which lists the move with its note.
- **R21** Choosing a cross-file move from that marker offers "Go to Moved Declaration" and "Compare with Original".
- **R22** The outline shows its rows without waiting for the other files, and adds the notes when their analysis is ready.
- **R23** A cross-file move never changes a file's comparison result, its relationships, its summary line or its [reviewed marks](../../GLOSSARY.md#reviewed-mark).
- **R24** With the setting off, the outline, the editors and the trees are the same as before this feature.
- **R25** Changing the setting updates open outlines without comparing their file again.
- **R26** A diff of one file of a change that is in no change set (R5), such as one from a file's history, says `One file: moves to other files not shown` under the outline's summary while a removed or added declaration has at least 10 tokens and the setting is on, with a tooltip that says where such moves show; there is no note when the diff may come from a tree that does not record all its changes, because its summaries are off or it has 500 files or more.

## Out of scope

- Code extracted into another file, which is [relationships/10](10-extractions-across-files.md).
- A declaration renamed or changed in kind while it moved to another file.
- The merge window and three-sided diffs.
- Cross-file cases in the [relationship benchmark](01-relationship-benchmark.md); the [cross-file benchmark](13-cross-file-benchmark.md) measures them.

## References

- [Details: design and tests](09-moves-across-files-details.md)
- [Relationship model](02-relationship-model.md), [relationship gutter marker](../outline/19-relationship-gutter-marker.md), [summaries in the Git log and pull requests](../changes-tree/07-review-tree-summaries.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Settings page](../settings/01-settings-page.md) R38
