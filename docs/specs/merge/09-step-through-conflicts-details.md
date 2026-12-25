# Step through conflicts with the review keys: details

Status: implemented, 2026-12-25

Feature: [Step through conflicts with the review keys](09-step-through-conflicts.md)

## Design

`MergeConflictSteps` is plain Kotlin over the shown rows. `rows(items)` lists, depth first, the rows whose `conflict` is set; in the grouped layout these are the `Conflicts` group's children, unresolved first (merge/07 R4), in the container tree they are in base order. `step(rows, selected, forward)` returns the next or previous row, or null at either end (R1, R2). `nextUnresolved(rows, selected)` returns the first unresolved row after the selected one, wrapping, or null when none is left (R3, R4). Rows are compared with `equals`, so a rebuild after an edit (merge/07 R16) keeps the position.

`MergeOutlinePanel` handles J, K and Space without modifiers in the tree's key listener when `controller.stepsThroughConflicts` (the merge window, R9) and `singleKeyReview` are on, selects the row's tree path and consumes the key; selecting a row frames it as a click does, so nothing is edited (R5).

`status(rows, selected, others)` builds the line of R6 and R7. `OtherConflicts` is counted once by `MergeOtherConflicts.count(project, file)` on a pooled thread when the merge window opens: the files `ChangeListManager` reports as `FileStatus.MERGED_WITH_CONFLICTS`, the merged file left out, and in each the lines that start with `<<<<<<<`, which Git writes into a file in conflict. A file without such lines is not counted. The result reaches the panel with `ModalityState.any()`, since the merge window is modal.

The key hints of R8 are a second grey label under the tree, next to the note on absent panes.

## Tests

| Test | Checks |
| --- | --- |
| `MergeConflictStepsTest` | R1 to R4, R6, R7: order, ends, wrapping, the status line with and without other files |
| `MergeWindowIntegrationTest` | R1 to R6, R8 in a merge window with a conflict: `stepKey` for J, K and Space selects the row or keeps it at an end, a modifier leaves the key alone, the typed character is consumed, `conflictLine` and `keyHints`; R9 with single-key review off |
| `MergeOutlineIntegrationTest` | R9: a three-sided diff has no keys, no conflict line and no key hints |
| Manual check | R7 during a rebase with conflicts in several files |
