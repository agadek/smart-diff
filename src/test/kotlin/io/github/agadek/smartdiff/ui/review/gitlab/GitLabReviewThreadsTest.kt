package io.github.agadek.smartdiff.ui.review.gitlab

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.FakeCall
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ReviewThreadVisibility
import io.github.agadek.smartdiff.ui.review.ThreadInlayFakes
import io.github.agadek.smartdiff.ui.review.WITHOUT_WRITING_MEMBERS
import io.github.agadek.smartdiff.ui.review.fake
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.gitlab.api.GitLabRestIdData
import org.jetbrains.plugins.gitlab.api.dto.GitLabUserDTO
import org.jetbrains.plugins.gitlab.ui.comment.GitLabDiscussionReplyViewModel
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel.NoteItem
import org.jetbrains.plugins.gitlab.ui.comment.GitLabNoteViewModel
import org.jetbrains.plugins.gitlab.ui.comment.NewGitLabNoteViewModel
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GitLab plugin's real inlay classes around fake discussion view models (outline/29 R3 to R5, R9, R21, R22). */
class GitLabReviewThreadsTest {

    @Before
    fun plugins() {
        ReviewCommentsAdapter.pluginsEnabledForTests = true
    }

    @After
    fun reset() {
        ApiGuard.resetForTests()
        ReviewCommentsAdapter.pluginsEnabledForTests = null
    }

    private var ids = 0

    private fun noteVm(username: String, body: String, draft: Boolean = false): GitLabNoteViewModel = fake(
        GitLabNoteViewModel::class.java,
        mapOf(
            "getId" to GitLabRestIdData("note-${ids++}"),
            "getAuthor" to GitLabUserDTO("gid://gitlab/User/1", username, username, null, "https://gitlab.example/$username"),
            "getBody" to MutableStateFlow(body),
            "isDraft" to draft,
        ),
    )

    private fun note(username: String, body: String = "Looks off", draft: Boolean = false): NoteItem = NoteItem.Note(noteVm(username, body, draft))

    private fun discussion(resolved: Boolean, vararg notes: NoteItem): GitLabMergeRequestDiscussionViewModel = fake(
        GitLabMergeRequestDiscussionViewModel::class.java,
        // The inlay's key is the discussion's id, read when the inlay is made.
        mapOf("getId" to GitLabRestIdData("${ids++}"), "getNotes" to MutableStateFlow(notes.toList()), "isResolved" to MutableStateFlow(resolved)) + WITHOUT_WRITING_MEMBERS,
    )

    @Test
    fun `test outline 29 R3 R4 R5 R9 discussions with text, without draft notes and new discussions`() {
        // outline/29-review-thread-details R3, R4, R5, R9
        val threads = GitLabReviewThreads.read(
            listOf(
                ReviewInlay(ThreadInlayFakes.gitLabDiscussion(discussion(false, note("ana", "\n**Why** not `parse`?\nsecond"), note("bo", draft = true)), 4), 4),
                ReviewInlay(ThreadInlayFakes.gitLabDiscussion(discussion(true, note("bo"), NoteItem.Expander(2) {}, note("ana")), 6), 6),
                // R5: a draft note and a new discussion are left out.
                ReviewInlay(ThreadInlayFakes.gitLabDraftNote(noteVm("ana", "draft"), 7), 7),
                ReviewInlay(ThreadInlayFakes.gitLabNewDiscussion(fake(NewGitLabNoteViewModel::class.java, emptyMap()), 8), 8),
            ),
        )
        assertEquals(
            listOf(
                ReviewThreadInfo(4, resolved = false, author = "ana", firstLine = "**Why** not `parse`?", replies = 0),
                ReviewThreadInfo(6, resolved = true, author = "bo", firstLine = "Looks off", replies = 3),
            ),
            threads,
        )
    }

    @Test
    fun `test outline 29 R22 another plugin's inlays and a turned off guard`() {
        // outline/29-review-thread-details R22
        assertNull(GitLabReviewThreads.read(listOf(ReviewInlay(Any(), 1))))
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREAD_TEXT, NoSuchMethodError("gone"))
        val threads = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(discussion(false, note("ana")), 1), 1)))
        assertEquals("the text guard leaves the counts", listOf(ReviewThreadInfo(1, false, "ana", null, 0)), threads)
    }

    /** A discussion whose writing members record their calls (outline/64). */
    private inner class Writable(canChange: Boolean = true, busy: Boolean = false, canReply: Boolean = true) {
        val resolved = MutableStateFlow(false)
        val calls = mutableListOf<String>()
        private val reply = fake(GitLabDiscussionReplyViewModel::class.java, mapOf("startWriting" to FakeCall { calls += "startWriting" }))
        val vm: GitLabMergeRequestDiscussionViewModel = fake(
            GitLabMergeRequestDiscussionViewModel::class.java,
            mapOf(
                "getId" to GitLabRestIdData("${ids++}"),
                "getNotes" to MutableStateFlow(listOf(note("ana"))),
                "isResolved" to resolved,
                "getCanChangeResolvedState" to MutableStateFlow(canChange),
                "isBusy" to MutableStateFlow(busy),
                "getReplyVm" to MutableStateFlow(if (canReply) reply else null),
                "changeResolvedState" to FakeCall { calls += "changeResolvedState"; resolved.value = !resolved.value },
            ),
        )
    }

    @Test
    fun `test outline 64 R7 R8 R11 R12 R24 the discussion's state and writes through the plugin`() {
        // outline/64-reply-and-resolve-review-threads R7, R8, R11, R12, R24
        val writable = Writable()
        val view = MutableStateFlow(true)
        val inlay = ThreadInlayFakes.gitLabDiscussion(writable.vm, 2, view)
        fun read(visibility: ReviewThreadVisibility = ReviewThreadVisibility.SHOWN) =
            GitLabReviewThreads.read(listOf(ReviewInlay(inlay, 2, visibility)))!!.single()
        val thread = read()
        assertTrue("R7", thread.canChangeState)
        assertTrue("R11", thread.canReply)
        val handle = thread.handle!!
        assertEquals("the same view model gives an equal handle", handle, read().handle)
        handle.changeResolvedState()
        assertTrue("R8", writable.resolved.value)
        handle.startReply()
        assertEquals(listOf("changeResolvedState", "startWriting"), writable.calls)
        assertEquals("R24", ReviewThreadVisibility.HIDDEN_BY_VIEW, read(ReviewThreadVisibility.HIDDEN_BY_VIEW).visibility)

        view.value = false
        assertFalse("hidden by the view option: show cannot", handle.show())
        view.value = true
        (inlay as com.intellij.collaboration.util.Hideable).setHidden(true)
        assertTrue("hidden with the gutter icon: show unhides it", handle.show())
        assertFalse(inlay.hiddenState.value)

        val busy = Writable(busy = true, canReply = false)
        val locked = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(busy.vm, 3), 3)))!!.single()
        assertFalse("R7: busy", locked.canChangeState)
        assertFalse("R11: no reply model", locked.canReply)
        locked.handle!!.changeResolvedState()
        assertEquals("a busy discussion is not changed again", emptyList<String>(), busy.calls)
    }

    @Test
    fun `test outline 64 R19 a turned off writing guard leaves the details without a handle`() {
        // outline/64-reply-and-resolve-review-threads R19
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREAD_ACTIONS_GITLAB, NoSuchMethodError("startWriting"))
        val thread = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(Writable().vm, 1), 1)))!!.single()
        assertNull(thread.handle)
        assertEquals("the details stay", "ana", thread.author)
        assertNotNull(thread.firstLine)
    }
}
