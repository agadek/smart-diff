package io.github.agadek.smartdiff.ui.review.github

import com.intellij.openapi.editor.Editor
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadHandle
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ReviewThreadSource
import io.github.agadek.smartdiff.ui.review.ReviewThreadText
import org.jetbrains.plugins.github.pullrequest.comment.ui.GHPRCommentBodyBlock
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel

/**
 * The review threads of a pull request diff, from the GitHub plugin's thread view models (outline/29 R3 to R5, R9;
 * details §1 to §3, ADR 0018). Registered in `smartdiff-github.xml`, so it is loaded only with the GitHub plugin (R24).
 * It runs inside [ApiGuard.run] for [GuardedFeature.REVIEW_THREADS_GITHUB], and reads the text inside a nested guard for
 * [GuardedFeature.REVIEW_THREAD_TEXT], so a changed body class leaves only the text out. It only reads (R21); the
 * writes of outline/64 are [GitHubThreadHandle]'s, under [GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB].
 */
class GitHubReviewThreads : ReviewThreadSource {

    override fun threads(editor: Editor): List<ReviewThreadInfo>? {
        val inlays = ReviewCommentsAdapter.inlays(editor, GuardedFeature.REVIEW_THREADS_GITHUB) ?: return null
        return ApiGuard.run(GuardedFeature.REVIEW_THREADS_GITHUB, fallback = { null }) { read(inlays) }
    }

    internal companion object {
        /** The threads of [inlays], or null when none of them is the GitHub plugin's. */
        fun read(inlays: List<ReviewInlay>): List<ReviewThreadInfo>? {
            if (inlays.isNotEmpty() && inlays.none { GitHubThreadInlays.isGitHubInlay(it.model) }) return null
            return inlays.mapNotNull { inlay ->
                val line = inlay.line ?: return@mapNotNull null
                GitHubThreadInlays.thread(inlay.model)?.let { info(it, line)?.let { info -> GitHubThreadHandle.withActions(info, it, inlay) } }
            }
        }

        private fun info(thread: GHPRCompactReviewThreadViewModel, line: Int): ReviewThreadInfo? {
            val items = thread.comments.value
            val comments = items.filterIsInstance<GHPRCompactReviewThreadViewModel.CommentItem.Comment>().map { it.vm }
            val collapsed = items.filterIsInstance<GHPRCompactReviewThreadViewModel.CommentItem.Expander>().sumOf { it.collapsedCount }
            // R5: a thread whose every comment is pending is a draft review comment, not yet published.
            if (collapsed == 0 && comments.all { it.isPending.value }) return null
            val first = comments.firstOrNull()
            val replies = comments.drop(1).count { !it.isPending.value } + collapsed
            return ReviewThreadInfo(
                line = line,
                resolved = thread.isResolved.value,
                author = first?.author?.login,
                firstLine = first?.let(::firstLine),
                replies = replies,
            )
        }

        /** The first line of the comment's HTML blocks; `bodyVm.body` is private from 262, `blocks` is public in every build. */
        private fun firstLine(comment: GHPRReviewThreadCommentViewModel): String? =
            ApiGuard.run(GuardedFeature.REVIEW_THREAD_TEXT, fallback = { null }) {
                try {
                    val html = comment.bodyVm.blocks.value.filterIsInstance<GHPRCommentBodyBlock.HTML>().joinToString("\n") { it.body }
                    ReviewThreadText.fromHtml(html)
                } catch (_: RuntimeException) {
                    // A body the plugin has not built yet, or a changed one: the preview shows the author only (details §2).
                    null
                }
            }
    }
}
