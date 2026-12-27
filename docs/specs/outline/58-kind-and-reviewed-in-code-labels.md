# Kind of change and reviewed mark in code labels

Status: implemented, 2026-12-27

**Description:** The [declaration](../../GLOSSARY.md#declaration) the outline's selection frame is on gets a [code label](../../GLOSSARY.md#code-label) with all its [labels](../../GLOSSARY.md#label), `changed`, `signature changed`, `added` and `removed` included, so the framed code always says what kind of change it is. Each declaration with the [reviewed mark](../../GLOSSARY.md#reviewed-mark) gets a grey `reviewed` chip on its header line, so faded code also says in words that it was reviewed.

**Use case:** A reviewer selects a section of a changelog in the outline. The frame covers the whole section, one word in it is highlighted, and nothing in the editors says whether the section was added or changed; with its kind in a chip on the header line, such as `### Added  changed`, the frame says it. Later the reviewer scrolls the side-by-side diff and sees some methods in grey: with a `reviewed` chip on each one's header line they know the grey means reviewed, not unchanged or quiet.

## Requirements

- **R1** While the selection frame is on a declaration, from selecting its row ([outline/01](01-structural-outline.md) R25) or from following moved code ([outline/42](42-follow-moved-code.md)), its code label shows all its labels and then its note, in the outline's wording and order, `changed`, `signature changed`, `added` and `removed` included, so a declaration whose only label is `changed` gets the code label `changed`.
- **R2** When the frame moves to another declaration or goes away, the declaration's code label goes back to that of [outline/24](24-labels-in-the-code.md) R2 to R4, or to none.
- **R3** Each declaration row of the [container tree](../../GLOSSARY.md#container-tree) that the [change type filter](../../GLOSSARY.md#change-type-filter) shows and that has the reviewed mark ([outline/12](12-reviewed-marks.md) R4, R5) gets a `reviewed` chip after its code label, or alone at the end of its header line when it has no code label. Taking the mark off removes the chip.
- **R4** The `reviewed` chip is drawn as a code label chip ([outline/43](43-code-label-chips.md) R1) in the tint of the quiet kinds, whatever the declaration's kind. Its words are not cut by outline/24 R7.
- **R5** The chip's tooltip ends its text with `reviewed` when the declaration has that chip, and, while the declaration is framed, gives all its labels in full (outline/43 R4).
- **R6** Everything else stays as outline/24 and outline/43 set it: where the label goes, one label per line (outline/24 R6, decided among the declarations that show something), a label and `reviewed` chip that do not fit going together on a line of their own (outline/24 R15), the tint of the label, a click selecting the row, and "Show change labels in the editors" turning both off.

## Out of scope

- The `review later` flag and the `changed since review` warning in the code.
- Code labels in the unified diff viewer and the merge window.

## References

- [Details: design and tests](58-kind-and-reviewed-in-code-labels-details.md)
- [Labels in the code](24-labels-in-the-code.md), whose R2 and R4 this amends for the framed declaration and the reviewed mark
- [Code labels as chips](43-code-label-chips.md), [reviewed code fades](37-reviewed-code-fades.md), [reviewed marks](12-reviewed-marks.md)
