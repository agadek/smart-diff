# Conflict marks in the merge outline

Status: implemented, 2026-12-22

**Description:** Marks each [conflicting declaration](../../GLOSSARY.md#conflicting-declaration) in the [merge window](../../GLOSSARY.md#merge-window)'s [merge outline](02-merge-outline.md), lists these declarations first, and greys each one out once its conflicts are [resolved](../../GLOSSARY.md#resolved-conflict).

**Use case:** A reviewer merges `feature/tax` into `main`. The toolbar says `2 changes. 1 conflict.`, and the outline shows `method tax(int)  conflict` at the top, so the reviewer knows which declaration to resolve first. After accepting `feature/tax`'s version in the [result pane](../../GLOSSARY.md#result-pane), the row turns grey and says `resolved, took feature/tax`.

## Requirements

- **R1** In the merge window, a row whose declaration holds a merge conflict that is not resolved carries the label `conflict`, in the platform's conflict colour, right after its title.
- **R2** A conflict marks the innermost rows whose lines in the [base](../../GLOSSARY.md#base) it touches, not their containers.
- **R3** In the grouped layout, rows that hold a conflict are listed first, in a group named `Conflicts`, and leave the group of the [side](../../GLOSSARY.md#side) that changed them.
- **R4** In the `Conflicts` group, rows with a conflict that is not resolved come before resolved rows, each in base order.
- **R5** In the container tree, a row that holds a conflict keeps its place and its label.
- **R6** A row keeps each side's labels next to its conflict mark.
- **R7** The [summary line](../../GLOSSARY.md#summary-line) starts with the count of rows that hold a conflict not resolved, `1 conflict` or `2 conflicts`, in the conflict colour.
- **R8** Once a row's conflicts are resolved, the summary line counts it after that count: `0 conflicts · 1 resolved`.
- **R9** The summary line's other counts leave out rows that hold a conflict.
- **R10** A conflict is resolved when its lines in the result pane hold one side's version of them, or both sides' versions one after the other.
- **R11** A conflict whose lines in the result pane hold the base's version, an edit that is neither side's version, or cannot be found, is not resolved.
- **R12** A row is resolved when all its conflicts are resolved.
- **R13** A resolved row is drawn in grey with a check mark, and its label says which side it took: `resolved, took main`, `resolved, took feature/tax` or `resolved, took both`.
- **R14** A resolved row whose conflicts took different sides says `resolved`.
- **R15** The marks follow edits to the result pane within 300 ms after typing stops, without comparing the three versions again.
- **R16** An edit that changes a mark keeps the selected row selected and its frames where they are.
- **R17** The [change type filter](../../GLOSSARY.md#change-type-filter), and the filter entry for rows changed on both sides, never hide a row that holds a conflict.
- **R18** A row's conflict mark is part of its accessible name.
- **R19** When the merge window's conflicts cannot be read, no row is marked, and the outline groups rows as it does without this feature.
- **R20** [Three-sided diffs](../../GLOSSARY.md#three-sided-diff) show no conflict marks.

## Out of scope

- Accepting a side for one declaration from the outline, which edits the result.
- Reading the merge window's own resolved state, which is internal API.
- Conflicts that lie outside every declaration and file region.

## References

- [Details: design and tests](07-conflict-marks-details.md)
- [Merge outline in the merge window R12–R14](04-merge-window.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [ADR 0007](../../adr/0007-merge-outline-attaches-through-a-delegating-merge-tool.md)
