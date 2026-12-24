# End of review

Status: implemented, 2026-12-23; R2, R3, R4, R7 and R8 amended 2026-12-24

**Description:** When "Mark Reviewed and Next" ([outline/16](16-review-navigation.md)) finds nothing left to review in the last file of the diff window, the [structural outline](../../GLOSSARY.md#structural-outline) shows a small panel instead of the one-line `All changes reviewed`: how much is reviewed, what is left, and what to do next.

**Use case:** A reviewer reaches the end of a pull request with Shift+Space. Instead of a line that fades after three seconds, a panel says `5 of 7 changes reviewed`, `2 to review later: Go to First` and `1 unresolved comment: Go to First`. They go back to the flagged changes, then copy the structural summary into the review comment.

## Requirements

- **R1** "Show what is left at the end of a review", indented under "Review navigation in the outline", is on by default ([settings/01](../settings/01-settings-page.md) R53).
- **R2** While it is on, when "Mark Reviewed and Next" finds no change left to stop at, every change of the file, hidden or not, is reviewed or flagged for later, and the diff window has no next file for [review across files](21-review-across-files.md) to go on to, the outline shows the panel in the place of the status line and not the message of outline/16 R4 or outline/26 R26. Unreviewed changes that the outline hides do not keep the panel away while they are mentioned ([outline/53](53-roomier-outline.md) R7).
- **R3** The panel's title is `All N changes reviewed`, `The only change is reviewed` when the file has one change, or `R of N changes reviewed` while some are flagged for later, after `Passed K reviewed files.` when review across files passed files to get there. The panel keeps that note while it stays up. With hidden unreviewed changes it is the title of [outline/53](53-roomier-outline.md) R7.
- **R4** While changes are flagged for later, the panel shows `K to review later:` with a "Go to First" link that selects the first shown row with a flagged change.
- **R5** While the outline knows of unresolved review threads ([outline/29](29-review-thread-details.md)), the panel shows `U unresolved comments:` with a "Go to First" link that selects the first shown row with one, as "Next Unresolved Comment" does.
- **R6** The panel has a "Copy Structural Summary" link while that action of the outline is enabled, and it copies the same text.
- **R7** The panel stays up to date while the reviewer marks and flags changes, goes away once R2 no longer holds or "Review navigation in the outline" is switched off, and has a close button.
- **R8** With the setting off, while hidden unreviewed changes are not to be mentioned ([outline/16](16-review-navigation.md) R21), or while there is a next file to go on to, the outline shows the one-line message as before this feature.

## Out of scope

- The progress of the whole change set: totals on the root rows of the Changes tree and the review trees, and an `in this change` part in the summary line. These need the review progress of files the diff window has not compared yet, and are left for a later feature.
- "Submit Review…" for a pull request, which belongs to the platform's review tool window.
- The merge outline.

## References

- [Details: design and tests](40-end-of-review-details.md)
- [Review navigation](16-review-navigation.md) R4
- [Review across files](21-review-across-files.md)
- [Review buttons](26-review-buttons.md) R26
- [Copy Structural Summary](../changes-tree/10-copy-summary.md)
