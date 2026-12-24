# Reviewed code fades in the editors

Status: implemented, 2026-12-23; R3 amended 2026-12-24

**Description:** Each [declaration](../../GLOSSARY.md#declaration) the reviewer marked [reviewed](../../GLOSSARY.md#reviewed-mark) in the outline is drawn faded in both editors of the diff: its text in grey and a check mark in the gutter at its first line. A setting turns it off.

**Use case:** A reviewer marks methods reviewed in the outline as they read them, then scrolls the code to find what is left. Today a reviewed method looks the same in the editors as one nobody has read, so they switch back to the outline to check. With reviewed code faded, what is left stands out while scrolling.

## Requirements

- **R1** "Fade reviewed code in the editors", on the "In the Code" settings page after "Show quiet changes in grey", is on by default.
- **R2** While it is on, each change row of the [container tree](../../GLOSSARY.md#container-tree) without the filter that is shown reviewed ([outline/12](12-reviewed-marks.md) R4, R5) has its range drawn in grey text in each editor where it has a range.
- **R3** A faded declaration has a check mark in the gutter of each editor at its first line that is not blank, whose tooltip names the row and says `reviewed`. A line that has a moved-code or relationship marker shows that marker in grey instead ([outline/54](54-one-key-per-action.md) R14).
- **R4** A container shown reviewed is faded whole, and a reviewed row inside a container that is not shown reviewed is faded alone.
- **R5** A declaration that the [change type filter](../../GLOSSARY.md#change-type-filter), "Hide Reviewed" or another filter hides in the outline is faded all the same.
- **R6** The grey text is readable in light and dark themes, and the diff's own fill colours, the selection and the [code labels](../../GLOSSARY.md#code-label) stay as they are.
- **R7** Marking a row reviewed or unmarking it updates the editors without comparing the file again; a mark dropped after an edit ([outline/12](12-reviewed-marks.md) R8) removes its fade.
- **R8** Changing the setting updates open diffs without comparing the file again.
- **R9** An edit in either editor removes the fades until the next result is shown, and hiding the outline removes them.
- **R10** With the setting off, or with no change of the file reviewed, the editors are the same as before this feature.

## Out of scope

- A mark of its own on the scrollbar.
- The merge window and three-sided diffs.
- Review-later flags.

## References

- [Details: design and tests](37-reviewed-code-fades-details.md)
- [Reviewed marks](12-reviewed-marks.md)
- [Settings page](../settings/01-settings-page.md) R51
