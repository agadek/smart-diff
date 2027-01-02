package io.github.agadek.smartdiff.ui.review.github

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
import org.jetbrains.plugins.github.api.data.GHActor
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel.CommentItem
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel
import org.jetbrains.plugins.github.pullrequest.ui.editor.GHPRReviewNewCommentEditorViewModel
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GitHub plugin's real inlay classes around fake thread view models (outline/29 R3 to R5, R21, R22). */
class GitHubReviewThreadsTest {

    @Before
    fun plugins() {
        ReviewCommentsAdapter.pluginsEnabledForTests = true
    }

    @After
    fun reset() {
        ApiGuard.resetForTests()
        ReviewCommentsAdapter.pluginsEnabledForTests = null
    }

    private fun comment(login: String, pending: Boolean = false): CommentItem = CommentItem.Comment(
        fake(
            GHPRReviewThreadCommentViewModel::class.java,
            mapOf(
                "getAuthor" to fake(GHActor::class.java, mapOf("getLogin" to login)),
                "isPending" to MutableStateFlow(pending),
                // The body view model is a final class of the plugin; without one the preview shows the author only.
                "getBodyVm" to null,
            ),
        ),
    )

    private fun thread(resolved: Boolean, vararg comments: CommentItem): GHPRCompactReviewThreadViewModel = fake(
        GHPRCompactReviewThreadViewModel::class.java,
        // The inlay's key is the thread's id, read when the inlay is made.
        mapOf("getId" to "thread-${ids++}", "getComments" to MutableStateFlow(comments.toList()), "isResolved" to MutableStateFlow(resolved)) + WITHOUT_WRITING_MEMBERS,
    )

    private var ids = 0

    private fun inlay(model: Any, line: Int?) = ReviewInlay(model, line)

    @Test
    fun `test outline 29 R3 R4 R5 threads, resolved ones and replies, without drafts and new comments`() {
        // outline/29-review-thread-details R3, R4, R5
        val newComment = ThreadInlayFakes.gitHubNewComment(fake(GHPRReviewNewCommentEditorViewModel::class.java, emptyMap()), 9)
        val threads = GitHubReviewThreads.read(
            listOf(
                inlay(ThreadInlayFakes.gitHubThread(thread(false, comment("ana"), comment("bo"), comment("cy", pending = true)), 3), 3),
                inlay(ThreadInlayFakes.gitHubThread(thread(true, comment("bo"), CommentItem.Expander(4) {}, comment("ana")), 7), 7),
                // R5: a draft thread, every comment pending, and a new comment editor are left out.
                inlay(ThreadInlayFakes.gitHubThread(thread(false, comment("ana", pending = true)), 8), 8),
                inlay(newComment, 9),
                // Not mapped to this editor.
                inlay(ThreadInlayFakes.gitHubThread(thread(false, comment("ana")), 0), null),
            ),
        )
        assertEquals(
            listOf(
                ReviewThreadInfo(3, resolved = false, author = "ana", firstLine = null, replies = 1),
                ReviewThreadInfo(7, resolved = true, author = "bo", firstLine = null, replies = 5),
            ),
            threads,
        )
    }

    @Test
    fun `test outline 29 R22 another plugin's inlays are not GitHub's`() {
        // outline/29-review-thread-details R22
        assertNull(GitHubReviewThreads.read(listOf(inlay(Any(), 1))))
        assertEquals(emptyList<ReviewThreadInfo>(), GitHubReviewThreads.read(emptyList()))
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREAD_TEXT, NoSuchMethodError("gone"))
        val threads = GitHubReviewThreads.read(listOf(inlay(ThreadInlayFakes.gitHubThread(thread(false, comment("ana")), 2), 2)))
        assertEquals("the text guard leaves the counts", listOf(ReviewThreadInfo(2, false, "ana", null, 0)), threads)
    }

    /** A thread whose writing members record their calls (outline/64). */
    private inner class Writable(canChange: Boolean = true, busy: Boolean = false, canReply: Boolean = true) {
        val resolved = MutableStateFlow(false)
        val calls = mutableListOf<String>()
        val vm: GHPRCompactReviewThreadViewModel = fake(
            GHPRCompactReviewThreadViewModel::class.java,
            mapOf(
                "getId" to "thread-${ids++}",
                "getComments" to MutableStateFlow(listOf(comment("ana"))),
                "isResolved" to resolved,
                "getCanChangeResolvedState" to MutableStateFlow(canChange),
                "isBusy" to MutableStateFlow(busy),
                "getCanCreateReplies" to MutableStateFlow(canReply),
                "changeResolvedState" to FakeCall { calls += "changeResolvedState"; resolved.value = !resolved.value },
                "startWritingReply" to FakeCall { calls += "startWritingReply" },
            ),
        )
    }

    @Test
    fun `test outline 64 R7 R8 R11 R12 R24 the thread's state and writes through the plugin`() {
        // outline/64-reply-and-resolve-review-threads R7, R8, R11, R12, R24
        val writable = Writable()
        val view = MutableStateFlow(true)
        val inlay = ThreadInlayFakes.gitHubThread(writable.vm, 2, view)
        fun read(visibility: ReviewThreadVisibility = ReviewThreadVisibility.SHOWN) =
            GitHubReviewThreads.read(listOf(ReviewInlay(inlay, 2, visibility)))!!.single()
        val thread = read()
        assertTrue("R7", thread.canChangeState)
        assertTrue("R11", thread.canReply)
        val handle = thread.handle!!
        assertEquals("the same view model gives an equal handle", handle, read().handle)
        handle.changeResolvedState()
        assertTrue("R8", writable.resolved.value)
        handle.startReply()
        assertEquals(listOf("changeResolvedState", "startWritingReply"), writable.calls)
        assertEquals(ReviewThreadVisibility.HIDDEN_BY_TOGGLE, read(ReviewThreadVisibility.HIDDEN_BY_TOGGLE).visibility)

        view.value = false
        assertFalse("R24: hidden by the view option, show cannot", handle.show())
        view.value = true
        (inlay as com.intellij.collaboration.util.Hideable).setHidden(true)
        assertTrue("R12: hidden with the gutter icon, show unhides only it", handle.show())
        assertFalse(inlay.hiddenState.value)

        val locked = GitHubReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitHubThread(Writable(canChange = false, canReply = false).vm, 3), 3)))!!.single()
        assertFalse("R7: not allowed", locked.canChangeState)
        assertFalse("R11: not allowed", locked.canReply)
    }

    @Test
    fun `test outline 64 R19 a turned off writing guard leaves the details without a handle`() {
        // outline/64-reply-and-resolve-review-threads R19
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB, NoSuchMethodError("startWritingReply"))
        val thread = GitHubReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitHubThread(Writable().vm, 1), 1)))!!.single()
        assertNull(thread.handle)
        assertEquals("the details stay", "ana", thread.author)
    }
}
