# Review thread details in the outline: details

Status: implemented, 2026-12-21

**Feature:** [Review thread details in the outline](29-review-thread-details.md)

## Design

### 1. What the plugins offer (R3 to R5, R9)

The sources of the GitHub and GitLab plugins were read on branches 251 (2025.1, the lowest supported build), 252, 253, 261, 262 and 263, and on the current main branch, on 2026-12-21. The model that outline/28 reads from the editor, under `CodeReviewCommentableEditorModel.KEY`, is in both plugins a `CodeReviewEditorModel<I>`, so it is also a `CodeReviewEditorInlaysModel<I>` of the collaboration tools. Its `inlays: StateFlow<Collection<I>>` holds one inlay model for each thread the plugin knows on that editor, shown or not, plus drafts and new-comment editors. Each inlay is a public `CodeReviewInlayModel` with `line: StateFlow<Int?>` and `isVisible: StateFlow<Boolean>`.

What the thread is, is only in the plugins' own classes:

| | GitHub | GitLab |
| --- | --- | --- |
| Thread inlay (Kotlin `internal` in every branch) | `GHPREditorMappedComponentModel.Thread`, property `vm` | `GitLabMergeRequestEditorMappedComponentModel.Discussion`, property `vm` |
| Inlays that are not threads (R5) | `NewComment`, and `AIComment` in 2025.1 | `DraftNote`, `NewDiscussion` |
| Thread view model (public interface) | `GHPRCompactReviewThreadViewModel` | `GitLabMergeRequestDiscussionViewModel` |
| Resolved state (R4, R6) | `isResolved: StateFlow<Boolean>`, from the collaboration tools' `CodeReviewResolvableItemViewModel` | the same |
| Comments | `comments: StateFlow<List<CommentItem>>`, `Comment(vm)` or `Expander(collapsedCount)` | `notes: StateFlow<List<NoteItem>>`, `Note(vm)` or `Expander(collapsedCount)` |
| Author | `GHPRReviewThreadCommentViewModel.author.login` | `GitLabNoteViewModel.author.username` |
| Text | `bodyVm.blocks.value`, the `GHPRCommentBodyBlock.HTML` blocks; `bodyVm.body` is public up to 261 and private from 262, `blocks` is public in every branch | `GitLabNoteViewModel.body.value`, plain Markdown |
| Draft (R5) | every comment's `isPending.value` is true | the `DraftNote` inlay |

Resolved threads are in `inlays` while the plugin hides them: GitHub computes `isVisible` from the thread's mapping and the "show resolved" option, GitLab from `isResolved` and its discussions view option. So R4 needs nothing more than not filtering on `isVisible`.

From the current main branch on, the GitLab plugin's editor classes are in the content module `intellij.vcs.gitlab.shared`, in the same package; no released build has that layout yet (open question 1).

### 2. Adapters (R22, R24)

[ADR 0018](../../adr/0018-review-thread-details-through-each-plugins-thread-view-models.md) records the choice. A plugin-neutral result in `ui.review`:

```kotlin
data class ReviewThreadInfo(
    val line: Int,               // 0-based editor line, the inlay's line
    val resolved: Boolean,
    val author: String?,
    val firstLine: String?,      // the first comment's first line, null when the text cannot be read
    val replies: Int,            // comments after the first, collapsed ones included
)
```

A new extension point `io.github.agadek.smartdiff.reviewThreadSource`, interface `ReviewThreadSource { fun threads(editor: Editor): List<ReviewThreadInfo>? }`, with one implementation each in `smartdiff-github.xml` and `smartdiff-gitlab.xml`, so the plugins' classes are loaded only when the plugin is (R24): `GitHubReviewThreads` and `GitLabReviewThreads` in `ui.review.github` and `ui.review.gitlab`. `ReviewThreadsAdapter.threads(editor)` asks each source and takes the first non-null answer; null means no thread details, and the outline falls back to outline/28 (R22).

The thread inlay classes are Kotlin `internal`, so Kotlin code of another plugin cannot name them. Each source has one small Java class, `GitHubThreadInlays` and `GitLabThreadInlays`, that tests `instanceof` on the inlay class and returns its `getVm()` typed as the public view model interface; Java sees the classes as public, which they are in bytecode. Everything else, the view model interfaces, the comment and note view models and `GHPRCommentBodyBlock`, is public and used from Kotlin.

Each source runs inside `ApiGuard.run` with its own feature, `GuardedFeature.REVIEW_THREADS_GITHUB` and `REVIEW_THREADS_GITLAB`, so a changed class turns off the details of that plugin only (R22). The text is read inside a nested guard, `REVIEW_THREAD_TEXT`, so a changed body class leaves `firstLine` null and keeps the counts and the resolved state; the preview then shows the author, `resolved` and `+N replies` only.

