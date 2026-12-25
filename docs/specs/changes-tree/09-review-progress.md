# Review progress in the Changes tree

Status: implemented, 2026-11-30; R1, R4 and R5 amended with the check mark and `N/M reviewed`, implemented 2026-12-22; R1 and R2 amended with the progress ring, R21 to R23 added, implemented 2026-12-24; R8 and R20 amended 2026-12-24

**Description:** The [Changes tree](../../GLOSSARY.md#changes-tree) and the [review trees](../../GLOSSARY.md#review-tree) show the outline's [reviewed marks](../../GLOSSARY.md#reviewed-mark): each file has a small progress icon before its name that says how much of it is reviewed, reviewed declaration rows say so, and a whole file or one declaration can be marked from the tree.

**Use case:** A reviewer works through a pull request with twenty files. They mark the files they have read in the pull request's changes tree, see a half-filled ring before the file they are halfway through, even in a narrow tool window, and after the author pushes a fix, only the declarations the fix touched lose their marks.

## Requirements

- **R1** While at least one change of a summarized file is reviewed, a ring in place of its file icon, as wide as the icon so the file names stay in one column, is filled by the share N of M, where N counts its reviewed changes and M every change of the tree's comparison of the file that can be marked, hidden or not.
- **R2** When every such change is reviewed, a check mark takes the place of the ring.
- **R3** With no change of the file reviewed, the file row and its declaration rows are the same as without this feature.
- **R4** A reviewed declaration row starts with a grey check mark and has a grey title, as the outline does ([outline/12](../outline/12-reviewed-marks.md) R4).
- **R5** A container row shown only for the changes under it is shown reviewed when every change under it is reviewed.
- **R6** "Mark as Reviewed" and "Unmark Reviewed" are in the tree's context menu on declaration rows and on summarized file rows.
- **R7** A file row stands for every change of its file that can be marked, and a container or group row for the changes under it.
- **R8** "Clear Reviewed Marks…" on a file row unmarks every change of the file, after a question and with an Undo ([outline/54](../outline/54-one-key-per-action.md) R15, R16).
- **R9** With several rows selected, an action applies to every selected row.
- **R10** The actions are disabled on a file row without a summary, on a file row that shows a reason instead of a summary, and on rows with nothing to mark or unmark.
- **R11** Space in the tree keeps the platform's meaning and is not bound to the marks.
- **R12** A mark set in the tree shows in every open outline of the file, and a mark set in an outline shows in every tree of the file, without comparing the file again.
- **R13** A mark counts in a tree only while the declaration's text in that tree's comparison is the text it was marked on; on other text the change is [changed since review](../outline/39-changed-since-review.md) (R6 there) only when the tree's comparison is of the review the mark was made in ([outline/12](../outline/12-reviewed-marks.md) R18).
- **R14** A tree never removes a mark; only an outline that compares the file again does.
- **R15** With "Hide Reviewed" on, the tree leaves out reviewed declaration rows as it does a hidden [change type](../../GLOSSARY.md#change-type), and counts them in `N hidden`.
- **R16** "Hide Reviewed" is in the tree's "SMART Diff Filter" menu and is the same setting as the outline's.
- **R17** File rows are never hidden, and marks never change which changes a commit includes.
- **R18** The Git log's commit details and the changes of GitHub pull requests and GitLab merge requests show the same text, rows and actions.
- **R19** A file with no path in the project keeps the marks set in a tree only while that tree is open.
- **R20** Marks never change how a declaration is matched, classified or labelled, and are never sent outside the IDE; only a fully reviewed file's viewed state is set in its request, when the user turned that on ([changes-tree/15](15-viewed-when-reviewed.md)).
- **R21** The tooltip of a file row with the ring or the check mark lists the whole [summary line](../../GLOSSARY.md#summary-line) in the row's order, every minor count included, and ends with `N/M reviewed` or `all reviewed`.
- **R22** `C changed since review` comes before the counts of the row's summary, and `K to review later` ([outline/26](../outline/26-review-buttons.md) R31) after them.
- **R23** The filled part of the ring and the circle it runs on stand out from the row, selected or not, with a contrast of about 3:1 or more in the bundled themes.

## Out of scope

- Marking changes reviewed from GitHub's or GitLab's "Viewed" state, or sharing marks between people.
- A diff since the last review, or review state per pull request revision.
- The merge outline and [three-sided diffs](../../GLOSSARY.md#three-sided-diff).
- Marking files that have no summary.

## References

- [Details: design and tests](09-review-progress-details.md)
- [Reviewed marks](../outline/12-reviewed-marks.md)
- [Declarations in the Changes tree](02-changes-tree-declarations.md) R21
- [Hide and filter in the Changes tree](04-hide-and-filter.md) R22
- [Summaries in the Git log and pull requests](07-review-tree-summaries.md)
- [Product scope](../README.md#product-scope) P1, P3 and P8
