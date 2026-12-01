# Copy the structural summary: details

Status: implemented, 2026-11-30

Feature: [Copy the structural summary](10-copy-summary.md)

## Design

### Data and formatter

`SummaryMarkdown` in `ui/changes/SummaryMarkdown.kt` is pure Kotlin with no IntelliJ API. It takes `List<FileEntry>` in tree order and returns `Output(text, files, declarationLines, omittedFiles, omittedDeclarationLines)`.

```kotlin
data class FileEntry(
    val path: String,
    val summary: String,
    val items: List<OutlineItem>,
)
```

The action supplies the unfiltered `FileSummary.items`, never the rows after `ChangesTreeFilter`, so hidden and reviewed changes remain in the copy (R10). A file without a `FileSummary` gets its change type as `summary` and no items. A file with a reason already has that reason in `FileSummary.text`.

The formatter uses the same `OutlineItem.title`, `tags`, `note` and `confidence` that the tree draws; it does not derive labels from the result (R7 to R10). It leaves out `reviewed`, because R10 says the copy does not describe the current reviewer's view. A row's labels are its tags' text, then its note and confidence, joined with `, `. While quieter outline rows are on, the default, `high` confidence is left out as the outline leaves it out ([outline/17](../outline/17-quieter-outline-rows.md) R6); medium and low stay.

### Markdown

- A file is `- <code(path)>: <summary>`, and each summary separator ` · ` becomes `, ` (R5).
- Whether a row is emitted depends on its kind, never on whether a label is visible. `SECTION` and the formatting, uncertain and unanalyzed group rows are omitted. A `CHANGE` row is emitted when it has a tag, a note or a confidence, including a `high` confidence that quieter rows hide; a container-only `CHANGE` row has none, so it is omitted. The `No refactorings found` `EVIDENCE` row is a message and is omitted. Every other row, such as relationship, evidence, usage, moved-code, region, candidate and unanalyzed-range rows, is emitted. Omitted rows add no line and are not counted toward the line limit, and their children stay at that level. Each emitted line carries its full title path from the file's top-level row down, each part as a code span and joined with ` › `. A changed parent with its own label is emitted, and its emitted children remain indented under it. Labels follow `: ` (R7 to R9).
- A row with no label has no colon.
- `code(text)` finds the longest run of backticks in the text and uses a delimiter one backtick longer. When text begins or ends with a backtick or a space, one space is put inside each delimiter, as CommonMark requires. Markdown punctuation inside a code span needs no other escaping (R11).
- Paths and title parts are code spans. Summary and label text, including notes that contain declaration names, is Markdown-escaped: backslashes, backticks and Markdown punctuation are prefixed with `\`, and `<`, `>` and `&` become entities. There is no raw HTML (R11).

### Limits

`MAX_FILES = 500` and `MAX_DECLARATION_LINES = 2_000` (R4, R13). Files after the first 500 are omitted whole. Declaration rows are traversed in file and tree order until 2 000 are emitted; later declaration rows are counted but omitted, while their file bullets still appear. The output ends with exactly one line when anything was omitted:

- `- _3 files left out._`
- `- _120 declaration lines left out._`
- `- _3 files and 120 declaration lines left out._`

The omitted file count comes from the selected files past 500. Their declaration rows are not counted in the omitted declaration count, because the whole files are already named as omitted.

### Tree action (R1, R2, R4 to R16)

`CopyStructuralSummaryAction` is in `ui/changes/CopyStructuralSummaryAction.kt`, and one action group is added at runtime to the same context menus as the reviewed actions:

- `ChangesViewPopupMenu` (Local Changes and the Commit tool window),
- `Vcs.Log.ChangesBrowser.Popup`,
- `Github.PullRequest.Changes.Popup`,
- `GitLab.Merge.Request.Changes.Popup`.

The action reads the selected `ChangesTree` from `PlatformDataKeys.CONTEXT_COMPONENT`. A selected file row stands for itself. A selected directory or change-list row stands for every file row below it. Duplicate file rows are removed by identity, and the remaining files are sorted by their row number in the tree, so the output follows tree order (R2, R4).

For a `SummaryChangeNode` or `ReviewSummaryNode`, the action reads the unfiltered `FileSummary` kept on the node. For a platform file row, it asks `ChangesSummaryService` for its `Change`:

- a ready summary is used;
- a file with no summary-capable engine uses its change type;
- pending summaries are awaited on a pooled thread under `ProgressManager.runProcessWithProgressAsynchronously`, never on the UI thread (R14);
- after waiting, a summary still absent uses its change type;
- failures and timeouts are `FileSummary`s with their reasons (R15).

The progress task is cancellable. Cancellation copies nothing. The task copies at most the first 500 files, matching the Changes tree limit.

The action puts `StringSelection(output.text)` into `CopyPasteManager` and writes `Structural summary copied (1 file)` or `Structural summary copied (N files)` to the current project's status bar through `WindowManager.getStatusBar(project)?.info`; it shows no notification (R12, R16).

### Outline action (R3)

`CopyOutlineSummaryAction` is registered in the outline popup group and toolbar overflow. `OutlineController` exposes a snapshot containing the current file's project-relative path, the shown state's summary and the unfiltered rows rebuilt from the kept result with no hidden change types and with `hideReviewed = false`. The action formats one `FileEntry` and copies it through the same helper as the tree action. It is enabled only while an analyzed or partial result is shown.

The outline action never compares the file. It uses the kept result and request.

### Change type fallback (R6)

A file without a summary uses its `Change.type`: `NEW` → `added`, `DELETED` → `deleted`, every other type → `modified`. A moved file that also changed is `modified`, which is conservative and never claims less changed.

### Nothing leaves the IDE (R17, R18)

The action calls only the IDE clipboard and status bar. It uses no network, process, file export, notification or pull request API. The clipboard text contains paths, titles, labels and line numbers from the rows, never request text or source code.

## Tests

| Requirement | Check |
| --- | --- |
| R4 to R10 | `SummaryMarkdownTest`: the feature file's full example exactly; nesting; every label kind; relationships, extraction, inlining and moved-code rows; a high-confidence relationship row built by `RefactoringsModel` is copied without `high` with quieter rows on and with `high` with them off; group and section rows and the `No refactorings found` message add no line and are not counted; hidden and reviewed rows are included without those states being named |
| R11 | `SummaryMarkdownTest`: paths and each title form with backticks, spaces and Markdown punctuation; no raw HTML |
| R13 | `SummaryMarkdownTest`: 500 files, 501 files, 2 000 lines, 2 001 lines and both limits; one ending line with the omitted counts |
| R1, R2 | `CopyStructuralSummaryActionTest`: action registration and enabled state for a file, directory, change list and empty selection; duplicate rows removed and tree order kept |
| R6 | `CopyStructuralSummaryActionTest`: added, deleted and modified file rows without a summary |
| R12, R16 | `CopyStructuralSummaryActionTest`: the clipboard receives the Markdown as plain text and the copied file count is reported without a notification |
| R9 | `CopyStructuralSummaryActionTest`: the Changes-view copy follows the quieter rows setting, on and off |
| R14, R15 | `CopyStructuralSummaryActionTest`: a pending summary computes off the UI thread under cancellable progress; failure and timeout reasons are copied |
| R3 | `OutlineIntegrationTest`: the outline action is enabled on a shown result, copies one file from the kept result and does not compare again |
| R17, R18 | `CopyStructuralSummaryArchitectureTest`: the copy package uses no network, process, notification or file-writing API; formatter output contains no footer or plugin name |
