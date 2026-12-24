# Refactoring-only tags in the commit list

Status: implemented, 2026-12-24

**Description:** The Git log's commit list tags each [refactoring-only](../../GLOSSARY.md#refactoring-only) commit on screen `refactoring only`, so a reviewer sees which commits to skip or read last without selecting them.

**Use case:** A reviewer opens a branch of twenty commits in the Git log. Within a few seconds the three commits that only rename, move or reformat code carry a small `refactoring only` tag. The reviewer starts with the other seventeen.

## Requirements

- **R1** The Git log's commit list has a "SMART Diff" column, which shows `refactoring only` on a commit that R2 marks and nothing on any other.
- **R2** A commit is marked when its commit details would start with the row `Refactoring only` of [changes-tree/12](12-refactoring-only-commits.md), and not when the row would name changed comments.
- **R3** A merge commit, a commit without a parent and a commit with more than 100 files are never compared and get no tag.
- **R4** Only commits whose rows are on screen when comparing starts are compared, each once while the settings of R7 stay the same, except as R12 says; a row scrolled past is compared when it is shown again.
- **R5** Comparing starts once no new row was shown for 500 ms, takes the rows shown last first, and compares at most 100 commits.
- **R6** Commits are compared one at a time in the background, and comparing a commit stops at its first file that keeps it unmarked.
- **R7** A change to the analysis settings, the equivalence rules or "Link code moved or extracted to another file" decides the tags again.
- **R8** With "Mark refactoring-only commits in the Git log" off, or with both settings of changes-tree/12 R19 off, no commit is compared and none is tagged; the column itself goes away, or comes back, when the log is opened again.
- **R9** No commit is compared in power save mode or while the project is indexing.
- **R10** The column is there only when Git is installed, and the user can hide it in the log's own "Columns" menu.
- **R11** Without the Git log's column API the log is as without this feature.
- **R12** A commit that cannot be decided for a passing reason, such as a comparison that ran out of time on a busy computer, is not taken as unmarked: it is tried again up to three times, after 2 s, 15 s and 60 s, while its row is on screen.
- **R13** Hovering the tag shows the tooltip of the `Refactoring only` row.

## Out of scope

- A log filter for refactoring-only commits: the log has no extension point for one, and it would need every commit of the log compared, not the ones on screen.
- Graying the whole row: the log already grays merge commits that way.
- A tag for commits with changed comments, which still need reading.
- Telling an unmarked commit from one that is not compared yet.

## References

- [Details: design and tests](14-refactoring-only-commit-tags-details.md)
- [Refactoring-only commits](12-refactoring-only-commits.md)
- [Platform API stability](../platform/01-platform-api-stability.md)
