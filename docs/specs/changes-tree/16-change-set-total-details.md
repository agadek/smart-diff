# Total in the review trees: details

Status: implemented, 2026-12-25

Feature: [Total in the review trees](16-change-set-total.md)

## Design

### The row

`ReviewTreeSummaries.showProgress` runs at the end of `applyTo`. It walks the tree's file rows in depth-first order: a summarized row gives its `FileSummary`, a plain file row the summary found in this pass, if any. That list becomes the tree's `ChangeSet` in [`ChangeSets`](../outline/55-change-set-progress-details.md), and `ChangeSets.totals` gives the counts of R2. The `ChangeSetProgressNode` is a helper node, like the `Refactoring only` row, inserted first under the root after that row, so it ends up above it (R1, R3). Marks rebuild every tree, which runs `applyTo` again, so the row follows them.

Each `ChangeSetFile` says whether its summary is still `pending` (no `FileSummary` yet). A file whose summary is final but has nothing to mark (`ChangeSetFile.nothingToMark`) counts in K and adds nothing to N: a file with a reason (`binary`, `too large`, `failed`, `timed out`), whose summary has no index; a file with an index but no change that can be marked, such as a pure rename; and a generated file, whose summary is `generated` or starts with `generated ·`. An analyzed generated file (`generated · 2 changed`) has an index, but `ChangeSets.setOf` drops it, so its changes are not in N while Next Unreviewed File passes the file (R2, R6). Only pending files count as unsummarized, for the tooltip of R4 and for outline/55 R6.

### Next Unreviewed File

`NextUnreviewedFileAction` lists the tree's file rows: summarized rows with their index and scope, and plain rows that hold a change (by the review tree's adapter, or `ChangesBrowserChangeNode` in the Changes tree), which leaves out unversioned files. From the selected row's file it takes the next row for which `ChangeSet.needsReview` holds, going round once (R6, R7), and selects it with `TreeUtil.selectPath`, which scrolls to it. Its update runs on the EDT, like the other tree actions.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R2, R3 | `ChangeSetsTest`: no row with nothing reviewed, the row and its text once a file is reviewed, none for a one-file tree |
| R4 | `ChangeSetsTest`: the tooltip |
| R5 | `ReviewProgressTest`: the submenu's actions |
| R6, R7 | `ChangeSetsTest`: a reviewed file is passed, the search goes round, and nothing is left once all are reviewed |
| R8 | Manual check in the Changes tree, the Git log and a pull request |
