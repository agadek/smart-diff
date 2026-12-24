# Relationship gutter marker

Status: implemented, 2026-12-01; R3 amended 2026-12-24

**Description:** Each [declaration](../../GLOSSARY.md#declaration) that takes part in a [relationship](../../GLOSSARY.md#relationship) the outline lists gets one [relationship marker](../../GLOSSARY.md#relationship-marker) in each editor's gutter, which shows how many relationships it has and opens a list of them. It replaces the separate [moved-code marker](../../GLOSSARY.md#moved-code-marker) for that declaration. A setting turns it off.

**Use case:** A reviewer reads a method that was moved, had code extracted from it and had a usage renamed. Today only the move has a gutter icon, and the other relationships are found in the outline. With the relationship marker the method's first line shows one icon with `3`; clicking it lists the three relationships, and choosing one jumps to the other end.

## Requirements

- **R1** "Group relationship markers in the editor gutter" on the settings page is on by default.
- **R2** While it is on, each declaration that the shown view lists in a move, rename with usages, [kind change](../../GLOSSARY.md#kind-change), [extraction](../../GLOSSARY.md#extraction), [inlining](../../GLOSSARY.md#inlining) or [code move](../../GLOSSARY.md#code-move) has one relationship marker on each side where it exists, at the first line of its range there.
- **R3** A declaration with a relationship marker has no separate moved-code marker, and declarations that start on the same line share one marker ([outline/54](54-one-key-per-action.md) R13).
- **R4** A relationship marker of a declaration with two or more relationships shows their number.
- **R5** The marker's tooltip lists its relationships, one line each, with the wording of the [refactorings view](../../GLOSSARY.md#refactorings-view) rows.
- **R6** Clicking the marker of a declaration with one relationship does what clicking a moved-code marker does, for that relationship's row.
- **R7** Clicking the marker of a declaration with two or more relationships opens a list of them, and choosing one selects its row in the outline's current view and scrolls the other editor to it.
- **R8** Relationships that the [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter) hides in the refactorings view, or the [change type filter](../../GLOSSARY.md#change-type-filter) in the [container tree](../../GLOSSARY.md#container-tree), are not counted or listed, and a declaration left with none has no marker.
- **R9** Scrollbar marks stay as [moved-code markers](13-moved-code-markers.md) define them.
- **R10** The marker is readable in light and dark themes and on high-density screens.
- **R11** With "Mark moved code in the editors" off, no relationship marker shows.
- **R12** Gutter icons that the platform's diff adds are unchanged.
- **R13** With the setting off, the editors are the same as before this feature.
- **R14** Changing the setting updates open diffs without comparing again.
- **R15** In the container tree, a relationship's row is its code move's row, the row of the declaration at its other end, or else the marked declaration's own row, and a declaration whose row the tree does not list has no marker.
- **R16** The statements of a code move keep their moved-code marker, which is at the statements and not at a declaration.

## Out of scope

- The platform's own gutter and divider icons, such as the apply and revert arrows.
- New relationship kinds or changes to how relationships are found.
- The merge window and three-sided diffs.

## References

- [Details: design and tests](19-relationship-gutter-marker-details.md)
- [Moved-code markers](13-moved-code-markers.md), [refactorings view](../relationships/06-refactorings-view.md), [relationship model](../relationships/02-relationship-model.md)
- [Settings page](../settings/01-settings-page.md) R20 and R33
