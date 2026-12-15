# Refactoring-only commits: details

Status: proposed, 2026-12-15

Feature: [Refactoring-only commits](12-refactoring-only-commits.md)

## Design

The verdict is built from what the Git log tree's summaries already hold ([changes-tree/07](07-review-tree-summaries.md)). Each file's summary carries a per-file verdict computed with the summary; the tree combines the verdicts, with the cross-file moves between its files, each time it applies summaries to a new model. No comparison runs for the verdict alone (R15).

### Where the marker lives

The roadmap left three places open: the commit details panel, a column of the log's table, or a filter.

- **The commit details tree**, chosen. The tree already summarizes the files of the selected commits, one at a time in the background, and only for commits the user selects, which is what the roadmap asks for after RefactorInsight's issues #41, #36 and #8. It goes through the existing [review tree](../../GLOSSARY.md#review-tree) hook (ADR 0013), with no new platform API.
- **A log column** (`com.intellij.vcsLogCustomColumn`) lives in the log's implementation module, which the plugin does not link against ([changes-tree/07 details](07-review-tree-summaries-details.md)), and a column filled only for commits the user has selected would look broken for all the others. Filling it for every row is what the roadmap rules out.
- **The commit details panel** takes its statuses from `VcsCommitExternalStatusProvider`, which is `@ApiStatus.Experimental`; the marker would be one more experimental API to list and guard under [platform/01](../platform/01-platform-api-stability.md), for a place that the tree already covers.
- **A filter** needs every commit analyzed, as the column does.

### Per-file verdict

`FileSummary` gains `refactoring: RefactoringVerdict?`, computed in `ChangesSummaryService.summarize` next to `candidates`:

```kotlin
class RefactoringVerdict(
    /** The labels found, for the row's text (R2). */
    val labels: Set<RefactoringLabel>,
    /** Removed and added declarations that count only as ends of an unchanged cross-file move (R8). */
    val crossFileEnds: List<CrossFileMoves.End>,
)
```

`null` means the file is not refactoring-only. `RefactoringOnly.verdict(result, oldText, newText, rewriteOnly)` in `ui/changes/RefactoringOnly.kt`, pure Kotlin over the result, decides it:

1. `null` unless `result.status == Status.ANALYZED`; `PARTIAL`, `FAILED`, `TOO_LARGE` and a time-out give `null` (R12). A generated file gives `null` before any comparison, whatever "Summarize generated files" is set to (R12).
2. The rows are built again with `OutlineModel.build(result, oldText, newText, formattingInline = true, markCommentOnly = true, rewriteOnly = settings.rewriteOnlyRules)`, so comment-only changes count whatever the outline's setting is and rewrite-only ones only for enabled rules (R7). The summary's own rows, built without them for the tree, are not used. Both builds read the same result, so this costs no comparison.
3. Every row of kind `CHANGE`, at every level, is checked. Its labels must all be in `QUIET = {MOVED, RENAME_CANDIDATE, USAGES_RENAMED, FORMATTING_ONLY, COMMENT_ONLY, REWRITE_ONLY}` (R6). A row labelled exactly `added` or `removed`, with no child of another label, is kept as a cross-file end (R8); any other label gives `null` (R9). `UNCERTAIN_GROUP`, `UNANALYZED_GROUP`, `UNANALYZED_RANGE` and `CANDIDATE` rows give `null`.
4. The `FILE_REGION` row, when there is one, counts only when the import-only check of outline/25 says its change is import-only, and adds `imports` to the labels (R10). Any other file region change gives `null`.
5. A file with no reported change, such as a file moved with the same content, gives an empty verdict (R11). Its summary is `null` today (the platform row stays); `summarize` returns a `FileSummary` with no text instead, so the tree tells it apart from a file with no engine. A review tree keeps the platform row for a summary with no text and no rows, as it does now.

A binary file, a file with no engine or no language, and a file whose revision cannot be read have no summary and keep the verdict `null` at tree level (R12).

### Dependency on import-only changes

R10 reuses the import-only check that the "Fold changes outside declarations" work adds to outline/25 (branch `feat/fold-import-only-changes`), a pure function over the result. The implementation of this feature waits for that work to merge and calls the same function. If it has not merged, step 4 treats every file region change as not import-only, R10 is marked partly implemented in the status line, and the gap is listed in the pull request.

### Tree verdict

