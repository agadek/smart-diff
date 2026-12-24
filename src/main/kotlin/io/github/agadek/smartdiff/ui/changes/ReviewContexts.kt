package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import io.github.agadek.smartdiff.ui.MarkContext

/** The review a change belongs to, for its reviewed marks (outline/12 R18). */
internal object ReviewContexts {
    /**
     * The revision of the change's earlier side, or [MarkContext.NO_BASE] for an added file, and whether its later side is
     * the working copy: the current content of a local file has the null revision number.
     */
    fun of(change: Change): MarkContext {
        val before = change.beforeRevision
        val base = when {
            before == null -> MarkContext.NO_BASE
            before.revisionNumber === VcsRevisionNumber.NULL -> MarkContext.UNKNOWN_BASE
            else -> before.revisionNumber.asString()
        }
        return MarkContext(base, working = change.afterRevision?.revisionNumber === VcsRevisionNumber.NULL)
    }
}
