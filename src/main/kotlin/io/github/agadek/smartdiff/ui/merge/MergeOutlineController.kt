package io.github.agadek.smartdiff.ui.merge

import com.intellij.diff.DiffContext
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.merge.MergeTool
import com.intellij.diff.tools.util.side.ThreesideTextDiffViewer
import com.intellij.lang.Language
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.UserDataHolder
import com.intellij.ui.OnePixelSplitter
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.grouped
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import io.github.agadek.smartdiff.engine.registry.EngineSelection
import io.github.agadek.smartdiff.merge.JoinedResult
import io.github.agadek.smartdiff.merge.MergeComparison
import io.github.agadek.smartdiff.merge.MergeSide
import io.github.agadek.smartdiff.merge.MergeTexts
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.OutlineToggleTarget
import io.github.agadek.smartdiff.ui.OutlineVisibility
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.merge.MergeOutlineLayout.CONTAINER_TREE
import io.github.agadek.smartdiff.ui.merge.MergeOutlineLayout.GROUPED_BY_SIDE
import java.util.concurrent.CancellationException
import javax.swing.JComponent
import javax.swing.Timer

/** What the merge outline of one three-sided diff shows. */
sealed interface MergeOutlineState {
    data object Hidden : MergeOutlineState

    data object Loading : MergeOutlineState

    /** No installed engine supports the language, so no outline can run (merge outline spec 03 R1/R4). */
    data class NoEngine(val languageName: String) : MergeOutlineState

    /** The comparison itself failed before a joined result existed. */
    data class Failed(val reason: String) : MergeOutlineState

    data class Shown(
        val joined: JoinedResult,
        val summary: String,
        val items: List<MergeOutlineItem>,
        val hiddenCount: Int,
        val layout: MergeOutlineLayout,
        val leftName: MergeSideName,
        val rightName: MergeSideName,
        /** The status and base-mismatch warnings joined, as the notes link's tooltip says them; null when there is none. */
        val banner: String? = null,
        /** The rows with a conflict not resolved, when the summary line starts with them (merge/07-conflict-marks R7). */
        val unresolvedConflicts: Int? = null,
        /** The warnings behind the summary line's notes link (merge/08 R8, R9). */
        val notes: List<String> = listOfNotNull(banner),
    ) : MergeOutlineState
}

/**
 * The merge outline of one three-sided diff (merge outline spec 02, three-sided diff spec 03) or one merge window
 * (merge window spec 04): it runs the selected engine base → left and base → right through [MergeComparison], joins them,
 * builds the rows for the chosen layout and shows the selected row in the panes. It is disposed with the viewer.
 */
