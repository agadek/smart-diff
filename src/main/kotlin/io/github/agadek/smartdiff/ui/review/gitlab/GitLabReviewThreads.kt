package io.github.agadek.smartdiff.ui.review.gitlab

import com.intellij.openapi.editor.Editor
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ReviewThreadSource
import io.github.agadek.smartdiff.ui.review.ReviewThreadText
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel
import org.jetbrains.plugins.gitlab.ui.comment.GitLabNoteViewModel

/**
 * The review threads of a merge request diff, from the GitLab plugin's discussion view models (outline/29 R3 to R5, R9;
 * details §1 to §3, ADR 0018). Registered in `smartdiff-gitlab.xml`, so it is loaded only with the GitLab plugin (R24).
 * It runs inside [ApiGuard.run] for [GuardedFeature.REVIEW_THREADS_GITLAB], and reads the text inside a nested guard for
 * [GuardedFeature.REVIEW_THREAD_TEXT], so a changed body class leaves only the text out. It only reads (R21); the
 * writes of outline/64 are [GitLabThreadHandle]'s, under [GuardedFeature.REVIEW_THREAD_ACTIONS_GITLAB].
 */
class GitLabReviewThreads : ReviewThreadSource {

    override fun threads(editor: Editor): List<ReviewThreadInfo>? {
        val inlays = ReviewCommentsAdapter.inlays(editor, GuardedFeature.REVIEW_THREADS_GITLAB) ?: return null
        return ApiGuard.run(GuardedFeature.REVIEW_THREADS_GITLAB, fallback = { null }) { read(inlays) }
    }

    internal companion object {
        /** The threads of [inlays], or null when none of them is the GitLab plugin's. Draft notes and new discussions are left out (R5). */
        fun read(inlays: List<ReviewInlay>): List<ReviewThreadInfo>? {
            if (inlays.isNotEmpty() && inlays.none { GitLabThreadInlays.isGitLabInlay(it.model) }) return null
            return inlays.mapNotNull { inlay ->
                val line = inlay.line ?: return@mapNotNull null
                GitLabThreadInlays.discussion(inlay.model)?.let { info(it, line)?.let { info -> GitLabThreadHandle.withActions(info, it, inlay) } }
            }
        }

        private fun info(discussion: GitLabMergeRequestDiscussionViewModel, line: Int): ReviewThreadInfo? {
            val items = discussion.notes.value
            val notes = items.filterIsInstance<GitLabMergeRequestDiscussionViewModel.NoteItem.Note>().map { it.vm }
            val collapsed = items.filterIsInstance<GitLabMergeRequestDiscussionViewModel.NoteItem.Expander>().sumOf { it.collapsedCount }
            if (collapsed == 0 && notes.all { it.isDraft }) return null
            val first = notes.firstOrNull()
            return ReviewThreadInfo(
                line = line,
                resolved = discussion.isResolved.value,
                author = first?.author?.username,
                firstLine = first?.let(::firstLine),
                replies = notes.drop(1).count { !it.isDraft } + collapsed,
            )
        }

        /** The first line of the note's Markdown body. */
        private fun firstLine(note: GitLabNoteViewModel): String? =
            ApiGuard.run(GuardedFeature.REVIEW_THREAD_TEXT, fallback = { null }) {
                try {
                    ReviewThreadText.fromMarkdown(note.body.value)
                } catch (_: RuntimeException) {
                    null
                }
            }
    }
}
