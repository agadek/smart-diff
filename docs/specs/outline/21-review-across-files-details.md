# Review across files: details

Status: implemented, 2026-12-03

**Feature:** [Review across files](21-review-across-files.md)

## Design

### The file list (R12, R16)

A diff window, an editor-tab diff and the Local Changes preview are all shown by a `DiffRequestProcessor`. Its "Compare Next File" and "Compare Previous File" (action ids `Diff.NextChange` and `Diff.PrevChange`) go through the processor's own file list, which each kind of processor implements over its own list (a `DiffRequestChain` in a window or the Git log, the Changes tree's selection in the Local Changes preview, the review's changes in a pull or merge request). So the plugin never reads the list itself; it uses those two actions, and the order is the window's (R12).

`DiffWindowFiles.of(component)` finds the two actions with public APIs only. In 2025.1 the processor registers its own copies of them, subclasses of the internal `NextChangeAction` and `PrevChangeAction`, on its panel for their shortcuts, and the ids are registered as empty actions; from 2026.3 those classes are gone and the registered actions with those ids read the window's file list from the data context. So it walks the component and its parents for an action of `ActionUtil.getActions` whose id is the action's id or whose class extends a class of that name, compared by name so no internal class is referenced, and else takes the registered action of that id unless it is an `EmptyAction`. It returns a `DiffWindowFiles.Steps` with:

- `canGo(forward)`: updates the action with `ActionUtil.performDumbAwareUpdate`, with the component's data context and an event at the place `SmartDiff.ReviewAcrossFiles`, and returns whether it is enabled. It is a plain update, since the update before performing can be turned off by a registry option. The processor enables the action only while it has more than one file and a next or previous file exists, so a one-file diff and the ends of the list need no special case (R12, R14). `performDumbAwareUpdate` is deprecated from 2026.3 and its replacement is not in 2025.1, and calling `AnAction.update` directly is an override-only use, so it is listed in the [platform API inventory](../../PLATFORM-API.md) under the guarded feature `REVIEW_ACROSS_FILES`.
- `go(forward)`: performs the action through `ActionManager.tryToExecute` with the component as its context, as a press of its shortcut does; the action checks again that the file exists. The processor loads the file and shows it; its editors scroll to the first or last difference as after "Compare Next File".

A diff opened through `DiffManager.createRequestPanel`, or any component with no such action, has no `Steps`, and the actions are as in outline/16 (R14). A missing class or method turns `REVIEW_ACROSS_FILES` off for the IDE session ([platform/01](../platform/01-platform-api-stability.md) R10), and any other exception from the platform here is logged once as a warning and treated as no `Steps`; either way the review navigation inside the file keeps working.

### The second press (R2, R8, R11)

`OutlineController` keeps `armed: ReviewStep?`, one of `MARK_AND_NEXT`, `NEXT` and `PREVIOUS`. Each of the three actions, when the file has nothing more in its direction (outline/16 R4, R18):

1. With the setting off (R14) or no `Steps` that `canGo` that way (R12), does what outline/16 says and leaves `armed` null.
2. When `armed` is this action's step, clears it and goes to the other file (R3, R9).
3. Otherwise shows the message and sets `armed` to the step. The message is outline/16 R4's or R20's text, then ". Press again to go to the next file", for "Mark Reviewed and Go to Next Unreviewed"; for "Next Change" and "Previous Change" it is "Press again to go to the next file" or "… the previous file" (R2, R8). It is shown as outline/16 R4 shows its message: in the status line for 3 s, or in a balloon when the status line is hidden.

A selection change in the outline tree that the second press did not make clears `armed` (R11). The first press of "Mark Reviewed and Go to Next Unreviewed" keeps the selection (outline/16 R4), so it does not clear it.

### Going to the other file (R3 to R7, R9, R13)

Before calling `go`, the controller puts a `ReviewAcrossFiles.Pending(step, passed, startedAt, source)` in the `DiffContext`'s user data. The processor keeps one `DiffContext` for every file it shows, so the outline of the next file finds it. `passed` counts the files passed so far, and `source` is the viewer of the file the step starts from.

The next viewer takes the pending step once, when it can decide:

- **An outline that shows a result** (`OutlineState.Shown`), at the end of `showResult` for the first result shown, after a [reveal](02-outline-toggle.md) of a row opened from the Changes tree:
  - `MARK_AND_NEXT`: the first change row the tree shows that is unreviewed (`ReviewNavigation.next(rows, null, ::isUnreviewed)`) is selected as a click does (R3). With none, a file with at least one markable node (`Reviewed.markable`) is passed: if `canGo(true)`, it goes on with `passed + 1` (R4); if not, it stays and shows outline/16's message (R7). A file with no markable node is a stop (R5).
  - `NEXT` or `PREVIOUS`: the first or last change row is selected (R9). A file with no change row is a stop.
  - On a stop or a selection, "Passed 1 reviewed file" or "Passed N reviewed files" is shown as the messages above are, when `passed` is above 0 (R6). N is the number of files passed, never the file stopped at. At the last file (R7) it is followed by ". " and outline/16's message.
- **An outline that shows no result** (`NoEngine`, `NoMovedLines`, `Hidden`), at its first state that is not `Loading`: a stop with no row selected (R5).
- **A viewer with no outline**, such as a binary file, or a language no engine supports while the line comparison is off: `OutlineDiffExtension.onViewerCreated` finds no controller on the viewer and stops (R5). The processor's loading and error screens are not viewers the extension sees, so they never take the step; the next real viewer does.

A pending step is dropped when the viewer it started from would take it: the window did not switch, for example because the window's action found no file when it was performed, and that file's next comparison, such as after an edit, must never pass the file itself or say "Passed 1 reviewed file". A pending step older than 60 s is dropped instead of taken, so a file the user opens much later by hand is never passed by an old press. 60 s is well above the time a pull request diff takes to load one file.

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
| R4, R6 (the pending step) | `ReviewAcrossFilesTest` `test outline 21 a step is never taken by the file it started from`: a fully reviewed file compared again while a step it started is pending neither passes itself nor says "Passed"; `test outline 21 a pending step is taken only by another viewer`; `test outline 21 a pending step older than 60 s is dropped`: taken at 60 s, dropped after |
| R14, R15 | `ReviewAcrossFilesTest` `test outline 21 R14 with the setting off the actions stop at the end of the file`, then turned on in the open window; the outline/16 tests of `OutlineIntegrationTest`, whose one-file diffs have no file list, are unchanged |

Manual check (R16): with the setting on, review a commit of four files from Local Changes, the Git log and a GitHub pull request with "Mark Reviewed and Go to Next Unreviewed" only, one file fully marked beforehand; the reviewed file is passed and the status line says so. Repeat "Next Change" and "Previous Change" across a file boundary in the Local Changes editor-tab preview.
