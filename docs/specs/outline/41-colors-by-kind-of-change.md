# Colors by kind of change

Status: implemented, 2026-12-23; R14 to R17 amended 2026-12-24; R18 amended 2026-12-24; R9 and R10 amended 2026-12-28; R28 added 2026-12-30

**Description:** In the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), each change is drawn in the color of its [change kind](../../GLOSSARY.md#change-kind): added, removed, changed, moved, comment-only, rewrite-only, formatting-only or usages renamed. The three kinds that need reading (added, removed, changed) get strong colors; the five quiet kinds get one calmer family close to the editor background, so the reader sees "must read" versus "can skim" before reading which kind it is. Every color is a key of the color scheme, and one number, the word highlight contrast, sets how much a changed word stands out from its line for every kind. This replaces the single grey of [quiet changes in the code](36-quiet-changes-in-code.md).

**Use case:** A reviewer opens a pull request diff in the SMART Diff viewer. A method whose logic changed has its changed code in blue, a new method is green, a removed one red; a moved method is a faint violet and a reformatted one a beige barely off the background. The eye goes to blue, green and red first. When the reviewer finds the dark theme's highlights hard to read, one number in the settings softens every word highlight at once; a link next to it opens the colors.

## Requirements

### The setting

- **R1** "Color changes by kind", on the "In the Code" settings page in the place of outline/36's "Show quiet changes in grey", is on by default. It takes over the stored value of "Show quiet changes in grey", so a user who turned that off finds this off.
- **R2** "[Word highlight contrast](../../GLOSSARY.md#word-highlight-contrast)", indented under "Color changes by kind" and enabled only while it is on, is a whole number of lightness points from 0 to 40, 10 by default.
- **R3** Under "Word highlight contrast", the link "Change colors…" opens Settings | Editor | Color Scheme | SMART Diff.

### Which kind a change is

- **R4** While "Color changes by kind" is on and the outline shows a result, each line of each side has the kind of the innermost row of the [container tree](../../GLOSSARY.md#container-tree) without the filter whose range covers it:
  - a row whose labels are all among `moved`, `usages renamed`, `renamed`, `rewrite-only`, `comment-only` and `formatting-only` is *quiet*, of the highest of its labels in this order: moved, then usages renamed (which `renamed` counts as), then rewrite-only, then comment-only, then formatting-only;
  - a row labelled `added` or `removed` that is one end of a move to or from another file with its body unchanged (`moved unchanged to …`, `moved unchanged from …`) is quiet, of kind moved;
  - an [import-only change](../../GLOSSARY.md#import-only-change)'s import blocks are quiet, of kind formatting-only;
  - a row with `unanalyzed` is *unknown*;
  - a blank line that no row covers is quiet, of kind formatting-only;
  - every other line, including a non-blank one that no row covers, is *must-read*.
- **R5** A change of the SMART Diff viewer is judged by its lines apart from blank lines, or by its blank lines when it has no other line.
- **R6** A change whose judged lines include a must-read line has a kind from its shape: **removed** when it has lines only on the old side, **added** when it has lines only on the new side, **changed** when it has lines on both.
- **R7** Otherwise, a change with an unknown judged line keeps the diff's own colors, and a change whose judged lines are all quiet takes the highest quiet kind among them, in the order of R4.
- **R8** A line that holds a [behaviour change](../../GLOSSARY.md#behaviour-change) is never drawn in a quiet kind's color: a moved declaration with edits inside it is changed, and so is a change across a quiet and a changed declaration.

### How a kind is drawn

- **R9** A change is marked with its kind's line color in the gutter of both editors and in the divider between them. In the editors' text, a change with lines on both sides that has word highlights is not filled: only its word highlights are colored, so the code that did not change keeps the editor background. Where a side has a word that is only an insertion or deletion point, such as the old side of `foo(a)` → `foo(a, b)`, that line shows the diff's insertion marker in the word color and no fill. A line of such a change that shows neither a word highlight nor a marker, such as one whose only edit is a line break or indentation, keeps the fill, so no changed line looks unchanged. Every other change, such as an added or removed block, a formatting-only change or a change without word highlights, is filled with its kind's line color.
- **R10** Each word highlight inside a change (the [changed runs](../../GLOSSARY.md#changed-run), or the diff's own word highlights where there are none) is filled with the kind's word color: the line color moved, in OKLCH, the contrast's number of lightness points (hundredths of L) away from the editor background, lighter on a dark background and darker on a light one, with its chroma multiplied by 1 + contrast / 40 and then reduced until the color fits sRGB. At 0 the word color is the line color. A word highlight across lines is drawn line by line, without line breaks, indentation or space at line ends ([declarations/10](../declarations/10-fine-grained-differencing.md) R34).
- **R11** A formatting-only change has no word highlights.
- **R12** Text keeps its syntax colors on line and word colors: only the background changes.
- **R13** A change's mark on each editor's scrollbar has its kind's word color, for formatting-only too.

### Colors

- **R14** Settings | Editor | Color Scheme has a "SMART Diff" page with a group "Diff by kind of change" of eight background colors: Added, Removed, Changed, Moved, Comment-only, Rewrite-only, Formatting-only and Usages renamed. Its second group is [outline/51](51-one-color-per-kind.md) R8.
- **R15** The page's preview is a short class with one change of each kind, each drawn in its color; clicking a change selects its key.
- **R16** The light scheme (Default, and the schemes based on it such as the New UI's Light), the New UI's dark scheme (Dark) and the classic dark scheme (Darcula), and the schemes based on them, have these line colors by default:

  | Kind | Dark | Darcula | Light |
  | --- | --- | --- | --- |
  | Added | `#0c3b11` | `#053400` | `#c3daad` |
  | Removed | `#5d1f0b` | `#4f1c04` | `#ffc1b7` |
  | Changed | `#0d2f70` | `#081761` | `#b7d2ff` |
  | Moved | `#2a1935` | `#2c1d37` | `#ffe0ff` |
  | Comment-only | `#2d281c` | `#39331f` | `#f3ecdc` |
  | Rewrite-only | `#2d281c` | `#39331f` | `#f3ecdc` |
  | Formatting-only | `#2d281c` | `#39331f` | `#f3ecdc` |
  | Usages renamed | `#2d281c` | `#39331f` | `#f3ecdc` |

  Comment-only, rewrite-only, formatting-only and usages renamed share one beige, since the label names the kind and no quiet kind may look like a changed one; each keeps its own key, so a user can tell them apart by color.

- **R17** The High contrast scheme takes the diff's own colors by default: Added the inserted color, Removed the deleted color and Changed the modified color. Moved is `#3d1a4a` and the other quiet kinds are `#332d17`, so nothing quiet is blue.

### Finding the colors

- **R18** The outline header has "Change Colors…", which opens the Color Scheme page of R14, in its overflow menu right after the settings action ([outline/15](15-compact-outline-header.md) R6).
- **R19** While "Color changes by kind" is on, the [label legend](20-label-legend.md) shows a swatch of the current line color before the entry of each kind (the changed, added and removed row colors and the labels of the quiet kinds), lists the added, removed and changed entries first, then a sub-heading "Can skim" followed by the quiet kinds' entries, and ends with the link "Change colors…", before the documentation link, which opens the Color Scheme page of R14.

### With other features

- **R20** A change the [change type filter](../../GLOSSARY.md#change-type-filter) fades ([outline/04](04-smart-diff-viewer.md) R5) is faded, whatever its kind.
- **R21** The outline's selection frame and detail highlights, and the per-rename colors of usage marks ([relationships/06](../relationships/06-refactorings-view.md) R12), are drawn on top of the kind colors.
- **R22** A change keeps its lines, its order in next and previous change and its gutter actions, Ctrl+click append on a change with lines on both sides included.
- **R23** Changing a color, the contrast or "Color changes by kind" updates open diffs without comparing the file again.
- **R24** While an edit is compared again, the changes on the edited lines show the diff's own colors and every other change keeps its kind until the new result. Nothing is colored by kind while the outline is off, or while the outline shows no result: the diff's own colors show.
- **R25** With "Color changes by kind" off, the SMART Diff viewer draws every change in the diff's own colors, as before outline/36, and the legend shows no swatches.
- **R26** The native side-by-side viewer, the unified viewer, the merge window and three-sided diffs draw every change as before this feature.
- **R27** Each of the eight kinds is also named without color: by its label in the outline, in the code ([outline/24](24-labels-in-the-code.md)) or in the label legend, and by the same words in its color key.

### Shared with Markdown Review

- **R28** The color keys of Added, Removed, Changed and Moved keep the names `SMARTDIFF_KIND_ADDED`, `SMARTDIFF_KIND_REMOVED`, `SMARTDIFF_KIND_CHANGED` and `SMARTDIFF_KIND_MOVED`, since the Markdown Review plugin reads them by name to color its rendered diffs the same way.

## Out of scope

- The unified viewer: added and removed lines share its one editor, and their default colors are told apart only by the pane they are in.
- Kinds for three-sided diffs and the merge window.
- A word color of its own per kind: word colors are computed from the line colors and the contrast.

## References

- [Details: design and tests](41-colors-by-kind-of-change-details.md)
- [Quiet changes in the code](36-quiet-changes-in-code.md), whose grey this replaces
- [SMART Diff viewer](04-smart-diff-viewer.md), [label legend](20-label-legend.md), [compact outline header](15-compact-outline-header.md), [fine-grained differencing](../declarations/10-fine-grained-differencing.md)
- [Settings page](../settings/01-settings-page.md) R54, R55, R56
- [ADR 0003](../../adr/0003-conservative-classification.md)
