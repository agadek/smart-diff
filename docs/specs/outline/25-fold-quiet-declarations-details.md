# Fold quiet declarations: details

Status: implemented, 2026-12-13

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
