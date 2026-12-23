# Analysis fallback states: details

Status: implemented, 2026-11-04

Feature: [Analysis fallback states](05-analysis-fallback.md)

## Design

### Where it plugs in

- `OutlineController.refresh` selects an engine for the file's language. When none supports it, it shows `OutlineState.NoEngine` with the language's display name.
- `OutlinePanel.show` maps the result status to the outline: `UNSUPPORTED`, `TOO_LARGE` and `FAILED` use `showFallback`, `ANALYZED` shows the rows, and `PARTIAL` shows the rows plus the "Some source was not analyzed" banner.
- `OutlineDiffExtension` attaches the panel only to a two-sided text diff of one language. A plain-text diff without an engine, a binary diff and a comparison of two different languages are left alone, so they show the native diff only.
- `ChangesSummaryService` turns a missing summary into the Changes tree reason: `Status.TOO_LARGE` gives `not analyzed: too large`; a timeout gives `not analyzed: timed out`; a parse failure gives `not analyzed: parse errors`; every other `FAILED` result gives `not analyzed: analysis failed`. Added, deleted and unsupported files return no summary.

### State table

| State | Cause | Outline | Changes tree |
| --- | --- | --- | --- |
| No engine | The two sides are in one language and no engine supports it | Message naming the language; native diff shown | File in that language gets no summary |
| `UNSUPPORTED` | The engine reports the file as unsupported | `Not supported` with the reason; no rows | No summary |
| `TOO_LARGE` | A size or declaration limit was exceeded | `Too large to analyze` with the reason; no rows | `not analyzed: too large` |
| `FAILED` | The engine could not analyze the file, including a timeout | `Analysis failed` with the reason; no rows | `not analyzed: timed out`, `not analyzed: parse errors` or `not analyzed: analysis failed` |
| `PARTIAL` | Some declarations or the file region are unanalyzed | Rows and the banner "Some source was not analyzed; see the Unanalyzed group." | Summary of the analyzed changes |
| `ANALYZED` | The comparison succeeded | Rows | Summary and declaration rows |

The messages are one line, centered in the outline panel. The native diff is never hidden or replaced, and the SMART Diff viewer's faded changes are cleared when no engine applies, because the message promises that the native diff shows every change.

### Links under a message (R13 to R16)

`OutlinePanel.showMessage` takes a list of links and shows them as `ActionLink`s in a row under the message; the message card centres the message and the row together. `showFallback` builds the list:

- `TOO_LARGE`, or `FAILED` with a reason that starts with `ComparisonResult.TIMEOUT_REASON`: "Analyze This File Anyway" while `OutlineController.analyzeAnyway` is false (R14), then "Change Limits…".
- Any other `FAILED`, unless the reason says a side "could not be parsed": "Report a Problem".
- `UNSUPPORTED`, no engine and moved-lines messages: no links.

"Analyze This File Anyway" calls `OutlineController.analyzeAnyway()`, which sets the window's flag and calls `refresh()`. While the flag is set, `refresh` builds the request with `raised(settings.limits)`: characters, declarations and time each multiplied by `ANALYZE_ANYWAY_FACTOR` (10), capped at `Int.MAX_VALUE`. The flag lives on the controller, so it lasts as long as the diff window and later comparisons after an edit keep the raised limits; the stored settings never change (R13). The Changes tree keeps the stored limits.

"Change Limits…" calls `limitsOpener`, which opens `AnalysisSettingsPage` with `ShowSettingsUtil` (a test seam, as `OpenSmartDiffSettingsAction.settingsOpener` is).

"Report a Problem" calls `browser` with `FallbackReport.url`: `https://github.com/agadek/smart-diff/issues/new` with a URL-encoded title, `Analysis failed for a <language> file`, and a body listing the reason, the engine id and version, the language, `ApplicationInfo`'s full name and build, and the plugin's version read from its own `META-INF/plugin.xml`, since the platform's lookups by id or class are internal API. The request's texts are never read. An engine that threw gives the reason `engine X failed: <message>`, and an exception message can quote source text, so `FallbackReport.oneLine` joins the reason's lines with spaces and cuts it to `REASON_LIMIT` (300) characters, ending in `…`; the report carries that and none of the file's text otherwise (R15).

`grouped` in `SafeComparison.kt` formats a number with `%,d` in `Locale.ROOT`, so the reason reads the same in every locale; `compareSafely` and `DeclarationAnalysis` use it for their `TOO_LARGE` reasons, and a `Long` overload groups the milliseconds of `ComparisonResult.timedOut` and the merge outline's `timed out after … ms` reason (R16).

### Failure behavior

A comparison that is canceled by a timeout reaches the panel as `FAILED` with the reason `timed out`; a cancellation for another reason is not shown as a result. A fallback state never throws and never leaves an empty outline without a message. In the [Changes tree](../changes-tree/03-coverage-and-scale.md), a timed-out summary keeps its reason visible while one retry is queued after 1 s, and a second timeout is kept (changes-tree/03 R10).

## Tests

| Requirement | Check |
| --- | --- |
| R1, R2 | `OutlineIntegrationTest` `test a language without an engine shows the outline with an unsupported message`: the exact message names the language and says the native diff shows every change, and the message is the panel's accessible name |
| R3 | `OutlineIntegrationTest` `test a result over the size limit shows a status message`: `Too large to analyze`, the reason, and no outline rows |
| R4 | `OutlineIntegrationTest` `test a failed comparison shows analysis failed with the reason`: `Analysis failed`, the reason, and no outline rows |
| R5 | `OutlineIntegrationTest` `test a comparison over the time limit is canceled and shown as failed`: `Analysis failed` with `timed out` |
| R6 | `OutlineIntegrationTest` `test a partial comparison shows its rows and a banner`: the analyzed rows and the "Some source was not analyzed" banner |
| R7 | `ChangesSummaryTest` `test the summary is the outline's summary line, or the reason it was not analyzed`: `not analyzed: too large`, `timed out`, `parse errors` and `analysis failed` |
| R8 | `ChangesSummaryTest` `test added and deleted files and other languages get no summary`: added, deleted and engine-less files |
| R9, R10 | `OutlineIntegrationTest` `test every fallback keeps both editors and never claims the versions are the same`: both editors and their text stay, and the message makes no equality claim |
| R11 | `OutlineIntegrationTest` `test a language without an engine shows the outline with an unsupported message` toggles the outline in a fallback state, and `test the setting keeps the outline hidden in a fallback state` checks the setting |
| R12 | `OutlineIntegrationTest` `test an unsupported result shows not supported with the reason`: `Not supported`, the reason, and no outline rows |
| R13 | `OutlineIntegrationTest` `test outline 05 R13 R14 a file over the limits can be analyzed anyway once`: both links, Change Limits… calls the opener, Analyze This File Anyway shows the rows and leaves the stored limits; `test a comparison over the time limit is canceled and shown as failed` checks the links after a timeout |
| R14 | `OutlineIntegrationTest` `test outline 05 R14 a file still too large offers only the settings`: the raised limit is in the reason and only Change Limits… is left |
| R15 | `OutlineIntegrationTest` `test outline 05 R15 a failed analysis offers to report it without the code`: the link, the issue URL with the reason and language and without the code, and no link for a parse error; `FallbackReportTest` checks the body, the encoding and a long multi-line reason cut to one line of 300 characters |
| R16 | `FallbackReportTest`: `1,200,000`, `1,048,576` and `timed out after 10,000 ms` |
