# Conflict summaries in the Conflicts dialog

Status: implemented, 2026-12-25; R8 amended and R10, R11 added 2026-12-25

**Description:** Each file row of the platform's Conflicts dialog says how many merge conflicts the file has, in which [declarations](../../GLOSSARY.md#declaration), and how many changes merge cleanly, so the reviewer can choose where to start without opening every file.

**Use case:** A merge stops with conflicts in three files. The Conflicts dialog lists `PriceRules.java  2 conflicts in method total(Order) · 5 changes merge cleanly`, `Cart.java  1 conflict outside declarations` and `Tax.kt  3 conflicts in 2 declarations`. The reviewer accepts the easy file at once and opens the hard one first.

## Requirements

- **R1** A file row of the Conflicts dialog ends with the count of the file's merge conflicts: `1 conflict` or `N conflicts`.
- **R2** When all the conflicts lie in one declaration, the count names it: `2 conflicts in method total(Order)`.
- **R3** When they all lie in several declarations, the count says how many: `3 conflicts in 2 declarations`.
- **R4** When no declaration holds them, or the file's language has no [comparison engine](../../GLOSSARY.md#comparison-engine), the count says `outside declarations` or nothing more. When some lie in declarations and others outside every declaration, the count names both: `2 conflicts: 1 in method total(Order), 1 outside declarations`, or `4 conflicts: 3 in 2 declarations, 1 outside declarations`.
- **R5** The count is followed by ` · N changes merge cleanly` when other changes merge without conflict.
- **R6** The summaries are computed in the background, one file at a time, and each row shows its summary once it is ready, with no text before.
- **R7** A file whose versions cannot be read, or whose comparison fails or takes longer than the [analysis limit](../../GLOSSARY.md#analysis-limits), shows no summary.
- **R8** The dialog's own columns, actions and file names stay as they are, apart from the first column's width (R10), and the summary never changes which files are in conflict.
- **R9** When the dialog's file tree cannot be found or its API changed, the dialog shows as usual.
- **R10** A summary is never cut off mid-word: the row is measured again when its summary arrives, and the first column widens to fit it as far as the other columns' minimum widths allow.
- **R11** The summaries start computing when the dialog opens, not when a row is first painted.

## Out of scope

- Summaries for conflicts outside the platform's Conflicts dialog.
- Sorting the dialog's rows by difficulty.

## References

- [Details: design and tests](10-conflicts-dialog-summaries-details.md)
- [Conflict marks](07-conflict-marks.md), [platform API stability](../platform/01-platform-api-stability.md) R10
