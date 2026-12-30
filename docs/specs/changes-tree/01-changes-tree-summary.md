# Changes tree summary

Status: implemented, 2026-10-22; R2 amended and R15 to R18 implemented 2026-12-22; R15 to R18 amended with `+N minor` and the progress icon, implemented 2026-12-24; R19 implemented 2026-12-30

**Description:** Each changed file in the [Changes tree](../../GLOSSARY.md#changes-tree) shows its [summary line](../../GLOSSARY.md#summary-line) after its name.

**Use case:** Before committing, a developer looks over Local Changes. Next to each file they see what changed, such as `Parser.kt  2 changed · 1 added`, without opening any diff.

## Requirements

- **R1** The summary appears in the Local Changes view and the Commit tool window.
- **R2** It is shown after the file name, starting in lower case, in the secondary grey apart from the colours of R15.
- **R3** Modified, moved, added and deleted files whose language has a [comparison engine](../../GLOSSARY.md#comparison-engine) get a summary when they have reported changes.
- **R4** *(retired)* Added and deleted files got no summary; [changes-tree/06](06-added-deleted-file-summaries.md), implemented 2026-11-15, gives them a summary and declaration rows.
- **R5** A file that could not be analyzed shows the reason in grey instead: `not analyzed: too large`, `not analyzed: timed out`, `not analyzed: parse errors` or `not analyzed: analysis failed`.
- **R6** A file that timed out is tried once more after a short delay, and keeps its reason meanwhile.
- **R7** At most 500 files of a tree get a summary.
- **R8** Summaries are computed in the background, one file at a time, with the usual [analysis limits](../../GLOSSARY.md#analysis-limits).
- **R9** An edit to a file, or a change of engine, gives it a new summary.
- **R10** The tree is rebuilt at most once every 300 ms while summaries arrive.
- **R11** The summary counts every change, including changes the [change type filter](../../GLOSSARY.md#change-type-filter) hides.
- **R12** The tree's "Structural Summary" toggle and the setting "Show structural summary in the Changes tree" turn it off.
- **R13** Changing an analysis setting, such as an engine or a limit, computes the summaries again.
- **R14** A [generated file](../../GLOSSARY.md#generated-file) shows `generated` in place of its summary, as [changes-tree/08](08-generated-files.md) specifies.
- **R15** A file row of the Changes tree or a review tree shows the counts of behaviour changes first (`changed`, `added`, `removed`, `rename candidate`, `uncertain`, `unanalyzed`), each in the colour its [label](../../GLOSSARY.md#label) has in the outline, then the [minor](../../GLOSSARY.md#minor-change) counts (`extracted`, `inlined`, `moved`, `renamed`, `usages renamed`, `formatting-only`, `comment-only`, `rewrite-only`) in theirs ([outline/51](../outline/51-one-color-per-kind.md) R1, R3).
- **R16** When a file row's summary has more than 4 counts, its minor counts are shown as one grey `+N minor`, N being their sum.
- **R17** The tooltip of a file row with `+N minor` lists the whole summary, after any tooltip the row has, such as a generated file's reason.
- **R18** The other parts of the summary, such as `2 hidden` or a reason, keep their text and follow the counts as before, except the review progress ([changes-tree/09](09-review-progress.md) R1, R2 and R22), and `changed since review` has its color (outline/51 R7); Copy Structural Summary and the outline's summary line are unchanged.
- **R19** In the row of a Markdown file ([languages/14](../languages/14-markdown.md)), the first count with a change label names what it counts when that label is `changed`, `added`, `removed`, `moved` or `renamed`: `2 sections changed · 1 added`, `1 section moved`; a first count with another label, such as `1 rename candidate`, keeps its text; the tooltip says the same, and Copy Structural Summary and the outline's summary line are unchanged.

## Out of scope

- The modal commit dialog and the Git log's commit details, which have no hook for it.

## References

- [Hide and filter in the Changes tree](04-hide-and-filter.md)
- [Generated files](08-generated-files.md) (R14)
- [ADR 0006](../../adr/0006-changes-tree-summary-through-changes-view-modifier.md)
- [Technical specification §9.4](../../TECHNICAL-SPECIFICATION.md#94-changes-tree-summary)
