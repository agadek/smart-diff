# Start a review over, and marks of committed files: details

Status: implemented, 2026-12-25

Feature: [Start a review over, and marks of committed files](57-start-review-over.md)

## Design

### Start This Review Over

`OutlinePanel.startReviewOverAction` calls `OutlineController.askAndStartReviewOver`, which asks through `ClearMarks.askStartOver` and then runs `ReviewedMarks.clearReview(markContext)`: it removes every mark that `MarkContext.owns`, so Local Changes also takes marks stored without a review (R5), and returns them by file key for `restoreAll`, which puts back only what has no new mark since (R3). Each cleared file is published on `ReviewedMarks.CHANGED`, which rebuilds outlines and trees (R4). A diff of a file outside the project keeps its marks in the controller and has no review across files, so the action is hidden there.

### Committed files

`CommittedMarksCheckinHandlerFactory` registers a `CheckinHandler` whose `checkinSuccessful` hands the commit's selected changes to the project service `CommittedMarks`. Local Changes updates after the commit, so `CommittedMarksListener`, a project listener of `ChangeListListener`, runs `CommittedMarks.updateDone` on the EDT after each update. A waiting file without a change in `ChangeListManager` loses its marks of Local Changes through `ReviewedMarks.clearLocal` (R6), and one notification names how many files did (R7). A file still changed after `MAX_UPDATES` (3) updates is left, since a partial commit keeps its remaining changes and their marks (R8).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `OutlineIntegrationTest`: the context menu's order |
| R2, R3, R5 | `StartReviewOverTest`: a review cleared in every file, other reviews kept, Undo, marks without a review |
| R6, R7, R8 | `StartReviewOverTest`: committed files with the Local Changes check replaced, the notification and its Undo, a file still changed |
| R2, R4 | Manual check: the question, and open outlines updating |
