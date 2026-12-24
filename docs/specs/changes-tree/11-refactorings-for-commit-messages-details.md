# Refactorings for commit messages: details

Status: implemented, 2026-12-14; R28 and R29 added 2026-12-24

Feature: [Refactorings for commit messages](11-refactorings-for-commit-messages.md)

## Design

Both actions build one list from the same pure formatter. They differ only in which files they list (R5) and where the text goes (R22, R23). The list is built from what the summaries already hold, so neither action compares a file that the trees have summarized.

### Data

`FileSummary` gains `relationships: List<Relationship>`, the analyzed result's `relationships` as `ChangesSummaryService.summarize` receives them, empty for a file that is not analyzed or has a reason, and `analyzed: Boolean`, true for an analyzed or partly analyzed file that is not generated. `withItems` keeps both. It is unfiltered: the change type filter, the relationship kind filter and the reviewed marks never touch it (R16). The trees compare with `detectCodeMoves = false`, so it holds no code moves, and the formatter still skips them (R7).

A summary computed before this field existed is never kept across IDE restarts, so no migration is needed.

### Collecting the files

`RefactoringsCopy.entries(project, changes, known, cancellation)` returns one `RefactoringsMarkdown.FileEntry` per listed file, on a pooled thread:

- **Copy Refactorings** takes the files of `StructuralSummaryCopy.selectedFiles(tree)` in tree order (R2, R15). A file row with a `FileSummary` uses it; pending files are awaited through the tree's scope as "Copy Structural Summary" does ([changes-tree/10 details](10-copy-summary-details.md), R21).
- **Insert Refactorings** takes the commit workflow UI's `getIncludedChanges()` through `CommitMessageData` (see Platform APIs), read on the event dispatch thread when the action runs, sorted by `StructuralSummaryCopy.path` (R15), and awaits their summaries in the Local Changes scope through `ChangesSummaryService.awaitSummaries(changes, cancellation)` (R21).
- Both cut the files at `SummaryMarkdown.MAX_FILES`, 500 (R5).
- A file whose summary is absent has no engine and is skipped without being counted. A file whose summary has `analyzed` false, because it is generated, failed, timed out or is too large, adds no entry and is counted as not analyzed (R18, R26). `RefactoringsCopy.format` does both.

The task runs under `Task.Backgroundable` with cancellation, as changes-tree/10 R14 does. Cancelling it changes nothing.

### Cross-file links (R12, R13, R17)

Cross-file links are matched again over the listed files only, from the `FileSummary.candidates` each summary already holds: `CrossFileMoves.links(files, candidates)` with the listed files as the change set. The rows' existing notes are not read, because a tree's notes may point to a file that is not listed, which the list leaves out. With `SmartDiffSettings.linkCrossFileMoves` off, no links are matched (R17).

A link is listed once, from its added end (`CrossFileLink.removed == false`): the added declaration of a move, the target of an extraction. Its bullet is placed under whichever of its two files comes first in the list's file order (R15).

### Formatter

`RefactoringsMarkdown` in `ui/changes/RefactoringsMarkdown.kt` is pure Kotlin with no IntelliJ API. It takes the entries and the cross-file links and returns `Output(text, bullets, omittedBullets)`.

For each file, in order:

1. `RefactoringsModel.visibleRelationships(result)` order: relationships sorted by their first new-side position (R15). The formatter sorts `FileSummary.relationships` the same way, without a result.
2. A relationship is skipped when its confidence is `LOW`, or its kinds are empty or exactly `{CODE_MOVE}`; `CODE_MOVE` is dropped from a relationship of several kinds (R6, R7).
3. The bullet's phrase comes from the table below; names are `RefactoringsModel`'s `name(subject)`, made internal for this, each in `SummaryMarkdown.code` (R10, R20).
4. The suffix is ` (candidate)`, ` (N usages)` or ` (candidate, N usages)`, from `Confidence.MEDIUM` and the count of `Evidence.Reference` (R8, R9). `1 usage` is singular.
5. Then the cross-file bullets placed under this file, in new-side order of their added end.

| Kinds | Phrase |
| --- | --- |
| rename | ``Rename `old` to `new` in `file` `` |
| move, same name | ``Move `name` in `file` `` |
| kind change, same name | ``Change kind of `name` from class to interface in `file` ``, the kind names of `OutlineModel.kindName` |
| extraction | ``Extract `new` from `old` in `file` `` |
| inlining | ``Inline `old` into `new` in `file` `` |
| several kinds, or one kind with names that differ where the row above has one name | The verbs in the order rename, move, change kind of, extract, inline, as `Rename and move`, lower case after the first, then `` `old` to `new` `` or `` `name` `` when the names are equal (R11) |
| cross-file move | ``Move `name` from `old file` to `new file` `` |
| cross-file extraction | ``Extract `target` in `new file` from `source` in `old file` `` |

A relationship with more than one old or new endpoint names its first ones and adds ` +N more` after the names, before `in`, as the refactorings view title does.

File names (R14): a file is named by `CrossFileFile.name`, its file name. When two listed files share a name, both are named by their path from the project directory, as relationships/09 R12 does. Only files that appear in a bullet take part in the check.

Text outside code spans, the verbs, `in`, `from`, `to` and the suffix, is fixed and needs no escaping; kind names go through `SummaryMarkdown`'s escaping (R20).

### Limits

`MAX_BULLETS = 200` (R19). Bullets past it are counted, not written, and the text ends with `- _N more refactorings left out._`, or `- _1 more refactoring left out._`. 200 lines are already far longer than a readable commit message body; the limit only keeps a huge refactoring from freezing the commit message editor.

### Copy Refactorings (R1, R2, R22, R25 to R27)

