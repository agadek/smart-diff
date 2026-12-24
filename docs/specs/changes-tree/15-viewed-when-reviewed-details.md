# Mark fully reviewed files as viewed: details

Status: implemented, 2026-12-24

Feature: [Mark fully reviewed files as viewed](15-viewed-when-reviewed.md)

## What "Viewed" is

| | Where the state is kept | What a tick does |
| --- | --- | --- |
| GitHub | On GitHub, per user | Sends the file's path to GitHub, as the box on the pull request's page does |
| GitLab | In the IDE, by the GitLab plugin | Changes the merge request's tree in the IDE; nothing is sent to GitLab |

The notification says `on GitHub` or `in the merge request` for that reason. Because a tick on GitHub leaves the IDE, the setting is off until the user turns it on (R4, R6).

## Reaching the state

- Both plugins give the request's `CodeReviewChangeListViewModel` under its `DATA_KEY` from a component around the tree, but only while the tree is showing. `CodeReviewViewedFiles.of` reads it after each rebuild of the tree, and `ViewedFilesSync` keeps the last one while the tree is hidden (R8).
- `WithDetails.detailsByChange` says whether a file is viewed. It is empty until loaded, and then the file is marked, which changes nothing if it was viewed.
- `setViewedState` is on `GHPRChangeListViewModel` and `GitLabMergeRequestChangeListViewModel` in 2025.1, and on the experimental `CodeReviewChangeListViewModel.WithViewedState` in 2026.3. One build cannot link to both, so it is found by name on the model's public interfaces and called by reflection.
- In 2026.3 the model of a single commit does not have the method. In 2025.1 it always does, and `isOnLatest` says whether to use it, as the plugins' own actions check (R3). There it is also true for the latest commit alone, so finishing a file in that commit marks it viewed.
- The plugins call the method on the EDT, and so does SMART Diff. GitHub's sends the request in the background.
- The view model's package is experimental, so only `CodeReviewViewedFiles` uses it, and [PLATFORM-API.md](../../PLATFORM-API.md) lists it. Calls run in `ApiGuard` with the feature `VIEWED_FILES` (R9).

## When a file is done

`ViewedFilesSync` is a project service. After each rebuild it keeps, for every summarized file of the request's tree, the [ReviewIndex](09-review-progress-details.md) that matches marks, and whether all its changes were reviewed. It listens to `ReviewedMarks.CHANGED`; a file that turns fully reviewed waits until the action that marked it ends, so marking a folder gives one call and one notification. A file fully reviewed when the tree is built starts as done (R7). The tree is a weak key, so closing the request's tab drops its files.

With both "Show structural summary in the Changes tree" and "Show declarations in the Git log and pull requests" off, the request's tree has no summaries and nothing is marked.

## Tests

| Requirement | Check |
| --- | --- |
| R1 to R5, R7, R8 | `ViewedFilesTest` with a request's tree and recorded ticks |
| R1, R3, R9 | `ViewedFilesTest`: the view model from the tree's data context, and models with the 2025.1 and the 2026.3 methods |
| R6 | `SmartDiffConfigurableTest`, `SettingHelpTest` |
| R9 | `ArchitectureTest`, which allows the view model only in `CodeReviewViewedFiles`, and Plugin Verifier on 2025.1 and 2026.3 |
| R1, R2, R8 | Manual check with a GitHub account: finish a file in the outline with the tool window open and hidden, and see the tick on the pull request's page; "Undo" takes it off |
