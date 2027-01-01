# Overview of a change set by kind: details

Status: accepted, 2027-01-01

Feature: [Overview of a change set by kind](17-change-set-overview.md)

## Design

### Where it lives

The overview is a tool window, `SMART Diff Overview`, declared in smartdiff-vcs.xml with `canCloseContents="false"`, anchored at the bottom, and unavailable (`ToolWindowFactory.shouldBeAvailable` returns false) until "Show Overview" first runs in the project, which makes it available and shows it (R1). A tool window stays visible while diffs open in editor tabs or diff windows, it is a stable platform API, and it works the same for every tree. The other options were weaker:

- A popup from the tree closes when the reviewer opens a diff, so they would reopen it after every row.
- A tab of the pull request tool window needs internal classes of the GitHub and GitLab plugins, and does not exist in the Git log or Local Changes.
- An editor tab competes with the diff tabs it opens.

Because it is declared in plugin.xml, the platform removes it when the plugin is unloaded.

### The data (R2, R3, R11, R12, R17)

The overview reads the tree's `ChangeSet` from `ChangeSets.of(owner)`, where the owner is the review tree, or `changesScope` for the Changes tree. `ChangeSetFile` gains what it needs and the tree already has: the file's `FileSummary` (after `CrossFileMoveService.annotate`, so cross-file notes are on its rows), its name, and its `Change`. Nothing is compared (R17).

`OverviewModel.build(set, marksOf)` is a pure function, tested without the IDE:

1. Walk each file's `FileSummary.items` depth first. Flatten the `FORMATTING_GROUP`, `UNCERTAIN_GROUP` and `UNANALYZED_GROUP` rows into their children. Keep each `CHANGE` row whose `tags` are not empty and each `UNANALYZED_RANGE` row; skip container-only rows (`OutlineItem.isContainerOnly`) but walk their children (R11). Relationship and code move rows are not declarations and are skipped.
2. Map each row's tags to summary labels as `OutlineModel.summaryParts` does: `added` with `extractedFrom` is `extracted`, `removed` with `inlinedInto` is `inlined`.
3. Its group is the earliest group any of its labels belongs to (R9): the labels of `Behaviour change` in the glossary, then `extracted`, `inlined`, `moved`, `renamed`, `usages renamed`, then `formatting-only`, `comment-only`, `rewrite-only`. A removed row with a cross-file move link of kind `MOVE` is dropped, and an added row with one goes to `Moves and renames` (R10). Cross-file extractions keep their labels: the target is `extracted`, the source stays `changed`.
4. The row's name joins the titles of the containing `CHANGE` rows and its own with `.` (R3). Rows keep file order, then walk order (R12).
5. Files with no index, a reason or `generated` go to `Not summarized` with their summary text as the reason; pending files read `computing…` (R8).

Reviewed rows use `ReviewIndex.reviewed(marksOf(file))` against the row's `node`; a row is drawn reviewed when `OutlineItem.reviewed` would be (R6). The first line is `ChangeSets.totals(set).treeText` with its tooltip (R6).

### The view (R4, R5, R13, R14, R16)

`OverviewPanel` is a `Tree` with a `ColoredTreeCellRenderer` that draws a row through the same `appendItem` the tree's `DeclarationNode` uses, then the file name in grey. Groups are plain rows with a grey count; `Other minor changes` starts collapsed (R4). `TreeSpeedSearch` searches the row names (R16). An empty set shows `No structural changes` as the tree's empty text (R13). The content's display name is the set's kind with a capital, such as `Pull request` (R14).

Enter and double-click call the owner's opener with the file and the row's `OutlinePath` (R5): the Changes tree opens through `ChangesDiff.show` with the set's changes and the declaration context, like `DeclarationNodeAction`; a review tree finds its current `ReviewSummaryNode` for the file's change and calls `ReviewTreeAdapter.open` under `ApiGuard` with `GuardedFeature.REVIEW_TREE_HOOK`, like its `DeclarationOpener`. No new guarded API is needed.

### Following the tree (R7, R14, R15)

`OverviewService`, a project service, holds the owner it shows and subscribes to `ChangeSets.RECORDED` with a connection disposed with the service. On each event for its owner it rebuilds the model on a pooled thread with `ReadAction.nonBlocking`, coalesced, and swaps it in on the EDT, restoring expanded groups and the selected row by file and `OutlinePath` (R7). Marks already rebuild every tree, which records its set again, so no separate marks listener is needed. "Show Overview" from another tree sets a new owner (R14). When the owner's tree is disposed, the review tree's `forget` tells the service, which clears the rows and shows `The list of changes was closed` (R15). The service keeps the owner weakly, as `ChangeSets` does.

### The action (R1)

`ShowOverviewAction` is in `SmartDiff.ChangesTree.Submenu` after Next Unreviewed File, updated on the EDT. It is visible where Next Unreviewed File is, and enabled while the tree has a recorded set.

### Limits and failures

- A set is cut at 500 files, as the trees are; the overview names no more files than the set holds.
- A file whose summary is being computed stays in `Not summarized` until the tree records it again.
- An opener that fails, or a tree API that is missing, does nothing, as the tree's own row does.

## Tests

| Requirement | Check |
| --- | --- |
| R2, R3, R9, R10, R11, R12 | `OverviewModelTest`: a fixture set of three files with each group, a moved and changed row, a cross-file move, an extraction, a container-only class and a hidden change type |
| R4, R13 | `OverviewPanelTest`: groups expanded and collapsed, `N in F files`, the empty text |
| R5 | `OverviewPanelTest`: Enter on a row calls the opener with the file and the path |
| R6 | `OverviewModelTest`: the first line and a reviewed row |
| R7, R14, R15 | `OverviewServiceTest`: a recorded set updates the rows and keeps selection, another owner replaces them, a forgotten owner shows the closed text |
| R8 | `OverviewModelTest`: generated, binary and pending files |
| R16 | `OverviewPanelTest`: speed search is installed |
| R17 | `OverviewServiceTest`: no summary is asked for |
| R1 | `ReviewProgressTest`: the submenu's actions; manual check in the Changes tree, the Git log and a pull request |
