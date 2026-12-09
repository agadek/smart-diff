# Extractions across files: details

Status: implemented, 2026-12-08

**Feature:** [Extractions across files](10-extractions-across-files.md)

## Design

A cross-file extraction is found with the cross-file moves of [relationships/09](09-moves-across-files-details.md), from the same candidates of the same change sets, and is shown the same way: as a note and a link on outline and tree rows, never as a `Relationship` of a `ComparisonResult` (R17, [ADR 0003](../../adr/0003-conservative-classification.md)).

### Candidates (R3, R4)

`CrossFileMoves.candidates` keeps two more facts:

- **Targets:** an added method or function whose `ChangeNode.body` is known also gets its body's tokens in order (`MoveCandidate.sequence`). `ChangeNode.body` is new: the declaration engine sets it on added declarations from `Declaration.body`, the range a provider already gives for extraction detection (the inside of a block body, or an expression body). Engines that do not know it leave it null, and such a declaration is never a target. A target its own file links as an extraction (`extractedFrom`) is marked `extractedInFile` (R7).
- **Sources:** a matched declaration of a code-owning kind (method, function, constructor, initializer, field, property) whose content is `CHANGED` and that has changed runs on its old side becomes a candidate with `changed = true`: its old tokens in order, where each starts and ends, and which of them were removed: those inside an old-side changed run, the code the token comparison found removed ([declarations/10](../declarations/10-fine-grained-differencing.md)), and, as extraction detection counts them ([EXTRACTION-DETECTION.md](../../EXTRACTION-DETECTION.md) §4.3, [declarations/05](../declarations/05-extraction-detection.md) R17), every run of kept tokens between them shorter than 5 tokens, since the call that replaced the extracted code often repeats a few of its tokens (`CrossFileMoves.keepOnlyLongRuns`). A declaration not compared by tokens has no runs and is not a source. A source's `removed` is true, because its range is on the old side; cross-file move matching skips it.

Tokens are those of relationships/09: identifiers and numbers as one token, every other non-space character as one, hashed. The candidates are stored in `FileSummary.candidates` with the move candidates, so the trees and other outlines read them without comparing again.

### Matching (R5 to R7)

`CrossFileMoves.matchExtractions(files, pairs)` runs after `match`:

1. Targets with fewer than `CrossFileTiling.MIN_TOKENS` = 10 body tokens are left out (R3). So are targets marked `extractedInFile`, ends of a cross-file move and declarations inside one (R7).
2. For each target, every source in another file is checked: first a cheap count of the body tokens that are among the source's removed tokens, which must reach `MIN_SHARE` of the body, then `CrossFileTiling.tile`, greedy string tiling over the token hashes with the thresholds of extraction detection, kept in the UI package because the UI may not use a concrete engine: `MIN_TILE` = 5, `MIN_SHARE` = 0.65 of the body tiled, `MIN_REMOVED` = 0.75 of the tiled source tokens removed, and a span of at most twice the tiled tokens (R5, [EXTRACTION-DETECTION.md](../../EXTRACTION-DETECTION.md) §4.4).
3. The source with the largest covered share wins; an equal share from a second source leaves the target unlinked (R6).
4. The extracted code's old-side range runs from the first to the last tiled source token.

The work of one change set is counted by `CrossFileTiling.Budget` with the extraction pass's limit, 20,000,000 token comparisons; over it, no extraction is linked in that change set. A source can have several targets.

### Notes, links and actions (R8 to R16)

`CrossFileLink` has a `kind`, `MOVE` or `EXTRACT`, and for an extraction the `origin` range. Its note is `extracted from <declaration> in <file>` on the target and `code extracted to <declaration> in <file>` on the source, with the file named by `nameOf` (R8 to R10). A source's end is its old range, so `CrossFileMoves.endOf` takes matched rows too. Links are kept as a list per end, and `OutlineItem.crossFileLinks` holds them in order; the note joins them with commas after any other note (R9).

- **Actions:** the outline's Go to action reads "Go to Extracted Declaration" on a source and "Go to Original Declaration" on a target, and opens the other file as relationships/09 R14 does (R12). Compare with Original reads `CrossFileLink.ownRange` and `otherRange`, which are the extracted lines on the source side, and is titled by the added declaration's name (R13, R14). With several links on one row, both actions list the notes to choose from first (R15).
- **Markers:** `CrossFileMoves.targets` adds one marker row per link with the kind `EXTRACT`; choosing it offers the Go to action named for its end and Compare with Original (R16).
- **Trees:** `CrossFileMoveService.annotate` uses `CrossFileMoves.links`, which now matches extractions too (R11).

### Settings (R1, R18)

The setting of relationships/09 is renamed "Link code moved or extracted to another file" (settings/01 R38); its key is unchanged. While it is off nothing is matched, as for moves.

### Failure behaviour

As relationships/09: a file without a summary takes no part until it has one, and a failure while matching is logged and leaves the rows without notes.

## Tests

| Requirement | Check |
| --- | --- |
| R3 to R7 | `CrossFileExtractionsEngineTest`: two Java files compared by the declaration engine, where the replacing call repeats tokens of the extracted code, are linked end to end. `CrossFileExtractionsTest`: short kept runs count as removed; a method extracted into another file is linked, with the extracted lines as its origin; code not removed from the other file and an unrelated method are not linked; a short body is not a target; a source in the same file is not used; two sources with the same share leave the target unlinked; a target already linked in its own file and an end of a cross-file move are not targets; over the work limit nothing is linked |
| R8 to R10, R17 | `CrossFileExtractionsTest`: the notes on both ends, with the labels kept |
| R9, R15 | `CrossFileExtractionsTest`: a source with two targets has two notes and two links |
| R12 | `CrossFileExtractionsTest`: the Go to action's text on each end |
| R13, R14 | `CrossFileExtractionsTest`: the popup's sides and titles from both ends |
| R16 | `CrossFileExtractionsTest`: the marker row of a source |
| R1, R18 | `SmartDiffSettingsTest` and `SettingHelpTest`, as relationships/09 |
| R2, R11, R12, R13, R15, R16 | Manual check: in a project with a commit that extracts the price arithmetic of `OrderService.summary` into a new `PriceCalculator.costFor`, open the commit in the Git log, open only `OrderService.java`, and check both notes, both actions from both ends, the marker list and the popup |
