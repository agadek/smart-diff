# One filter button and a view switcher

Status: implemented, 2026-12-22; R2 and R4 amended 2026-12-24

**Description:** The outline's toolbar has one filter button whose menu holds every filter of the outline under headed sections, with a dot on the button while a filter hides rows, and a view dropdown that names the view it shows.

**Use case:** A reviewer opens a diff and sees the toolbar: `Refactorings ▾` says which view is shown, and the funnel has a dot, so they know some changes are hidden before reading the summary. One click on the funnel shows every filter, grouped as change types, relationship kinds and review state.

## Requirements

- **R1** The outline's toolbar has one filter button, and the [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter) has no button of its own.
- **R2** The filter button's menu is named "Filter" and has these headed sections, in this order: "Hide Change Types", "Hide Relationship Kinds" (only in the [refactorings view](../../GLOSSARY.md#refactorings-view)), "Hide by Review State" (Hide Reviewed, Show Only Unresolved Comments) and "Show" (All Changes, Review Later Only, Changed Since Review Only), then "Clear Filter" after a separator ([outline/52](52-clear-outline-filters.md) R3 to R8).
- **R3** Each entry of the menu does what it did in its former menu.
- **R4** While a hidden change type, a hidden relationship kind in the refactorings view, Hide Reviewed, Review Later Only, Changed Since Review Only or Show Only Unresolved Comments is on, the filter button's icon has a dot and its tooltip is "Filter: some changes are hidden".
- **R5** The view toggle is a dropdown whose text is the shown view, "Tree" or "Refactorings", and whose menu lists both views with the shown one checked.
- **R6** Choosing a view in the dropdown does what the former toggle did ([relationships/06](../relationships/06-refactorings-view.md) R1, R2).
- **R7** The compact header's first row and the classic header hold the dropdown and the filter button where they held the toggle and the two filter buttons.

## Out of scope

- The Changes tree's "Hide Change Types" menu and the merge outline's filter.
- Ticking the shown change types instead of the hidden ones.

## References

- [Details: design and tests](32-outline-filter-and-view-switcher-details.md)
- [Change type filter](03-change-type-filter.md), [comment-only changes](11-comment-only-changes.md), [reviewed marks](12-reviewed-marks.md) R12, [fold quiet declarations](25-fold-quiet-declarations.md) R2, [review buttons](26-review-buttons.md) R24, [review thread details](29-review-thread-details.md) R15
- [Refactorings view](../relationships/06-refactorings-view.md) R1, R14
- [Compact outline header](15-compact-outline-header.md) R2
