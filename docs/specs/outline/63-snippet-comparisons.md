# Snippet comparisons

Status: implemented, 2026-12-31

**Description:** When the SMART Diff viewer compares two pieces of code that are not versions of one file, such as a selection against the clipboard, and each side holds one declaration, the outline pairs the two whatever their names, and its summary line says first whether the parameters and the code are the same.

**Use case:** A developer pastes an alternative to their function from a chat and compares it with the clipboard to see whether it does the same thing. The clipboard holds `parse_config_alt` and the selection `parse_config`. Today the outline shows one function removed and another added, and the code is covered in highlights. With this feature the outline shows one row, `function parse_config_alt → parse_config`, and its summary line starts with `same parameters · code changed`.

## Requirements

- **R1** A snippet comparison is a two-sided comparison in the SMART Diff viewer that is not of two versions of one file, such as a comparison with the clipboard or Compare Files. Two versions of one file are a diff of a version control change or of a pull request, a diff with a version control revision on one side, such as Compare with Revision or Compare with Branch, and a diff whose two sides are of one file that is not the clipboard's, such as Local History.
- **R2** In a snippet comparison where each side has exactly one top-level declaration, the two are of the same [kind](../../GLOSSARY.md#kind) and no other rule paired them, they are paired as a [rename candidate](../../GLOSSARY.md#rename-candidate) with the score of the rename floor, which the default confidence policy calls medium.
- **R3** In a snippet comparison where the only top-level declaration of each side has a parameter list ([old and new signature](22-old-and-new-signature.md)) and is matched to the other's, the summary line starts with `same parameters` or `parameters changed`, then `same code`, `formatting only` or `code changed`, before its counts.
- **R4** `same code` means the code of the two declarations, return type included, is the same apart from their names; a changed return type with the same parameters reads `same parameters · code changed`.
- **R5** A diff of two versions of one file (R1), a side with no or several top-level declarations, and the Changes tree's and review trees' summaries are as before this feature.

## Out of scope

- Local History of a deleted file, whose old side names no file: it counts as a snippet comparison.
- Return types, which the signatures leave out.
- Pairing declarations of different kinds, or one declaration against several.
- A summary for a lone pair without parameters, such as two classes: their rows already say what changed inside them.

## References

- [Details: design and tests](63-snippet-comparisons-details.md)
- [Rename candidates](../declarations/03-rename-candidates.md)
- [Mostly different changes without word highlights](61-mostly-different-changes.md)
- [Joined word highlights](62-joined-word-highlights.md)
