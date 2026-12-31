# Joined word highlights: details

Status: implemented, 2026-12-31

**Feature:** [Joined word highlights](62-joined-word-highlights.md)

## Design

### Where it plugs in (R4 to R7)

`FilteringDiffViewer.apply` already chooses each change's fragment: the changed runs where declarations/10 R11 applies, else the native one, then the mostly different test of outline/61 on that fragment (R5). After the test, while the viewer highlights by words (R7), `JoinedWords.join` returns the fragment with its inner fragments joined, or the same fragment when nothing joins. By characters the platform splits words, as `test1` to `best2` into `t` to `b` and `1` to `2`, and joining over `est` would light up the whole word. Lines and offsets stay the platform's, so index, next and previous change and the gutter actions do not change (R6). A `KindDiffChange` takes its words from the joined fragment, so the kind colors of outline/41 R10 draw the joined highlights too. Nothing here reads the outline (R4).

The outline's own selection highlights (declarations/10 R17) read the changed runs from the result, not from the viewer's fragments, so they are untouched (R8).

### The join (R1 to R3)

`JoinedWords.join(fragment, oldText, newText)` walks the inner fragments once, in the order they come: the platform's and the changed runs (`ChangedRuns`) are both sorted on both sides. It keeps the last joined fragment open:

1. For the next fragment, it reads the text between the open fragment's end and the next one's start on each side, from the change's start offsets. If either side holds a line break, the open fragment is closed.
2. A fragment that is empty on one side, an insertion or a deletion, is never joined: its empty range can lie after whitespace, and the joined highlight would end there.
3. Otherwise, each side's text with whitespace removed must be empty, one character that is not a word character, or one to 3 word characters in one piece. Whitespace and word characters are those of the changed runs (`CodeCharacters.isSpace` and `isWordCharacter` in `engine.api`, which `HighlightedRuns` uses too, declarations/10 R27): no-break spaces are whitespace, and letters, digits, `_` and combining marks are word characters. When both pass, the open fragment grows to the next fragment's end on both sides (R2); otherwise it is closed and the next one opens.
4. Since the open fragment grows, a row of joinable gaps becomes one fragment in one pass (R3).

A fragment whose ranges do not fit the texts leaves the inner fragments as they are. The result is a new fragment only when something was joined, so an unchanged change keeps its platform fragment.

Thresholds and their reasons:

- One character: brackets, commas, dots and operators are where the native diff most often splits an edit. Two-character operators such as `::` or `->` are left alone, as is a longer unchanged token, which can be the point of the edit.
- 3 letters: covers the short keywords that split edits in the clipboard example (`let`, `mut`, `fn`, `in`, `if`) and one- or two-letter names such as `i` or `x`, without reaching longer names.

### How it fails

Joining only widens highlights inside one change: it can make a highlight cover a small unchanged token, never hide a changed one, so every changed line keeps a highlight (declarations/10 R23).

## Tests

- `JoinedWordsTest`: R1 (a single punctuation gap, a short word, an empty gap, whitespace and no-break spaces join; a 4-letter word, two punctuation characters, a line break, a gap that passes on one side only and an insertion do not), R2 (the joined range on both sides), R3 (a row of gaps becomes one).
- `JoinedWordsViewerTest`: R4 (native highlights joined without an outline; changed runs joined in a Java diff), R5 (a change mostly different only after joining is not mostly different), R6 (lines and order unchanged), R7 (by lines and by characters, nothing joined), R8 (the native side-by-side viewer keeps its fragments).
