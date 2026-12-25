package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.CheckinProjectPanel
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangeListListener
import com.intellij.openapi.vcs.changes.ChangeListManager
import com.intellij.openapi.vcs.changes.CommitContext
import com.intellij.openapi.vcs.checkin.CheckinHandler
import com.intellij.openapi.vcs.checkin.CheckinHandlerFactory
import io.github.agadek.smartdiff.ui.ClearMarks
import io.github.agadek.smartdiff.ui.ReviewedMarks
import org.jetbrains.annotations.TestOnly

/**
 * Drops the Local Changes marks of committed files once they have left Local Changes, with an Undo (outline/57 R6 to R8):
 * a commit remembers its files, and the next updates of Local Changes check which of them no longer have a change.
 */
@Service(Service.Level.PROJECT)
class CommittedMarks(private val project: Project) {

    /** A committed file that still waits for Local Changes, and how many updates it has waited. */
    private class Waiting(val key: String, val path: FilePath, var updates: Int = 0)

    private val waiting = LinkedHashMap<String, Waiting>()

    /** Test seam: whether [path] still has a change in Local Changes. */
    internal var hasLocalChange: (FilePath) -> Boolean = { ChangeListManager.getInstance(project).getChange(it) != null }

    /** Remembers the files of a successful commit (R6). */
    @Synchronized
    fun committed(changes: Collection<Change>) {
        for (change in changes) {
            val path = (change.afterRevision ?: change.beforeRevision)?.file ?: continue
            val key = ReviewedMarks.keyOf(path.path, project.basePath) ?: continue
            waiting[key] = Waiting(key, path)
        }
    }

    /**
     * After an update of Local Changes: drops the marks of the waiting files that left it, says so with an Undo, and gives
     * up on a file still changed after [MAX_UPDATES] updates, as one committed in part (R6 to R8).
     */
    fun updateDone() {
        val gone = synchronized(this) {
            if (waiting.isEmpty()) return
            val left = waiting.values.filter { !hasLocalChange(it.path) }
            left.forEach { waiting.remove(it.key) }
            waiting.values.toList().forEach { if (++it.updates >= MAX_UPDATES) waiting.remove(it.key) }
            left.mapTo(LinkedHashSet()) { it.key }
        }
        if (gone.isEmpty()) return
        val marks = ReviewedMarks.getInstance(project)
        val removed = marks.clearLocal(gone)
        if (removed.isEmpty()) return
        ClearMarks.notify(project, ClearMarks.committedDone(removed.size)) { marks.restoreAll(removed) }
    }

    @TestOnly
    @Synchronized
    internal fun waitingCount(): Int = waiting.size

    companion object {
        /** Updates of Local Changes a committed file may stay changed for before it is left alone (R8). */
        const val MAX_UPDATES = 3

        fun getInstance(project: Project): CommittedMarks = project.service()
    }
}

/** Tells [CommittedMarks] which files a commit had, once the commit succeeded (outline/57 R6). */
class CommittedMarksCheckinHandlerFactory : CheckinHandlerFactory() {
    override fun createHandler(panel: CheckinProjectPanel, commitContext: CommitContext): CheckinHandler = object : CheckinHandler() {
        override fun checkinSuccessful() {
            val project = panel.project
            if (!project.isDisposed) CommittedMarks.getInstance(project).committed(panel.selectedChanges)
        }
    }
}

/** Runs [CommittedMarks.updateDone] on the EDT after each update of Local Changes. */
class CommittedMarksListener(private val project: Project) : ChangeListListener {
    override fun changeListUpdateDone() {
        ApplicationManager.getApplication().invokeLater({ CommittedMarks.getInstance(project).updateDone() }, ModalityState.any()) { project.isDisposed }
    }
}
