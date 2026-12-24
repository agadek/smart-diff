# Comment on a change: details

Status: implemented, 2026-12-14

**Feature:** [Comment on a change](27-comment-on-a-change.md)

## Design

### 1. What the plugins offer (R3, R13, R14)

The bundled GitHub and GitLab plugins show review threads in a diff through a `DiffExtension` each (`GHPRReviewDiffExtension`, `GitLabMergeRequestDiffExtension`). Each one attaches to any `DiffViewerBase` whose context carries its pull or merge request view model, and calls the collaboration tools' `DiffViewerBase.showCodeReview`, which handles `SimpleOnesideDiffViewer`, `UnifiedDiffViewer` and `TwosideTextDiffViewer`. For each editor of the viewer it stores a model in the editor's user data under `CodeReviewCommentableEditorModel.KEY`, and removes it when the review stops. The model's type is `CodeReviewEditorGutterControlsModel`, a `CodeReviewCommentableEditorModel`:

| Member | Use |
| --- | --- |
| `canCreateComment(lineIdx)`, `requestNewComment(lineIdx)` | Whether a comment can start on an editor line, and opening the plugin's new-comment editor there |
| `WithMultilineComments.canCreateComment(LineRange)`, `requestNewComment(LineRange)` | The same for a range of lines; the GitHub plugin implements it, the GitLab plugin only on newer builds |
| `gutterControlsState.value.linesWithComments` | The editor lines that have a shown review thread ([outline/28](28-comment-marks.md)) |
| `toggleComments(lineIdx)` | Showing or hiding the threads on a line, as a click on the gutter icon does ([outline/28](28-comment-marks.md)) |

These interfaces and the key are the same in 2025.1 (branch 251) and on the current platform, and are plugin-neutral: the platform's own "Add Comment" action (`Code.Review.Editor.New.Comment`, Ctrl+Shift+X) uses only them. They are marked experimental, so each use is listed in [PLATFORM-API.md](../../PLATFORM-API.md) and guarded by the new `GuardedFeature.REVIEW_COMMENTS` ([ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)). Nothing of the GitHub or GitLab plugins' own classes is used.

The SMART Diff viewer, `FilteringDiffViewer`, extends `SimpleDiffViewer`, a `TwosideTextDiffViewer`, so the plugins attach to it as to the native side-by-side viewer (R13). This is read from the sources and is the first manual check below. The viewer's fading (outline/04 R6) removes the fill and the diff's own gutter actions of faded changes; the plugins' gutter controls are a separate renderer and stay.

