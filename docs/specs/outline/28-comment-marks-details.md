# Comment marks in the outline: details

Status: implemented, 2026-12-14

**Feature:** [Comment marks in the outline](28-comment-marks.md)

## Design

### 1. Data (R2, R3, R6)

The only data is each editor's set of lines with a shown review thread, `ReviewCommentsAdapter.commentedLines(editor)`, which reads `gutterControlsState.value?.linesWithComments` of the model the GitHub or GitLab plugin stores under `CodeReviewCommentableEditorModel.KEY` ([outline/27 details §1](27-comment-on-a-change-details.md#1-what-the-plugins-offer-r3-r13-r14)). The plugins fill it from the threads they show: GitHub from the threads whose mapping is visible, so a resolved thread drops out while the plugin hides resolved threads (R6); GitLab from its shown discussions. It gives lines, not threads, which is why the mark counts lines (R2, R5). It has no resolved state, no comment count and no text: those are only in each plugin's internal view models ([ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)), so they are out of scope.

`CommentMarks.count(roots, oldLines, newLines, range)` (pure, in `ui.review`; `range` gives a row's line range on a side, which `OutlinePanel.commentMarks()` reads from the editors' documents) maps each line to the innermost change row whose line range on that side contains it, walking the container tree depth first (R3). Rows shown only for their children are passed over as targets, so their lines go to no row unless a child contains them (R4). Lines that reach no shown change row are counted as outside (R8). The result maps each marked row, by identity, to its commented lines on each side, for the count, R11 and R12, and gives the file's number of commented lines and the outside count. The panel keeps it until the tree's rows or the commented lines change.

### 2. Following the plugin's model (R7, R17)

The model is put on the editor after the viewer is created, once the plugin has loaded the request, and replaced or removed when the request reloads; the platform has no listener for an editor's user data. `OutlineController.pollComments()` therefore runs every 500 ms on the EDT from a `javax.swing.Timer` owned by the controller, and once more when the settings change. While the outline is shown and the setting is on, it reads `ReviewCommentsAdapter.commentedLines` of each editor, which is the current value of the model's `gutterControlsState`. Only when the lines differ from the last ones does it redraw: the panel works out `CommentMarks.count` again for the rows it shows, repaints them and updates the status line, and nothing is compared again (R7). Reading the state's current value instead of collecting the flow needs no coroutine scope and no subscription to cancel when the model is replaced. 500 ms keeps R7's 1 s, and each read is one user-data read and one value read per editor.

Without a model on either editor nothing is drawn and the actions are hidden, so the outline is unchanged outside a review diff (R17).

### 3. Drawing (R2, R5, R16)

`OutlinePanel.Renderer` appends the mark after the row's labels: the count, in the grey style the row's other labels use, then `CollaborationToolsIcons.Comment`, the comment icon the plugins' own review views use, which is public in the collaboration tools in 2025.1 and now. The icon is the renderer's icon drawn on the right, because a fragment of the row's text cannot hold an icon, so it comes after the count. A shortened row (outline/17 R7) leaves room for the mark. The row's accessible name gets `, Review comments on N lines` (R5, product scope P8). The mark takes no part in the row's text that the find field, the copy actions and the risk order read (R16). The tooltip over the mark says the same as the accessible name. A double-click on the mark runs "Show Review Threads" for the row instead of the row's usual double-click (R13): `OutlinePanel.commentMarkAt(point)` draws the row with the renderer and asks which fragment is at the point.

### 4. Status line (R8)

