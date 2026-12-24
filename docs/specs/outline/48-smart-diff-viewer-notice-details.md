# Point people to the SMART Diff viewer: details

Status: implemented, 2026-12-24

**Feature:** [Point people to the SMART Diff viewer](48-smart-diff-viewer-notice.md)

## Design

### Switching the viewer (R2, R6)

The platform's diff window is a `DiffRequestProcessor`. Its viewer list calls the processor's private `switchToDiffTool(DiffTool)`, which moves the tool to the top of the window's order, saves that order for the window's place in `DiffSettingsHolder` and shows the request again. No public API reaches it: the old toolbar's `ComboBoxAction` builds its menu in a protected method, the new toolbar's `DiffToolChooser` is experimental, and the processor reads the saved order only when it is created.

`ViewerSwitch` finds the processor from the viewer's `DiffContext`, which is the processor's inner `MyDiffContext`, through its outer instance field, and calls `switchToDiffTool` by reflection, with the registered `FilteringDiffTool` from the `DiffTool` extension point. It is listed in [docs/PLATFORM-API.md](../../PLATFORM-API.md) and runs under `GuardedFeature.VIEWER_SWITCH`. `ViewerSwitch.of(context)` returns null, and the notice does not show, when the context is not a processor's, when the method or field is missing, or when the context names a tool with `DiffUserDataKeysEx.FORCE_DIFF_TOOL` (R6). A failure while switching turns the feature off and logs one warning.

### When it shows (R1, R3 to R5, R7)

`OutlineController.updateViewerNotice()` runs when the controller starts and on every settings change. The notice is wanted when the viewer is a `SimpleDiffViewer` but not a `FilteringDiffViewer`, the outline is visible and not minimised, `ViewerSwitch.of(context)` is not null, and the place is not in `SmartDiffSettings.smartDiffViewerNoticeDone`. The place is the context's `DiffUserDataKeys.PLACE`, or `Default` when it names none (R3). A controller in a `FilteringDiffViewer` adds its place to that set when it starts (R5). "Not now" adds the place and publishes `SmartDiffSettings.CHANGED`, so every open outline of that place takes its notice away (R4). "Switch to SMART Diff viewer" switches; the new viewer's outline then records the place.

`OutlinePanel.showViewerNotice` puts the notice, in the look of the legend notice, into its own holder under the legend notice's. Like that one it never widens the outline's minimum.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2, R4, R5, R7 | `SmartDiffViewerNoticeTest`: the native viewer of a diff panel shows the notice; "Switch to SMART Diff viewer" shows the same request in a `FilteringDiffViewer` with no notice and records the place; "Not now" takes it away and a new diff of that place has none, while a diff of another place still has it |
| R3 | `SmartDiffViewerNoticeTest`: a context without a place counts as `Default` |
| R6 | `SmartDiffViewerNoticeTest`: a context that names its tool, and a context that is not a processor's, give no switch and no notice |
| R2 | Manual check: in the Commit tool window and in the Git log, switch from the notice, close the window and open another diff of the same kind |
