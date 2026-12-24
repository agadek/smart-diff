# One color per kind: details

Status: implemented, 2026-12-24

**Feature:** [One color per kind](51-one-color-per-kind.md)

## Design

### Text from a line color (R1, R2, R4)

A kind's line color sits behind code, so it is far too faint for text. `ReadableColor.of(color, background, contrast)` keeps its OKLCH hue, doubles its chroma up to 0.16, and searches for the lightness nearest to the background that has the wanted WCAG contrast ratio, reducing the chroma until the color fits sRGB. It is pure and cached.

`LabelColors` applies it with `UIUtil.getTreeBackground()`, since the outline follows the IDE's theme while the keys follow the editor's scheme, and the two can differ. It aims at 6:1, above the 4.5:1 of R2, so a label stays readable on most selected rows. `tagColor(tag)` maps a label to its `changeKind`; `uncertain` and `unanalyzed` have none and take the secondary color.

### Notes and counts (R3, R7)

`CodeLabels.noteKind` reads a note's fixed start, for the chips and the rows alike. `SummaryPart.role` says that a count is of extracted or inlined code or of changes since the review, which are not change labels. `RowLabel.spoken` is the label without the marker, for tooltips and accessible names.

### Keys (R5, R6, R8)

`MarkerColors` holds the keys. They are `TextAttributesKey`s, not `ColorKey`s, because the scheme files registered through `additionalTextAttributes` hold only text attributes; each uses the one attribute it needs, such as the effect color of the selection frame. The defaults, in the files `colorSchemes/SmartDiff*.xml`:

| Key | Default | Dark | Darcula | High contrast |
| --- | --- | --- | --- | --- |
| Extracted or inlined code, background | `#e6dafa` | `#33225a` | `#35245c` | `#3a2070` |
| Relationship count, background | `#6b3fa0` | `#c9a9f5` | `#c9a9f5` | `#d9bfff` |
| Relationship count, foreground | `#ffffff` | `#1e1f22` | `#1e1f22` | `#000000` |
| Selection frame, effect | `#e07b00` | `#f2a03d` | `#f2a03d` | `#ffb000` |
| Reviewed code, foreground | `#9a9da3` | `#6f737a` | `#6f737a` | `#9a9da3` |
| Changed since review, foreground | `#9a5b00` | `#e8a33d` | `#e8a33d` | `#ffb84d` |

The six usage colors are the former palette of relationships/06. The scrollbar mark of moved code and the swatch border (R9) are computed with `ReadableColor` at 3:1, so they need no key. A highlighter made with a key follows a scheme change by itself; the frame reads the scheme when it is made, so a new color shows at the next selection.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R3, R4, R7 | `LabelColorsTest`; `OutlineIntegrationTest` for the summary line; `TreeSummaryTextTest` for the trees |
| R2, R5 | `ReadableColorTest`: each key of each bundled scheme on light and dark panels, and each chip's text on its fill and the fill on its line; `LabelColorsTest` on the current theme |
| R5 | `CodeLabelsTest`, `MovedCodeMarkersTest` |
| R6, R8 | `KindColorsTest`: the defaults, the page's keys and preview, and a value of every key in each scheme file |
| R7, R9 | `LabelLegendTest` |
| R1, R5, R8 | Manual check: the outline, the chips and the color page in the light, dark and High contrast themes |
