# Say why the outline is missing in the unified viewer

Status: implemented, 2026-12-24

**Description:** The [structural outline](../../GLOSSARY.md#structural-outline) needs two sides. In the unified viewer, where it cannot show, a thin strip at the diff's right edge says so and switches to the [SMART Diff viewer](04-smart-diff-viewer.md) in one click.

**Use case:** A reviewer on a laptop picks the unified viewer to get the full width, or opens a file's history, where the IDE starts with the unified viewer. The outline, its labels and its review buttons disappear without a word, and it looks as if SMART Diff stopped working. With this feature a strip at the right edge says `The outline needs a side-by-side viewer`, and "Switch to side-by-side" brings the outline back.

## Requirements

- **R1** While the outline is on, the unified viewer of a two-sided diff the outline would show for shows a strip at its right edge with the text `The outline needs a side-by-side viewer.` and a "Switch to side-by-side" link.
- **R2** The link shows the same diff in the SMART Diff viewer, as [outline/48](48-smart-diff-viewer-notice.md) R2 does.
- **R3** When the window cannot change its viewer ([outline/48](48-smart-diff-viewer-notice.md) R6), the strip says `Pick a side-by-side viewer in the viewer list.` in place of the link.
- **R4** The strip follows the outline: it shows only while the outline is on for the diff window, as the [outline toggle](02-outline-toggle.md) and its setting say, and not for contents the outline leaves alone, such as plain text without an engine.
- **R5** Nothing else of SMART Diff attaches to the unified viewer: no comparison runs, and the editor shows no labels, buttons or markers.

## Out of scope

- Showing the outline beside the unified viewer.

## References

- [Details: design and tests](49-unified-viewer-notice-details.md)
- [Point people to the SMART Diff viewer](48-smart-diff-viewer-notice.md)
