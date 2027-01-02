# Review thread details in the outline

Status: implemented, 2026-12-21; R15 and R25 amended 2026-12-24; R1 and R2 retired and R3 amended with [calmer settings](../settings/05-calmer-settings.md) R10, 2026-12-24; R21 amended with [outline/64](64-reply-and-resolve-review-threads.md), 2027-01-02 (proposed)

**Description:** In a [review diff](../../GLOSSARY.md#review-diff), each [comment mark](../../GLOSSARY.md#comment-mark) counts the row's [review threads](../../GLOSSARY.md#review-thread), stands out while any of them is an [unresolved thread](../../GLOSSARY.md#unresolved-thread), and previews the threads in its tooltip. "Next Unresolved Comment" and "Previous Unresolved Comment" step through the rows with unresolved threads, and "Show Only Unresolved Comments" in the [change type filter](../../GLOSSARY.md#change-type-filter) menu hides every other row.

**Use case:** A reviewer comes back to a pull request with twenty threads, most of them already resolved. They want to see which methods still have open questions, read what was said without opening each thread, and walk through only the open ones until none is left.

## Requirements

- **R1** *(retired)* "Show review thread details in the outline" is gone; the details follow "Show review comments in the outline" ([settings/05](../settings/05-calmer-settings.md) R10).
- **R2** *(retired)* See R1.
- **R3** While "Show review comments in the outline" is on and the GitHub or GitLab plugin gives thread details, a comment mark shows the number of review threads on the row's lines instead of the number of lines.
- **R4** A resolved thread counts, whether or not the plugin shows it in the editor.
- **R5** A draft comment that is not yet published, and a new comment still being written, do not count, and a reply that is not yet published is left out of `+N replies` (R9).
- **R6** A comment mark with at least one unresolved thread shows the number of unresolved threads in the outline's accent colour, followed by `/` and the number of threads when some are resolved.
- **R7** A comment mark whose threads are all resolved shows its count in the grey style of the row's other labels, as before this feature.
- **R8** The mark's tooltip and the row's accessible name say `N review threads, K unresolved`, or `N review threads, all resolved`, or `1 review thread, unresolved` or `1 review thread, resolved`.
- **R9** Below that line, the mark's tooltip lists each thread, unresolved ones first and then in line order: the author, the first line of its first comment shortened to 80 characters, and `resolved` and `+N replies` when they apply.
- **R10** The tooltip lists at most 5 threads, then `+N more`.
- **R11** A comment mark's count, colour and tooltip change within 1 s after a thread is added, resolved, reopened or answered, without comparing again.
- **R12** While at least one review thread in the file is unresolved, the status line of [review navigation](16-review-navigation.md) shows `, K unresolved` right after the `Comments on N lines` part of [outline/28](28-comment-marks.md) R8 and before its `, M outside the outline` part, where K counts every unresolved thread in the file, on a shown change row or not.
- **R13** "Next Unresolved Comment" and "Previous Unresolved Comment" select the next or previous change row with an unresolved thread, the same way "Next Commented Change" does, and leave the selection as it is at the last or first one.
- **R14** After selecting a row they bring the row's first line with an unresolved thread into view in its editor.
- **R15** The outline's change type filter menu has "Show Only Unresolved Comments" after "Hide Reviewed" ([outline/12](12-reviewed-marks.md) R12), shown only in a review diff with thread details.
- **R16** While "Show Only Unresolved Comments" is on, the outline hides every change row without an unresolved thread, keeping the containers of the rows it shows, and the [summary line](../../GLOSSARY.md#summary-line) counts the hidden rows in `N hidden`.
- **R17** "Show Only Unresolved Comments" applies to the diff window it is switched in, starts off in every new diff window, and does not change the filter the outline and the [Changes tree](../../GLOSSARY.md#changes-tree) share.
- **R18** While "Show Only Unresolved Comments" is on and no row has an unresolved thread, the outline says "No unresolved comments".
- **R19** The two navigation actions are in the outline's context menu after "Show Review Threads" and in Keymap under SMART Diff, without default shortcuts, and are shown only in a review diff with thread details.
- **R20** They work the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view), and from either editor.
- **R21** Thread details never change the rows' order, labels, counts or [reviewed marks](../../GLOSSARY.md#reviewed-mark), and never resolve, reply to or post a thread on their own; only the buttons of [outline/64](64-reply-and-resolve-review-threads.md) do.
- **R22** With "Show review comments in the outline" off, or when the plugin's thread classes are missing or changed, comment marks, their actions and the status line are those of [outline/28](28-comment-marks.md).
- **R23** Changing "Show review comments in the outline" updates open outlines without comparing again.
- **R24** The plugin loads, and every other feature is unchanged, when the GitHub and GitLab plugins are missing or disabled, or when their thread classes change.
- **R25** While "Show Only Unresolved Comments" and "Review Later Only" ([outline/52](52-clear-outline-filters.md) R5) are both on, the outline shows only change rows that are flagged for later and have an unresolved thread, and with none left it says "No unresolved comments" (R18).

## Out of scope

- Resolving, replying to or posting a thread from SMART Diff, and SMART Diff's own comment popup: [outline/64](64-reply-and-resolve-review-threads.md) adds resolving, reopening and starting a reply.
- Comment text filled in from the change, such as `applyDiscount: signature changed`.
- Comment marks and thread details in the Changes tree and the review trees, and on the other file of a [cross-file move](../../GLOSSARY.md#cross-file-move).
- Threads on lines outside every shown change row, beyond the counts of the status line.
- The comment text's formatting, images, reactions and suggested changes in the preview.
- The unified diff viewer, the merge window and three-sided diffs.

## References

- [Details: design and tests](29-review-thread-details-details.md)
- [ADR 0018](../../adr/0018-review-thread-details-through-each-plugins-thread-view-models.md), [ADR 0017](../../adr/0017-review-comments-through-the-collaboration-tools-editor-model.md)
- [Comment marks in the outline](28-comment-marks.md), [comment on a change](27-comment-on-a-change.md)
- [Review navigation](16-review-navigation.md), [change type filter](03-change-type-filter.md), [review buttons](26-review-buttons.md) R24
- [Settings page](../settings/01-settings-page.md) R46
