# A roomier outline

Status: implemented, 2026-12-24; R7 amended with [calmer settings](../settings/05-calmer-settings.md) R10, 2026-12-24

**Description:** The [structural outline](../../GLOSSARY.md#structural-outline) gives its height to the rows. There is one header, the notices above the rows become a link in the header and a dot on the help button, and the lines under the rows become one line. The end-of-review panel names the changes the outline hides, and a row that is too long puts what it is related to on a second line.

**Use case:** A reviewer reads a file in a small diff window. Above the rows there are only the buttons and the counts, `7 changed · 3 added · 2 not analyzed`, and below them one line with the progress and the keys. A row says `applyDiscount()  added`, and under it `↳ extracted from checkout()`, in full. At the end the outline says `All shown changes reviewed` and `6 formatting-only changes are hidden and not reviewed`, and one click shows them or marks them reviewed.

## Requirements

- **R1** The outline has one header, the [compact](15-compact-outline-header.md) one. There is no setting for another.
- **R2** While some source is [unanalyzed](../../GLOSSARY.md#unanalyzed), the header's count of it reads `N not analyzed` and is a link that selects the "Unanalyzed" group, or the first unanalyzed row where there is no group. No banner says it.
- **R3** When the filter or the [find field](18-find-in-outline.md) hides what the link of R2 selects, the link clears the filter and closes the find field first.
- **R4** The status line under the rows takes one line at any width: key hints that have no room are left out from the end, `? keys` last. The progress, the comment counts and the accessible name are never shortened by it.
- **R5** `Not present on the old side` and `Not present on the new side` show in the status line, not on a line of their own, also while review navigation is off.
- **R6** The [end-of-review panel](40-end-of-review.md) stands in the status line's place while it shows. A message of review navigation still shows below it.
- **R7** The end-of-review panel also shows when every shown change is reviewed or flagged for later and hidden ones are not. Its title is then `All shown changes reviewed` when none is flagged, and it says how many are hidden and of which kind, such as `6 formatting-only changes are hidden and not reviewed`. "Show Them" clears the filter, closes the find field and selects the first of them, and "Mark Them Reviewed" marks them. For one change the links are "Show It" and "Mark It Reviewed".
- **R8** While "Quieter outline rows" is on, a row that does not fit on one line and has a note, such as `extracted from checkout()`, `moved from Cart` or its usages, shows the note on a second, smaller line that starts with `↳` and has the color the note has on one line.
- **R9** A second line that is still too long ends with `…`, and the row's tooltip and accessible name hold the full text. A row that fits keeps one line and its height.

## Out of scope

- The notice of the native viewer ([outline/48](48-smart-diff-viewer-notice.md)), which ends with "Not now".
- A second line for the rows of the [refactorings view](../../GLOSSARY.md#refactorings-view), whose title is the relationship itself, for the Changes tree and for the merge outline.
- The banner of the [merge outline](../merge/02-merge-outline.md).

## References

- [Details: design and tests](53-roomier-outline-details.md)
- [Compact outline header](15-compact-outline-header.md), [clear outline filters and counts](52-clear-outline-filters.md)
- [Review navigation](16-review-navigation.md) R12, R20, R21, [end of review](40-end-of-review.md)
- [Quieter outline rows](17-quieter-outline-rows.md) R7 to R9, [label legend](20-label-legend.md) R9, R10
- [Analysis fallback states](05-analysis-fallback.md) R6
