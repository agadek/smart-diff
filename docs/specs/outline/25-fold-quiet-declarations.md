# Fold quiet declarations

Status: implemented, 2026-12-13; amended with import-only file region changes (R17 to R28), implemented 2026-12-15; amended with the `imports` title (R29), implemented 2026-12-22; R1 and R2 renamed from "quiet" to "minor", implemented 2026-12-24

**Description:** An option folds each [foldable declaration](../../GLOSSARY.md#foldable-declaration), one that was only moved, reformatted, renamed or changed in comments or by a rewrite rule, in both editors of the diff, below its header line. It also folds a [file region](../../GLOSSARY.md#file-region) change that only adds, removes or reorders imports. It is switched per diff window from the change type filter menu, and a setting gives its starting value.

**Use case:** A reviewer reads a pull request diff in which a class was split and half of its methods were moved without a change. The moved methods fill screens of red and green that need no reading. With the option on, each moved method shows only its header line and a placeholder such as `… moved, 14 lines`, so the diff shows the methods that changed and the reviewer can still open any folded one with a click. The same move or rename also changes the imports at the top of each file; with the option on, those lines fold into one line such as `… imports only, 6 lines`.

## Requirements

- **R1** "Fold minor declarations in the code", in the "Interface" group of the settings page after "Show change labels in the code", is off by default.
- **R2** The outline's [change type filter](../../GLOSSARY.md#change-type-filter) menu ends with "Fold Minor Declarations in Code", after "Hide Reviewed" and a separator.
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

- **R17** A file region change is an [import-only change](../../GLOSSARY.md#import-only-change) when it changed at least one part on a side and, on both sides, every changed part lies inside an import block.
- **R18** An import block is a run of the file's top-level import statements with only blank lines and comments between them, from the first line of its first import to the last line of its last import; a file has one block per run.
- **R19** Added, removed, reordered and changed imports, and a changed alias, are import changes; so is a change in a comment or blank line inside an import block.
- **R20** Any other changed part of the file region, such as the package or namespace line, a module docstring, a top-level statement, a comment outside every import block, or a re-export, makes the change not import-only.
- **R21** While the menu entry is on, each import block that holds a changed part of an import-only change is folded in each editor where it exists, in both views of the outline; R7 and R12 to R16 hold for these folds as for the folds of declarations.
- **R22** An import fold keeps the first line of its block and hides the lines after it to the block's last line; the first hidden line keeps its indentation.
- **R23** A block with fewer than two lines after its first line is not folded.
- **R24** The placeholder of an import fold is `… imports only, N lines`, N being the number of hidden lines.
- **R25** A side without import statements has no import fold; the other side still folds.
- **R26** Whether the new code uses an added import does not change the fold.
- **R27** The file region row in the outline keeps its labels; an import-only change adds no label.
- **R28** A language whose engine reports no import statements never folds its file region changes.
- **R29** The file region row of an import-only change is titled `imports` instead of "File region", in the outline, the Changes tree and the review trees.

## Out of scope

- Folding added, removed or changed declarations, and declarations that are only container rows.
- Folding any other file region change, such as package lines, top-level statements and comments.
- A label for import-only changes in the outline, and hiding the file region row.
- Imports through Tree-sitter: C and C++ `#include`, C# `using` and Swift `import`; and imports nested in a declaration or a statement, such as Python's `if TYPE_CHECKING:` block or an import in a function, and PHP `use` lines inside a named namespace, which belong to the namespace declaration.
- The Changes tree and commit messages.
- The unified diff viewer, the merge window and three-sided diffs.
- Remembering which folds the reviewer opened after the diff window closes.

## References

- [Details: design and tests](25-fold-quiet-declarations-details.md)
- [UI idea 4](../../UI-IDEAS.md#4-labels-on-the-code-itself)
- [Labels in the code](24-labels-in-the-code.md), [change type filter](03-change-type-filter.md), [expand to declaration](14-expand-to-declaration.md), [riskiest changes first](23-riskiest-changes-first.md)
- [Settings page](../settings/01-settings-page.md) R42
- [Roadmap: fold changes outside declarations](../../ROADMAP.md#fold-changes-outside-declarations)
