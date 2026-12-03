# Review across files: details

Status: implemented, 2026-12-03

**Feature:** [Review across files](21-review-across-files.md)

## Design

### The file list (R12, R16)

A diff window, an editor-tab diff and the Local Changes preview are all shown by a `DiffRequestProcessor`. Its "Compare Next File" and "Compare Previous File" are the processor's own `NextChangeAction` and `PrevChangeAction` subclasses: they call the processor's protected `hasNextChange` and `goToNextChange`, which each kind of processor implements over its own list (a `DiffRequestChain` in a window or the Git log, the Changes tree's selection in the Local Changes preview, the review's changes in a pull or merge request). So the plugin never reads the list itself; it uses those two actions, and the order is the window's (R12).

`DiffWindowFiles.of(component)` finds the `DiffRequestProcessor.MyPanel` that holds the component (`SwingUtilities.getAncestorOfClass`) and the two actions among the actions the processor registers on that panel for their shortcuts (`ActionUtil.getActions`). The panel, its `getProcessor()`, the two action classes and `ActionUtil.getActions` are public, stable APIs in the lowest supported build, so nothing is added to the [platform API inventory](../../PLATFORM-API.md). It returns a `DiffWindowFiles.Steps` with:

- `canGo(forward)`: updates the action (`ActionUtil.performDumbAwareUpdate`, a plain update, since the before-performed update can be turned off by a registry option) with an event at the place `SmartDiff.ReviewAcrossFiles` and returns whether it is enabled. The processor enables it only while navigation is on (more than one file) and a next or previous file exists, so a one-file diff and the ends of the list need no special case (R12, R14).
- `go(forward)`: performs the action through `ActionUtil.performActionDumbAwareWithCallbacks`, as a click on the toolbar button does; the action checks again that the file exists. The processor loads the file and shows it; its editors scroll to the first or last difference as after "Compare Next File".

A diff opened through `DiffManager.createRequestPanel`, or any component with no processor or no such action, has no `Steps`, and the actions are as in outline/16 (R14). Any exception from the platform here is logged once as a warning and treated as no `Steps`, so the review navigation inside the file keeps working.

### The second press (R2, R8, R11)

`OutlineController` keeps `armed: ReviewStep?`, one of `MARK_AND_NEXT`, `NEXT` and `PREVIOUS`. Each of the three actions, when the file has nothing more in its direction (outline/16 R4, R18):

1. With the setting off (R14) or no `Steps` that `canGo` that way (R12), does what outline/16 says and leaves `armed` null.
2. When `armed` is this action's step, clears it and goes to the other file (R3, R9).
3. Otherwise shows the message and sets `armed` to the step. The message is outline/16 R4's or R20's text, then ". Press again to go to the next file", for "Mark Reviewed and Go to Next Unreviewed"; for "Next Change" and "Previous Change" it is "Press again to go to the next file" or "… the previous file" (R2, R8). It is shown as outline/16 R4 shows its message: in the status line for 3 s, or in a balloon when the status line is hidden.

A selection change in the outline tree that the second press did not make clears `armed` (R11). The first press of "Mark Reviewed and Go to Next Unreviewed" keeps the selection (outline/16 R4), so it does not clear it.

### Going to the other file (R3 to R7, R9, R13)

Before calling `go`, the controller puts a `ReviewAcrossFiles.Pending(step, passed, startedAt)` in the `DiffContext`'s user data. The processor keeps one `DiffContext` for every file it shows, so the outline of the next file finds it. `passed` counts the files passed so far.

The next viewer takes the pending step once, when it can decide:

- **An outline that shows a result** (`OutlineState.Shown`), at the end of `showResult` for the first result shown, after a [reveal](02-outline-toggle.md) of a row opened from the Changes tree:
  - `MARK_AND_NEXT`: the first change row the tree shows that is unreviewed (`ReviewNavigation.next(rows, null, ::isUnreviewed)`) is selected as a click does (R3). With none, a file with at least one markable node (`Reviewed.markable`) is passed: if `canGo(true)`, it goes on with `passed + 1` (R4); if not, it stays and shows outline/16's message (R7). A file with no markable node is a stop (R5).
  - `NEXT` or `PREVIOUS`: the first or last change row is selected (R9). A file with no change row is a stop.
  - On a stop or a selection, "Passed 1 reviewed file" or "Passed N reviewed files" is shown as the messages above are, when `passed` is above 0 (R6). N is the number of files passed, never the file stopped at. At the last file (R7) it is followed by ". " and outline/16's message.
