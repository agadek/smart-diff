---
status: accepted
---

# Review comments go through the collaboration tools' editor model

[Comment on a change](../specs/outline/27-comment-on-a-change.md) and [comment marks in the outline](../specs/outline/28-comment-marks.md) need to open the GitHub or GitLab plugin's comment editor on chosen lines and to know which lines have review threads. On 2026-12-14 the sources of the platform's collaboration tools and of the bundled GitHub and GitLab plugins were read on branch 251 (2025.1, the lowest supported build) and on the current main branch.

## Findings

- Neither plugin has an extension point, a listener or a public service for review threads. Their threads, comments, resolved state and accounts are in internal Kotlin view models (`GHPRDiffReviewViewModel`, `GHPRReviewThreadDiffViewModel`, the GitLab `…DiscussionViewModel`s), which change shape between releases.
- Both plugins show threads in a diff through a `DiffExtension` that calls the collaboration tools' `DiffViewerBase.showCodeReview`. That function puts a `CodeReviewEditorGutterControlsModel` on each editor under `CodeReviewCommentableEditorModel.KEY`. The model can say whether a line or line range accepts a new comment, open the plugin's new-comment editor there, list the lines with shown threads and show or hide a line's threads. The platform's own "Add Comment" action (`Code.Review.Editor.New.Comment`) uses only this model, for both plugins. The interfaces and the key are the same in 2025.1 and now, marked experimental.
- `showCodeReview` handles `TwosideTextDiffViewer`, so the plugins attach to the SMART Diff viewer, a `SimpleDiffViewer`, as to the native side-by-side viewer.
- The navigation model behind "Next Comment" (`CodeReviewNavigableEditorViewModel`) and its actions are internal and are not in 2025.1.

## Decision

SMART Diff reads and drives review comments only through the collaboration tools' editor model: `CodeReviewCommentableEditorModel` with its `WithMultilineComments` variant, and `CodeReviewEditorGutterControlsModel` with its `ControlsState`, read from the editor's user data. It uses no class of the GitHub or GitLab plugins and none of their internal view models. Posting, replying, resolving, accounts and the comment text stay in the plugins' own UI.

All uses are in one adapter, `ReviewCommentsAdapter`, listed in [PLATFORM-API.md](../PLATFORM-API.md) and guarded by `GuardedFeature.REVIEW_COMMENTS`, so a change to these experimental classes turns off only the comment features ([platform/01](../specs/platform/01-platform-api-stability.md)).

## Considered options

- **The collaboration tools' editor model (chosen):** one adapter for both plugins, experimental but stable since 2025.1, and already what the platform's own action relies on. It gives lines, not threads: no resolved state, no comment count and no text.
- **Each plugin's internal view models (rejected for now):** would give resolved state, authors, text and replying from SMART Diff's own popup (roadmap step 3), but needs two adapters on internal Kotlin classes that change every release, each with its own verifier rows and guard. It is the way to step 3 if that step is taken.
- **The GitHub and GitLab web APIs directly (rejected):** SMART Diff would need its own accounts and tokens and would send data off the computer itself, against product rule P1.
- **Invoking the plugins' actions by id (rejected):** "Add Comment" acts on the caret or the selection only and cannot be told a range without moving them; the comment navigation actions are missing in 2025.1.

## Consequences

- Comment marks show where threads are, not whether they are resolved; a thread the plugin hides is not counted. Resolved state and previews wait for step 3.
- The model appears on the editor only after the plugin has loaded the request, and the platform has no listener for an editor's user data, so the outline checks for it on a short timer while it is shown ([outline/28 details §2](../specs/outline/28-comment-marks-details.md#2-following-the-plugins-model-r7-r17)).
- Product rule P1 is unchanged: SMART Diff sends and stores nothing, and the plugin posts what the user submits with the user's own account.
