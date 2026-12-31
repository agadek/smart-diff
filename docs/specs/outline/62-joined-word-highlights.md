# Joined word highlights

Status: implemented, 2026-12-31

**Description:** In the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), word highlights of one change that only a bracket, a comma or another single character, or a short word such as `let` or `if`, separates are drawn as one highlight, so an edit reads as one mark instead of many small ones.

**Use case:** A reviewer reads a line where `for item in items` became `for entry in entries`. The diff highlights `item` and `items` apart, with the unchanged `in` between them, and the reader has to piece the two back together. With them joined, each side shows one highlight for the edit a person would name.

## Requirements

- **R1** Two word highlights of a change that both cover text on each side, so not an insertion or a deletion, are joined when, on each side, the text between them holds no line break and, apart from whitespace, is empty, one character that is not a letter, a digit or `_`, or one word of at most 3 letters, digits or `_`.
- **R2** A joined highlight covers both highlights and the text between them, on each side.
- **R3** Joining repeats, so a row of highlights each separated as in R1 becomes one highlight.
- **R4** R1 to R3 apply to the [changed runs](../../GLOSSARY.md#changed-run) and to the native word highlights alike, whether or not the outline is on or shows a result.
- **R5** A change is [mostly different](../../GLOSSARY.md#mostly-different-change) ([outline/61](61-mostly-different-changes.md) R1) by its word highlights before they are joined.
- **R6** A joined change keeps its lines, its order in next and previous change and its gutter actions.
- **R7** With the viewer's highlighting set to anything other than words, nothing is joined: by characters, a short gap lies inside a word.
- **R8** The native side-by-side viewer, the unified viewer and the highlights of a selected outline row ([declarations/10](../declarations/10-fine-grained-differencing.md) R17) are as before this feature.

## Out of scope

- Joining across a line break, which [declarations/10](../declarations/10-fine-grained-differencing.md) R34 draws line by line anyway.
- Joining over a longer word, such as an unchanged identifier between two edits.
- A setting to turn it off.

## References

- [Details: design and tests](62-joined-word-highlights-details.md)
- [Fine-grained differencing](../declarations/10-fine-grained-differencing.md) R11, R12
- [Mostly different changes without word highlights](61-mostly-different-changes.md)
