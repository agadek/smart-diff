# Review buttons: details

Status: implemented, 2026-12-15

**Feature:** [Review buttons](26-review-buttons.md)

## Slices

The feature is built in four pull requests, each with its own tests:

1. **Outline:** the review-later flag (R16 to R29), the buttons on outline rows (R1 to R9, R11 to R15) and the setting.
2. **Diff editors:** the buttons on declarations in the editors (R37 to R44).
3. **Trees:** the Changes tree and the review trees (R30 to R33, R36).
4. **Comment button:** R4 and R10 in the outline, the editors and the trees, once "Comment on This Change" (outline/27) is merged.

## Design

### The review-later flag in storage (R16, R17, R23)

- `ReviewedMark` gains `state: String = REVIEWED`, with the values `REVIEWED` and `LATER`. Marks stored before this feature have no `state` attribute and load as `REVIEWED`, so nothing has to migrate.
- A stored mark is still unique by `(fileKey, path, fingerprint)`: `ReviewedMarks.add(fileKey, marks, state)` replaces a mark with the same key and the other state, so a change is never both (R17).
- `applyMarks` returns `Reviewed` with a new `later: Set<ChangeNode>` next to `reviewed`. Stale detection (outline/12 R8), the 10 000 limit and `CHANGED` events treat both states alike, so R23 needs no new code path.
- `removePaths(fileKey, paths, state)` removes only marks of that state, so "Unmark Reviewed" leaves a flag alone. `clear(fileKey)` removes both (R22).
- A controller with no file key keeps both states in its local list (outline/12 R10).

### Rows, summary and filter (R18 to R20, R24, R28, R29)

- `OutlineItem` gains `later: Boolean`, set by `OutlineModel.Builder.marked` from `Reviewed.isLater(item)`: every markable node of the row is in `later`, the same rule as `isReviewed` (R19).
- `rowLabels` appends `review later` after the other labels, in `SimpleTextAttributes.REGULAR_ATTRIBUTES`, so it is not grey and the title is not greyed (R18). `OutlineItem.label`, the accessible name, gains it too (R34).
- `OutlineModel.summaryParts` adds `K to review later` right after the reviewed part, only when K is above 0 (R20, R29). The status line of outline/16 builds its text from the same parts, so `K to review later` starts it when nothing is reviewed (R28).
- `SmartDiffSettings.onlyReviewLater: Boolean = false` is a display setting. `OutlineModel.isHidden` treats a node that is not in `later` as hidden while it is on, with the container rules of a hidden type, and counts it in `N hidden` (R24). The toggle is "Show Only Review Later", after "Hide Reviewed" in the change type filter menu. Hide Reviewed and Show Only Review Later can both be on; a node is then shown only when it is flagged, since a flagged node is never reviewed (R17).

### Navigation (R25 to R27)

- `OutlineController.isUnreviewed` stays as it is for "Next Change" and "Previous Change". "Mark Reviewed and Next" uses a new `isToDo(item)`: unreviewed and not every node flagged (R25).
- `allReviewedText(hidden, later)` adds `, K to review later` when K is above 0 (R26).
- `ReviewAcrossFiles` asks the next file's controller whether it has a to-do row instead of an unreviewed row, so a file with only reviewed and flagged changes is passed (R27).

### Buttons on outline rows (R1 to R15)

- A `RowButtons` helper on `OutlinePanel.tree` tracks the row under the pointer with a `MouseMotionListener` and clears it on `mouseExited`. Only a row with a markable node, by `Reviewed.nodesOf(item)`, gets buttons (R2).
- The tree, already an anonymous `Tree`, overrides `paintComponent` to paint the buttons of the hovered row after the rows: a strip at the right edge of the viewport's visible rectangle, filled with the row's background (the selection colour when the row is selected), holding the three icons 16 px each with 4 px gaps, scaled by `JBUI.scale` (R3, R12, R13).
- Icons: "Mark as Reviewed" uses `AllIcons.Actions.Checked`, "Review Later" `AllIcons.Vcs.History`, "Comment on This Change" `AllIcons.General.Balloon`. A button whose state is set on every node of the row is drawn on the platform's toggled-button background, `JBUI.CurrentTheme.ActionButton.pressedBackground()`, so the state does not rely on the icon alone (R9).
- `mousePressed` on a button selects the row through the tree's own selection, which shows it in the editors as a click does, then calls `controller.toggleReviewed(item)` or `controller.toggleLater(item)`, and consumes the event so the tree's UI does not start a drag or a second selection (R6, R7, R8, R11). A double-click on a button counts as two presses on it, never as a double-click on the row.
- The tree's `getToolTipText(MouseEvent)` returns the button's text with its shortcut from `KeymapUtil.getFirstKeyboardShortcutText` for the button's action id (R5): in the outline, "Mark as Reviewed" uses the key that toggles the mark (`OutlineKeys.toggleKey()`) and "Review Later" the shortcut of `SmartDiff.ReviewLater`, or of `SmartDiff.RemoveReviewLater` while every node of the row is flagged. In the trees, the tooltips use the shortcuts of the trees' own actions (`SmartDiff.ChangesTree.MarkReviewed`, `SmartDiff.ChangesTree.ReviewLater` and their remove counterparts), never Space, since Space keeps its platform meaning there (changes-tree/09 R11). Over the row but not a button, it returns the row's full text from `rowTooltip` (R12).
- The buttons are painted, not components, so they are not in the focus order and the tree's keyboard handling is unchanged (R34).
- `SmartDiffSettings.showReviewButtons: Boolean = true` is a display setting; with it off, `RowButtons` paints nothing and claims no event (R14, R15). It is on the settings page in the "Interface" group after "Fold minor declarations in the editors" ([settings/01](../settings/01-settings-page.md) R43).

