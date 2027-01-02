# Outline position

Status: implemented, 2027-01-02

**Description:** A setting puts the [structural outline](../../GLOSSARY.md#structural-outline) on the right of the code, on its left, or below it, in two-sided diffs, [three-sided diffs](../../GLOSSARY.md#three-sided-diff) and the merge window.

**Use case:** A reviewer keeps the Project tool window on the left and wants the outline next to it, or works on a wide screen with short files and wants the editors to keep the full width. They pick "Left" or "Below" once, and every diff they open after that shows the outline there.

## Requirements

- **R1** "Outline position:", on the "Outline" settings page right after "List behavior changes first", offers "Right of the code", "Left of the code" and "Below the code", and "Right of the code" is the default.
- **R2** With "Right of the code" the outline shows as before this feature.
- **R3** With "Left of the code" the outline panel sits to the left of the editors, in every diff and merge window that shows the outline.
- **R4** With "Below the code" the outline panel sits below the editors, across their full width, in every diff and merge window that shows the outline.
- **R5** A changed position applies to the diffs and the files shown after the change; a file already open keeps its layout.
- **R6** Each position remembers its own panel size for the next diff, so switching back keeps the size last chosen there.
- **R7** A new diff with no remembered size gives the outline a quarter of the width on the right or the left, and 30 percent of the height below.
- **R8** The [minimized outline](../../GLOSSARY.md#minimized-outline)'s strip sits at the edge the panel sits at: the right, the left or the bottom of the diff.
- **R9** Below the code, the strip runs along the bottom edge and shows its icon and its count side by side.
- **R10** Below the code, a narrow diff window does not minimize the outline ([outline/38](38-minimised-outline-in-narrow-windows.md)), because the outline takes no width from the editors.
- **R11** The settings presets ([settings/05](../settings/05-calmer-settings.md)) do not change the position.
- **R12** Below the code, the outline panel can be dragged down to 100 px high, scaled, however tall its header is.

## Out of scope

- A floating outline window, or the outline as a tool window.
- Dragging the outline to another edge in the diff.
- Moving the Changes tree; its tool windows already move with the IDE's own "Move To" menu.
- Moving an outline that is already open when the setting changes.

## References

- [Details: design and tests](65-outline-position-details.md)
- [Outline toggle](02-outline-toggle.md) (R8, R10, R14)
- [Outline minimum width](09-outline-minimum-width.md)
- [Settings page](../settings/01-settings-page.md) R64
