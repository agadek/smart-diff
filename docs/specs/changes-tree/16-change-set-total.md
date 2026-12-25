# Total in the review trees

Status: implemented, 2026-12-25

**Description:** A [review tree](../../GLOSSARY.md#review-tree) with at least two files gets a `Review progress` row above its files that totals the review of its [change set](../../GLOSSARY.md#change-set), such as `9 of 15 files · 52 of 130 changes reviewed`, and every tree gets "Next Unreviewed File", which selects the next file that still needs a look.

**Use case:** A reviewer resumes a thirty-file pull request. The first row of its tree says how much is reviewed, and "Next Unreviewed File" takes them to the next file with something left, past the reviewed and generated ones, without reading thirty rings.

## Requirements

- **R1** While "Show structural summary in the Changes tree" is on, the tree has at least 2 files and at least one of their changes is reviewed, a `Review progress` row is the first row under the root.
- **R2** The row reads `Review progress`, then in grey `K of F files · R of N changes reviewed`, where a file counts in K when every change of it that can be marked is reviewed, which holds for a file with nothing to mark (a generated file, a file with a reason such as `binary` or `too large`, or one with no change that can be marked), and N and R count as [changes-tree/09](09-review-progress.md) R1 does, over every summarized file that is not generated.
- **R3** The row is not a file: the tree's selected changes, its file count and its actions are as without it, and with no change reviewed the tree is as without this feature.
- **R4** While files have no summary yet, or the tree has more files than it summarizes, the row's tooltip says so.
- **R5** "Next Unreviewed File" is in the trees' "SMART Diff" submenu, after "Clear Reviewed Marks…" ([changes-tree/13](13-smart-diff-submenu.md) R2).
- **R6** It selects the first file row after the selected row, or after the file a selected declaration row is under, whose summary is still being computed, or that has a change that can be marked and is not reviewed; it passes generated files and files with a reason.
- **R7** After the last file it goes on from the first one; it is disabled while no other file needs a look.
- **R8** It works the same in the Changes tree, the Git log's commit details and the changes of pull and merge requests.

## Out of scope

- A total in the Changes tree of Local Changes, whose root rows are change lists.
- Opening the file's diff; selecting the row shows it in the diff preview where the tree has one.
- A button in the trees' own toolbars, which belong to the platform and its plugins.

## References

- [Details: design and tests](16-change-set-total-details.md)
- [Review progress in the Changes tree](09-review-progress.md)
- [Progress of the whole change set](../outline/55-change-set-progress.md)
