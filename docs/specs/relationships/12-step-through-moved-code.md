# Step through moved code

Status: implemented, 2026-12-21

**Description:** "Compare Moved Code" opens one diff window over every [cross-file move](../../GLOSSARY.md#cross-file-move) and [cross-file extraction](../../GLOSSARY.md#cross-file-extraction) of a [change set](../../GLOSSARY.md#change-set), one comparison each, so the diff window's next and previous file actions step through them. It opens from the outline, the [Changes tree](../../GLOSSARY.md#changes-tree) and the [review trees](../../GLOSSARY.md#review-tree), and "Open in Diff Window" of the "Compare with Original" popup opens the same diff window.

**Use case:** A reviewer reads a commit that moves six methods from `OrderService.java` into three new classes. Today they open "Compare with Original" six times, from six rows of three outlines. With this feature they open "Compare Moved Code" once from the Git log's changes tree and check each move with the diff window's "Compare Next File", without going back to the outlines.

## Requirements

- **R1** "Compare Moved Code" in the outline's context menu opens a diff window with one comparison for each cross-file move and cross-file extraction of the outline's change set.
- **R2** It is shown while the outline's change set has at least one cross-file move or extraction.
- **R3** It opens at the selected row's move or extraction when the row has one, and at the first comparison otherwise.
- **R4** "Compare Moved Code" in the context menu of the Changes tree, the Commit tool window, the Git log's changes tree and the GitHub and GitLab pull request changes trees, after "Copy Refactorings", opens a diff window with one comparison for each cross-file move and extraction that has an end in a selected file or declaration row.
- **R5** A directory or change-list row selects the files under it.
- **R6** The tree action is shown while the selection has at least one such move or extraction, from the notes its rows already show.
- **R7** It opens at the selected declaration row's move or extraction when exactly one declaration row is selected and it has one, and at the first comparison otherwise.
- **R8** "Open in Diff Window" in the "Compare with Original" popup opens the diff window of R1 at the popup's move or extraction.
- **R9** Each move or extraction is one comparison, whichever of its ends it was found from.
- **R10** The comparisons are in the order of the change set's files, by the file of the removed declaration or [extraction source](../../GLOSSARY.md#extraction-source), and then by its place in that file.
- **R11** Each comparison shows what "Compare with Original" shows: the same title, the same two sides and the same side titles (relationships/09 R15 to R17, relationships/10 R13, R14).
- **R12** The diff window's "Compare Next File" and "Compare Previous File" step through the comparisons, and its file list names each comparison by its title.
- **R13** A comparison reads its code only when it is shown, off the event dispatch thread.
- **R14** A comparison whose code cannot be read says `Cannot read <file>` in the diff window and the others still open.
- **R15** The action never compares a file again and never changes a comparison result, a note, a summary line or a [reviewed mark](../../GLOSSARY.md#reviewed-mark).
- **R16** With "Link code moved or extracted to another file" off, neither action is shown and "Open in Diff Window" opens only the popup's comparison.

## Out of scope

- Keyboard shortcuts of its own; the diff window's own ones step through the comparisons.
- Many-to-one moves grouped as one `extracted class` or `extracted superclass` comparison.
- Marking a move or extraction reviewed from the diff window.
- The merge window and three-sided diffs.

## References

- [Details: design and tests](12-step-through-moved-code-details.md)
- [Moves across files](09-moves-across-files.md), [extractions across files](10-extractions-across-files.md), [edits in moved code](11-edits-in-moved-code.md)
- [UI ideas, idea 6](../../UI-IDEAS.md#6-links-and-previews-for-code-moved-or-extracted-to-another-file), [roadmap](../../ROADMAP.md#code-moved-or-extracted-to-another-file)
- [Copy the structural summary](../changes-tree/10-copy-summary.md) R1, for the trees' context menus
