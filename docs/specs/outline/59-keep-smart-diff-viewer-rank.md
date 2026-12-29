# Keep the SMART Diff viewer's rank in the viewer order

Status: implemented, 2026-12-29

**Description:** The plugin saves each kind of diff window's viewer order in full, as it is, the first time the [SMART Diff viewer](../../GLOSSARY.md#smart-diff-viewer) is missing from it. Another plugin that then rewrites the order for its own files no longer pushes the SMART Diff viewer behind the IDE's side-by-side viewer for every other file.

**Use case:** A reviewer has SMART Diff and Markdown Review installed and sets Markdown Review's default viewer to Text, to read Markdown diffs as text. Code diffs keep opening in the SMART Diff viewer, as before, instead of silently switching to the IDE's side-by-side viewer and staying there.

## Requirements

- **R1** When a project opens, every kind of diff window whose saved viewer order leaves the SMART Diff viewer out gets an order that lists every viewer.
- **R2** Every file opens in the same viewer before and after R1.
- **R3** A kind of diff window whose saved order already lists the SMART Diff viewer is not changed, so a viewer the reviewer picked stays where it is.
- **R4** After R1, another plugin that lists the IDE's side-by-side viewer ahead of the viewers it leaves out does not change the viewer code diffs open in.
- **R5** When the viewer order cannot be read or saved, nothing changes and the diff windows work as before.

## Out of scope

- Orders that another plugin rewrote before R1 ran: the reviewer picks the SMART Diff viewer once in a code diff, and the IDE keeps that choice.
- Which viewer a Markdown or other file opens in: the IDE and the plugin that owns that viewer decide.

## References

- [Details: design and tests](59-keep-smart-diff-viewer-rank-details.md)
- [SMART Diff viewer](04-smart-diff-viewer.md) R2, R3
