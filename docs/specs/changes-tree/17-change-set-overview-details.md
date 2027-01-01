# Overview of a change set by kind: details

Status: implemented, 2027-01-01

Feature: [Overview of a change set by kind](17-change-set-overview.md)

## Design

### Where it lives

The overview is a tool window, `SMART Diff Overview`, declared in smartdiff-vcs.xml with `canCloseContents="false"`, anchored on the right, with the platform's `AllIcons.Toolwindows.ToolWindowHierarchy` icon, which has light and dark variants, and unavailable (`ToolWindowFactory.shouldBeAvailable` returns false) until "Show Overview" first runs in the project, which makes it available and shows it (R1). A tool window stays visible while diffs open in editor tabs or diff windows, it is a stable platform API, and it works the same for every tree. It is on the right because the Git tool window, which holds the Git log, is at the bottom by default: a bottom tool window would hide it, and a hidden tree loses its summaries. The other options were weaker:

- A popup from the tree closes when the reviewer opens a diff, so they would reopen it after every row.
- A tab of the pull request tool window needs internal classes of the GitHub and GitLab plugins, and does not exist in the Git log or Local Changes.
- An editor tab competes with the diff tabs it opens.

Because it is declared in smartdiff-vcs.xml, a descriptor of the plugin, the platform removes it when the plugin is unloaded.

### The data (R2, R11, R12, R17, R19, R20)

The overview reads the tree's `ChangeSet` from `ChangeSets.of(owner)`, where the owner is the review tree, or `changesScope` for the Changes tree. `ChangeSetFile` gains what it needs and the tree already has: the file's `FileSummary` (after `CrossFileMoveService.annotate`, so cross-file notes are on its rows), its name, and its `Change`. Nothing is compared (R17).

`OverviewModel.build(set, marksOf)` is a pure function, tested without the IDE:

