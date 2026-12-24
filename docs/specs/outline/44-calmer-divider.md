# A calmer divider

Status: implemented, 2026-12-23

**Description:** In the [SMART Diff viewer](04-smart-diff-viewer.md), the platform's apply and revert arrows show only on the change under the pointer and the change with the caret, instead of on every change. The relationship markers on declaration header lines are then the only icons left along the divider, so they are easy to find. A setting brings the arrows back on every change.

**Use case:** A reviewer reads a diff with forty changed lines. Beside every changed block the divider shows `»` and `«` arrows, so the one relationship marker that says a method was extracted is lost among them. With this feature the divider is quiet until the reviewer points at a change, and the arrows they need to apply it are still one hover away.

## Requirements

- **R1** "Show apply arrows only where you point", last on the "In the Code" settings page, is on by default.
- **R2** While it is on, a change in the SMART Diff viewer has its apply and revert arrows only while it is the change under the pointer or the change with the caret, in either editor. A change holds the lines it spans on each side; an insertion or a deletion holds the line it sits before. When the viewer compares again, as it does after each edit, the change now at the pointed line and the change now at the caret keep their arrows, as does a change the caret is already in when the diff opens.
- **R3** The change under the pointer stays the same while the pointer is on lines with no change, in the editors' text or gutter, or outside the editors, so the pointer can travel to the arrows and click them.
- **R4** Changing the setting shows or hides the arrows in open diffs at once, without comparing again.
- **R5** With the setting off, every change has its arrows as in the native viewer.
- **R6** The arrows do what they do in the native viewer, keyboard actions that apply changes work as before, and the native viewer and the other viewers are unchanged.

## Out of scope

- Merging the relationship marker and the cross-file link icon into one icon.
- Hiding the arrows in the native side-by-side viewer, the unified viewer and the merge window.

## References

- [Details: design and tests](44-calmer-divider-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md)
- [Relationship gutter marker](19-relationship-gutter-marker.md)
- [Settings page](../settings/01-settings-page.md) R58
