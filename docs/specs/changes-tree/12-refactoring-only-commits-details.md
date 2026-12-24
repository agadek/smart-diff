# Refactoring-only commits: details

Status: implemented, 2026-12-15; R10 counts import-only file region changes as outline/25 decides them, 2026-12-15; R20 and R21 added 2026-12-24

Feature: [Refactoring-only commits](12-refactoring-only-commits.md)

## Design

The verdict is built from what the Git log tree's summaries already hold ([changes-tree/07](07-review-tree-summaries.md)). Each file's summary carries a per-file verdict computed with the summary; the tree combines the verdicts, with the cross-file moves between its files, each time it applies summaries to a new model. No comparison runs for the verdict alone (R15).

### Where the marker lives

The roadmap left three places open: the commit details panel, a column of the log's table, or a filter.

- **The commit details tree**, chosen. The tree already summarizes the files of the selected commits, one at a time in the background, and only for commits the user selects, which is what the roadmap asks for after RefactorInsight's issues #41, #36 and #8. It goes through the existing [review tree](../../GLOSSARY.md#review-tree) hook (ADR 0013), with no new platform API.
- **A log column** (`com.intellij.vcsLogCustomColumn`) lives in the log's implementation module, which the plugin does not link against ([changes-tree/07 details](07-review-tree-summaries-details.md)), and a column filled only for commits the user has selected would look broken for all the others. Filling it for every row is what the roadmap ruled out. [changes-tree/14](14-refactoring-only-commit-tags.md) adds the column since 2026-12-24, filled for the rows on screen within limits.
- **The commit details panel** takes its statuses from `VcsCommitExternalStatusProvider`, which is `@ApiStatus.Experimental`; the marker would be one more experimental API to list and guard under [platform/01](../platform/01-platform-api-stability.md), for a place that the tree already covers.
- **A filter** needs every commit analyzed, as the column does.

### Per-file verdict

The verdict is kept next to each file's summary in `ChangesSummaryService`'s cache, not inside `FileSummary`, so what the service returns to every other caller is unchanged:

```kotlin
class RefactoringVerdict(
    /** The labels found, for the row's text (R2). */
    val labels: Set<RefactoringLabel>,
    /** Removed and added declarations that count only as ends of an unchanged cross-file move (R8). */
    val crossFileEnds: List<CrossFileMoves.End>,
)
```

`summarize` returns a pair of the summary, exactly as today, and the verdict. The cache entry `Entry.Done` gains `verdict: RefactoringVerdict?`, and a new `ChangesSummaryService.verdicts(changes, scope)` reads it in the same order as `summaries(changes, scope)`, which keeps its signature and its results. A verdict of `null` means the file is not refactoring-only, or not known to be.

`RefactoringOnly.verdict(result, oldText, newText, rewriteOnly)` in `ui/changes/RefactoringOnly.kt`, pure Kotlin over the result, decides it:

1. `null` unless `result.status == Status.ANALYZED`; `PARTIAL`, `FAILED`, `TOO_LARGE` and a time-out give `null` (R12).
2. The rows are built again with `OutlineModel.build(result, oldText, newText, formattingInline = true, markCommentOnly = true, rewriteOnly = every rule)`, so comment-only changes count whatever the outline's setting is. The verdict keeps the rules its rewrite-only rows need (`rewriteRules`), and the tree counts the file only while `SmartDiffSettings.rewriteOnlyRules` holds them all (R7), so turning a rule on or off needs no new comparison. `markRewriteOnly` and `disabledEquivalenceRules` are part of `SmartDiffSettings.treeSignature`, so changing the option or a rule rebuilds the review trees at once from the kept verdicts. The summary's own rows, built without them for the tree, are not used. Both builds read the same result, so this costs no comparison.
3. Every row of kind `CHANGE`, at every level, is checked. Its labels must all be in `QUIET = {MOVED, RENAMED, RENAME_CANDIDATE, USAGES_RENAMED, FORMATTING_ONLY, COMMENT_ONLY, REWRITE_ONLY}` (R6). A row labelled `rename candidate` gives `null` when the result has a `RENAME` relationship for it whose confidence is not `HIGH` (R21). A constructor that follows its renamed class has no relationship of its own, so the class's row decides; a `renamed` row is confirmed by its usages and needs no check. A row labelled exactly `added` or `removed`, with no child of another label, is kept as a cross-file end (R8); any other label gives `null` (R9). `UNCERTAIN_GROUP`, `UNANALYZED_GROUP`, `UNANALYZED_RANGE` and `CANDIDATE` rows give `null`.
4. The `FILE_REGION` row, when there is one, gives `null` (R10, see below).
5. A file with no reported change, such as a file moved with the same content, gives an empty verdict (R11). `summarize` still returns the summary it returns today, so its row, Copy Structural Summary ([changes-tree/10](10-copy-summary.md)) and Copy and Insert Refactorings ([changes-tree/11](11-refactorings-for-commit-messages.md)) see it exactly as today; only `verdicts` tells it apart from a file with no engine.