1. Walk each file's `FileSummary.items` depth first. Flatten the `FORMATTING_GROUP`, `UNCERTAIN_GROUP` and `UNANALYZED_GROUP` rows into their children. Keep each `CHANGE` and `FILE_REGION` row whose `tags` are not empty, and each `UNANALYZED_RANGE` row; skip container-only rows (`OutlineItem.isContainerOnly`) but walk their children (R11). `CODE_MOVE` rows are skipped: the declaration they sit under is a row of its own with its `changed` label, and its diff shows the moved code (R11). Relationship, section, evidence, usage and candidate rows are not changes and are skipped.
2. Map each row's tags to summary labels as `OutlineModel.summaryParts` does: `added` with `extractedFrom` is `extracted`, `removed` with `inlinedInto` is `inlined`. An `UNANALYZED_RANGE` row has no tags; it takes the label `unanalyzed`, as the summary line counts it.
3. An imports row (`OutlineModel.isImportsRow`) and every row of a Markdown file (`MarkdownFiles.isMarkdown` on the file's name) go to `Docs and imports` (R18). Any other row's group is the earliest group any of its labels belongs to (R9): the labels of `Behaviour change` in the glossary, then `extracted`, `inlined`, `moved`, `renamed`, `usages renamed`, then `formatting-only`, `comment-only`, `rewrite-only`. A removed row with a cross-file move link of kind `MOVE` is dropped (R10). An added row with one goes to `Moves and renames` when `CrossFileLink.edits` is 0, and to `Behaviour changes` when it is above 0 or was not counted (null), so a move with edits is a behaviour change as R9 says; it is one row either way. Cross-file extractions keep their labels: the target is `extracted`, the source stays `changed`.
4. The row's name is built from the `Subject.Declaration` of the row's node and of the containing `CHANGE` rows' nodes, joined with `.`: each is `OutlineModel.name(subject)` (receiver and name), without `kindName` or signature. The outermost container is left out when its name equals the file's name without its extension, looking through the Formatting-only, Uncertain and Unanalyzed groups that wrap top-level rows; it is kept when it is the row's own declaration, so a changed `class OrderService` in `OrderService.java` reads `OrderService`. In `SmartDiffSettings.kt` `class SmartDiffSettings`, `class SettingsState` and `fun treeSignature()` give `SettingsState.treeSignature` (R20). A Markdown file keeps every heading: the summary lists only headings with changes, so it cannot tell a file's only top-level heading from one of several, and dropping `Install` from `Install.Linux` in a file that also has `Usage` would lose where the change is. Each part is `OutlineModel.name` of the declaration with a leading `test ` taken off its name. A renamed or rename candidate row shows its old name, `total → sum`; a row whose kind changed shows no kind, as any row, and its `kind changed` note says so. A `FILE_REGION` or `UNANALYZED_RANGE` row keeps its outline title, such as `Imports`, and a `Subject.Region` its description. Rows keep file order, then walk order (R12).
5. Within each group the rows are gathered by file, in file order, into an `OverviewFile` entry that holds its rows and its counts: the rows' labels counted and ordered as the tree's file row counts them (`SummaryOrder.rank` and `SummaryOrder.countText`, with `TreeSummaryText`'s `sections` wording for a Markdown file), and an imports row (`OutlineModel.isImportsRow`: a file region row whose change is import-only) adds `imports`, with no number, after the counts (R19). A group's count is its rows and its files (R2). When two files of a group share a name, each gets the fewest of its last folders that no other file of that name has (R19).
6. Files with no index, a reason or `generated` go to `Not summarized` with their summary text as the reason; pending files read `computing…` (R8). When no file has a summary, the model has only that group and no empty text; when files have summaries but no rows, it has the empty text `No structural changes` and the `Not summarized` group, if any (R13).

Reviewed rows use `ReviewIndex.reviewed(marksOf(file))` against the row's `node`; a row is drawn reviewed when `OutlineItem.reviewed` would be, and a file entry when it has rows whose node is in `ReviewIndex.markable` and all of those are (R6). The first line is `ChangeSets.totals(set).treeText` with its tooltip (R6).

### The view (R4, R5, R13, R14, R16, R19, R20)

`OverviewPanel` is a `Tree` of three levels: groups, file rows, change rows. A `ColoredTreeCellRenderer` draws a group as its title with a grey count; a file row as its name, its folder in grey when needed, and, after a gap, its counts in grey (R19); a change row through the same `appendItem` the tree's `DeclarationNode` uses, with the short name as its title (R20). `Behaviour changes`, `Moves and renames` and `Not summarized` start expanded, the other groups and every file row collapsed; expanded groups and files are kept by group title and file path (R4, R7). `TreeSpeedSearch` searches file and change rows, and a match inside a collapsed file expands it (R16). `No structural changes` is a grey first row, above `Not summarized`, so both can show (R13). The tool window's single content has the set's kind with a capital as its display name, the tab text beside the tool window's name, such as `Pull request` (R14).

Enter and double-click call the owner's opener with the file and the row's `OutlinePath`, or on a file row with the path of its first row in that group (R5), resolving the row against the set the shown rows were built from, so a newer set still being built cannot open another file; "Show Overview" from another tree clears the shown rows until that tree's set is built. The Changes tree opens through `ChangesDiff.show` with the set's changes and the declaration context, like `DeclarationNodeAction`; a review tree finds the file's current row with `ReviewTreeSummaries.fileNodeOf`, summarized or plain (a summarized file stays a plain row when Show summary is off and the change type filter hides all its rows), and calls `ReviewTreeAdapter.open` with the row and its change under `ApiGuard` with `GuardedFeature.REVIEW_TREE_HOOK`, like its `DeclarationOpener`. No new guarded API is needed.

### Following the tree (R7, R14, R15)

`OverviewService`, a project service, holds the owner it shows, weakly as `ChangeSets` does, and the `ChangeSet` it last built from. `ChangeSets.Listener` gains the owner: `recorded(owner)` after `record`, and a new `forgotten(owner, reason)` after `forget`, whose `reason` is `CLOSED` or `SUMMARIES_OFF`. The service subscribes to `ChangeSets.RECORDED` with a connection disposed with the service and ignores events whose owner is not its own, by identity. For its owner, when `ChangeSets.of(owner)` is not the set last built, it builds the model on a pooled thread (`AppExecutorUtil` with a `MergingUpdateQueue` of 300 ms, so a burst of summaries builds once) and swaps it in on the EDT, restoring expanded groups and the selected row by file path and `OutlinePath` (R7). The EDT step drops a build whose set is no longer `ChangeSets.of(owner)`, because it was replaced or forgotten meanwhile, so stale rows never cover a newer overview or the R15 text. Each tree rebuild records a new set, so a build whose rows, progress and kind are the same as the shown ones does not redraw the view. `OverviewModel.build` reads only the recorded summaries and marks, no PSI or document, so it needs no read action. Marks already rebuild every tree, which records its set again, so no separate marks listener is needed. "Show Overview" from another tree sets a new owner (R14).

`ChangeSets.forget` is called in two places: `ReviewTreeSummaries.dispose` and `ReviewTreeWatcher.forget` when a review tree closes (reason `CLOSED`), and `ChangesSummaryModifier` and `ReviewTreeSummaries.applyTo` when both summary settings are off (reason `SUMMARIES_OFF`). The service clears its rows and shows `The list of changes was closed` or `Structural summaries are off` as the tree's empty text (R15). In both cases it keeps the owner, so turning summaries on again records the set and the rows come back. The platform removes a tree whose tool window is hidden, which closes it as far as the overview can tell; once the tree is shown again it records its set and the rows come back (R7).

### The action (R1)

`ShowOverviewAction` is in `SmartDiff.ChangesTree.Submenu` after Next Unreviewed File, updated on the EDT. It is visible where Next Unreviewed File is, and enabled while the tree has a recorded set of its own: a review tree with summaries is its own owner, a Local Changes or Commit tree (`ChangesListView`) uses the Changes tree's summary scope, and any other tree, such as a review tree whose summaries are off, has none.

### Limits and failures

- A set is cut at 500 files, as the trees are; the overview names no more files than the set holds.
- A file whose summary is being computed stays in `Not summarized` until the tree records it again.
- An opener that fails, or a tree API that is missing, does nothing, as the tree's own row does.

## Tests

| Requirement | Check |
| --- | --- |
| R2, R9, R10, R11, R12 | `OverviewModelTest`: a fixture set of three files with each group, `N in F files` on each, a moved and changed row, a cross-file move with 0 edits, with 2 edits and with uncounted edits, an extraction, a container-only class, an unanalyzed range, a code move row and a hidden change type |
| R19 | `OverviewModelTest`: a file's counts in each group in the tree's order (`2 changed · 1 added`), a Markdown file's `sections` wording, an imports row shown as `imports` with no number after the counts, the folders of two files of the same name, also when one folder is inside the other |
| R4, R13 | `OverviewServiceTest`: groups and file rows expanded and collapsed; `OverviewModelTest`: a set with no changes, one with only pending files and one with only binary files |
| R20 | `OverviewModelTest`: a name without the file's top-level declaration, also under the Uncertain group, the top-level declaration kept when it is the row itself, a Markdown section with its top-level heading, a name without parameters and without `test `, a renamed row's name and a region row's title |
| R6 | `OverviewModelTest`: the first line, a reviewed row, a reviewed file, and a reviewed file with an unanalyzed range |
| R18 | `OverviewModelTest`: an imports row and a Markdown file's changed section are in `Docs and imports` |
| R5 | `OverviewServiceTest`: Enter on a change row calls the opener with the file and the path, and on a file row with its first row's path; a row opens the file it was built from while a newer set is pending, and nothing after another tree was chosen; a file shown as a plain row opens |
| R7, R14, R15 | `OverviewServiceTest`: a recorded set updates the rows and keeps selection, an event for another owner changes nothing, another owner replaces them, a closed owner shows the closed text, a build that ends after the close leaves it, the rows come back when the tree is shown again, summaries turned off show the off text and come back when turned on, the selection and an expanded file stay when another file has the same name, and a set with the same rows is not drawn again |
| R8 | `OverviewModelTest`: generated, binary and pending files; `OverviewServiceTest`: `Not summarized` starts expanded |
| R16 | `OverviewServiceTest`: speed search is installed and finds a change inside a collapsed file |
| R17 | `OverviewServiceTest`: no summary is asked for |
| R1 | `ReviewProgressTest`: the submenu's actions; `OverviewServiceTest`: a tree without a set of its own has no owner, the tool window is anchored on the right; manual check in the Changes tree, the Git log and a pull request |
