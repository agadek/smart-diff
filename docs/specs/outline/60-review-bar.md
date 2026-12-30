# Review bar for files without an outline

Status: implemented, 2026-12-29

**Description:** A viewer that can show no [structural outline](../../GLOSSARY.md#structural-outline), such as Markdown Review's rendered view, gets the [review bar](../../GLOSSARY.md#review-bar) above it when its file belongs to a [change set](../../GLOSSARY.md#change-set). The bar says where the review of the change set is, marks the whole file reviewed and goes on to the next file, so a review with "Mark Reviewed and Next" no longer stops at such a file.

**Use case:** A reviewer goes through a pull request of six Kotlin files and three Markdown files with "Mark Reviewed and Next". The README opens rendered in Markdown Review, which has no outline. The bar above it says `File 4 of 9 · 23/61 reviewed in all · This view has no outline`. After reading the rendered change, they click "Mark File Reviewed and Next": the README counts as reviewed in the tree, is ticked Viewed on GitHub, and the next file opens.

## Requirements

- **R1** A diff shown by a viewer other than the IDE's text viewers, such as Markdown Review's rendered view or an image viewer, gets the review bar above the viewer while "Review navigation in the outline" is on and its file belongs to a change set ([outline/55](55-change-set-progress.md) R1) with at least one change a [reviewed mark](../../GLOSSARY.md#reviewed-mark) can be put on.
- **R2** The bar's text starts with the change set's part of [outline/55](55-change-set-progress.md) R2, such as `File 4 of 9 · 23/61 reviewed in all`.
- **R3** While the file has a change that is not reviewed, the text goes on with `This view has no outline`, and the bar offers "Mark File Reviewed and Next" and "Skip File".
- **R4** At the last file of the [file list](../../GLOSSARY.md#file-list), or with "Continue review navigation in the next file" off, the bar offers "Mark File Reviewed" in place of "Mark File Reviewed and Next", and no "Skip File".
- **R5** "Mark File Reviewed and Next" and "Mark File Reviewed" mark every change of the file the change set counts reviewed, as "Mark as Reviewed" on the file's row in the tree does ([changes-tree/09](../changes-tree/09-review-progress.md) R6).
- **R6** After marking, "Mark File Reviewed and Next" shows the next file of the file list as [outline/21](21-review-across-files.md) R3 does.
- **R7** "Skip File" shows the next file of the file list as outline/21 R3 does and marks nothing.
- **R8** While every change of the file is reviewed, the text goes on with `All changes of this file are reviewed`, and the bar offers "Next File", while the file list has a next file and the setting of R4 is on, and "Unmark Reviewed".
- **R9** "Unmark Reviewed" takes off the reviewed marks of the file's changes that the change set counts.
- **R10** Marking or unmarking a change of the file anywhere, and the tree's summary of the file arriving, update the bar at once, and so does a change of the settings of R1 and R4.
- **R11** "Mark Reviewed and Next", pressed while the focus is in a viewer with the bar and the file has a change that is not reviewed, does what the bar's first link does.
- **R12** A "Mark Reviewed and Next" step from the file before passes a file with the bar whose changes are all reviewed, as outline/21 R4 passes a reviewed file, and stops at one with a change that is not reviewed.
- **R13** When the step of R12 stops at a file with the bar after passing other files, the bar's text starts with `Passed 1 reviewed file` or `Passed N reviewed files` for 3 s.
- **R14** The bar never shows in the IDE's text viewers, the SMART Diff viewer among them, whether they show an outline or not, in a three-sided diff or in the merge window.
- **R15** Without the conditions of R1, or when the viewer leaves no place above it, the viewer is as without this feature.

## Out of scope

- Keys inside the rendered view, such as J, K and Space; Markdown Review decides those.
- Marks on single sections or blocks of a rendered file.
- A file the tree has no summary for, such as a binary file: outline/21 R10 already goes on from it at the first press.
- A diff opened outside a tree, which belongs to no change set.

## References

- [Details: design and tests](60-review-bar-details.md)
- [Review across files](21-review-across-files.md), [progress of the whole change set](55-change-set-progress.md), [review progress in the trees](../changes-tree/09-review-progress.md), [Viewed when reviewed](../changes-tree/15-viewed-when-reviewed.md)
