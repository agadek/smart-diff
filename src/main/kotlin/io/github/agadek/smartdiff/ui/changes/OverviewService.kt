package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.ui.ChangesListView
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory
import com.intellij.util.Alarm
import com.intellij.util.ui.update.MergingUpdateQueue
import com.intellij.util.ui.update.Update
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.OutlinePath
import org.jetbrains.annotations.TestOnly
import org.jetbrains.annotations.VisibleForTesting
import java.lang.ref.WeakReference
import javax.swing.JTree

/**
 * The overview of the change set of one tree, shown in the `SMART Diff Overview` tool window (changes-tree/17). It follows
 * the tree through [ChangeSets.RECORDED]: a new set of its owner is built on a pooled thread, a burst of them once, and
 * shown on the EDT (R7); a forgotten set leaves a message (R15). It reads only recorded summaries and marks (R17).
 */
@Service(Service.Level.PROJECT)
class OverviewService(private val project: Project) : Disposable {

    /** The tree whose set is shown: a review tree, or the Changes tree's summary scope; kept weakly, as [ChangeSets] does. */
    @Volatile
    private var owner: WeakReference<Any>? = null

    /** The set the shown overview was built from, so an event with the same set builds nothing. */
    @Volatile
    private var built: ChangeSet? = null

    /** The overview shown, or null while there is none (R15). EDT only. */
    internal var overview: Overview? = null
        private set

    /** The text shown in place of rows, such as `The list of changes was closed` (R15). EDT only. */
    internal var message: String? = null
        private set

    /** The owner and the set the shown rows were built from, which a row's file index points into (R5). EDT only. */
    private var shownOwner: WeakReference<Any>? = null
    private var shownSet: ChangeSet? = null

    /** The shown set's kind, such as `pull request`, for the tab (R14). EDT only. */
    internal var kind: String = ""
        private set

    /** Told on the EDT after the overview, the message or the kind changed. */
    internal var view: (() -> Unit)? = null

    /** Whether "Show Overview" ran in this project, which makes the tool window available (R1). */
    @Volatile
    internal var opened = false
        private set

    private val queue = MergingUpdateQueue("SMART Diff overview", MERGE_MS, true, null, this, null, Alarm.ThreadToUse.POOLED_THREAD)

    init {
        project.messageBus.connect(this).subscribe(ChangeSets.RECORDED, object : ChangeSets.Listener {
            override fun recorded(owner: Any) {
                if (owner === owner()) schedule()
            }

            override fun forgotten(owner: Any, reason: ChangeSets.Forgotten) {
                if (owner === owner()) onEdt { if (owner === owner()) clear(reason) }
            }
        })
    }

    private fun owner(): Any? = owner?.get()

