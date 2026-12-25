# Review progress in the Changes tree: details

Status: implemented, 2026-11-30; R1, R4 and R5 amended with the check mark and `N/M reviewed`, implemented 2026-12-22; R1 and R2 amended with the progress ring, R21 to R23 added, implemented 2026-12-24

Feature: [Review progress in the Changes tree](09-review-progress.md)

## Design

### What a summary keeps (R1, R7, R13)

A mark is matched by the node's declaration path and the SHA-256 fingerprint of its text on both sides ([outline/12 details](../outline/12-reviewed-marks-details.md#identity-and-fingerprint-r8-r9-r10)). A tree summary is cached for up to 500 files (changes-tree/01 R7), so it must not keep both file texts.

- When `ChangesSummaryService.summarize` builds a summary of an analyzed result, it also computes a `ReviewIndex`: the markable nodes of the result (`ReviewedMarks.markable`), with each node's path (`ReviewedMarks.paths`) and fingerprint (`ReviewedMarks.fingerprint` on the compared request). The texts are then let go, as today.
- `FileSummary` keeps the index and the file key. The rows already hold their `ChangeNode`s through `OutlineItem.node`, so the index adds two strings per markable node.
- **File key.** `ReviewedMarks.keyOf` of the existing side's path (the new side, or the old side of a deleted file) and the project's base path. A pull request or Git log file has the path of the file in the working tree of its repository, so its key is the same as the file's key in Local Changes and in its diff's outline; a mark is still shown only where the text matches (R13).
- **No file key (R19).** A file outside the project gets the key `local:<path>` within its tree's summary scope. Marks under that key live in the scope and go with it when the tree is disposed. The Changes tree's scope lives as long as the project.

The index adds two short strings per markable node. Measured on 2026-11-30 with 500 Java files of 20 changed methods each, the indexes of a full tree take about 2.3 MB, 4.7 KB per file, on top of the rows the summary already keeps.

### Reading marks (R1 to R5, R13, R14)

The tree compares a file as its summary does: whitespace as insignificant, and without code moves (relationships/08 out of scope). The outline uses the language's whitespace policy and detects code moves. So for a Kotlin usage group, a language whose whitespace is significant or a moved declaration, M can differ a little from the outline's M, and a mark set on such a node in the outline may not count in the tree. The tree's rows and M come from the same comparison, so the tree always agrees with itself (R1).

`ReviewProgress.of(summary, marks)` is a pure function of a `FileSummary` and the stored marks of its file key:

1. A node is reviewed when a mark has its path and its fingerprint.
2. N is the number of reviewed nodes, M the number of markable nodes.
3. The rows are copied with `reviewed` set as the outline sets it: a row whose markable nodes, its own and those under it, are all reviewed and not empty (outline/12 details, "A row's nodes").
4. The summary text is the tree's text of today, then ` · N/M reviewed`, or ` · all reviewed` when N equals M and is above 0 (R2), and nothing when N is 0 (R3). The row does not draw this part; its tooltip does (R21).

The tree only reads marks. It never removes one, so two trees or a tree and an outline that compare different texts of the same file never take a mark away from each other (R14). The outline's rule stands: an outline that compares the file and shows a declaration with other text drops that mark.

The rows are copies, so the cached summary of one tree is never changed by another tree's marks.

### Drawing the progress (R1, R2, R21, R22)

The end of a file row is the first thing a narrow Commit tool window cuts, so the progress is drawn before the name.

- `TreeSummaryText.render` runs after the platform's node has drawn the file icon and name. While the summary is shown and N is above 0, it replaces the renderer's icon with a `ReviewProgressIcon`, which draws the ring where the file icon was and has the file icon's size, so the names of all rows stay in one column. Until 2026-12-25 the ring came after the file icon and pushed that row's name to the right.
- The icon is 16 px wide: a circle 1 px thin, the track, and on it a 3 px arc, so the two differ in width as well as in colour. The arc starts at the top and runs clockwise over 360° · N / M, at least 30° and at most 330°, so 1 of 100 does not look like none, nor 99 of 100 like all.
- When N equals M the platform's check mark (`AllIcons.Actions.Checked`), the icon of "Mark as Reviewed", takes the ring's place.
- **Colours (R23).** On a row that is not selected the arc is blue, `JBColor(0x3574F0, 0x548AF7)`, in every theme. The theme's own progress bar colours are not used: its track nearly equals the tree background, and exactly the unfocused selection in Light and Dark, and Darcula's progress colour is grey. On a selected row the arc has the row's text colour, which the platform sets as the renderer's foreground for a focused and an unfocused tree. The track is the row's text colour at 60% opacity, and at 82% on a selected row, where Darcula's selection leaves the least contrast. There it is close to the arc's colour, so the width tells them apart.
- `TreeSummaryText.parts` leaves out `N/M reviewed` and `all reviewed`, and puts `C changed since review` first, because it asks the reviewer to look again. `TreeSummaryText.tooltip` returns the whole summary, in the order of `parts` without folding and with the reviewed part last, while one of the first two is in it, so the numbers are also there as text.

### Filter (R15, R16)

`ChangesTreeFilter.filter` takes `hideReviewed`. With it on, a row whose markable nodes are all reviewed is hidden with the same container rules as a hidden type, and counts in the hidden count. Uncertain, rename candidate and unanalyzed rows follow the outline: a reviewed uncertain row is hidden too, as in outline/12 R12. `ChangesTreeHideChangeTypesGroup` gets "Hide Reviewed" after a separator, bound to `SmartDiffSettings.hideReviewed`. That setting joins the tree signature, so changing it rebuilds the trees without comparing again.

