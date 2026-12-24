# Refactoring-only commits

Status: implemented, 2026-12-15; R10 counts import-only file region changes as [outline/25](../outline/25-fold-quiet-declarations.md) decides them, 2026-12-15; R2 and R6 include `renamed` ([relationships/04](../relationships/04-rename-grouping.md) R25), 2026-12-22; R1, R3 and R6 amended, R20 and R21 added 2026-12-24

**Description:** When every change of the commit shown in the Git log's commit details is a move, a confident rename, a renamed usage, a formatting-only, comment-only or rewrite-only change or an import change, the commit details tree starts with a `Refactoring only` row, so a reviewer can skip the commit or read it last.

**Use case:** A reviewer walks through a branch of twenty commits in the Git log. Three of them move methods into a new class, rename a field and reformat a file. When they select one of these, the commit details tree shows `Refactoring only` above its files, and the reviewer moves on to the next commit instead of opening each file's diff to find out that nothing in it behaves differently.

## Requirements

- **R1** In the Git log's commit details tree, a [refactoring-only](../../GLOSSARY.md#refactoring-only) set of changes gets a first row, above the files, with the text `Refactoring only` or, with changed comments, the text of R20.
- **R2** The row ends, in grey, with the number of files and the labels found, in the order `moved`, `renamed`, `rename candidate`, `usages renamed`, `formatting-only`, `comment-only`, `rewrite-only`, `imports`, such as `4 files · moved, rename candidate, imports`.
- **R3** The row's tooltip says that every change is a move, a rename, a renamed usage, a formatting-only, comment-only or rewrite-only change or an import change, and that a rename candidate counts only when the evidence for it is strong.
- **R4** A set of changes that is not refactoring-only gets no row and no other mark.
- **R5** The changes are refactoring-only when the tree has at least one file and every file of the tree is refactoring-only.
- **R6** A file is refactoring-only when its [comparison engine](../../GLOSSARY.md#comparison-engine) analyzed it fully and every [declaration](../../GLOSSARY.md#declaration) row of its [structural outline](../../GLOSSARY.md#structural-outline), at every level, has only the [labels](../../GLOSSARY.md#label) `moved`, `renamed`, `rename candidate`, `usages renamed`, `formatting-only`, `comment-only` and `rewrite-only`, or no label, and no rename that R21 leaves out.
- **R7** Comment-only changes count whatever "Mark comment-only changes" is set to; rewrite-only changes count only for the equivalence rules the user turned on.
- **R8** A removed or added declaration counts when it is an end of a [cross-file move](../../GLOSSARY.md#cross-file-move) whose other end is in the same tree and whose code came over unchanged.
- **R9** A cross-file move with edits, a [cross-file extraction](../../GLOSSARY.md#cross-file-extraction), and any other added or removed declaration keep the changes from being refactoring-only.
- **R10** A [file region](../../GLOSSARY.md#file-region) change counts when it only adds, removes, reorders or changes import statements, as [outline/25](../outline/25-fold-quiet-declarations.md) decides for folding them; any other file region change does not.
- **R11** A file whose content is the same on both sides, such as a file only moved or renamed, counts.
- **R12** A [generated file](../../GLOSSARY.md#generated-file), whatever "Mark generated files" is set to, a binary file, a file with no comparison engine, and a file that is too large, failed, timed out or was analyzed only in part keep the changes from being refactoring-only.
- **R13** A tree with more than 500 files, and a tree that shows a file more than once, such as a merge commit with a change per parent, gets no row.
- **R14** The row appears only once the summary of every file of the tree is known, and the reviewer sees no row while summaries are still being computed.
- **R15** The row needs no comparison beyond the file summaries that [changes-tree/07](07-review-tree-summaries.md) already computes for the tree, and no commit is analyzed that the user has not selected.
- **R16** The [change type filter](../../GLOSSARY.md#change-type-filter), the [reviewed marks](../../GLOSSARY.md#reviewed-mark) and the "Show declarations in the Git log and pull requests" setting never change whether the row is shown.
- **R17** The row is not a change: selecting it selects no change, and the tree's selected changes, file count, diff preview and actions are the same as without it.
- **R18** "Mark refactoring-only commits in the Git log" ([settings/01](../settings/01-settings-page.md) R45) is on by default, and with it off the tree is as without this feature.
- **R19** With both "Show structural summary in the Changes tree" and "Show declarations in the Git log and pull requests" off, no summary is computed and no row is shown.
- **R20** The row's text is `Comments only` when `comment-only` is the only label found, and `Refactoring and comments only` when it is found with others, since changed comments need reading.
- **R21** A `rename candidate` counts only when its [confidence](../../GLOSSARY.md#confidence) is high; a weaker one may pair the wrong declarations and keeps the changes from being refactoring-only.

## Out of scope

- Marking commits in the log's table, as a column, an icon or a filter, which would need every listed commit analyzed.
- The changes of GitHub pull requests and GitLab merge requests, and the Local Changes and Commit tree.
- Calling a commit with an extraction, an inlining, a kind change or a signature change refactoring-only: the code left behind or changed is not checked.
- Usages in another file of a declaration renamed in this commit, which show as changed declarations ([relationships/04](../relationships/04-rename-grouping.md) R13).
- A package or namespace line changed because its file moved.
- Import changes in languages whose providers do not report import statements to outline/25, which covers Java, Kotlin, Scala, Python, Go, Rust, PHP, JavaScript and TypeScript; in the Tree-sitter languages, Groovy, SQL, CSS, the data and markup formats and the structure-view fallback, an import change keeps the commit unmarked.
- Proving that a refactoring-only commit behaves the same; the row repeats what the labels claim, no more.

## References

- [Details: design and tests](12-refactoring-only-commits-details.md)
- [Summaries in the Git log and pull requests](07-review-tree-summaries.md)
- [Fold quiet declarations](../outline/25-fold-quiet-declarations.md), [moves across files](../relationships/09-moves-across-files.md), [edits in moved code](../relationships/11-edits-in-moved-code.md)
- [ADR 0003](../../adr/0003-conservative-classification.md)
- [Roadmap: refactoring-only commits](../../ROADMAP.md#refactoring-only-commits)
- [RefactorInsight](../../RESEARCH.md#refactorinsight)
