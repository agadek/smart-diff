# Fold quiet declarations: details

Status: implemented, 2026-12-13; amended with import-only file region changes (R17 to R28), implemented 2026-12-15; amended with the `imports` title (R29), implemented 2026-12-22; R1 and R2 renamed from "quiet" to "minor", implemented 2026-12-24

**Feature:** [Fold quiet declarations](25-fold-quiet-declarations.md)

## Design

### The window's choice (R1 to R4)

The choice is kept in the diff window's `DiffContext` under `QuietFoldsChoice.FOLD`, as the outline toggle keeps its visibility, so it holds for each file the window shows next. `OutlineController.isFoldingQuietDeclarations` returns the stored choice, or the setting `foldQuietDeclarations` while the window has none (R3, R4). The filter menu's last entry, `FoldQuietDeclarationsAction`, after "Hide Reviewed" and a separator (R2), reads that value and calls `setFoldQuietDeclarations`, which stores the choice and rebuilds the outline from the kept result; the setting is not written (R3). The setting is part of the controller's `DisplaySnapshot`, so applying the settings page rebuilds open outlines without comparing again, and a window with a stored choice keeps it (R4).

### Foldable declarations (R5 to R7, R11)

`OutlineController.showResult` builds the container tree with `OutlineModel.build` from the same result with no hidden change types and "Hide Reviewed" off, in both views (R6, R7), and passes it to `QuietFolds.targets(items)` (pure). It walks the rows depth first and takes each row of kind `CHANGE` with a range that `QuietFolds.foldable` accepts: at least one label, every label in `FOLDABLE_TAGS` (`moved`, `formatting-only`, `comment-only`, `rewrite-only`, `rename candidate`), and every row under it a declaration or file region row with only those labels or none (R5). A rename candidate folds because the header line stays visible with the new name and its code label. A taken row's children are not walked, so nothing inside a folded declaration folds on its own (R11). Comment-only and rewrite-only labels only exist while their marking options are on; otherwise such a row is `changed` and does not fold. A target carries the row's ranges, its labels joined with `, `, and the subject's names on each side, as code labels do.

### The span (R8 to R10)

`QuietFolds.span(text, range, name)` (pure) trims the range's trailing whitespace, finds the header with `CodeLabels.headerOffset` (outline/24 R5), and returns the lines after the header line to the end of the range's last line, starting after the first hidden line's indentation (R8). It returns null when fewer than two lines follow the header line, where a fold would save at most one line (R9). The placeholder is `… <labels>, <n> lines` (R10).

### Adding and removing folds (R12 to R16)

`QuietFolds` keeps the `FoldRegion`s it added. `show(targets)` computes the wanted spans per editor and, in one `runBatchFoldingOperation` per editor, keeps an own region with the same offsets and placeholder, open or closed (R12), removes the other own regions, and adds each missing span with `FoldingModel.addFoldRegion`, closed. The platform refuses a region that overlaps another without nesting and returns null; the declaration then stays unfolded and the other fold is untouched (R13). `clear()` removes only its own regions (R15). Fold regions are not document text, so the document, the line numbers, the markup model and the after-line-end inlays of code labels stay the same (R16); a fold starts on the line after the header, so the code label at the header's line end stays visible. The diff's collapsed unchanged fragments use blank placeholders and are left to the platform; outline/14's `UnchangedFragments` only takes blank-placeholder regions, so it never treats these folds as fragments.

The controller does not clear the folds on a document change or while a new comparison is loading, so the folds stay while the reviewer edits and the next result updates them; the platform moves the regions with the edits (R14). It clears them when the outline is hidden, when a state other than a result or loading is shown, and when it is disposed. A viewer that is not a `TwosideTextDiffViewer` gets no folds.

Platform APIs used (`FoldingModel.addFoldRegion`, `removeFoldRegion`, `runBatchFoldingOperation`, `FoldRegion.isExpanded`, `DiffContext` user data) are public.

### Import-only file region changes (R17 to R28)

**Import blocks.** A provider that can tell import statements apart reports, in `FileRegion.importBlocks`, one range per run of top-level import statements (R18). `PsiDeclarationProvider.importBlocks` groups the file's direct children that `isImport` accepts: statements join one run while only whitespace and comments lie between them, and any other child, such as a package line or a top-level statement, ends the run. The reported block is widened over the whitespace before its first import and after its last, so a changed whitespace token next to an import, such as a line break, lies inside it; the fold itself starts at the first import and ends at the last. Providers whose language has no import statements, and the Tree-sitter, structure view and data format providers, keep the default empty list (R28).

**The check.** `ImportOnly.blocks(changedRuns, oldBlocks, newBlocks, oldBlank, newBlank)` (pure, in `engine/declarations/analysis`) returns the blocks that hold a changed part, or an empty list when the change is not import-only (R17). The change is not import-only when the token comparison did not run for the file region, when it found no changed run, or when a changed run lies on a side outside every block of that side (R20). A run lies inside a block when it starts at or after the block's start and ends at or before the block's end. A run that spans an import and the code next to it is not inside any block, so the case is not import-only; this follows the rule that an unclear case does not fold. A side of a run that covers only whitespace tokens is left out (`oldBlank`, `newBlank`): the comparison can place an added line break next to the imports or at the end of the file, and whitespace is no change of code. A comment between imports lies inside the block (R19).

