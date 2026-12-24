# End of review: details

Status: implemented, 2026-12-23; amended 2026-12-24

**Feature:** [End of review](40-end-of-review.md)

## Design

### When it shows (R1, R2, R8)

`OutlineController.markAndNext` asks `endOfReview(note)` when `ReviewNavigation.nextUnreviewed` finds no row. It shows the panel only when review navigation and `SmartDiffSettings.endOfReviewPanel` are on, `nothingLeft()` holds (every markable node is in `Reviewed.reviewed` or `Reviewed.later`, so a change hidden by the filter, Hide Reviewed or the find field counts, unless it is mentioned, [outline/53](53-roomier-outline-details.md)), and `filesToGo(forward = true)` is null. Otherwise `atEnd` runs as before, with its message and the review-across-files hint (R8). `arrive()` does the same when a step from the file before ends in this file, with `Passed K reviewed files` as the note.

### The panel (R3 to R6)

`EndOfReview` holds the counts and builds the title and line texts. `OutlinePanel.showEndOfReview` puts a panel with the banner's success background into `endOfReviewHolder`, which takes the place of the status line and never widens the outline's minimum. Its accessible name is the title. The links are `ActionLink`s:

- "Go to First" after `K to review later:` calls `goToFirstLater()`, which selects the first change row with `hasFlagged` (R4).
- "Go to First" after `U unresolved comments:` calls `goToFirstUnresolved()`, which clears the selection and runs `goToCommentedChange(forward = true, unresolvedOnly = true)` (R5). `U` is `CommentMarks.Result.unresolvedTotal` while the outline has thread details.
- "Copy Structural Summary", while `canCopyStructuralSummary()`, calls `copyStructuralSummary()`, which copies `summaryMarkdownEntry()` with `StructuralSummaryCopy`, as `CopyOutlineSummaryAction` does (R6).

### Keeping it current (R7)

Each rebuild, and each settings change, calls `updateEndOfReview()`: with the panel shown, it is replaced with fresh counts and the note it showed (`OutlinePanel.endOfReviewShown`) while review navigation and the setting are on and `nothingLeft()` still holds, and taken away otherwise. Neither setting is part of the display snapshot, so the settings change calls it itself. A mark or flag set from the outline, the trees or another outline of the file rebuilds the rows, so the panel follows. The close button calls `hideEndOfReview()`.

## Tests

| Requirement | Test |
| --- | --- |
| R1 | `SmartDiffSettingsTest` `test outline 40 R1 the end-of-review panel is on by default`; `SmartDiffConfigurableTest` `test outline 21 R1 the checkbox is under review navigation and is stored` (position) and `test settings 04 R2 R3 each page holds its settings`; `SettingHelpTest` |
| R2, R3, R4, R6, R7 | `OutlineIntegrationTest` `test outline 40 R2 R3 R4 R6 R7 the end of a review shows what is left` |
| R1, R2, R8 | `OutlineIntegrationTest` `test outline 40 R1 R8 with the setting off, or hidden changes not mentioned, the one line stays` |
| R2, R3, R7 | `ReviewAcrossFilesTest` `test outline 40 R2 R3 R7 the panel at the end of the last file keeps the passed files`: no panel while a next file is to go, the `Passed 1 reviewed file.` note in the last file and after a rebuild, and no panel once review navigation is off |
| R3, R5 | `EndOfReviewTest` for the texts, the single-change title included; `CommentMarksEditorTest` `test outline 40 R5 the end-of-review panel offers the unresolved comment` with a fake GitHub thread: `1 unresolved comment:` and its Go to First selects the row |

The existing outline/16, outline/21 and outline/26 tests turn the setting off and check the one-line message as before.
