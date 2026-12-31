# Merge outline header and filter

Status: implemented, 2026-12-25; R18 implemented 2026-12-25; R19 implemented 2026-12-31

**Description:** Gives the [merge outline](02-merge-outline.md) the two-sided outline's header: a filter of its own that starts empty, a `N hidden · Show all` link, notes folded into a link, the label legend, and side names said once in the group headings instead of on every row. The selection frame becomes blue, so orange is left for conflicts.

**Use case:** A reviewer hid formatting-only and moved changes while reviewing last week. A rebase stops on a conflict in `OrderService.java`. The merge outline still lists every change, because the review filter does not reach it. Its rows read `method tax(int)  changed | changed` under `Changed on both sides · main | feature/tax`, and the frame around the selected declaration is blue, apart from the orange conflict colour.

## Requirements

- **R1** The merge outline has a [change type filter](../../GLOSSARY.md#change-type-filter) of its own, which nothing is hidden by until the reviewer changes it in a merge outline.
- **R2** Changing the outline's or the Changes tree's filter, or applying a preset, never changes the merge outline's filter, and changing the merge outline's filter never changes theirs.
- **R3** The merge outline's filter button is named "SMART Diff Filter", and its menu has a "Hide Change Types" section, the "Changed on both sides" entry of [merge/02](02-merge-outline.md) R15 and, last, "Clear Filter".
- **R4** "Clear Filter" shows every type again and turns off the "Changed on both sides" entry.
- **R5** While the merge outline's filter hides anything, its button has a dot and its tooltip says that some changes are hidden.
- **R6** While the filter hides rows, the [summary line](../../GLOSSARY.md#summary-line) ends with `N hidden · Show all`, and `Show all` is a link that clears the merge outline's filter.
- **R7** When the filter hides every row, the empty outline says "The filter hides every change" and offers a "Clear Filter" link.
- **R8** A warning about the analysis, such as "the base was read differently for each side" or "main was not analyzed", is no banner above the rows; the summary line ends with a `1 note` or `N notes` link instead.
- **R9** The notes link's tooltip and accessible name hold the notes, and clicking it shows them in a popup.
- **R10** The merge outline's toolbar has the [label legend](../outline/20-label-legend.md)'s help button, with the dot of [outline/20](../outline/20-label-legend.md) R9 until the legend was opened once, and it follows the legend's setting.
- **R11** In the grouped layout, the "Changed on both sides" and `Conflicts` group headings name both [sides](../../GLOSSARY.md#side) once, left first: `Changed on both sides · main | feature/tax`.
- **R12** In those groups, a row shows the left side's labels, ` | `, and the right side's labels, without side names: `method tax(int)  changed | changed`.
- **R13** A row of those groups with no labels on one side shows `–` in that side's place.
- **R14** In a one-side group, and in each side's own list when the base was read differently, a row shows its labels without the side name, which the heading already gives.
- **R15** A row without side names has a tooltip with each side's full title and labels, such as `main: changed · feature/tax: changed`, and its accessible name keeps the side names.
- **R16** In the container tree, rows keep the side names of [merge/02](02-merge-outline.md) R4.
- **R17** The frame around the selected declaration, in the merge window, three-sided diffs and the two-sided diff, is blue in every bundled color scheme.
- **R18** When the summary line does not fit beside the header's buttons, it moves below them and uses the whole width, so no part of it, such as the `only` of `1 in feature/tax only`, is cut off.
- **R19** The merge outline's toolbar ends with the Hide button of [outline/02](../outline/02-outline-toggle.md) R7, after the settings button, with the platform's Hide icon; it turns the [outline toggle](../../GLOSSARY.md#outline-toggle) off for this window, in the merge window and in three-sided diffs.

## Out of scope

- A review filter for the merge outline by review state, find in the outline, and review marks.
- Folding the note under the tree ("not present", "not tracked") into the header.

## References

- [Details: design and tests](08-merge-outline-header-details.md)
- [Merge outline](02-merge-outline.md) R4, R5, R12, R13, R21, R31
- [Clear outline filters](../outline/52-clear-outline-filters.md), [compact outline header](../outline/15-compact-outline-header.md)
- [One color per kind](../outline/51-one-color-per-kind.md) R8
