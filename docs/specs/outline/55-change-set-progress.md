# Progress of the whole change set

Status: implemented, 2026-12-25

**Description:** A diff opened from the Changes tree or a [review tree](../../GLOSSARY.md#review-tree) says where its file is in the tree's [change set](../../GLOSSARY.md#change-set) and how much of the whole set is reviewed: the toolbar's count of the [SMART Diff viewer](04-smart-diff-viewer.md) gets a part such as `File 4 of 15 · 52/130 reviewed in all`, and the [end-of-review](40-end-of-review.md) panel of the last file says when the whole pull request is reviewed.

**Use case:** A reviewer comes back to a fifteen-file pull request. The first diff they open says `File 4 of 15 · 52/130 reviewed in all`, so they know how much is left without reading every ring in the tree. At the end, the panel says `Pull request reviewed: all 130 changes in 15 files`.

## Requirements

- **R1** A diff belongs to the change set of the tree that most recently showed its file in the same review ([outline/12](12-reviewed-marks.md) R18), among the trees whose set has at least 2 files.
- **R2** While "Count the outline's changes in the toolbar" is on and the toolbar shows the outline's count ([outline/46](46-toolbar-count.md) R2), the count ends with `File P of F`, then ` · R/N reviewed in all` while at least one change of the set is reviewed, after `  |  `.
- **R3** F counts every file of the set; N and R count the changes of the set's summarized files that can be marked, and the reviewed ones among them, as the trees count them ([changes-tree/09](../changes-tree/09-review-progress.md) R1).
- **R4** While files of the set have no summary, or the tree has more files than it summarizes, the count's tooltip says so.
- **R5** With the setting off, in a diff that belongs to no change set, and in every other viewer, the toolbar is as [outline/46](46-toolbar-count.md) says. The setting does not affect the panel's lines of R6 and R7.
- **R6** When the end-of-review panel is shown and every change of the set is reviewed, no file's summary is still being computed and nothing of the file is flagged for later or hidden, the panel's title is `Pull request reviewed: all N changes in F files`, naming the set as `Pull request`, `Merge request`, `Commit` or `Local changes`, after the note of outline/40 R3.
- **R7** When the panel is shown and the set has changes left, the title of outline/40 R3 is followed by `. Pull request: R of N changes reviewed`, named as in R6.
- **R8** The counts follow the marks: marking or unmarking a change of the shown file updates them at once.

## Out of scope

- Counting the files of the diff window's own file list; the plugin cannot read it ([outline/21](21-review-across-files.md)), so the tree's list stands for it.
- A total in the outline's summary line.
- The merge outline.

## References

- [Details: design and tests](55-change-set-progress-details.md)
- [One count in the toolbar](46-toolbar-count.md), [end of review](40-end-of-review.md)
- [Total in the review trees](../changes-tree/16-change-set-total.md)
