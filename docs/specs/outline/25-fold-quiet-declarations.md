# Fold quiet declarations

Status: implemented, 2026-12-13

**Description:** An option folds each [foldable declaration](../../GLOSSARY.md#foldable-declaration), one that was only moved, reformatted, renamed or changed in comments or by a rewrite rule, in both editors of the diff, below its header line. It is switched per diff window from the change type filter menu, and a setting gives its starting value.

**Use case:** A reviewer reads a pull request diff in which a class was split and half of its methods were moved without a change. The moved methods fill screens of red and green that need no reading. With the option on, each moved method shows only its header line and a placeholder such as `… moved, 14 lines`, so the diff shows the methods that changed and the reviewer can still open any folded one with a click.

## Requirements

- **R1** "Fold quiet declarations in the code", in the "Interface" group of the settings page after "Show change labels in the code", is off by default.
- **R2** The outline's [change type filter](../../GLOSSARY.md#change-type-filter) menu ends with "Fold Quiet Declarations in Code", after "Hide Reviewed" and a separator.
- **R3** In a new diff window the menu entry starts from the setting; switching it changes that diff window only, for each file the window shows after it, and leaves the setting as it is.
- **R4** Changing the setting updates the open diff windows whose menu entry was not switched, without comparing again.
- **R5** A declaration is foldable when its row in the [container tree](../../GLOSSARY.md#container-tree) has at least one of the labels `moved`, `formatting-only`, `comment-only`, `rewrite-only` and `rename candidate`, no other label, and no declaration row under it with another label.
- **R6** While the menu entry is on, each foldable declaration is folded in each editor where it has a range, in both views of the outline.
- **R7** The change type filter and "Hide Reviewed" do not change which declarations are folded.
- **R8** A fold keeps the declaration's header line, the line that ends with its [code label](../../GLOSSARY.md#code-label), and hides the lines after it to the last line of the declaration; the first hidden line keeps its indentation.
- **R9** A declaration with fewer than two lines after its header line is not folded.
- **R10** The fold's placeholder shows the row's labels and the number of hidden lines, such as `… moved, 14 lines`.
- **R11** No declaration inside a folded declaration has a fold of its own.
- **R12** A fold opens with a click on its placeholder or with the editor's expand actions, as any code fold, and stays open when the outline shows the next result with the same declaration range.
- **R13** Where a fold would overlap a fold of the diff, such as a collapsed unchanged fragment, or a fold the reviewer made, without containing it, the declaration is not folded, and the other fold stays as it is.
- **R14** An edit in either editor keeps the folds until the next comparison shows its result; hiding the outline removes them.
- **R15** Switching the menu entry off removes every fold this feature added and no other fold, so the editors are as before this feature.
- **R16** The document, the line numbers, the code labels, the [relationship markers](../../GLOSSARY.md#relationship-marker), the [moved-code markers](../../GLOSSARY.md#moved-code-marker) and the diff's own highlights are the same with the menu entry on and off.

## Out of scope

- Folding added, removed or changed declarations, and declarations that are only container rows.
- The unified diff viewer, the merge window and three-sided diffs.
- Remembering which folds the reviewer opened after the diff window closes.

## References

- [Details: design and tests](25-fold-quiet-declarations-details.md)
- [UI idea 4](../../UI-IDEAS.md#4-labels-on-the-code-itself)
- [Labels in the code](24-labels-in-the-code.md), [change type filter](03-change-type-filter.md), [expand to declaration](14-expand-to-declaration.md), [riskiest changes first](23-riskiest-changes-first.md)
- [Settings page](../settings/01-settings-page.md) R42
