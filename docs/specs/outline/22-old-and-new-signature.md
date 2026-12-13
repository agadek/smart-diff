# Old and new signature

Status: implemented, 2026-12-08

**Description:** A declaration whose signature changed shows what changed in its row, such as `method applyDiscount(Order, double → BigDecimal)`, in the outline, the Changes tree, the review trees and copied summaries, instead of the new signature alone. A setting turns it off.

**Use case:** A reviewer reads a pull request that changes an API. Today the outline row says `method applyDiscount(Order, BigDecimal)` with a `signature changed` label, and the reviewer has to open the code to see what the signature was. With this feature the row says `method applyDiscount(Order, double → BigDecimal)`, so API changes can be read in the outline without opening the code ([UI idea 2](../../UI-IDEAS.md#2-old-and-new-signature)).

## Requirements

- **R1** "Show old and new signature" in the "Interface" group of the settings page is on by default.
- **R2** While it is on, the row of a matched declaration whose signature changed shows its kind, its name and its parameters with what changed, when the engine reports the old signature.
- **R3** A parameter that is the same on both sides is shown as it is, and a changed parameter as `old → new`.
- **R4** A removed parameter is shown as `−old` and an added one as `+new`.
- **R5** Parameters are aligned by their longest common sequence; a run of removed parameters next to a run of added ones is read as changed parameters, pair by pair, and the rest as removed or added.
- **R6** A row whose old signature is not known shows its title as before.
- **R7** A rename candidate and a declaration that changed kind keep their own `old → new` title.
- **R8** The Changes tree's and the review trees' declaration rows, find in the outline and "Copy Structural Summary" use the same text.
- **R9** Changing the setting updates open outlines and trees without comparing any file again.
- **R10** The row's paths, [reviewed marks](../../GLOSSARY.md#reviewed-mark), selection and caret follow are the same with the setting on and off.
- **R11** With the setting off, the outline, the trees and copied summaries are the same as before this feature.

## Out of scope

- Return types, modifiers and annotations, which the signatures of [declaration matching](../declarations/01-declaration-matching.md) leave out.
- Parameter names, where an engine's signature has only types.
- A separate tooltip for long signatures: a row too long for the outline is shortened by [quieter rows](17-quieter-outline-rows.md), with the full text in its tooltip.

## References

- [Details: design and tests](22-old-and-new-signature-details.md)
- [UI ideas, idea 2](../../UI-IDEAS.md#2-old-and-new-signature)
- [Change labels](../declarations/06-change-labels.md), [rename candidates](../declarations/03-rename-candidates.md), [kind changes](../declarations/04-kind-changes.md)
- [Settings page](../settings/01-settings-page.md) R39
