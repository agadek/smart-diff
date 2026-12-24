package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.SimpleTextAttributes
import com.intellij.util.ui.JBUI
import com.intellij.vcs.log.VcsLogProvider
import com.intellij.vcs.log.VcsShortCommitDetails
import com.intellij.vcs.log.ui.table.GraphTableModel
import com.intellij.vcs.log.ui.table.VcsLogCellRenderer
import com.intellij.vcs.log.ui.table.VcsLogGraphTable
import com.intellij.vcs.log.ui.table.VcsLogIconCellRenderer
import com.intellij.vcs.log.ui.table.column.VcsLogCustomColumn
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import javax.swing.table.TableCellRenderer

/**
 * The Git log's "SMART Diff" column, with the tag `refactoring only` on the commits that [RefactoringOnlyCommits] found
 * to be refactoring-only (changes-tree/14). Registered by `smartdiff-vcs-log.xml`; the log's own "Columns" menu hides it.
 */
class RefactoringOnlyColumn : VcsLogCustomColumn<String> {

    override val id: String = ID
    override val localizedName: String = NAME

    /** The log offers the column in its "Columns" menu, as it does its own optional columns. */
    override val isDynamic: Boolean = true
    override val isResizable: Boolean = false

    override fun isAvailable(project: Project, roots: Collection<VirtualFile>): Boolean =
        RefactoringOnlyCommits.isOn() && ApiGuard.isOn(GuardedFeature.GIT_LOG_COLUMN)

    override fun getValue(model: GraphTableModel, row: Int): String =
        ApiGuard.run(GuardedFeature.GIT_LOG_COLUMN, fallback = { NONE }) {
            val data = model.logData
            val details = model.getCommitMetadata(row)
            tag(data.project, details, loader(data.logProviders))
        }

    override fun getStubValue(model: GraphTableModel): String = NONE

    override fun createTableCellRenderer(table: VcsLogGraphTable): TableCellRenderer {
        ApiGuard.run(GuardedFeature.GIT_LOG_COLUMN, fallback = {}) {
            RefactoringOnlyCommits.getInstance(table.logData.project).repaintOnMarks(table)
        }
        return Renderer()
    }

    private class Renderer : VcsLogIconCellRenderer() {
        override fun customize(table: VcsLogGraphTable, value: Any?, selected: Boolean, hasFocus: Boolean, row: Int, column: Int) {
            val tag = value as? String ?: return
            if (tag.isEmpty()) return
            append(tag, SimpleTextAttributes.REGULAR_ATTRIBUTES)
            toolTipText = RefactoringOnly.TOOLTIP
        }

        /** As wide as the tag, so the column takes no more room than it needs. */
        override fun getPreferredWidth(): VcsLogCellRenderer.PreferredWidth =
            VcsLogCellRenderer.PreferredWidth.Fixed { table -> table.getFontMetrics(table.font).stringWidth(TAG) + JBUI.scale(PADDING) }
    }

    companion object {
        const val ID = "SmartDiff.RefactoringOnly"
        const val NAME = "SMART Diff"
        const val TAG = "refactoring only"
        private const val NONE = ""
        private const val PADDING = 16

        /**
         * The tag of the commit with [details], or empty. A merge commit, a first commit and a row whose details are
         * still loading have no single parent, and are never compared (changes-tree/14 R3).
         */
        internal fun tag(project: Project, details: VcsShortCommitDetails?, loader: CommitChangesLoader): String {
            if (details == null || details.parents.size != 1) return NONE
            val commit = LogCommit(details.root, details.id.asString())
            return if (RefactoringOnlyCommits.getInstance(project).isMarked(commit, loader)) TAG else NONE
        }

        /** Reads changes as the log's own commit details do. */
        internal fun loader(providers: Map<VirtualFile, VcsLogProvider>) = CommitChangesLoader { root, hashes ->
            val changes = HashMap<String, List<Change>>()
            providers[root]?.readFullDetails(root, hashes) { changes[it.id.asString()] = it.changes.toList() }
            changes
        }
    }
}
