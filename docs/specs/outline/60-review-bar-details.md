# Review bar for files without an outline: details

Status: implemented, 2026-12-29

**Feature:** [Review bar for files without an outline](60-review-bar.md)

## Design

### Where the bar goes (R1, R14, R15)

`OutlineDiffExtension.onViewerCreated` calls `ReviewBar.attach` for every viewer it attached no outline to. `attach` leaves out the IDE's text viewers (`TwosideTextDiffViewer`, `OnesideTextDiffViewer`, `ThreesideTextDiffViewer`, `UnifiedDiffViewer`; the SMART Diff viewer is a `TwosideTextDiffViewer`) and requests that do not have two contents (R14). The merge window has no `DiffExtension`, so it never gets one.

The file comes from the request: the new content's file, else the old content's (`DocumentContent.highlightFile`, `FileContent.file`), else the file path of the change the request carries (`CrossFileMoveService.changeKey()`). Its key is `ReviewedMarks.keyOf`, so a file outside the project gets no bar. The review is `ReviewContexts.ofDiff`, the same function the outline's `markContext` uses, so the bar finds the file in the change set under the key and review the tree's index has (outline/55 R1).

The viewer's component must have a `BorderLayout`, as Markdown Review 1.6's `RenderedDiffViewer` root has. Its north component, Markdown Review's narrow-window notice there, moves into a new panel under the bar, and that panel becomes the north component. A viewer with another layout gets no bar (R15). Markdown Review only replaces its centre component later, so the bar stays. The bar is kept as a client property of the viewer's component, which `ReviewBar.of(viewer)` reads.

The bar is attached hidden whatever the file's state, so a summary that arrives later can still show it (R10).

### What the bar shows (R1 to R4, R8)

`ReviewBar.state()` reads, at each update, `ChangeSets.find(fileKey, markContext)` and the file's `ChangeSetFile`. With "Review navigation in the outline" off, no set, a generated file or an index with no markable node, it is null and the bar is hidden (R1). Otherwise it holds the file's position, the set's totals (`ChangeSets.totals`) and the file's reviewed nodes (`ReviewIndex.reviewed` of `ChangeSets.marksOf`).

The text is `ChangeSetTotals.toolbarText`, the toolbar's part of outline/55 R2, then `This view has no outline` or `All changes of this file are reviewed`, joined by ` · `. The links are those of an `EditorNotificationPanel` built again at each update, as the Markdown Review notice of languages/21 is built. "and Next", "Skip File" and "Next File" need `DiffWindowFiles.of(bar)` with `canGo(true)` while `ReviewAcrossFiles.enabled()` (R4); the file list can be read only once the bar is in the window, so `attach` schedules one more update, which runs after the window has put the viewer in place.

### Marking and moving (R5 to R7, R9, R11)

Marking adds `index.marksOf(unreviewed nodes)` through `ReviewedMarks.add` under the index's file key, as `ReviewedTreeMarks.mark` does for a file row of a file in the project, so the tree's rings, the change set's totals, "Viewed" on GitHub (changes-tree/15) and the rating count (settings/06) follow as for any other mark (R5). Unmarking goes through `ReviewedTreeMarks.removeStored`, which the tree's "Unmark Reviewed" uses too (R9).

Moving on uses `ReviewAcrossFiles.go` with the step `MARK_AND_NEXT`, passed 0 and the viewer as the source, as a second press in the outline does, so the next file selects its first unreviewed change (R6, R7).

`MarkReviewedAndNextAction` without an outline target asks `ReviewBar.of` the `DIFF_VIEWER` of the event; when the bar's file has a change that is not reviewed it calls `markAndNext`, else it goes on as outline/21 R10 says (R11).

### Taking a pending step (R12, R13)

`attach` takes the pending step out of the context in place of outline/21's stop. With a bar that is shown:

- a `MARK_AND_NEXT` step at a file whose changes are all reviewed goes on, later, once the window shows the viewer, with `passed + 1`, or, at the last file, stays (R12);
- any other step stops, and the bar's text starts with `ReviewAcrossFiles.passedText` for `OutlinePanel.STATUS_MESSAGE_MILLIS`, 3 s, when it passed files (R13).

With the bar hidden the step stops, as outline/21 R5 says.

### Updates (R10)

The bar listens on the project's message bus, connected to the viewer as its disposable, to `ReviewedMarks.CHANGED` and to `ChangeSets.RECORDED`, which `ChangeSets.record` publishes on any thread each time a tree records its set. It listens to `SmartDiffSettings.CHANGED` on the application's bus too. All three schedule one update on the event dispatch thread, guarded by an atomic flag because `RECORDED` comes from any thread, so a burst of events builds the bar once. Updates and the step of R12 run in the modality the diff window had when the viewer was created, so they never act behind a modal dialog the window does not belong to. The set's totals are computed only for the text, so the action's update of R11 reads just the file's marks. Nothing is compared: the bar reads the tree's index and the stored marks.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2, R3, R15 | `ReviewBarTest` `test outline 60 R1 R2 R3 R15 the bar shows above a viewer without an outline`: a window forced to a test viewer with a border layout and a notice at the top, over three changes of a review tree |
| R5, R6, R10 | `ReviewBarTest` `test outline 60 R5 R6 R10 Mark File Reviewed and Next marks the file and opens the next one`: the tree counts the file reviewed; a mark made in the tree updates the next file's bar |
| R4, R7 | `ReviewBarTest` `test outline 60 R4 R7 Skip File marks nothing, and the last file only marks`, also with review across files off |
| R8, R9 | `ReviewBarTest` `test outline 60 R8 R9 a reviewed file offers Next File and Unmark Reviewed` |
| R11 | `ReviewBarTest` `test outline 60 R11 Mark Reviewed and Next in the viewer marks the file and goes on` |
| R11 | `ReviewBarTest` `test outline 60 R11 asking whether the file has a change to mark does not total the change set` |
| R12, R13 | `ReviewBarTest` `test outline 60 R12 R13 a reviewed file with the bar is passed` |
| R1, R14 | `ReviewBarTest` `test outline 60 R1 R14 no bar with the setting off, in a text viewer, or outside a change set` |

Manual check: with Markdown Review 1.6 installed, open a GitHub pull request with Kotlin and Markdown files and review it with "Mark Reviewed and Next" only. At the README, which opens rendered, the bar shows above the rendered view; "Mark File Reviewed and Next" fills the README's ring in the tree, ticks it Viewed on GitHub and opens the next file. Repeat with the shortcut (Ctrl+Alt+Shift+Space) while the focus is in the rendered page, and with the window narrow enough for Markdown Review's narrow-window notice, which shows under the bar.
