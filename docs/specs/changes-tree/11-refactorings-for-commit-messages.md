# Refactorings for commit messages

Status: implemented, 2026-12-14; R27 amended, R28 and R29 added 2026-12-24

**Description:** "Copy Refactorings" puts a Markdown list of the [relationships](../../GLOSSARY.md#relationship) found in the selected files, such as renames, moves, extractions and inlinings, and the [cross-file moves](../../GLOSSARY.md#cross-file-move) and [cross-file extractions](../../GLOSSARY.md#cross-file-extraction) between them, on the clipboard. "Insert Refactorings" adds the same list for the changes included for commit to the end of the commit message.

**Use case:** An author commits a change that renames `total` to `sum`, extracts `tax` and moves `findByCustomer` to a new repository class. Instead of listing these by hand, they click "Insert Refactorings" above the commit message, or copy the list from the Changes tree into a pull request description, and get one line per refactoring that they can edit before committing.

## Requirements

- **R1** "Copy Refactorings" is in every context menu that has "Copy Structural Summary" ([changes-tree/10](10-copy-summary.md) R1), right after it.
- **R2** "Copy Refactorings" is enabled under the same condition as "Copy Structural Summary" (changes-tree/10 R2).
- **R3** "Insert Refactorings" is in the toolbar of the commit message, in the Commit tool window and in the commit dialog, with the icon of [outline/34](../outline/34-consistent-action-names.md) R4.
- **R4** "Insert Refactorings" is enabled while at least one change is included for commit.
- **R5** The listed files are the selected files for "Copy Refactorings" and the files of the changes included for commit for "Insert Refactorings", at most 500 files.
- **R6** The list has one bullet for each relationship of a listed file whose kinds are rename, move, kind change, extraction or inlining.
- **R7** A [code move](../../GLOSSARY.md#code-move) and a relationship of low [confidence](../../GLOSSARY.md#confidence) are not listed.
- **R8** A relationship of medium confidence ends with `(candidate)`.
- **R9** A rename with grouped [usages](../../GLOSSARY.md#usage) ends with the usage count, such as `(12 usages)` or `(candidate, 1 usage)`.
- **R10** A bullet of a refactoring inside one file names it with a verb in the imperative, `Rename`, `Move`, `Change kind of`, `Extract` or `Inline`, and its declarations as code spans, then `in` and its file as a code span.
- **R11** A relationship of several kinds joins their verbs with `and`, such as ``Rename and move `parse` to `read` in `Parser.java` ``.
- **R12** A cross-file move between two listed files is one bullet, ``Move `name` from `old file` to `new file` ``.
- **R13** A cross-file extraction between two listed files is one bullet, ``Extract `target` in `new file` from `source` in `old file` ``.
- **R14** A file is named by its name, or by its path from the project directory when another file of the bullets has the same name.
- **R15** Bullets follow the files in tree order for "Copy Refactorings" and in path order for "Insert Refactorings", and inside a file the order of the refactorings view; a cross-file bullet is under the first of its two files.
- **R16** The list includes every refactoring of the listed files, whatever the [change type filter](../../GLOSSARY.md#change-type-filter), the [relationship kind filter](../../GLOSSARY.md#relationship-kind-filter) and the [reviewed marks](../../GLOSSARY.md#reviewed-mark) hide.
- **R17** With "Link code moved or extracted to another file" off, the list has no cross-file bullets.
- **R18** A [generated file](../../GLOSSARY.md#generated-file), and a file that is not analyzed, fails or times out, adds no bullet.
- **R19** At most 200 bullets are listed; after the limit the list ends with one italic line, such as `- _12 more refactorings left out._`.
- **R20** Declaration and file names are safe Markdown code spans, as in changes-tree/10 R11, and the list has no raw HTML.
- **R21** A summary still being computed is computed in the background with cancellation, and no comparison runs on the UI thread.
- **R22** "Copy Refactorings" puts the list on the clipboard as plain text, and the status bar shows `Refactorings copied (N)`.
- **R23** "Insert Refactorings" adds the list after the last line of the commit message, separated from it by one blank line, changes nothing else in the message, and is undone by one Undo.
- **R24** Into an empty commit message, "Insert Refactorings" puts the list alone, with no blank line before it.
- **R25** When no refactoring is found, neither action changes the clipboard or the commit message, and the status bar shows `No refactorings found`.
- **R26** When files were left out under R18, the status bar line adds how many, such as `Refactorings copied (4), 2 files not analyzed`.
- **R27** The list contains no source code, no heading, no footer and no plugin name, and neither action adds a notification to the IDE's notification list or sends anything outside the IDE.
- **R28** After "Insert Refactorings" added the list, a balloon at the commit message says so with the text of the status bar and an "Undo" link, which gives the message back as it was; the balloon goes away after 15 seconds or when the message changes.
- **R29** When "Insert Refactorings" changes nothing, the balloon says why, as the status bar does, and has no link: `No refactorings found`, or `Refactorings not inserted: the commit message is read-only`.

## Example

For a commit of `src/Cart.java`, with a rename and an extraction, `src/OrderService.java` and the new `src/OrderRepository.java`, between which `findByCustomer` moved, and `src/Parser.java`, with a medium-confidence rename, "Insert Refactorings" adds exactly:

```markdown
- Rename `total` to `sum` in `Cart.java` (12 usages)
- Extract `tax` from `total` in `Cart.java`
- Move `findByCustomer` from `OrderService.java` to `OrderRepository.java`
- Rename `parse` to `read` in `Parser.java` (candidate)
```

## Out of scope

- Inserting the list without the user asking, or writing a commit message's summary line.
- The structural outline's own context menu; "Copy Structural Summary" there already copies the file's rows.
- Pull request descriptions written through the GitHub or GitLab integrations, other than by pasting.
- [Code moves](../../GLOSSARY.md#code-move) inside declarations, and usages without their rename.
- A cross-file move or extraction whose other file is not listed, such as a file of the [change set](../../GLOSSARY.md#change-set) that is not selected or not included for commit.
- The merge window and [three-sided diffs](../../GLOSSARY.md#three-sided-diff).
- A setting for the wording, the heading or the order of the bullets.

## References

- [Details: design and tests](11-refactorings-for-commit-messages-details.md)
- [Copy the structural summary](10-copy-summary.md)
- [Refactorings view](../relationships/06-refactorings-view.md), [moves across files](../relationships/09-moves-across-files.md), [extractions across files](../relationships/10-extractions-across-files.md)
- [Roadmap: refactorings in commit messages](../../ROADMAP.md#refactorings-in-commit-messages)
- [RefactorInsight](../../RESEARCH.md#refactorinsight)
