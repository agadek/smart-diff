# Labels in the code: details

Status: implemented, 2026-12-13

**Feature:** [Labels in the code](24-labels-in-the-code.md)

## Design

### Where it plugs in (R2, R10, R11, R14)

`OutlineController.showResult` builds the shown rows and then calls `CodeLabels.show(targets)`, as it does for `MovedCodeMarkers`. The targets come from the container tree's rows: in the container tree they are the shown rows; in the refactorings view the controller builds the container tree with `OutlineModel.build` from the same result and the same filter and adds the cross-file notes with `CrossFileMoves.annotate`, so both views show the same code labels (R10). The order of the rows does not matter, since each label sits at its own line, so the riskiest-first order (outline/23) is not applied for them.

The controller clears the code labels where it clears the moved-code markers: when the outline is hidden, when a document changes (R11), when a state other than a result is shown and when it is disposed. The setting is part of the controller's `DisplaySnapshot`, so applying the settings page rebuilds open outlines from the kept result without comparing again (R14).

### Targets (R2 to R7)

`CodeLabels.targets(items)` (pure) walks the rows depth first, in the order the container tree lists them, and takes each row of kind `CHANGE`. Its text is `CodeLabels.text(item)`: the row's tags without `CHANGED`, `SIGNATURE_CHANGED`, `ADDED` and `REMOVED` (`OutlineModel.COLORED_TAGS`, the labels the diff colours already show), then its `note`, joined with `, ` (R3, R4). The row's `confidence` and `reviewed` flag are not used. A row with an empty text has no target (R2), which leaves out containers shown only for their children. A text longer than 80 characters is cut to its first 79 characters and `…` (R7); 80 characters keep a label on one screen line next to a typical declaration header.

A target is `CodeLabelTarget(oldStart, newStart, text)`, from the row's `oldRange` and `newRange` starts, each null when the row has no range on that side (R5). `CodeLabels.show` maps each start to its line and keeps the first target per line and side (R6).

### Drawing (R5, R8, R9, R12, R13)

Each label is an after-line-end inlay, `editor.inlayModel.addAfterLineEndElement(lineEndOffset, true, CodeLabelRenderer(text))`, at the end offset of the start's line (R5). An inlay is not document text, so it cannot be selected, copied or edited, and the document and the line numbers stay the same (R8). `CodeLabelRenderer` is an `EditorCustomElementRenderer`: its width is the text's width in the editor's plain font plus a gap of two spaces' width before it; it paints the text in the foreground of the scheme's `DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND` attributes, or the scheme's line-number colour when that is not set, so it follows the theme (R9), with the editor's own font, so it scales with the editor on high-density screens. Inlays take no part in the markup model, so the gutter icons, the scrollbar marks and the diff highlights stay the same (R12). With the setting off `CodeLabels.clear()` disposes every inlay it added and adds none (R13). A viewer that is not a `TwosideTextDiffViewer` gets no labels.

Platform APIs used (`InlayModel.addAfterLineEndElement`, `EditorCustomElementRenderer`, `DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND`) are public.

## Tests

| Requirement | Check |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 24 R1 labels in the code are on by default`; `SmartDiffConfigurableTest` `test outline 24 R1 the checkbox is in the Interface group` |
| R2 to R4, R7 | `CodeLabelsTest` (pure): a moved and a formatting-only row get labels, a changed or added row does not, a moved and changed row shows only `moved`, a note follows the labels, a container shown for its children gets none, a reviewed row leaves out `reviewed`, a long text is cut |
| R5, R6 | `CodeLabelsTest`: targets keep both sides' starts and a removed row keeps only the old one; `CodeLabelsEditorTest` `test outline 24 R5 R6 the label ends the first line on each side` |
| R8, R12 | `CodeLabelsEditorTest` `test outline 24 R8 R12 the label is an inlay and leaves the text and markers alone` |
| R10 | `CodeLabelsEditorTest` `test outline 24 R10 the refactorings view shows the same labels` |
| R11 | `CodeLabelsEditorTest` `test outline 24 R11 an edit removes the labels` |
| R13, R14 | `CodeLabelsEditorTest` `test outline 24 R13 R14 the setting off removes the labels without comparing again` |
| R9 | Manual check: the README demo diff in the light and dark themes and at 200 % scale |
