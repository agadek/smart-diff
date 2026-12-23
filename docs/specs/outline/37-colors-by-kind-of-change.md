# Colors by kind of change

Status: proposed, 2026-12-23

**Description:** In the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), each change is drawn in the color of its [change kind](../../GLOSSARY.md#change-kind): added, removed, changed, moved, comment-only, rewrite-only, formatting-only or usages renamed. The three kinds that need reading (added, removed, changed) get strong colors; the five quiet kinds get one calmer family close to the editor background, so the reader sees "must read" versus "can skim" before reading which kind it is. Every color is a key of the color scheme, and one number, the word highlight contrast, sets how much a changed word stands out from its line for every kind. This replaces the single grey of [quiet changes in the code](36-quiet-changes-in-code.md).

**Use case:** A reviewer opens a pull request diff in the SMART Diff viewer. A method whose logic changed is blue, a new method green, a removed one red; a moved method is a faint violet and a reformatted one barely off the background. The eye goes to blue, green and red first. When the reviewer finds the dark theme's highlights hard to read, one number in the settings softens every word highlight at once; a link next to it opens the colors.

## Requirements

### The setting

- **R1** "Color changes by kind", on the "In the Code" settings page in the place of outline/36's "Show quiet changes in grey", is on by default. It takes over the stored value of "Show quiet changes in grey", so a user who turned that off finds this off.
- **R2** "[Word highlight contrast](../../GLOSSARY.md#word-highlight-contrast)", indented under "Color changes by kind" and enabled only while it is on, is a whole number of lightness points from 0 to 40, 10 by default.
- **R3** Under "Word highlight contrast", the link "Change colors…" opens Settings | Editor | Color Scheme | SMART Diff.

### Which kind a change is

- **R4** While "Color changes by kind" is on and the outline shows a result, each line of each side has the kind of the innermost row of the [container tree](../../GLOSSARY.md#container-tree) without the filter whose range covers it:
  - a row whose labels are all among `moved`, `usages renamed`, `renamed`, `rewrite-only`, `comment-only` and `formatting-only` is *quiet*, of the highest of its labels in this order: moved, then usages renamed (which `renamed` counts as), then rewrite-only, then comment-only, then formatting-only;
  - an [import-only change](../../GLOSSARY.md#import-only-change)'s import blocks are quiet, of kind formatting-only;
  - a row with `unanalyzed` is *unknown*;
  - every other line, including one that no row covers, is *must-read*.
- **R5** A change of the SMART Diff viewer whose lines, apart from blank lines, include a must-read line has a kind from its shape: **removed** when it has lines only on the old side, **added** when it has lines only on the new side, **changed** when it has lines on both. A change of only blank lines has a kind from its shape too.
- **R6** Otherwise, a change with an unknown line keeps the diff's own colors, and a change whose lines are all quiet takes the highest quiet kind among them, in the order of R4.
- **R7** A line that holds a [behaviour change](../../GLOSSARY.md#behaviour-change) is never drawn in a quiet kind's color: a moved declaration with edits inside it is changed, and so is a change across a quiet and a changed declaration.

### How a kind is drawn

- **R8** A change is filled with its kind's line color in both editors and in the divider between them, whether or not it has word highlights.
- **R9** Each word highlight inside a change (the [changed runs](../../GLOSSARY.md#changed-run), or the diff's own word highlights where there are none) is filled with the kind's word color: the line color moved, in OKLCH, the contrast's number of lightness points (hundredths of L) away from the editor background, lighter on a dark background and darker on a light one, with its chroma multiplied by 1 + contrast / 40 and then reduced until the color fits sRGB. At 0 the word color is the line color.
- **R10** A formatting-only change has no word highlights.
- **R11** Text keeps its syntax colors on line and word colors: only the background changes.
- **R12** A change's mark on each editor's scrollbar has its kind's word color, for formatting-only too.

### Colors

- **R13** Settings | Editor | Color Scheme has a "SMART Diff" page with a group "Diff by kind of change" of eight background colors: Added, Removed, Changed, Moved, Comment-only, Rewrite-only, Formatting-only and Usages renamed.
- **R14** The page's preview is a short class with one change of each kind, each drawn in its color; clicking a change selects its key.
- **R15** The default light scheme, the default dark scheme and the schemes based on them have these line colors by default:

  | Kind | Dark | Light |
  | --- | --- | --- |
  | Added | `#0c3b11` | `#c3daad` |
  | Removed | `#5d1f0b` | `#ffc1b7` |
  | Changed | `#0d2f70` | `#b7d2ff` |
  | Moved | `#291832` | `#ffe0ff` |
  | Comment-only | `#2e1c00` | `#e4eab0` |
  | Rewrite-only | `#003042` | `#c2e1ed` |
  | Formatting-only | `#272727` | `#f6f6f6` |
  | Usages renamed | `#3e1416` | `#f2dfd3` |

- **R16** The High contrast scheme takes the diff's own colors by default: Added the inserted color, Removed the deleted color, and every other kind the modified color.

### Finding the colors

- **R17** The outline header has "Change Colors…", which opens the Color Scheme page of R13: while the [compact outline header](15-compact-outline-header.md) is on, in its overflow menu right after the settings action; while it is off, as a toolbar button with a palette icon right after the Settings button ([outline/10](10-outline-settings-button.md)).
- **R18** While "Color changes by kind" is on, the [label legend](20-label-legend.md) shows a swatch of the current line color before the entry of each kind (the changed, added and removed row colors and the labels of the quiet kinds), lists the added, removed and changed entries first, then a sub-heading "Can skim" followed by the quiet kinds' entries, and ends with the link "Change colors…", before the documentation link, which opens the Color Scheme page of R13.

### With other features

- **R19** A change the [change type filter](../../GLOSSARY.md#change-type-filter) fades ([outline/04](04-smart-diff-viewer.md) R5) is faded, whatever its kind.
- **R20** The outline's selection frame and detail highlights, and the per-rename colors of usage marks ([relationships/06](../relationships/06-refactorings-view.md) R12), are drawn on top of the kind colors.
- **R21** A change keeps its lines, its order in next and previous change and its gutter actions.
- **R22** Changing a color, the contrast or "Color changes by kind" updates open diffs without comparing the file again.
- **R23** Nothing is colored by kind while an edit is compared again, while the outline is off, or while the outline shows no result: the diff's own colors show.
- **R24** With "Color changes by kind" off, the SMART Diff viewer draws every change in the diff's own colors, as before outline/36, and the legend shows no swatches.
- **R25** The native side-by-side viewer, the unified viewer, the merge window and three-sided diffs draw every change as before this feature.

## Out of scope

- The unified viewer: added and removed lines share its one editor, and their default colors are told apart only by the pane they are in.
- Kinds for three-sided diffs and the merge window.
- A word color of its own per kind: word colors are computed from the line colors and the contrast.

## References

- [Details: design and tests](37-colors-by-kind-of-change-details.md)
- [Quiet changes in the code](36-quiet-changes-in-code.md), whose grey this replaces
- [SMART Diff viewer](04-smart-diff-viewer.md), [label legend](20-label-legend.md), [compact outline header](15-compact-outline-header.md), [fine-grained differencing](../declarations/10-fine-grained-differencing.md)
- [Settings page](../settings/01-settings-page.md) R50, R51, R52
- [ADR 0003](../../adr/0003-conservative-classification.md)