The review navigation status line ([outline/16 details](16-review-navigation-details.md#status-line-r12-r13)) adds `Comments on N lines` after the reviewed count, and after the `K to review later` part of [outline/26](26-review-buttons.md) R28 when that part is shown, and `, M outside the outline` when M > 0, separated as its other parts are. While the review navigation setting is off the status line is hidden, so R8 then shows nothing.

### 5. Actions (R9 to R15)

Three `DumbAwareAction`s with `ActionUpdateThread.EDT` in `CommentMarkActions.kt`, ids `SmartDiff.NextCommentedChange`, `SmartDiff.PreviousCommentedChange` and `SmartDiff.ShowReviewThreads`, in the outline's popup group after "Comment on This Change" ([outline/27](27-comment-on-a-change.md)). They find the controller as the review navigation actions do, so they work from the outline and either editor and in both views (R15). No default shortcuts: the review navigation and comment shortcuts already use the free `control alt shift` keys near the home row, and the user can bind them in Keymap (R14).

Next and previous use the row order of `ReviewNavigation` (outline/16 details §Order of rows), which already skips rows the filter, Hide Reviewed and the find field hide (R10), restricted to rows with a mark, and select through `OutlinePanel.select(item)` as "Next Change" does. Then they scroll the editor of the row's first commented line so the line is in view (R11); when both sides have one, the new side wins.

"Show Review Threads" calls `ReviewCommentsAdapter.toggleThreads(editor, line)` for each commented line of the selected row, or of the caret's row when it is used in an editor without a marked selected row, on both sides. The plugins' `toggleComments` shows all threads of a line when none is shown and hides them otherwise. The model does not say whether a line's threads are shown, so each line flips as a click on its gutter icon would (R12).

### 6. Setting (R1, R18)

`SettingsState.reviewCommentMarks = true`, the checkbox "Show review comments in the outline" in the "Interface" group after "Fold minor declarations in the editors" until "Show review buttons on changes" exists (settings/01 R44). A settings change calls `pollComments()`, which drops the lines when the setting is off and reads them again when it is on, so open outlines redraw from the kept result (R18). With it off nothing is drawn, the status line part is left out and the three actions are hidden (R17).

### 7. Failures (R19)

Every call goes through `ReviewCommentsAdapter`, guarded by `GuardedFeature.REVIEW_COMMENTS`; when it is off the outline behaves as with the setting off (R19).

## Tests

| Requirement | Check |
| --- | --- |
| R1, R18 | `SmartDiffSettingsTest` `test outline 28 R1 review comment marks are on by default`; `SmartDiffConfigurableTest` `test outline 28 R1 the checkbox is in the Interface group`; `CommentMarksEditorTest` `test outline 28 R18 the setting off removes the marks without comparing again` |
| R2 to R4, R8, R11 | `CommentMarksTest` (pure): lines in a method, in a nested class's method and in the class itself, in a container shown for its children, on the old side of a moved method, outside every row, on both sides of one row; the status line's text |
| R5, R8, R16 | `CommentMarksEditorTest` `test outline 28 R5 R8 R16 the accessible name and the status line say it, the row text does not` |
| R2, R6, R7 | `CommentMarksEditorTest` `test outline 28 R2 R6 R7 marks follow the model as it appears, changes and goes`, with a fake `CodeReviewEditorGutterControlsModel`; each `pollComments()` stands for one tick of the 500 ms timer |
| R9, R11, R15 | `CommentMarksEditorTest` `test outline 28 R9 R11 next and previous step through the marked rows`, from the diff and from either editor; the caret is on the commented line |
| R10 | `CommentMarksEditorTest` `test outline 28 R10 rows hidden by Hide Reviewed are skipped`; the filter and the find field hide rows the same way, through the rows the tree shows |
| R12, R13, R15 | `CommentMarksEditorTest` `test outline 28 R12 R13 R15 show review threads toggles each commented line of the row`: the fake records `toggleComments` for each line, from the outline and from the editor's caret, and the mark is found at the row's end |
| R14, R17 | `CommentMarksEditorTest` `test outline 28 R14 R17 the actions are registered without shortcuts and hidden outside a review diff`; `CommentOnChangeActionTest` `test outline 27 R1 R2 the action is registered and its shortcut does not clash` checks the menu group |
| R19 | `ArchitectureTest` (only the adapter uses the review classes); `OptionalDescriptorTest`, `PluginLoadingTest` |

Manual check, with the pull and merge request of [outline/27](27-comment-on-a-change-details.md#tests): the outline marks the commented methods; a new comment, posted from the plugin, adds a mark within a second; resolving a thread while the plugin hides resolved threads removes it; next and previous step through the marked rows; "Show Review Threads" hides and shows a method's threads; reply in a thread and see it on the website. Check the mark in the light and dark themes and with a screen reader's row announcement.
