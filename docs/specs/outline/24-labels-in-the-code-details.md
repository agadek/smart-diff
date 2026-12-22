# Labels in the code: details

Status: implemented, 2026-12-13; R15 implemented 2026-12-22

**Feature:** [Labels in the code](24-labels-in-the-code.md)

## Design

### Where it plugs in (R2, R10, R11, R14)

`OutlineController.showResult` builds the shown rows and then calls `CodeLabels.show(targets)`, as it does for `MovedCodeMarkers`. The targets come from the container tree's rows: in the container tree they are the shown rows before the riskiest-first order (outline/23); in the refactorings view the controller builds the container tree with `OutlineModel.build` from the same result and the same filter and adds the cross-file notes with `CrossFileMoves.annotate`, so both views show the same code labels (R10). Both use the file order, so the label a line keeps under R6 is the same in both views and with "List behaviour changes first" on or off.

The controller clears the code labels where it clears the moved-code markers: when the outline is hidden, when a document changes (R11), when a state other than a result is shown and when it is disposed. The setting is part of the controller's `DisplaySnapshot`, so applying the settings page rebuilds open outlines from the kept result without comparing again (R14).

### Targets (R2 to R7)

`CodeLabels.targets(items)` (pure) walks the rows depth first, in the order the container tree lists them, and takes each row of kind `CHANGE`. Its text is `CodeLabels.text(item)`: the row's tags without `CHANGED`, `SIGNATURE_CHANGED`, `ADDED` and `REMOVED` (`OutlineModel.COLORED_TAGS`, the labels the diff colours already show), then its `note`, joined with `, ` (R3, R4). The row's `confidence` and `reviewed` flag are not used. A row with an empty text has no target (R2), which leaves out containers shown only for their children. A text longer than 80 characters is cut to its first 79 characters and `…` (R7); 80 characters keep a label on one screen line next to a typical declaration header.

A target is `CodeLabelTarget(oldRange, newRange, text, oldName, newName)`, from the row's ranges, each null when the row has no range on that side, and the names of its change node's subject: `newName` is the declaration's name, and `oldName` is the name it was renamed from, or the same name. A row without a declaration subject has null names.

### The header line (R5)

For PSI languages a declaration's range starts at its doc comment or its first annotation, so the range's first line is often not the header. `CodeLabels.headerOffset(text, range, name)` (pure) finds the first whole-word occurrence of the name in the range outside comments: `/* */` comments, `//` comments, and lines that start with `#` (Python comments, Rust and C# attributes and directives) or `--` (SQL comments) are skipped, so a doc comment that names the declaration does not count. A word is letters, digits, `_` and `$`. An annotation line without the name is passed over; an annotation on the header's own line, as in `@Test fun lists()`, keeps the header's line. Without a name, or when the name is not found, it returns the range's start. Strings are not parsed: a name inside a string in an annotation above the header would be taken, which is rare and leaves the label one line high. `CodeLabels.show` maps each target's offset on a side to its line and keeps the first target per line and side (R6).

### Drawing (R5, R8, R9, R12, R13)

Each label is an after-line-end inlay, `editor.inlayModel.addAfterLineEndElement(lineEndOffset, true, CodeLabelRenderer(text))`, at the end offset of the header line (R5). An inlay is not document text, so it cannot be selected, copied or edited, and the document and the line numbers stay the same (R8). `CodeLabelRenderer` is an `EditorCustomElementRenderer`: its width is the text's width in the editor's plain font plus a gap of two spaces' width before it; it paints the text in the foreground of the scheme's `DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND` attributes, or the scheme's line-number colour when that is not set, so it follows the theme (R9), with the editor's own font, so it scales with the editor on high-density screens. Inlays take no part in the markup model, so the gutter icons, the scrollbar marks and the diff highlights stay the same (R12). With the setting off `CodeLabels.clear()` disposes every inlay it added and adds none (R13). A viewer that is not a `TwosideTextDiffViewer` gets no labels.

### Narrow editors (R15)

Side-by-side panes are often narrower than a header line and its label, so an after-line-end label would be cut off at the editor's edge, such as `rename cand`. When `CodeLabels.add` places a label it compares the x of the header line's end (`editor.offsetToXY(lineEnd).x`) plus the label's width with the width of the editor's visible area (`CodeLabels.fits`). A label that fits stays an after-line-end inlay; one that does not becomes a block inlay above the header line, `addBlockElement(lineStart, false, true, 0, CodeLabelBlockRenderer(text, indent))`, drawn with the same font and colour and indented by the x of the line's first non-whitespace character, so it reads as part of that declaration. Horizontal scrolling does not change the choice, since it compares against the visible width from the line's start. `CodeLabels` listens to each editor's visible area while labels are shown and places them again when its width changes, so a widened pane brings the labels back after their lines; a height or scroll change does nothing. An editor that is not laid out yet has a visible width of 0 and keeps every label after its line. `clear()` removes the listeners with the inlays.

Removing or adding a label can change an editor's visible area, which fires the width listener while `CodeLabels` is still replacing the labels. Before 2026-12-22 that call came back into `show` and `clear` while `clear` was iterating its inlay list: the iteration failed with a `ConcurrentModificationException` and the labels being replaced stayed beside the new ones, so every label showed twice. `CodeLabels` now ignores a call that comes back while it is updating, removes its width listeners before it disposes the inlays, and disposes a copy of the list.

Platform APIs used (`InlayModel.addAfterLineEndElement`, `InlayModel.addBlockElement`, `VisibleAreaListener`, `EditorCustomElementRenderer`, `DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND`) are public.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 24 R1 labels in the code are on by default`; `SmartDiffConfigurableTest` `test outline 24 R1 the checkbox is in the Interface group` |
| R2 to R4, R7 | `CodeLabelsTest` (pure): a moved and a formatting-only row get labels, a changed or added row does not, a moved and changed row shows only `moved`, a note follows the labels, a container shown for its children gets none, a reviewed row leaves out `reviewed`, a long text is cut |
| R5, R6 | `CodeLabelsTest`: targets keep both sides' ranges and names, a removed row keeps only the old range; the header line skips Javadoc, KDoc, annotations, Python decorators and comments, Rust attributes, and matches whole words only; the range's start without a name or a match; `CodeLabelsEditorTest` `test outline 24 R5 R6 the label ends the header line on each side`, with an annotated method and a method with a doc comment that names it and an annotation |
| R8, R12 | `CodeLabelsEditorTest` `test outline 24 R8 R12 the label is an inlay and leaves the text and markers alone` |
| R10 | `CodeLabelsEditorTest` `test outline 24 R10 the refactorings view shows the same labels` |
| R11 | `CodeLabelsEditorTest` `test outline 24 R11 an edit removes the labels` |
| R13, R14 | `CodeLabelsEditorTest` `test outline 24 R13 R14 the setting off removes the labels without comparing again` |
| R15 | `CodeLabelsTest` `test outline 24 R15 a label that runs past the visible width goes above its line`; `CodeLabelsEditorTest` `test outline 24 R6 R15 placing the labels again while they are removed shows each label once`; manual check: a side-by-side diff at laptop width shows `rename candidate` above `displayName()`, and widening the window moves it back after the line |
| R9 | Manual check: the README demo diff in the light and dark themes and at 200 % scale |
