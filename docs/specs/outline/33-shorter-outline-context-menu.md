# A shorter outline context menu

Status: implemented, 2026-12-22; R3 amended 2026-12-24 and 2026-12-25

**Description:** The outline's context menu lists the row's own actions first, then the move actions while they apply, then a "Go To" submenu for every action that moves to another row and Copy Structural Summary, then Clear Reviewed Marks.

**Use case:** A reviewer right-clicks a row to flag it for later. The menu opens with Mark as Reviewed, Review Later and Comment on This Change at the top, instead of eighteen entries where the navigation and comment actions push the row's own actions down.

## Requirements

- **R1** The menu starts with the selected row's own actions, in this order: Mark as Reviewed, Unmark Reviewed, Review Later, Remove Review Later, Comment on This Change, Show Review Threads and Expand Declaration, each shown while it applies.
- **R2** After a separator come Go to Moved Declaration, Compare with Original and Compare Moved Code, each shown while it applies; after another separator, a "Go To" submenu with Mark Reviewed and Next, Next Change, Previous Change, Next Commented Change, Previous Commented Change, Next Unresolved Comment and Previous Unresolved Comment, and Copy Structural Summary.
- **R3** Clear Reviewed Marks in This File… and Start This Review Over… ([outline/57](57-start-review-over.md)) come last, after a separator.
- **R4** Each action keeps its text, shortcut, visibility and effect; where another spec places an action in the outline's context menu next to another, the action is where R1 to R3 put it.

## Out of scope

- The context menus of the Changes tree and the review trees ([changes-tree/13](../changes-tree/13-smart-diff-submenu.md)).
- The editors' context menus.

## References

- [Details: design and tests](33-shorter-outline-context-menu-details.md)
- [Reviewed marks](12-reviewed-marks.md) R2, [review navigation](16-review-navigation.md), [review buttons](26-review-buttons.md) R21, [comment on a change](27-comment-on-a-change.md), [comment marks](28-comment-marks.md) R14, [review thread details](29-review-thread-details.md) R19
- [Moves across files](../relationships/09-moves-across-files.md), [step through moved code](../relationships/12-step-through-moved-code.md), [copy summary](../changes-tree/10-copy-summary.md)
