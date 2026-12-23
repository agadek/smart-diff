# Colors by kind of change: details

Status: proposed, 2026-12-23

**Feature:** [Colors by kind of change](37-colors-by-kind-of-change.md)

## Design

This feature replaces outline/36's mechanism rather than adding a second one: `QuietLines` becomes `KindLines`, `QuietDiffType` becomes `KindDiffType` and `QuietDiffChange` becomes `KindDiffChange`, each in the same place in the flow.

### The setting (R1 to R3)

The stored field stays `SettingsState.quietChangesInCode` (default `true`), so the value saved by outline/36's checkbox carries over without a migration step (R1); its accessor is renamed `colorChangesByKind`. A new field `wordHighlightContrast: Int = 10` is read through a clamp to 0..40, so a hand-edited value out of range can't break drawing (R2). Both are display-only: no new comparison.

On the "In the Code" page, the toggle "Color changes by kind" replaces "Show quiet changes in grey" in the same row ([settings/01](../settings/01-settings-page.md) R50). Under it, indented and `enabledIf` the toggle: a `spinner(0..40)` labelled "Word highlight contrast:" with the suffix "lightness points" (settings/01 R51), and an `ActionLink` "Change colors…" (settings/01 R52) that opens Settings | Editor | Color Scheme | SMART Diff with `ShowSettingsUtil.showSettingsDialog` and the page's configurable id, through an opener replaceable in tests as `OpenSmartDiffSettingsAction.settingsOpener` is.

Help texts (settings/02, settings/03):

- "Color changes by kind", on: "Draws each change in the SMART Diff viewer in the color of its kind: added, removed, changed, moved, comment-only, rewrite-only, formatting-only or usages renamed. Changed, added and removed code is strong; the quiet kinds are faint. A change type the outline's filter hides is still faded." Off: "The SMART Diff viewer draws every change in the diff colors, as before this feature." Example: the preview text of R14, small, in the current theme.
- "Word highlight contrast": "How much lighter (dark theme) or darker (light theme) a changed word is than its line. Higher is easier to spot; above 10, text on highlights can get hard to read in dark themes." Example: one changed line at the current value.

### Line kinds (R4)

`KindLines.of(items, fileRegion, oldText, newText)` walks the container tree without the filter, the same tree outline/36 used, outermost rows first, and for each row of kind `CHANGE` or `FILE_REGION` with a range writes the row's line kind on every line of its range in a per-side `ByteArray` (one byte per line), so an inner row overwrites the rows around it. The row's line kind is:

- `QUIET(k)` when all its labels are in `FOLDABLE_TAGS ∪ {USAGES_RENAMED}` without `RENAME_CANDIDATE`, with `k` the highest of its labels by `QuietKind` order: `MOVED` > `USAGES_RENAMED` (also for `RENAMED`) > `REWRITE_ONLY` > `COMMENT_ONLY` > `FORMATTING_ONLY`;
- `UNKNOWN` when it has `UNANALYZED`;
- `MUST_READ` otherwise, a row without labels and a `rename candidate` row included: a rename candidate is a [behaviour change](../../GLOSSARY.md#behaviour-change) whose pairing may be wrong ([ADR 0003](../../adr/0003-conservative-classification.md)), which outline/36 drew grey.

Then each import-only block (`QuietFolds.importTargets`) writes `QUIET(FORMATTING_ONLY)` on its lines. Lines that no row covers stay `MUST_READ` (the byte's zero value). Blank lines are kept in a separate `BitSet`, as `QuietLines` does.

Unlike outline/36's foldable test, a quiet row needn't have only quiet rows under it: those rows overwrite its lines with their own kinds, which keeps R7 per line.

### A change's kind (R5 to R7)

`KindLines.kindOf(oldStart, oldEnd, newStart, newEnd)` reads the non-blank lines of the change on both sides:

1. any `MUST_READ` line, or no non-blank line at all: `REMOVED` when the new side is empty, `ADDED` when the old side is empty, else `CHANGED` (R5);
2. else any `UNKNOWN` line: null, the diff's own colors (R6);
3. else the highest `QUIET` kind among the lines (R6).

`KindLines.NONE` gives null for every change (R23).

### Drawing (R8 to R12)

`FilteringDiffViewer.apply` already rebuilds each `SimpleDiffChange` to fade it or to swap in the changed runs. A change that is not faded and whose `kindOf` is not null is rebuilt as a `KindDiffChange(index, fragment, isExcluded, isSkipped, kind, words)`, where `words` is the change's inner fragments (the changed runs or the native ones) and the fragment passed to the platform is the same `LineFragment` with an empty, non-null inner fragment list. With a non-null list the platform draws the lines in their "ignored" style and draws no word highlights of its own (`SimpleDiffChangeUi.createHighlighter` and `installHighlighter`).

`KindDiffChange.diffType` is the `KindDiffType` of its kind:

- `getColor(editor)` and `getIgnoredColor(editor)`: the kind's line color from `editor.colorsScheme` (R8). The divider polygon reads `getColor` too.
- `getMarkerColor(editor)`: the kind's word color (R12).
- `getName()`: the kind's key name.

`FilteringDiffViewer.createUi(change)` returns a `KindDiffChangeUi` for a `KindDiffChange`. After `super.installHighlighter`, it adds one `DiffDrawUtil.createInlineHighlighter` per word, on each side, with a `KindDiffType` whose `getColor` is the word color, to the protected `myHighlighters`, so they are removed with the change's other highlighters (R9). For `FORMATTING_ONLY` it adds none (R10). Inline highlighters set only a background, so syntax colors stay (R11); outline selection frames, detail highlights and usage marks sit on higher layers and stay on top (R20).

`isSkipped` changes keep the platform's `SimpleDiffChange`, so faded changes look as before (R19); `index`, lines and `isExcluded` are kept, so next and previous change and the gutter actions are unchanged (R21). As in outline/36, a modified change no longer offers Ctrl+click append, since the platform checks `getDiffType() == TextDiffType.MODIFIED`.

### Word colors (R9)

`WordColor.of(line: Color, background: Color, contrast: Int): Color`, pure, cached per triple:

1. Convert `line` and `background` from sRGB to OKLab (Ottosson's matrices, with the sRGB transfer function), and `line` to OKLCH.
2. `L' = L + contrast / 100` when the background's OKLab L < 0.5, else `L − contrast / 100`, clamped to 0..1.
3. `C' = C × (1 + contrast / 40)`, same hue.
4. If `(L', C', h)` is outside sRGB, binary-search C in `[0, C']` for 24 steps for the largest in-gamut chroma.
5. Convert back, round to 8-bit, keep `line`'s alpha. At contrast 0 the result is `line` itself.

The playground of the UX design (section 5, `word()`) is the reference: `WordColorTest` checks the design's table at contrast 10 within 1 per channel.

### Color keys (R13 to R16)

Eight `TextAttributesKey`s, `SMARTDIFF_KIND_ADDED` … `SMARTDIFF_KIND_USAGES_RENAMED`, in a `KindColors` object; only `backgroundColor` is read. `SmartDiffColorSettingsPage : ColorSettingsPage` (registered as `colorSettingsPage`) is named "SMART Diff", lists them as `AttributesDescriptor("Diff by kind of change//Added", …)` and so on, has no highlighter of its own (`PlainSyntaxHighlighter`), and its demo text is a short Java class with one change of each kind, each wrapped in its tag from `getAdditionalHighlightingTagToDescriptorMap` (R14).

Defaults come from `additionalTextAttributes` files: `colorSchemes/SmartDiffDefault.xml` for scheme `Default` (light column of R15), `colorSchemes/SmartDiffDarcula.xml` for `Darcula` (dark column), which schemes based on them inherit, and `colorSchemes/SmartDiffHighContrast.xml` for `High contrast`, where each key names `baseAttributes`: `DIFF_INSERTED` for Added, `DIFF_DELETED` for Removed, `DIFF_MODIFIED` for the rest (R16). The UX design's checks of text contrast and color distances (B6 of the acceptance criteria) are for these defaults at contrast 10.

### Finding the colors (R17, R18)

One name everywhere: the action is "Change Colors…", in title case as IDE actions are, and the links of R3 and R18 say the same words, "Change colors…", in sentence case as links are.

`OpenColorSettingsAction`, a `DumbAwareAction` "Change Colors…" with the tooltip "Change SMART Diff colors" and the icon `AllIcons.Actions.Colors`, goes into the compact header's overflow group right after `OpenSmartDiffSettingsAction` ([outline/15](15-compact-outline-header.md) R6 lists it) and into the classic toolbar group right after it ([outline/10](10-outline-settings-button.md) R12), so it is reachable whichever header shows and whether or not the legend is on (R17). It is enabled in every outline state, as the settings action is.

`LabelLegend.entries` gains, per entry, an optional `KindColors` key: the row colors of changed, added and removed and the labels `moved`, `usages renamed`, `renamed`, `rewrite-only`, `comment-only` and `formatting-only`. While the setting is on, the panel draws a 10×10 swatch of the key's current background color from `EditorColorsManager.getInstance().globalScheme` before the label, lists the added, removed and changed entries first, then a "Can skim" sub-heading followed by the quiet kinds' entries, and adds the `HyperlinkLabel` "Change colors…" before "More in the documentation" (R18; [outline/20](20-label-legend.md) R13). The legend is built when it opens, so it shows the current colors.

### Updates (R22 to R25)

The display snapshot of `OutlineController` holds `colorChangesByKind` and `wordHighlightContrast`. `FilteringDiffViewer.hide(lines, runs, kinds)` replaces outline/36's quiet lines with the kind lines and compares the platform diff again (`rediff`, not the SMART Diff engine) only when one of them changed; the contrast is passed with the kind lines, so changing it re-installs the highlighters. A listener on `EditorColorsManager.TOPIC` and on the scheme's color changes (`EditorColorsListener`, also fired after the Color Scheme page applies) calls `rediff` on open SMART Diff viewers with kind lines, since highlighters keep the colors they were made with (R22). `forgetHidden()` and every `hide(HiddenLines.NONE)` pass `KindLines.NONE` (R23). With the setting off no kind lines are built (R24). Only `FilteringDiffViewer` reads them (R25).

### Edge cases

- **A change of only blank lines:** has no non-blank line, so it is colored by its shape (R5), as outline/36 left it in the diff's colors.
- **Excluded changes** (partial commit): the platform draws them with their own excluded style in the gutter; the line color stays the kind's.
- **The editor's background** is read from `editor.colorsScheme.defaultBackground` each time a highlighter is made, so a per-editor scheme is respected.
- **Ignoring whitespace in the diff settings:** the platform may still produce inner fragments with whitespace-only parts; they are words like any other.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R2 | `SmartDiffSettingsTest`: defaults, the outline/36 value carried over, the contrast clamped; `SmartDiffConfigurableTest`: order and indentation on "In the Code", the spinner enabled only while the toggle is on; `SettingHelpTest` as for every setting |
| R3, R17 | `SmartDiffConfigurableTest` and `OutlineIntegrationTest`: the link, the overflow menu entry and the classic toolbar button call the replaceable opener with the color page |
| R4 to R7 | `KindLinesTest` (pure): innermost row wins, label order, `renamed` as usages renamed, `rename candidate` as must-read, import blocks, unanalyzed, uncovered lines, blank lines, a change across a quiet and a changed row, a moved row with a changed row inside |
| R8, R10, R12 | `KindDiffTypeTest` (pure): line color for fill and ignored, word color for the marker, one instance per kind |
| R9 | `WordColorTest` (pure): the UX design's table at 10 within 1 per channel, contrast 0 is the line color, lighter on dark and darker on light, always in sRGB, a few contrasts from 0 to 40 |
| R13, R14, R15, R16 | `KindColorsTest`: the page lists eight keys, its demo text has one tag per key, the Default and Darcula schemes give the table's colors, High contrast gives the diff colors |
| R18, R24 | `LabelLegendTest`: swatches and order while on, none while off, the link |
| R8 to R11, R19, R21 to R24 | `OutlineIntegrationTest`: in the SMART Diff viewer a moved, a reformatted and a changed method of a fixture are `KindDiffChange`s of their kinds with word highlighters in the word color; a hidden change type fades instead; a new contrast and the setting off redraw without a new comparison; the outline off leaves no kind |
| R20, R25 | Manual check: selection frame and usage marks on top; the native and unified viewers in their own colors |

Manual check (C5 of the acceptance criteria): screenshots of a fixture with every kind in the default light and dark themes, the Color Scheme page, the "In the Code" page and the legend.

## Decisions

- `renamed` rows take the usages renamed color (R4): a confirmed rename. Accepted by the product owner and the UX designer, 2026-12-23.
- `rename candidate` rows are must-read (R4, R7): the glossary counts a rename candidate as a behaviour change, so a quiet color would break R7. This changes outline/36, which drew them grey. From the UX designer's review, 2026-12-23.
- Import-only blocks take formatting-only (R4), the color closest to outline/36's grey. Accepted by the product owner, 2026-12-23.
