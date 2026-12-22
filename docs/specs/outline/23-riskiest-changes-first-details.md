# Riskiest changes first: details

Status: implemented, 2026-12-09

**Feature:** [Riskiest changes first](23-riskiest-changes-first.md)

## Design

### Where it plugs in (R2, R8, R11, R12)

`OutlineController.showResult` builds the rows with `OutlineModel.build` or `RefactoringsModel.build` and adds the cross-file move notes with `CrossFileMoves.annotate`. While `SmartDiffSettings.riskiestChangesFirst` is on, it then passes the rows through `RiskOrder.sort` before it shows them; while it is off, the rows are shown as built (R11). Neither model changes, so the Changes tree, the review trees, Copy Structural Summary and the merge outline, which build their rows from the same models, keep file order.

The setting is part of the controller's `DisplaySnapshot`, so applying the settings page rebuilds open outlines from the kept result through `rebuild()`, which keeps the selection by its `OutlinePath` (R12). The path names a row by its titles, not its index, so the selection survives the new order.

### The order (R2 to R7)

`RiskOrder.sort(rows)` returns a copy of the tree in which each list of siblings is sorted stably by a rank, and the children of each row are sorted the same way:

| Rank | Rows |
| --- | --- |
| 0 | `CHANGE` and `FILE_REGION` rows with a behaviour change (R3, R4) |
| 1 | Other `CHANGE` and `FILE_REGION` rows |
| 2 | Every other row: groups, sections, relationship, evidence, usage, candidate and code move rows |

A row has a behaviour change when one of its own tags is `CHANGED`, `SIGNATURE_CHANGED`, `ADDED`, `REMOVED`, `RENAME_CANDIDATE`, `UNCERTAIN` or `UNANALYZED` (R3). A row also has one when one of its descendants of kind `CHANGE` or `FILE_REGION` has one, groups included, so a container shown only for its children or a moved class with a changed method ranks with the behaviour changes (R4). A `moved` row that is also `changed` has rank 0, through its `changed` tag. `RENAMED`, a rename confirmed by its usages ([relationships/04](../relationships/04-rename-grouping.md) R25), is quiet, as `MOVED` is; a renamed row whose content also changed has rank 0 through `CHANGED`.

The sort is stable, so rows of the same rank keep their file order (R5). Since `OutlineModel.build` always puts the groups and the moved code rows after the declaration rows of a list, rank 2 keeps them there (R7); in the refactorings view the two sections and the relationship rows all have rank 2 and keep their order, and the container rows under "Other changes" are ranked (R8).

A row is rebuilt only when its children's order changes, with `OutlineItem.withChildren`, which keeps every other field; the `reviewed` flag is copied too. Rows whose order does not change are kept as they are.

### Navigation (R9, R10)

Review navigation reads the rows the panel shows through `ReviewNavigation.rows`, so it follows the shown order without change. The summary line, the hidden count and the hidden lines are computed from the result, not from the rows, so they do not change (R10).

## Tests

- `RiskOrderTest`: a quieter row after a changed one, a container ranked by its children, stable order among equal ranks, groups and code moves staying last, the refactorings view's sections and relationship rows, the reviewed flag kept on a reordered container, and rows already in order returned as they are (R2 to R8, R10, R11).
- `OutlineIntegrationTest`, "test outline 23 R2 R9 R11 R12 …": an open outline with the setting on lists a changed method before moved and formatting-only ones, "Next Change" follows the shown order, and turning the setting off restores file order without comparing again and keeps the selection (R2, R9, R11, R12).
- `SmartDiffConfigurableTest`: the checkbox is in the "Interface" group, off by default, and is stored (R1).
- `SmartDiffSettingsTest`: the setting is copied when the settings change.