The filter keeps `node`, `endpoints` and `reviewed` when it copies a row, so the actions find the nodes of a filtered row.

### Actions (R6 to R11)

Three actions, "Mark as Reviewed", "Unmark Reviewed" and "Clear Reviewed Marks…", in one group `SmartDiff.ChangesTree.Reviewed`, are added at runtime to the context menus that exist in the running IDE: `ChangesViewPopupMenu` (Local Changes and the Commit tool window), `Vcs.Log.ChangesBrowser.Popup` (the Git log), `Github.PullRequest.Changes.Popup` and `GitLab.Merge.Request.Changes.Popup`. A group that does not exist is skipped, as the View Options group is (changes-tree/04 R1).

- The actions read the selected tree paths of the `ChangesTree` in `PlatformDataKeys.CONTEXT_COMPONENT`. A selected `SummaryChangeNode` or `ReviewSummaryNode` stands for every markable node of its file; a `DeclarationNode` for the nodes of its row (R7).
- Mark adds a mark for each node that has none, with its path and fingerprint from the index. Unmark removes the marks of the nodes' paths. Clear removes every mark of the file. Each selected file is handled on its own (R9).
- Enabled: Mark when a selected row has an unreviewed markable node, Unmark when it has a reviewed one, Clear when a selected file row's file has a mark. A file row without a summary, with a reason (`not analyzed: …`, `generated`) or with no markable node has none (R10).
- **Space (R11).** In Local Changes and the Commit tool window Space includes or excludes the selected files for the commit; in the other trees it is speed search's first character or nothing. The actions bind no shortcut.

### Events (R12)

- `ReviewedMarks.add`, `removePaths` and `clear` already publish `ReviewedMarks.CHANGED` with the file key, and every `OutlineController` of the key rebuilds from its kept result (outline/12 R14). So a mark set in the tree shows in the outline without a new comparison.
- `ChangesSummaryService` subscribes to `ReviewedMarks.CHANGED` and rebuilds the Changes tree and every review tree of the project. The summaries stay cached; only the rows and text are made again (changes-tree/01 R10).
- A scope's local marks (R19) rebuild only that scope's tree.

### Commit inclusion (R17)

Marks change only the text and the declaration rows. The file node is replaced at the same index as today, and declaration rows stay helper nodes, so inclusion and selection of changes are the platform's.

### Edge cases

- **A file shown in Local Changes and in a pull request.** Both trees read the same marks. A declaration with the same text on both sides of both comparisons shows reviewed in both; one with different text shows reviewed only where it matches.
- **An edit in Local Changes.** The tree computes a new summary with new fingerprints. The edited declaration no longer matches its mark and shows unreviewed; the mark is dropped once an outline of the file compares it (outline/12 R8).
- **A summary that shows a reason or `generated`.** It has no index, so the file row has no reviewed text and no enabled action (R10).
- **Failure.** If the marks cannot be read, the tree shows the summary of today and the actions stay disabled.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R4, R13, R20 | `ReviewProgressTest`: one mark gives `1/2 reviewed` and the row's `reviewed` label after its other labels |
| R1, R2, R3, R21 | `ReviewProgressTest`: the renderer's icon is the file icon with 1 of 2, done with every change marked, and the platform's own with none; the drawn text is as without marks and the tooltip ends with `1/2 reviewed`. `ReviewProgressIconTest`: the filled angle and its limits, and the icon is as wide and high as the file icon it replaces |
| R21, R22 | `TreeSummaryTextTest`: the reviewed part is only in the tooltip; `changed since review` comes first |
| R23 | `ReviewProgressIconTest`: the contrast of both parts on the selected rows of Light, Dark, Darcula and High contrast, focused or not, and on their tree backgrounds. `ReviewProgressTest`: a selected row passes its state to the icon |
| R2, R5 | `ReviewProgressTest`: every change marked gives `all reviewed` and a reviewed container |
| R3 | `ReviewProgressTest`: with no mark the text and rows are as on main; `ChangesTreeFilterTest`: no `reviewed` label or count without marks |
| R6, R7, R12 | `ReviewProgressTest`: marking a file row marks every change and publishes the file key that rebuilds its outlines; marking a declaration or container row marks only its changes; a mark rebuilds the Changes tree |
| R8, R9 | `ReviewProgressTest`: unmark and clear, with two files selected |
| R10 | `ReviewProgressTest`: no target on a row without a summary, every action disabled on a row with a reason |
| R11 | `ReviewProgressTest`: the actions have no shortcut, and the menus get the group once |
| R14 | `ReviewProgressTest`: a mark on other text is not counted and stays after two rebuilds |
| R15, R17 | `ReviewProgressTest`: Hide Reviewed leaves out the reviewed row, counts it in `1 hidden` and keeps the file row |
| R16 | `ChangesTreeFilterTest`: the tree's filter ends with a separator and "Hide Reviewed" |
| R17 | `ReviewProgressTest`: the file rows keep their order and the tree's changes are the files only |
| R18 | `ReviewProgressTest`: a review tree scope shows `1/2 reviewed` |
| R19 | `ReviewProgressTest`: a file outside the project keeps its marks in the scope, none in the store, and loses them when the scope is disposed |

The outline side of R12 is outline/12 R14: `OutlineIntegrationTest` already checks that a published file key rebuilds every open outline of the file without a new comparison.
