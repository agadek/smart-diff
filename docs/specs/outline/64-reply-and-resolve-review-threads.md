# Reply to and resolve review threads

Status: implemented, 2027-01-02

**Description:** In a [review diff](../../GLOSSARY.md#review-diff) with thread details, a click on a row's [comment mark](../../GLOSSARY.md#comment-mark) opens the [thread popup](../../GLOSSARY.md#thread-popup): a short list of the row's [review threads](../../GLOSSARY.md#review-thread), where each one can be resolved or reopened, and answered in the GitHub or GitLab plugin's own reply editor. From the popup the reviewer steps to the next row with an [unresolved thread](../../GLOSSARY.md#unresolved-thread).

**Use case:** A reviewer comes back to a pull request after the author answered. The outline shows `2/3` on `total(Order)`. They click the mark, read that one question was answered, resolve it, open a reply to the other one, and then go to the next method with open questions, without hunting for each thread's inline view in the editor.

## Requirements

- **R1** While the outline has thread details ([outline/29](29-review-thread-details.md) R3), a click on a row's comment mark selects the row and opens the thread popup for it, below the mark.
- **R2** "Reply or Resolve Threads" opens the thread popup for the selected row, or for the row at the caret of the editor it is used in, when that row has a comment mark.
- **R3** "Reply or Resolve Threads" is in the outline's context menu among the row's own actions, right after "Show Review Threads" ([outline/33](33-shorter-outline-context-menu.md) R1, R4), and in Keymap under SMART Diff after "Previous Unresolved Comment", without a default shortcut, and is shown only in a review diff with thread details.
- **R4** The popup's title is the row's name and `K unresolved`, or `all resolved`.
- **R5** The popup lists every thread of the row, first in the order of the mark's tooltip (outline/29 R9): the author, `line N` on its side, counted from 1, the first line of its first comment, and `resolved` and `+N replies` when they apply.
- **R6** The popup shows at most 6 threads at once and scrolls to the others.
- **R7** Each unresolved thread has a "Resolve" button and each resolved thread a "Reopen" button, enabled only while the plugin lets the user change that thread's state and is not already changing it.
- **R8** "Resolve" and "Reopen" change the thread's state in the pull or merge request as the plugin's own buttons do, and the popup stays open.
- **R9** Within 1 s after the plugin has changed a thread, the popup, the comment mark, the status line and "Show Only Unresolved Comments" show its new state, without comparing again.
- **R10** When the plugin fails to change a thread's state, the popup and the comment mark keep its old state.
- **R11** Each thread has a "Reply" button, enabled only while the plugin lets the user reply to that thread.
- **R12** "Reply" closes the popup, shows the thread in its editor when it was hidden with the plugin's gutter icon or "Show Review Threads", brings it into view and opens the plugin's reply editor on it with the keyboard focus in it.
- **R13** The reply is written, posted or kept as a draft in the plugin's reply editor; SMART Diff never reads, keeps or sends its text.
- **R14** The popup's title bar has "Next Unresolved", enabled while a later shown row has an unresolved thread, which selects that row as "Next Unresolved Comment" does (outline/29 R13, R14) and opens its popup.
- **R15** In the popup, Up and Down move between the threads, Tab moves between the buttons, and Escape closes the popup and returns the focus to where it was.
- **R16** Each button's accessible name says what it does and whose thread it is, such as `Resolve thread by reviewer-a`.
- **R17** The popup closes when the outline shows another file, when the diff window closes, and when its row has no threads left.
- **R18** When resolving the last unresolved thread of a row hides the row, as "Show Only Unresolved Comments" does (outline/29 R16), the popup stays open until it is closed or "Next Unresolved" is used.
- **R19** When the plugin's members that resolve or start a reply are missing or changed, the popup lists the threads without buttons and says `Reply and resolve in the editor`, and every other feature is unchanged.
- **R20** Without thread details (outline/29 R22), a click on a comment mark does what it did before this feature, and the popup and "Reply or Resolve Threads" are not shown.
- **R21** The popup and "Reply or Resolve Threads" work the same way in the [container tree](../../GLOSSARY.md#container-tree) and the [refactorings view](../../GLOSSARY.md#refactorings-view).
- **R22** Opening the popup never changes the rows' order, labels, counts or [reviewed marks](../../GLOSSARY.md#reviewed-mark), and the outline rows get nothing new to show.
- **R23** The plugin loads, and every other feature is unchanged, when the GitHub and GitLab plugins are missing or disabled.
- **R24** When the plugin's own view options hide a thread in the editor, such as a resolved thread while it shows only unresolved ones, that thread's "Reply" is disabled and its tooltip says `Hidden by the plugin's view options`.
- **R25** While the popup is open its threads keep their order, so a resolved or reopened thread stays in its place with the focus on its button, and a thread added meanwhile goes to the end.

## Out of scope

- Typing a reply in the popup itself ([ADR 0019](../../adr/0019-resolve-and-reply-through-each-plugins-thread-view-models.md)).
- The full text of every comment, reactions, suggested changes and editing or deleting a comment: they stay in the plugin's inline thread.
- Comment text filled in from the change, such as `total(Order), changed:`.
- Comment marks and the popup in the Changes tree and the review trees.
- The unified diff viewer, the merge window and three-sided diffs.

## References

- [Details: design and tests](64-reply-and-resolve-review-threads-details.md)
- [ADR 0019](../../adr/0019-resolve-and-reply-through-each-plugins-thread-view-models.md), [ADR 0018](../../adr/0018-review-thread-details-through-each-plugins-thread-view-models.md)
- [Review thread details](29-review-thread-details.md), [comment marks](28-comment-marks.md), [comment on a change](27-comment-on-a-change.md)
