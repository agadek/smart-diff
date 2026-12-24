# Refactoring-only tags in the commit list: details

Status: implemented, 2026-12-24

Feature: [Refactoring-only tags in the commit list](14-refactoring-only-commit-tags.md)

## Design

### Where the tag lives

- **A column of the log's table** (`com.intellij.vcsLogCustomColumn`), chosen. It can show words, repaint when an answer arrives, and be hidden in the log's own menu. Its interface, `VcsLogColumn`, is experimental, so `RefactoringOnlyColumn` is its only user and the API is listed in [PLATFORM-API.md](../../PLATFORM-API.md) (platform/01 R6, R7).
  - In 2026.3 the log's classes moved from the core into the bundled plugin `com.intellij.platform.vcs`. `plugin.xml` depends on it optionally with an empty descriptor, `smartdiff-vcs-log-classes.xml`, which puts them on SMART Diff's class loader. 2025.1 has no such plugin and skips the line.
- **A commit highlighter** (`com.intellij.logHighlighterFactory`) is stable, but can only change a row's colors and font style. Gray rows already mean merge commits there, and a color alone does not say why.
- **A filter** has no extension point in the log, and needs every commit compared.

changes-tree/12 first ruled a column out because RefactorInsight's worst bugs came from analysing commits while the user scrolled the log. R3 to R6 and R9 bound that work: a commit that changes behaviour, which most do, usually costs the comparison of one or two files.

### The column

`RefactoringOnlyColumn`, registered in `smartdiff-vcs-log.xml`, which loads with Git (R10). `getValue` takes the row's commit metadata from the table model; the log asks for it only for rows it paints. A commit without exactly one parent gives an empty value, which also covers a row whose metadata is still loading (R3). The renderer extends the log's `VcsLogIconCellRenderer`, which draws the row's selection and highlighters, and asks for the width of the tag. The log draws a cell renderer inside a panel of its own, and a table asks only the outer component for a tooltip, so the renderer gives its tooltip, that of the commit details' row, to the panels around it too, also when the log puts it into new ones after asking it for the row (R13).

`isAvailable` is false with the setting off; the log reads it when it builds its columns, so an open log keeps an empty column until it is opened again (R8). Calls into the log's classes run in `ApiGuard` with the feature `GIT_LOG_COLUMN` (R11).

### Deciding a commit

`RefactoringOnlyCommits` is a project service with the answers by repository root and hash, at most 10,000, the least recently used dropped first. A commit never changes, so an answer is dropped only when its stamp does: the analysis stamp of `ChangesSummaryService`, the rewrite-only rules and the cross-file setting (R7).

1. `isMarked` returns a known answer. Otherwise it puts the commit last in the waiting list, drops the oldest beyond 100, and returns false. 100 is about two screens of the log.
2. Once no new row was painted for 500 ms, the commits that no log table shows any more are dropped from the list, and a run starts on a thread of its own, so it never delays the summaries of a tree. The shown ones are the rows in each table's visible part. The same happens before a run goes on after more scrolling.
3. A run takes up to 10 of the commits asked for last, of one repository, and reads their changes with one call of the log provider's `readFullDetails`, as the log's commit details do. For a commit with one parent these are the changes against it.
4. `ChangesSummaryService.refactoringOnly` decides one commit: the verdict of each file as changes-tree/12 has it, taken from a tree's summaries when one holds it. The first file without a verdict ends it (R6). With a verdict for every file, the cross-file moves between them are matched and `RefactoringOnly.of` gives the row. The commit is marked when the row's title is `Refactoring only` (R2). Nothing is stored in a tree's cache.
5. A marked commit repaints the open log tables. An unmarked one changes nothing on screen.

A commit is left undecided (R12) when Git cannot read it or one of its files, when a comparison or the grouping of renamed usages ran out of time or was canceled, or when that grouping waits for indexing to end. Taking a timeout as an answer once kept a rename commit unmarked for the whole session. After each wait the tables are repainted, so a row on screen asks again, and the commit is then read alone, since one unreadable commit fails the Git command for its whole batch. After the third retry it is kept as unmarked, so a commit missing from a shallow clone is not read again and again.

## Tests

| Requirement | Check |
| --- | --- |
| R1, R3 | `RefactoringOnlyCommitsTest`: the column's value for a marked commit, a merge, a first commit and a row without details; a commit of 101 files reads none of them |
| R2 | `RefactoringOnlyCommitsTest`: a reformatted commit is marked; one with a changed method, one with a changed comment and one with half of a cross-file move are not; a whole cross-file move is |
| R4, R5, R6 | `RefactoringOnlyCommitsTest`: one read for a commit asked for several times; only the commits on screen; the rows in a table's visible part; newest first, at most 100 waiting, nothing read at once; the file after a changed one is not read |
| R12 | `RefactoringOnlyCommitsTest`: a timed-out comparison is tried again and then marked; timed-out usages and an unreadable file give no answer; a commit Git cannot read is given up after the retries |
| R13 | `RefactoringOnlyColumnTest`: a log table gives the tooltip at a tag, and none at a row without one |
| R7, R8, R9 | `RefactoringOnlyCommitsTest`: another read after a setting changed; none with the setting off or in power save mode |
| R10 | `OptionalDescriptorTest`: only `smartdiff-vcs-log.xml` registers the column, and it loads in the test IDE |
| R11 | Plugin Verifier on 2025.1 and 2026.3, and `ArchitectureTest`, which allows the column API only in `RefactoringOnlyColumn` |
| R1, R5, R8, R10 | Manual check in a running IDE: the tags arrive in the Git log after scrolling stops, the column can be hidden in the log's "Columns" menu, and the log scrolls as smoothly as without it |