`CopyRefactoringsAction`, in `ui/changes/RefactoringsActions.kt` with `InsertRefactoringsAction` and the `RefactoringsCopy` helpers, is added to the `SmartDiff.ChangesTree.CopySummary` group after `CopyStructuralSummaryAction`, so it reaches every menu the group is installed in by `CopySummaryMenus` (R1). Its `update` is `StructuralSummaryCopy.hasSelectedFile` (R2). On success it writes the text through `StructuralSummaryCopy.clipboardWriter` and one line through `statusWriter` (R22). An empty list writes only `No refactorings found` (R25).

### Insert Refactorings (R3, R4, R23 to R27)

`InsertRefactoringsAction` is registered in `smartdiff-vcs.xml` with `<add-to-group group-id="Vcs.MessageActionGroup" anchor="last"/>`. That group is the commit message toolbar of the Commit tool window, which references it from `ChangesView.CommitToolbar`, and of the commit dialog (R3). Its `update` runs on `ActionUpdateThread.EDT` and enables the action when the commit workflow UI is present and its `getIncludedChanges()` is not empty, and the commit message document is present and writable, both read through `CommitMessageData` (R4).

On success, on the event dispatch thread, it appends to the document inside one `WriteCommandAction.runWriteCommandAction(project, "Insert Refactorings", null, …)`, which is one undoable step (R23):

- message empty or only white space: the document's text is replaced by the list (R24);
- otherwise: trailing white space is kept as it is, and `"\n\n" + list` is inserted after the last non-blank character when the message ends without a blank line, `"\n" + list` when it ends with one line break, and `list` when it already ends with a blank line, so exactly one blank line separates them (R23).

When the document changed between starting and finishing, the list is still appended to its current text; the included changes are the ones read when the action started.

The status line is `Refactorings inserted (N)`, with the same `No refactorings found` and `, N files not analyzed` forms (R25, R26).

### The balloon (R28, R29)

`InsertRefactoringsBalloon` shows a `JBPopupFactory` balloon above the commit message's editor, or above the clicked toolbar when no editor of the document shows, and shows none when neither does. "Undo" does not go through `UndoManager`, which needs a file editor that the commit message does not have. The action keeps the message from before and after the insertion, and `RefactoringsCopy.undoInsert` puts the earlier text back in one command, only while the message is still the later one, so typing is never lost. A document listener hides the balloon at the first change. The IDE's own Undo works as before (R23).

### Platform APIs

`Vcs.MessageActionGroup` is in the platform from 2025.1 onwards. In 2026.3, `VcsDataKeys` and `CommitWorkflowUi` live in the `intellij.platform.vcs` content module, which the plugin's `com.intellij.modules.vcs` dependency does not resolve for Plugin Verifier. So `CommitMessageData` reads both data keys by their names (`"Vcs.CommitWorkflowUI"`, `"COMMIT_MESSAGE_DOCUMENT"`) and calls the public `getIncludedChanges` by reflection, as the [moves-across-files details](../relationships/09-moves-across-files-details.md) do for `ChangeListManager`. When either is missing at run time, the action stays hidden.

### Nothing leaves the IDE (R27)

Both actions use only the clipboard, the commit message document and the status bar. The text holds names and file paths, never code. There is no heading, so the author chooses one, such as `Refactorings:`, when the message needs it.

## Tests

| Requirement | Check |
| --- | --- |
| R6 to R11, R14, R15, R19, R20 | `RefactoringsMarkdownTest`: the feature file's example exactly; each kind's phrase; several kinds; `+N more`; low confidence and code moves skipped; medium confidence and usage counts, singular and plural; files in the given order and relationships in new-side order; two files with one name; 200 and 201 bullets and the ending line; names with backticks and Markdown punctuation |
| R12, R13, R15, R17 | `RefactoringsMarkdownTest` over `FileSummary` candidates of two files: a move and an extraction listed once, under the first file; a link to a file that is not listed is left out; no cross-file bullets with the setting off |
| R16 | `RefactoringsMarkdownTest`: a summary whose rows a hidden change type and a reviewed mark filter still lists all its relationships |
| R18, R26 | `RefactoringsMarkdownTest`: generated and not-analyzed files add no bullet and are counted in the status line; a file without a summary is not counted |
| R1, R3, R4 | `RefactoringsActionsTest`: "Copy Refactorings" right after "Copy Structural Summary" in the shared menu group; "Insert Refactorings" in `Vcs.MessageActionGroup` and hidden without a commit workflow; `CommitMessageData` keeps the platform's key names and reads `getIncludedChanges()`, null when the method is missing |
| R23, R24 | `RefactoringsActionsTest`: the list appended in one command, and an empty message getting the list alone; `RefactoringsMarkdownTest`: appending to an empty message, to one with no final line break, one line break, a blank line and a line of spaces |
| R25, R28, R29 | `RefactoringsActionsTest`: Undo gives the message back and hides the balloon; an edit hides it, and Undo then changes nothing; no refactorings are said without a link, and so is a read-only commit message, which stays as it is |
| R2, R5, R21, R22, R25 | Shared with "Copy Structural Summary": the same enabled check, file selection, 500-file cut and background awaiting, which `CopyStructuralSummaryActionTest` covers; the clipboard and the status line through the same writers |
| R27 | `CopyStructuralSummaryArchitectureTest` extended to the new classes: no network, process, notification or file-writing API; formatter output has no heading, footer or plugin name |
| R3, R15, R22 to R25 | Manual check: in a project with the example's commit, click "Insert Refactorings" in the Commit tool window and in the commit dialog, check the text, its path order and that one Undo removes it; then "Copy Refactorings" on the same files in Local Changes and in the Git log, and on a file with no refactoring |
