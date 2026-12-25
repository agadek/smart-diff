# Mark fully reviewed files as viewed

Status: implemented, 2026-12-24; R2 amended and R10, R11 added 2026-12-25

**Description:** When the last change of a file is marked reviewed, SMART Diff can also tick "Viewed" for the file in its GitHub pull request or GitLab merge request, so the reviewer keeps one list of what is done, not two.

**Use case:** A reviewer marks the last of five changes in `OrderService.java` reviewed. A notification says `All changes in OrderService.java reviewed. Also marked it Viewed on GitHub.`, and the pull request's page counts the file as viewed too.

## Requirements

- **R1** When a [reviewed mark](../../GLOSSARY.md#reviewed-mark) set in the outline or in a tree leaves no change of a file unreviewed, and a pull or merge request open in the IDE shows the file with the same text, the file is marked viewed in that request.
- **R2** A notification says which file, or how many files marked by one action, with "Undo Viewed", which takes the tick off again, and "Don't Do This", which also turns the setting of R6 off.
- **R3** Files are marked viewed only while the IDE's own "Mark as Viewed" would work: not while the request shows one of its older commits.
- **R4** While the setting is off, the first fully reviewed file of a request brings an offer instead, `Mark such files Viewed on GitHub from now on?`; "Mark Viewed" turns the setting on and marks that file, and nothing is marked before the answer.
- **R5** The offer is made at most once while a project is open, and never again after "Don't Ask Again" or after the setting was changed.
- **R6** "Mark fully reviewed files as viewed in pull requests" ([settings/01](../settings/01-settings-page.md) R63) is off by default.
- **R7** A file already viewed, or already fully reviewed when its request is opened, brings no notification and is not marked.
- **R8** It also works while the request's tool window is hidden, as long as the request stays open in it.
- **R9** Without the plugins' API for viewed files, reviewed marks are as without this feature.
- **R10** A file of the same request ticked within 60 s of the last balloon, while that balloon is up, joins it: the balloon names every file it holds, and its "Undo All Viewed" takes all their ticks off.
- **R11** The balloons have a notification group of their own, "SMART Diff Viewed Files", and their Undo names the ticks, so it is not confused with the "Undo Clear" of cleared marks ([outline/54](../outline/54-one-key-per-action.md) R16).
- **R10** Only the file's viewed state goes to the request; the marks themselves stay in the IDE.

## Out of scope

- Taking the tick off when a change is unmarked, or marking changes reviewed because a file was ticked.
- Files with no summary in the request's tree, such as binary and generated files.
- A list of the fully reviewed files in the [end-of-review panel](../outline/40-end-of-review.md).

## References

- [Details: design and tests](15-viewed-when-reviewed-details.md)
- [Review progress in the Changes tree](09-review-progress.md)
- [Summaries in the Git log and pull requests](07-review-tree-summaries.md)
- [Platform API stability](../platform/01-platform-api-stability.md)
