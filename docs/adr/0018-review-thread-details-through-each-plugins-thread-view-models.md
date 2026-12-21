---
status: accepted
---

# Review thread details go through each plugin's thread view models

[Review thread details in the outline](../specs/outline/29-review-thread-details.md) needs, for each review thread on an editor, its line, whether it is resolved, its author, its first comment's text and its number of replies. [ADR 0017](0017-review-comments-through-the-collaboration-tools-editor-model.md) found that the collaboration tools' editor model gives lines only, and named each plugin's internal view models as the way to this step. On 2026-12-21 the GitHub and GitLab plugins' sources were read on branches 251 (2025.1, the lowest supported build), 252, 253, 261, 262 and 263 and on the current main branch.

## Findings

- The editor model both plugins put under `CodeReviewCommentableEditorModel.KEY` is a `CodeReviewEditorModel`, whose public `inlays` flow holds one inlay model per thread, shown or hidden, plus drafts and new-comment editors. The inlay models give a line and a visibility through public collaboration tools interfaces, but not the thread.
- The thread is the `vm` property of a Kotlin `internal` inlay class: `GHPREditorMappedComponentModel.Thread` and `GitLabMergeRequestEditorMappedComponentModel.Discussion`. Their shape is the same in every branch read.
- The view models behind `vm` are public interfaces: `GHPRCompactReviewThreadViewModel` and `GitLabMergeRequestDiscussionViewModel`, both `CodeReviewResolvableItemViewModel`s of the collaboration tools, with their comments, authors and text. GitHub's plain comment body is public up to 261 and private from 262; its HTML blocks are public in every branch.
- Nothing in the collaboration tools or the platform lists threads with their resolved state.

## Decision

SMART Diff reads thread details from the editor model's inlays and reaches each thread's view model through the plugin's inlay class. One source per plugin, loaded only with that plugin, names the plugin's classes: a Java accessor for the Kotlin `internal` inlay class, which Java can name, and Kotlin code for the public view model interfaces. Each source runs under its own `ApiGuard` feature, and reading the text under another, so a changed class turns off only what it carries, and the outline falls back to the line counts of [outline/28](../specs/outline/28-comment-marks.md). SMART Diff only reads: it never resolves, replies or posts through these classes.

## Considered options

- **The inlays' thread view models (chosen):** the plugins' own live data, the same that their inline threads show, updated when a thread is resolved or answered; two sources on internal classes, each with its verifier rows and guard.
- **The diff context's review view models (rejected):** `GHPRDiffViewModel` and the GitLab diff view models are reachable from the diff context, but their shape changed between 2025.1 and 2026.2 in both plugins, and they would still have to be mapped from the plugins' locations to editor lines, which the inlays already are.
- **Reflection on the inlays' `getVm` (rejected for now):** names no internal class, but the Plugin Verifier cannot check it, so a change would show only at run time. It stays the fallback if the Marketplace refuses the use of the `internal` classes.
- **The GitHub and GitLab web APIs (rejected):** as in ADR 0017, against product rule P1.

## Consequences

- The Plugin Verifier (1.411, 2026-12-21) does not report the accessors' use of the Kotlin `internal` inlay classes, since it treats only `@ApiStatus.Internal` declarations as internal API. [PLATFORM-API.md](../PLATFORM-API.md) names them in the plugins' package rows, and each release's verifier report is still read for those packages.
- Each IDE release can change these classes. The guards keep the plugin loading and fall back to outline/28; the tests run against the bundled plugins of the build target, and the manual check runs on the oldest and the newest release.
- Product rule P1 is unchanged: the comment text is shown from the plugins' memory and never stored or sent.
