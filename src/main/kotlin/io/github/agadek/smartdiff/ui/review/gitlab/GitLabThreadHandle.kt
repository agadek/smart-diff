package io.github.agadek.smartdiff.ui.review.gitlab

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ReviewThreadHandle
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel

/**
 * Resolves, reopens and starts a reply on one GitLab merge request discussion through the plugin's own discussion view
 * model (outline/64 R7, R8, R11, R12; details §1, §2, ADR 0019). The only class of the GitLab source that writes: it calls
 * `changeResolvedState()`, `replyVm.startWriting()` and, through [ReviewCommentsAdapter.show], the inlay's `setHidden`,
 * and never the reply model's text, `submit()` or `submitAsDraft()` (R13). Each read and call runs under
 * [GuardedFeature.REVIEW_THREAD_ACTIONS_GITLAB].
 */
internal class GitLabThreadHandle private constructor(
    private val vm: GitLabMergeRequestDiscussionViewModel,
    private val inlay: Any,
) : ReviewThreadHandle {

    override fun changeResolvedState() = guarded(Unit) {
        if (vm.canChangeResolvedState.value && !vm.isBusy.value) vm.changeResolvedState()
    }

    override fun show(): Boolean = ReviewCommentsAdapter.show(inlay, FEATURE)

    override fun startReply() = guarded(Unit) {
        vm.replyVm.value?.startWriting()
        Unit
    }

    override fun equals(other: Any?): Boolean = other is GitLabThreadHandle && other.vm === vm

    override fun hashCode(): Int = System.identityHashCode(vm)

    companion object {
        private val FEATURE = GuardedFeature.REVIEW_THREAD_ACTIONS_GITLAB

        /**
         * [info] with the discussion's visibility, what the plugin lets the user do and a handle, or [info] with the
         * inlay's visibility only when the writing members are missing or changed (R19).
         */
        fun withActions(info: ReviewThreadInfo, vm: GitLabMergeRequestDiscussionViewModel, inlay: ReviewInlay): ReviewThreadInfo {
            val read = info.copy(visibility = inlay.visibility)
            return guarded(read) {
                try {
                    read.copy(
                        canChangeState = vm.canChangeResolvedState.value && !vm.isBusy.value,
                        canReply = vm.replyVm.value != null,
                        handle = GitLabThreadHandle(vm, inlay.model),
                    )
                } catch (_: RuntimeException) {
                    read
                }
            }
        }

        private fun <T> guarded(fallback: T, block: () -> T): T = ApiGuard.run(FEATURE, fallback = { fallback }, block = block)
    }
}
