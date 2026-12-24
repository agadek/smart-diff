# A calmer divider: details

Status: implemented, 2026-12-23

**Feature:** [A calmer divider](44-calmer-divider.md)

## Design

### Which changes show their arrows (R2, R3)

`SimpleDiffViewer` builds each change's highlights and gutter operations in a `SimpleDiffChangeUi` that it gets from `createUi`. `FilteringDiffViewer` overrides `createUi` with `ArrowsChangeUi`, whose `doInstallActionHighlighters` adds the platform's two gutter operations, the apply and revert arrows, only when `showsArrows(change)` holds: the setting is off, or the change is `pointedChange` or `caretChange` (R2, R5).

The viewer listens to mouse motion in both editors. A move over the text, the line numbers, the annotations or the line markers sets `pointedChange` to the change that holds the pointer's line on that side, unless no change holds it, in which case the last pointed change stays (R3). A caret listener on both editors sets `caretChange` the same way. Whenever either changes, the previous and the new change's `ArrowsChangeUi.refresh()` add or dispose their operations.

A change that is destroyed, for example when the viewer compares again, forgets its UI and stops being the pointed or the caret change. The viewer remembers the side and line last pointed at and the side the caret last moved in (the current side until then); once `apply`'s runnable has set the new changes, it finds the pointed and the caret's change again from those and the caret's real position and refreshes their UIs. `invalidate`, after an edit, removes the operations as the platform does, and `refresh` adds none to an invalid change.

### The setting (R1, R4)

`arrowsWherePointing` is display-only. The viewer subscribes to `SmartDiffSettings.CHANGED` and refreshes every change's UI, so open diffs follow the setting at once without a new comparison (R4).

### What stays the same (R6)

The operations are the platform's own, made by `SimpleDiffChangeUi.doInstallActionHighlighters`, so their icons, tooltips and clicks are the native ones. Keyboard actions that replace changes call the viewer directly and do not use the operations. Only `FilteringDiffViewer` overrides `createUi`.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` page order and the checkbox; `SettingHelpTest` checks the toggle's help like every other |
| R2, R3, R4, R5 | `OutlineIntegrationTest` `test outline 44 the SMART Diff viewer shows apply arrows only on the pointed and the caret change`: the caret's change at open, no arrows once the caret leaves it, then the pointed change's, the other side's change, the pointed change kept over a line with none, the caret's change too, every change with the setting off, and only the pointed change again when it is turned on, then the real caret's change, and both kept after a recompare |
| R6 | Manual check: applying a change by its arrow and by the keyboard in an editable diff |