Every class used gets a row in [PLATFORM-API.md](../../PLATFORM-API.md) with its feature. The Plugin Verifier of 2026-12-21 (1.411) does not report the Java classes' use of the Kotlin `internal` inlay classes: it treats only `@ApiStatus.Internal` declarations as internal API, so the rows name those classes, and each release's verifier report is still read for the plugins' packages. The editor model's `inlays` and each inlay's `line` are read in `ReviewCommentsAdapter` under the plugin's own guard, `REVIEW_THREADS_GITHUB` or `REVIEW_THREADS_GITLAB`, not under `REVIEW_COMMENTS`, so a change to them turns off only the thread details and keeps the line marks of outline/28. The text guard also catches runtime exceptions while reading the text and then leaves `firstLine` null.

### 3. Reading (R3 to R5, R9, R10)

For each inlay that the Java class accepts: `line.value` gives the line, null skips the thread (it is not mapped to this editor). A GitHub thread whose comments are all pending is a draft and is skipped (R5). The first `Comment` or `Note` gives the author and the text; `replies` is the number of later comments that are not pending (GitHub `GHPRReviewThreadCommentViewModel.isPending`, GitLab `GitLabNoteViewModel.isDraft`) plus every `Expander.collapsedCount` (R5). The plugins collapse only the middle of a long thread and keep the latest comments shown, so a collapsed comment is counted as published.

The first line: GitHub's HTML blocks are joined, block-level tags (`<p>`, `<br>`, `<li>`, `<pre>`) become line breaks, other tags are dropped and entities decoded; GitLab's Markdown is used as it is. The first non-blank line is trimmed and cut to 80 characters with `…` (R9). Thread details never call a method that writes: no `changeResolvedState`, no reply, no `startWritingReply` (R21).

### 4. Counting (R3, R6 to R8, R12)

`CommentMarks.count` (outline/28 details §1) gets the threads instead of the lines when details are on: each thread goes to the innermost change row whose range on its editor's side contains its line, with the same rules for containers and for lines outside every row. A marked row then has its threads, its thread count and its unresolved count; the commented lines stay as in outline/28, for "Show Review Threads" and for R14. A row whose lines have only hidden resolved threads still gets a mark (R4): the line comes from the inlay, not from `linesWithComments`, which leaves hidden threads out.

The renderer draws `K/N` with `K` in `JBUI.CurrentTheme.Link.Foreground.ENABLED`, the accent colour links use, and `/N` in the grey style, or `K` alone when every thread is unresolved (R6), and `N` in the grey style when none is (R7). The accessible name and the first tooltip line follow R8, with `all resolved` when K = 0 and N > 1. The status line reads `Comments on N lines, K unresolved, M outside the outline`, each optional part left out when its number is 0; K counts every unresolved thread `ReviewThreadsAdapter` gives for the file, the ones `CommentMarks.count` puts outside every row included (R12).

### 5. Tooltip (R9, R10)

The tooltip over the mark is HTML built with `HtmlBuilder`, every text escaped: the R8 line, then one line per thread, unresolved first and then by line, `author: first line`, with ` · resolved` and ` · +N replies` in grey when they apply; at most 5, then `+N more` (R10). A thread without text shows `author` only. The tooltip is built when it is shown, from the threads kept in the panel, so moving the pointer reads nothing from the plugins.

### 6. Following the plugin (R11, R23)

`OutlineController.pollComments()` (outline/28 details §2) also reads `ReviewThreadsAdapter.threads` of each editor on each 500 ms tick, while the outline is shown and both settings are on, and redraws only when the list differs from the last one. `ReviewThreadInfo` is a data class, so a resolved thread, a new reply or an edited first line makes the list differ (R11). Each tick reads one `StateFlow` value per inlay and per thread, a few hundred reads for a large pull request, on the EDT, where the plugins update them.

### 7. Navigation (R13, R14, R19, R20)

Two `DumbAwareAction`s with `ActionUpdateThread.EDT` in `CommentMarkActions.kt`, ids `SmartDiff.NextUnresolvedComment` and `SmartDiff.PreviousUnresolvedComment`, in the `SmartDiff.ReviewComments` group after "Show Review Threads", without shortcuts. They call `OutlineController.goToCommentedChange` with a predicate on the unresolved count instead of the mark, so the order, the skipped rows and the stop at the ends are those of outline/28 R9 and R10, and they scroll to the row's first line with an unresolved thread (R14). They are shown only while the outline has thread details (R19).

### 8. Show Only Unresolved Comments (R15 to R18)

