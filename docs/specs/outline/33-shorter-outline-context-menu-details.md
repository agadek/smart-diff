# A shorter outline context menu: details

Status: implemented, 2026-12-22

**Feature:** [A shorter outline context menu](33-shorter-outline-context-menu.md)

## Design

`OutlinePanel.reviewedActionGroup` lists the actions in the order of R1 to R3. The registered actions are looked up by id, so Keymap, the action's own `update` and its shortcut are unchanged (R4). `goToGroup` is a popup `DefaultActionGroup` owned by the panel that takes the navigation and comment mark actions by id from `GO_TO_ACTIONS`, so the registered `SmartDiff.ReviewNavigation` and `SmartDiff.ReviewComments` groups stay as they are for Keymap and for the Changes tree's submenu. Copy Structural Summary stays at the top level because the outline has no other copy action, and a submenu of one entry would only add a hover. An action that hides itself also leaves the submenu; a submenu whose actions are all hidden is hidden by the platform.

## Tests

| Requirement | Test |
| --- | --- |
| R1 to R3 | `OutlineIntegrationTest` `test outline 33 R1 R2 R3 the context menu is short and grouped` |
| R4 | `OutlineIntegrationTest` `test outline 16 R1 …` (navigation in Go To), `test outline 12 R2 …`, the copy summary test; `CommentOnChangeActionTest` `test outline 27 R1 R2 …` |
