# Clear outline filters and counts: details

Status: implemented, 2026-12-24

**Feature:** [Clear outline filters and counts](52-clear-outline-filters.md)

## Design

### What the filter hides (R2, R3)

`OutlinePanel.filterLines()` lists the active parts of the filter in the menu's order. `hiddenLines` starts a new line before one gets longer than 28 characters, because the outline can be narrow and a tree's empty text does not wrap. A hidden comment-only or rewrite-only type counts only while its label is on, and a hidden relationship kind only in the refactorings view. `filterActive()`, which the filter button's dot uses ([outline/32](32-outline-filter-and-view-switcher.md) R4), is true while there is a line, so the dot, "Clear Filter" and the empty text always agree.

`OutlineController.clearFilter()` clears the stored filters in one settings change, turns off the window's "Show Only Unresolved Comments", rebuilds the rows from the kept result and publishes the settings change, so other outlines and the trees follow, as hiding a change type does.

### The link in the header (R1)

The header's label shows HTML. `SummaryLabel.showAllBounds()` asks the HTML view where "Show all" is drawn, for the click and the hand cursor. The label does not take the focus; from the keyboard, "Clear Filter" in the filter menu does the same.

### One choice (R5, R6)

`SmartDiffSettings.showOnly` is a view of the two stored values `onlyReviewLater` and `onlyChangedSinceReview`, so stored settings keep their names. Each setter turns the other value off, and loading settings with both on turns both off: together they showed no change at all, since a change is never in both states. "Show Only Unresolved Comments" is not one of the choices: it belongs to one diff window, and it combines with them ([outline/29](29-review-thread-details.md) R25).

### The header's summary (R9 to R11)

The summary line keeps its text, which the trees, the copied summary and the classic header use. `OutlinePanel.headerSummary` makes the header's form of it. `SummaryOrder` has the order and the folding, which `TreeSummaryText` uses too. The label renders again whenever the status line is updated, because the status line's visibility decides what the header leaves out.

## Tests

| Requirement | Test |
| --- | --- |
| R1, R3 | `OutlineIntegrationTest` `test outline 52 R1 R3 Show all and Clear Filter turn every filter off` |
| R2 | The same test, `test outline 52 R2 the empty outline's lines fit a narrow outline`, and `test hiding a change type rebuilds the outline and is remembered`; `CommentMarksEditorTest` for the message about unresolved comments |
| R4, R7, R8 | `OutlineIntegrationTest` `test outline 32 R2 the filter menu has its sections in order`; `QuietFoldsEditorTest` `test outline 25 R2 R3 …` |
| R5, R6 | `OutlineIntegrationTest` `test outline 52 R5 the Show choices exclude each other`; `SmartDiffSettingsTest` `test outline 52 R5 R6 …` |
| R9, R11 | `HeaderSummaryTest`; `OutlineIntegrationTest` `test outline 46 …` and `test outline 26 R21 R22 R28 …` |
| R10 | `OutlineIntegrationTest` `test outline 15 R3 the summary wraps instead of being cut off` |