### Actions (R21, R22)

- `SmartDiff.ReviewLater` ("Review Later") and `SmartDiff.RemoveReviewLater` ("Remove Review Later") are two actions registered in `plugin.xml`, in Keymap under SMART Diff and with no default shortcut. In the outline's context menu they follow "Unmark Reviewed": Review Later is enabled when the selected row has an unflagged node, Remove Review Later when it has a flagged one, by the same rules as Mark and Unmark (outline/12 details). The "Review Later" button runs one or the other by R8.
- "Mark as Reviewed" in the outline stays reachable from the keyboard by Shift+Space (outline/12 R2) and is not a separate Keymap action (R34).

### Buttons in the diff editors (R37 to R44)

- `EditorReviewButtons`, one per `OutlineController`, adds an `EditorMouseMotionListener` and an `EditorMouseListener` to each of the diff's two editors, and is disposed with the controller.
- **Which declaration:** on a mouse move, the offset under the pointer (`editor.xyToLogicalPosition`, then `logicalPositionToOffset`) is looked up in the container tree rows the controller shows, built from the same rows as the code labels of [outline/24](24-labels-in-the-code-details.md); the innermost row whose range on that editor's side holds the offset and whose `Reviewed.nodesOf(item)` is not empty wins (R39). The rows are the container tree rows after the change type filter, Hide Reviewed and Show Only Review Later, the rows code labels use (outline/24 R2, R10), so a hidden declaration gets no buttons, whichever view the outline shows; the find field does not hide a declaration here, as it does not hide its code label. A removed row has no new range and an added row no old range, so R40 follows from the ranges.
- **Where:** the header line is the line of `CodeLabels.headerOffset(text, range, name)`, the function outline/24 uses for R5, so the buttons and the code label share one line (R38). The buttons are one after-line-end inlay, `editor.inlayModel.addAfterLineEndElement(offset, InlayProperties().relatesToPrecedingText(true).priority(-10), renderer)`, at the end of that line, with a priority lower than the code label's so it comes after it (R37). The pointer anywhere in the blank rest of a line after a declaration's end counts as on the declaration, so a one-line declaration keeps its buttons while the pointer moves to them. Only the hovered declaration has the inlay; moving to another declaration disposes it and adds a new one, and moving off every declaration, or `mouseExited`, disposes it after 300 ms, so the pointer can travel from the code to the buttons without them going away.
- **Drawing:** the renderer paints the three icons of the outline buttons at 16 px with 4 px gaps, scaled by `JBUI.scale`, on the editor's background, and the toggled background of R9. An inlay is not part of the document, so R42's text and line-number rules hold, as they do for code labels.
- **Clicks:** `mousePressed` with `event.inlay` being the buttons' inlay hit-tests the x position against the icons and consumes the event, so the editor never moves the caret; the release and click that follow are consumed too, and the flag that marks them is cleared at every press. It calls `toggleReviewed(item)` or `toggleLater(item)` on the container tree row, which never needs the row to be shown. Before that, `controller.selectRowWithoutNavigating(item)` selects the row when the outline shows the container tree and the find field leaves the row shown; in the refactorings view, or with the row hidden by the find field, the selection stays as it is (R41). Selecting without navigating keeps the caret and the scroll position: the selection still updates the outline's absence note and tells the controller of the new row, and only the editors' move is left out. The Comment icon, shown only where `CommentOnChangeAction.targetFor` finds lines the review plugin accepts for the row (R4), runs the action's comment on that row (R10).
- **Tooltips:** while the pointer is over an icon, the mouse motion listener finds the icon by its x position in the inlay's bounds and shows the text of R5 for it with `IdeTooltipManager`, and hides it when the pointer leaves the icon (R42).
- **Edits and the setting:** a document change disposes the inlay and ignores mouse moves until the controller shows a new result (R43). The listeners check `SmartDiffSettings.showReviewButtons`, whether the outline is minimized ([outline/54](54-one-key-per-action-details.md)) and the viewer kind on each move, so turning any of them off removes the inlay at the next move and adds nothing (R44, R15).

### Changes tree and review trees (R30 to R33)

