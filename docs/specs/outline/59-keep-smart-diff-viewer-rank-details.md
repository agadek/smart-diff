# Keep the SMART Diff viewer's rank in the viewer order: details

Status: implemented, 2026-12-29

**Feature:** [Keep the SMART Diff viewer's rank in the viewer order](59-keep-smart-diff-viewer-rank.md)

## Design

### How a diff window picks its viewer

The platform keeps one viewer order per kind of diff window (place): `DiffSettingsHolder.DiffSettings.getSettings(place).diffToolsOrder`, a list of tool class names. `DiffRequestProcessor.getToolOrderFromSettings` tries the listed tools first, then every other tool in the order of `DiffManagerEx.getDiffTools()`, where `diff.DiffTool` extensions come before the IDE's `SimpleDiffTool` and `UnifiedDiffTool`. The window shows the first tool whose `canShow` accepts the request. When the reviewer picks a viewer, the window puts it in the place of the viewer it replaces and saves the whole order (`moveToolToTop` and `updateToolOrderSettings`, the same from 2025.1 to 2026.3).

So where the order does not list it, the SMART Diff viewer opens only because it is a plugin tool and nothing listed accepts the file. A plugin that lists `SimpleDiffTool` there, as Markdown Review 1.6.0 does for its "Default viewer = Text" setting, makes every file open in the IDE's viewer; that plugin's switch back to a rendered viewer moves only its own tools, so the IDE's viewer stays ahead.

### Pin (R1 to R3)

`ViewerOrderPinStartup`, a `postStartupActivity`, runs `ViewerOrderPin.pinAll` on the event dispatch thread when a project opens. It goes through the places Markdown Review also rewrites (`ViewerOrderPin.KNOWN_PLACES`: `Default`, `ChangesView`, `CommitDialog`, `VcsLogView`, `VcsFileHistoryView`, `ShelveView`, `Blank`, `External`) and every place in `DiffSettingsHolder`'s saved state. For each, `ViewerOrderPin.pinned(saved, registered)`:

- returns null, and the place is left as it is, when the saved order lists `FilteringDiffTool` (R3) or the tool is not registered;
- otherwise returns the saved order followed by every registered tool it leaves out, in registration order. That is the order the window already tries the tools in, so every file opens in the same viewer (R2). A saved name of a tool that is not loaded, such as a disabled plugin's, keeps its place, as the platform keeps it.

After the first run every place lists the tool, so later runs change nothing.

### Another plugin's rewrite (R4)

With the order listed in full, the SMART Diff viewer is ahead of the IDE's side-by-side viewer wherever it was the default. A plugin that lists `SimpleDiffTool` first only when no text viewer is listed yet finds one already listed and keeps the order; one that moves only its own tools does not change their relative order.

The pin runs on project open, and another plugin's own startup step may run before it. If that step lists the IDE's viewer first, as Markdown Review 1.6.0 does once after its installation with the Text setting, the pin keeps that order (R2): the out of scope case.

### Failure (R5)

`pinAll` catches a `RuntimeException`, logs one warning and leaves the orders as they are. `DiffSettingsHolder` is in an `impl` package but public and not marked internal; Plugin Verifier reports nothing for it, so it is not in the [platform API inventory](../../PLATFORM-API.md).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `ViewerOrderPinTest`: an empty order, one with another plugin's tool and one with the IDE's viewer are written in full in the order the window tries them; a saved tool that is not loaded keeps its place |
| R1, R2, R3 | `ViewerOrderPinTest`: `pinAll` keeps the effective order of every known place, lists the SMART Diff viewer everywhere and changes nothing when it runs again |
| R3 | `ViewerOrderPinTest`: an order that lists the SMART Diff viewer, and a registry without it, are left alone |
| R4 | `ViewerOrderPinTest`: Markdown Review 1.6.0's Text rewrite applied to a pinned order keeps the SMART Diff viewer first for code |
| R5 | Code review: the catch in `pinAll` |