`ReviewTreeSummaries.applyTo` already has every file's summary and runs `CrossFileMoveService.annotate`. After placing the file rows it calls `RefactoringOnly.of(summaries, links)`:

1. No row when the adapter is not `GitLogTreeAdapter`, when the setting is off (R18), or when summaries are not computed because both summary settings are off (R19).
2. No row when the tree has more than `ChangesSummaryModifier.MAX_FILES`, 500, file nodes, when two file nodes hold changes for the same path (a merge commit, R13), or when any file node's summary is still unknown (R14).
3. No row when any file's verdict is `null`.
4. For each cross-file end of each verdict, the file's links from `CrossFileMoves.links` over the tree's files must hold a link of kind `MOVE` with `edits == 0` at that end; otherwise no row (R8, R9). With "Link code moved or extracted to another file" off there are no links, so a file with such an end gets no row.
5. Otherwise the row is inserted at index 0 of the root, with the file count and the union of the labels, `moved` added for cross-file moves (R2).

The verdict reads only summaries and their `candidates`; the change type filter, the reviewed marks and the "Show declarations" setting are applied to the rows afterwards and never reach it (R16).

### The row

`RefactoringOnlyNode` extends `ChangesBrowserNode<String>`, is marked as a helper node as `DeclarationNode` is, so the platform leaves it out of the selected changes and the file count (R17). It renders `Refactoring only` in regular text and the grey part of R2 after `FontUtil.spaceAndThinSpace()`, and has the tooltip of R3:

> Every change in these files is a move, a rename candidate, a renamed usage, or a formatting-only, comment-only, rewrite-only or import change. A rename candidate may pair the wrong declarations.

Double-click and Enter on it do nothing. It is rebuilt with the tree, so a commit selected again shows it within the 1 s of changes-tree/07 R18 from the cache.

### Setting

`SmartDiffSettings.markRefactoringOnlyCommits`, default `true`, a checkbox "Mark refactoring-only commits in the Git log" in the "Interface" group after "Show review comments in the outline" ([settings/01](../settings/01-settings-page.md) R45). Changing it rebuilds the review trees through `ReviewTreeWatcher.rebuildAll` without comparing again. `SettingHelp` gets its `On:` and `Off:` texts ([settings/02](../settings/02-setting-help.md) R8); it has no picture.

### Failure

The verdict runs inside the tree's `ApiGuard` step: an exception leaves the tree without the row, as with summaries. A file whose verdict cannot be computed has `null`, so a failure never adds a row.

## Tests

| Requirement | Check |
| --- | --- |
| R6, R7, R9, R12 | `RefactoringOnlyTest` (pure, over Java and Kotlin fixtures): moved, rename candidate, usages renamed, formatting-only, comment-only with the outline setting off, rewrite-only with the rule on give a verdict; rewrite-only with the rule off, changed, signature changed, uncertain, unanalyzed, a rename candidate that is also changed, a nested changed declaration under a moved one, and partial and failed results give none |
| R8, R9 | `RefactoringOnlyTest` over two files' candidates: an unchanged cross-file move counts; a move with 1 edit, a cross-file extraction, and an added declaration with no link do not; with the cross-file setting off no link counts |
| R10 | `RefactoringOnlyTest`: an import-only file region change counts and adds `imports`; an import change with a package line change does not |
| R11 | `RefactoringOnlyTest` and `ChangesSummaryServiceTest`: a file with the same content on both sides counts and keeps the platform row |
| R1, R2, R3, R5, R13, R14, R17 | `RefactoringOnlyTreeTest` on a Git log tree model built with `GitLogTreeAdapter`: the row first, its text and tooltip, the file count; no row with one pending summary, 501 files, the same path twice; the tree's selected changes and file count unchanged |
| R4, R16, R18, R19 | `RefactoringOnlyTreeTest`: no row for a commit with one changed declaration; the same row with a hidden change type, reviewed marks and declarations off; no row with the setting off or both summary settings off |
| R15 | `RefactoringOnlyTreeTest`: the engine is called once per file, as without the feature |
| R18 | `SmartDiffConfigurableTest` and `SettingHelpTest`: the checkbox, its place and default, and its help text |
| R1, R2, R14 | Manual check in a running IDE: in the Git log, a commit that moves a method to a new class and fixes the imports shows the row; a commit that also changes one line of a method does not; a merge commit does not |
