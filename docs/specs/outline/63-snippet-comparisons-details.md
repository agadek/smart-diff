# Snippet comparisons: details

Status: implemented, 2026-12-31

**Feature:** [Snippet comparisons](63-snippet-comparisons.md)

## Design

### What is a snippet comparison (R1, R5)

`OutlineDiffExtension.attachTwoSided` asks `SnippetComparison.of`, and the `OutlineController` puts the answer on its `ComparisonRequest`. Two versions of one file, so not snippets, are:

- a request that carries a version control change (`request.change()`) or a pull request (`ReviewContexts.isPullRequest`). Our own fallback diff of a Changes tree row (`ChangesDiff.showWithoutContext`) puts its change on the request for this;
- a side with `DiffVcsDataKeys.REVISION_INFO`, which the platform's `DiffActionExecutor` puts on the revision side of Compare with Same Repository Version, Revision and Branch. The key is read by reflection through `ChangesDiff.classLoaders()`, as `CrossFileMoveService.changeKey` reads `CHANGE_KEY`, so nothing links against the VCS module; without it the next rule still catches these diffs, whose sides share one file;
- two sides with the same highlight file, as Local History's are, unless one side is the clipboard's: `createClipboardContent` copies the editor's highlight file and names the content `Clipboard.txt` (`DiffUserDataKeysEx.FILE_NAME`), which tells it apart.

Compare Files has two different files, and a comparison with the clipboard is let through by its name, so both are snippets. Local History of a deleted file names no file on its old side and counts as snippets. One-sided viewers, the merge outline and the Changes tree's own comparisons never set it.

### The pair (R2)

`ComparisonRequest.snippets` goes through `DeclarationEngine` and `TreeSitterEngine` to `DeclarationAnalysis.compare` and `DeclarationMatcher.match`. After every other rule, M1 to M5 and renames known from their uses, the matcher looks at the top level: when each side has exactly one declaration, both of one kind, and neither is paired or uncertain, it pairs them as `RENAME_CANDIDATE` with the score `LONE_SCORE`, the rename floor (0.7). The default policy calls that medium, so the reference pass, which groups only high renames, leaves it alone, as it does a rename known from its uses. The members of two classes paired this way are matched as before; with their containers now paired, they are not moved.

A pair another rule found, such as the same name with other parameters, keeps its rule.

### The summary (R3, R4)

`OutlineModel.snippetParts(result)` reads the single top-level node: it must be matched and have a signature. `signatureChanged` without an old signature (a kind change) gives no parts. The code part comes from the node's content: `UNCHANGED` is `same code`, which for a rename candidate means the code apart from the name (declarations/03 R7); `FORMATTING_ONLY` is `formatting only`; `CHANGED` is `code changed`; `UNANALYZED` gives no code part. The content covers the whole declaration, return type included, so a changed return type with the same parameters reads `same parameters · code changed`. The controller puts these parts before the counts only for a snippet comparison. They take no color of their own.

## Tests

- `SnippetPairingTest`: R2 (two lone functions pair at medium confidence; not in versions of one file, not with two declarations on a side, not across kinds; a pair another rule found keeps its rule; the analysis passes the flag on).
- `SnippetSummaryTest`: R3 (same parameters and other code, changed parameters, nothing for classes or a side with two declarations), R4 (a rename alone is the same code).
- `SnippetComparisonsViewerTest`: R1 to R3 (two Kotlin functions in a request without a change are paired and the summary starts with `same parameters · code changed`), R3 and R4 (a changed return type reads `code changed`), R5 (with a change, with a revision side, and with two sides of one file, as before; the clipboard against its editor's file is a snippet comparison).
