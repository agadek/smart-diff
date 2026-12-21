package io.github.agadek.smartdiff.ui.review.gitlab

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ThreadInlayFakes
import io.github.agadek.smartdiff.ui.review.fake
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.gitlab.api.GitLabRestIdData
import org.jetbrains.plugins.gitlab.api.dto.GitLabUserDTO
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel.NoteItem
import org.jetbrains.plugins.gitlab.ui.comment.GitLabNoteViewModel
import org.jetbrains.plugins.gitlab.ui.comment.NewGitLabNoteViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The GitLab plugin's real inlay classes around fake discussion view models (outline/29 R3 to R5, R9, R21, R22). */
class GitLabReviewThreadsTest {

    @After
    fun reset() = ApiGuard.resetForTests()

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
        mapOf("getId" to GitLabRestIdData("${ids++}"), "getNotes" to MutableStateFlow(notes.toList()), "isResolved" to MutableStateFlow(resolved)),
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
}
