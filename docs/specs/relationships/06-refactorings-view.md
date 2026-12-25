# Refactorings view

Status: implemented, 2026-11-09; R20 implemented with [quieter outline rows](../outline/17-quieter-outline-rows.md), 2026-11-30; R21 implemented 2026-12-22; R22 implemented 2026-12-25

**Description:** A second view of the [structural outline](../../GLOSSARY.md#structural-outline) that lists the [relationships](../../GLOSSARY.md#relationship) of a file, such as renames, moves, extractions and inlinings, before the remaining changes.

**Use case:** A reviewer opens a large refactoring commit. The refactorings view shows `rename total → sum, 12 usages`, `extracted describeItems` and `moved parse` first, so they can check those quickly and spend their time on the changes left over.

## Requirements

- **R1** A toolbar button in the outline switches between the container tree and the [refactorings view](../../GLOSSARY.md#refactorings-view); from [outline/32](../outline/32-outline-filter-and-view-switcher.md) it is a dropdown that names the view, and the relationship kind filter is a section of the outline's one filter menu.
- **R2** The choice is remembered as a setting, and the container tree is the default.
- **R3** The refactorings view has one row per relationship, with its kinds and both names.
- **R4** A rename with grouped usages is one row, and its usages are listed under it.
- **R5** Changes in no relationship are listed under `Other changes`, as the container tree shows them.
- **R6** Every change the container tree shows is in the refactorings view, as a relationship row or under `Other changes`.
- **R7** A row shows its [confidence](../../GLOSSARY.md#confidence) as a word, never as a percentage.
- **R8** A medium-confidence relationship shows as a [candidate](../../GLOSSARY.md#candidate), and a low-confidence one as a possible link under both its declarations.
- **R9** A row shows its [evidence](../../GLOSSARY.md#evidence) when expanded.
- **R10** Selecting a row frames both declarations and every grouped usage.
- **R11** A declaration row that is absent on one side says `not present` on that side.
- **R12** Each rename has its own theme-safe highlight colour for its usages in both editors, from a palette of 6 that repeats, each a key of the color scheme ([outline/51](../outline/51-one-color-per-kind.md) R8).
- **R13** The [change type filter](../../GLOSSARY.md#change-type-filter) works in both views.
- **R14** The [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter) hides relationships by kind, and a relationship row is hidden when all of its kinds are hidden.
- **R15** A relationship never hides an [uncertain](../../GLOSSARY.md#uncertain), [unanalyzed](../../GLOSSARY.md#unanalyzed) or changed declaration, which keeps its labels and notes in `Other changes` beside the relationship row.
- **R16** A file with no relationships shows `No refactorings found` under `Refactorings` and then `Other changes`.
- **R17** The [summary line](../../GLOSSARY.md#summary-line) is the same in both views.
- **R18** The [outline toggle](../../GLOSSARY.md#outline-toggle) and the native diff work as before in both views.
- **R19** *(retired 2026-12-22: the relationship kind filter is a section of the outline's one filter menu and has no button of its own, [outline/32](../outline/32-outline-filter-and-view-switcher.md) R1)* The [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter)'s toolbar button has its own icon, so it is never mistaken for the [change type filter](../../GLOSSARY.md#change-type-filter)'s button.
- **R20** While "Quieter outline rows" is on, R7 and R9 work as [quieter outline rows](../outline/17-quieter-outline-rows.md) defines: `high` is not shown and the evidence is in the row's tooltip.
- **R21** A grouped usage's row names the [declaration](../../GLOSSARY.md#declaration) that holds the usage on the new side and its line, such as `greeting()  line 19`, and does not repeat the symbol it resolves to.
- **R22** A declaration labelled only `usages renamed` is listed only as usages under its renames' rows, not again under `Other changes`, when every rename whose usages it holds is shown with high or medium confidence; marking such a rename's row reviewed marks the declaration too. When one of those renames is hidden or low, the declaration stays under `Other changes`.

## Out of scope

- The refactorings view in the merge outline and the Changes tree.
- Relationships across files.
- A colour swatch in the row itself; the row's kind and confidence stay text.

## References

- [Details: design and tests](06-refactorings-view-details.md)
- [Structural relationships plan §10](../../STRUCTURAL-RELATIONSHIPS.md#10-viewer)
- [ADR 0008](../../adr/0008-relationships-are-the-source-of-truth-for-pairing.md)
- [Structural outline](../outline/01-structural-outline.md)
- [Relationship model](02-relationship-model.md)
- [Rename grouping](04-rename-grouping.md)
- [Inlining detection](05-inlining-detection.md)
