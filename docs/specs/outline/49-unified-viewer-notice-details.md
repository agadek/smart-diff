# Say why the outline is missing in the unified viewer: details

Status: implemented, 2026-12-24

**Feature:** [Say why the outline is missing in the unified viewer](49-unified-viewer-notice.md)

## Design

`OutlineDiffExtension` handles a `UnifiedDiffViewer` with the same checks as a two-sided viewer: two document contents of one language that the outline supports, and plain text only with an engine or the line comparison (R4). It then adds a `UnifiedViewerNotice` to the `BorderLayout` east of the viewer's `DiffPanelBase`, where the minimised outline's strip goes in a side-by-side viewer, only while the window's `OutlineVisibility.VISIBLE`, or else `SmartDiffSettings.showOutline`, is on. No `OutlineController` is created, so nothing is compared and nothing is drawn in the editor (R5).

The notice is a narrow panel with a top border line and wrapped text. Its link calls `ViewerSwitch.switchTo` with the `FilteringDiffTool` (R2). When `ViewerSwitch.of(context)` is null, the second line asks the reviewer to pick a side-by-side viewer in the viewer list instead (R3).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `SmartDiffViewerNoticeTest`: a diff panel in the unified viewer shows the notice with its link; the link shows the same request in a `FilteringDiffViewer` |
| R3 | `SmartDiffViewerNoticeTest`: without a switch the notice says to pick a side-by-side viewer |
| R4 | `SmartDiffViewerNoticeTest`: with the outline off there is no notice |
| R1 | Manual check: pick the unified viewer from the viewer list in a diff from the Commit tool window |
