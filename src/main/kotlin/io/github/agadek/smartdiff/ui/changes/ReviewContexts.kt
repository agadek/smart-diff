package io.github.agadek.smartdiff.ui.changes

import com.intellij.diff.requests.DiffRequest
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import com.intellij.openapi.vfs.VirtualFile
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.MarkContext

/** A revision of a pull or merge request, whose review is [MarkContext.PULL_REQUEST] (outline/12 R18). */
internal interface PullRequestRevision

/** The review a change belongs to, for its reviewed marks (outline/12 R18). */
internal object ReviewContexts {

    /** Whether [request] is a file's diff in a pull or merge request, as the review tree adapters recognise it. */
    fun isPullRequest(request: DiffRequest): Boolean =
        ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = { false }) {
            ReviewTreeAdapter.EP_NAME.extensionsIfPointIsRegistered.any { it.isPullRequestDiff(request) }
        }

    /**
     * The review of a diff: pull requests, the review of the [change] it shows, or for a diff built from no change, whether
     * its new side, [newDocument], is the document of [file] (outline/12 R18).
     */
    fun ofDiff(project: Project, pullRequest: Boolean, change: Change?, file: VirtualFile?, newDocument: Document?): MarkContext =
        MarkContext.PULL_REQUEST.takeIf { pullRequest }
            ?: change?.let { of(project, it) }
            ?: MarkContext(
                MarkContext.UNKNOWN_BASE,
                working = file != null && newDocument != null && FileDocumentManager.getInstance().getCachedDocument(file) === newDocument,
            )

    fun of(project: Project, change: Change): MarkContext {
        val file = (change.afterRevision ?: change.beforeRevision)?.file
        return of(change, file?.let { LocalChanges.changeOf(project, it) })
    }

    /**
     * [MarkContext.PULL_REQUEST] for a pull request's revisions, and [MarkContext.LOCAL] when [change] compares
     * the same revisions as [local], the file's change in Local Changes, so Compare with Branch, whose later side is the
     * working copy too, stays apart. Otherwise the revision of the earlier side, and whether the later side is the current content of a local file, which has the null revision number.
     */
    fun of(change: Change, local: Change?): MarkContext {
        if (change.beforeRevision is PullRequestRevision || change.afterRevision is PullRequestRevision) return MarkContext.PULL_REQUEST
        if (local != null && same(change.beforeRevision, local.beforeRevision) && same(change.afterRevision, local.afterRevision)) {
            return MarkContext.LOCAL
        }
        val before = change.beforeRevision
        val base = when {
            before == null -> MarkContext.NO_BASE
            before.revisionNumber === VcsRevisionNumber.NULL -> MarkContext.UNKNOWN_BASE
            else -> before.revisionNumber.asString()
        }
        return MarkContext(base, working = change.afterRevision?.revisionNumber === VcsRevisionNumber.NULL)
    }

    private fun same(one: ContentRevision?, other: ContentRevision?): Boolean =
        if (one == null || other == null) one == null && other == null
        else one.revisionNumber.asString() == other.revisionNumber.asString()
}
