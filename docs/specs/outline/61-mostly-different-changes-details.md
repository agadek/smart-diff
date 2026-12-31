# Mostly different changes without word highlights: details

Status: implemented, 2026-12-31

**Feature:** [Mostly different changes without word highlights](61-mostly-different-changes.md)

## Design

### Where it plugs in (R2, R3, R7 to R10)

`FilteringDiffViewer.apply` already replaces each change's fragment: the changed runs (declarations/10 R11), fading (outline/04 R5) and the kind (outline/41). After those, and only while the viewer highlights by words or characters (R10), it asks `MostlyDifferent.test` about the fragment it would show: the one with the changed runs, or the native one (R2). A faded change is never tested (R8). Nothing here reads the outline, so it works with the outline off or without a result (R9).

A mostly different change whose words are not shown gets its fragment with `null` inner fragments. The platform then draws it as a change without inner differences: full line color, no words (R3). A `KindDiffChange` gets `null` words, which makes `wordsOnly` false, so it is filled with its kind's line color (outline/41 R9). Lines, index and gutter actions are those of the platform's change (R7).

The early return of `apply`, for a viewer with no hidden lines, runs and kinds, now also needs no mostly different change; the test reads the documents' immutable text once per `apply`, taken in a read action, so a document changed since the comparison only makes a fragment fail the bounds check and stay as it is.

### The measure (R1)

`MostlyDifferent.test(fragment, oldText, newText)`:

1. The fragment needs inner fragments (the viewer compared words) and lines on both sides, and one side needs at least `MIN_LINES` = 3 lines. Most changes have one or two lines, so they are decided here, without reading the text.
2. The offsets must lie inside both texts; otherwise false.
3. On each side, it counts the lines of the change that hold a character that is not whitespace; the larger count must be at least 3.
4. On each side, it counts the characters of the change that are not whitespace, and those of them inside an inner fragment's range on that side; the platform's inner fragments do not overlap, so their counts add up. The share is the second over the first; a side with no such character fails.
5. The change is mostly different when both shares are at least `MIN_SHARE` = 0.6.

Thresholds and their reasons:

- 3 lines: a one- or two-line change that is all different, such as a renamed call, is short enough to read with its words, and its highlight is often the whole point.
- 60%: in the clipboard example that prompted this, about two thirds of the code differs on the less changed side. On this repository's last 52 commits (Kotlin, zero-context hunks, a token comparison as an approximation of the viewer's words), 24 of the 230 changes with 3 or more lines on both sides reach 60%, and those checked were real replacements. Both sides must pass, so code added around unchanged code (high on one side, low on the other) keeps its words. A measure on the validation corpus is a follow-up.

### The chip (R4 to R6, R12, R13)

`MostlyDifferentChips` owns one inlay per mostly different change and side, and is a `Disposable` registered with the viewer, which also owns its mouse listeners. A chip is a code label chip: `CodeLabelRenderer` with a `CodeLabelTarget` of no ranges, the chip's text and the `CHANGED` kind, so it looks like the code labels of outline/43. `FilteringDiffViewer.apply` hands the list of mostly different changes it found to the runnable that applies the changes, which places the chips on the event dispatch thread, so the chips always match the changes shown.

A press on a chip toggles its change's key in `FilteringDiffViewer.shownWords` and compares again (R5). A press in the gap before the chip is left to the editor, by the same test code labels use (`CodeLabels.onChip`, outline/43 R5). The key is the change's start and end line on both sides, so a comparison that gives the same lines keeps the choice (R6). Each `apply` keeps only the keys of the mostly different changes it found, so a change that disappears and later comes back at the same lines shows no words. The set is concurrent, since `apply` reads and prunes it on the comparison's thread.

A chip goes after its line with priority -1, below the default 0 of a code label, so the platform draws it after a code label at the same line end (R13). Its fit check (`CodeLabels.fits`, as code labels decide outline/24 R15) starts after the line's text and after every other inlay at the line's end (`CodeLabels.lineEndX`); code labels use the same function, leaving out only their own inlays, so each counts the other. A chip that does not fit is a `CodeLabelBlockRenderer` block inlay above the line instead, indented to the line's first character that is not whitespace (R12). The chips are placed again at each comparison, not when the window is resized, since a click on a chip compares again anyway.

### How it fails

If the document changed under the comparison, a fragment out of bounds is never mostly different and keeps its words. If an inlay cannot be added, the change still has no words but no chip; it is redrawn at the next comparison.

## Tests

- `MostlyDifferentTest`: R1 (each condition on its own: both sides, 3 lines, 60% on each side, blank lines and whitespace left out, no inner fragments, out of bounds, short changes decided without reading the text).
- `MostlyDifferentViewerTest`: R2 and R3 (a rewritten method in the SMART Diff viewer has no words and a line fill, with the outline's kinds and without the outline), R4 and R5 (the chip's text on both sides, a click shows the words and changes the text, a second click hides them, a press in the gap does nothing), R6 (an unrelated comparison keeps the shown words; a key of a change that is gone is forgotten), R7 (lines and order unchanged), R8 (a faded change keeps no chip), R10 (by lines, no chip), R11 (the native side-by-side and unified viewers keep their words), R12 (a narrow editor puts the chips above the line), R13 (a code label comes first and counts in the fit check).
- `CodeLabelsEditorTest`: outline/43 R5 with `CodeLabels.onChip`, now shared.
