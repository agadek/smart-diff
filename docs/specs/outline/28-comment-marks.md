# Comment marks in the outline

Status: implemented, 2026-12-14; R13 amended with [outline/64](64-reply-and-resolve-review-threads.md) R1, 2027-01-02 (proposed)

**Description:** In a [review diff](../../GLOSSARY.md#review-diff), each outline row whose code has [review threads](../../GLOSSARY.md#review-thread) gets a [comment mark](../../GLOSSARY.md#comment-mark), kept up to date while threads are added or hidden. "Next Commented Change" and "Previous Commented Change" step through those rows, and "Show Review Threads" shows or hides a row's threads in the editor, where the reviewer replies and resolves them.

**Use case:** A reviewer comes back to a pull request after the author answered their comments. In the outline they see at once which methods have threads, step from one to the next with a shortcut and read and answer each thread in place, instead of scrolling the whole diff looking for the comment icons in the gutter.

## Requirements

- **R1** "Show review comments in the outline", in the "Interface" group of the settings page after "Show review buttons on changes", is on by default.
- **R2** While it is on, in a review diff each change row whose range contains a line with a review thread, on either side, ends with a comment mark: the number of such lines and a comment icon.
- **R3** A line counts only for the innermost row whose range contains it, on the side of the editor the thread is in.
- **R4** A container shown only for its children never gets a comment mark of its own.
- **R5** The mark's tooltip and the row's accessible name say `Review comments on N lines`, or `on 1 line`.
- **R6** A review thread that the plugin hides, such as a resolved one while the plugin hides resolved threads, is not counted.
- **R7** A comment mark appears, changes or disappears within 1 s after a thread is added, hidden, shown or removed, without comparing again.
- **R8** While at least one line in the file has a review thread, the status line of [review navigation](16-review-navigation.md) shows `Comments on N lines` after the reviewed count and after `K to review later` when that part is shown ([outline/26](26-review-buttons.md) R28), then `, M outside the outline` when M of them are on no shown change row.
- **R9** "Next Commented Change" and "Previous Commented Change" select the next or previous change row with a comment mark, the same way "Next Change" does, and leave the selection as it is at the last or first one.
- **R10** They skip rows the [change type filter](../../GLOSSARY.md#change-type-filter), Hide Reviewed or the find field hides.
- **R11** After selecting a row they bring the row's first line with a review thread into view in its editor.
- **R12** "Show Review Threads" on a row with a comment mark shows or hides the threads on each of the row's commented lines in the editor, as a click on the plugin's gutter icon of each line does.
- **R13** Without thread details ([outline/29](29-review-thread-details.md) R22), double-clicking a row's comment mark runs "Show Review Threads" on that row; with them, a click opens the [thread popup](../../GLOSSARY.md#thread-popup) ([outline/64](64-reply-and-resolve-review-threads.md) R1).
- **R14** The three actions are in the outline's context menu and in Keymap under SMART Diff, without default shortcuts, and are shown only in a review diff.
- **R15** They work the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view), and from either editor.
- **R16** Comment marks never change the rows' order, labels, counts, filter or [reviewed marks](../../GLOSSARY.md#reviewed-mark).
- **R17** With the setting off, or outside a review diff, the outline is the same as before this feature.
- **R18** Changing the setting updates open outlines without comparing again.
- **R19** The plugin loads, and every other feature is unchanged, when the GitHub and GitLab plugins are missing or disabled, or when their review classes change.

## Out of scope

- Resolved or unresolved state, the number of threads or comments, the authors and the comment text: the plugins share none of them through a public or plugin-neutral API ([ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)); [outline/29](29-review-thread-details.md) adds them through each plugin's own classes.
- A "with comments" option in the change type filter; [outline/29](29-review-thread-details.md) R15 adds "Show Only Unresolved Comments".
- Comment marks in the Changes tree and the review trees, and on the other file of a [cross-file move](../../GLOSSARY.md#cross-file-move).
- SMART Diff's own comment popup for reading, replying and resolving: [outline/64](64-reply-and-resolve-review-threads.md).
- The unified diff viewer, the merge window and three-sided diffs.

## References

- [Details: design and tests](28-comment-marks-details.md)
- [Comment on a change](27-comment-on-a-change.md), [ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)
- [Review thread details in the outline](29-review-thread-details.md), which builds on these marks
- [Review navigation](16-review-navigation.md), [find in the outline](18-find-in-outline.md), [reviewed marks](12-reviewed-marks.md)
- [Settings page](../settings/01-settings-page.md) R44
