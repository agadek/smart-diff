# Quieter outline rows: details

Status: implemented, 2026-11-30

**Feature:** [Quieter outline rows](17-quieter-outline-rows.md)

## Design

### Evidence (R2 to R5)

`RefactoringsModel` builds each relationship row with `children = usages + evidence`, where `evidence(relationship)` gives `ItemKind.EVIDENCE` rows (`name  a → b`, `content  43 of 43 tokens`, `container  …`, `position  …`, `kind  …`). With the setting on, the model passes the evidence lines to the row as a new `OutlineItem.evidence: List<String>` field and leaves them out of `children` (R2). The row has children only when it has usages, so a row with only evidence is a leaf and the tree shows no expand arrow (R4); usage rows stay (R5). The `No refactorings` placeholder row is also `ItemKind.EVIDENCE` but is not a relationship child, so it is unaffected.

The tree's tooltip (the renderer's tooltip, which `JTree.getToolTipText(MouseEvent)` asks for; the tree is registered with the `ToolTipManager` while the setting is on, because setting a null tree-level tooltip unregisters it) shows, for a relationship row, an HTML block: the full title and labels, then the heading "Evidence" and one line per evidence string, then `confidence high|medium|low` (R3). The row's accessible name gets the same text without HTML, one line each. The renderer overrides the accessible context's `getAccessibleName`, because a colored component ignores a name set on it.

The tree-level tooltip that `OutlinePanel` sets for the structure-view fallback (`tree.toolTipText = structureViewTooltip(...)`) stays the fallback: `JTree.getToolTipText(MouseEvent)` returns the row tooltip when the pointer is over a row that has one, and otherwise the tree-level text, so a structure-view outline still says where it came from when hovered outside a row. Rows from the structure-view fallback have no relationships, so the two never compete for the same row.

### Confidence (R6)

`appendItem` writes `item.confidence` as a grey label. The outline's renderer passes a flag `quiet` to `appendItem`; with it, `Confidence.HIGH` is not written and `MEDIUM` and `LOW` are, as today (R6). The title prefixes `candidate` and `possible` from `titleWithConfidence` stay. The Changes tree calls `appendItem` without the flag, so its rows are unchanged.

### Shortening (R7 to R10)

The outline's `Renderer` measures the row with the tree's font metrics against the visible width: `scrollPane.viewport.width`, without a scrollbar drawn over it, minus the row's indent (`tree.getPathBounds(path).x`). Asking for the bounds of a row whose size is not cached draws that row once more, so a flag makes that inner call measure the whole row instead of asking again. When the full text fits, it is drawn as today. Otherwise `RowShortener.shorten(title, labels, fits)` (pure, unit-tested with a fake width function) tries in order (R7):

1. Shorten the title's parameter list: `applyDiscount(Order,BigDecimal)` → `applyDiscount(Order,…)` → `applyDiscount(…)`. Generic arguments and the name are never cut. With several parameter lists in a title, the last one is shortened first.
2. Cut the label text from the end and add `…`, keeping at least the first label, whole; a single label is never cut.
3. Cut the title from the end and add `…` when nothing else fits.

The full text goes into the tooltip and the accessible name (R8). The tree's `scrollableTracksViewportWidth` is true while the setting is on, so the viewport never scrolls sideways (R10), and a resize of the viewport invalidates the tree's cached row sizes so rows are measured again (R9). `treeDidChange()` keeps the cached sizes, so a `ComponentListener` on the viewport and the vertical scrollbar calls `BasicTreeUI.setLeftChildIndent` with the unchanged value, once per new width, which drops them. With nothing to scroll sideways, a horizontal scroll over the outline changes nothing ([outline/08](08-wheel-steps-through-rows.md) R9).

Label separators stay `, ` and labels keep their order (R11).

### Setting (R1, R12, R13)

`SettingsState.quieterOutlineRows = true`, checkbox "Quieter outline rows" in the "Interface" group (settings/01 R31). The setting is read when the outline model is built and by the renderer; a settings change rebuilds the shown model from the kept result, as the change type filter does, with no comparison (R13). With it off, `RefactoringsModel` builds `children = usages + evidence`, the renderer draws `high`, and `scrollableTracksViewportWidth` is false, exactly as today (R12).

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 17 R1 quieter rows are on by default`; `SmartDiffConfigurableTest` `test outline 17 R1 the quieter rows checkbox is in the Interface group and is stored` |
| R2, R4, R5 | `RefactoringsModelTest` `test outline 17 R2 R4 R5 evidence leaves the children and usages stay`: an extraction row has no children and carries its evidence; a rename with usages keeps its usage rows |
| R3, R8 | `OutlineIntegrationTest` `test outline 17 R3 R8 the tooltip holds the evidence, confidence and full text` |
| R6 | `OutlineModelTest` `test outline 17 R6 high is left out and medium and low stay`: render into a `SimpleColoredComponent` and read its fragments |
| R7 | `RowShortenerTest`: parameters first, then labels, then title; generics and names kept |
| R9, R10 | `OutlineIntegrationTest` `test outline 17 R9 R10 rows fit after a resize and no horizontal scrollbar shows` |
| R11 | `OutlineModelTest` `test outline 17 R11 labels keep their text and order` |
| R12 | `RefactoringsModelTest` and `OutlineIntegrationTest` `test outline 17 R12 with the setting off rows are unchanged`; `RefactoringsScreenshotTest` keeps today's screenshots for the setting off; `OutlineWheelTest` `test a horizontal or shift wheel scroll does not change the selection` runs with the setting off |
| R13 | `OutlineIntegrationTest` `test outline 17 R13 switching the setting does not compare again` |

Manual check: the README demo diff in the refactorings view fits a 400 px outline, hovering an extraction shows its evidence.