The engine stores the result in `ChangeNode.importOnlyBlocks`, a list of `RangePair` with the old block as `old` and the new block as `new`, one entry per block and side (R25). The field is empty for every node but a file region node, so every other result is the same as before, and the golden fixtures do not change: they do not print the field. `DeclarationAnalysis.fileRegion` fills it.

**Folding.** `QuietFolds.importTargets(result.fileRegion)` turns `importOnlyBlocks` into `FoldTarget`s with the placeholder labels `imports only` and `importSpan`, which keeps the block's first line and hides the lines after it (R22, R23); the placeholder is `… imports only, N lines` (R24). The controller builds them from the unfiltered result, not from the rows, so the change type filter and "Hide Reviewed" do not change them (R21, R7), and it shows them with the declaration targets in the same `show` call, so a fold that overlaps another is dropped by the same rule (R13) and switching off clears both kinds (R15). The file region row keeps its labels (R27); `OutlineModel.fileRegionTitle` titles it `imports` when `importOnlyBlocks` is not empty and "File region" otherwise (R29). The Changes tree and the review trees build their rows with `OutlineModel.build`, so they take the same title; the merge outline keeps "File region", since its rows come from the merge result, which has no import-only blocks. An added import is folded whether the new code uses it or not (R26): the check reads no declaration.

**Languages.** What counts as an import statement, in each provider:

| Language | Import statements (top level only) | Provider |
| --- | --- | --- |
| Java | The import list: `import` and `import static` | `psi/java/JavaDeclarationProvider` |
| Kotlin | The import list: `import` directives | `KotlinDeclarationProvider` |
| Scala | `import` statements of the file or of its package clause | `ScalaDeclarationProvider` |
| Python | `import` and `from … import` statements, `from __future__` included | `PythonDeclarationProvider` |
| Go | The `import` declarations, single and parenthesized | `GoDeclarationProvider` |
| Rust | `use` items without a visibility modifier; `pub use` and `pub(crate) use` are re-exports (R20) | `RustDeclarationProvider` |
| PHP | `use` imports of classes, functions and constants | `PhpDeclarationProvider` |
| JavaScript and TypeScript | `import` declarations, `import type` included; not `export … from`, not `require()` and not a dynamic `import()` call, the only nested form the languages have | `JavaScriptDeclarationProvider` |

An import inside a declaration, a function or a statement, such as Python's `if TYPE_CHECKING:` block, is not a top-level import and ends a run. The Tree-sitter languages (C#, Swift, C and C++), the structure view fallback, Groovy, SQL, CSS, the data formats and the markup formats report no import statements (R28).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 25 R1 folding quiet declarations is off by default`; `SmartDiffConfigurableTest` `test outline 25 R1 the checkbox is in the Interface group` |
| R2, R3 | `QuietFoldsEditorTest` `test outline 25 R2 R3 the menu entry switches this window only` |
| R4 | `QuietFoldsEditorTest` `test outline 25 R4 the setting updates windows that were not switched, without comparing again` |
| R5, R11 | `QuietFoldsTest` (pure): which labels are foldable, a quiet row with a changed child, nested quiet rows, containers and groups, the names on each side |
| R6, R8 to R10 | `QuietFoldsTest`: the span after a doc comment and annotations, short declarations, a declaration without a name, the placeholder; `QuietFoldsEditorTest` `test outline 25 R6 R8 R10 quiet declarations fold below their header lines` |
| R7, R12 | `QuietFoldsEditorTest` `test outline 25 R7 R12 the filter changes nothing and an opened fold stays open` |
| R13, R15 | `QuietFoldsEditorTest` `test outline 25 R13 R15 another fold that overlaps is left alone`; R15 also in the R2 R3 test |
| R14 | `QuietFoldsEditorTest` `test outline 25 R14 an edit keeps the folds` |
| R16 | `QuietFoldsEditorTest` `test outline 25 R16 the documents and markers are the same with folding on and off` |
| R17, R20 | `ImportOnlyTest` (pure): runs inside blocks, a run outside every block, a run that spans an import and other code, no runs, no token comparison |
| R17 to R20, R25, R28 | `ImportOnlyEngineTest` (Java, Kotlin, Scala, Python, and providers without imports), `GoImportOnlyEngineTest`, `RustImportOnlyEngineTest`, `PhpImportOnlyEngineTest`, `JavaScriptImportOnlyEngineTest`, each `test outline 25 R… …`: the blocks the engine reports for added, removed, reordered and changed imports, none when the package line, a docstring, a top-level statement, a licence header, a `require()` call or a re-export changes too, none for an import nested in another statement or in a named PHP namespace, and a side without imports |
| R21, R7, R12 to R16 | `ImportFoldsEditorTest` `test outline 25 R21 …`: an import fold beside a declaration fold, the filter, an opened fold, an overlapping fold, an edit, the document and markers, switching off |
| R22 to R24 | `QuietFoldsTest` (pure): the span of a block with comments and blank lines, short blocks, the placeholder |
| R25 | `QuietFoldsTest`: a side without blocks; `ImportOnlyTest` |
| R26 | `ImportFoldsEditorTest` `test outline 25 R21 R22 R24 R25 R26 …`: the new side adds `a.G`, which the new code uses (`G used;` in the class), and `a.H`, which nothing uses, and the fold covers both |
| R27, R29 | `ImportOnlyOutlineTest` `test outline 25 R27 R29 the file region row of an import-only change is titled imports and keeps its labels` |
