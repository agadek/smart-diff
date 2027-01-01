# Extractions across files

Status: implemented, 2026-12-08

**Description:** Links a method or function added to one file of a [change set](../../GLOSSARY.md#change-set) to the changed declaration in another file of it that lost its code, as a [cross-file extraction](../../GLOSSARY.md#cross-file-extraction). Both rows say where the code went or came from, lead to the other file's diff, and offer "Compare with Original", a side-by-side preview of the extracted lines and the new declaration. This is step 2 of [code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file); step 1 is [moves across files](09-moves-across-files.md).

**Use case:** A reviewer reads a commit that moves the price arithmetic of `OrderService.summary` into a new `PriceCalculator.costFor` in `PriceCalculator.java`. Today `summary` shows as changed and `costFor` as added, in two outlines with nothing linking them. With this feature `summary` says `code extracted to costFor in PriceCalculator.java`, `costFor` says `extracted from summary in OrderService.java`, and "Compare with Original" shows the old lines of `summary` beside `costFor`, so the reviewer can check that the arithmetic came over unchanged.

## Requirements

- **R1** "Link code moved or extracted to another file", the [moves across files](09-moves-across-files.md) setting, turns cross-file extractions on and off with cross-file moves.
- **R2** Cross-file extractions are found in the same change sets as cross-file moves (relationships/09 R2 to R5).
- **R3** An [extraction target](../../GLOSSARY.md#extraction-target) across files is an added method or function with a body of at least 10 tokens.
- **R4** An [extraction source](../../GLOSSARY.md#extraction-source) across files is a changed method, function, constructor, initializer, field or property in another file of the change set.
- **R5** A target and a source are a cross-file extraction when the source's old code holds at least 65% of the target's body in runs of at least 5 tokens, at least 75% of those runs were removed from the source, and the runs span at most twice their length in the source, the thresholds of [extraction detection](../declarations/05-extraction-detection.md).
- **R6** A target links to the one source that holds the largest share of its body; when two sources hold the same largest share, the target is not linked.
- **R7** A declaration that is an end of a [cross-file move](../../GLOSSARY.md#cross-file-move), or a target its own file already links as an [extraction](../../GLOSSARY.md#extraction), is not a target.
- **R8** The target keeps its `added` [label](../../GLOSSARY.md#label) and gets the note `extracted from <declaration> in <file>`.
- **R9** The source keeps its labels and gets the note `code extracted to <declaration> in <file>`, once for each target linked to it.
- **R10** The note names the other file as relationships/09 R12 does.
- **R11** The Changes tree's and the review trees' declaration rows show the same notes.
- **R12** "Go to Extracted Declaration" on the source, and "Go to Original Declaration" on the target, in the row's context menu, open the other file's diff with the other declaration selected in its outline.
- **R13** "Compare with Original" in the row's context menu opens a popup with a side-by-side diff of the extracted lines of the source's old code on the left and the target on the right.
- **R14** Each side of the popup is titled with its file name and the lines of its code in that file.
- **R15** A source with several targets offers each target's note to choose from before the action runs.
- **R16** While "Group relationship markers in the editor gutter" is on, a declaration that is part of a cross-file extraction has a [relationship marker](../../GLOSSARY.md#relationship-marker) on its side, which lists the extraction with its note and offers both actions when it is chosen.
- **R17** A cross-file extraction never changes a file's comparison result, its relationships, its summary line or its [reviewed marks](../../GLOSSARY.md#reviewed-mark).
- **R18** With the setting off, the outline, the editors and the trees are the same as before cross-file moves.

## Out of scope

- Code extracted into a declaration that existed before, or into a field or a class.
- Several targets read as one `extracted class` or `extracted superclass` relationship; [grouped moves across files](15-grouped-moves-across-files.md) groups whole moved members, not extracted code.
- Inlining across files.
- The merge window and three-sided diffs.
- Cross-file cases in the [relationship benchmark](01-relationship-benchmark.md); the [cross-file benchmark](13-cross-file-benchmark.md) measures them.

## References

- [Details: design and tests](10-extractions-across-files-details.md)
- [Moves across files](09-moves-across-files.md), [extraction detection](../declarations/05-extraction-detection.md), [EXTRACTION-DETECTION.md](../../EXTRACTION-DETECTION.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Settings page](../settings/01-settings-page.md) R38
