# Minimized outline in narrow windows

Status: implemented, 2026-12-23; waiting until the outline has been used (R9) implemented 2026-12-24; R2 amended with [outline position](65-outline-position.md), 2027-01-02

**Description:** A diff window narrower than about 1600 pixels opens with the [structural outline](../../GLOSSARY.md#structural-outline) [minimized](../../GLOSSARY.md#minimized-outline) to its strip ([outline/02](02-outline-toggle.md) R8), so the editors get the width. The strip shows how many changes are left to review. Until the reviewer has used the outline once, it opens in full, so a new user sees it. A setting turns it off.

**Use case:** A reviewer on a 1440-pixel laptop screen, who has used the outline before, opens a diff from the Commit tool window. With the outline docked, each editor gets under a third of the window and most changed lines are cut off at the right edge. With the outline minimized they read the code at full width, see on the strip that 7 changes are left, and click the strip when they want the outline.

## Requirements

- **R1** "Minimize the outline in narrow diff windows", first on the "Outline" settings page, is on by default.
- **R2** While it is on, and once the outline has been used (R9), a diff whose area is narrower than 1600 pixels, scaled for the screen, when it first shows, starts with the outline minimized to its strip, unless the outline sits below the code ([outline/65](65-outline-position.md) R10).
- **R3** It applies only while the outline is visible and not minimized already, and not to a diff opened to show a row of the outline (outline/02 details).
- **R4** Clicking the strip restores the panel as before (outline/02 R10), and the outline then stays open for the next files of that diff window.
- **R5** Minimizing for the width does not change the remembered minimized state ([outline/02](02-outline-toggle.md) R14), so a wide window opens as the reviewer last left it.
- **R6** The strip shows the number of changes left to review under its icon, counted as the summary's `N/M reviewed` counts them, `99+` above 99, and no number when nothing is left, before a result, or for a fallback.
- **R7** The strip's number follows marks without comparing the file again.
- **R8** With the setting off, before the outline has been used, or in a diff 1600 pixels wide or more, the outline opens as before this feature.
- **R9** The outline has been used once the reviewer has clicked a row or pressed a key in the outline's tree, set or removed a mark from it, or restored it from its strip, in any diff since the plugin was installed. The IDE remembers it.

## Out of scope

- Opening the outline as an overlay over the editors.
- Minimizing again after a row is chosen.
- Minimizing when a window is made narrower after it opened.

## References

- [Details: design and tests](38-minimised-outline-in-narrow-windows-details.md)
- [Outline toggle](02-outline-toggle.md)
- [Settings page](../settings/01-settings-page.md) R52
