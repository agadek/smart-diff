# Quieter outline rows

Status: implemented, 2026-11-30; R7 amended 2026-12-24

**Description:** Rows of the [structural outline](../../GLOSSARY.md#structural-outline) carry less text: a [relationship](../../GLOSSARY.md#relationship)'s [evidence](../../GLOSSARY.md#evidence) moves from child rows into the row's tooltip, `high` [confidence](../../GLOSSARY.md#confidence) is no longer written on rows, and a row too long for the panel is shortened with `…` instead of scrolling sideways. A setting turns it off.

**Use case:** A reviewer reads the [refactorings view](../../GLOSSARY.md#refactorings-view) of a file with two extractions. Today each has a child row `content  43 of 43 tokens`, every row ends in `high`, and long rows push a horizontal scrollbar. With quieter rows they see one line per refactoring that fits the panel, and hover a row when they want the evidence.

## Requirements

- **R1** "Quieter outline rows" on the settings page is on by default.
- **R2** While it is on, a relationship's evidence is not shown as child rows.
- **R3** The tooltip of a relationship row lists its evidence, one line each, and its confidence.
- **R4** A relationship row whose only children were evidence rows has no expand arrow.
- **R5** Rename usages and other children that are not evidence stay rows.
- **R6** A row does not show `high`, and still shows `medium` and `low`.
- **R7** A row wider than the outline is shortened to fit, first by putting its note on a second line ([outline/53](53-roomier-outline.md) R8), then by shortening its parameter list, then by ending its labels with `…`, and last by ending its title with `…`.
- **R8** A shortened row's tooltip and accessible name hold its full title and labels.
- **R9** Rows are shortened again when the outline is resized.
- **R10** The outline shows no horizontal scrollbar for row text while the setting is on.
- **R11** Label texts and their order are the same as with the setting off.
- **R12** With the setting off, rows, children, labels and scrolling are the same as before this feature.
- **R13** Changing the setting updates open outlines without reopening the diff and without comparing again.

## Out of scope

- Changing which [labels](../../GLOSSARY.md#label) exist or their wording.
- Declaration rows in the Changes tree and the review trees, which share the row renderer.
- The merge outline.

## References

- [Details: design and tests](17-quieter-outline-rows-details.md)
- [Structural outline](01-structural-outline.md), [refactorings view](../relationships/06-refactorings-view.md) R7, R9 and R20, [change labels](../declarations/06-change-labels.md)
- [Settings page](../settings/01-settings-page.md) R31
- [Product scope](../README.md#product-scope) P8
