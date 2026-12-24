# Review keys in the outline

Status: implemented, 2026-12-22; R2, R5, R6, R9, R11 and R12 amended 2026-12-24

**Description:** While the [structural outline](../../GLOSSARY.md#structural-outline) has the focus, single keys run the review actions: Shift+Space marks the change reviewed and goes to the next unreviewed one, J and K step through the changes, L flags the change for later, C comments on it, N and Shift+N go to the next and previous unresolved comment, E expands the declaration, and `?` lists the keys. The status line shows them in one short line. A setting turns them off.

**Use case:** A reviewer works through a file in the outline with the keyboard. Instead of a Ctrl+Alt+Shift chord for every "mark and next", they press Shift+Space, J to skip a row, L for a change to come back to, and never leave the outline.

## Requirements

- **R1** "Single-key review shortcuts in the outline" in the "Interface" group of the settings page is on by default.
- **R2** While it is on and the outline's tree has the focus, these keys run these actions: Space "Mark Reviewed and Next", Shift+Space "Mark as Reviewed" or "Unmark Reviewed", J "Next Change", K "Previous Change", L "Review Later" or, on a row whose every change is flagged, "Remove Review Later", C "Comment on This Change", N "Next Unresolved Comment", Shift+N "Previous Unresolved Comment", E "Expand Declaration".
- **R3** A key does what its action does from the outline's context menu, and nothing while that action is hidden or disabled there.
- **R4** A key pressed with Ctrl, Alt or Meta, or with Shift where R2 names none, runs no action of R2.
- **R5** The keys act only in the outline's tree; typing in the [find field](18-find-in-outline.md) or an editor is unchanged. Four of them also work in a read-only editor ([outline/54](54-one-key-per-action.md) R5).
- **R6** `?` typed in the tree opens a popup that lists Enter and every key of R2 with what it does.
- **R7** The keys change nothing in Keymap, and the actions' own shortcuts keep working everywhere.
- **R8** While the setting is on, the [review buttons'](26-review-buttons.md) tooltips name L and C instead of the actions' Keymap shortcuts.
- **R9** While the setting and [review navigation](16-review-navigation.md) are on, the status line shows the single keys, as `Space next unreviewed · J/K move · L later · ? keys`, in place of the actions' names and shortcuts. Those with no room are left out, `? keys` last ([outline/53](53-roomier-outline.md) R4).
- **R10** Changing the setting updates open outlines without reopening the diff and without comparing again.
- **R11** With the setting off, Space marks or unmarks the row, Enter goes to the code, the other keys do nothing in the tree, and the tooltips and the status line are the same as before this feature.
- **R12** While review navigation is off, Space toggles the selected row's reviewed mark, as Shift+Space does.

## Out of scope

- Single keys in the Changes tree and the review trees, which have speed search.
- Keys in the merge outline.
- Showing the single keys in the outline's context menu.

## References

- [Details: design and tests](31-outline-review-keys-details.md)
- [Review navigation](16-review-navigation.md) R9, R13
- [Reviewed marks](12-reviewed-marks.md) R2
- [Review buttons](26-review-buttons.md) R5
- [Settings page](../settings/01-settings-page.md) R48
