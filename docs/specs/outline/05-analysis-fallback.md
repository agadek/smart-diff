# Analysis fallback states

Status: implemented, 2026-11-04; R13 to R16 implemented, 2026-12-23; R6 amended 2026-12-24

**Description:** When a comparison cannot be analyzed, or its language has no [comparison engine](../../GLOSSARY.md#comparison-engine), the [structural outline](../../GLOSSARY.md#structural-outline) says why and the [native diff](../../GLOSSARY.md#native-diff) stays available.

**Use case:** A reviewer opens a diff of a YAML file, or of a Java file over the size limit, and wants to know why there are no outline rows. They still read and edit the change in the native diff, which is never taken away. When the file is only a little over a limit, they analyze it anyway from the message, or open the limits in the settings, and when the analysis fails they report it in one click.

## Requirements

- **R1** A two-sided text diff whose two sides are in the same language and that no engine supports shows the outline with the message `No comparison engine supports <language> files.`
- **R2** The same message says that the native diff shows every change.
- **R3** A file over a size or declaration limit shows `Too large to analyze` with the reason, and no outline rows.
- **R4** A comparison that cannot be analyzed shows `Analysis failed` with the reason, and no outline rows.
- **R5** A comparison that exceeds the time limit is reported as `Analysis failed` with the reason `timed out`.
- **R6** A comparison with some [unanalyzed](../../GLOSSARY.md#unanalyzed) source shows the analyzed rows and says in its header how much was not analyzed, as a link to it ([outline/53](53-roomier-outline.md) R2).
- **R7** In the [Changes tree](../../GLOSSARY.md#changes-tree), a modified or moved file that is not analyzed shows `not analyzed: too large`, `not analyzed: timed out`, `not analyzed: parse errors` or `not analyzed: analysis failed` in place of its [summary line](../../GLOSSARY.md#summary-line).
- **R8** A file in a language without an engine, an added file and a deleted file get no Changes tree summary.
- **R9** Every fallback state keeps the file open in the native diff, and the plugin never edits it.
- **R10** A fallback state never says that two versions behave the same.
- **R11** The outline toggle and the setting that opens the outline automatically keep their usual behavior in each state.
- **R12** A comparison the engine reports as unsupported shows `Not supported` with the reason, and no outline rows.
- **R13** Under a `Too large to analyze` message, or an `Analysis failed` message whose reason is a timeout, the outline shows two links: "Analyze This File Anyway", which compares the file again with each limit ten times higher, for this diff window only and without changing the settings, and "Change Limits…", which opens the "Analysis" settings page.
- **R14** Once "Analyze This File Anyway" was used in a diff window, a file that is still over the raised limits shows only "Change Limits…".
- **R15** Under any other `Analysis failed` message, except one whose reason is that a side could not be parsed, the outline shows a "Report a Problem" link that opens a new issue on the plugin's GitHub repository with the reason as the message shows it, on one line and at most 300 characters, the engine, the language, the IDE and the plugin version filled in, and none of the file's text otherwise.
- **R16** Sizes, limits and timeouts in a reason are written with thousands separators, such as `file has 1,200,000 characters, the limit is 1,048,576` or `timed out after 10,000 ms`.

## Out of scope

- A plain retry button: Refresh in the outline's header compares again with the same limits.
- An "install the language's plugin" link: without the language's plugin, the IDE opens the file as plain text and the outline uses the moved-lines comparison instead.
- Links in the Changes tree's `not analyzed` reasons.
- A separate overview of files that were not analyzed.
- Changing the native diff when a file cannot be analyzed.

## References

- [Details: design and tests](05-analysis-fallback-details.md)
- [Product scope](../README.md#product-scope)
- [Changes tree summary](../changes-tree/01-changes-tree-summary.md)
- [Technical specification §9.4](../../TECHNICAL-SPECIFICATION.md#94-changes-tree-summary) and [§10](../../TECHNICAL-SPECIFICATION.md#10-structural-outline)
- [Validation](../../VALIDATION.md)
- [Moved lines in unsupported files](../engines/04-moved-lines.md), which replaces R1's message with the line comparison while its setting is on