Generated files (R12): `summarize` decides a generated file only while "Mark generated files" is on. The verdict does not depend on that setting: with the setting off, `summarize` still asks `GeneratedFiles.source` for the file, from the texts it has already read, and a generated file gets the verdict `null`. The summary, its text and its rows stay as the setting says, so the check changes nothing else.

A binary file, a file with no engine or no language, and a file whose revision cannot be read have no verdict, so the tree gets no row (R12).

### Import-only file region changes (R10)

Step 4 reads the decision of outline/25 ([fold quiet declarations](../outline/25-fold-quiet-declarations.md) R17): a `FILE_REGION` row whose `node.importOnlyBlocks` is not empty counts and adds `imports` to the labels, and any other file region row gives `null`. The engine fills `importOnlyBlocks` for Java, Kotlin, Scala, Python, Go, Rust, PHP, JavaScript and TypeScript; in every other language it stays empty, so the file region row never counts.

### Tree verdict

`ReviewTreeSummaries.applyTo` already has every file's summary and runs `CrossFileMoveService.annotate`. After placing the file rows it reads `verdicts(changes, scope)` and calls `RefactoringOnly.of(verdicts, links)`:

1. No row when the adapter is not `GitLogTreeAdapter`, when the setting is off (R18), or when summaries are not computed because both summary settings are off (R19).
2. No row when the tree has more than `ChangesSummaryModifier.MAX_FILES`, 500, file nodes, when two file nodes hold changes for the same path (a merge commit, R13), or when any file node's summary and verdict are still being computed (R14).
3. No row when any file's verdict is `null`.
4. For each cross-file end of each verdict, the file's links from `CrossFileMoves.links` over the tree's files must hold a link of kind `MOVE` with `edits == 0` at that end; otherwise no row (R8, R9). With "Link code moved or extracted to another file" off there are no links, so a file with such an end gets no row.
5. Otherwise the row is inserted at index 0 of the root, with the file count and the union of the labels, `moved` added for cross-file moves (R2).

The verdict reads only the verdicts and the summaries' `candidates`; the change type filter, the reviewed marks and the "Show declarations" setting are applied to the rows afterwards and never reach it (R16).

### The row

`RefactoringOnlyNode` extends `ChangesBrowserNode<String>`, is marked as a helper node as `DeclarationNode` is, so the platform leaves it out of the selected changes and the file count (R17). It renders `RefactoringOnlyRow.title`, `Refactoring only` or a text of R20, in regular text and the grey part of R2 after `FontUtil.spaceAndThinSpace()`, and has the tooltip of R3:

> Every change in these files is a move, a rename, a renamed usage, or a formatting-only, comment-only, rewrite-only or import change. A rename candidate counts only when the evidence for it is strong.

Comment changes keep the row but not its plain text (R20): they cannot change behaviour, yet a rewritten Javadoc is not a refactoring and may be wrong. Leaving such commits unmarked was the alternative; it would hide that no code changed. Leaving out every rename candidate was the alternative to R21; a public method whose usages are all in other files is never confirmed as `renamed`, so ordinary renames would go unmarked.