- **An outline that shows no result** (`NoEngine`, `NoMovedLines`, `Hidden`), at its first state that is not `Loading`: a stop with no row selected (R5).
- **A viewer with no outline**, such as a binary file, or a language no engine supports while the line comparison is off: `OutlineDiffExtension.onViewerCreated` finds no controller on the viewer and stops (R5). The processor's loading and error screens are not viewers the extension sees, so they never take the step; the next real viewer does.

A pending step older than 60 s is dropped instead of taken, so a file the user opens much later by hand is never passed by an old press. 60 s is well above the time a pull request diff takes to load one file.

Passing re-uses `go`, so each passed file is loaded and shown for a moment before the next one; the selection is made only in the file it stops at. Nothing is marked in a file that is passed or entered (R13): only outline/16 R2 marks, in the file the press started from.

### Without change rows (R10)

`ReviewNavigationAction.target` today needs a controller whose outline shows a change row. With the setting on, an action without such a target looks for `Steps` from the focused diff (`DiffDataKeys.DIFF_VIEWER`, else `PlatformCoreDataKeys.CONTEXT_COMPONENT`): it is enabled when `canGo` in its direction (forward for "Mark Reviewed and Go to Next Unreviewed" and "Next Change", back for "Previous Change"), and goes at once, with `passed` 0 and its step pending. Such a file has no row to step through, so there is nothing to confirm. With the setting off they stay hidden (outline/16 R14).

### Setting (R1, R14, R15)

`SettingsState.reviewAcrossFiles = true`, checkbox "Continue review navigation in the next file", indented under "Review navigation in the outline" after "Mention hidden unreviewed changes when all shown ones are reviewed", enabled only while review navigation is on (settings/01 R37), with help text (settings/02) and no picture (settings/03 R1). It is read at each press, so open outlines need no update and nothing is compared again (R15). With it off, no `Steps` is looked up, `armed` stays null and no step is pending, so the actions are those of outline/16 (R14).

### Open questions of the idea, decided

- **How to switch file:** through the processor's own "Compare Next File" and "Compare Previous File", which every diff window, editor-tab diff and review diff of the IDE has, so the pull request diff needs no special case.
- **Files without an outline:** "Mark Reviewed and Go to Next Unreviewed" stops at them (R5), since a change no mark can be put on cannot be known to be reviewed; a further press goes on (R10).
- **Confirmation:** a second press, as the platform's "Next Difference" asks for at the end of a file before it goes to the next file.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R15 | `SmartDiffSettingsTest` `test outline 21 R1 review across files is on by default`: default, stored value, nothing compared or rebuilt; `SmartDiffConfigurableTest` `test outline 21 R1 the checkbox is under review navigation and is stored`; `SettingHelpTest`: its help names "Review navigation in the outline" |
| R2, R3, R11, R13 | `ReviewAcrossFilesTest` `test outline 21 R2 R3 the second press opens the next file at its first unreviewed change`: a `CacheDiffRequestChainProcessor` over three Java files; the hint, a selection between the presses cancels it, nothing marked in the second file |
| R4, R6 | `ReviewAcrossFilesTest` `test outline 21 R4 R6 a reviewed file is passed`: the second file fully marked beforehand; the third file is shown with "Passed 1 reviewed file" |
| R5, R10 | `ReviewAcrossFilesTest` `test outline 21 R5 R10 it stops at a file without an outline and goes on at once from there`: a plain text file with the line comparison off between two Java files; the actions are offered there and go on at the first press |
| R7, R12 | `ReviewAcrossFilesTest` `test outline 21 R7 R12 the last file shows the message without a second press` |
| R8, R9, R12 | `ReviewAcrossFilesTest` `test outline 21 R8 R9 next and previous change cross files`: last row of the first file to the first row of the second, back to the last row of the first, and no file before the first |
| R14, R15 | `ReviewAcrossFilesTest` `test outline 21 R14 with the setting off the actions stop at the end of the file`, then turned on in the open window; the outline/16 tests of `OutlineIntegrationTest`, whose one-file diffs have no file list, are unchanged |

Manual check (R16): with the setting on, review a commit of four files from Local Changes, the Git log and a GitHub pull request with "Mark Reviewed and Go to Next Unreviewed" only, one file fully marked beforehand; the reviewed file is passed and the status line says so. Repeat "Next Change" and "Previous Change" across a file boundary in the Local Changes editor-tab preview.
