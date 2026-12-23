# Follow moved code

Status: implemented, 2026-12-23

**Description:** When the caret enters a moved declaration, or code moved inside a declaration, in either editor, the other editor scrolls to its other end. Both ends get the outline's selection frame and stay aligned while the reviewer scrolls, just as when the outline row is selected ([outline/01](01-structural-outline.md) R25, R26). A setting turns it off.

**Use case:** A reviewer reads `applyDiscount()` on the old side. It moved 20 lines down, so the new side shows the gap where it was, and its new place is out of view. With this feature, putting the caret in the method scrolls the new side to its new place, so the reviewer can check line by line that nothing changed without going through the outline.

## Requirements

- **R1** "Follow moved code in the editors", on the "In the Code" page right after "Group relationship markers in the editor gutter", is on by default.
- **R2** While it is on, when the caret entering a moved row's code selects that row ([outline/07](07-outline-caret-follow.md) R1, R2), the other editor scrolls so the row's other end sits where the caret's end sits in its editor: the same distance from the top of the editor, scaled inside the frames when the two ends have different lengths. The caret's editor does not scroll.
- **R3** While Synchronize scrolling is on, both ends then stay aligned as the reviewer scrolls, until one leaves view or another row is selected, as for a selected row (outline/01 R25, R26).
- **R4** It applies only to a row marked as a move ([outline/13](13-moved-code-markers.md) R2) that has a range on both sides and no further framed endpoints, and only when caret follow selects the row: an outline that is hidden or minimized, or a caret that stays inside the selected row, scrolls nothing.
- **R5** With the setting off, the caret selects the row and frames both ends as before this feature, and the other editor does not scroll.
- **R6** Selecting another row, or clearing the selection, ends the follow; the editors keep their positions until the reviewer scrolls.

## Out of scope

- A link in the code label that moves the caret to the other end, and Alt+Left back.
- A band on the divider that says how far the code moved.
- Esc to go back to line alignment.
- Moves to another file, which keep their link to the other file ([relationships/09](../relationships/09-moves-across-files.md)).

## References

- [Details: design and tests](42-follow-moved-code-details.md)
- [Outline caret follow](07-outline-caret-follow.md)
- [Moved code markers](13-moved-code-markers.md)
- [Settings page](../settings/01-settings-page.md) R57
