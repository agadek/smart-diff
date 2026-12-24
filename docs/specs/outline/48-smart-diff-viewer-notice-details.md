# Point people to the SMART Diff viewer: details

Status: implemented, 2026-12-24

**Feature:** [Point people to the SMART Diff viewer](48-smart-diff-viewer-notice.md)

## Design

### Switching the viewer (R2, R6)

The platform's diff window is a `DiffRequestProcessor`. Its viewer list calls the processor's private `switchToDiffTool(DiffTool)`, which moves the tool to the top of the window's order, saves that order for the window's place in `DiffSettingsHolder` and shows the request again. No public API reaches it: the old toolbar's `ComboBoxAction` builds its menu in a protected method, the new toolbar's `DiffToolChooser` is experimental, and the processor reads the saved order only when it is created.

`ViewerSwitch` finds the processor from the viewer's `DiffContext`, which is the processor's inner `MyDiffContext`, through its outer instance field, and calls `switchToDiffTool` by reflection, with the registered `FilteringDiffTool` from the `DiffTool` extension point. It is listed in [docs/PLATFORM-API.md](../../PLATFORM-API.md) and runs under `GuardedFeature.VIEWER_SWITCH`. `ViewerSwitch.of(context)` returns null, and the notice does not show, when the context is not a processor's, when the method or field is missing, or when the context names a tool with `DiffUserDataKeysEx.FORCE_DIFF_TOOL` (R6). When the method cannot be called, the feature turns off for the session and logs one warning. When the window itself fails while it shows the request again, that failure is logged and the switch stays on.

### When it shows (R1, R3 to R5, R7, R8)

`OutlineController.updateViewerNotice()` runs when the controller starts and on every settings change. The notice is wanted when the viewer is a `SimpleDiffViewer` but not a `FilteringDiffViewer`, the outline is visible and not minimised, `ViewerSwitch.of(context)` is not null, and the place is not in `SmartDiffSettings.smartDiffViewerNoticeDone`. The place is the context's `DiffUserDataKeys.PLACE`, or `Default` when it names none (R3). A controller in a `FilteringDiffViewer` adds its place to that set when it starts (R5). "Not now" adds the place and publishes `SmartDiffSettings.CHANGED`, so every open outline of that place takes its notice away (R4). "Switch to SMART Diff viewer" switches; the new viewer's outline then records the place.

`OutlineController.viewerNoticeText()` picks the wording from "Color changes by kind", "Label the sides Before and After" and `SideTitles.leftIsEarlier` for the diff's change, or null for no notice (R8). A settings change swaps the notice when its text changes.

`OutlinePanel.showViewerNotice` puts the notice, in the look of the legend notice, into its own holder under the legend notice's. Like that one it never widens the outline's minimum.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2, R4, R5, R7 | `OutlineIntegrationTest`: the native viewer of a diff panel shows the notice; "Switch to SMART Diff viewer" shows the same request in a `FilteringDiffViewer` with no notice and records the place; "Not now" takes it away and a new diff of that place has none, while a diff of another place still has it |
| R3 | `OutlineIntegrationTest`: a context without a place counts as `Default` |
| R8 | `OutlineIntegrationTest` `test outline 48 R8 the notice names only what the viewer would add`: a commit's change names both, a diff without a change only the colors, each setting off drops its part, and with both off the notice goes away |
| R6 | `OutlineIntegrationTest`: a context that names its tool, and a context that is not a processor's, give no switch and no notice |
| R2 | Manual check: in a pull request and in the Git log, with the native viewer picked, switch from the notice, close the window and open another diff of the same kind |
