# Progress of the whole change set: details

Status: implemented, 2026-12-25

Feature: [Progress of the whole change set](55-change-set-progress.md)

## Design

### The change sets

`ChangeSets` is a project service that keeps, for each tree, the `ChangeSet` it showed last: one `ChangeSetFile` per file row in the tree's order, with the file's `ReviewIndex` (null while it has no summary), the summary scope its marks are read from, and whether it is generated. A review tree records its set in `ReviewTreeSummaries.applyTo`, after its rows are replaced; the Changes tree records its set in `ChangesSummaryModifier`, under the summary service's own scope. The tree is a weak key, and a disposed review tree forgets its set.

The set stores no counts. `ChangeSets.totals` matches each index against the stored marks when it is asked, so the counts follow every mark wherever it is set (R8).

### Finding the set of a diff

The plugin cannot read the diff window's file list, and a pull request's diff carries no `Change` the tree's could be compared with. `ChangeSets.find(fileKey, context)` takes the most recently recorded set of at least 2 files with a file of the same key whose index was compared in the same review (`MarkContext`), which is how marks already tell reviews apart (R1). Two pull requests that change the same file are one review ([outline/12](12-reviewed-marks.md) Out of scope), so the tree shown last wins.

### The toolbar and the panel

`OutlineController.toolbarCount` adds the part of R2 from `ChangeSetTotals.toolbarText` and the tooltip of R4 from `ChangeSetTotals.tooltip`; `FilteringDiffViewer` appends that tooltip to the count's own. `OutlineController.endOfReviewState` adds the set's line through `withChangeSet`; `EndOfReview.title` puts it in place of the file's count when `changeSetDone` is set and nothing is flagged or hidden (R6), and after it otherwise (R7). The set's name is `ReviewTreeAdapter.changeSetKind`: `pull request` for GitHub, `merge request` for GitLab, `commit` for the Git log, and `local changes` for the Changes tree.

### Limits

A tree summarizes at most 500 files (`ChangesSummaryModifier.MAX_FILES`); the set then holds the first 500 and is marked capped, so R6 never says a capped set is done. Both trees collect one file more than that to tell a list of exactly 500 files from a longer one. While both summary settings are off, a tree records no set and forgets the one it had, so a diff opened later shows no place from an old file list.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `ChangeSetsTest`: the file is found with its position, and not for another review |
| R2, R3, R6 | `ChangeSetsTest`: `ChangeSetTotals.toolbarText`, `ToolbarCount.text` and `doneText`; files with a reason, generated files and files with nothing to mark count as done |
| R6, R7 | `EndOfReviewTest`: the set's line in place of the file's count, and after it with a note, changes flagged for later or hidden changes |
| R4 | `ChangeSetsTest`: the tooltip with unsummarized files |
| R5, R7, R8 | Manual check: open a pull request's file from its tree, mark changes, and finish the last file |
