# Conflict marks in the merge outline: details

Status: implemented, 2026-12-22

Feature: [Conflict marks in the merge outline](07-conflict-marks.md)

## Design

### Data

`MergeWindowSupport.conflicts(left, base, right)` reads the merge window's conflicts as `conflictRanges` already does (spike S6, merge window R14): `ComparisonManager.mergeLines` with the default policy, kept where `MergeRangeUtil.getLineMergeType` says `CONFLICT`. Each conflict becomes a `MergeConflict` with:

- `baseRange`: its offsets in the base, as before, which decide the rows it marks (R2);
- `baseLines`: its line range in the base, which finds it in the result pane (R10);
- `leftLines` and `rightLines`: each side's lines of it, without line breaks;
- `resolution`: `null` (not resolved), `LEFT`, `RIGHT` or `BOTH`.

`conflictRanges` stays, as `conflicts()?.map { it.baseRange }`, for merge validation. The merge window's own resolved state (`TextMergeChange.isResolved`) is internal API ([ADR 0007](../../adr/0007-merge-outline-attaches-through-a-delegating-merge-tool.md)), so the outline reads the result pane's text instead.

### Which rows a conflict marks

`MergeOutlineModel.build` takes `conflicts: List<MergeConflict>?` in place of `conflictRanges`. For each conflict it collects every row, the file region included and containers whose own group is unchanged, whose base range touches `baseRange` (the same test as "merged without conflict", merge window R12). It keeps the rows none of whose descendants also touch it (R2). A conflict over two sibling methods marks both. A conflict that touches no row marks nothing and is not counted.

A row holds the conflicts assigned to it. It is unresolved while any of them has no resolution; once all have one it is resolved (R12) and its label names the side when all resolutions agree (R13), else says `resolved` (R14).

### Rows and summary

- `MergeOutlineItem` gains `conflict: ConflictMark?`: `UNRESOLVED`, or `RESOLVED` with the label text. Its `label`, and so its accessible name (R18), puts the mark right after the title: `method tax(int)  conflict  main: changed  feature/tax: changed`.
- In the grouped layout the rows with a mark form a `GROUP` item titled `Conflicts`, with no `MergeGroup`, ahead of the side groups (R3). Its children are sorted unresolved first, then by base order (R4). The side groups leave these rows out.
- In the container tree nothing moves (R5).
- `isHidden` returns false for a row with a mark, for both filters (R17), so `hiddenCount` never counts it.
- The summary starts with `N conflict(s)` when any row has a mark, then `M resolved` when M > 0, then the existing group counts over the rows without a mark (R7–R9). `MergeOutlineResult` gains `unresolvedConflicts`, so the panel draws the first part in `TextDiffType.CONFLICT`'s colour, made readable (outline/51 R2), through HTML; the model's summary stays plain text.
- The panel draws `conflict` in the conflict colour; a resolved row's title, labels and note in grey, with `AllIcons.Actions.Checked` (R13).
- With `conflicts == null` (unreadable, R19) or empty, and in three-sided diffs, which pass `null` (R20), the rows are as before.

### Finding a conflict in the result pane

`ConflictResolutions.resolve(conflict, fragments, resultLines)` is plain Kotlin. `fragments` are the line fragments of `ComparisonManager.compareLines(base, result)` (default policy), as start and end lines on each side. For a conflict over base lines `[s, e)`:

1. A fragment that crosses `s` or `e` (starts before and ends after one of them, with lines on both sides of it) makes the conflict unknown, so not resolved (R11).
2. Fragments that end at or before `s`, other than a pure insertion at `s`, are before it; their line deltas shift `s`.
3. Fragments inside `[s, e]`, pure insertions at `s` or `e` included, are inside; their deltas also move `e`.
4. No fragment inside: the result still holds the base's lines, so the conflict is not resolved.
5. Otherwise the result's lines `[s', e')` are compared with `leftLines`, `rightLines`, `leftLines + rightLines` and `rightLines + leftLines`, in that order: `LEFT`, `RIGHT`, `BOTH`, `BOTH`. Any other text is not resolved.

Lines are compared without their line breaks, so the last line of a file matches whether or not it ends with one. A side that removed the conflict's lines has no lines, and a result with none there took that side.

The conservative cases ([ADR 0003](../../adr/0003-conservative-classification.md)): the platform's "Ignore" keeps the base's lines, and a hand edit leaves text that is neither side's. The merge window may count these as resolved; the outline keeps them marked, so it never greys out a conflict the reviewer still has to look at. The opposite, an edit that happens to rebuild one side's text, is marked resolved, as the text is then the same as accepting that side.

### Following edits

The controller adds a document listener to the result pane's document in the merge window only. Each change restarts a 300 ms timer (R15); when it fires the controller recomputes the line fragments and every conflict's resolution on the EDT, and rebuilds the rows from the shown join, as a filter change does, without comparing again (merge window R7). A `DiffTooBigException` or other failure keeps the previous resolutions. If nothing changed the rows are not rebuilt.

The rebuild goes through `MergeOutlinePanel.show`, which first remembers the selected row's kind, title and base range, and selects the row with the same values after the tree is rebuilt (R16). The result pane's markers are not touched by a rebuild (merge window R23, R24).

The first resolution is computed when the rows are first shown. Before the viewer's first comparison the result holds the conflict markers, which match no side, so every conflict starts unresolved.

### Edge cases

- A conflict with no base lines (both sides inserted at the same place) has `s == e`; a pure insertion there is inside it.
- Accepting both sides one after the other gives `BOTH` in either order.
- A non-conflicting change applied right next to a conflict is in the same `mergeLines` range, so it never sits on the conflict's boundary.
- Undo restores the result's text, so the mark comes back.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R2, R5, R6, R18 | `MergeOutlineModelTest`: a conflict in a method marks the method, not its class, in both layouts, with both sides' labels and the mark in the accessible name |
| R3, R4, R9 | `MergeOutlineModelTest`: the `Conflicts` group comes first, unresolved before resolved, and the side groups and their counts leave those rows out |
| R7, R8 | `MergeOutlineModelTest`: summary `1 conflict · …`, then `0 conflicts · 1 resolved · …` |
| R10, R11 | `ConflictResolutionTest`: left, right, both in each order, base text, a hand edit, a crossing fragment, an empty-base conflict and a deleted side |
| R12–R14 | `MergeOutlineModelTest` "resolved rows come after unresolved ones and name the side they took": a row with one conflict not resolved, rows resolved to one side or both, and a row with conflicts resolved to different sides |
| R15, R16 | `MergeWindowIntegrationTest`: accepting a side's text over the conflict in the result greys the row within the debounce, and the selected row stays selected |
| R17 | `MergeOutlineModelTest`: hiding changed rows, and rows changed on both sides in the container tree, keeps a conflict row |
| R19, R20 | `MergeOutlineModelTest`: `conflicts = null` gives the rows and summary of before; `MergeOutlineIntegrationTest` three-sided diffs are unchanged |