    /** Shows the overview of [owner]'s set in place of the one shown (R1, R14). EDT only. */
    fun show(owner: Any) {
        if (owner !== owner()) {
            // R5: another tree's rows are not left to open files of this one while its set is built.
            shownOwner = null
            shownSet = null
            overview = null
            message = null
            view?.invoke()
        }
        this.owner = WeakReference(owner)
        built = null
        opened = true
        schedule()
        ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID)?.apply {
            isAvailable = true
            show()
        }
    }

    private fun schedule() {
        queue.queue(Update.create(this) { build() })
    }

    private fun build() {
        val owner = owner() ?: return
        val sets = ChangeSets.getInstance(project)
        val set = sets.of(owner) ?: return
        if (set === built) return
        val overview = OverviewModel.build(set, sets.totals(set), sets::marksOf)
        onEdt { showBuilt(owner, set, overview) }
    }

    /**
     * Shows [overview], built from [set], unless [owner] is no longer followed or its set was replaced or forgotten since,
     * which would put stale rows over a newer overview or over `The list of changes was closed` (R7, R15). A build whose rows
     * are the same as the shown ones changes nothing the view draws, so the view is not told (R7).
     */
    @VisibleForTesting
    internal fun showBuilt(owner: Any, set: ChangeSet, overview: Overview) {
        if (owner !== owner() || ChangeSets.getInstance(project).of(owner) !== set) return
        val same = message == null && kind == set.kind && this.overview?.key == overview.key
        built = set
        shownOwner = WeakReference(owner)
        shownSet = set
        this.overview = overview
        message = null
        kind = set.kind
        if (!same) view?.invoke()
    }

    private fun clear(reason: ChangeSets.Forgotten) {
        built = null
        shownOwner = null
        shownSet = null
        overview = null
        message = if (reason == ChangeSets.Forgotten.CLOSED) CLOSED else SUMMARIES_OFF
        view?.invoke()
    }

    private fun onEdt(run: () -> Unit) {
        ApplicationManager.getApplication().invokeLater({ if (!project.isDisposed) run() }, ModalityState.any())
    }

    /**
     * Opens the diff of [row]'s file with its declaration selected, as a declaration row of the tree does (R5): through the
     * platform's Changes diff for the Changes tree, or through the review tree's adapter. The row is resolved against the
     * set it was built from, not a newer one still being built.
     */
    internal fun open(row: OverviewRow): Boolean {
        val owner = shownOwner?.get() ?: return false
        val set = shownSet ?: return false
        val change = set.files.getOrNull(row.file)?.change ?: return false
        if (owner !is JTree) {
            val changes = set.files.mapNotNull { it.change }
            return ChangesDiff.show(project, changes, changes.indexOf(change).coerceAtLeast(0), OutlinePath.KEY, row.path)
        }
        val review = ReviewTreeSummaries.of(owner) ?: return false
        return ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = { false }) {
            val node = review.fileNodeOf(change) ?: return@run false
            review.adapter.open(review.tree, node, change, row.path)
        }
    }

    @TestOnly
    internal fun flush() {
        queue.flush()
    }

    override fun dispose() = Unit

    companion object {
        const val TOOL_WINDOW_ID = "SMART Diff Overview"
        const val CLOSED = "The list of changes was closed"
        const val SUMMARIES_OFF = "Structural summaries are off"

        /** How long a burst of recorded sets waits before one build (R7). */
        private const val MERGE_MS = 300

        fun getInstance(project: Project): OverviewService = project.service()

        /**
         * The owner of [tree]'s set in [ChangeSets]: a review tree with summaries itself, or the Changes tree's summary scope
         * for a Local Changes or Commit tree; null for any other tree, such as a review tree whose summaries are off (R1).
         */
        internal fun ownerOf(project: Project, tree: JTree): Any? = when {
            ReviewTreeSummaries.of(tree) != null -> tree
            tree is ChangesListView -> ChangesSummaryService.getInstance(project).changesScope
            else -> null
        }
    }
}

/** The `SMART Diff Overview` tool window: available once "Show Overview" ran in the project (changes-tree/17 R1). */
class OverviewToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun shouldBeAvailable(project: Project): Boolean = OverviewService.getInstance(project).opened

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = OverviewPanel(OverviewService.getInstance(project))
        val content = ContentFactory.getInstance().createContent(panel, panel.tabName(), false)
        content.isCloseable = false
        panel.content = content
        Disposer.register(content, panel)
        toolWindow.contentManager.addContent(content)
    }
}

/** "Show Overview" in the trees' "SMART Diff" submenu (changes-tree/17 R1, changes-tree/13 R2). */
class ShowOverviewAction : DumbAwareAction("Show Overview") {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val tree = ReviewedTreeMarks.tree(e)
        e.presentation.isVisible = project != null && tree != null
        e.presentation.isEnabled = project != null && tree != null &&
            OverviewService.ownerOf(project, tree)?.let { ChangeSets.getInstance(project).of(it) } != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tree = ReviewedTreeMarks.tree(e) ?: return
        OverviewService.getInstance(project).show(OverviewService.ownerOf(project, tree) ?: return)
    }
}
