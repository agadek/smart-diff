# Step through conflicts with the review keys

Status: implemented, 2026-12-25

**Description:** In the [merge window](../../GLOSSARY.md#merge-window), the review keys step through the [conflicting declarations](../../GLOSSARY.md#conflicting-declaration) of the [merge outline](02-merge-outline.md), and a line in its header says which conflict is selected and how many are left in this file and in the other conflicted files.

**Use case:** An interactive rebase stops with conflicts in eight files. In the first merge window the outline's header says `Conflict 1 of 2 in this file · 5 left in 3 other files`. The reviewer presses J to reach the next conflict, resolves it in the result pane, and presses Space to go to the next one not yet [resolved](../../GLOSSARY.md#resolved-conflict).

## Requirements

- **R1** In the merge window, while the merge outline has focus and "Single-key review shortcuts in the outline" is on, J selects the next row that holds a conflict and K the previous one, in the outline's order.
- **R2** J on the last such row and K on the first leave the selection where it is.
- **R3** Space selects the next row after the selected one that holds a conflict not resolved, starting again at the top after the last.
- **R4** With no row that holds a conflict not resolved, Space leaves the selection where it is.
- **R5** The keys never edit the result pane.
- **R6** While any row holds a conflict, the header has a line under the summary line: `Conflict 1 of 2 in this file` while such a row is selected, else `2 conflicts in this file`, counting rows that hold a conflict.
- **R7** When other files of the project are in conflict, the line ends with ` · N left in M other files`, counting the conflict blocks in the other files' text when the merge window opened.
- **R8** While the keys are on and "Show key hints" is on, the line under the rows says `J K next or previous conflict · Space next unresolved`.
- **R9** [Three-sided diffs](../../GLOSSARY.md#three-sided-diff) have neither the keys nor the line.

## Out of scope

- Accepting a side's version from the outline, which edits the result.
- The keys in the editors of the merge window.

## References

- [Details: design and tests](09-step-through-conflicts-details.md)
- [Conflict marks](07-conflict-marks.md), [outline review keys](../outline/31-outline-review-keys.md)
