# Conflict summaries in the Conflicts dialog: details

Status: implemented, 2026-12-25

Feature: [Conflict summaries in the Conflicts dialog](10-conflicts-dialog-summaries.md)

## Design

### Finding the dialog

The platform has no extension point for the Conflicts dialog (`MultipleFileMergeDialog`). A project activity has the application service `ConflictSummaries` install, once per IDE session, an `AWTEventListener` for `WINDOW_OPENED`. For each opened window it looks for a `TreeTable` whose class is named `MergeConflictsTreeTable`, by name, so no implementation class is linked (R9). It wraps that table's tree cell renderer: the wrapper calls the dialog's renderer, then appends the summary in grey to the `SimpleColoredComponent` it returns, for rows whose node holds a `VirtualFile` (R8). Everything runs under `ApiGuard` with `GuardedFeature.CONFLICTS_DIALOG`, so a linkage error turns only this off. The wrapper's added text runs at paint time, so it is guarded there too: any failure in it (a linkage error, or an exception such as a rejected task) turns the feature off, and the wrapper always returns the dialog's own component (R9).

The plugin loads and unloads without a restart, so the service is `Disposable`, as `ReviewTreeWatcher` is: `dispose()` removes the listener, shuts the executor down and gives every tree it wrapped, kept in a weak map, its own renderer back.

### Computing a summary

`ConflictSummaries` keeps a cache from file to summary and a bounded pool of one thread (R6). When it attaches to a dialog it queues every file row of the tree at once, so a dialog that paints late still has its summaries ready (R11) (measured in the demo merge: about 0.1 to 0.35 s from opening to the summary; before, the work waited for the row's first paint). For a file not in the cache it queues `summarize(file)`, which:

1. finds the project with `ProjectLocator.guessProjectForFile` and the file's `MergeProvider` through `ProjectLevelVcsManager.getVcsFor(file).mergeProvider`, and loads the three versions with `loadRevisions` (public API, the same call the dialog makes), decoded with the file's charset and with line separators converted;
2. reads the conflicts with `MergeWindowSupport.conflicts(current, original, last)` and counts every merge range with `ComparisonManager.mergeLines` (R1, R5);
3. when the file's language has an engine, compares the three versions with `MergeComparison.compare`, within the analysis limit, and builds the grouped merge outline with the conflicts, then takes the rows that carry a conflict mark (R2 to R4), and leaves out the file region's row, and counts with `MergeOutlineModel.conflictsOutsideRows` the conflicts that touch no declaration row, such as one in the imports (R4).

A failure at any step stores no summary (R7). When a summary is stored, the tree repaints on the EDT with `ModalityState.any()`, since the dialog is modal.

### Text

`ConflictSummaries.text(conflicts, rows, clean, outside)` returns `N conflicts` (R1), then ` in <row title>` for one row (R2), ` in N declarations` for several (R3), ` outside declarations` when an engine ran and found no row (R4), or `: K in <row title or N declarations>, J outside declarations` when `outside` conflicts touch no row beside the others (R4), then ` · N changes merge cleanly` when `clean > 0` (R5).

When a summary arrives, the tree measures its rows again, because it keeps each row's width from its first paint, and the dialog window grows wider, within its screen, by what the first column, which holds the tree, lacks for the longest row with its summary. The platform's `MergeConflictsTreeTable` sizes its columns again on every layout and gives the first one the rest of the table's width, so setting a column's width does not last; a wider window does. The longest row is measured from the renderer's own preferred width, because the tree measures its rows again only at its next layout. Before, the summary was cut off mid-word at the row's first width or at the column's edge (R10).

## Tests

| Test | Checks |
| --- | --- |
| `ConflictSummariesTest` | R1 to R5: the text for one row, several rows, no row, no engine, conflicts inside and outside declarations, and clean changes; R4: a conflict in the imports beside one in a method counts as outside; R7: unreadable versions give no summary; dispose removes the listener |
| Manual check | R6, R8, R9 in a real merge with three conflicted files; R10, R11 in the README demo merge at the dialog's default width |