A flag kept per diff window, `onlyUnresolvedComments`, as "Fold Minor Declarations in Code" is (outline/25), so it stays on for the next files shown in the same window; it is off in every new window and never written to `SmartDiffSettings`, so the shared filter and the Changes tree do not see it (R17). The toggle is in the change type filter menu after "Show Only Review Later", visible only while the outline has thread details (R15). While it is on, `OutlineModel.isHidden` treats a change node whose row has no unresolved thread as hidden, with the container rules of a hidden type and counted in `N hidden`, as Show Only Review Later does ([outline/26 details](26-review-buttons-details.md)) (R16). The set of rows with unresolved threads is passed to the model, so a change of it rebuilds the tree from the kept result without comparing again. With no row left, the empty outline says "No unresolved comments" instead of "All changes are hidden by the filter" (R18). Show Only Review Later and Show Only Unresolved Comments are two separate hiding rules, so with both on a node is shown only when it passes both, and the empty message is still "No unresolved comments", which takes precedence over every other empty message while the flag is on and hides something (R25). When thread details go away, as when the plugin reloads the request or a guard turns off, the flag stays but hides nothing until they come back.

### 9. Setting (R1, R2, R23)

`SettingsState.reviewThreadDetails = true`, the checkbox "Show review thread details in the outline" in the "Interface" group right after "Show review comments in the outline", indented under it and enabled only while it is on, so "Mark refactoring-only commits in the Git log" moves below it (R1, R2, settings/01 R45, R46). A settings change calls `pollComments()`, which drops the threads when it is off and reads them when it is on (R23).

## Tests

| Requirement | Check |
| --- | --- |
| R1, R2 | `SmartDiffSettingsTest` `test outline 29 R1 review thread details are on by default`; `SmartDiffConfigurableTest` `test outline 29 R1 R2 the checkbox follows the comment marks checkbox` |
| R3, R4, R6 to R8, R12 | `CommentMarksTest` (pure): threads in a method and a nested method, resolved and unresolved on one row, a row with several threads all resolved, a row with only hidden resolved threads, unresolved threads outside every row; the mark's parts, the accessible name and the status line with its parts in order |
| R5 | `GitHubReviewThreadsTest`, with a pending reply left out of the reply count, and `GitLabReviewThreadsTest` on the IDE's bundled plugins: fake thread view models put in the plugins' real inlay classes through the Java accessors, with a draft, a new comment and a GitLab draft note left out |
| R9, R10 | `ReviewThreadPreviewTest` (pure): HTML and Markdown first lines, a long line cut at 80 characters, escaping, order, `+N replies`, `+N more`, a thread without text |
| R11, R23 | `CommentMarksEditorTest` `test outline 29 R11 R23 marks follow resolving and replying without comparing again`, with a fake `CodeReviewEditorModel` whose inlays change; each `pollComments()` stands for one tick |
| R13, R14, R19, R20 | `CommentMarksEditorTest` `test outline 29 R13 R14 R20 next and previous unresolved skip resolved rows`, from the outline and either editor; `test outline 29 R19 the actions are registered without shortcuts and hidden without details` |
| R15 to R18, R25 | `CommentMarksEditorTest` `test outline 29 R15 to R18 show only unresolved comments`: the menu entry, the hidden rows and their containers, `N hidden`, the empty message, a new window starting off, the shared filter unchanged; `test outline 29 R25 with show only review later both rules apply` |
| R21 | `ArchitectureTest`: only the sources and their Java accessors use the plugins' classes, and no method of theirs that writes is called |
| R22, R24 | `CommentMarksEditorTest` `test outline 29 R22 a turned off guard falls back to line counts`; `OptionalDescriptorTest`, `PluginLoadingTest` |

Manual check, with the pull and merge request of [outline/27](27-comment-on-a-change-details.md#tests), each with one resolved and two unresolved threads on different methods, one of them with replies: the marks show `2` and `1/2` or `1` and the tooltips the authors and first lines; resolve a thread in the plugin and see the mark turn grey within a second; reply and see `+1 replies`; step with "Next Unresolved Comment"; turn on "Show Only Unresolved Comments" and see only the unresolved methods, then resolve the last one and see "No unresolved comments". Run it on 2025.1 and on the newest release, and check the colours in the light and dark themes.

## Open questions

1. **GitLab's content module:** on the current main branch the GitLab plugin's editor classes are in the content module `intellij.vcs.gitlab.shared`. Whether another plugin's class loader still sees them through the GitLab plugin dependency, or `smartdiff-gitlab.xml` must depend on that module, is checked once a release has the layout; until then the guard turns GitLab details off if the classes are not found.
2. **Marketplace:** whether the Marketplace's verification flags the use of the plugins' Kotlin `internal` classes, which the Plugin Verifier does not report. If it does, the options are to keep the feature for GitHub and GitLab with the warning, or to read the inlays' `vm` getter by reflection, which the verifier then cannot check.
