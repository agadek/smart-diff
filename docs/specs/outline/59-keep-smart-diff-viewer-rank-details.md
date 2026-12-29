# Keep the SMART Diff viewer's rank in the viewer order: details

Status: implemented, 2026-12-29

**Feature:** [Keep the SMART Diff viewer's rank in the viewer order](59-keep-smart-diff-viewer-rank.md)

## Design

### How a diff window picks its viewer

The platform keeps one viewer order per kind of diff window (place): `DiffSettingsHolder.DiffSettings.getSettings(place).diffToolsOrder`, a list of tool class names. `DiffRequestProcessor.getToolOrderFromSettings` tries the listed tools first, then every other tool in the order of `DiffManagerEx.getDiffTools()`, where `diff.DiffTool` extensions come before the IDE's `SimpleDiffTool` and `UnifiedDiffTool`. The window shows the first tool whose `canShow` accepts the request. When the reviewer picks a viewer, the window puts it in the place of the viewer it replaces and saves the whole order (`moveToolToTop` and `updateToolOrderSettings`, the same from 2025.1 to 2026.3).

So where the order does not list it, the SMART Diff viewer opens only because it is a plugin tool and nothing listed accepts the file. A plugin that lists `SimpleDiffTool` there, as Markdown Review 1.6.0 does for its "Default viewer = Text" setting, makes every file open in the IDE's viewer; that plugin's switch back to a rendered viewer moves only its own tools, so the IDE's viewer stays ahead.

### Pin (R1 to R3)

`ViewerOrderPinStartup`, a `postStartupActivity`, runs `ViewerOrderPin.pinAll` on the event dispatch thread when a project opens. It goes through the places Markdown Review also rewrites (`ViewerOrderPin.KNOWN_PLACES`: `Default`, `ChangesView`, `CommitDialog`, `VcsLogView`, `VcsFileHistoryView`, `ShelveView`, `Blank`, `External`) and every place in `DiffSettingsHolder`'s saved state. For each, `ViewerOrderPin.pinned(saved, registered)`:

- returns null, and the place is left as it is, when the saved order lists every registered tool or `FilteringDiffTool` is not registered;
- when the saved order leaves `FilteringDiffTool` out, returns the saved order followed by every registered tool it leaves out, in registration order. That is the order the window already tries the tools in, so every file opens in the same viewer (R2);
- when the saved order lists `FilteringDiffTool`, a registered tool it leaves out was registered after the order was saved. Each such tool, in registration order, goes just before the first tool of the order that is registered after it, or last when there is none. Unlisted, it came ahead of exactly those tools, so it opens where it would have without the pin, and the listed tools keep their relative order (R3, R6).

A saved name of a tool that is not loaded, such as a disabled plugin's, keeps its place, as the platform keeps it. After a run every place lists every registered tool, so the next run changes nothing until a tool is added.

R6 also applies to an order the platform saved when the reviewer picked a viewer, which without SMART Diff would keep a later plugin's viewer behind every listed one. A plugin installed since then may then open by default for its files, as it does in any window kind whose order was never saved.

### Another plugin's rewrite (R4)

With the order listed in full, the SMART Diff viewer is ahead of the IDE's side-by-side viewer wherever it was the default. A plugin that lists `SimpleDiffTool` first only when no text viewer is listed yet finds one already listed and keeps the order; one that moves only its own tools does not change their relative order.

The pin runs on project open, and another plugin's own startup step may run before it. If that step lists the IDE's viewer first, as Markdown Review 1.6.0 does once after its installation with the Text setting, the pin keeps that order (R2): the out of scope case.

### Failure (R5)

`pinAll` catches a `RuntimeException` and a `LinkageError` (a build in which `DiffSettingsHolder`, its `PLACES_MAP` field or the `diffToolsOrder` accessors changed), logs one warning and leaves the orders as they are; no IDE error is shown. `DiffSettingsHolder` is in an `impl` package but public and not marked internal; Plugin Verifier reports nothing for it, so it is not in the [platform API inventory](../../PLATFORM-API.md).

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `ViewerOrderPinTest`: an empty order, one with another plugin's tool and one with the IDE's viewer are written in full in the order the window tries them; a saved tool that is not loaded keeps its place |
| R1, R2, R3 | `ViewerOrderPinTest`: `pinAll` keeps the effective order of every known place, lists the SMART Diff viewer everywhere and changes nothing when it runs again |
| R3 | `ViewerOrderPinTest`: an order that lists every viewer, and a registry without the SMART Diff viewer, are left alone |
| R3, R6 | `ViewerOrderPinTest`: a viewer registered after the pin goes before the first listed viewer registered after it, or last; listed viewers keep their order |
| R4 | `ViewerOrderPinTest`: Markdown Review 1.6.0's Text rewrite applied to a pinned order keeps the SMART Diff viewer first for code |
| R5 | Code review: the catches in `pinAll` |
