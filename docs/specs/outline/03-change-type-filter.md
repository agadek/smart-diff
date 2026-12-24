# Change type filter

Status: implemented, 2026-10-22; shared with the Changes tree (R11), implemented 2026-11-25; R7 amended 2026-12-24

**Description:** The [change type filter](../../GLOSSARY.md#change-type-filter) in the outline toolbar hides chosen [change types](../../GLOSSARY.md#change-type) from the [structural outline](../../GLOSSARY.md#structural-outline).

**Use case:** A reviewer only cares about changed code. They hide moved and formatting-only changes, and the outline lists what is left.

## Requirements

- **R1** The filter can hide changed, added, removed, moved and formatting-only changes.
- **R2** Hiding changed also hides [signature changes](../../GLOSSARY.md#signature-changed).
- **R3** A change is hidden only when all of its labels are hidden.
- **R4** A hidden change with shown changes inside it stays as a container without labels.
- **R5** [Uncertain](../../GLOSSARY.md#uncertain), [rename candidate](../../GLOSSARY.md#rename-candidate) and [unanalyzed](../../GLOSSARY.md#unanalyzed) changes are never hidden.
- **R6** The [summary line](../../GLOSSARY.md#summary-line) still counts hidden changes, and ends with how many are hidden: `· 2 hidden`.
- **R7** When every change is hidden, the outline says "All changes are hidden by the filter", what the filter hides and "Clear Filter" ([outline/52](52-clear-outline-filters.md) R2).
- **R8** The outline's filter is remembered and applies to every outline.
- **R9** Changing the outline's filter updates the outline without comparing the file again.
- **R10** While "Mark comment-only changes" is on, the filter can also hide [comment-only](../../GLOSSARY.md#comment-only) changes.
- **R11** The outline's filter is also the [Changes tree](../../GLOSSARY.md#changes-tree)'s filter, so hiding a change type in either place hides it in both.

## References

- [Comment-only changes](11-comment-only-changes.md) (R10)
- [Hide and filter in the Changes tree](../changes-tree/04-hide-and-filter.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Technical specification §10](../../TECHNICAL-SPECIFICATION.md#10-structural-outline)