class MergeOutlineController private constructor(
    private val project: Project,
    private val component: JComponent,
    private val context: UserDataHolder,
    private val splitter: OnePixelSplitter,
    private val languageId: String,
    private val fileName: String?,
    private val baseDocument: Document,
    private val leftDocument: Document,
    private val rightDocument: Document,
    private val leftName: MergeSideName,
    private val rightName: MergeSideName,
    internal val selection: MergeOutlineSelection,
    internal val showsEngineChoice: Boolean,
    internal val showsRefresh: Boolean,
    private val mergeWindow: Boolean,
) : Disposable, OutlineToggleTarget {

    /** Whether the review keys step through conflicts and the header counts them: the merge window only (merge/09 R9). */
    internal val stepsThroughConflicts: Boolean get() = mergeWindow

    /** Whether the outline was disposed with its window, for results that arrive later. */
    internal val isDisposed: Boolean get() = disposed

    val panel = MergeOutlinePanel(this)

    var state: MergeOutlineState = MergeOutlineState.Hidden
        private set

    override var isOutlineVisible: Boolean = context.getUserData(OutlineVisibility.VISIBLE) ?: SmartDiffSettings.getInstance().showOutline
        private set

    private val layout: MergeOutlineLayout
        get() = if (SmartDiffSettings.getInstance().mergeGroupedBySide) GROUPED_BY_SIDE else CONTAINER_TREE

    private var running: Job? = null
    private var shownTexts: MergeTexts? = null
    private var shownJoined: JoinedResult? = null
    private var shownConflicts: List<MergeConflict>? = null
    private var disposed = false
    private val debounce = Timer(DEBOUNCE_MILLIS) { refresh() }.apply { isRepeats = false }

    /** Rechecks the conflicts against the result pane after edits (merge/07-conflict-marks R15). */
    private val conflictDebounce = Timer(DEBOUNCE_MILLIS) { updateResolutions() }.apply { isRepeats = false }
    private val resultListener = object : DocumentListener {
        override fun documentChanged(event: DocumentEvent) {
            if (!disposed && shownConflicts != null) conflictDebounce.restart()
        }
    }

    private data class DisplaySnapshot(
        val mergeHiddenChangeTypes: Set<ChangeType>,
        val mergeGroupedBySide: Boolean,
        val mergeHideBothSides: Boolean,
    )

    private data class AnalysisSnapshot(
        val engineId: EngineId?,
        val limits: Limits,
        val useStructureViewFallback: Boolean,
    )

    private var displaySnapshot: DisplaySnapshot? = null
    private var analysisSnapshot: AnalysisSnapshot? = null
    private var settingsSubscribed = false
    private val documentListener = object : DocumentListener {
        override fun documentChanged(event: DocumentEvent) = documentChanged()
    }

    internal fun start() {
        component.putClientProperty(CONTROLLER, this)
        if (!settingsSubscribed) {
            settingsSubscribed = true
            val settings = SmartDiffSettings.getInstance()
            displaySnapshot = displaySnapshot(settings)
            analysisSnapshot = analysisSnapshot(settings)
            ApplicationManager.getApplication().messageBus.connect(this)
                .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { settingsChanged() })
        }
        if (!mergeWindow) {
            baseDocument.addDocumentListener(documentListener, this)
            if (leftDocument !== baseDocument) leftDocument.addDocumentListener(documentListener, this)
            if (rightDocument !== leftDocument && rightDocument !== baseDocument) rightDocument.addDocumentListener(documentListener, this)
        } else {
            (selection as? MergeResultPane)?.let { result ->
                result.onSelectionChanged = panel::refreshAbsence
                result.resultDocument.addDocumentListener(resultListener, this)
            }
        }
        applyVisibility()
        // The merge window computes the outline once even when it starts hidden, so R11's "on opening" is the window.
        if (mergeWindow && !isOutlineVisible && state === MergeOutlineState.Hidden) refresh()
    }

    private fun displaySnapshot(settings: SmartDiffSettings): DisplaySnapshot = DisplaySnapshot(
        settings.mergeHiddenChangeTypes,
        settings.mergeGroupedBySide,
        settings.mergeHideBothSides,
    )

    private fun analysisSnapshot(settings: SmartDiffSettings): AnalysisSnapshot = AnalysisSnapshot(
        selection().selected?.id,
        settings.limits,
        settings.useStructureViewFallback,
    )

    private fun settingsChanged() {
        if (disposed) return
        val settings = SmartDiffSettings.getInstance()
        val newAnalysis = analysisSnapshot(settings)
        val newDisplay = displaySnapshot(settings)
        val analysisChanged = newAnalysis != analysisSnapshot
        val displayChanged = newDisplay != displaySnapshot
        analysisSnapshot = newAnalysis
        displaySnapshot = newDisplay
        if (!isOutlineVisible) return
        if (analysisChanged) {
            refresh()
        } else if (displayChanged && state is MergeOutlineState.Shown) {
            rebuild()
        }
    }

    override fun setOutlineVisible(visible: Boolean) {
        if (disposed || visible == isOutlineVisible) return
        isOutlineVisible = visible
        context.putUserData(OutlineVisibility.VISIBLE, visible)
        applyVisibility()
    }

    private fun applyVisibility() {
        if (isOutlineVisible) {
            splitter.secondComponent = panel
            // The merge window's result is computed once, even while hidden, so showing it again does not compare again.
            if (mergeWindow && state is MergeOutlineState.Shown) panel.show(state) else refresh()
        } else {
            cancel()
            selection.clear()
            splitter.secondComponent = null
            if (!mergeWindow) show(MergeOutlineState.Hidden)
        }
        splitter.revalidate()
        splitter.repaint()
    }

    fun chooseEngine(engineId: EngineId) {
        val registry = EngineRegistry.getInstance(project)
        if (registry.select(languageId).selected?.id == engineId) return
        registry.choose(languageId, engineId)
        analysisSnapshot = analysisSnapshot(SmartDiffSettings.getInstance())
        refresh()
    }

    fun selection(): EngineSelection = EngineRegistry.getInstance(project).select(languageId)

    /** Cancels any running comparison and starts a new one from the three documents. */
    fun refresh() {
        cancel()
        if (disposed || (!isOutlineVisible && !mergeWindow)) return
        val selection = selection()
        panel.showEngines(selection)
        val engine = selection.selected
        if (engine == null) {
            return show(MergeOutlineState.NoEngine(Language.findLanguageByID(languageId)?.displayName ?: languageId))
        }
        val settings = SmartDiffSettings.getInstance()
        val texts = MergeTexts(
            base = baseDocument.immutableCharSequence,
            left = leftDocument.immutableCharSequence,
            right = rightDocument.immutableCharSequence,
            languageId = languageId,
            fileName = fileName,
            limits = settings.limits,
            confidence = settings.confidence,
            useStructureViewFallback = settings.useStructureViewFallback,
        )
        val job = Job(
            engine,
            baseDocument.modificationStamp,
            leftDocument.modificationStamp,
            rightDocument.modificationStamp,
            texts.limits.timeoutMillis,
        )
        running = job
        show(MergeOutlineState.Loading)
        val modality = resultModality()
        val executor = com.intellij.util.concurrency.AppExecutorUtil.getAppExecutorService()
        ApplicationManager.getApplication().executeOnPooledThread {
            val joined: JoinedResult
            val conflicts: List<MergeConflict>?
            try {
                joined = MergeComparison.compare(engine, texts, job, executor)
                conflicts = if (mergeWindow) MergeWindowSupport.conflicts(texts.left, texts.base, texts.right) else null
            } catch (e: ProcessCanceledException) {
                ApplicationManager.getApplication().invokeLater({ finishTimedOut(job) }, modality)
                return@executeOnPooledThread
            } catch (e: CancellationException) {
                ApplicationManager.getApplication().invokeLater({ finishTimedOut(job) }, modality)
                return@executeOnPooledThread
            } catch (e: Exception) {
                ApplicationManager.getApplication().invokeLater(
                    { if (job === running) show(MergeOutlineState.Failed(e.message ?: e.javaClass.simpleName)) },
                    modality,
                )
                return@executeOnPooledThread
            }
            ApplicationManager.getApplication().invokeLater({ finish(job, texts, joined, conflicts) }, modality)
        }
    }

    /**
     * The modality the comparison's result is shown in. A merge window builds its viewer, and so starts the first
     * comparison, before its dialog shows. Its component is then in no window, which reads as non-modal, and a result
     * queued as non-modal waits until every dialog closes: opened from the Conflicts dialog, the outline stayed on
     * "Comparing…" (merge window spec R29). The result only updates this outline, which checks its own job and disposal,
     * so until the component shows it may arrive in any modality.
     */
    private fun resultModality(): ModalityState =
        if (component.isShowing) ModalityState.stateForComponent(component) else ModalityState.any()

    /** Runs on the EDT after a cancellation, so the panel is never updated off it. */
    private fun finishTimedOut(job: Job) {
        if (job !== running) return
        running = null
        val reason = if (job.timedOut) "timed out after ${grouped(job.timeoutMillis)} ms" else "analysis was canceled"
        show(MergeOutlineState.Failed(reason))
    }

    private fun finish(job: Job, texts: MergeTexts, joined: JoinedResult, conflicts: List<MergeConflict>?) {
        if (disposed || job !== running || job.canceled) return
        running = null
        if (baseDocument.modificationStamp != job.baseStamp ||
            leftDocument.modificationStamp != job.leftStamp ||
            rightDocument.modificationStamp != job.rightStamp
        ) {
            // A document listener has already scheduled the next comparison.
            return
        }
        if (selection().selected?.id != job.engine.id) return refresh()
        showResult(texts, joined, conflicts?.let(::resolved))
    }

    /** [conflicts] with their resolutions in the result pane now, or as they were when the result cannot be compared. */
    private fun resolved(conflicts: List<MergeConflict>): List<MergeConflict> {
        val result = (selection as? MergeResultPane)?.resultDocument ?: return conflicts
        return MergeWindowSupport.resolve(conflicts, baseDocument.immutableCharSequence, result.immutableCharSequence) ?: conflicts
    }

    /** Rebuilds the rows when an edit to the result resolved a conflict or undid a resolution, without comparing again. */
    private fun updateResolutions() {
        if (disposed) return
        val conflicts = shownConflicts ?: return
        val texts = shownTexts ?: return
        val joined = shownJoined ?: return
        val updated = resolved(conflicts)
        if (updated.map { it.resolution } == conflicts.map { it.resolution }) return
        showResult(texts, joined, updated)
    }

    /**
     * Hides or shows changes of [type] from now on in every merge outline, rebuilding this one without comparing again.
     * The merge outline's filter is its own: the two-sided outlines and the Changes tree keep theirs (merge/08 R1, R2).
     */
    fun setHidden(type: ChangeType, hide: Boolean) {
        val settings = SmartDiffSettings.getInstance()
        settings.mergeHiddenChangeTypes = if (hide) settings.mergeHiddenChangeTypes + type else settings.mergeHiddenChangeTypes - type
        filterChanged()
    }

    /** Shows every change type again and turns off the "Changed on both sides" entry (merge/08 R4, R6, R7). */
    fun clearFilter() {
        SmartDiffSettings.getInstance().clearMergeFilter()
        filterChanged()
    }

    /** Whether the merge outline's filter hides anything (merge/08 R5). */
    internal fun filterActive(): Boolean {
        val settings = SmartDiffSettings.getInstance()
        return settings.mergeHiddenChangeTypes.isNotEmpty() || settings.mergeHideBothSides
    }

    private fun filterChanged() {
        rebuild()
        // This outline is already rebuilt; the other merge outlines rebuild from the setting.
        displaySnapshot = displaySnapshot(SmartDiffSettings.getInstance())
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    fun setHideBothSides(hide: Boolean) {
        SmartDiffSettings.getInstance().mergeHideBothSides = hide
        rebuild()
    }

    fun setLayout(layout: MergeOutlineLayout) {
        SmartDiffSettings.getInstance().mergeGroupedBySide = layout == GROUPED_BY_SIDE
        rebuild()
    }

    private fun rebuild() {
        val texts = shownTexts ?: return
        val joined = shownJoined ?: return
        showResult(texts, joined, shownConflicts)
    }

    private fun showResult(texts: MergeTexts, joined: JoinedResult, conflicts: List<MergeConflict>?) {
        val settings = SmartDiffSettings.getInstance()
        val result = MergeOutlineModel.build(
            joined,
            texts.base,
            texts.left,
            texts.right,
            leftName,
            rightName,
            layout,
            settings.mergeHiddenChangeTypes,
            settings.mergeHideBothSides,
            conflicts,
        )
        shownTexts = texts
        shownJoined = joined
        shownConflicts = conflicts
        val notes = buildList {
            if (result.baseMismatch) add("the base was read differently for each side")
            problem(joined, MergeSide.LEFT, leftName)?.let(::add)
            problem(joined, MergeSide.RIGHT, rightName)?.let(::add)
        }
        show(
            MergeOutlineState.Shown(
                joined, result.summary, result.items, result.hiddenCount, layout, leftName, rightName,
                notes.takeIf { it.isNotEmpty() }?.joinToString(" "),
                result.unresolvedConflicts.takeIf { result.countsConflicts },
                notes,
            ),
        )
        (selection as? MergeResultPane)?.prepare(result.baseRanges)
    }

    private fun problem(joined: JoinedResult, side: MergeSide, name: MergeSideName): String? {
        val result = joined.result(side)
        if (result.status == Status.ANALYZED || result.status == Status.PARTIAL) return null
        val reason = result.fallbackReason ?: result.status.name.lowercase()
        return "${name.display} was not analyzed: $reason"
    }

    /** The note under the tree for [item]: an unanalyzed or absent pane, or a result pane that no longer tracks it. */
    internal fun noteFor(item: MergeOutlineItem?): String {
        if (item == null || item.isGroup) return ""
        val resultNote = (selection as? MergeResultPane)?.note(item)
        val shown = state as? MergeOutlineState.Shown ?: return resultNote.orEmpty()
        // The merge window shows the result between the sides, so the base is not a pane there.
        val panes = paneNote(item, shown, includeBase = selection !is MergeResultPane, includeResult = selection is MergeResultPane)
        return listOfNotNull(resultNote, panes).filter { it.isNotEmpty() }.joinToString("; ")
    }

    private fun paneNote(
        item: MergeOutlineItem,
        shown: MergeOutlineState.Shown,
        includeBase: Boolean,
        includeResult: Boolean,
    ): String = buildList {
        if (!shown.joined.isAnalyzed(MergeSide.LEFT)) add("${shown.leftName.display} was not analyzed")
        if (!shown.joined.isAnalyzed(MergeSide.RIGHT)) add("${shown.rightName.display} was not analyzed")
        val missing = listOfNotNull(
            "left".takeIf { shown.joined.isAnalyzed(MergeSide.LEFT) && item.leftRange == null },
            "base".takeIf { includeBase && item.baseRange == null },
            "right".takeIf { shown.joined.isAnalyzed(MergeSide.RIGHT) && item.rightRange == null },
            "result".takeIf { includeResult && item.baseRange == null },
        )
        if (missing.isNotEmpty()) add("Not present in the ${missing.joinToString(", ")} pane")
    }.joinToString("; ")

    private fun documentChanged() {
        if (disposed || !isOutlineVisible) return
        cancel()
        selection.releaseScrollSync()
        debounce.restart()
    }

    private fun cancel() {
        debounce.stop()
        conflictDebounce.stop()
        running?.canceled = true
        running = null
    }

    private fun show(state: MergeOutlineState) {
        if (state !is MergeOutlineState.Shown) {
            shownTexts = null
            shownJoined = null
            shownConflicts = null
        }
        this.state = state
        panel.show(state)
    }

    override fun dispose() {
        disposed = true
        cancel()
        selection.clear()
        selection.dispose()
        state = MergeOutlineState.Hidden
        panel.show(MergeOutlineState.Hidden)
        component.putClientProperty(CONTROLLER, null)
    }

    private class Job(
        val engine: ComparisonEngine,
        val baseStamp: Long,
        val leftStamp: Long,
        val rightStamp: Long,
        val timeoutMillis: Long,
    ) : Cancellation {
        @Volatile
        var canceled = false

        @Volatile
        var timedOut = false

        private val deadline = System.nanoTime() + timeoutMillis * 1_000_000

        override fun checkCanceled() {
            if (canceled) throw ProcessCanceledException()
            if (System.nanoTime() - deadline > 0) {
                timedOut = true
                throw ProcessCanceledException()
            }
        }
    }

    companion object {
        private const val DEBOUNCE_MILLIS = 300
        private const val CONTROLLER = "smartdiff.merge.outline.controller"

        /** The merge outline attached to [viewer], or null if it has none. */
        fun of(viewer: FrameDiffTool.DiffViewer?): MergeOutlineController? =
            (viewer as? ThreesideTextDiffViewer)?.component?.getClientProperty(CONTROLLER) as? MergeOutlineController

        /** The merge outline attached to a merge window, or null if it has none. */
        fun of(viewer: MergeTool.MergeViewer?): MergeOutlineController? =
            viewer?.component?.getClientProperty(CONTROLLER) as? MergeOutlineController

        /** The outline of a three-sided diff, whose middle pane is the base. */
        internal fun threeSided(
            project: Project,
            viewer: ThreesideTextDiffViewer,
            context: DiffContext,
            splitter: OnePixelSplitter,
            languageId: String,
            fileName: String?,
            baseDocument: Document,
            leftDocument: Document,
            rightDocument: Document,
            titles: List<String?>,
        ): MergeOutlineController = MergeOutlineController(
            project,
            viewer.component,
            context,
            splitter,
            languageId,
            fileName,
            baseDocument,
            leftDocument,
            rightDocument,
            MergeSideNames.fromTitle(titles.getOrNull(0), "Left"),
            MergeSideNames.fromTitle(titles.getOrNull(2), "Right"),
            MergeOutlineNavigator(viewer),
            showsEngineChoice = true,
            showsRefresh = true,
            mergeWindow = false,
        )

        /** The outline of a merge window, whose middle pane is the editable result. */
        internal fun mergeWindow(
            project: Project,
            viewer: MergeTool.MergeViewer,
            context: UserDataHolder,
            splitter: OnePixelSplitter,
            languageId: String,
            fileName: String?,
            baseDocument: Document,
            leftDocument: Document,
            rightDocument: Document,
            leftName: MergeSideName,
            rightName: MergeSideName,
            result: MergeResultPane,
        ): MergeOutlineController = MergeOutlineController(
            project,
            viewer.component,
            context,
            splitter,
            languageId,
            fileName,
            baseDocument,
            leftDocument,
            rightDocument,
            leftName,
            rightName,
            result,
            showsEngineChoice = true,
            showsRefresh = false,
            mergeWindow = true,
        )
    }
}
