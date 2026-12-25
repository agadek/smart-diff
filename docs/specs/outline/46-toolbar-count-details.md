# One count in the toolbar: details

Status: implemented, 2026-12-23; R2 and R4 amended and R7 added 2026-12-24

**Feature:** [One count in the toolbar](46-toolbar-count.md)

## Design

### The count (R2, R4)

`SimpleDiffViewer` shows its count in a status panel on the toolbar, whose text comes from the protected `getStatusTextMessage()`. `FilteringDiffViewer` overrides it: it asks the viewer's `OutlineController` for `toolbarCount()`, which is null while the setting is off, the outline's state is not `Shown` or no change can be marked. Otherwise it is a `ToolbarCount` of the markable changes and the reviewed ones among them, the same sets the summary's `R/N reviewed` part counts. `ToolbarCount.text` writes `N changes · R/N reviewed`, and `ToolbarCount.tooltip` the text of R7, which is set on the status panel itself: its label has no tooltip of its own, so the panel's shows over it. With no count the native text is used (R4).

### Keeping it current (R3)

`OutlineController.show`, which every new state and every rebuild after a reviewed mark or a filter change goes through, and `settingsChanged` call `FilteringDiffViewer.outlineChanged()`, which updates the status panel.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` place, checkbox and page order; `SettingHelpTest` checks the toggle's help like every other |
| R2, R3, R4, R7 | `OutlineIntegrationTest` `test outline 46 the SMART Diff viewer's toolbar counts the outline's changes`: the count, its tooltip, the reviewed part after a mark, the count while the filter hides every row, and the native count with the setting off |

## Right margin (R9)

`FilteringDiffViewer.onInit` gives the platform's status panel an empty border of 2 px on the left and 10 px on the right (scaled), which with the label's own 2 px inset keeps the count 12 px from the toolbar's edge. The platform's panel has 2 px on each side, which put the long change-set count against the window's edge. Checked by hand in a diff opened as an editor tab.
