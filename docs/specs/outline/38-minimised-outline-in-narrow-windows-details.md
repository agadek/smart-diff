# Minimized outline in narrow windows: details

Status: implemented, 2026-12-23; R9 implemented 2026-12-24

**Feature:** [Minimized outline in narrow windows](38-minimised-outline-in-narrow-windows.md)

## Design

### When to minimize

`OutlineController.start` watches the splitter that holds the editors and the outline. The first time the splitter has a width while it is on screen, from a resize, from being shown, or already when the controller starts, the controller calls `diffShown(width)` and stops watching (R2). A diff that never shows, such as one in a headless test, is never minimized for its width.

`diffShown` minimizes only when the setting is on, `SmartDiffSettings.outlineUsed` is true (R9), the outline is visible and open, the diff was not opened to show a row, the window has not kept the outline open (R4), and the width is above 0 and below `JBUI.scale(1600)` (R2, R3, R8). It sets `isMinimised` and `isMinimisedForWidth` without writing `outlineMinimised`, so the remembered state stays as it was (R5).

1600 pixels leave each editor about 550 pixels beside a docked outline of about 450 pixels, roughly 70 characters of code in the default font; a narrower diff cuts typical Java lines.

### Until the outline has been used (R9)

`OutlineController.outlineUsed()` sets `SmartDiffSettings.outlineUsed`, an application setting with no checkbox. The panel calls it on a mouse press or a key press in the outline's tree, which a row selected by the plugin, such as a reveal or caret follow, does not cause. `setState` calls it for a mark or flag set or removed, and `setMinimised(false)` for a restore from the strip.

### Keeping it open

`setMinimised(false)` on an outline minimised for its width puts `OutlineVisibility.KEPT_OPEN` in the diff context, which the window's viewers share, so the next files of the window open with the panel (R4). Minimizing by hand clears `isMinimisedForWidth` and works as before.

### The strip's number

`OutlineStrip.show(detail, count)` sets the restore button's text to the count, below the icon in the small font, `99+` above 99 (R6). While the outline is minimised, `OutlineController.stripCount` counts `OutlineModel.markableNodes` that are not in the reviewed set, for an analyzed or partial result only. The strip is updated with every state the outline shows, so a mark, which rebuilds from the kept result, updates it without a new comparison (R7).

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` page order and the checkbox; `SettingHelpTest` checks the toggle's help like every other |
| R2, R3, R5, R8 | `OutlineIntegrationTest`: once the outline was used, `diffShown(1200)` minimizes without changing `outlineMinimised`; `diffShown(1800)` does not; the setting off does not; an outline already minimized or hidden stays as it was |
| R4 | `OutlineIntegrationTest`: restoring keeps the next file of the window open at 1200 pixels, and a new window minimizes again |
| R8, R9 | `OutlineIntegrationTest` `test outline 38 R9 a narrow diff keeps the outline open until it has been used`: before any use `diffShown(1200)` keeps the panel; a key press in the tree sets the setting and the next narrow diff minimizes |
| R6, R7 | `OutlineIntegrationTest`: the strip shows the number of changes, one less after a mark, and none once all are reviewed; `OutlineIntegrationTest` `the strip caps its number`: `99+` above 99 and no text for null |
| R2 | Manual check: open a diff from the Commit tool window on a 1440-pixel screen and on a 1920-pixel one |
