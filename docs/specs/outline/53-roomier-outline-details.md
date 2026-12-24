# A roomier outline: details

Status: implemented, 2026-12-24

**Feature:** [A roomier outline](53-roomier-outline.md)

## Design

### One header (R1)

The classic header, its toolbar and the stored value `compactOutlineHeader` are gone; a stored `false` of an earlier version is ignored. `OutlinePanel` builds one `header` with its `toolbar` (place `SmartDiffOutline`) and `summary`.

### What was not analyzed (R2, R3)

`OutlinePanel.headerSummary` turns the summary part `N unanalyzed` into `N not analyzed`; `SummaryLabel` draws it in the link color and `notAnalyzedBounds()` asks the HTML view where it is, for the click and the hand cursor, as for "Show all" ([outline/52](52-clear-outline-filters-details.md)). The summary's text and accessible name keep `N unanalyzed`, the word of the rows and the trees. `goToUnanalyzed()` selects the "Unanalyzed" group or the first unanalyzed row; when neither has a row, `OutlineController.showEverything()` closes the find field and clears the filter, and it looks again. From the keyboard, the group is a row like any other.

### One line below the rows (R4 to R6)

`OutlinePanel.updateStatusLine` keeps the parts that always show (progress, comment counts, the absent side) apart from the key hints. `StatusHints.fit` drops hints from the end until the caller says the text fits the panel's width, and `? keys` goes last, because it opens the list of the others. `renderStatusLine()` runs again when the width changes. `absence` is a text of the status line, so the line also shows with review navigation off while the selected change is on one side only.

While the end-of-review panel is up, `renderStatusLine()` hides the line; a message of `showStatusMessage` shows for its time.

### Hidden changes at the end (R7)

`OutlineController.nothingLeft()` also holds when every shown change row is done and `mentionHiddenUnreviewed` is on. `EndOfReview.hidden` is a `HiddenChanges` with the label of each change that no shown row stands for and that is neither reviewed nor flagged; a change with several labels counts once, by the one `SummaryOrder` puts first. With several kinds the sentence lists them, such as `3 changes are hidden and not reviewed: 1 added, 2 moved`. "Show Them" is left out when neither the filter nor the find field can hide rows. The panel follows the find field too: `updateEndOfReview()` runs on each change of its text.

While hidden changes are left, the panel's title names no progress, so the header has `R/N reviewed` unless the toolbar does ([outline/52](52-clear-outline-filters.md) R11). With a next file to go on to, or with "Mention hidden unreviewed changes…" off, the one-line message stays.

The panel's title and sentence wrap, and each link has a row of its own, so the panel fits an outline 200 px wide.

### The second line (R8, R9)

`RowLabel.isNote` marks a label that says what a row is related to: extracted, inlined and moved notes, and usages. When the renderer finds that a row does not fit, it takes the notes out of the first line and puts them in `secondLine`, drawn in the small label font under the first, from the title's start, which on a reviewed row is after the check mark. The first line is then shortened as before if it still does not fit ([outline/17](17-quieter-outline-rows.md) R7). The tree's fixed row height is off, and the renderer gives the first line `JBUI.CurrentTheme.Tree.rowHeight()`, the height the tree had, so one-line rows are as high as before. The [reviewed mark](../../GLOSSARY.md#reviewed-mark) and the comment mark stay on the first line, and the second one may use the comment mark's room.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `OutlineIntegrationTest` `test outline 15 R2 R6 R7 the compact header's buttons and overflow menu`; `SmartDiffConfigurableTest` for the page without the checkbox |
| R2, R3 | `HeaderSummaryTest` `outline 53 R2 the unanalyzed count is a link`; `OutlineIntegrationTest` `test a partial comparison shows its rows and links to what was not analyzed` and `test outline 15 R9 and outline 53 R2 the usage note stays under the summary and nothing else does` |
| R4 | `EndOfReviewTest` `outline 53 R4 the status line leaves out hints that have no room`; `OutlineIntegrationTest` `test outline 16 R12 R13 the status line shows progress and shortcuts` |
| R5 | `OutlineIntegrationTest` `test outline 53 R5 the status line says which side a change is absent from` |
| R6, R7 | `EndOfReviewTest` `outline 53 R7 the hidden changes are named by kind`; `OutlineIntegrationTest` `test outline 53 R6 R7 the end of the shown changes names the hidden ones` |
| R8, R9 | `OutlineIntegrationTest` `test outline 53 R8 R9 a long row has what it is related to on a second line` |

Manual check: in light and dark themes, an outline 200 px wide with an extracted method, a hidden formatting-only change and some unanalyzed source shows the second line, the link and the end-of-review panel uncut.
