# Quiet changes in the code

Status: implemented, 2026-12-23; to be replaced by [colors by kind of change](37-colors-by-kind-of-change.md) (outline/37), which draws each quiet kind in its own color instead of grey

**Description:** In the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer), each change that lies only on [foldable declarations](../../GLOSSARY.md#foldable-declaration), such as a method that was only moved or reformatted, is drawn in grey instead of the diff's blue, green or grey colours, in both editors, between them and on the scrollbar. Changes that hold a behaviour change keep the diff's own colours. A setting turns it off.

**Use case:** A reviewer scrolls through a pull request diff in the SMART Diff viewer. A reformatted method and a moved method are painted as strongly as the method whose logic changed, so the code doesn't show which colour needs reading. With quiet changes in grey, the eye goes to the changed method first, while the moved and reformatted code stays visible and listed in the outline.

## Requirements

- **R1** "Show quiet changes in grey", on the "In the Code" settings page after "Fold quiet declarations in the code", is on by default.
- **R2** While it is on and the outline shows a result, a change of the SMART Diff viewer is quiet when its lines on both sides lie on foldable declarations of the [container tree](../../GLOSSARY.md#container-tree) without the filter, or on an [import-only change](../../GLOSSARY.md#import-only-change)'s import blocks, apart from blank lines, and at least one of its lines lies on one of them.
- **R3** A quiet change is filled, in both editors and in the divider between them, with a grey of the same lightness as the colour the diff would give it.
- **R4** A quiet change's mark on each editor's scrollbar is grey.
- **R5** A quiet change keeps its lines, its order in next and previous change and its gutter actions.
- **R6** A change the [change type filter](../../GLOSSARY.md#change-type-filter) fades ([outline/04](04-smart-diff-viewer.md) R5) is faded, whether it is quiet or not.
- **R7** Lines of a change that is not foldable, such as a declaration with a `changed`, `added` or `removed` label or with such a change inside it, are never drawn grey.
- **R8** Nothing is grey while an edit is compared again, while the outline is off, or while the outline shows no result.
- **R9** Changing the setting updates open diffs without comparing the file again.
- **R10** With the setting off, the SMART Diff viewer draws every change as before this feature.
- **R11** The native side-by-side viewer and the unified viewer draw every change as before this feature.

## Out of scope

- Grey for renamed usages: a usage is a changed line inside a changed declaration, which keeps its colour.
- The native viewers, the merge window and three-sided diffs.
- A colour of its own in the colour scheme settings.

## References

- [Details: design and tests](36-quiet-changes-in-code-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md), [fold quiet declarations](25-fold-quiet-declarations.md)
- [Settings page](../settings/01-settings-page.md) R50
