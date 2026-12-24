# One color per kind

Status: implemented, 2026-12-24

**Description:** Each [change kind](../../GLOSSARY.md#change-kind) has one color in the whole plugin: the lines in the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), the [labels](../../GLOSSARY.md#label) and counts of the [structural outline](../../GLOSSARY.md#structural-outline), the chips of the [code labels](../../GLOSSARY.md#code-label) and the [label legend](../../GLOSSARY.md#label-legend) all take it from the same key of the color scheme. Label text is made dark or light enough to read. The other colors of the plugin's labels and markers are keys too.

**Use case:** A reviewer sees a violet method in the diff. Its chip is violet, its row in the outline says `moved` in violet, and so does `1 moved` in the summary line, so the color is learned once. `changed` is a blue that reads well on the panel instead of a pale one, and `▲ changed since review` stands apart from it. The reviewer finds the frame around the selected method too strong and changes it on the color settings page, next to the kinds.

## Requirements

- **R1** In the outline, its summary line, the trees' counts and the legend, a label or count of a change kind has the hue of that kind's color key ([outline/41](41-colors-by-kind-of-change.md) R14). `signature changed` and `rename candidate` count as changed, and `renamed` as usages renamed.
- **R2** Every colored or grey text of a row in the outline, the trees and the [merge outline](../merge/07-conflict-marks.md) has a contrast of at least 4.5:1 with the background it is drawn on, the selection's on a selected row included, with and without the focus, in every bundled scheme and whichever theme the IDE has.
- **R3** The notes and counts of code that was extracted or inlined have one color of their own, and those of moved code have the color of the moved kind. A note's kind comes from its fixed start, never from a declaration's name in it.
- **R4** Every other text beside a title, such as the [confidence](../../GLOSSARY.md#confidence), a hidden count, the trees' folded `+N quiet` or the separators, has one secondary grey.
- **R5** In the editors, a chip takes the color of its kind ([outline/43](43-code-label-chips.md) R2) and the scrollbar mark of moved code the hue of the moved kind.
- **R6** By default, moved is violet, the other quiet kinds share one beige, and no quiet kind is blue; grey code only means [reviewed](37-reviewed-code-fades.md). Each kind keeps its own key.
- **R7** `changed since review` ([outline/39](39-changed-since-review.md)) starts with the marker `▲` in the rows and the legend and has a yellow or amber warning color, apart from that of removed, in its counts too. In the outline, a tooltip or an accessible name gives the label without the marker; the trees' rows are the platform's, which reads the drawn text.
- **R8** The page Settings | Editor | Color Scheme | SMART Diff has a second group, "Labels and markers": Extracted or inlined code, Relationship count (the number on a [relationship marker](19-relationship-gutter-marker.md)), Selection frame, Reviewed code, Changed since review, and Usages of rename 1 to 6 ([relationships/06](../relationships/06-refactorings-view.md) R12). Each has a value in the Default, Dark, Darcula and High contrast schemes and a place in the preview.
- **R9** The legend's swatches have a border with a contrast of at least 3:1 with the popup.

## Out of scope

- Keys for the text colors: they follow from the kinds' keys, so a changed kind color changes its labels too.
- The wording of the trees' folded quieter counts.
- The conflict color of the [merge outline](../merge/07-conflict-marks.md), which is the platform's, made readable as R2 says.

## References

- [Details: design and tests](51-one-color-per-kind-details.md)
- [Colors by kind of change](41-colors-by-kind-of-change.md), [code label chips](43-code-label-chips.md), [label legend](20-label-legend.md)
