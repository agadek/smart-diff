# First-run tips in one order: details

Status: implemented, 2026-12-25

Feature: [First-run tips in one order](56-first-run-tips.md)

## Design

### The count

`SmartDiffSettings.firstRunDiffs` counts the diffs of R1, up to `FirstRunTips.DONE` (3). `OutlineController` counts its diff once, when it first shows a result, and then updates its viewer notice, so the second diff's notice shows at once (R2).

The stored field defaults to `DONE`, so a stored state from before this feature, which has no such field, loads with every tip (R6). Only `noStateLoaded`, which the platform calls when nothing is stored, as in a new installation, sets it to 0.

### The gates

`FirstRunTips` holds the rules: `viewerNoticeAllowed` gates `OutlineController.viewerNoticeOpen` (R2), `keyHintsAllowed` gates `OutlinePanel.keyHints` (R3), and `legendDotAllowed` gates the help button's dot and tooltip in `OutlinePanel.legendAction` and `updateLegend`, also while `viewerNotice` is shown (R3, R4). `showViewerNotice` updates the button once its toolbar exists.

### Reset

`FirstRunTips.reset` calls `SmartDiffSettings.resetTips`, which clears `labelLegendHintShown`, `smartDiffViewerNoticeDone` and `tickViewedFilesAnswered` and sets the count to 0, then publishes `SmartDiffSettings.CHANGED`, so open outlines show the notice and the dot again (R8). `outlineUsed` is left, because it decides whether narrow diffs start minimised, not a tip.

## Tests

| Requirement | Check |
| --- | --- |
| R1 to R4 | `FirstRunTipsTest`: one more tip with each diff, the count stops, and the dot waits for the notice |
| R6 | `FirstRunTipsTest`: the default of a stored state |
| R8 | `FirstRunTipsTest`: the reset clears every flag and tells open outlines; `LabelLegendTest`: the legend's link |
| R2, R3, R5, R7 | Manual check in a new sandbox IDE: open three diffs from the Git log and see one tip more in each |
