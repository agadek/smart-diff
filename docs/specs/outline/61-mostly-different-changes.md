# Mostly different changes without word highlights

Status: implemented, 2026-12-31

**Description:** In the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), a change whose code differs almost everywhere, such as a function that was written again, is drawn as one filled block on each side without word highlights. A `mostly different` chip on its first line says why, and clicking it shows the word highlights.

**Use case:** A developer compares the clipboard with a selection: their own function against another version of it that works differently. The diff highlights the changed words on every line, so nearly every token is coloured and the few plain ones are accidental matches, such as `let` or a bracket. With the change drawn as one block, the reader sees at a glance that the two bodies differ and reads them side by side.

## Requirements

- **R1** A change of the SMART Diff viewer is [mostly different](../../GLOSSARY.md#mostly-different-change) when it has lines on both sides, at least 3 lines that are not blank on one side, and on each side its word highlights cover at least 60% of the characters that are not whitespace.
- **R2** The word highlights R1 measures are those the viewer would show without this feature: the [changed runs](../../GLOSSARY.md#changed-run) where [declarations/10](../declarations/10-fine-grained-differencing.md) R11 applies, otherwise the native word highlights.
- **R3** A mostly different change shows no word highlights and is filled with its line color on both sides: its [change kind](../../GLOSSARY.md#change-kind)'s line color while it is colored by kind ([outline/41](41-colors-by-kind-of-change.md)), otherwise the diff's own.
- **R4** The first line of a mostly different change ends with a chip `mostly different · show words` on each side.
- **R5** Clicking the chip, but not the gap before it, shows the change's word highlights as without this feature, and the chip on both sides reads `mostly different · hide words`; clicking it again hides them.
- **R6** Words shown with R5 stay shown when the viewer compares the sides again, as long as the change keeps the same lines on both sides; a comparison without that change forgets them.
- **R7** A mostly different change keeps its lines, its order in next and previous change and its gutter actions.
- **R8** A change the [change type filter](../../GLOSSARY.md#change-type-filter) fades is never mostly different.
- **R9** R1 to R8 apply whether or not the outline is on or shows a result.
- **R10** With the viewer's highlighting set to anything other than words or characters, no change is mostly different.
- **R11** The native side-by-side viewer and the unified viewer show every change as before this feature.
- **R12** A chip that would run past the editor's visible width when a comparison places it goes on a line of its own above the change's first line, indented as that line's code.
- **R13** On a line that also has a [code label](../../GLOSSARY.md#code-label), the chip comes after the label, and the fit checks of R12 and of [outline/24](24-labels-in-the-code.md) R15 each count the other.

## Out of scope

- Joining word highlights that only a bracket, comma or short keyword separates ([outline/62](62-joined-word-highlights.md)).
- Joining neighbouring mostly different changes that one unchanged line, such as a closing brace, separates.
- A one-line summary of a comparison of two snippets, such as the clipboard against a selection.
- A setting to turn the feature off: each change has its own chip.

## References

- [Details: design and tests](61-mostly-different-changes-details.md)
- [Fine-grained differencing](../declarations/10-fine-grained-differencing.md) R11 to R13
- [Colors by kind of change](41-colors-by-kind-of-change.md) R9, R10
- [SMART Diff viewer](04-smart-diff-viewer.md)
