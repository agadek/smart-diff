# Reviewed marks

Status: implemented, 2026-11-16; R17 implemented with [review navigation](16-review-navigation.md), 2026-11-30; R4 and R6 amended with the check mark and `N/M reviewed`, implemented 2026-12-22; R8 amended and R18, R19 added so that other revisions cannot drop marks, implemented 2026-12-24; R2 and R11 amended 2026-12-24

**Description:** The reviewer can mark a change in the [structural outline](../../GLOSSARY.md#structural-outline) as [reviewed](../../GLOSSARY.md#reviewed-mark), and the [summary line](../../GLOSSARY.md#summary-line) shows how many of the file's changes are reviewed. A mark is dropped when that [declaration](../../GLOSSARY.md#declaration) changes again.

**Use case:** A reviewer works through a large change over several sittings. They mark each declaration once they have read it, see `5/8 reviewed` in the summary line, and when the author pushes a fix, only the declarations the fix touched lose their marks and need a second look.

## Requirements

- **R1** A change row and the [file region](../../GLOSSARY.md#file-region) row of the two-sided outline can be marked reviewed and unmarked again.
- **R2** "Mark as Reviewed" and "Unmark Reviewed" are in the outline's context menu, and Shift+Space toggles the mark of the selected row, as Space does while single-key review shortcuts or review navigation are off ([outline/54](54-one-key-per-action.md) R1, R3, R4).
- **R3** Marking a row with change rows under it, or a group such as `Formatting-only (3)`, marks those change rows too, and unmarking it unmarks them.
- **R4** A reviewed row starts with a grey check mark `✓` in place of a `reviewed` [label](../../GLOSSARY.md#label), its title is greyed, and its accessible name still ends with `reviewed`.
- **R5** A container shown only because of changes under it is shown reviewed, as R4 says, when every change row under it is reviewed.
- **R6** While at least one change of the file is reviewed, the summary line ends with `N/M reviewed`, where M counts every reported change of the file, hidden or not.
- **R7** With no change of the file reviewed, the outline and the summary line are the same as without this feature.
- **R8** A mark stays while the declaration's text on both sides is the same as when it was marked, and is dropped once an outline of the review it was made in (R18) shows it with different text on either side; the change is then [changed since review](39-changed-since-review.md).
- **R9** Marks are kept per project when the diff is closed, when the file's other changes are edited and when the IDE restarts.
- **R10** A diff whose file has no path in the project keeps its marks only while it is open.
- **R11** "Clear Reviewed Marks in This File…" in the context menu unmarks every change of the file, after a question and with an Undo ([outline/54](54-one-key-per-action.md) R15, R16).
- **R12** "Hide Reviewed" in the [change type filter](../../GLOSSARY.md#change-type-filter) menu is off by default, and with it on the outline leaves out reviewed changes as it does a hidden [change type](../../GLOSSARY.md#change-type).
- **R13** The [refactorings view](../../GLOSSARY.md#refactorings-view) shows the same marks, and marking a relationship row marks every declaration it links.
- **R14** Marking or unmarking a row never compares the file again, keeps the selection, and updates every open outline of the same file.
- **R15** Marks never change how a declaration is matched, classified or labelled, and are never sent outside the IDE.
- **R16** The Changes tree and the review trees show and set the same marks, as [changes-tree/09](../changes-tree/09-review-progress.md) specifies.
- **R17** While "Review navigation in the outline" is on, the context menu also has "Mark Reviewed and Next", "Next Change" and "Previous Change" ([outline/16](16-review-navigation.md)).
- **R18** A mark belongs to the review it was made in: Local Changes, the pull and merge requests, or any other diff by the revision of its earlier side and whether its later side is the working copy, such as a commit in the Git log or Compare with Branch. Local Changes stays one review when a commit or a pull moves its earlier side, and so do pull requests when they are rebased. A diff of another review shows the marks whose text it shows unchanged, and never drops a mark, makes it changed since review, or unmarks a mark on other text.
- **R19** A mark stored before R18 belongs to Local Changes.

## Out of scope

- The Changes tree, its summary and its declaration rows; [changes-tree/09](../changes-tree/09-review-progress.md) brings the marks there (R16).
- The merge outline and [three-sided diffs](../../GLOSSARY.md#three-sided-diff).
- Sharing marks between people or with a pull request service.
- Telling one pull request from another: the GitHub and GitLab plugins give a diff's pull request number only through internal classes, so all of them are one review, and a second request that changes the same declaration differently makes it changed since review.
- Marking a whole file as reviewed from the Changes tree, which [changes-tree/09](../changes-tree/09-review-progress.md) adds (R16).

## References

- [Details: design and tests](12-reviewed-marks-details.md)
- [Change type filter](03-change-type-filter.md)
- [Refactorings view](../relationships/06-refactorings-view.md)
- [Review progress in the Changes tree](../changes-tree/09-review-progress.md) (R16)
- [Product scope](../README.md#product-scope) P1, P3 and P8
- [Roadmap: Reviewed marks in the outline](../../ROADMAP.md#reviewed-marks-in-the-outline)