- `ReviewProgress` carries `later` next to `reviewed`, `ReviewProgress.copy` sets `OutlineItem.later`, and the file summary adds `K to review later` by the rules of R20 (R31).
- `ReviewLaterInTreeAction` (`SmartDiff.ChangesTree.ReviewLater`) and `RemoveReviewLaterInTreeAction` (`SmartDiff.ChangesTree.RemoveReviewLater`) extend `ReviewedTreeAction` and sit after "Unmark Reviewed" in `smartdiff-vcs.xml` (R32). `ClearReviewedInTreeAction` calls `ReviewedMarks.clear`, which removes both states (R36). The trees' filter reads `onlyReviewLater` (R33).
- The button tooltips follow R30.
- The trees belong to the platform, so the buttons cannot be painted by overriding the tree. `ChangesTreeSetup.configure` installs `TreeReviewButtons`, a small child component of the tree that is not focusable (R34). The tree's mouse motion listener places it at the right edge of the visible tree on the hovered row while that row has a markable change and "Show review buttons" is on; it hides when the pointer leaves the tree for anything but the buttons, or the row has none. It takes its own presses, releases and clicks, so the tree never selects, opens or expands the row behind it, and the selection stays as it is. A click runs the same writes as the context menu's actions on that one row: a declaration row's own changes, or a file row's whole file. The trees are rebuilt from the cached summaries, and the buttons find the row under the pointer again when they are painted, so the toggled state shows at once.

### Comment button (R4, R10)

- `RowButtons.buttons(comment)` gives the buttons in order, with `COMMENT` (`AllIcons.General.Balloon`) last only when "Comment on This Change" is enabled for the row; the strip's width and the hit areas follow the count, so a row without it shows the other two buttons at the right edge (R3, R4). The tooltip is "Comment on This Change" with the shortcut of `SmartDiff.CommentOnChange` (R5).
- Outline and diff editors: `OutlineController.canComment(item)` is true when `CommentOnChangeAction.targetFor(controller, item)` has lines, the condition under which the action is enabled; `commentOn(item)` comments on that row. The outline selects the row first (R6); the editors select it without moving the editors (R41), and the comment then puts the caret on the commented line as the action does.
- Trees: only a declaration row of a pull or merge request tree gets the button, by `CommentOnChangeAction.treeTargetFor(tree, node)`; a click selects the row and opens it as the action does from the tree's context menu (outline/27 R11, R12).

### Edge cases

- **Narrow outline:** when the visible width is less than the button strip plus 40 px, no buttons are painted; the context menu and the keys still work.
- **Row under the pointer changes without a mouse move:** a rebuild after a marks event or a filter change clears the hovered row, and the next mouse move sets it again.
- **Find field:** rows the find field leaves out have no buttons, since they are not shown.
- **Relationship rows** in the refactorings view have buttons when they link a markable node, and act on every node they link (outline/12 R13).

## Tests

| Test | Checks |
| --- | --- |
| `ReviewedMarksTest`: a `LATER` mark is applied, replaces a `REVIEWED` mark and the other way round, a mark without `state` loads as reviewed, stale `LATER` marks are dropped, clear removes both | R16, R17, R22, R23 |
| `ReviewedOutlineModelTest`: `review later` label and accessible name, not greyed, container rule, `K to review later` in the summary and its absence without flags, Show Only Review Later with containers and the hidden count | R18, R19, R20, R24, R29, R34 |
| `ReviewNavigationTest`: Mark Reviewed and Next passes flagged rows, Next and Previous stop at them, the `, K to review later` message | R25, R26 |
| `ReviewAcrossFilesTest`: a file with only reviewed and flagged changes is passed | R27 |
| `RowButtonsTest`: hit areas by row and width, no buttons on unmarkable rows or a narrow outline, tooltips with and without a shortcut, a press selects and toggles without a new comparison, the setting off paints nothing | R2, R3, R5 to R9, R11, R12, R14 |
| `OutlineIntegrationTest` outline 26: context menu Review Later and Remove Review Later, Clear Reviewed Marks clears flags, a second outline updates | R21, R22, R23 |
| `SmartDiffSettingsTest`: `showReviewButtons` on and `onlyReviewLater` off by default, persisted, counted as display settings | R1, R15, R24 |
| `EditorReviewButtonsTest` (slice 2): the innermost markable declaration under the pointer, the header line with and without code labels, old and new side for removed and added declarations, a click marks and flags without moving the caret, an edit removes the inlay, no inlay for a declaration hidden by the filter, Hide Reviewed or Show Only Review Later, a click with the refactorings view shown or with the find field hiding the row marks the declaration and keeps the selection, no inlay with the setting off, the outline hidden or in the unified viewer | R37 to R44 |
| `ReviewProgressTest` (slice 3): tree labels and counts, the Review Later actions and their menu, Show Only Review Later, Clear Reviewed Marks clears flags, the buttons on hovered declaration and file rows, no buttons without a summary or with the setting off, tooltips without Space | R30 to R33, R36 |
| Manual check, before each slice's pull request: the buttons and the toggled state in the light and dark themes, at 100 % and 200 % scale, in the outline, (slice 2) the diff editors and (slice 3) the Changes tree | R13, R42 |

The relationship benchmark and the corpus validation must give the same output as before (R35).
