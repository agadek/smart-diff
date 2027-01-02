---
status: proposed
---

# Resolve and reply through each plugin's thread view models

[Reply to and resolve review threads](../specs/outline/64-reply-and-resolve-review-threads.md) lets the reviewer resolve, reopen and answer a row's [review threads](../GLOSSARY.md#review-thread) from the outline. Until now SMART Diff only read threads ([ADR 0018](0018-review-thread-details-through-each-plugins-thread-view-models.md)). On 2027-01-02 the GitHub and GitLab plugins' sources were read again on branches 251 (2025.1, the lowest supported build), 252, 253, 261, 262 and 263 and on the current main branch, for the members that write.

## Findings

- Both thread view models, `GHPRCompactReviewThreadViewModel` and `GitLabMergeRequestDiscussionViewModel`, are a `CodeReviewResolvableItemViewModel` of the collaboration tools. That public interface, with `isResolved`, `canChangeResolvedState`, `isBusy` and `changeResolvedState()`, is the same in every branch read. `changeResolvedState()` resolves an unresolved thread and reopens a resolved one, with the user's account, as the plugins' own Resolve and Unresolve buttons do.
- Starting a reply is a public member of each plugin's view model, the same in every branch: GitHub's `canCreateReplies` and `startWritingReply()`, which opens the thread's reply editor and asks for its focus, and GitLab's `replyVm: StateFlow<GitLabDiscussionReplyViewModel?>`, null when the user cannot reply, with `startWriting()`.
- Sending a reply's text is different in each plugin. GitHub's `newReplyVm` is a public `GHPRNewThreadCommentViewModel` with `text` and `submit()`. GitLab creates its reply model only after `startWriting()`, as a `Flow` up to 263 that becomes a `StateFlow` on the main branch, which changes the getter's signature; its model also carries the choice between posting and adding a draft, file uploads and text completion.
- Nothing in the collaboration tools or the platform resolves a thread or starts a reply without the plugins' view models.

## Decision

SMART Diff resolves and reopens a thread by calling `changeResolvedState()` on the thread's view model, typed as the collaboration tools' `CodeReviewResolvableItemViewModel`, and checks `canChangeResolvedState` and `isBusy` first. For a reply it does not take the text itself: it shows the thread in the editor and starts the plugin's own reply editor there, through `startWritingReply()` or `replyVm.startWriting()`, so the plugin posts, drafts and completes as it always does. The view models are reached as in ADR 0018, through each plugin's Java inlay accessor. Both writes run under a new guard for each plugin, so a changed member turns off only the buttons and keeps the thread details.

## Considered options

- **Resolve through the shared interface, reply in the plugin's editor (chosen):** one public interface for both plugins' resolve, the plugins' own reply editor with every option it has, and no member whose signature changed.
- **A reply field in SMART Diff's popup (rejected for now):** the drawing of the idea, shown to the maintainer on 2027-01-01, put the reply text in SMART Diff's popup. GitHub could take it through `newReplyVm`, but GitLab's reply model exists only while its inline editor is open and changes type on the main branch, and SMART Diff would have to rebuild GitLab's draft choice, uploads and completion. It can come back once both plugins offer a stable way to send text.
- **The GitHub and GitLab web APIs (rejected):** as in ADR 0017, against product rule P1.

## Consequences

- SMART Diff now writes through the plugins, but only what the user asks for by a button, and always with the plugins' own code and the user's own account. Product rule P1 is unchanged: SMART Diff sends and stores nothing itself.
- [outline/29](../specs/outline/29-review-thread-details.md) R21 now covers the thread details only; the writes are outline/64's.
- [PLATFORM-API.md](../PLATFORM-API.md) names the writing members and their guards in the plugins' package rows. `CodeReviewResolvableItemViewModel` is public and carries no API status, so it needs no row of its own; an inlay's `isVisible` is in the existing `CodeReviewInlayModel` row, and the experimental `Hideable`, which tells a thread hidden with its gutter icon from one the plugin's view options hide, gets a row. The tests call the members on fake view models inside the plugins' real inlay classes, and the manual check resolves, reopens and answers a thread on the oldest and the newest release.