Double-click and Enter on it do nothing. It is rebuilt with the tree, so a commit selected again shows it within the 1 s of changes-tree/07 R18 from the cache.

### Setting

`SmartDiffSettings.markRefactoringOnlyCommits`, default `true`, a checkbox "Mark refactoring-only commits in the Git log" in the "Interface" group after "Show review comments in the outline" ([settings/01](../settings/01-settings-page.md) R45). Changing it rebuilds the review trees through `ReviewTreeWatcher.rebuildAll` without comparing again. `SettingHelp` gets its `On:` and `Off:` texts ([settings/02](../settings/02-setting-help.md) R8); it has no picture.

### Failure

The verdict runs inside the tree's `ApiGuard` step: an exception leaves the tree without the row, as with summaries. A file whose verdict cannot be computed has `null`, so a failure never adds a row.

## Tests

| Requirement | Check |
| --- | --- |
| R6, R7, R9, R12 (status) | `RefactoringOnlyTest` (pure, over Java and Kotlin fixtures): moved, renamed (a rename whose usages were renamed), rename candidate, usages renamed, formatting-only, comment-only with the outline setting off, rewrite-only with the rule on give a verdict; rewrite-only with the rule off, changed, signature changed, uncertain, unanalyzed, a rename candidate that is also changed, a nested changed declaration under a moved one, and partial and failed results give none |
| R20 | `RefactoringOnlyTest`: the text with no, only and some comment-only changes; `RefactoringOnlyTreeTest`: a commit that changes one comment shows `Comments only` |
| R21 | `RefactoringOnlyTest`: a rename candidate counts at high confidence and not at medium; `RefactoringOnlyTreeTest`, with real files: a commit that renames a method and keeps its body shows the row with `rename candidate`, and shows no row when a stricter threshold makes the engine's confidence medium |
| R8, R9 | `RefactoringOnlyTest` over two files' candidates: an unchanged cross-file move counts; a move with 1 edit, a cross-file extraction, and an added declaration with no link do not; with the cross-file setting off no link counts |
| R10 | `RefactoringOnlyTest`: a file region change with no import-only blocks gives no verdict (the earlier test, with a clearer comment), and an import-only one counts and adds `imports`; `RefactoringOnlyImportsTest`, with real files: changed Java imports count; an import change with a package line change does not; an import change in Groovy, which outline/25 does not cover, does not |
| R11 | `RefactoringOnlyTest` and `RefactoringOnlyTreeTest`: a file with the same content on both sides gets an empty verdict, while its summary stays the one it has today, so its row and Copy Structural Summary and Copy and Insert Refactorings give the same text as before |
| R12 | `RefactoringOnlyTreeTest`: a file with a generated header keeps the commit unmarked with "Mark generated files" on and off, and with the setting off its summary is not the generated one; a binary file keeps the commit unmarked |
| R1, R2, R3, R5, R7, R13, R14, R17 | `RefactoringOnlyTreeTest` on a Git log tree model built with `GitLogTreeAdapter`: the row first, its text and tooltip, the file count; no row with one pending summary, 501 files, the same path twice; a rewrite-only commit loses its row when its rule or the option is turned off, and gets it back, without reading the files again; the tree's selected changes and file count unchanged |
| R4, R16, R18, R19 | `RefactoringOnlyTreeTest`: no row for a commit with one changed declaration; the same row with a hidden change type, reviewed marks and declarations off; no row with the setting off or both summary settings off |
| R15 | `RefactoringOnlyTreeTest`: the engine is called once per file, as without the feature |
| R18 | `SmartDiffConfigurableTest` and `SettingHelpTest`: the checkbox, its place and default, and its help text |
| R1, R2, R14 | Manual check in a running IDE: in the Git log, a commit that moves a method to a new class and fixes the imports shows the row; a commit that also changes one line of a method does not; a merge commit does not |
