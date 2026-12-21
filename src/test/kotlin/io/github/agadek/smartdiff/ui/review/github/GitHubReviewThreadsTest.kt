package io.github.agadek.smartdiff.ui.review.github

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ThreadInlayFakes
import io.github.agadek.smartdiff.ui.review.fake
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.github.api.data.GHActor
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel.CommentItem
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel
import org.jetbrains.plugins.github.pullrequest.ui.editor.GHPRReviewNewCommentEditorViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The GitHub plugin's real inlay classes around fake thread view models (outline/29 R3 to R5, R21, R22). */
class GitHubReviewThreadsTest {

    @After
    fun reset() = ApiGuard.resetForTests()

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
        mapOf("getId" to "thread-${ids++}", "getComments" to MutableStateFlow(comments.toList()), "isResolved" to MutableStateFlow(resolved)),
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
}
