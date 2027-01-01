package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DiffContent
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.contents.FileContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.side.OnesideTextDiffViewer
import com.intellij.diff.tools.util.side.ThreesideTextDiffViewer
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolder
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.ui.changes.ChangeSetTotals
import io.github.agadek.smartdiff.ui.changes.ChangeSets
import io.github.agadek.smartdiff.ui.changes.ReviewContexts
import io.github.agadek.smartdiff.ui.changes.ReviewIndex
import io.github.agadek.smartdiff.ui.changes.ReviewedTreeMarks
import java.awt.BorderLayout
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.Timer

/**
 * The [review bar](docs/GLOSSARY.md#review-bar) above a viewer that has no outline, such as Markdown Review's rendered
 * view (outline/60). It shows the change set's part of the toolbar count, marks the whole file reviewed as the tree's
 * "Mark as Reviewed" does, and steps to the next file of the diff window as review across files does (outline/21).
 *
 * It is attached to every such viewer of a file in the project and stays hidden while the file belongs to no change set
 * with a change to mark (R1, R15); the marks and the trees' recorded sets show it or update it (R10).
 */
internal class ReviewBar private constructor(
    private val project: Project,
    private val fileKey: String,
    private val markContext: MarkContext,
    private val context: UserDataHolder,
    private val viewer: FrameDiffTool.DiffViewer,
) : JPanel(BorderLayout()) {

    /**
     * The file's place in its change set and its marks, read at each update; the set's totals are computed only when the
     * text needs them, so "Mark Reviewed and Next" can ask cheaply whether the file has a change to mark (R11).
     */
    internal class State(val position: Int, totals: () -> ChangeSetTotals, val index: ReviewIndex, reviewed: Set<ChangeNode>, fileKey: String) {
        val totals: ChangeSetTotals by lazy(LazyThreadSafetyMode.NONE, totals)
        val unreviewed: List<ChangeNode> = index.markable.filter { it !in reviewed }

        /** The key the file's marks are stored under. */
        val markKey: String = index.fileKey ?: fileKey
    }

    @Volatile
    private var disposed = false

    /** Whether an update is waiting on the event dispatch thread; set from any thread (R10). */
    private val scheduled = AtomicBoolean()

    /** The modality of the diff window, taken when the viewer is created in it, for updates and steps run later. */
    private val modality: ModalityState = ModalityState.defaultModalityState()

    /** "Passed N reviewed files" while it is shown (R13). */
    private var passedText: String? = null
    private val passedTimer = Timer(PASSED_MILLIS) {
        passedText = null
        render()
    }.apply { isRepeats = false }

    init {
        isOpaque = false
        isVisible = false
        Disposer.register(viewer) {
            disposed = true
            passedTimer.stop()
        }
        val connection = project.messageBus.connect(viewer)
        connection.subscribe(ReviewedMarks.CHANGED, ReviewedMarks.Listener { schedule() })
        connection.subscribe(ChangeSets.RECORDED, ChangeSets.Listener { _ -> schedule() })
        // R1, R4: the review navigation settings show, hide or change the links of an open bar.
        ApplicationManager.getApplication().messageBus.connect(viewer)
            .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { schedule() })
    }

    /** The file's state, or null while the bar is not shown (R1). */
    internal fun state(): State? {
        if (disposed || !SmartDiffSettings.getInstance().reviewNavigation) return null
        val sets = ChangeSets.getInstance(project)
        val (set, position) = sets.find(fileKey, markContext) ?: return null
        val file = set.files[position]
        val index = file.index?.takeUnless { file.generated || it.markable.isEmpty() } ?: return null
        return State(position, { sets.totals(set) }, index, index.reviewed(sets.marksOf(file)), fileKey)
    }

    /** Whether the file has a change that is not reviewed, so "Mark Reviewed and Next" marks it here (R11). */
    fun canMark(): Boolean = state()?.unreviewed?.isNotEmpty() == true

    /** Marks the file's changes reviewed, then shows the next file when the window has one and the setting is on (R5, R6). */
    fun markAndNext() {
        val state = state() ?: return
        val files = filesToGo()
        // The marks' listener updates the bar when it stays.
        if (state.unreviewed.isNotEmpty()) ReviewedMarks.getInstance(project).add(state.markKey, state.index.marksOf(state.unreviewed))
        files?.let(::go)
    }

    /** "Skip File" and "Next File": the next file, with nothing marked (R7, R8). */
    fun next() {
        filesToGo()?.let(::go)
    }

    /** Takes the reviewed marks of the file's changes off (R9). */
    fun unmark() {
        val state = state() ?: return
        ReviewedTreeMarks.removeStored(project, state.markKey, state.index, state.index.markable, ReviewedMark.REVIEWED)
    }

    private fun go(files: DiffWindowFiles.Steps, passed: Int = 0) =
        ReviewAcrossFiles.go(context, files, ReviewStep.MARK_AND_NEXT, passed, source = viewer)

    /** The diff window's file list while the setting is on and it has a next file (R4). */
    private fun filesToGo(): DiffWindowFiles.Steps? =
        if (ReviewAcrossFiles.enabled()) DiffWindowFiles.of(this)?.takeIf { it.canGo(true) } else null

    /**
     * Takes the step pending from the file before (R12, R13): a fully reviewed file is passed while the window has a next
     * file; otherwise the step stops here and the bar says how many files it passed.
     */
    fun arrive(pending: ReviewAcrossFiles.Pending) {
        val state = state() ?: return
        if (pending.step == ReviewStep.MARK_AND_NEXT && state.unreviewed.isEmpty()) {
            // Later, once the window shows this viewer and its file list can be read (outline/21 details).
            ApplicationManager.getApplication().invokeLater({
                if (disposed) return@invokeLater
                val files = filesToGo()
                if (files != null) go(files, pending.passed + 1) else showPassed(pending.passed)
            }, modality)
            return
        }
        showPassed(pending.passed)
    }

    private fun showPassed(passed: Int) {
        if (passed <= 0) return
        passedText = ReviewAcrossFiles.passedText(passed)
        passedTimer.restart()
        render()
    }

    /** Updates the bar once, later, after marks change or a tree records its set (R10). */
    private fun schedule() {
        if (disposed || !scheduled.compareAndSet(false, true)) return
        ApplicationManager.getApplication().invokeLater({
            scheduled.set(false)
            render()
        }, modality)
    }

    /** Shows the bar's text and links for the file's state now, or hides it (R1 to R4, R8). */
    internal fun render() {
        if (disposed) return
        val state = state()
        removeAll()
        isVisible = state != null
        if (state != null) add(panel(state), BorderLayout.CENTER)
        revalidate()
        repaint()
    }

    private fun panel(state: State): JComponent {
        val files = filesToGo()
        val panel = EditorNotificationPanel(EditorNotificationPanel.Status.Info)
        panel.name = NAME
        panel.text = text(state)
        if (state.unreviewed.isNotEmpty()) {
            panel.createActionLabel(if (files != null) MARK_AND_NEXT else MARK) { markAndNext() }
            if (files != null) panel.createActionLabel(SKIP) { next() }
        } else {
            if (files != null) panel.createActionLabel(NEXT) { next() }
            panel.createActionLabel(UNMARK) { unmark() }
        }
        return panel
    }

    /** `Passed 1 reviewed file · File 4 of 9 · 23/61 reviewed in all · This view has no outline` (R2, R3, R8, R13). */
    internal fun text(state: State = state() ?: error("the bar is not shown")): String = listOfNotNull(
        passedText,
        ChangeSetTotals.toolbarText(state.position, state.totals),
        if (state.unreviewed.isNotEmpty()) NO_OUTLINE else ALL_REVIEWED,
    ).joinToString(" · ")

    companion object {
        const val NAME = "smartdiff.reviewBar"
        const val NO_OUTLINE = "This view has no outline"
        const val ALL_REVIEWED = "All changes of this file are reviewed"
        const val MARK_AND_NEXT = "Mark File Reviewed and Next"
        const val MARK = "Mark File Reviewed"
        const val SKIP = "Skip File"
        const val NEXT = "Next File"
        const val UNMARK = "Unmark Reviewed"

        /** How long "Passed N reviewed files" shows, as the outline's messages (R13). */
        const val PASSED_MILLIS = OutlinePanel.STATUS_MESSAGE_MILLIS

        private const val CLIENT_KEY = "smartdiff.reviewBar"

        /** The bar of [viewer], or null when it has none. */
        fun of(viewer: FrameDiffTool.DiffViewer?): ReviewBar? = (viewer?.component?.getClientProperty(CLIENT_KEY) as? ReviewBar)?.takeUnless { it.disposed }

        /**
         * Puts a bar above [viewer], a viewer without an outline, when its two-sided request shows a file in the project
         * and the viewer's component has a border layout (R14, R15), then takes the step pending from the file before
         * (R12; outline/21 R5 without a bar). Called from `onViewerCreated`, before the window shows the viewer.
         */
        fun attach(viewer: FrameDiffTool.DiffViewer, context: UserDataHolder, request: DiffRequest, project: Project?): ReviewBar? {
            val bar = project?.takeUnless { it.isDefault }?.let { create(viewer, context, request, it) }
            val pending = ReviewAcrossFiles.take(context, viewer)
            if (bar != null) {
                bar.render()
                // Once more after the window put the viewer in place, when the file list can be read (R4). This runs
                // later in the same window, unlike addNotify, which a window that is not shown, as in tests, never calls.
                bar.schedule()
                pending?.let(bar::arrive)
            }
            return bar
        }

        private fun create(viewer: FrameDiffTool.DiffViewer, context: UserDataHolder, request: DiffRequest, project: Project): ReviewBar? {
            // R14: the IDE's text viewers have the outline, or outline/21 R10 without one.
            if (viewer is TwosideTextDiffViewer || viewer is OnesideTextDiffViewer || viewer is ThreesideTextDiffViewer || viewer is UnifiedDiffViewer) {
                return null
            }
            val contents = (request as? ContentDiffRequest)?.contents ?: return null
            // R14: a three-sided diff has no change set file.
            if (contents.size != 2) return null
            val change = request.change()
            val file = fileOf(contents[1]) ?: fileOf(contents[0])
            val path = file?.path ?: (change?.afterRevision ?: change?.beforeRevision)?.file?.path
            val fileKey = ReviewedMarks.keyOf(path, project.basePath) ?: return null
            val root = viewer.component
            val layout = root.layout as? BorderLayout ?: return null
            val markContext = ReviewContexts.ofDiff(project, ReviewContexts.isPullRequest(request), change, file, (contents[1] as? DocumentContent)?.document)
            val bar = ReviewBar(project, fileKey, markContext, context, viewer)
            // The viewer's own top component, such as a notice, stays under the bar.
            val top = layout.getLayoutComponent(BorderLayout.NORTH)
            val holder = JPanel(BorderLayout()).apply { isOpaque = false }
            holder.add(bar, BorderLayout.NORTH)
            if (top != null) {
                root.remove(top)
                holder.add(top, BorderLayout.CENTER)
            }
            root.add(holder, BorderLayout.NORTH)
            root.putClientProperty(CLIENT_KEY, bar)
            return bar
        }

        private fun fileOf(content: DiffContent): VirtualFile? = when (content) {
            is DocumentContent -> content.highlightFile
            is FileContent -> content.file
            else -> null
        }
    }
}
