package io.github.agadek.smartdiff.ui.review.github

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadHandle
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel

/**
 * Resolves, reopens and starts a reply on one GitHub pull request thread through the plugin's own thread view model
 * (outline/64 R7, R8, R11, R12; details §1, §2, ADR 0019). The only class of the GitHub source that writes: it calls
 * `changeResolvedState()`, `startWritingReply()` and, through [ReviewCommentsAdapter.show], the inlay's `setHidden`, and
 * never the reply's text or `submit()` (R13). Each read and call runs under [GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB].
 */
internal class GitHubThreadHandle private constructor(
    private val vm: GHPRCompactReviewThreadViewModel,
    private val inlay: Any,
) : ReviewThreadHandle {

    override fun changeResolvedState() = guarded(Unit) {
        if (vm.canChangeResolvedState.value && !vm.isBusy.value) vm.changeResolvedState()
    }

    override fun show(): Boolean = ReviewCommentsAdapter.show(inlay, FEATURE)

    override fun startReply() = guarded(Unit) {
        if (vm.canCreateReplies.value) vm.startWritingReply()
    }

    override fun equals(other: Any?): Boolean = other is GitHubThreadHandle && other.vm === vm

    override fun hashCode(): Int = System.identityHashCode(vm)

    companion object {
        private val FEATURE = GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB

        /**
         * [info] with the thread's visibility, what the plugin lets the user do and a handle, or [info] as it is with the
         * inlay's visibility only when the writing members are missing or changed (R19).
         */
        fun withActions(info: ReviewThreadInfo, vm: GHPRCompactReviewThreadViewModel, inlay: ReviewInlay): ReviewThreadInfo {
            val read = info.copy(visibility = inlay.visibility)
            return guarded(read) {
                try {
                    read.copy(
                        canChangeState = vm.canChangeResolvedState.value && !vm.isBusy.value,
                        canReply = vm.canCreateReplies.value,
                        handle = GitHubThreadHandle(vm, inlay.model),
                    )
                } catch (_: RuntimeException) {
                    // A view model that gives no such state: the popup lists the thread without buttons.
                    read
                }
            }
        }

        private fun <T> guarded(fallback: T, block: () -> T): T = ApiGuard.run(FEATURE, fallback = { fallback }, block = block)
    }
}