A review diff ([glossary](../../GLOSSARY.md#review-diff)) is a two-sided diff in which at least one editor has a model under the key. The model appears after the viewer is created, when the plugin has loaded the request's threads, so the action looks it up on each `update`; nothing is cached.

### 2. The adapter

`ReviewCommentsAdapter` in `io.github.agadek.smartdiff.ui.review` is the only class that touches the collaboration tools' review classes (architecture test, platform/01 R7). It exposes plugin-neutral calls on an `EditorEx`:

```kotlin
internal object ReviewCommentsAdapter {
    fun isReviewEditor(editor: Editor): Boolean
    fun canComment(editor: Editor, lines: IntRange): Boolean      // multi-line when supported, else lines.first only
    fun requestComment(editor: Editor, lines: IntRange)
    fun commentedLines(editor: Editor): Set<Int>                 // outline/28
    fun toggleThreads(editor: Editor, line: Int)                 // outline/28
    fun watch(editor: Editor, parent: Disposable, onChange: () -> Unit) // outline/28
}
```

Each call runs inside `ApiGuard.run(REVIEW_COMMENTS, fallback)`; with the feature off every call answers "not a review editor". The four actions of outline/27 and outline/28 are registered once, in the main `plugin.xml`, so enabling both the GitHub and the GitLab plugin does not register an action id twice. The action classes never name a collaboration tools class: they reach it only through `ReviewCommentsAdapter`, which they call inside `ApiGuard.run`. Before it touches any review class the adapter checks that the GitHub or the GitLab plugin is installed and enabled (`PluginManagerCore.isPluginInstalled` and not `isDisabled`, for `org.jetbrains.plugins.github` or `org.jetbrains.plugins.gitlab`; `getPlugin` is internal API); otherwise it answers "not a review editor" without loading the review classes, so the actions stay hidden. When the classes are missing or changed, the `LinkageError` from loading the adapter turns `REVIEW_COMMENTS` off. Either way the plugin loads and the other features are unchanged (R14). The collaboration tools module is already a compile-time dependency (`bundledModule("intellij.platform.collaborationTools")`, changes-tree/07).

### 3. Which lines (R4 to R7)

`CommentTarget.lines(row, side, fragments)` (pure) picks the lines from the selected row's range on the side (the new side, or the old side when the row has no new range) and the viewer's line fragments (`SimpleDiffViewer.getDiffChanges()`, each with start and end lines on both sides):

1. The first fragment whose lines on that side intersect the row's line range gives the first candidate range: its lines on that side, cut to the row's range. A fragment with no lines on that side (a pure deletion inside the declaration, seen from the new side) gives the one line after it, or before it at the end of the range.
2. The candidates, in order: that range (R4); each line of it from the first (R5); each line of the row's range from the first (R6). The first candidate the adapter accepts wins. A multi-line candidate is tried only when it has more than one line.
3. No candidate accepted: the action is disabled with `Not part of the pull request's changes` as its description (R7).

GitHub accepts a multi-line comment only inside one diff hunk, and both plugins accept a line only inside the request's diff, which is why the fall-backs exist. The candidates are tried with `canComment` only, which read state and change nothing, so `update` can run them on the EDT. A row whose range is over 2,000 lines tries at most its first 2,000 lines for R6, so `update` stays cheap.

### 4. The action (R1, R2, R8 to R10)

`CommentOnChangeAction`, a `DumbAwareAction` with id `SmartDiff.CommentOnChange` and the text "Comment on This Change", with `ActionUpdateThread.EDT`, in the outline's popup group after the review navigation group. It finds the controller as the review navigation actions do (outline/16 details): from the editor's `OutlineController.EDITOR_KEY`, or else from `DiffDataKeys.DIFF_VIEWER`, and takes the selected row of the shown view, so the container tree and the refactorings view behave the same (R10). The "Comment on This Change" button of the review buttons ([outline/26](26-review-buttons.md) R4, R10) runs this action's comment on its row through `CommentOnChangeAction.targetFor` and `treeTargetFor`, which find the row's target as the action does for the selected row, and is hidden wherever the action is hidden or disabled, including the case of R7.

`actionPerformed` puts the caret on the target's first line in the target side's editor, scrolls it into view and, as the platform's own action does, calls `requestComment` from `scrollingModel.runActionOnScrollingFinished`, so the plugin's editor opens in view and takes the focus itself (R8). It works from the outline or either editor (R9).

Default shortcut in `$default`: `control alt shift QUOTE` (`control alt shift M` is taken by Extract Function to Scope and `control alt shift C` by Copy Reference; the semicolon is Review Later's, [outline/54](54-one-key-per-action.md) R8), checked like outline/16 R8 by a test that asks the default keymap, the bundled macOS keymaps and the GNOME and KDE keymaps for every action on the keystroke, with the GitHub and GitLab plugins loaded.

### 5. From a review tree (R11, R12)

The declaration rows of a pull or merge request's review tree already open the file's diff with the row's declaration selected (changes-tree/07 R10). `CommentOnChangeAction.update` there needs only a declaration row of a `GitHubTreeAdapter` or `GitLabTreeAdapter` tree; it cannot know yet whether the plugin accepts the lines, so it stays enabled. `actionPerformed` opens the row the same way and registers a one-shot wait on the opened outline: when the outline selects the revealed row (`CommentOnChangeAction.revealed`), it checks every 250 ms whether the row's editor has become a review editor, and then runs §4 on the selected row once. The path is matched by identity, as the review tree hands the same `OutlinePath` object to `PendingOutlineReveal` (`PendingComments`). The `SmartDiff.ReviewComments` group is added to the GitHub and GitLab request trees' context menus (`Github.PullRequest.Changes.Popup`, `GitLab.Merge.Request.Changes.Popup`) by `ReviewedTreeMenus`, as the reviewed actions are. After 10 s without a review editor, or when the diff is closed, the wait ends silently (R12). The 10 s wait is for the plugin to attach its review model, not for threads: a review diff with no threads is still commentable.

### 6. Failures

- The plugin removes its model (the request is closed, the user signs out): the action hides on the next `update`.
- `requestComment` throws anything but a `LinkageError`: logged as a warning, nothing shown; a `LinkageError` turns `REVIEW_COMMENTS` off through `ApiGuard`, which reports it once (platform/01 R14).
- SMART Diff stores nothing and sends nothing: the plugin posts the comment with its own account when the user submits it (R15, product scope P1).

## Tests

| Requirement | Check |
| --- | --- |
| R4 to R7 | `CommentTargetTest` (pure): a changed method's first fragment, a fragment cut to the row's range, a pure deletion inside a method, a removed declaration on the old side, a plugin that accepts only single lines, only a later line, only a line outside the changes, nothing at all; the 2,000-line cap |
| R1, R2 | `CommentOnChangeActionTest` `test outline 27 R1 R2 the action is registered and its shortcut does not clash`: the group, the keystroke free in the default, macOS, GNOME and KDE keymaps, and the place after review navigation in the outline's menu |
| R3 | `CommentOnChangeActionTest` `test outline 27 R3 hidden outside a review diff and shown in one`, with a fake `CodeReviewEditorGutterControlsModel` under the key: hidden without the model or without the plugins, shown with it |
| R4, R8, R9 | `CommentOnChangeActionTest` `test outline 27 R4 R8 R9 the comment editor opens on the first changed line` and `test outline 27 R9 from an editor without a selected row the caret's row is used`: the fake records `requestNewComment` after the scroll, with the caret on the line |
| R5, R6 | `CommentOnChangeActionTest` `test outline 27 R5 R6 a later line when the first is refused` |
| R7 | `CommentOnChangeActionTest` `test outline 27 R7 disabled with a reason when no line is accepted` |
| R11, R12 | `CommentOnChangeActionTest` `test outline 27 R11 a row opened from a review tree is commented on once the model arrives` and `test outline 27 R12 nothing is requested when the model does not arrive in time` (the wait shortened through `CommentOnChangeAction.waitMillis`); the review tree's own menu is in the manual check |
| R10 | The refactorings view selects rows of the same kinds with the same ranges, which `CommentOnChangeAction.target` reads alike; manual check |
| R14 | `ArchitectureTest`: only `ReviewCommentsAdapter` uses `CodeReviewCommentableEditorModel`; `OptionalDescriptorTest` and `PluginLoadingTest`: the plugin loads without the GitHub and GitLab plugins |
| R15 | Review of the change: `io.github.agadek.smartdiff.ui.review` uses no network, storage or credential API |
| R13, R8 | Manual check below |

Manual check, in IntelliJ IDEA 2025.1 and the latest release, signed in to GitHub with a test pull request and to GitLab with a test merge request: open a changed Java file in the native side-by-side viewer and in the SMART Diff viewer; both show the same inline threads and gutter comment icons, and "Add Comment" works in both (R13). Select a changed method in the outline and press the shortcut: the comment editor opens on its first changed lines with the focus in it; submit a comment and see it posted on those lines on the website. Repeat from a declaration row of the pull request's tree (R11), and on a method outside the request's changes (R7).

## Open questions

- Whether to fill the new comment with the change's context, such as `applyDiscount: signature changed`. The neutral model has no way to set the editor's text; it would need each plugin's internal new-comment view model, so it is left to SMART Diff's own comment popup (roadmap step 3).
