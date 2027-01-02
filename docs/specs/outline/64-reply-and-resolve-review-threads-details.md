# Reply to and resolve review threads: details

Status: implemented, 2027-01-02

**Feature:** [Reply to and resolve review threads](64-reply-and-resolve-review-threads.md)

## Design

### 1. What the plugins offer (R7, R8, R11, R12)

The GitHub and GitLab plugins' sources were read on branches 251, 252, 253, 261, 262 and 263 and on the current main branch on 2027-01-02 ([ADR 0019](../../adr/0019-resolve-and-reply-through-each-plugins-thread-view-models.md)). The thread view models that [outline/29](29-review-thread-details-details.md) §1 reads offer, in every branch:

| | GitHub `GHPRCompactReviewThreadViewModel` | GitLab `GitLabMergeRequestDiscussionViewModel` |
| --- | --- | --- |
| Resolve and reopen (R7, R8) | `changeResolvedState()`, `canChangeResolvedState`, `isBusy`, all from the collaboration tools' public `CodeReviewResolvableItemViewModel` | the same |
| May reply (R11) | `canCreateReplies.value` | `replyVm.value != null` |
| Start a reply (R12) | `startWritingReply()`, which also asks the reply editor for the focus | `replyVm.value?.startWriting()`, whose reply model asks for the focus when it is created |
| Shown in the editor (R12, R24) | the inlay's `isVisible`, from the collaboration tools' `CodeReviewInlayModel`, and its `Hideable.hiddenState` | the same |

Both plugins run `changeResolvedState()` in their own coroutine scope, and on a failure they log it or drop it and keep the old state, which is what R10 asks for: SMART Diff shows what the view model says.

SMART Diff never touches `newReplyVm`, `newNoteVm`, `text`, `submit()` or `submitAsDraft()` (R13).

