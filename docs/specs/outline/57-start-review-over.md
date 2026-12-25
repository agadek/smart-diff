# Start a review over, and marks of committed files

Status: implemented, 2026-12-25

**Description:** "Start This Review Over…" in the outline's context menu clears every [reviewed mark](../../GLOSSARY.md#reviewed-mark) and review-later flag of the diff's review in every file, with an Undo. After a commit, the Local Changes marks of the committed files that left Local Changes are removed, with an Undo, so old marks do not come back as false warnings.

**Use case:** A reviewer finishes a pull request and starts the next one, or wants to read a branch again from the start. "Start This Review Over…" clears the marks of the pull requests in one step. A developer who commits their work no longer finds its old marks turning into `changed since review` the next time they edit the same methods.

## Requirements

- **R1** "Start This Review Over…" is in the outline's context menu after "Clear Reviewed Marks in This File…", shown while the diff's review ([outline/12](12-reviewed-marks.md) R18) has a mark or flag in a file of the project.
- **R2** After a question that names the review, such as `Local Changes` or `the pull and merge requests`, and its number of files, it removes every mark and flag of that review in every file; marks of other reviews stay.
- **R3** A notification then says what was cleared, and "Undo Clear" in it puts the marks back, as [outline/54](54-one-key-per-action.md) R16 does.
- **R4** Open outlines and trees of the cleared files update at once, without comparing again.
- **R5** Marks stored without a review belong to Local Changes here too ([outline/12](12-reviewed-marks.md) R19).
- **R6** After a successful commit, each committed file whose change has left Local Changes loses its marks of Local Changes; marks of other reviews stay.
- **R7** A notification says how many committed files lost marks, with "Undo Clear".
- **R8** A committed file that still has a change after 3 updates of Local Changes, as when only part of it was committed, keeps its marks.

## Out of scope

- Keeping the marks of each pull request apart: no public API of the GitHub and GitLab plugins gives a diff's request ([outline/12](12-reviewed-marks.md) Out of scope).
- Removing the marks of a merged pull request.

## References

- [Details: design and tests](57-start-review-over-details.md)
- [Reviewed marks](12-reviewed-marks.md), [one key per action](54-one-key-per-action.md)
