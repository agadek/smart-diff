# Snippet comparisons: details

Status: implemented, 2026-12-31

**Feature:** [Snippet comparisons](63-snippet-comparisons.md)

## Design

### What is a snippet comparison (R1, R5)

`OutlineDiffExtension.attachTwoSided` knows whether the request carries a version control change (`request.change()`) or is a pull request (`ReviewContexts.isPullRequest`). When it is neither, the `OutlineController` gets `snippets = true` and puts it on its `ComparisonRequest`. One-sided viewers, the merge outline and the Changes tree's own comparisons never set it.

### The pair (R2)

`ComparisonRequest.snippets` goes through `DeclarationEngine` and `TreeSitterEngine` to `DeclarationAnalysis.compare` and `DeclarationMatcher.match`. After every other rule, M1 to M5 and renames known from their uses, the matcher looks at the top level: when each side has exactly one declaration, both of one kind, and neither is paired or uncertain, it pairs them as `RENAME_CANDIDATE` with the score `LONE_SCORE`, the rename floor (0.7). The default policy calls that medium, so the reference pass, which groups only high renames, leaves it alone, as it does a rename known from its uses. The members of two classes paired this way are matched as before; with their containers now paired, they are not moved.

A pair another rule found, such as the same name with other parameters, keeps its rule.

### The summary (R3, R4)

`OutlineModel.snippetParts(result)` reads the single top-level node: it must be matched and have a signature. `signatureChanged` without an old signature (a kind change) gives no parts. The code part comes from the node's content: `UNCHANGED` is `same code`, which for a rename candidate means the code apart from the name (declarations/03 R7); `FORMATTING_ONLY` is `formatting only`; `CHANGED` is `code changed`; `UNANALYZED` gives no code part. The controller puts these parts before the counts only for a snippet comparison. They take no color of their own.

## Tests

- `SnippetPairingTest`: R2 (two lone functions pair at medium confidence; not in versions of one file, not with two declarations on a side, not across kinds; a pair another rule found keeps its rule; the analysis passes the flag on).
- `SnippetSummaryTest`: R3 (same parameters and other code, changed parameters, nothing for classes or a side with two declarations), R4 (a rename alone is the same code).
- `SnippetComparisonsViewerTest`: R1 to R3 (two Kotlin functions in a request without a change are paired and the summary starts with `same parameters · code changed`), R5 (with a change, as before).
