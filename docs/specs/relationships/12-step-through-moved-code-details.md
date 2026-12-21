# Step through moved code: details

Status: implemented, 2026-12-21

**Feature:** [Step through moved code](12-step-through-moved-code.md)

## Design

The feature adds no detection. It reads the `CrossFileLink`s that [moves across files](09-moves-across-files-details.md) and [extractions across files](10-extractions-across-files-details.md) already find, puts one per move or extraction in order, and shows them as the platform's own diff chain, `SimpleDiffRequestChain.fromProducers(producers, index)`, through `DiffManager.showDiff`. The diff window that shows a chain already has "Compare Next File" and "Compare Previous File" and a file list named after each producer (R12), so the plugin adds no navigation of its own.

### The chain (R9, R10)

`MovedCodeChain.entries(links)` takes links found from either end and returns one per move or extraction:

- A link's key is its kind, the removed end's file path and range start and the added end's file path and range start. The removed end is the link's own declaration when `removed` is true, and the other one otherwise. Two links with the same key are the two ends of one move or extraction, and the first one found is kept (R9).
- The entries are sorted by the index of the removed end's file in the link's `files`, which is the change set's order, then by the removed end's range start, then by the added end's file index and range start (R10).

`MovedCodeChain.indexOf(entries, link)` finds the entry of a link by its key, so the chain opens at the move or extraction of either end (R3, R7, R8); a link not in the chain opens it at 0.

### The comparisons (R11, R13, R14)

`CompareWithOriginal.showChain(project, entries, index, texts)` makes one `DiffRequestProducer` per entry. `texts` is a `CompareWithOriginal.Texts`, whose `of(link, own)` reads the text of the link's own end when `own` is true and of its other end otherwise, or null when it cannot be read:

- `getName()` is `CompareWithOriginal.title(link)`, such as `findByCustomer: OrderService.java → OrderRepository.java` (R11, R12).
- `process` runs on the diff window's background thread (R13). It asks `texts.of(link, true)` and `texts.of(link, false)` for the texts of the link's own end and of its other end, builds `CompareWithOriginal.sides`, and returns the same `SimpleDiffRequest` that the popup's "Open in Diff Window" built before (R11). When either text is null it throws `DiffRequestProducerException("Cannot read <file>")`, which the diff window shows in place of that comparison only (R14).

The trees' `texts` read each end's side from the file's `Change` through `CrossFileMoveService.sideText(link, own)`: the old side, `beforeRevision`, of the removed end, and the new side, `afterRevision`, of the added end. The outline passes a `texts` that answers its own file's ends from the comparison it shows, so the ranges it found in its documents are cut from the same texts, as in "Compare with Original".

### The outline (R1 to R3, R8)

`CrossFileMoveService.matchedOf(set, own, scope)` returns `Matched(links, chain, own)`: the file's own links, which `linksOf` still returns alone, the chain of the change set, and the index of the diff's own file in it. `CrossFileMoves.chainLinks` gives one link per pair and extraction from its removed end, sorted by `MovedCodeChain.ORDER`, the order of R10; their links are unique already, and their edits are not counted, since the chain shows no notes. `OutlineController` keeps the chain, `crossFileChain`, and the own index with the links for the same result; `movedCodeChain()` gives the chain only while the setting is on and the result is the one it was matched for. Its `texts` answer the ends in the own file from the shown request's texts and the others through `CrossFileMoveService.sideText`.

- `OutlinePanel.compareMovedCodeAction`, "Compare Moved Code", follows "Compare with Original" in the outline row's context menu. It is shown while `crossFileChain` is not empty (R2) and opens the chain at the selected row's first link, or at 0 (R3).
- `CompareWithOriginal.show` takes an optional `openInWindow`. The outline passes one that opens the chain at the popup's link when the chain holds it (R8); without it, or with an empty chain, the button opens the single comparison as before.

### The trees (R4 to R7)

`CompareMovedCodeAction` is in the `SmartDiff.ChangesTree.CopySummary` group after "Copy Refactorings", which `CopySummaryMenus` adds to the trees' context menus (R4, changes-tree/10 R1).

- `MovedCodeSelection.selectedNodes(tree)` gives the selected rows, and `MovedCodeSelection.of(nodes)` their chain. `itemsOf(node)` gives each row's outline rows: a `DeclarationNode` its item, a `SummaryChangeNode` or `ReviewSummaryNode` the items of its `fileSummary`, and any other row those of the rows under it (R5). `MovedCodeChain.linksOf` collects the links of those rows and of the rows under them, and `MovedCodeChain.entries` makes the chain. These are the annotated summaries that the rows show, so the action reads only what is computed already and starts no comparison (R6, R15).
- With exactly one selected row, a `DeclarationNode` whose item has links, the chain opens at its first link (R7).
- `update` runs on the event dispatch thread and calls `MovedCodeSelection.hasLinks(nodes)`, which walks the same rows and stops at the first link it finds.
- Each tree's links share one `files` list, the tree's change set, so their file indices order the chain.

### Settings (R16)

With the setting off the outline has no links and no chain, and the trees' summaries carry no links, so both actions are hidden. `movedCodeChain()` is empty then, so `openInWindowFor` gives no chain to open, and a "Compare with Original" popup that is still open opens only its own comparison from "Open in Diff Window". No setting is added.

### Failure behaviour

A comparison that cannot be read shows its message in the diff window (R14). A failure while opening the diff window is logged as a warning and shows nothing. A file that left the tree since its row was drawn is still compared from the `Change` its link holds.

## Tests

| Requirement | Check |
| --- | --- |
| R9, R10 | `MovedCodeChainTest`: both ends of a move give one entry; a move and an extraction of the same declarations are two; the order follows the removed end's file and place; `indexOf` finds the entry of either end and 0 for a link outside |
| R1, R2, R8 | `MovedCodeChainTest` over `CrossFileMoves.chainLinks`: every pair and extraction of a change set from its removed end, with no edits counted |
| R11 | `MovedCodeChainTest`: each entry's title and sides are those of `CompareWithOriginal` for the link |
| R2, R8, R16 | `OutlineIntegrationTest` through the `crossFileMatcher` seam: no chain with the setting off or for a stale result; this file's ends are read from the shown request's texts; "Open in Diff Window" opens the chain only when it holds the popup's link |
| R5 to R7 | `MovedCodeSelectionTest`: links from a file row, a declaration row and a directory row; one selected declaration row gives the start index |
| R3, R4, R12 to R16 | Manual check: in a project with a commit that moves two methods from `OrderService.java` to `OrderRepository.java` and extracts one into `PriceCalculator.java`, run "Compare Moved Code" from the outline, from the Git log's changes tree and from "Open in Diff Window", step with "Compare Next File" and "Compare Previous File", and turn the setting off |
