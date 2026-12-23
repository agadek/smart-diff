# Quiet changes in the code: details

Status: implemented, 2026-12-23; to be replaced by [colors by kind of change](39-colors-by-kind-of-change.md) (outline/39), which draws each quiet kind in its own color instead of grey

**Feature:** [Quiet changes in the code](36-quiet-changes-in-code.md)

## Design

### Which lines are quiet

`OutlineController.showResult` already builds the [container tree](../../GLOSSARY.md#container-tree) without the filter for [fold quiet declarations](25-fold-quiet-declarations.md). The same tree gives the quiet ranges: `QuietFolds.targets` (the [foldable declarations](../../GLOSSARY.md#foldable-declaration), R5 of outline/25) plus `QuietFolds.importTargets` (the import blocks of an import-only change). A foldable declaration's own labels are all quiet and nothing under it has another label, so its whole range can be grey (R2, R7). Unlike a fold, a declaration of one or two lines counts too.

`QuietLines.of(oldRanges, newRanges, oldText, newText)` marks the lines of those ranges on each side with `LineIndex.mark`, as `HiddenLines` does, and also keeps which lines are blank. `QuietLines.covers(oldStart, oldEnd, newStart, newEnd)` is true when every non-blank line of the change on both sides is marked and at least one line is marked. Blank lines are left out because a native change often takes the empty line before or after a moved method with it.

The tree is built only while the setting is on or folding is on; with both off nothing is built (R10).

### Drawing a change grey

`FilteringDiffViewer.apply` already rebuilds each `SimpleDiffChange` to fade it (outline/04) or to swap its word highlights (declarations/10). A change that `quietLines` covers and that is not faded (R6) is rebuilt as a `QuietDiffChange`, a `SimpleDiffChange` whose `getDiffType()` returns a `QuietDiffType` for the platform's type. The platform's `SimpleDiffChangeUi` reads `getDiffType()` for the line highlighters, the divider polygon and the scrollbar mark, so all three turn grey from the one override (R3, R4). The index, the lines, `isExcluded` and the inner fragments stay, so next and previous change and the gutter's apply and revert actions are as before (R5).

`QuietDiffType` wraps the platform's `TextDiffType`:

- `getColor(editor)`: the base colour turned grey with the same luminance (0.299 R + 0.587 G + 0.114 B), so the fill stays as light or dark as the theme's diff colours (R3).
- `getIgnoredColor(editor)`: the base ignored colour turned grey the same way.
- `getMarkerColor(editor)`: the base marker colour turned grey, or null when the base has none (R4).
- `getName()`: the base name.

One `QuietDiffType` is kept per base type.

The word highlights inside a quiet change keep their colours: they show which tokens differ in a reformatted line.

### The viewer's state

`FilteringDiffViewer.hide(lines, runs, quiet)` takes the quiet lines next to the hidden lines and changed runs, and compares again only when one of them changed. `forgetHidden()` drops them on an edit (R8), and every `hide(HiddenLines.NONE)` call, for the outline turned off, a missing engine or a fallback, passes no quiet lines (R8). The setting is in the controller's display snapshot, so changing it shows the next result's quiet lines without a new comparison (R9).

Only `FilteringDiffViewer` reads the quiet lines, so the native viewers are unchanged (R11).

### Edge cases

- **Ctrl+click append:** the platform offers "append" on a modified change by checking `getDiffType() == TextDiffType.MODIFIED`. A quiet modified change offers only the plain apply arrow. Both sides of a quiet change hold the same code, so appending is not useful there.
- **A change across a quiet and a changed declaration:** its lines are not all quiet, so it keeps its colour (R7).
- **A moved declaration:** the platform shows it as a deletion on the old side and an insertion on the new side; each covers only the moved range, so both turn grey.
- **Light and dark themes:** the grey follows the theme's own diff colours, so it is as visible as the diff's colours are.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R9 | `SmartDiffSettingsTest` default and stored value; `SmartDiffConfigurableTest` page order; `SettingHelpTest` checks the toggle's help like every other |
| R2, R7 | `QuietLinesTest` (pure): marked lines, blank lines, a change with one unmarked line, a change of only blank lines |
| R3, R4 | `QuietDiffTypeTest` (pure): grey of the same luminance for the fill, ignored and marker colours; null marker stays null; one instance per base |
| R2, R3, R5, R6, R8, R9, R10 | `OutlineIntegrationTest`: in the SMART Diff viewer the reformatted method of `Counter.java` is a `QuietDiffChange` and the changed method keeps `MODIFIED`; hiding formatting-only fades it instead; the setting off restores the native type without a new comparison; the outline off leaves no quiet change |
| R11 | Manual check: the native side-by-side viewer shows the same file in its own colours |
