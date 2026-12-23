# One count in the toolbar: details

Status: implemented, 2026-12-23

**Feature:** [One count in the toolbar](46-toolbar-count.md)

## Design

### The count (R2, R5)

`SimpleDiffViewer` shows its count in a status panel on the toolbar, whose text comes from the protected `getStatusTextMessage()`. `FilteringDiffViewer` overrides it: it asks the viewer's `OutlineController` for `toolbarCount()`, which is null while the setting is off, the outline's state is not `Shown`, the outline lists no change row or no change can be marked. Otherwise it is a `ToolbarCount` of the markable changes and the reviewed ones among them, the same sets the summary's `R/N reviewed` part counts. `ToolbarCount.label` writes `N changes · R/N reviewed` and the line blocks, the viewer's changes that are neither skipped nor excluded, in the context help colour, as HTML for the panel's label. With no count the native text is used (R5).

### The arrows (R3)

The toolbar's arrows and the Previous and Next Difference actions read `DiffDataKeys.PREV_NEXT_DIFFERENCE_ITERABLE`, which `DiffViewerBase` fills from `getDifferenceIterable()`. `FilteringDiffViewer` wraps the native iterable in `OutlineStepping`: while the outline has a toolbar count, `canGoNext` and `canGoPrev` say whether `ReviewNavigation` finds a change row after or before the selection, and `goNext` and `goPrev` call `OutlineController.goToChange`, the same as "Next Change" and "Previous Change". Without a count every call goes to the native iterable.

### Keeping it current (R4)

`OutlineController.show`, which every new state and every rebuild after a reviewed mark or a filter change goes through, and `settingsChanged` call `FilteringDiffViewer.outlineChanged()`, which updates the status panel.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` place, checkbox and page order; `SettingHelpTest` checks the toggle's help like every other |
| R2, R3, R4, R5 | `OutlineIntegrationTest` `test outline 46 the SMART Diff viewer's toolbar counts and steps through the outline's changes`: the count with the grey line blocks, the reviewed part after a mark, the down arrow selecting the next change row, and the native count with the setting off |
| R3 | Manual check: the toolbar's arrows at the last change go to the next file in a diff of several files |
