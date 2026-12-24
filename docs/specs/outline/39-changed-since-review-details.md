# Changed since review: details

Status: implemented, 2026-12-23

**Feature:** [Changed since review](39-changed-since-review.md)

## Design

### The stored state (R1, R2)

`ReviewedMark` gets a third state, `CHANGED`, next to `REVIEWED` and `LATER`. Like a review-later flag it is keyed by file, path and fingerprint, and `ReviewedMarks.add` replaces it when the same change is marked reviewed or flagged (R2).

`ReviewedMarks.applyMarks` already finds the stale marks of a result: marks whose path matches a shown node and whose fingerprint matches none of that path's nodes ([outline/12](12-reviewed-marks.md) R8). For each stale `REVIEWED` or `CHANGED` mark, every node of that path that has no mark of its own is put in `Reviewed.changed`, and a `CHANGED` mark with the node's fingerprint is put in `Reviewed.changedMarks`. Stale `LATER` flags give nothing (R1).

- **A new comparison** (`dropStale = true`) removes the stale marks as before and stores `changedMarks`, so the state lasts across restarts and further edits: once stored, new text makes the `CHANGED` mark itself stale and it moves to the new fingerprint (R2).
- **A rebuild** (`dropStale = false`) stores nothing but still reads the nodes as changed, so a second outline of the same file with other text shows the label without dropping the first outline's mark.
- A controller without a file key does the same with its local marks.

### Rows, summary and status line (R3, R4, R8)

- `OutlineItem.changedSinceReview` is set by the controller after the rows are built, on each row whose own node, or one of the endpoints of its relationship, is in `Reviewed.changed`. A container or group row does not get the label, since its own change is not the one that changed. `withChildren`, the cross-file copy and the trees' filter keep the flag.
- `rowLabels` ends with `▲ changed since review` in a warning colour of its own ([outline/51](51-one-color-per-kind.md) R7), after a secondary comma, and `OutlineItem.label`, the accessible name, ends with it too, without the marker. `LabelLegend` adds the entry `ChangedSinceReviewLabel` after the review-later flag.
- `OutlineModel.reviewParts` takes the changed count as a fourth argument and adds `C changed since review` after the review-later part. The summary line gets it from `summaryParts(…, changed)`, and the status line from `Reviewed.changed`.

### Filter (R5)

`SmartDiffSettings.onlyChangedSinceReview` is a display setting like `onlyReviewLater`, in the controller's display snapshot. While it is on, the controller passes `Reviewed.changed` as the set of nodes the outline may show, the same parameter "Show Only Unresolved Comments" uses; with both on, only the nodes in both sets are shown. The filter icon shows its dot while it is on ([outline/32](32-outline-filter-and-view-switcher.md) R4).

### Navigation (R7)

A changed node is neither reviewed nor flagged, so `OutlineController.isToDo` and review across files already stop at it; nothing changes there.

### Trees (R6)

`ReviewIndex.changed(marks)` finds the same nodes as `applyMarks` from the stored marks: nodes with a `CHANGED` mark, and unmarked nodes of a path whose `REVIEWED` or `CHANGED` mark matches no shown node of that path. `ReviewIndex.reviewed` now counts only `REVIEWED` marks. `ReviewProgress` copies the flag onto the rows and adds the part to the file row's suffix. A tree still never stores or removes a mark (changes-tree/09 R14).

### Edge cases

- **A rebased pull request:** all pull and merge requests are one review ([outline/12](12-reviewed-marks.md) R18), so the state works after a rebase or a merge of the target branch. The cost is that two requests that change the same declaration differently make each other's reviewed change changed since review.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `ReviewedMarksTest` `test outline 39 R1 R2 a reviewed change whose text changed is kept as changed since review`, `test outline 39 R1 a rebuild reads the change as changed since review without storing it`, `test outline 39 R1 a stale review-later flag does not make a change changed since review` |
| R3 | `LabelLegendTest` `test outline 20 R4 R5 each label is drawn as the rows draw it`; `ReviewedOutlineModelTest` `test outline 39 R3 R4 the label and the summary part` |
| R4, R5, R7 | `OutlineIntegrationTest` `test outline 39 R1 R3 R4 R5 R7 an edited reviewed change is changed since review` |
| R6 | `ReviewProgressTest` `test changes-tree 09 R13 outline 39 R6 a mark on other text is changed since review, and a tree rebuild keeps it` |
| R8 | the existing outline/12, outline/26 and changes-tree/09 tests, which have no stale marks and are unchanged |
