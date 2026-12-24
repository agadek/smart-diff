# Moves across files: details

Status: implemented, 2026-12-04

**Feature:** [Moves across files](09-moves-across-files.md)

## Design

A cross-file move is found after each file is compared, from the files' outline rows, and is shown as a note and a link. It is not a `Relationship` of any `ComparisonResult`: a result describes one file, and [relationships/02](02-relationship-model.md) R16 requires every endpoint to be a declaration of that result's tree. So the engine, the relationship list, the summary line, the change type filter and the reviewed marks are untouched (R23), and [ADR 0003](../../adr/0003-conservative-classification.md) holds: like an [extraction](../../GLOSSARY.md#extraction), a move across files adds information to a removed and an added declaration and never turns them into a match.

### The change set (R2 to R5)

The diff window's own file list cannot be read through a public API ([outline/21](../outline/21-review-across-files-details.md)), and a diff window may show only the files the user selected. The change set comes from the trees instead, so a move is found even when the other file was not opened:

- Every tree that shows summaries already asks `ChangesSummaryService.summaries(changes, scope)` for all its files: the Changes tree for the local changes, each [review tree](../../GLOSSARY.md#review-tree) for its commit or pull request. `SummaryScope.changes` keeps the list each scope was last asked for, and `ChangesSummaryService.changeSets` returns them.
- `CrossFileMoveService.lookUp(change, filePath)` takes the diff's `Change`, which the platform puts on a request built from a change under `ChangeDiffRequestProducer.CHANGE_KEY`. That class is in the package `ChangesDiff` already reaches by reflection, so the key is read by reflection too. The first recorded set that holds the change itself is the change set (R3).
- A file is matched by its path only where that cannot pick another change of the same file. With no change on the request, a tree that holds the path is the change set, else the local change list that holds the file. With a change that no tree holds, only a change of the working copy (its new side is the current file, or a local change list holds it) takes the local change list, through `ChangeListManager` (R4). A history or commit diff of a file that is also changed locally has no change set, so it never takes the local changes (R5, [ADR 0003](../../adr/0003-conservative-classification.md)). `CrossFileMoveService.choose` holds this order, without the IDE.
- `ChangeListManager` is not resolvable from the plugin's dependencies in 2026.3 although it is still present, so `LocalChanges` calls it by reflection through the same loaders.
- A change set is cut at `ChangesSummaryModifier.MAX_FILES`, 500, the trees' own limit ([changes-tree/03](../changes-tree/03-coverage-and-scale.md)); a file past it has no change set.

### Candidates

`CrossFileMoves.candidates(items, oldText, newText)` walks a file's unfiltered container tree rows and keeps every `CHANGE` row whose node is a removed or added declaration, with its subject, its range on its own side, its `OutlinePath` and its tokens. Tokens are identifiers and numbers as one token and every other non-space character as one, hashed and sorted, so two declarations are compared as multisets. Each candidate records the nearest candidate that contains it.

`ChangesSummaryService.summarize` stores the candidates of every analyzed file in `FileSummary.candidates`, so the trees and the outline read them without comparing again. The outline computes its own file's candidates from its own result, so the ranges it frames and previews are exactly those of its documents.

### Matching (R6 to R9)

`CrossFileMoves.match(files)` takes the candidates of each file of the set:

1. Removed and added candidates are grouped by subject, which is kind, name, signature and receiver (R6).
2. A subject with exactly one removed and exactly one added candidate in the whole set, in two different files, is an option (R7). Any other count leaves every candidate of that subject unlinked, so `toString()` removed from one class and added to two others is never guessed.
3. Options are taken shallowest first. One whose removed or added candidate is inside a candidate already paired is skipped, so the members of a moved class are not linked on their own (R9).
4. An option is a pair when both declarations have at least `MIN_TOKENS` = 10 tokens (R8) and their shared share, 2 × shared ÷ (|a| + |b|), is at least `MIN_SHARED` = 0.7 (R6).

Thresholds: 0.7 is the rename pairing floor of the declaration matcher (`RENAME_THRESHOLD`), which the identity check here makes stricter, not looser. 10 tokens leaves out one-line getters and fields such as `int getId() { return id; }`, whose matching name says little about a move.

### Notes and links (R10 to R13)

`CrossFileMoves.linksOf` gives a file's `CrossFileLink`s, keyed by side and range. `CrossFileMoves.annotate` copies each linked row with `OutlineItem.crossFileMove` set and the note `moved to <file>` or `moved from <file>` added after any other note; its labels stay `removed` and `added` (R10, R11). A file is named by its name, or by its path from the project directory when two files of the set share the name (R12).

- **Outline:** `OutlineController.showResult` annotates the rows with the links matched for the shown result. After a fresh result, `matchCrossFile` runs on a pooled thread: it finds the change set, asks its own summary scope for the other files' summaries, matches, and rebuilds the rows on the event dispatch thread when a note changed (R22). Each outline owns its scope, created by `CrossFileMoveService.createScope` and disposed with the outline, so two outlines on different change sets never narrow each other's files or cancel each other's comparisons. When summaries arrive in it, the scope's refresh makes that outline match again. A scope of an outline is not a tree's, so its files are never taken as a change set. A summary another scope already holds is reused, not computed again.
- **Trees:** `ChangesSummaryModifier` and `ReviewTreeSummaries.applyTo` pass their summaries through `CrossFileMoveService.annotate` before filtering (R13). The rows the filter keeps and the review progress come from the annotated copies; the summary text is unchanged (R23).

### Actions (R14 to R21)

- "Go to Moved Declaration" and "Compare with Original" follow Expand Declaration in the outline row's context menu, enabled on a row with a link (R14, R15, R19).
- Go to opens the platform's Changes diff for the change set at the other file, through `ChangesDiff.show`, with the other end's `OutlinePath` as the declaration context, so the outline there selects it as it does for a Changes tree row (R14).
- Compare with Original reads the other file's side (the old side of the removed end, the new side of the added end) from its `ContentRevision` on a pooled thread, cuts both declarations from the start of their first lines, and shows `CompareWithOriginal`: a `DiffRequestPanel` in a resizable popup, removed code on the left, added code on the right, each titled `OrderService.java, lines 10–24` (R15, R16). The request is marked so that no outline attaches to it. The platform's diff of two equal texts shows no difference (R17). "Open in Diff Window" closes the popup and shows the same request with `DiffManager.showDiff` (R18).
- `CrossFileMoves.targets` adds a `RelationshipRow` for each linked row to the relationship markers, merged with a marker the declaration already has (R20). Choosing that row, or clicking a marker with only that row, lists the two actions (R21).

### Settings (R1, R24, R25)

`SettingsState.linkCrossFileMoves = true`, "Link code moved or extracted to another file", the last checkbox of the "Interface" group (settings/01 R38). It is part of the outline's display snapshot: changing it rebuilds open outlines from their kept results (R25), and the trees rebuild through the settings listener. With it off no link is matched or shown, and the trees' summaries are passed on unchanged (R24). Candidates are still stored in the summaries, which changes nothing that is shown.

### Failure behaviour

A file whose result is not analyzed or partly analyzed takes part only with the declarations it analyzed; a file with no summary yet takes no part until it has one. A failure while matching is logged as a warning and leaves the rows without notes. When the other file cannot be read, Compare with Original shows "Cannot read <file>" in a balloon; when its diff cannot be opened, "Cannot open <file>".

### The note of a single-file diff (R26)

`OutlineController.crossFileLinksOf` finds no change set for a diff whose request carries a change that no tree and no local change list holds. It then returns no links and sets `Matched.movesUnknown` when one of the file's removed or added candidates has `MIN_TOKENS` tokens, so the note only shows where a move could have been found. A request without a change, as in Compare Files, has no other files to look in and gets no note.

`CrossFileMoveService.lookUp` says whether a diff without a change set `isSingleFile`. Finding no set is not enough: with both "Show structural summary in the Changes tree" and "Show declarations in the Git log and pull requests" off, the review trees record no changes, and a tree records its first 500 files only. In both cases the diff may well have been opened from its whole commit, and the note's advice to do so would be wrong, so it stays away, even from a diff that does show a single file. The panel shows the note in the line under the summary that says `Resolving usages…`, and that text wins.

The note has no "Open commit" link: the plugin knows the file's revision but not every host's way to open the commit, and the platform offers "Select in Git Log" in the file history itself.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R24, R25 | `SmartDiffSettingsTest` `test relationships 09 R1 cross-file moves are on by default`; `SettingHelpTest` covers the new checkbox's help |
| R6, R7, R8, R9 | `CrossFileMovesTest`: a moved method is paired; a moved method with a small edit is paired and one with a different body is not; a subject removed twice is not paired; two candidates in one file are not paired; a short getter is not paired; a moved class pairs and its members do not pair on their own |
| R10, R11, R12, R23 | `CrossFileMovesTest`: the notes on both ends, the labels kept, a path when two files share a name, rows without links unchanged |
| R13 | `CrossFileMovesTest` over `FileSummary` candidates built from outline rows of two files |
| R26 | `OutlineIntegrationTest`: a diff built from a change no tree holds shows the note and its tooltip, and loses them with the setting; a short added method and two files compared without a change show none; `SingleFileDiffTest`: a commit's diff is no single file while its tree shows no summaries, nor is a file past the tree's 500 |
| R16 | `CrossFileMovesTest`: the line titles and the code cut from the start of its first line |
| R20 | `CrossFileMovesTest`: the marker target of a linked row and its merge with an existing target |
| R3 to R5 | `CrossFileMoveServiceTest`: the tree that holds the change itself; a history change of a locally changed file gets no change set; a local change no tree holds takes its local change list; a request without a change is matched by path |
| R2 to R5, R14, R15, R17 to R19, R21, R22 | Manual check: in a project with a commit that moves `findByCustomer` from `OrderService.java` to `OrderRepository.java`, open the commit in the Git log and the local change in the Commit tool window, open only `OrderService.java`, and check the note, both actions from both ends, the marker list, the popup and "Open in Diff Window" |
