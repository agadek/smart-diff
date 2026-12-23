# Follow moved code: details

Status: implemented, 2026-12-23

**Feature:** [Follow moved code](42-follow-moved-code.md)

## Design

### When to follow

`OutlineController.followLastCaret` reveals the row under the caret without scrolling the editors (outline/07). Right after that, when `followMovedCode` is on, the revealed row is now the selected one, it is `moved`, and it has no extra `frames`, the controller calls `OutlineNavigator.follow(row, fromOld)`, with `fromOld` for a caret in the old editor (R2, R4). Caret follow already skips a hidden or minimized outline, a focused outline and a caret inside the selected row, so those never follow (R4). Declarations that moved and code moves inside a declaration (`ItemKind.CODE_MOVE`) are both `moved` rows.

### Scrolling the other end into place

`select(row, scroll = false)` has framed both ends. `follow` takes the frame of each end with `scrollFrame` and maps the top of the caret editor's visible area through `FrameScrollMapping`, the mapping a selected row's scroll sync uses (outline/01 R25). It scrolls the other editor to that top without animation, with the platform's synchronized scrolling paused, so the caret editor does not move (R2).

### Keeping the ends aligned

While Synchronize scrolling is on, `follow` starts a `FrameScrollSync` over the two frames, as `select` does for a selected row, so the pair stays aligned until a frame leaves view (R3). `clear`, run by every new selection and when the selection is cleared, stops it and drops `followedTop` (R6). Neither editor is scrolled back: the platform's line alignment resumes with the next scroll.

The setting is display-only: changing it compares nothing again and rebuilds nothing.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` page order and the checkbox; `SettingHelpTest` checks the toggle's help like every other |
| R2 | `OutlineIntegrationTest`: the caret on the old end selects the moved row, frames both ends and scrolls the new editor one line down, where the new end starts; the caret on the new end scrolls the old editor to its top, where the old end starts |
| R3 | `OutlineIntegrationTest` `test outline 42 R3 the followed ends stay aligned while the caret's editor scrolls`: in editors sized like a diff window, the ends are aligned and held with Synchronize scrolling on, and scrolling the caret's editor by a line scrolls the other by the same line and keeps them aligned |
| R4 | `OutlineIntegrationTest`: a changed method that did not move scrolls nothing |
| R5 | `OutlineIntegrationTest`: with the setting off the moved row is selected and nothing scrolls |
| R6 | `OutlineIntegrationTest`: selecting another row ends the follow; clearing the selection ends it, and in the R3 test also releases the held pair |
| mapping | `FrameScrollSyncTest` covers `FrameScrollMapping` (outline/01 R25) |