In both plugins an inlay's `isVisible` is false when the plugin's view option hides the thread or when the inlay's `hiddenState` is true; `hiddenState` is from the collaboration tools' experimental `Hideable` interface, and the gutter icon and "Show Review Threads" flip it (`toggleComments` calls `setHidden` on the line's inlays). So a thread with `isVisible` false and `hiddenState` false is hidden by the view option, such as a resolved thread under "unresolved only" or every thread under "don't show", and no toggle can show it (R24).

### 2. Adapters (R19, R23)

`ReviewInlay` gets the inlay's `visibility`, read in `ReviewCommentsAdapter.Models.inlays` under the source's guard: `SHOWN` when `isVisible.value`, `HIDDEN_BY_TOGGLE` when the inlay is `Hideable` with `hiddenState.value` true, otherwise `HIDDEN_BY_VIEW`. A thread hidden both ways reads `HIDDEN_BY_TOGGLE`; §6 handles it. `ReviewThreadInfo` gets three fields and a handle:

```kotlin
data class ReviewThreadInfo(
    val line: Int, val resolved: Boolean, val author: String?, val firstLine: String?, val replies: Int,
    val visibility: Visibility = Visibility.SHOWN, // SHOWN, HIDDEN_BY_TOGGLE or HIDDEN_BY_VIEW (R12, R24)
    val canChangeState: Boolean = false, // canChangeResolvedState && !isBusy (R7)
    val canReply: Boolean = false,       // R11
    val handle: ReviewThreadHandle? = null, // null when the writing guard is off (R19)
)

interface ReviewThreadHandle {
    fun changeResolvedState()  // R8
    fun show()                 // setHidden(false) on the thread's own inlay (R12)
    fun startReply()           // R12
}
```

The fields are in the data class, so a thread that becomes busy or resolvable redraws the popup through the same comparison as outline/29 details §6. Each source's handle keeps the view model and is equal to another handle only for the same view model object, so a poll that reads the same threads stays equal.

Two new guarded features, `REVIEW_THREAD_ACTIONS_GITHUB` ("resolving and replying to pull request threads from the outline") and `REVIEW_THREAD_ACTIONS_GITLAB`, cover reading the three fields, building the handle and each call of the handle. While a feature is off, the source fills the fields with their defaults and no handle, and the popup shows the threads without buttons and `Reply and resolve in the editor` (R19); the counts, previews and filter of outline/29 stay, because they run under the reading guards. A call that throws turns the feature off, and the next poll redraws the popup without buttons. The source classes stay the only ones that name the plugins' classes; [PLATFORM-API.md](../../PLATFORM-API.md) names the new features and the writing members in the plugins' package rows and gets a row for the experimental `com.intellij.collaboration.util.Hideable`; `CodeReviewResolvableItemViewModel` is public without an API status and needs no row, and `isVisible` is in the `CodeReviewInlayModel` row.

### 3. Opening the popup (R1 to R3, R20, R21)

`OutlinePanel` listens for single clicks: a click whose point `commentMarkAt(point)` finds a mark, while `controller.showsThreadDetails`, selects the row and calls `controller.showThreadPopup(item)` below the mark's cell bounds (R1). The double-click of [outline/28](28-comment-marks.md) R13 runs "Show Review Threads" only without thread details (outline/28 R13 is amended), so the first click of a double-click opens the popup and nothing toggles underneath it. Without details a single click does nothing new (R20).

"Reply or Resolve Threads", id `SmartDiff.ReplyOrResolveThreads`, is a `CommentMarkAction` with `needsThreadDetails = true`, after "Previous Unresolved Comment" in the `SmartDiff.ReviewComments` group, without a shortcut, and in `OutlinePanel.reviewedActionGroup` right after "Show Review Threads", since the navigation actions are in the "Go To" submenu (outline/33 R2, R4) (R3). It finds the row as `ShowReviewThreadsAction` does, the selected row or the row at the caret (R2), and from an editor shows the popup at the caret. The container tree and the refactorings view share the panel's mouse handling and the action, so R21 needs nothing more.

### 4. The popup (R4 to R6, R15, R16, R22)

`ReviewThreadPopup` in `ui.review` builds a `JBPopupFactory.createComponentPopupBuilder` popup: movable, not resizable, cancelled by a click outside or Escape, with the focus on the first thread (R15). The content is a header and one panel per thread in a `JBScrollPane` whose preferred height fits 6 threads (R6).

- The header: the row's name and `K unresolved` or `all resolved` (R4), and a "Next Unresolved" link on the right (R14).
- A thread panel: `author · line N` in bold, where N is `ReviewThreadInfo.line + 1`, `old line N` for a thread on the [old side](../../GLOSSARY.md#old-side), then the first line, then `resolved` and `+N replies` in grey, and the buttons "Resolve" or "Reopen", and "Reply", as small `JButton`s (R5, R7, R11). A thread without text shows its author only.
- Up and Down move the focus between thread panels, Tab between the buttons of the focused one (R15). Escape, bound on the popup's content, closes the popup, and the popup's focus return puts the focus back where it was.
- Each button's accessible name is `Resolve thread by <author>`, `Reopen thread by <author>` or `Reply to thread by <author>`, and `Review thread` stands in for a missing author (R16).

The panels come from a new pure function, `ReviewThreadPopupModel.of(row, threads, previousOrder)`, not from `ReviewThreadPreview.lines`, which stops at 5 threads and joins the author and the text: it takes `ReviewThreadPreview.ordered` for the first order, keeps every thread, and gives each its header, text and notes separately (R5, R6). It also returns the order it used, so the next update keeps it (R25, §5). What the popup shows is that model, `(title, threads, next)`, so the texts and the enabled states are tested without a UI. The popup adds nothing to the outline rows and changes none of their state (R22).

### 5. Following the plugin (R9, R10, R17, R18)

The popup keeps its `OutlineItem` and its side. On each 500 ms tick of `OutlineController.pollComments()` (outline/29 details §6) that changed the threads, the controller asks `CommentMarks.count` for the row's threads over every row before the outline's own filters, as `unresolvedNodes` does, and gives the popup its new model, built with the popup's current order: a thread keeps its place, found by its handle's view model, a new thread goes to the end and a gone one is dropped, and the focused panel keeps the focus (R25), so a row that "Show Only Unresolved Comments" hides keeps its popup (R18). "Resolve" disables itself as soon as the view model is busy, and the new state shows within one tick of the plugin's change (R9). When the plugin drops a failure, the state does not change and neither does the popup (R10).

The controller closes the popup when the outline shows another file, in `dispose()`, and when the row has no threads left (R17).

### 6. Reply (R12, R13)

"Reply" is disabled, with the tooltip of R24, while the thread's visibility is `HIDDEN_BY_VIEW`. Otherwise it closes the popup, then on the thread's editor: when the visibility is `HIDDEN_BY_TOGGLE`, `handle.show()` calls `setHidden(false)` on that thread's own inlay, not `toggleComments`, which would hide the line's other threads when one of them is shown; if `isVisible` is still false right after, the view option hides it too, so the inlay is hidden again, the popup stays open and the thread's "Reply" turns disabled with the tooltip of R24 until the popup is opened again; `DiffUtil.scrollEditor(editor, line, false)` brings the line into view with the caret follow suppressed, as `goToCommentedChange` does; and `handle.startReply()` opens the plugin's reply editor. Both plugins keep the focus request until their reply editor is shown, so the focus lands there even when the thread was hidden a moment before (R12). SMART Diff reads nothing of the reply (R13).

### 7. Next Unresolved (R14)

The link calls `goToCommentedChange(forward = true, unresolvedOnly = true, from = item)` with the popup's own `OutlineItem` as the origin, not the outline's selection, which can be another row when the popup was opened from an editor's caret (R2), and then opens the popup for the newly selected row. It is enabled while `ReviewNavigation.next` finds a shown row with an unresolved thread after that origin. For a row hidden by R18, the origin is the hidden row's place among the unfiltered rows, so the reviewer goes on from where they were.

## Tests

| Requirement | Check |
| --- | --- |
| R4 to R7, R11, R16, R19, R25 | `ReviewThreadPopupModelTest` (pure): the title with unresolved and all resolved, the order, `line N` and `old line N` counted from 1 for a 0-based line, `resolved` and `+N replies`, a thread without text, the buttons and their enabled states with a busy thread and without permission, the accessible names, no handle giving `Reply and resolve in the editor` |
| R7, R8, R11, R12, R19 | `GitHubReviewThreadsTest` and `GitLabReviewThreadsTest`, on the bundled plugins with fake view models in the real inlay classes: the fields from `canChangeResolvedState`, `isBusy`, `canCreateReplies` and `replyVm`; the handle calls `changeResolvedState()`, `startWritingReply()` and `replyVm.startWriting()`; a throwing member turns off only the writing feature |
| R1, R20 | `ReviewThreadPopupEditorTest` `test outline 64 R1 R20 a click on the mark opens the popup only with thread details`, and the double-click toggling threads without details |
| R2, R3 | `test outline 64 R2 R3 the action opens the popup from the outline and either editor, registered without a shortcut and hidden without details` |
| R8 to R10 | `test outline 64 R8 R9 R10 resolve and reopen follow the view model within one poll`, with a fake view model that changes, and one that drops the change |
| R24 | `GitHubReviewThreadsTest`, `GitLabReviewThreadsTest`: the three visibilities from `isVisible` and `hiddenState`; `ReviewThreadPopupEditorTest` `test outline 64 R24 reply is disabled on a thread the view option hides`, also on one hidden both ways, and enabled again in the next popup once the option shows it |
| R25 | `ReviewThreadPopupModelTest` `test outline 64 R25 the order stays after resolving and a new thread goes last`; `ReviewThreadPopupEditorTest` `test outline 64 R25 the focus stays on the pressed button` |
| R12, R13 | `test outline 64 R12 reply shows a thread hidden with its gutter icon, scrolls to it and starts the plugin's reply`, with another thread on the line still shown; `ArchitectureTest` `test outline 64 R13 no class reads or sends a reply's text` |
| R14 | `test outline 64 R14 next unresolved selects the next row and opens its popup`, from a shown and a hidden row, disabled at the last one |
| R15 | `test outline 64 R15 up and down move between threads, tab between buttons and escape closes`: the bindings, the buttons' focus order, and Escape closing the popup. That the focus returns to its owner is the platform popup's own, and the manual check covers it |
| R17, R18 | `test outline 64 R17 the popup closes with the file and when its threads are gone`; `test outline 64 R18 the popup stays when the filter hides its row` |
| R21 | `test outline 64 R21 the popup opens from the container tree and the refactorings view` |
| R22 | `test outline 64 R22 the rows are the same with the popup open` |
| R23 | `OptionalDescriptorTest`, `PluginLoadingTest` |

Manual check, with the pull and merge request of [outline/29](29-review-thread-details-details.md#tests): click `1/2`, resolve the open thread and see the mark turn grey, reopen it, reply to it and see the plugin's reply editor open with the focus in it, post the reply and see `+1 replies`, step with "Next Unresolved", press Escape and see the focus back in the outline, and double-click a mark and check that the popup stays open. Repeat with the plugin showing only unresolved threads, and see Reply disabled on the resolved one, and on GitLab with a draft reply. Run it on 2025.1 and on the newest release.

## Open questions

1. **Marketplace:** as ADR 0018's open question, whether the Marketplace's verification flags the Kotlin `internal` inlay classes.
2. **A failed change:** both plugins drop a failed resolve without a message today. If the manual check shows that reviewers miss it, the popup could say `Not changed` when the state has not moved 5 s after the view model stopped being busy.
