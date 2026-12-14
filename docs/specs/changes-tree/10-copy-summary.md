# Copy the structural summary

Status: implemented, 2026-11-30

**Description:** "Copy Structural Summary" puts the [summary lines](../../GLOSSARY.md#summary-line) and [declaration](../../GLOSSARY.md#declaration) rows of selected files, or one file's [structural outline](../../GLOSSARY.md#structural-outline), on the clipboard as Markdown.

**Use case:** An author selects the files of a pull request in Local Changes, copies their structural summary, and pastes a ready list of files and declarations into the pull request description instead of retyping it.

## Requirements

- **R1** "Copy Structural Summary" is in the context menu of the Changes tree, the Commit tool window, the Git log's changes tree, the GitHub pull request changes tree and the GitLab merge request changes tree.
- **R2** The action is enabled when the selection contains a file row, or a directory or change-list row with at least one file under it.
- **R3** The structural outline's context menu and toolbar overflow have the same action for that one file.
- **R4** The copied text lists each selected file once, in tree order, up to 500 files.
- **R5** A file bullet is ``- `path`: summary``, with the path relative to the project, the summary text the tree shows and its parts separated by commas instead of middle dots.
- **R6** A file without a summary shows its change type, `added`, `deleted` or `modified`, and a file with a reason shows that reason.
- **R7** Each file bullet is followed by bullets for its change rows. Section and group rows, a declaration row with no change of its own and the `No refactorings found` message are omitted, and their children stay at that level. Relationship, evidence, usage and moved-code rows are always copied, even when their only label is hidden.
- **R8** One declaration line carries its full title path, uses ` › ` between title parts, puts each part in a Markdown code span, and puts the row's [labels](../../GLOSSARY.md#label), if it has any, after `: `.
- **R9** Relationship, extraction, inlining and moved-code rows use the titles, labels and notes their tree rows show, and omit `high` confidence while quieter rows are on.
- **R10** The text includes every reported change, including hidden and reviewed changes, without saying which ones the current reviewer hid.
- **R11** Paths and titles are safe Markdown code spans even when they contain backticks or Markdown punctuation, and the copied text has no raw HTML.
- **R12** The clipboard gets the Markdown as plain text and no other format.
- **R13** At most 2 000 declaration lines are copied; after either limit the text ends with one italic line that gives the numbers of files and declaration lines left out.
- **R14** A summary still being computed is computed in the background with cancellation before the text is copied, and no comparison runs on the UI thread.
- **R15** A file that fails or times out while being computed shows its reason.
- **R16** After copying N files, the status bar shows `Structural summary copied (1 file)` or `Structural summary copied (N files)`, and no notification opens.
- **R17** The copied text contains no source code, no footer and no plugin name.
- **R18** The action sends nothing outside the IDE; the user decides where to paste the text.

## Example

For three selected files, one Java file with a rename and an extraction, one added file and one file over the analysis limit, the copied text is exactly:

```markdown
- `src/Cart.java`: 1 extracted, 1 rename candidate
  - `class Cart` › `method total → sum()`: rename candidate
  - `class Cart` › `method tax()`: added, extracted from total()
- `src/NewService.java`: 1 added
  - `class NewService`: added
- `src/generated/Large.java`: not analyzed: too large
```

## Out of scope

- Inserting the text into a commit message or pull request description automatically; [changes-tree/11](11-refactorings-for-commit-messages.md) adds a list of refactorings to the commit message when the author asks.
- HTML, JSON or file export, and a command-line interface.
- The merge outline and [three-sided diffs](../../GLOSSARY.md#three-sided-diff).
- AI-written prose about the change.
- Marking a copied change as hidden or reviewed.

## References

- [Details: design and tests](10-copy-summary-details.md)
- [Changes tree summary](01-changes-tree-summary.md)
- [Declarations in the Changes tree](02-changes-tree-declarations.md)
- [Coverage and scale](03-coverage-and-scale.md)
- [Summaries for added and deleted files](06-added-deleted-file-summaries.md)
- [Summaries in the Git log and pull requests](07-review-tree-summaries.md)
- [Structural outline](../outline/01-structural-outline.md)
- [Product scope](../README.md#product-scope) P1, P3 and P7

## Open questions

- Whether a later opt-in setting adds `Summarized by SMART Diff` as a footer; this feature adds no footer.
