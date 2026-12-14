# Edits in moved code

Status: implemented, 2026-12-14

**Description:** A declaration moved to another file ([relationships/09](09-moves-across-files.md)) says in its note whether its code changed on the way, as `moved unchanged to OrderRepository.java` or `moved with 2 edits from OrderService.java`.

**Use case:** A reviewer reads a commit that moves twelve methods from `OrderService.java` to `OrderRepository.java`. Today each row says `moved to OrderRepository.java`, and the reviewer opens "Compare with Original" on every one to learn that ten came over unchanged. With this feature the ten rows say `moved unchanged`, and the reviewer compares only the two that say `moved with 1 edit` and `moved with 3 edits`.

## Requirements

- **R1** The note of a cross-file move whose code is the same on both sides is `moved unchanged to <file>` on the removed declaration and `moved unchanged from <file>` on the added one.
- **R2** The note of a cross-file move whose code changed is `moved with N edits to <file>` and `moved with N edits from <file>`, with `1 edit` for one, where N is the number of places in the code where tokens were removed, added or replaced.
- **R3** Both ends of a cross-file move show the same count.
- **R4** Whitespace and line breaks are not edits.
- **R5** A cross-file move whose code differs by more than 2,000 removed and added tokens shows the note of [relationships/09](09-moves-across-files.md) R10 and R11, without a count.
- **R6** The Changes tree's and the review trees' declaration rows, the relationship marker list and copied summaries show the same notes as the outline.
- **R7** The count never changes which declarations are paired, a file's comparison result, its summary line or its reviewed marks.

## Out of scope

- Code extracted into another file ([relationships/10](10-extractions-across-files.md)), whose notes stay as they are.
- Moves inside one file ([relationships/08](08-moves-inside-declarations.md)).
- Telling formatting-only or comment-only edits apart from other edits.
- A setting of its own: "Link code moved or extracted to another file" ([settings/01](../settings/01-settings-page.md) R38) turns the notes off with their count.

## References

- [Details: design and tests](11-edits-in-moved-code-details.md)
- [Moves across files](09-moves-across-files.md)
- [Roadmap: code moved or extracted to another file](../../ROADMAP.md#code-moved-or-extracted-to-another-file)
