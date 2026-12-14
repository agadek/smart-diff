# Comment marks in the outline: details

Status: proposed, 2026-12-14

**Feature:** [Comment marks in the outline](28-comment-marks.md)

## Design

### 1. Data (R2, R3, R6)

The only data is each editor's set of lines with a shown review thread, `ReviewCommentsAdapter.commentedLines(editor)`, which reads `gutterControlsState.value?.linesWithComments` of the model the GitHub or GitLab plugin stores under `CodeReviewCommentableEditorModel.KEY` ([outline/27 details §1](27-comment-on-a-change-details.md#1-what-the-plugins-offer-r3-r13-r14)). The plugins fill it from the threads they show: GitHub from the threads whose mapping is visible, so a resolved thread drops out while the plugin hides resolved threads (R6); GitLab from its shown discussions. It gives lines, not threads, which is why the mark counts lines (R2, R5). It has no resolved state, no comment count and no text: those are only in each plugin's internal view models ([ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)), so they are out of scope.

`CommentMarks.count(rows, oldLines, newLines, oldDocument, newDocument)` (pure) maps each line to the innermost change row whose line range on that side contains it, walking the container tree depth first (R3). Rows shown only for their children are passed over as targets, so their lines go to no row unless a child contains them (R4). Lines that reach no shown change row are counted as outside (R8). The result is a `Map<OutlineItem, Int>` plus the outside count, and the first commented line of each row on each side for R11 and R12.

### 2. Following the plugin's model (R7, R17)

The model is put on the editor after the viewer is created, once the plugin has loaded the request, and replaced or removed when the request reloads; the platform has no listener for an editor's user data. `ReviewCommentsAdapter.watch(editor, parent, onChange)` therefore checks the key every 500 ms on the EDT with a `javax.swing.Timer` owned by the outline controller, while the outline is shown and the setting is on, and only compares the model's identity. When a model appears it subscribes to its `gutterControlsState` in a coroutine scope that is cancelled with the controller or when the model changes, and calls `onChange` on each new state. A change recomputes `CommentMarks.count` from the kept result and repaints the outline; nothing is compared again (R7). 500 ms keeps R7's 1 s, and the check is one user-data read per editor.

Without a model on either editor nothing is drawn and the actions are hidden, so the outline is unchanged outside a review diff (R17).

### 3. Drawing (R2, R5, R16)

`OutlinePanel.Renderer` appends the mark after the row's labels: `CollaborationToolsIcons.Comment`, the comment icon the plugins' own review views use, public in the collaboration tools in 2025.1 and now, and the count in the grey style the row's other counts use. The row's accessible name gets `, Review comments on N lines` (R5, product scope P8). The mark takes no part in the row's text that the find field, the copy actions and the risk order read (R16). The tooltip over the mark says the same as the accessible name. A double-click on the mark's bounds runs "Show Review Threads" for the row instead of the row's usual double-click (R13).

### 4. Status line (R8)

The review navigation status line ([outline/16 details](16-review-navigation-details.md#status-line-r12-r13)) adds `Comments on N lines` after the reviewed count, and after the `K for later` part of [outline/26](26-review-buttons.md) R28 when that part is shown, and `, M outside the outline` when M > 0, separated as its other parts are. While the review navigation setting is off the status line is hidden, so R8 then shows nothing.

### 5. Actions (R9 to R15)

Three `DumbAwareAction`s with `ActionUpdateThread.EDT` in `CommentMarkActions.kt`, ids `SmartDiff.NextCommentedChange`, `SmartDiff.PreviousCommentedChange` and `SmartDiff.ShowReviewThreads`, in the outline's popup group after "Comment on This Change" ([outline/27](27-comment-on-a-change.md)). They find the controller as the review navigation actions do, so they work from the outline and either editor and in both views (R15). No default shortcuts: the review navigation and comment shortcuts already use the free `control alt shift` keys near the home row, and the user can bind them in Keymap (R14).

Next and previous use the row order of `ReviewNavigation` (outline/16 details §Order of rows), which already skips rows the filter, Hide Reviewed and the find field hide (R10), restricted to rows with a mark, and select through `OutlinePanel.select(item)` as "Next Change" does. Then they scroll the editor of the row's first commented line so the line is in view (R11); when both sides have one, the new side wins.

"Show Review Threads" calls `ReviewCommentsAdapter.toggleThreads(editor, line)` for each commented line of the selected row, on both sides. The plugins' `toggleComments` shows all threads of a line when none is shown and hides them otherwise; the action first decides from the first line, and calls the others only when their state differs, so all lines of the row end in the same state (R12).

### 6. Setting (R1, R18)

`SettingsState.reviewCommentMarks = true`, the checkbox "Show review comments in the outline" in the "Interface" group after "Show review buttons on rows" (settings/01 R44). It is part of the controller's `DisplaySnapshot`, so applying it rebuilds open outlines from the kept result (R18). With it off the watch timer stops, nothing is drawn, the status line part is left out and the three actions are hidden (R17).

### 7. Failures (R19)

Every call goes through `ReviewCommentsAdapter`, guarded by `GuardedFeature.REVIEW_COMMENTS`; when it is off the outline behaves as with the setting off (R19). An exception from the plugin's state flow ends the subscription, logs a warning and leaves the last marks until the model changes.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R18 | `SmartDiffSettingsTest` `test outline 28 R1 review comment marks are on by default`; `SmartDiffConfigurableTest` `test outline 28 R1 the checkbox is in the Interface group`; `CommentMarksEditorTest` `test outline 28 R18 the setting off removes the marks without comparing again` |
| R2 to R4, R8 | `CommentMarksTest` (pure): a line in a method, in a nested class's method, in a container shown for its children, on the old side of a moved method, outside every row, on both sides of one row |
| R5, R16 | `CommentMarksEditorTest`: the accessible name, and the row text, find match and copied summary without the mark |
| R6, R7 | `CommentMarksEditorTest` with a fake `CodeReviewEditorGutterControlsModel`: a model appearing late, its state changing, and the model removed, each within 1 s on a test clock |
| R9 to R11, R15 | `CommentMarkActionsTest`: next and previous over marked rows, skipping filtered, hidden reviewed and find-hidden rows, stopping at the ends, from an editor and in the refactorings view; the commented line is in view |
| R12, R13 | `CommentMarkActionsTest`: the fake records `toggleComments` for each line, and lines in mixed states end the same |
| R14, R17 | `CommentMarkActionsTest`: registered, no default shortcut, hidden without a model |
| R19 | `ArchitectureTest` (only the adapter uses the review classes); `OptionalDescriptorTest`, `PluginLoadingTest` |

Manual check, with the pull and merge request of [outline/27](27-comment-on-a-change-details.md#tests): the outline marks the commented methods; a new comment, posted from the plugin, adds a mark within a second; resolving a thread while the plugin hides resolved threads removes it; next and previous step through the marked rows; "Show Review Threads" hides and shows a method's threads; reply in a thread and see it on the website. Check the mark in the light and dark themes and with a screen reader's row announcement.
