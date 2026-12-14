# Edits in moved code: details

Status: implemented, 2026-12-14

**Feature:** [Edits in moved code](11-edits-in-moved-code.md)

## Design

The count is worked out when a file's cross-file links are built, from the candidates relationships/09 already stores, and is kept on the link. Nothing in the engine, the matching or the stored results changes (R7).

### Tokens in order (R4)

`CrossFileMoves.candidates` keeps, for each removed and added declaration, its tokens in order as well as sorted (`MoveCandidate.order`). They are the tokens of [relationships/09](09-moves-across-files-details.md#candidates): identifiers and numbers as one token, every other non-space character as one, hashed. Whitespace and line breaks are never tokens, so a declaration that was only reindented or rewrapped has the same sequence on both sides (R4). The sequences are stored in `FileSummary.candidates` with the rest, so the trees count edits without reading the files again.

### Counting (R2, R3, R5)

`CrossFileMoves.edits(old, new)` aligns the two sequences with `TokenDiff`, the linear-space Myers diff of the token comparison ([declarations/10](../declarations/10-fine-grained-differencing-details.md)), which lives in `engine.api` so that `ui` does not depend on the declaration engine, and counts the runs between matched tokens: each stretch of tokens removed, added or replaced between two unchanged tokens, or before the first or after the last, is one edit. So `filter(o -> ok(o))` that became `filter(o -> ok(o)).sorted()` is one edit, and a parameter renamed at its declaration and its one use is two.

`TokenDiff.matches` returns null when the removed plus added tokens pass `MAX_EDIT_TOKENS` = 2,000; the link then has no count and the note is that of relationships/09 (R5). The limit bounds the diff's work, which is at most the sequences' length times the edit distance; a pair has at least 70% of its tokens in common (relationships/09 R6), so few real moves come near it. The diff checks the matching's cancellation.

`CrossFileMoves.linksOf` counts once per pair and gives the same number to both ends' `CrossFileLink.edits` (R3).

### The note (R1, R2, R6)

`CrossFileLink.note` puts `unchanged`, `with 1 edit` or `with N edits` after `moved`: `moved unchanged to OrderRepository.java`, `moved with 3 edits from OrderService.java`. The word sits before the file name so that the note still reads as one phrase when other notes follow it after a comma. Every place that shows a link shows its `note`: the outline row, the trees through `CrossFileMoveService.annotate`, the relationship marker list (`CrossFileMoves.targets`), the code labels of [outline/24](../outline/24-labels-in-the-code.md) and copied summaries (R6). Extraction links keep their notes.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R3 | `CrossFileMovesTest` `test relationships 11 R1 R3 a move without edits says unchanged on both ends` |
| R2, R3 | `CrossFileMovesTest`: one inserted call is one edit on both ends; a renamed parameter and an inserted call are three edits; edits at the start, the end and in the middle of hand-built sequences |
| R4 | `CrossFileMovesTest`: a reindented and rewrapped method is unchanged |
| R5 | `CrossFileMovesTest`: two sequences that differ in every one of 2,000 tokens get no count, and a link without a count has the relationships/09 note |
| R6 | `CrossFileMovesTest` R20: the marker list shows the note with its count; the trees and summaries read the same `note` |
| R7 | `CrossFileMovesTest` relationships/09 R6 to R9 pair the same declarations as before |
