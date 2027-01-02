package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.util.DiffUtil
import com.intellij.lang.Language
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.EditorColorsListener
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.keymap.Keymap
import com.intellij.openapi.keymap.KeymapManagerListener
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.awt.RelativePoint
import io.github.agadek.smartdiff.engine.api.AnalysisNote
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.LineEngineProvider
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.registry.EngineLanguage
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import io.github.agadek.smartdiff.engine.registry.EngineSelection
import io.github.agadek.smartdiff.generated.GeneratedFiles
import io.github.agadek.smartdiff.ui.review.CommentMarks
import io.github.agadek.smartdiff.ui.review.CommentOnChangeAction
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewThreadHandle
import io.github.agadek.smartdiff.ui.review.ReviewThreadInfo
import io.github.agadek.smartdiff.ui.review.ReviewThreadPopup
import io.github.agadek.smartdiff.ui.review.ReviewThreadPopupModel
import io.github.agadek.smartdiff.ui.review.ReviewThreadVisibility
import io.github.agadek.smartdiff.ui.review.ReviewThreadsAdapter
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService
import io.github.agadek.smartdiff.ui.changes.ChangeSet
import io.github.agadek.smartdiff.ui.changes.ChangeSetTotals
import io.github.agadek.smartdiff.ui.changes.ChangeSets
import io.github.agadek.smartdiff.ui.changes.ReviewContexts
import io.github.agadek.smartdiff.ui.changes.StructuralSummaryCopy
import io.github.agadek.smartdiff.ui.changes.SummaryMarkdown
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.vcs.changes.Change
import io.github.agadek.smartdiff.references.ReferencePass
import org.jetbrains.annotations.TestOnly
import com.intellij.util.ui.JBUI
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import java.awt.KeyboardFocusManager
import java.util.concurrent.CancellationException
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.reflect.KMutableProperty0

/** What the outline of one diff shows. */
sealed interface OutlineState {
    /** The outline is switched off for this diff; no comparison runs. */
    data object Hidden : OutlineState

    data object Loading : OutlineState

    /** No installed engine supports the language, for example plain text or one whose plugin was removed (§10). */
    data class NoEngine(val languageName: String) : OutlineState

    /** The line comparison found no moved block, so the native diff shows every change (engines/04 R14). */
    data object NoMovedLines : OutlineState

    /** [hiddenCount] changes of the result are left out of [items] by the change type filter. */
    data class Shown(
        val result: ComparisonResult,
        /** The summary line's parts; [summary] is their text (outline/15 R4). */
        val summaryParts: List<SummaryPart>,
        val items: List<OutlineItem>,
        val hiddenCount: Int = 0,
        /** The grey note under the summary, such as `Resolving usages…`; null when there is none. */
        val usageNote: String? = null,
        /** The policy the compare used for `usages renamed`; Scala 2 and Scala 3 differ (R10). */
        val whitespacePolicy: WhitespacePolicy = WhitespacePolicy.INSIGNIFICANT,
    ) : OutlineState {
        val summary: String get() = OutlineModel.summaryText(summaryParts)
    }
}

/**
 * The outline of one diff viewer and its lifecycle (technical specification §9.2): it compares document snapshots on a
 * pooled thread, discards stale results, reruns after edits and engine changes, enforces the time limit and lets go of
 * every text and result when the viewer is disposed. All methods except the comparison itself run on the event dispatch
 * thread.
 */
class OutlineController internal constructor(
    internal val project: Project,
    val viewer: FrameDiffTool.DiffViewer,
    private val context: DiffContext,
    internal val splitter: OutlineSplitter,
    private val languageId: String,
    private val fileName: String?,
    /** The diff's new-side file, or its old-side file when the new side has none; null keeps the engine's result (R3). */
    private val file: VirtualFile?,
    internal val oldDocument: Document,
    internal val newDocument: Document,
    internal val oldEditor: Editor?,
    internal val newEditor: Editor?,
    /** A row to select in the first result shown, when the diff was opened from the Changes tree (§9.4). */
    private var reveal: OutlinePath? = null,
    /** True only for a two-sided diff: it may use the line comparison when no engine supports the language (engines/04). */
    private val lineComparison: Boolean = false,
    /** The change the diff request shows, when it was built from one; it finds the diff's change set (relationships/09 R3, R4). */
    private val change: Change? = null,
    /** Whether this is the diff of a pull or merge request, which carries no change (outline/12 R18). */
    pullRequest: Boolean = false,
    /** Whether the two sides are snippets rather than versions of one file (outline/63 R1). */
    private val snippets: Boolean = false,
) : Disposable, OutlineToggleTarget {

    val panel = OutlinePanel(this)
    private val twosideViewer = viewer as? TwosideTextDiffViewer
    internal val navigator = OutlineNavigator(
        this,
        oldEditor,
        newEditor,
        { twosideViewer?.syncScrollSupport },
        { twosideViewer?.syncScrollSupport?.scrollable?.isSyncScrollEnabled == true },
        // outline/58 R1, R2: codeLabels is set by the time a row can be selected.
        { item -> if (!disposed) codeLabels.frame(item) },
    )
    internal val strip = OutlineStrip(splitter.position) { setMinimised(false) }
    internal val usageHighlights = RelationshipHighlights(viewer)
    internal val reviewedFades = ReviewedFades(viewer)
    internal val movedMarkers = MovedCodeMarkers(viewer, ::revealFromMarker).also { markers ->
        markers.crossFile = { link, e ->
            RelationshipGutterIcon.chooseCrossFileAction(link, e, ::goToCrossFileMove, ::compareCrossFileMove)
        }
    }

    internal val codeLabels = CodeLabels(viewer, ::revealFromMarker)

    /**
     * The review buttons on the declaration under the pointer or at the caret in the diff editors (outline/26 R37 to R44),
     * only while the outline, whose rows have them, is minimized to its strip (outline/54 R10).
     */
    internal val editorButtons = EditorReviewButtons(viewer, object : EditorReviewButtons.Target {
        override val enabled: Boolean
            get() = !disposed && isOutlineVisible && isMinimised && SmartDiffSettings.getInstance().showReviewButtons
        override fun isMarkable(item: OutlineItem) = reviewed.nodesOf(item).isNotEmpty()
        override fun allReviewed(item: OutlineItem) = !isUnreviewed(item)
        override fun allLater(item: OutlineItem) = !hasUnflagged(item)
        override fun selectQuietly(item: OutlineItem) = selectRowWithoutNavigating(item)
        override fun toggleReviewed(item: OutlineItem) = this@OutlineController.toggleReviewed(item)
        override fun toggleLater(item: OutlineItem) = this@OutlineController.toggleLater(item)
        override fun canComment(item: OutlineItem) = this@OutlineController.canComment(item)
        override fun comment(item: OutlineItem) = commentOn(item)
    }, this)

    /** The folds of the foldable declarations while "Fold Minor Declarations in Editors" is on (outline/25). */
    internal val quietFolds = QuietFolds(viewer)

    /**
     * Whether this diff window folds its quiet declarations: the window's last choice, or the setting while the menu
     * entry was not switched in this window (outline/25 R3, R4).
     */
    val isFoldingQuietDeclarations: Boolean
        get() = context.getUserData(QuietFoldsChoice.FOLD) ?: SmartDiffSettings.getInstance().foldQuietDeclarations

    /** Switches folding for this diff window only, for this file and the next ones, without comparing again (R3). */
    fun setFoldQuietDeclarations(fold: Boolean) {
        if (disposed) return
        context.putUserData(QuietFoldsChoice.FOLD, fold)
        rebuild()
    }

    /**
     * Whether this diff window shows only the rows with an unresolved review thread: off in every new diff window, kept
     * for the next files of the same window, and never written to the settings, so the shared change type filter and the
     * Changes tree do not see it (outline/29 R15 to R17; details §8).
     */
    val onlyUnresolvedComments: Boolean
        get() = context.getUserData(ONLY_UNRESOLVED_COMMENTS) ?: false

    /** Switches "Show Only Unresolved Comments" for this diff window, rebuilding the rows without comparing again (R16, R17). */
    fun setOnlyUnresolvedComments(only: Boolean) {
        if (disposed) return
        context.putUserData(ONLY_UNRESOLVED_COMMENTS, only)
        rebuild()
        panel.updateStatusLine()
    }

    /**
     * Whether an empty outline says "No unresolved comments": "Show Only Unresolved Comments" is on, the outline has thread
     * details and at least one change is hidden, by that filter or by any other, such as Show Only Review Later with no
     * row flagged (outline/29 R18, R25).
     */
    internal var hidesWithoutUnresolved: Boolean = false
        private set

    var state: OutlineState = OutlineState.Hidden
        private set

    /** The marks that apply to the shown result, and the identity of every node a mark can be put on (outline/12). */
    internal var reviewed: Reviewed = Reviewed.EMPTY
        private set

    /** A file path inside the project, or null when marks must stay local to this open diff (outline/12 R10). */
    internal val fileKey: String? = ReviewedMarks.keyOf(file?.path, project.basePath)

    /**
     * The review this diff belongs to: pull requests, the review of the change it shows, or for a diff built from no
     * change, whether its new side is the file's own document (outline/12 R18).
     */
    internal val markContext: MarkContext = ReviewContexts.ofDiff(project, pullRequest, change, file, newDocument)

    /** Whether this diff was counted among the first-run diffs (outline/56 R1). */
    private var countedFirstRun = false

    /** Marks of a diff without a file key; they go away with the controller (outline/12 R10). */
    private val localMarks = mutableListOf<ReviewedMark>()

    private val marks = ReviewedMarks.getInstance(project)

    /**
     * Whether the outline is shown; starts from the window's last choice, or from the setting in a new window, and is
     * shown for a diff opened to show a row of it.
     */
    override var isOutlineVisible: Boolean = reveal != null || (context.getUserData(OutlineVisibility.VISIBLE) ?: SmartDiffSettings.getInstance().showOutline)
        private set

    /**
     * Whether the visible outline is its strip (outline/02 R8 to R11). Starts from the last choice; a diff opened to show
     * a row of the outline opens the full panel, so the row is visible.
     */
    var isMinimised: Boolean = reveal == null && SmartDiffSettings.getInstance().outlineMinimised
        private set

    /** Whether [isMinimised] was set for a narrow window rather than by the reviewer (outline/38 R1, R4). */
    internal var isMinimisedForWidth: Boolean = false
        private set

    private var running: Job? = null
    private var settingsSubscribed = false

    /**
     * Test seam: the reference pass this controller runs; null uses [ReferencePass.run]. The outcome is still checked
     * for staleness, so a test can hold the pass or make it time out without changing production behavior.
     */
    internal var passRunner: ((ComparisonRequest, ComparisonResult, Cancellation) -> ReferencePass.Outcome)? = null

    /** The comparison behind the shown result, kept to rebuild the rows when the filter changes; null when none is shown. */
    private var shownRequest: ComparisonRequest? = null
    private var disposed = false
    /** Compares again once the document has been still for [DEBOUNCE_MILLIS]; stopped by tests that hold the result. */
    internal val debounce = Timer(DEBOUNCE_MILLIS) { refresh() }.apply { isRepeats = false }

    private data class DisplaySnapshot(
        val hiddenChangeTypes: Set<ChangeType>,
        val formattingOnlyInline: Boolean,
        val markCommentOnly: Boolean,
        val rewriteOnly: Set<EquivalenceRule>,
        val hideReviewed: Boolean,
        val onlyReviewLater: Boolean,
        val onlyChangedSinceReview: Boolean,
        val showReviewButtons: Boolean,
        val quieterOutlineRows: Boolean,
        val markMovedCode: Boolean,
        val groupRelationshipMarkers: Boolean,
        val highlightChangedTokens: Boolean,
        val outlineView: OutlineView,
        val hiddenRelationshipKinds: Set<RelationshipKind>,
        val markGeneratedFiles: Boolean,
        val linkCrossFileMoves: Boolean,
        val riskiestChangesFirst: Boolean,
        val showOldSignature: Boolean,
        val showChangesInside: Boolean,
        val labelsInCode: Boolean,
        val foldQuietDeclarations: Boolean,
        val colorChangesByKind: Boolean,
        val wordHighlightContrast: Int,
        val fadeReviewedCode: Boolean,
    )

    private data class AnalysisSnapshot(
        val engineId: EngineId?,
        val limits: Limits,
        val useStructureViewFallback: Boolean,
        val compareLinesWithoutEngine: Boolean,
        val treeSitterLanguages: Boolean,
        val detectCodeMoves: Boolean,
    )

    private var displaySnapshot: DisplaySnapshot? = null
    private var analysisSnapshot: AnalysisSnapshot? = null

    /** The caret side followed by [caretDebounce] (outline/07). */
    internal enum class CaretSide { OLD, NEW }

    private var lastCaretSide: CaretSide? = null
    private var lastCaretOffset: Int = 0
    /** A caret move was skipped because the result was stale, pending or running (outline/07 R8). */
    private var caretFollowPending = false
    @TestOnly
    internal var outlineFocusedOverride: Boolean? = null
    @TestOnly
    internal var editorFocusedOverride: Boolean? = null
    /** Nested while the outline scrolls the editors itself, so the resulting caret move is not followed (R10). */
    private var suppressCaretFollow = 0
    private val caretDebounce = Timer(CARET_DEBOUNCE_MILLIS) { followLastCaret() }.apply { isRepeats = false }

    /** Runs [action] without following the caret moves it causes (outline/07 R10). */
    internal fun withSuppressedCaretFollow(action: () -> Unit) {
        suppressCaretFollow++
        try {
            caretDebounce.stop()
            caretFollowPending = false
            lastCaretSide = null
            action()
        } finally {
            suppressCaretFollow--
        }
    }

    /**
     * Expands the collapsed unchanged fragments of [item] on both sides and scrolls each editor to the declaration's first
     * line on its side, keeping the outline's selection (outline/14 R3 to R10). It never compares again and never rebuilds
     * the rows; the scroll runs with caret follow suppressed and synchronized scrolling paused, as a selection's scroll does.
     */
    fun expandDeclaration(item: OutlineItem) {
        if (item.isGroup || item.kind == ItemKind.FILE_REGION) return
        val oldRanges = ExpandDeclaration.oldRanges(item)
        val newRanges = ExpandDeclaration.newRanges(item)
        // Expanding changes the frames' size, so the selection's scroll hold is stale; the frames and selection stay.
        navigator.releaseScrollSync()
        withSuppressedCaretFollow {
            navigator.withSyncDisabled {
                ExpandDeclaration.expand(oldEditor, newEditor, item)
                scrollToFirst(oldEditor, oldRanges.firstOrNull())
                scrollToFirst(newEditor, newRanges.firstOrNull())
            }
        }
    }

    /**
     * The lines of the old and the new editor with a shown review thread, or null outside a review diff, while the outline
     * is shown and "Show review comments in the outline" is on (outline/28 R2, R17; details §2).
     */
    internal var commentedLines: Pair<Set<Int>, Set<Int>>? = null
        private set

    /** Reads the review model of each editor again; the plugins put it on the editors after the viewer exists (R7). */
    private val commentWatch = Timer(COMMENT_POLL_MILLIS) { pollComments() }

    /** Whether the diff is a review diff whose comment marks are shown (outline/28 R14, R17). */
    val showsCommentMarks: Boolean
        get() = commentedLines != null

    /**
     * The review threads of the old and the new editor, or null without thread details: outside a review diff, with
     * either setting off, or when the plugin's thread classes are missing or changed (outline/29 R3, R22; details §6).
     */
    internal var reviewThreads: Pair<List<ReviewThreadInfo>, List<ReviewThreadInfo>>? = null
        private set

    /** Whether the comment marks show thread details, which shows the unresolved actions and filter (outline/29 R15, R19). */
    val showsThreadDetails: Boolean
        get() = commentedLines != null && reviewThreads != null

    /** Follows the review threads of the editors; a change redraws the marks without comparing again (outline/28 R7, R18). */
    internal fun pollComments() {
        if (disposed) return
        val lines = if (isOutlineVisible && SmartDiffSettings.getInstance().reviewCommentMarks) {
            val old = oldEditor?.let(ReviewCommentsAdapter::commentedLines)
            val new = newEditor?.let(ReviewCommentsAdapter::commentedLines)
            if (old == null && new == null) null else old.orEmpty() to new.orEmpty()
        } else {
            null
        }
        // outline/29 R3, R11, R22, R23: the threads, while comment marks are on and a plugin gives them (settings/05 R10).
        val threads = if (lines != null) {
            val old = oldEditor?.let(ReviewThreadsAdapter::threads)
            val new = newEditor?.let(ReviewThreadsAdapter::threads)
            if (old == null && new == null) null else old.orEmpty() to new.orEmpty()
        } else {
            null
        }
        if (lines == commentedLines && threads == reviewThreads) return
        val filterChanges = onlyUnresolvedComments && (threads != reviewThreads)
        commentedLines = lines
        reviewThreads = threads
        // outline/29 R16: the rows with unresolved threads changed, so the filtered rows are built again from the kept result.
        if (filterChanges) rebuild()
        panel.commentMarksChanged()
        updateThreadPopup()
    }

    /**
     * The 0-based line range of [item] on [side], in the editor's document, or null when the row is not on that side; the
     * comment marks give each review thread to the row whose range holds its line (outline/28 R3).
     */
    internal fun lineRange(item: OutlineItem, side: CommentMarks.Side): IntRange? {
        val (range, document) = when (side) {
            CommentMarks.Side.OLD -> item.oldRange to (oldEditor?.document ?: oldDocument)
            CommentMarks.Side.NEW -> item.newRange to (newEditor?.document ?: newDocument)
        }
        return range?.let {
            val length = document.textLength
            val start = it.start.coerceIn(0, length)
            val end = maxOf(start, minOf(it.end, length) - 1)
            document.getLineNumber(start)..document.getLineNumber(end)
        }
    }

    /**
     * The change nodes whose rows have an unresolved review thread in [rows], the rows the outline shows without "Show
     * Only Unresolved Comments", or null without thread details, when the filter hides nothing (outline/29 R16; details §8).
     */
    private fun unresolvedNodes(rows: List<OutlineItem>): Set<ChangeNode>? {
        val lines = commentedLines ?: return null
        val threads = reviewThreads ?: return null
        fun node(item: OutlineItem): CommentMarks.Node = CommentMarks.Node(item, item.children.map(::node))
        val marks = CommentMarks.count(rows.map(::node), lines.first, lines.second, threads.first, threads.second, ::lineRange)
        return identitySetOf(marks.rows.filter { it.value.unresolved > 0 }.keys.mapNotNull { it.node })
    }

    /**
     * Selects the next or previous shown change row with a comment mark as "Next Change" does, staying at the last or
     * first one, and brings the row's first commented line into view (outline/28 R9 to R11).
     */
    fun goToCommentedChange(forward: Boolean) = goToCommentedChange(forward, unresolvedOnly = false)

    /**
     * As [goToCommentedChange], but with [unresolvedOnly] it stops only at rows with an unresolved review thread and
     * brings the row's first line with one into view (outline/29 R13, R14; details §7).
     */
    fun goToCommentedChange(forward: Boolean, unresolvedOnly: Boolean) {
        goToCommentedChange(forward, unresolvedOnly, from = null)
    }

    /**
     * As [goToCommentedChange], from [from] instead of the selected row when it is given, and returns the row it selected
     * (outline/64 R14; details §7).
     */
    private fun goToCommentedChange(forward: Boolean, unresolvedOnly: Boolean, from: OutlineItem?): OutlineItem? {
        val marks = panel.commentMarks()
        val rows = panel.changeRows()
        val to = commentedTarget(rows, marks, forward, unresolvedOnly, from) ?: return null
        val item = rows[to].item
        panel.selectRow(item)
        val lines = marks.rows[item] ?: return item
        val (side, line) = (if (unresolvedOnly) lines.firstUnresolved else lines.first) ?: return item
        val editor = (if (side == CommentMarks.Side.NEW) newEditor else oldEditor) ?: return item
        withSuppressedCaretFollow { navigator.withSyncDisabled { DiffUtil.scrollEditor(editor, line, false) } }
        return item
    }

    /** The index in [rows] of the next or previous marked row after [from], or after the selected row without it. */
    private fun commentedTarget(
        rows: List<ReviewNavigation.Row>,
        marks: CommentMarks.Result,
        forward: Boolean,
        unresolvedOnly: Boolean,
        from: OutlineItem?,
    ): Int? {
        val origin = if (from == null) panel.selectedItem()?.let { ReviewNavigation.find(rows, it) } else originIndex(rows, from)
        val marked = { item: OutlineItem -> if (unresolvedOnly) marks.unresolved(item) > 0 else marks.count(item) > 0 }
        return if (forward) ReviewNavigation.next(rows, origin, marked) else ReviewNavigation.previous(rows, origin, marked)
    }

    /**
     * [from]'s index in [rows], or for a row the filter hides the last shown row that starts at or before it, so the
     * reviewer goes on from where they were (outline/64 R18; details §7).
     */
    private fun originIndex(rows: List<ReviewNavigation.Row>, from: OutlineItem): Int? {
        ReviewNavigation.find(rows, from)?.let { return it }
        fun start(item: OutlineItem): Int? = (item.newRange ?: item.oldRange)?.start
        val start = start(from) ?: return null
        return rows.indexOfLast { row -> start(row.item)?.let { it <= start } == true }.takeIf { it >= 0 }
    }

    /** The open thread popup and its row (outline/64 details §3 to §7). */
    private var threadPopup: ReviewThreadPopup? = null
    private var threadPopupItem: OutlineItem? = null

    /** The threads whose "Reply" found the plugin's view option hiding them (outline/64 R24; details §6). */
    private val hiddenByView = mutableSetOf<ReviewThreadHandle>()

    /** Shows the thread popup; tests replace it to keep the popup off the screen. */
    internal var threadPopupShower: (ReviewThreadPopup, RelativePoint) -> Unit = { popup, point -> popup.show(point) }

    /** The open thread popup, for the tests. */
    internal val openThreadPopup: ReviewThreadPopup? get() = threadPopup

    /** Opens the thread popup of [item] at [point] (outline/64 R1, R2). */
    fun showThreadPopup(item: OutlineItem, point: RelativePoint) {
        closeThreadPopup()
        // A new popup tries Reply again, since the view option may have changed since the last one (R24).
        hiddenByView.clear()
        if (!showsThreadDetails) return
        val model = threadPopupModel(item, previousOrder = null) ?: return
        val popup = ReviewThreadPopup(model, ::changeThreadState, ::replyToThread, ::nextUnresolvedFromPopup) { popup ->
            if (threadPopup === popup) closeThreadPopup()
        }
        threadPopup = popup
        threadPopupItem = item
        threadPopupShower(popup, point)
    }

    /** Closes the thread popup (outline/64 R15, R17). */
    internal fun closeThreadPopup() {
        val popup = threadPopup ?: return
        threadPopup = null
        threadPopupItem = null
        popup.close()
    }

    /**
     * The popup's model for [item]: its threads are read from the row itself, not from the rows the tree shows, so a row
     * the filter hides keeps its popup (outline/64 R18; details §5). Null when the row has no thread.
     */
    private fun threadPopupModel(item: OutlineItem, previousOrder: List<Any>?): ReviewThreadPopupModel? {
        val lines = commentedLines ?: return null
        val threads = reviewThreads ?: return null
        fun node(row: OutlineItem): CommentMarks.Node = CommentMarks.Node(row, row.children.map(::node))
        val marks = CommentMarks.count(listOf(node(item)), lines.first, lines.second, threads.first, threads.second, ::lineRange)
        val row = marks.rows[item]?.takeIf { it.threads.isNotEmpty() } ?: return null
        val hasNext = commentedTarget(panel.changeRows(), panel.commentMarks(), forward = true, unresolvedOnly = true, from = item) != null
        return ReviewThreadPopupModel.of(item.title, row.oldThreads, row.newThreads, hasNext, previousOrder, hiddenByView)
    }

    /** Redraws the open popup from the threads just read, keeping its order, or closes it when its row has none (R9, R17, R25). */
    private fun updateThreadPopup() {
        val popup = threadPopup ?: return
        val item = threadPopupItem ?: return
        if (!showsThreadDetails) return closeThreadPopup()
        val model = threadPopupModel(item, popup.model.order) ?: return closeThreadPopup()
        popup.update(model)
    }

    /** "Resolve" or "Reopen": the plugin changes the state, and the next poll shows it (outline/64 R8 to R10). */
    private fun changeThreadState(entry: ReviewThreadPopupModel.Entry) {
        entry.thread.handle?.changeResolvedState()
        pollComments()
    }

    /**
     * "Reply": shows a thread hidden with its gutter icon, brings it into view and opens the plugin's reply editor, or
     * keeps the popup open with "Reply" disabled when the plugin's view option hides it (outline/64 R12, R24; details §6).
     */
    private fun replyToThread(entry: ReviewThreadPopupModel.Entry) {
        val handle = entry.thread.handle ?: return
        if (entry.thread.visibility == ReviewThreadVisibility.HIDDEN_BY_VIEW || handle in hiddenByView) return
        if (entry.thread.visibility == ReviewThreadVisibility.HIDDEN_BY_TOGGLE && !handle.show()) {
            hiddenByView += handle
            updateThreadPopup()
            return
        }
        closeThreadPopup()
        val editor = (if (entry.side == CommentMarks.Side.NEW) newEditor else oldEditor) ?: return
        withSuppressedCaretFollow { navigator.withSyncDisabled { DiffUtil.scrollEditor(editor, entry.thread.line, false) } }
        handle.startReply()
    }

    /** "Next Unresolved": selects the next row with an unresolved thread after the popup's own row and shows its threads (R14). */
    private fun nextUnresolvedFromPopup() {
        val from = threadPopupItem ?: return
        val item = goToCommentedChange(forward = true, unresolvedOnly = true, from = from) ?: return
        val model = threadPopupModel(item, previousOrder = null) ?: return
        threadPopupItem = item
        threadPopup?.update(model)
    }

    /** Shows or hides the review threads on each commented line of [item], on both sides, as their gutter icons do (outline/28 R12). */
    fun showReviewThreads(item: OutlineItem) {
        val lines = panel.commentMarks().rows[item] ?: return
        oldEditor?.let { editor -> lines.old.forEach { ReviewCommentsAdapter.toggleThreads(editor, it) } }
        newEditor?.let { editor -> lines.new.forEach { ReviewCommentsAdapter.toggleThreads(editor, it) } }
    }

    private fun scrollToFirst(editor: Editor?, range: TextRange?) {
        if (editor == null || range == null) return
        val line = editor.document.getLineNumber(range.start.coerceIn(0, editor.document.textLength))
        DiffUtil.scrollEditor(editor, line, false)
    }

    internal fun start() {
        viewer.component.putClientProperty(CONTROLLER, this)
        // The editors' Expand Declaration action finds this controller through its user data (outline/14 R2).
        oldEditor?.putUserData(EDITOR_KEY, this)
        newEditor?.putUserData(EDITOR_KEY, this)
        // outline/54 R5: Space, Shift+Space, J and K in the read-only editors.
        listOfNotNull(oldEditor, newEditor).distinct().forEach { EditorReviewKeys.install(this, it) }
        if (!settingsSubscribed) {
            settingsSubscribed = true
            // outline/38 R1: decide once, at the diff's first size on screen.
            watchFirstWidth()
            val settings = SmartDiffSettings.getInstance()
            displaySnapshot = displaySnapshot(settings)
            analysisSnapshot = analysisSnapshot(settings)
            val appBus = ApplicationManager.getApplication().messageBus
            appBus.connect(this)
                .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { settingsChanged() })
            appBus.connect(this)
                .subscribe(
                    EditorColorsManager.TOPIC,
                    EditorColorsListener {
                        panel.updateSummaryColors()
                        // outline/41 R23: highlighters keep the colors they were made with.
                        (viewer as? FilteringDiffViewer)?.recolor()
                    },
                )
            appBus.connect(this)
                .subscribe(
                    KeymapManagerListener.TOPIC,
                    object : KeymapManagerListener {
                        override fun activeKeymapChanged(keymap: Keymap?) = panel.updateStatusLine()
                        override fun shortcutsChanged(keymap: Keymap, actionIds: Collection<String>, fromSettings: Boolean) =
                            panel.updateStatusLine()
                    },
                )
            project.messageBus.connect(this).subscribe(ReviewedMarks.CHANGED, ReviewedMarks.Listener { key ->
                if (key == fileKey && !disposed) rebuild()
            })

        }
        val listener = object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) { onDocumentChanged(event) }
        }
        oldDocument.addDocumentListener(listener, this)
        if (newDocument !== oldDocument) newDocument.addDocumentListener(listener, this)
        oldEditor?.caretModel?.addCaretListener(caretListener(CaretSide.OLD), this)
        newEditor?.caretModel?.addCaretListener(caretListener(CaretSide.NEW), this)
        // outline/48 R5: once the SMART Diff viewer shows a diff of a place, the notice is done there.
        if (viewer is FilteringDiffViewer) markViewerNoticeDone()
        applyVisibility()
        if (isOutlineVisible) refresh()
        commentWatch.start()
    }

    /** The diff window's viewer switch, looked up once; null when it has none (outline/48 R6). */
    private val viewerSwitch: ViewerSwitch.Switch? by lazy { ViewerSwitch.of(context) }

    /**
     * What the notice about the SMART Diff viewer says, or null while it does not show (outline/48 R1, R4 to R8): it
     * shows in the native side-by-side viewer, while the outline is open, the window can switch, the notice is not done
     * for its place, and the viewer would add something the settings leave on.
     */
    internal fun viewerNoticeText(): String? {
        if (!viewerNoticeOpen()) return null
        val settings = SmartDiffSettings.getInstance()
        return OutlinePanel.viewerNoticeText(
            colors = settings.colorChangesByKind,
            titles = settings.sideTitleTags && SideTitles.leftIsEarlier(change, project),
        )
    }

    private fun viewerNoticeOpen(): Boolean =
        !disposed && FirstRunTips.viewerNoticeAllowed() && viewer is SimpleDiffViewer && viewer !is FilteringDiffViewer && isOutlineVisible && !isMinimised &&
            ViewerSwitch.place(context) !in SmartDiffSettings.getInstance().smartDiffViewerNoticeDone &&
            viewerSwitch != null

    /** Shows or hides the notice as [viewerNoticeText] says. */
    internal fun updateViewerNotice() = panel.showViewerNotice(viewerNoticeText())

    /** Shows this diff in the SMART Diff viewer, whose outline then marks the place done (outline/48 R2). */
    fun switchToSmartDiffViewer() {
        val tool = ViewerSwitch.tool(FilteringDiffTool::class.java) ?: return
        viewerSwitch?.switchTo(tool)
    }

    /** "Not now": the notice no longer shows in this place, in any open outline (outline/48 R4). */
    fun dismissViewerNotice() {
        markViewerNoticeDone()
        updateViewerNotice()
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    private fun markViewerNoticeDone() {
        val settings = SmartDiffSettings.getInstance()
        val place = ViewerSwitch.place(context)
        if (place !in settings.smartDiffViewerNoticeDone) settings.smartDiffViewerNoticeDone = settings.smartDiffViewerNoticeDone + place
    }

    /** The reviewer used the outline: from now on narrow diffs may start with it minimised (outline/38 R9). */
    internal fun outlineUsed() {
        val settings = SmartDiffSettings.getInstance()
        if (!settings.outlineUsed) settings.outlineUsed = true
    }

    private fun displaySnapshot(settings: SmartDiffSettings): DisplaySnapshot = DisplaySnapshot(
        settings.hiddenChangeTypes,
        settings.formattingOnlyInline,
        settings.markCommentOnly,
        settings.rewriteOnlyRules,
        settings.hideReviewed,
        settings.onlyReviewLater,
        settings.onlyChangedSinceReview,
        settings.showReviewButtons,
        settings.quieterOutlineRows,
        settings.markMovedCode,
        settings.groupRelationshipMarkers,
        settings.highlightChangedTokens,
        settings.outlineView,
        settings.hiddenRelationshipKinds,
        settings.markGeneratedFiles,
        settings.linkCrossFileMoves,
        settings.riskiestChangesFirst,
        settings.showOldSignature,
        settings.showChangesInside,
        settings.labelsInCode,
        settings.foldQuietDeclarations,
        settings.colorChangesByKind,
        settings.wordHighlightContrast,
        settings.fadeReviewedCode,
    )

    private fun analysisSnapshot(settings: SmartDiffSettings): AnalysisSnapshot = AnalysisSnapshot(
        engineFor(selection())?.id,
        settings.limits,
        settings.useStructureViewFallback,
        settings.compareLinesWithoutEngine,
        settings.treeSitterLanguages,
        settings.detectCodeMoves,
    )

    /**
     * The engine this outline compares with (engines/04 R1 to R4, R19): a selected engine always wins, then the line
     * comparison when the setting is on and this is a two-sided diff, and otherwise null for the `NoEngine` message.
     * Both [refresh] and the staleness checks call it, so a setting change drops an older result.
     */
    internal fun engineFor(selection: EngineSelection): ComparisonEngine? {
        selection.selected?.let { return it }
        if (lineComparison && SmartDiffSettings.getInstance().compareLinesWithoutEngine) {
            return ApplicationManager.getApplication().getService(LineEngineProvider::class.java).engine()
        }
        return null
    }

    private fun settingsChanged() {
        if (disposed) return
        val settings = SmartDiffSettings.getInstance()
        panel.setFindEnabled(settings.findInOutline)
        panel.updateLegend()
        updateViewerNotice()
        panel.updateStatusLine()
        panel.quietRows = settings.quieterOutlineRows
        pollComments()
        (viewer as? FilteringDiffViewer)?.outlineChanged()
        // outline/40 R7, R8: neither setting of the panel rebuilds the rows, so a shown panel follows them here.
        updateEndOfReview()
        val newAnalysis = analysisSnapshot(settings)
        val newDisplay = displaySnapshot(settings)
        if (!isOutlineVisible) {
            analysisSnapshot = newAnalysis
            displaySnapshot = newDisplay
            return
        }
        if (newAnalysis != analysisSnapshot) {
            analysisSnapshot = newAnalysis
            displaySnapshot = newDisplay
            refresh()
            return
        }
        if (newDisplay != displaySnapshot) {
            displaySnapshot = newDisplay
            if (state is OutlineState.Shown) rebuild()
        }
    }

    /** Shows or hides the outline in this diff window only; the editors stay as they are (§10). */
    override fun setOutlineVisible(visible: Boolean) {
        if (disposed || visible == isOutlineVisible) return
        isOutlineVisible = visible
        context.putUserData(OutlineVisibility.VISIBLE, visible)
        applyVisibility()
        if (visible) refresh()
    }

    /**
     * Minimises the visible outline to its strip or restores the panel, without comparing again; the result stays
     * computed while minimised (outline/02 R8 to R11).
     */
    fun setMinimised(minimised: Boolean) {
        if (disposed || !isOutlineVisible || minimised == isMinimised) return
        // outline/38 R4: restoring an outline minimised for the width keeps it open in this window.
        if (!minimised && isMinimisedForWidth) context.putUserData(OutlineVisibility.KEPT_OPEN, true)
        // outline/38 R9: restoring the panel from its strip is a use of the outline.
        if (!minimised) outlineUsed()
        isMinimisedForWidth = false
        isMinimised = minimised
        SmartDiffSettings.getInstance().outlineMinimised = minimised
        if (minimised) panel.closeFind(focusTree = false)
        applyVisibility()
    }

    /** Calls [diffShown] once, when the splitter first has a width while on screen (outline/38 R1). */
    private fun watchFirstWidth() {
        var decided = false
        lateinit var resized: ComponentAdapter
        lateinit var shownListener: HierarchyListener
        fun check() {
            if (decided || splitter.width <= 0 || !splitter.isShowing) return
            decided = true
            splitter.removeComponentListener(resized)
            splitter.removeHierarchyListener(shownListener)
            diffShown(splitter.width)
        }
        resized = object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = check()
        }
        shownListener = HierarchyListener { if (it.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L) check() }
        splitter.addComponentListener(resized)
        splitter.addHierarchyListener(shownListener)
        // A splitter that already shows with a width gets no event to decide on.
        check()
    }

    /**
     * Minimises the outline to its strip when the diff first shows narrower than [NARROW_WIDTH] (outline/38 R1 to R5):
     * only while the setting is on, the outline is visible and open, the diff was not opened to show a row, and the
     * reviewer has not restored it in this window. The remembered minimised state (outline/02 R14) stays as it was.
     */
    internal fun diffShown(width: Int) {
        if (disposed || reveal != null || !isOutlineVisible || isMinimised) return
        // outline/65 R10: below the code the outline takes no width from the editors.
        if (splitter.position.vertical) return
        if (!SmartDiffSettings.getInstance().minimiseOutlineWhenNarrow) return
        // outline/38 R9: until the reviewer has used an outline, it opens in full, so a new user sees it.
        if (!SmartDiffSettings.getInstance().outlineUsed) return
        if (context.getUserData(OutlineVisibility.KEPT_OPEN) == true) return
        if (width <= 0 || width >= JBUI.scale(NARROW_WIDTH)) return
        isMinimised = true
        isMinimisedForWidth = true
        panel.closeFind(focusTree = false)
        applyVisibility()
    }

    /** Selects the row of a clicked moved marker, restoring the panel first when it is minimised (outline/13 R7, R8). */
    internal fun revealFromMarker(path: OutlinePath) {
        if (disposed || state !is OutlineState.Shown) return
        if (isMinimised) setMinimised(false)
        // The marker's row may be one the find field hides.
        if (!panel.reveal(path, exact = true)) {
            panel.closeFind(focusTree = false)
            panel.reveal(path)
        }
    }

    private fun applyVisibility() {
        if (!isOutlineVisible) {
            hideOutline()
        } else if (isMinimised) {
            splitter.outline = null
            addStrip()
            strip.show(stripDetail(state), stripCount(state))
        } else {
            removeStrip()
            splitter.outline = panel
        }
        // outline/54 R10: the editors' review buttons show only while the outline is minimized.
        editorButtons.outlineChanged()
        updateViewerNotice()
        splitter.revalidate()
        splitter.repaint()
        viewer.component.revalidate()
        viewer.component.repaint()
    }

    private fun hideOutline() {
        panel.closeFind(focusTree = false)
        cancel()
        navigator.clear()
        usageHighlights.clear()
        movedMarkers.clear()
        codeLabels.clear()
        editorButtons.clear()
        reviewedFades.clear()
        quietFolds.clear()
        (viewer as? FilteringDiffViewer)?.hide(HiddenLines.NONE)
        removeStrip()
        splitter.outline = null
        show(OutlineState.Hidden)
    }

    /**
     * Adds the strip to the viewer's edge on the outline's side (outline/65 R8) while the splitter keeps its proportion, so restoring the panel returns
     * it to the width the user last chose (outline/02 R9, R10, R14).
     */
    private fun addStrip() {
        val container = viewer.component as? JPanel ?: return
        if (strip.parent !== container) container.add(strip, splitter.position.stripEdge)
    }

    private fun removeStrip() {
        val container = strip.parent as? JPanel ?: return
        container.remove(strip)
        container.revalidate()
        container.repaint()
    }

    /** Stores [engineId] as the language's default, as the dropdown does (§4), and compares again with it. */
    fun chooseEngine(engineId: EngineId) {
        val registry = EngineRegistry.getInstance(project)
        if (registry.select(languageId).selected?.id == engineId) return
        registry.choose(languageId, engineId)
        analysisSnapshot = analysisSnapshot(SmartDiffSettings.getInstance())
        refresh()
    }

    fun selection(): EngineSelection = EngineRegistry.getInstance(project).select(languageId)

    /** The file's language as the IDE names it, such as `Java`. */
    internal fun languageName(): String =
        Language.findLanguageByID(languageId)?.displayName ?: EngineLanguage.displayName(languageId) ?: languageId

    /** Whether "Analyze This File Anyway" raised the limits for this diff window (outline/05 R13). */
    internal var analyzeAnyway = false
        private set

    /** Compares again with the limits raised [ANALYZE_ANYWAY_FACTOR] times, for this diff window only (outline/05 R13, R14). */
    fun analyzeAnyway() {
        if (disposed) return
        analyzeAnyway = true
        refresh()
    }

    /** Cancels any running comparison and starts a new one from the current documents, if the outline is shown. */
    fun refresh() {
        cancel()
        if (disposed || !isOutlineVisible) return
        val selection = selection()
        panel.showEngines(selection)
        val engine = engineFor(selection)
        if (engine == null) {
            // A previous result may have faded native changes; the message below promises the native diff shows every change.
            (viewer as? FilteringDiffViewer)?.hide(HiddenLines.NONE)
            usageHighlights.clear()
            return show(OutlineState.NoEngine(languageName()))
        }

        val settings = SmartDiffSettings.getInstance()
        val request = ComparisonRequest(
            oldText = oldDocument.immutableCharSequence,
            newText = newDocument.immutableCharSequence,
            languageId = languageId,
            fileName = fileName,
            // outline/05 R13: "Analyze This File Anyway" raises the limits for this diff window.
            limits = if (analyzeAnyway) raised(settings.limits) else settings.limits,
            confidence = settings.confidence,
            useStructureViewFallback = settings.useStructureViewFallback,
            detectCodeMoves = settings.detectCodeMoves,
            snippets = snippets,
        )
        val job = Job(engine, oldDocument.modificationStamp, newDocument.modificationStamp, request.limits.timeoutMillis)
        running = job
        show(OutlineState.Loading)
        val modality = ModalityState.stateForComponent(viewer.component)
        ApplicationManager.getApplication().executeOnPooledThread {
            val result = compare(job, request) ?: return@executeOnPooledThread
            ApplicationManager.getApplication().invokeLater({ finish(job, request, result) }, modality)
        }
    }

    /** Runs the engine on a pooled thread; null when the comparison was canceled for a reason other than the time limit. */
    private fun compare(job: Job, request: ComparisonRequest): ComparisonResult? = try {
        compareSafely(job.engine, request, job)
    } catch (e: ProcessCanceledException) {
        timedOut(job)
    } catch (e: CancellationException) {
        timedOut(job)
    }

    private fun timedOut(job: Job): ComparisonResult? =
        if (job.timedOut) ComparisonResult.timedOut(job.engine, job.timeoutMillis) else null

    /** Renders [result] unless it is stale: a document or the selected engine changed since the request (§9.2 step 3). */
    private fun finish(job: Job, request: ComparisonRequest, result: ComparisonResult) {
        if (disposed || job !== running || job.canceled) return
        // A document listener has already scheduled the next comparison.
        if (documentsChanged(job)) return
        if (engineFor(selection())?.id != job.engine.id) return refresh()
        // The engine result is on screen before the pass starts, so a resolve never delays it (R2). Only the cheap
        // checks run here, on the EDT; the pass reads the project file index on its pooled thread (R3).
        if (ReferencePass.supports(languageId) && ReferencePass.canRun(project, file, result)) {
            showResult(request, result, note = RESOLVING)
            startPass(job, request, result)
        } else {
            showResult(request, result)
            running = null
        }
    }

    private fun documentsChanged(job: Job): Boolean =
        oldDocument.modificationStamp != job.oldStamp || newDocument.modificationStamp != job.newStamp

    /** Runs the reference pass on the pooled thread and replaces the engine result when it returns (R1, R2, R16, R17). */
    private fun startPass(job: Job, request: ComparisonRequest, result: ComparisonResult) {
        val cancellable = job.passCancellation()
        ApplicationManager.getApplication().executeOnPooledThread {
            val outcome = try {
                passRunner?.invoke(request, result, cancellable)
                    ?: ReferencePass.run(project, file, request, result, cancellable)
            } catch (e: ProcessCanceledException) {
                return@executeOnPooledThread
            } catch (e: CancellationException) {
                return@executeOnPooledThread
            }
            if (job.canceled) return@executeOnPooledThread
            ApplicationManager.getApplication().invokeLater(
                { finishPass(job, request, outcome) },
                ModalityState.stateForComponent(viewer.component),
            )
        }
    }

    private fun finishPass(job: Job, request: ComparisonRequest, outcome: ReferencePass.Outcome) {
        if (disposed || job !== running || job.canceled) return
        if (documentsChanged(job)) return
        if (engineFor(selection())?.id != job.engine.id) return refresh()
        running = null
        val note = if (outcome.notGrouped) USAGES_NOT_GROUPED else null
        showResult(request, outcome.result, note, keepSelection = true, policy = outcome.whitespacePolicy)
    }

    /**
     * Hides or shows changes of [type] in every outline and the Changes tree from now on, and rebuilds this one's rows
     * without comparing again (outline/03 R8, R9, R11; changes-tree/04 R20).
     */
    fun setHidden(type: ChangeType, hide: Boolean) {
        val settings = SmartDiffSettings.getInstance()
        settings.hiddenChangeTypes = if (hide) settings.hiddenChangeTypes + type else settings.hiddenChangeTypes - type
        rebuild()
        // This outline is already rebuilt, so its own listener sees no display change; the others and the trees rebuild.
        displaySnapshot = displaySnapshot(settings)
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Hides or shows reviewed changes in every outline, without comparing again (outline/12 R12). */
    fun setHideReviewed(hide: Boolean) = setAndRebuild(SmartDiffSettings.getInstance()::hideReviewed, hide)

    /** Whether "Comment on This Change" is enabled for [item], so the review buttons show it (outline/26 R4). */
    fun canComment(item: OutlineItem): Boolean = CommentOnChangeAction.targetFor(this, item)?.lines != null

    /** Runs "Comment on This Change" on [item] (outline/26 R10). */
    fun commentOn(item: OutlineItem) {
        CommentOnChangeAction.targetFor(this, item)?.let(CommentOnChangeAction::comment)
    }

    /** Shows every change, or only those of one review state, in every outline, without comparing again (outline/52 R5). */
    fun setShowOnly(only: ShowOnly) = setAndRebuild(SmartDiffSettings.getInstance()::showOnly, only)

    /**
     * Turns off everything that hides rows of the outline, in every outline and the Changes tree, and this window's "Show
     * Only Unresolved Comments", without comparing again (outline/52 R3).
     */
    fun clearFilter() {
        if (disposed) return
        val settings = SmartDiffSettings.getInstance()
        settings.clearFilter()
        context.putUserData(ONLY_UNRESOLVED_COMMENTS, false)
        rebuild()
        // As in setHidden: the others and the trees rebuild.
        displaySnapshot = displaySnapshot(settings)
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Whether this file has any mark, for the Clear Reviewed Marks action (outline/12 R11). */
    fun hasReviewedMarks(): Boolean = fileKey?.let(marks::hasMarks) ?: localMarks.isNotEmpty()

    /** Marks or unmarks the selected row's nodes, keeping the selection and never comparing again (outline/12 R2, R14). */
    fun markSelected(mark: Boolean) {
        panel.selectedItem()?.let { setReviewed(it, mark) }
    }

    /** Whether a mark can still be put on a change of [item] (outline/16 R2). */
    internal fun isUnreviewed(item: OutlineItem): Boolean = reviewed.nodesOf(item).any { it !in reviewed.reviewed }

    /** Whether [item] has a change that is neither reviewed nor flagged for later, where Mark Reviewed and Next stops (outline/26 R25). */
    internal fun isToDo(item: OutlineItem): Boolean = reviewed.nodesOf(item).any { it !in reviewed.reviewed && it !in reviewed.later }

    /** Whether [item] has a change a flag can be put on, and whether every such change is flagged (outline/26 R8, R21). */
    internal fun hasUnflagged(item: OutlineItem): Boolean = reviewed.nodesOf(item).any { it !in reviewed.later }
    internal fun hasFlagged(item: OutlineItem): Boolean = reviewed.nodesOf(item).any { it in reviewed.later }

    /** Flags or unflags the selected row's changes for later (outline/26 R16, R21). */
    fun flagSelected(flag: Boolean) {
        panel.selectedItem()?.let { setLater(it, flag) }
    }

    /** The Review Later button: flags the row's changes, or unflags them when all are flagged (outline/26 R8). */
    fun toggleLater(item: OutlineItem) {
        val nodes = reviewed.nodesOf(item)
        if (nodes.isEmpty()) return
        setLater(item, !nodes.all { it in reviewed.later })
    }

    /**
     * Marks the selected change row and selects the next unreviewed one after its place before marking, as a click does
     * (outline/16 R2 to R4, R6, R17). With another row selected it marks nothing.
     */
    fun markAndNext() {
        val rows = panel.changeRows()
        val from = panel.selectedItem()?.let { ReviewNavigation.find(rows, it) }
        if (from != null && rows[from].isChange) setReviewed(rows[from].item, true)
        val next = ReviewNavigation.nextUnreviewed(rows, from, ::isToDo)
        when {
            next != null -> panel.selectRow(rows[next].item)
            // outline/40 R2: at the end of the review, the panel says what is left instead of the one line.
            endOfReview(note = null) -> Unit
            else -> atEnd(ReviewStep.MARK_AND_NEXT, OutlinePanel.allReviewedText(hiddenUnreviewed(), laterCount()))
        }
    }

    /**
     * Whether no change is left to do: every change is reviewed or flagged for later (outline/40 R2), or every shown one
     * is and the hidden ones are mentioned (outline/53 R7).
     */
    private fun nothingLeft(): Boolean {
        if (reviewed.markable.isEmpty()) return false
        if (reviewed.markable.all { it in reviewed.reviewed || it in reviewed.later }) return true
        return panel.changeRows().none { it.isChange && isToDo(it.item) }
    }

    /** What the end-of-review panel shows for this file now (outline/40 R3 to R6). */
    private fun endOfReviewState(note: String?): EndOfReview {
        val marks = panel.commentMarks()
        return EndOfReview(
            reviewed = reviewed.markable.count { it in reviewed.reviewed },
            total = reviewed.markable.size,
            later = laterCount(),
            unresolved = if (marks.details) marks.unresolvedTotal else 0,
            canCopy = canCopyStructuralSummary(),
            note = note,
            hidden = hiddenChanges(),
        ).let { state -> withChangeSet(state) }
    }

    /** [state] with the line of the change set the file was opened from (outline/55 R6, R7). */
    private fun withChangeSet(state: EndOfReview): EndOfReview {
        val set = changeSetPosition()?.first ?: return state
        val totals = ChangeSets.getInstance(project).totals(set)
        if (totals.changes == 0) return state
        return if (totals.allReviewed) {
            state.copy(changeSet = ChangeSetTotals.doneText(set.kind, totals), changeSetDone = true)
        } else {
            state.copy(changeSet = "${set.kind.replaceFirstChar { it.uppercase() }}: ${totals.reviewed} of ${totals.changes} changes reviewed")
        }
    }

    /** The hidden unreviewed changes as the panel names them (outline/53 R7). */
    private fun hiddenChanges(): HiddenChanges {
        val nodes = hiddenUnreviewedNodes()
        if (nodes.isEmpty()) return HiddenChanges.NONE
        val settings = SmartDiffSettings.getInstance()
        val kinds = nodes.map { node ->
            val tags = OutlineModel.tags(node, markCommentOnly = settings.markCommentOnly, rewriteOnly = settings.rewriteOnlyRules)
            // A change with several labels counts once, by what needs reading first.
            (tags.minByOrNull { SummaryOrder.rank(it.text) } ?: Tag.USAGES_RENAMED).text
        }
        return HiddenChanges(kinds.sortedBy(SummaryOrder::rank), canShow = panel.mayHideRows())
    }

    /** "Show Them": shows every change again and selects the first one that was hidden (outline/53 R7). */
    fun showHidden() {
        val nodes = hiddenUnreviewedNodes()
        showEverything()
        val rows = panel.changeRows()
        ReviewNavigation.next(rows, null) { item -> reviewed.nodesOf(item).any { it in nodes } }?.let { panel.selectRow(rows[it].item) }
        updateEndOfReview()
    }

    /** "Mark Them Reviewed": puts a reviewed mark on every hidden change that has none and no flag (outline/53 R7). */
    fun markHiddenReviewed() = setState(hiddenUnreviewedNodes(), true, ReviewedMark.REVIEWED)

    /** Closes the find field and clears the filter, so every change has a row (outline/53 R3, R7). */
    internal fun showEverything() {
        panel.closeFind(focusTree = false)
        if (panel.filterActive()) clearFilter()
    }

    /**
     * Shows the end-of-review panel when its setting is on, nothing of the file is left and the diff window has no next
     * file to go on to; returns whether it did (outline/40 R1, R2).
     */
    private fun endOfReview(note: String?): Boolean {
        val settings = SmartDiffSettings.getInstance()
        if (!settings.reviewNavigation || !settings.endOfReviewPanel || !nothingLeft() || filesToGo(forward = true) != null) return false
        armed = null
        panel.showEndOfReview(endOfReviewState(note))
        return true
    }

    /**
     * Keeps a shown end-of-review panel up to date after a rebuild, with the note it showed, and takes it away once a
     * change is left or its settings are off (outline/40 R3, R7, R8).
     */
    internal fun updateEndOfReview() {
        val shown = panel.endOfReviewShown ?: return
        val settings = SmartDiffSettings.getInstance()
        if (settings.reviewNavigation && settings.endOfReviewPanel && nothingLeft()) {
            panel.showEndOfReview(endOfReviewState(shown.note))
        } else {
            panel.hideEndOfReview()
        }
    }

    /** "Go to First" after the changes flagged for later: selects the first shown row with one (outline/40 R4). */
    fun goToFirstLater() {
        val rows = panel.changeRows()
        ReviewNavigation.next(rows, null, ::hasFlagged)?.let { panel.selectRow(rows[it].item) }
    }

    /** "Go to First" after the unresolved comments: selects the first shown row with one, as "Next Unresolved Comment" does (outline/40 R5). */
    fun goToFirstUnresolved() {
        panel.clearSelection()
        goToCommentedChange(forward = true, unresolvedOnly = true)
    }

    /** "Copy Structural Summary" in the end-of-review panel, as the outline's action does (outline/40 R6). */
    fun copyStructuralSummary() {
        val entry = summaryMarkdownEntry() ?: return
        StructuralSummaryCopy.copy(project, SummaryMarkdown.format(listOf(entry)))
    }

    /** The step a first press at the end of the file armed, and the row it was pressed on (outline/21 R2, R8, R11). */
    private var armed: Pair<ReviewStep, OutlineItem?>? = null

    /**
     * The file has nothing more in [step]'s direction: shows [message] as outline/16 does, or, with the setting on and
     * another file in the diff window's file list, asks for a second press and goes to that file on it (outline/21 R2,
     * R3, R8, R9, R12, R14).
     */
    private fun atEnd(step: ReviewStep, message: String?) {
        val files = filesToGo(step.forward)
        val armedHere = armed?.takeIf { (armedStep, row) -> armedStep == step && sameRow(row, panel.selectedItem()) }
        armed = null
        when {
            files == null -> message?.let(panel::showStatusMessage)
            armedHere != null -> ReviewAcrossFiles.go(context, files, step, passed = 0, source = viewer)
            else -> {
                armed = step to panel.selectedItem()
                panel.showStatusMessage(listOfNotNull(message, ReviewAcrossFiles.hint(step.forward)).joinToString(". "))
            }
        }
    }

    /** The diff window's file list while the setting is on and it has a file in that direction (outline/21 R12). */
    private fun filesToGo(forward: Boolean): DiffWindowFiles.Steps? =
        if (ReviewAcrossFiles.enabled()) DiffWindowFiles.of(viewer.component)?.takeIf { it.canGo(forward) } else null

    private fun sameRow(a: OutlineItem?, b: OutlineItem?): Boolean =
        if (a == null || b == null) a === b else ReviewNavigation.same(a, b)

    /** Another row selected between the two presses cancels the second one (outline/21 R11). */
    internal fun rowSelected(item: OutlineItem?) {
        val (_, row) = armed ?: return
        if (item != null && !sameRow(row, item)) armed = null
    }

    /**
     * Takes the step pending from the file before, once this outline shows its first result (outline/21 R3 to R7, R9):
     * selects the row the step looks for, passes a file whose changes are all reviewed, or stops.
     */
    private fun arrive() {
        val pending = ReviewAcrossFiles.take(context, viewer) ?: return
        val rows = panel.changeRows()
        val target = when (pending.step) {
            ReviewStep.MARK_AND_NEXT -> ReviewNavigation.next(rows, null, ::isToDo)
            ReviewStep.NEXT -> ReviewNavigation.next(rows, null)
            ReviewStep.PREVIOUS -> ReviewNavigation.previous(rows, null)
        }
        val passedText = if (pending.passed > 0) ReviewAcrossFiles.passedText(pending.passed) else null
        if (target != null) {
            panel.selectRow(rows[target].item)
            passedText?.let(panel::showStatusMessage)
            return
        }
        if (pending.step == ReviewStep.MARK_AND_NEXT && reviewed.markable.isNotEmpty()) {
            val files = filesToGo(forward = true)
            if (files != null) {
                // Later, so this viewer is not replaced while it is still showing its result (R4).
                val modality = ModalityState.stateForComponent(viewer.component)
                ApplicationManager.getApplication().invokeLater({
                    if (!disposed) ReviewAcrossFiles.go(context, files, ReviewStep.MARK_AND_NEXT, pending.passed + 1, source = viewer)
                }, modality)
                return
            }
            // outline/40 R2: the panel, with the passed files as its note, when the review ends here.
            if (!endOfReview(passedText)) {
                panel.showStatusMessage(listOfNotNull(passedText, OutlinePanel.allReviewedText(hiddenUnreviewed(), laterCount())).joinToString(". "))
            }
            return
        }
        passedText?.let(panel::showStatusMessage)
    }

    /** Stops a step pending from the file before at an outline that shows no result (outline/21 R5). */
    internal fun stopPendingStep() {
        ReviewAcrossFiles.take(context, viewer)
    }

    /**
     * How many unreviewed changes no row the tree shows stands for (outline/16 R20; settings/05 R10).
     * Flagged changes are counted by [laterCount] instead (outline/26 R26).
     */
    private fun hiddenUnreviewed(): Int {
        return hiddenUnreviewedNodes().size
    }

    private fun hiddenUnreviewedNodes(): Set<ChangeNode> {
        val shown = identitySetOf(panel.changeRows().filter { it.isChange }.flatMap { reviewed.nodesOf(it.item) })
        return identitySetOf(reviewed.markable.filter { it !in reviewed.reviewed && it !in reviewed.later && it !in shown })
    }

    /** Sets the changed-since-review flag of [items] and the rows under them (outline/39 R3). */
    private fun markChanged(items: List<OutlineItem>) {
        for (item in items) {
            item.changedSinceReview = reviewed.isChanged(item)
            markChanged(item.children)
        }
    }

    /** How many changes of the file are flagged for later (outline/26 R26). */
    private fun laterCount(): Int = reviewed.markable.count { it in reviewed.later }

    /**
     * The toolbar's count: how many changes the outline lists and how many of them are reviewed, counted as the summary
     * counts them, also while a filter hides every row; null while the setting is off or there is no change to review
     * (outline/46 R2, R4).
     */
    internal fun toolbarCount(): ToolbarCount? {
        if (disposed || !SmartDiffSettings.getInstance().outlineCountInToolbar) return null
        if (state !is OutlineState.Shown) return null
        val markable = reviewed.markable
        if (markable.isEmpty()) return null
        val position = changeSetPosition()
        val totals = position?.let { ChangeSets.getInstance(project).totals(it.first) }
        return ToolbarCount(
            markable.size,
            markable.count { it in reviewed.reviewed },
            position?.let { ChangeSetTotals.toolbarText(it.second, totals!!) },
            totals?.tooltip,
        )
    }

    /**
     * The change set this diff's file was opened from, with the file's place in it (outline/55 R1). Only the toolbar's part
     * depends on the toolbar count's setting (R5); the end-of-review panel's line does not.
     */
    internal fun changeSetPosition(): Pair<ChangeSet, Int>? {
        if (disposed) return null
        return ChangeSets.getInstance(project).find(fileKey, markContext)
    }

    /** Whether the diff toolbar shows [toolbarCount], as only the SMART Diff viewer's does (outline/46 R2, R4). */
    internal fun showsToolbarCount(): Boolean = viewer is FilteringDiffViewer && toolbarCount() != null

    /** Selects the next or previous change row, as a click does (outline/16 R5, R6). */
    fun goToChange(forward: Boolean) {
        val rows = panel.changeRows()
        val from = panel.selectedItem()?.let { ReviewNavigation.find(rows, it) }
        val to = if (forward) ReviewNavigation.next(rows, from) else ReviewNavigation.previous(rows, from)
        if (to != null) panel.selectRow(rows[to].item) else atEnd(if (forward) ReviewStep.NEXT else ReviewStep.PREVIOUS, message = null)
    }

    /**
     * Selects [item]'s row in the outline without moving the editors' caret or scroll position, when the outline shows
     * the container tree and the find field leaves the row shown (outline/26 R41).
     */
    internal fun selectRowWithoutNavigating(item: OutlineItem) {
        if (SmartDiffSettings.getInstance().outlineView != OutlineView.CONTAINER_TREE) return
        panel.selectRowQuietly(item)
    }

    /** Space toggles a row: all its nodes reviewed unmarks them, otherwise they are marked (outline/12 R2). */
    fun toggleReviewed(item: OutlineItem) {
        val nodes = reviewed.nodesOf(item)
        if (nodes.isEmpty()) return
        setReviewed(item, !nodes.all { it in reviewed.reviewed })
    }

    private fun setReviewed(item: OutlineItem, mark: Boolean) = setState(reviewed.nodesOf(item), mark, ReviewedMark.REVIEWED)

    private fun setLater(item: OutlineItem, flag: Boolean) = setState(reviewed.nodesOf(item), flag, ReviewedMark.LATER)

    /**
     * Puts [state] on [nodes], a row's changes, replacing the other state, or takes [state] off them and leaves the other alone
     * (outline/12 R2, R3; outline/26 R8, R17).
     */
    private fun setState(nodes: Set<ChangeNode>, set: Boolean, state: String) {
        shownRequest ?: return
        // outline/38 R9: a mark set or removed is a use of the outline.
        outlineUsed()
        if (nodes.isEmpty()) return
        val entries = nodes.mapNotNull { node ->
            val path = reviewed.paths[node] ?: return@mapNotNull null
            val fingerprint = reviewed.fingerprints[node] ?: return@mapNotNull null
            ReviewedMark(path = path, fingerprint = fingerprint, markedAt = System.currentTimeMillis(), state = state, context = markContext.key)
        }
        if (fileKey == null) {
            if (set) {
                // settings/06 R1: a mark kept only in this outline counts too.
                RatingPrompt.reviewed(project, RatingPrompt.newlyReviewed(RatingPrompt.LOCAL_KEY_PREFIX + (fileName ?: ""), localMarks, entries, state))
                for (entry in entries) {
                    localMarks.removeAll { it.path == entry.path && it.fingerprint == entry.fingerprint && it.state != state }
                    if (localMarks.none { it.path == entry.path && it.fingerprint == entry.fingerprint }) localMarks += entry
                }
            } else {
                val paths = entries.mapTo(HashSet()) { it.path }
                localMarks.removeAll { it.path in paths && it.state == state }
            }
            rebuild()
        } else if (set) {
            marks.add(fileKey, entries, state)
        } else {
            marks.removePaths(fileKey, entries.mapTo(HashSet()) { it.path }, state, markContext, entries.mapTo(HashSet()) { it.path to it.fingerprint })
        }
    }

    /** Asks, removes every mark of this file and offers them back (outline/12 R11, outline/54 R15, R16). */
    fun askAndClearReviewedMarks() {
        if (disposed || !hasReviewedMarks()) return
        val name = fileName ?: file?.name ?: "this file"
        ClearMarks.ask(project, viewer.component, listOf(name), ::clearReviewedMarks)
    }

    /** The name of this diff's review, as "Start This Review Over" says it (outline/57 R1). */
    internal fun reviewName(): String = when (markContext) {
        MarkContext.LOCAL -> "Local Changes"
        MarkContext.PULL_REQUEST -> "the pull and merge requests"
        else -> "this comparison"
    }

    /** Whether "Start This Review Over" has marks to clear: this diff's review owns a mark (outline/57 R1). */
    internal fun canStartReviewOver(): Boolean = !disposed && fileKey != null && marks.filesOf(markContext) > 0

    /** Asks, removes every mark of this diff's review in every file, and offers them back (outline/57 R2, R3). */
    fun askAndStartReviewOver() {
        if (!canStartReviewOver()) return
        ClearMarks.askStartOver(project, viewer.component, reviewName(), marks.filesOf(markContext)) {
            val removed = marks.clearReview(markContext)
            return@askStartOver { marks.restoreAll(removed) }
        }
    }

    /** Removes every mark of this file and returns what puts them back (outline/12 R11, outline/54 R16). */
    internal fun clearReviewedMarks(): () -> Unit {
        if (fileKey != null) {
            val removed = marks.clear(fileKey)
            return { marks.restore(fileKey, removed) }
        }
        val removed = localMarks.toList()
        localMarks.clear()
        if (removed.isNotEmpty()) rebuild()
        return {
            if (!disposed) {
                localMarks += ReviewedMarks.missing(localMarks, removed)
                rebuild()
            }
        }
    }

    /** Whether the review keys of a read-only editor have change rows to act on (outline/54 R5). */
    internal fun takesReviewKeys(): Boolean = !disposed && isOutlineVisible && panel.hasChangeRows()

    /** Switches this outline and every later one to [view], without comparing the file again (relationships/06 R1, R2). */
    fun setOutlineView(view: OutlineView) = setAndRebuild(SmartDiffSettings.getInstance()::outlineView, view)

    /** Stores [value] in [setting] and rebuilds the rows without comparing again; nothing happens when it is unchanged. */
    private fun <T> setAndRebuild(setting: KMutableProperty0<T>, value: T) {
        if (setting.get() == value) return
        setting.set(value)
        rebuild()
    }

    /** Whether Copy Structural Summary can use the currently shown result (changes-tree/10 R3). */
    internal fun canCopyStructuralSummary(): Boolean =
        (state as? OutlineState.Shown)?.result?.status.let { it == Status.ANALYZED || it == Status.PARTIAL } && shownRequest != null

    /**
     * The current file's unfiltered summary and rows for Copy Structural Summary (changes-tree/10 R3, R10). It rebuilds
     * from the kept result, so copying never compares the file again.
     */
    internal fun summaryMarkdownEntry(): SummaryMarkdown.FileEntry? {
        val shown = state as? OutlineState.Shown ?: return null
        if (shown.result.status != Status.ANALYZED && shown.result.status != Status.PARTIAL) return null
        val request = shownRequest ?: return null
        val settings = SmartDiffSettings.getInstance()
        val policy = shown.whitespacePolicy
        val items = if (settings.outlineView == OutlineView.REFACTORINGS) {
            RefactoringsModel.build(
                shown.result, request.oldText, request.newText, settings.formattingOnlyInline,
                hidden = emptySet(), hiddenKinds = emptySet(), whitespacePolicy = policy,
                markCommentOnly = settings.markCommentOnly, reviewed = emptySet(), hideReviewed = false,
                rewriteOnly = settings.rewriteOnlyRules, evidenceInTooltip = settings.quieterOutlineRows,
            )
        } else {
            OutlineModel.build(
                shown.result, request.oldText, request.newText, settings.formattingOnlyInline,
                hidden = emptySet(), whitespacePolicy = policy, markCommentOnly = settings.markCommentOnly,
                reviewed = emptySet(), hideReviewed = false, rewriteOnly = settings.rewriteOnlyRules,
            )
        }
        val summary = OutlineModel.summary(shown.result, oldText = request.oldText, newText = request.newText,
            whitespacePolicy = policy, markCommentOnly = settings.markCommentOnly, rewriteOnly = settings.rewriteOnlyRules) +
            generatedPart(request, settings)?.let { " · ${it.text}" }.orEmpty()
        val path = ReviewedMarks.keyOf(file?.path, project.basePath) ?: fileName ?: file?.name ?: return null
        return SummaryMarkdown.FileEntry(path, summary, items, quietRows = settings.quieterOutlineRows)
    }

    /** Hides or shows relationships of [kind] in the refactorings view, without comparing the file again (R14). */
    fun setHiddenRelationshipKind(kind: RelationshipKind, hide: Boolean) {
        val settings = SmartDiffSettings.getInstance()
        settings.hiddenRelationshipKinds = if (hide) settings.hiddenRelationshipKinds + kind else settings.hiddenRelationshipKinds - kind
        rebuild()
    }

    /** Rebuilds the shown rows from the kept result, reading the marks without dropping stale ones (outline/12 R8). */
    private fun rebuild() {
        val shown = state as? OutlineState.Shown ?: return
        val request = shownRequest ?: return
        showResult(
            request, shown.result, shown.usageNote, keepSelection = true,
            policy = shown.whitespacePolicy, dropStale = false,
        )
    }

    /**
     * Shows [result]. [dropStale] is false only for a rebuild from the kept result, which reads the marks without
     * dropping those whose text no longer matches; a freshly compared result drops them (outline/12 R8).
     */
    private fun showResult(
        request: ComparisonRequest,
        result: ComparisonResult,
        note: String? = null,
        keepSelection: Boolean = false,
        policy: WhitespacePolicy? = null,
        dropStale: Boolean = true,
    ) {
        // The file region alone would repeat the native diff, and a line comparison with no moved block reports no
        // structural change; show the message in place of an empty tree (engines/04 R14).
        if (result.analysisNote == AnalysisNote.LINES && result.changes.isEmpty()) {
            (viewer as? FilteringDiffViewer)?.hide(HiddenLines.NONE)
            show(OutlineState.NoMovedLines)
            return
        }
        val settings = SmartDiffSettings.getInstance()
        val hidden = settings.hiddenChangeTypes
        val markCommentOnly = settings.markCommentOnly
        val rewriteOnly = settings.rewriteOnlyRules
        val hideReviewed = settings.hideReviewed
        val onlyLater = settings.onlyReviewLater
        val whitespacePolicy = policy ?: whitespacePolicy(languageId)
        val selection = if (keepSelection) panel.selectedPath() else null
        val view = settings.outlineView
        val quietRows = settings.quieterOutlineRows
        panel.quietRows = quietRows
        reviewed = if (fileKey == null) {
            val applied = ReviewedMarks.applyMarks(localMarks, result, request, whitespacePolicy)
            if (dropStale && applied.stale.isNotEmpty()) {
                localMarks.removeAll(applied.stale)
                // outline/39 R1: kept as changed since review, as the stored marks are.
                localMarks += applied.changedMarks
            }
            applied
        } else {
            marks.apply(fileKey, result, request, whitespacePolicy, dropStale, markContext)
        }
        val reviewedNodes = reviewed.reviewed
        val laterNodes = reviewed.later
        // outline/39 R5: "Show Only Changed Since Review" shows only those changes, and with "Show Only Unresolved
        // Comments" too only the changes both keep.
        val onlyChanged = if (settings.onlyChangedSinceReview) reviewed.changed else null
        // outline/29 R16, R25: with "Show Only Unresolved Comments", the nodes whose rows have unresolved threads in the
        // container tree as it is without that rule; null while it is off or the outline has no thread details.
        val unresolved = if (onlyUnresolvedComments && reviewThreads != null) {
            unresolvedNodes(
                OutlineModel.build(
                    result, request.oldText, request.newText, settings.formattingOnlyInline, hidden, whitespacePolicy,
                    markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater,
                ),
            )
        } else {
            null
        }
        hidesWithoutUnresolved = unresolved != null &&
            OutlineModel.hiddenCount(result, hidden, markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater, unresolved) > 0
        val shownOnly = when {
            onlyChanged == null -> unresolved
            unresolved == null -> onlyChanged
            else -> identitySetOf(onlyChanged.filter { it in unresolved })
        }
        val rows = if (view == OutlineView.REFACTORINGS) {
            RefactoringsModel.build(
                result, request.oldText, request.newText, settings.formattingOnlyInline, hidden,
                settings.hiddenRelationshipKinds, whitespacePolicy, markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly,
                evidenceInTooltip = quietRows, later = laterNodes, onlyLater = onlyLater, unresolved = shownOnly,
            )
        } else {
            OutlineModel.build(
                result, request.oldText, request.newText, settings.formattingOnlyInline, hidden, whitespacePolicy,
                markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater, shownOnly,
            )
        }
        // relationships/09 R10, R11, R24: the notes of this file's cross-file moves, once they are matched for this result.
        val crossFile = if (settings.linkCrossFileMoves && crossFileFor === result) crossFileLinks else emptyMap()
        val annotated = CrossFileMoves.annotate(rows, crossFile)
        // outline/23 R2, R8, R11: behaviour changes first inside each container, only while the setting is on.
        val items = if (settings.riskiestChangesFirst) RiskOrder.sort(annotated) else annotated
        // outline/39 R3: the `changed since review` label on each row whose own change changed since it was reviewed.
        if (reviewed.changed.isNotEmpty()) markChanged(items)
        val revealApplied = !keepSelection && reveal != null
        // outline/56 R1: the first result this diff shows counts it among the first-run diffs.
        if (!countedFirstRun) {
            countedFirstRun = true
            FirstRunTips.diffOpened()
            updateViewerNotice()
        }
        shownRequest = request
        show(
            OutlineState.Shown(
                result,
                // outline/63 R3: a snippet comparison's lone pair first says what it keeps.
                (if (snippets) OutlineModel.snippetParts(result) else emptyList()) +
                    OutlineModel.summaryParts(result, hidden, request.oldText, request.newText, whitespacePolicy, markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater, shownOnly, reviewed.changed) +
                    listOfNotNull(generatedPart(request, settings)),
                items,
                OutlineModel.hiddenCount(result, hidden, markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater, shownOnly),
                note,
                whitespacePolicy,
            ),
        )
        if (fileKey != null && dropStale && reviewed.stale.isNotEmpty()) marks.publish(fileKey)
        updateEndOfReview()
        // outline/24 R2, R10, R13: the container tree's labels in both views, only while the setting is on. The review
        // buttons in the editors use the same rows, whether code labels are on or off (outline/26 R38, R39).
        val containerTree = if (view == OutlineView.REFACTORINGS) {
            CrossFileMoves.annotate(
                OutlineModel.build(
                    result, request.oldText, request.newText, settings.formattingOnlyInline, hidden, whitespacePolicy,
                    markCommentOnly, reviewedNodes, hideReviewed, rewriteOnly, laterNodes, onlyLater, shownOnly,
                ),
                crossFile,
            )
        } else {
            // The rows before the riskiest-first order, so both views agree on which label a line keeps (R6, R10).
            annotated
        }
        if (settings.labelsInCode) codeLabels.show(CodeLabels.targets(containerTree)) else codeLabels.clear()
        editorButtons.show(containerTree)
        // outline/25 R5 to R7, R17 to R21: the foldable declarations of the container tree without the filter, in both views,
        // and the import blocks of an import-only file region change.
        // outline/41 R4: the same tree without the filter gives each line of the SMART Diff viewer its kind.
        val byKind = settings.colorChangesByKind && viewer is FilteringDiffViewer
        // outline/37 R2: the reviewed rows come from the same tree, so a row hidden by the filter or Hide Reviewed fades too.
        val fadeReviewed = settings.fadeReviewedCode && reviewedNodes.isNotEmpty()
        val fullTree = if (isFoldingQuietDeclarations || byKind || fadeReviewed) {
            OutlineModel.build(
                result, request.oldText, request.newText, settings.formattingOnlyInline, emptySet(), whitespacePolicy,
                markCommentOnly, reviewedNodes, false, rewriteOnly,
            )
        } else {
            emptyList()
        }
        if (isFoldingQuietDeclarations) {
            quietFolds.show(QuietFolds.targets(fullTree) + QuietFolds.importTargets(result.fileRegion))
        } else {
            quietFolds.clear()
        }
        // outline/41 R4: a move to or from another file with its body unchanged is moved, so the rows carry their links.
        val kindLines = if (byKind) {
            KindLines.of(CrossFileMoves.annotate(fullTree, crossFile), result.fileRegion, request.oldText, request.newText)
        } else {
            KindLines.NONE
        }
        val faded = if (fadeReviewed) ReviewedFades.targets(fullTree) else emptyList()
        if (settings.markMovedCode) {
            val grouped = if (settings.groupRelationshipMarkers) {
                // relationships/09 R20: a cross-file move adds its row to the declaration's marker.
                CrossFileMoves.targets(items, RelationshipTargets.from(items, result, view))
            } else {
                emptyList()
            }
            movedMarkers.show(MovedCodeMarkers.targets(items), grouped, faded)
        } else {
            movedMarkers.clear()
        }
        // outline/54 R14: a line with a marker gets no check mark of its own, so this comes after the markers.
        reviewedFades.show(faded, movedMarkers.oldIconLines, movedMarkers.newIconLines)
        if (view == OutlineView.REFACTORINGS) {
            usageHighlights.show(result, settings.hiddenRelationshipKinds)
        } else {
            usageHighlights.clear()
        }
        if (keepSelection) {
            if (selection != null) panel.reveal(selection, scrollEditors = false)
        } else {
            reveal?.let { path ->
                panel.reveal(path)
                // outline/27 R11: a row opened by "Comment on This Change" from a review tree is commented on once shown.
                CommentOnChangeAction.revealed(this, path)
            }
            reveal = null
            arrive()
        }
        // declarations/10 R1, R11, R18: the changed runs, built only while the setting is on.
        val runs = if (settings.highlightChangedTokens) ChangedRuns.of(result, request.oldText, request.newText) else ChangedRuns.NONE
        (viewer as? FilteringDiffViewer)?.hide(HiddenLines.of(result, hidden, request.oldText, request.newText, markCommentOnly, rewriteOnly), runs, kindLines, settings.wordHighlightContrast)
        // Follow once after a result shown when a caret move was skipped while a comparison was pending (R8); ranges stay valid during the reference pass.
        if (!revealApplied && caretFollowPending) followLastCaret(afterResult = true)
        if (settings.linkCrossFileMoves && crossFileRequested !== result) matchCrossFile(request, result)
    }

    /** The links of this file's cross-file moves, matched for [crossFileFor] (relationships/09). */
    private var crossFileLinks: Map<CrossFileMoves.End, List<CrossFileLink>> = emptyMap()

    /** Every move and extraction of this file's change set, for "Compare Moved Code" (relationships/12 R1, R2). */
    private var crossFileChain: List<CrossFileLink> = emptyList()
    private var crossFileOwn = -1
    private var crossFileFor: ComparisonResult? = null
    private var movesUnknown = false
    private var crossFileRequested: ComparisonResult? = null
    private var crossFileJob = 0L

    /**
     * This outline's own summary scope for the other files of its change set, disposed with it; when their summaries
     * arrive, the moves are matched again (relationships/09 R22).
     */
    private val crossFileScope by lazy {
        CrossFileMoveService.getInstance(project).createScope(this) {
            ApplicationManager.getApplication().invokeLater({ crossFileSummariesArrived() }, ModalityState.any())
        }
    }

    /** Test seam: finds the links of [result] off the event dispatch thread; null uses the project's change sets. */
    internal var crossFileMatcher: ((ComparisonRequest, ComparisonResult) -> CrossFileMoveService.Matched)? = null

    private fun crossFileSummariesArrived() {
        if (disposed || !SmartDiffSettings.getInstance().linkCrossFileMoves) return
        val shown = state as? OutlineState.Shown ?: return
        val request = shownRequest ?: return
        matchCrossFile(request, shown.result)
    }

    /**
     * Matches this file's removed and added declarations with the other files of its change set on a pooled thread, and
     * rebuilds the rows when the links changed; the rows are shown before, without waiting (relationships/09 R22).
     */
    private fun matchCrossFile(request: ComparisonRequest, result: ComparisonResult) {
        crossFileRequested = result
        if (result.status != Status.ANALYZED && result.status != Status.PARTIAL) return
        val job = ++crossFileJob
        val formattingInline = SmartDiffSettings.getInstance().formattingOnlyInline
        val matcher: (ComparisonRequest, ComparisonResult) -> CrossFileMoveService.Matched =
            crossFileMatcher ?: { req, res -> crossFileLinksOf(req, res, formattingInline) }
        ApplicationManager.getApplication().executeOnPooledThread {
            val matched = try {
                matcher(request, result)
            } catch (e: ProcessCanceledException) {
                return@executeOnPooledThread
            } catch (e: Exception) {
                thisLogger().warn("Cannot match moves across files", e)
                NO_CROSS_FILE
            }
            val links = matched.links
            ApplicationManager.getApplication().invokeLater({
                if (disposed || job != crossFileJob) return@invokeLater
                val shown = state as? OutlineState.Shown ?: return@invokeLater
                if (shown.result !== result) return@invokeLater
                val before = if (crossFileFor === result) crossFileLinks else emptyMap()
                val noteBefore = singleFileNote()
                crossFileLinks = links
                movesUnknown = matched.movesUnknown
                crossFileChain = matched.chain
                crossFileOwn = matched.own
                crossFileFor = result
                if (notes(before) != notes(links) || noteBefore != singleFileNote()) rebuild()
            }, ModalityState.any())
        }
    }

    private fun notes(links: Map<CrossFileMoves.End, List<CrossFileLink>>): Map<CrossFileMoves.End, String> =
        links.mapValues { (_, list) -> list.joinToString("|") { link -> link.note + "@" + link.otherRange } }

    private fun crossFileLinksOf(request: ComparisonRequest, result: ComparisonResult, formattingInline: Boolean): CrossFileMoveService.Matched {
        if (project.isDefault || disposed) return NO_CROSS_FILE
        val service = CrossFileMoveService.getInstance(project)
        val found = service.lookUp(change, file?.path)
        val set = found.set
        if (set == null && !found.isSingleFile) return NO_CROSS_FILE
        val items = OutlineModel.build(result, request.oldText, request.newText, formattingInline)
        val own = CrossFileMoves.scan(items, request.oldText, request.newText)
        if (set == null) return CrossFileMoveService.Matched(emptyMap(), emptyList(), movesUnknown = CrossFileMoves.mayHaveMoved(own.candidates))
        return service.matchedOf(set, own.candidates, crossFileScope, own.types)
    }

    /**
     * What the header says when the shown diff has one file of a change without the others, so code moved to or from
     * another file only reads as removed or added; null when moves are looked up or turned off (relationships/09 R26).
     */
    internal fun singleFileNote(): String? {
        val shown = state as? OutlineState.Shown ?: return null
        if (!movesUnknown || !SmartDiffSettings.getInstance().linkCrossFileMoves || crossFileFor !== shown.result) return null
        return SINGLE_FILE_NOTE
    }

    /** The "Compare Moved Code" chain of the shown result, or nothing while the setting is off (relationships/12 R2, R16). */
    internal fun movedCodeChain(): List<CrossFileLink> {
        val shown = state as? OutlineState.Shown ?: return emptyList()
        if (!SmartDiffSettings.getInstance().linkCrossFileMoves || crossFileFor !== shown.result) return emptyList()
        return crossFileChain
    }

    /**
     * Opens the diff window of every move and extraction of the change set at [link]'s (relationships/12 R1, R3, R8).
     * This file's ends are read from the shown comparison, so the ranges found in its documents are cut from the same texts.
     */
    fun compareMovedCode(link: CrossFileLink?) {
        val chain = movedCodeChain()
        if (chain.isEmpty()) return
        val texts = movedCodeTexts() ?: return
        chainOpener(chain, MovedCodeChain.indexOf(chain, link), texts)
    }

    /** Test seam: opens the chain's diff window; the platform's diff chain by default (relationships/12 R12). */
    internal var chainOpener: (List<CrossFileLink>, Int, CompareWithOriginal.Texts) -> Unit = { chain, index, texts ->
        CompareWithOriginal.showChain(project, chain, index, texts)
    }

    /**
     * The texts of the chain's ends: this file's from the shown comparison, so the ranges found in its documents are
     * cut from the same texts, and the other files' from their changes; null while no comparison is shown.
     */
    internal fun movedCodeTexts(): CompareWithOriginal.Texts? {
        val request = shownRequest ?: return null
        val thisFile = crossFileOwn
        return CompareWithOriginal.Texts { entry, own ->
            if (entry.fileOf(own) != thisFile) CrossFileMoveService.sideText(entry, own)
            else if (entry.isRemovedEnd(own)) request.oldText else request.newText
        }
    }

    /** What "Open in Diff Window" does for [link]'s popup: open the chain when it holds the link, else null (relationships/12 R8, R16). */
    internal fun openInWindowFor(link: CrossFileLink): (() -> Unit)? =
        if (MovedCodeChain.contains(movedCodeChain(), link)) ({ compareMovedCode(link) }) else null

    /** Opens the other file's diff of [link] with its declaration selected (relationships/09 R14, R19). */
    fun goToCrossFileMove(link: CrossFileLink) {
        if (!CrossFileMoveService.goToOther(project, link)) panel.showMessageBalloon("Cannot open ${link.otherName}")
    }

    /**
     * Shows the removed declaration beside the added one in a popup (relationships/09 R15 to R19). This file's side comes
     * from the shown comparison; the other file's side is read off the event dispatch thread.
     */
    fun compareCrossFileMove(link: CrossFileLink) {
        if (link.kind.isExtractedType) {
            // relationships/15 R11 to R14: every file a member's code is cut from is read, so a missing one shows the
            // balloon instead of failing later.
            readThenShow(link, CompareWithOriginal.groupTexts(link)) { texts ->
                val sides = CompareWithOriginal.groupSides(link, { texts[it to true] ?: "" }, { texts[it to false] ?: "" })
                CompareWithOriginal.show(project, link, sides, viewer.component)
            }
            return
        }
        // The other end is removed when this end is added, so its text is the other file's old side.
        val other = link.otherFile to !link.removed
        readThenShow(link, listOf(link.ownFile to link.removed, other)) { texts ->
            // relationships/12 R8: "Open in Diff Window" opens the chain of the change set at this move or extraction.
            val own = texts.getValue(link.ownFile to link.removed)
            CompareWithOriginal.show(project, link, own, texts.getValue(other), viewer.component, openInWindowFor(link))
        }
    }

    /**
     * Reads the texts [needed] by a comparison of [link], each a file and whether its old side is meant, off the event
     * dispatch thread, then runs [show] with them on it. This file's texts come from the shown comparison. When one
     * cannot be read, a balloon says so and [show] does not run (relationships/09 R15, relationships/15 details).
     */
    private fun readThenShow(link: CrossFileLink, needed: List<kotlin.Pair<Int, Boolean>>, show: (Map<kotlin.Pair<Int, Boolean>, CharSequence>) -> Unit) {
        val request = shownRequest ?: return
        val modality = ModalityState.stateForComponent(viewer.component)
        ApplicationManager.getApplication().executeOnPooledThread {
            val texts = HashMap<kotlin.Pair<Int, Boolean>, CharSequence>()
            var missing: String? = null
            for ((file, old) in needed.distinct()) {
                val text = if (file == link.ownFile) {
                    if (old) request.oldText else request.newText
                } else {
                    try {
                        CrossFileMoveService.fileText(link.files, file, old)
                    } catch (e: Exception) {
                        if (e is ProcessCanceledException) throw e
                        thisLogger().warn("Cannot read ${link.files[file].name}", e)
                        null
                    }
                }
                if (text == null) {
                    missing = CrossFileMoves.nameOf(file, link.files)
                    break
                }
                texts[file to old] = text
            }
            ApplicationManager.getApplication().invokeLater({
                if (disposed) return@invokeLater
                if (missing != null) panel.showMessageBalloon("Cannot read $missing") else show(texts)
            }, modality)
        }
    }

    private fun onDocumentChanged(event: DocumentEvent) {
        if (disposed || !isOutlineVisible) return
        cancel()
        navigator.releaseScrollSync()
        usageHighlights.clear()
        movedMarkers.clear()
        codeLabels.clear()
        editorButtons.clear()
        reviewedFades.clear()
        (viewer as? FilteringDiffViewer)?.forgetHidden(lineEdit(event))
        debounce.restart()
    }

    /**
     * The lines [event] replaced, for the kinds to move with the edit (outline/41 R24); null when both sides show the
     * same document, whose kinds are then dropped.
     */
    private fun lineEdit(event: DocumentEvent): FilteringDiffViewer.LineEdit? {
        if (oldDocument === newDocument) return null
        val document = event.document
        val start = document.getLineNumber(event.offset)
        val oldEnd = start + event.oldFragment.count { it == '\n' } + 1
        val newEnd = start + event.newFragment.count { it == '\n' } + 1
        return FilteringDiffViewer.LineEdit(document === newDocument, start, oldEnd, newEnd)
    }

    private fun cancel() {
        debounce.stop()
        running?.canceled = true
        running = null
    }

    private fun show(state: OutlineState) {
        if (state !is OutlineState.Shown) {
            shownRequest = null
            usageHighlights.clear()
            movedMarkers.clear()
            codeLabels.clear()
            editorButtons.clear()
            reviewedFades.clear()
            // outline/25 R14: the folds stay while a new comparison runs, and its result updates them.
            if (state !is OutlineState.Loading) quietFolds.clear()
        }
        this.state = state
        panel.show(state)
        (viewer as? FilteringDiffViewer)?.outlineChanged()
        strip.show(stripDetail(state), stripCount(state))
        // A file whose outline shows no result stops a step from the file before (outline/21 R5).
        if (state !is OutlineState.Shown && state !is OutlineState.Loading) stopPendingStep()
    }

    private fun caretListener(side: CaretSide): CaretListener = object : CaretListener {
        override fun caretPositionChanged(event: CaretEvent) {
            if (disposed || suppressCaretFollow > 0) return
            lastCaretSide = side
            lastCaretOffset = event.caret?.offset ?: return
            // A comparison is pending or running; the shown result is stale or missing until the new one (R8).
            // Focus is checked when the timer fires, so a click that moves the caret before focus settles is followed.
            if (debounce.isRunning || state !is OutlineState.Shown) caretFollowPending = true
            caretDebounce.restart()
        }
    }

    /** Fires the caret-follow debounce at once (outline/07, tests). */
    @TestOnly
    internal fun fireCaretFollow() {
        caretDebounce.stop()
        followLastCaret()
    }

    private fun isOutlineFocused(): Boolean =
        outlineFocusedOverride ?: run {
            val focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return false
            SwingUtilities.isDescendingFrom(focus, panel)
        }

    private fun isEditorFocused(side: CaretSide): Boolean =
        editorFocusedOverride ?: run {
            val focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return false
            val editor = if (side == CaretSide.OLD) oldEditor else newEditor
            editor != null && SwingUtilities.isDescendingFrom(focus, editor.contentComponent)
        }

    /** Selects the row of the last caret position when conditions allow (outline/07 R1-R8, R10). */
    private fun followLastCaret(afterResult: Boolean = false) {
        // outline/54 R9: a minimized outline follows too, so the keys and shortcuts act on the declaration at the caret.
        if (disposed || !isOutlineVisible || state !is OutlineState.Shown || isOutlineFocused()) return
        if (!afterResult && debounce.isRunning) {
            // A comparison is pending while the document debounce runs; the shown result is stale until the next one (R8).
            caretFollowPending = true
            return
        }
        val side = lastCaretSide ?: return
        if (!isEditorFocused(side)) return
        val offset = lastCaretOffset
        val shown = state as? OutlineState.Shown ?: return
        val match = matchingItem(shown.items, side, offset, skipContainers = true)
        // A row the find field hides is not selected, and neither is one above it.
        if (match != null && match !== panel.selectedItem() && panel.isShown(match)) {
            panel.reveal(OutlinePath.of(pathTo(shown.items, match)), scrollEditors = false)
            // outline/42: moved code brings its other end into view in the other editor.
            if (!isMinimised && SmartDiffSettings.getInstance().followMovedCode && match.moved && match.frames.isEmpty() && panel.selectedItem() === match) {
                navigator.follow(match, fromOld = side == CaretSide.OLD)
            }
        }
        caretFollowPending = false
    }

    /** The path from the top level to [target], or a single-element path when not found in the tree. */
    private fun pathTo(items: List<OutlineItem>, target: OutlineItem): List<OutlineItem> {
        fun find(level: List<OutlineItem>, prefix: List<OutlineItem>): List<OutlineItem>? {
            for (item in level) {
                val next = prefix + item
                if (item === target) return next
                val child = find(item.children, next)
                if (child != null) return child
            }
            return null
        }
        return find(items, emptyList()) ?: listOf(target)
    }

    /** The innermost shown row for [offset] on [side], or null; the editor's Expand Declaration action uses it (outline/14 R2). */
    internal fun rowAt(side: CaretSide, offset: Int): OutlineItem? {
        val shown = state as? OutlineState.Shown ?: return null
        return matchingItem(shown.items, side, offset)
    }

    /**
     * The innermost shown row for [offset] on [side], or null (outline/07 R1-R3, R6, R7). With [skipContainers], a
     * container row matches only where [OutlineItem.followsCaretAt] allows, so a caret on an unchanged line of a container
     * keeps the selection or selects a changed member instead of framing the whole container (outline/07 R11, R12).
     */
    private fun matchingItem(items: List<OutlineItem>, side: CaretSide, offset: Int, skipContainers: Boolean = false): OutlineItem? {
        val matches = mutableListOf<Match>()
        val lines = lineOf(side)
        fun visit(level: List<OutlineItem>, index: IntArray) {
            for (item in level) {
                val i = index[0]++
                if (item.isGroup || (skipContainers && !item.followsCaretAt(side == CaretSide.OLD, offset, lines))) {
                    visit(item.children, index)
                    continue
                }
                // The file region's changed parts are its range and its frames (outline/07 R13).
                val ranges = listOfNotNull(if (side == CaretSide.OLD) item.oldRange else item.newRange) +
                    if (item.kind == ItemKind.FILE_REGION) item.frames.mapNotNull { if (side == CaretSide.OLD) it.old else it.new } else emptyList()
                ranges.firstOrNull { contains(it, offset, side) }?.let { range ->
                    matches += Match(item, range.end - range.start, item.kind != ItemKind.RELATIONSHIP, i)
                }
                visit(item.children, index)
            }
        }
        visit(items, intArrayOf(0))
        if (matches.isEmpty()) return null
        return matches.minWith(compareBy<Match> { it.length }.thenByDescending { it.prefer }.thenBy { it.order }).item
    }

    /** The line of an offset in the document of [side], clamped to the document. */
    private fun lineOf(side: CaretSide): (Int) -> Int {
        val document = if (side == CaretSide.OLD) oldDocument else newDocument
        return { offset -> document.getLineNumber(offset.coerceIn(0, document.textLength)) }
    }

    private data class Match(val item: OutlineItem, val length: Int, val prefer: Boolean, val order: Int)

    /** Whether [range] contains [offset] (outline/07 details: `start <= offset < end`, or `offset == end` at document end). */
    private fun contains(range: TextRange, offset: Int, side: CaretSide): Boolean {
        if (offset < range.start || offset > range.end) return false
        if (offset < range.end) return true
        // offset == range.end: only the last character of the document.
        val length = when (side) {
            CaretSide.OLD -> oldDocument.textLength
            CaretSide.NEW -> newDocument.textLength
        }
        return offset == length
    }

    /**
     * The part `generated` for a generated file while "Mark generated files" is on, else null (changes-tree/08 R16, R17).
     * The file is compared as any other; only its summary line says so.
     */
    private fun generatedPart(request: ComparisonRequest, settings: SmartDiffSettings): SummaryPart? {
        if (!settings.markGeneratedFiles) return null
        val name = fileName ?: file?.name ?: return null
        val text = if (request.newText.isNotEmpty()) request.newText else request.oldText
        val source = GeneratedFiles.getInstance(project).source(file?.path, name) { text }
        return if (source != null) SummaryPart("generated") else null
    }

    /**
     * What the strip says for [state]. A fallback keeps its reason and never uses the empty summary line, which would
     * claim there are no structural changes when the analysis did not run (outline/02 R9).
     */
    private fun stripDetail(state: OutlineState): String? = when (state) {
        OutlineState.Hidden -> null
        OutlineState.Loading -> "Comparing…"
        is OutlineState.NoEngine -> "No comparison engine supports ${state.languageName} files"
        OutlineState.NoMovedLines -> "No moved lines found. The native diff shows every change."
        is OutlineState.Shown -> when (state.result.status) {
            Status.ANALYZED, Status.PARTIAL -> state.summary
            Status.UNSUPPORTED -> fallbackDetail("Not supported", state)
            Status.TOO_LARGE -> fallbackDetail("Too large to analyze", state)
            Status.FAILED -> fallbackDetail("Analysis failed", state)
        }
    }

    /**
     * The number on the strip: the changes left to review, counted as the summary's `N/M reviewed` counts them; null
     * without an analyzed result or with nothing left (outline/38 R6).
     */
    private fun stripCount(state: OutlineState): Int? {
        // Counted only while the strip shows; applyVisibility updates it when the outline is minimised later.
        if (!isMinimised) return null
        val shown = state as? OutlineState.Shown ?: return null
        if (shown.result.status != Status.ANALYZED && shown.result.status != Status.PARTIAL) return null
        val request = shownRequest ?: return null
        val reviewedNodes = identitySetOf(reviewed.reviewed)
        val left = OutlineModel.markableNodes(shown.result, request.oldText, request.newText, shown.whitespacePolicy)
            .count { it !in reviewedNodes }
        return left.takeIf { it > 0 }
    }

    private fun fallbackDetail(title: String, state: OutlineState.Shown): String =
        state.result.fallbackReason?.let { "$title: $it" } ?: title

    override fun dispose() {
        disposed = true
        commentWatch.stop()
        closeThreadPopup()
        panel.stopStatusMessage()
        caretDebounce.stop()
        cancel()
        navigator.clear()
        usageHighlights.clear()
        movedMarkers.clear()
        codeLabels.clear()
        editorButtons.clear()
        reviewedFades.clear()
        quietFolds.clear()
        removeStrip()
        state = OutlineState.Hidden
        panel.show(OutlineState.Hidden)
        viewer.component.putClientProperty(CONTROLLER, null)
        oldEditor?.putUserData(EDITOR_KEY, null)
        newEditor?.putUserData(EDITOR_KEY, null)
    }

    /** One comparison: its engine, the document stamps it was made from, and its cancellation with the time limit (§9.2 step 5). */
    private class Job(val engine: ComparisonEngine, val oldStamp: Long, val newStamp: Long, val timeoutMillis: Long) : Cancellation {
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

        /** The pass's cancellation reads only the job's flag; the pass keeps its own 1 s clock (R17). */
        fun passCancellation(): Cancellation = Cancellation { if (canceled) throw ProcessCanceledException() }
    }

    companion object {
        /** No links and no chain: a diff in no change set, or a failed match. */
        private val NO_CROSS_FILE = CrossFileMoveService.Matched(emptyMap(), emptyList())

        const val DEBOUNCE_MILLIS = 300

        /** Below this width, in unscaled pixels, a new diff starts with the outline minimised (outline/38 R1). */
        const val NARROW_WIDTH = 1600

        /** How often the editors' review models are read; within outline/28 R7's 1 s (details §2). */
        const val COMMENT_POLL_MILLIS = 500

        /** A diff window's "Show Only Unresolved Comments", in its context (outline/29 R17). */
        private val ONLY_UNRESOLVED_COMMENTS: Key<Boolean> = Key.create("smartdiff.only.unresolved.comments")

        /** Debounce for caret-follow selection (outline/07 R5). */
        const val CARET_DEBOUNCE_MILLIS = 100

        /** The grey note while the reference pass runs, and after it could not run (relationships/04 R2, R17). */
        const val RESOLVING = "Resolving usages…"
        const val USAGES_NOT_GROUPED = "usages not grouped"

        /** The header's note in a diff of one file without the rest of its change, and its tooltip (relationships/09 R26). */
        const val SINGLE_FILE_NOTE = "One file: moves to other files not shown"
        const val SINGLE_FILE_TOOLTIP = "This diff has one file of the change without the others, so code moved to or from another file " +
            "only reads as removed or added. Open the file from its whole commit or change list to see such moves."

        /** The fallback whitespace policy before the pass reports the parsed dialect; Scala keeps its stricter policy. */
        internal fun whitespacePolicy(languageId: String): WhitespacePolicy = when (languageId) {
            "JAVA" -> WhitespacePolicy.INSIGNIFICANT
            "kotlin" -> WhitespacePolicy.KOTLIN_LINE_BREAKS
            "Shell Script" -> WhitespacePolicy.SEPARATION_SIGNIFICANT
            "Scala" -> WhitespacePolicy.SCALA3_INDENTATION
            "JSON", "JSON5" -> WhitespacePolicy.INSIGNIFICANT
            "yaml" -> WhitespacePolicy.SIGNIFICANT
            "Properties" -> WhitespacePolicy.INSIGNIFICANT
            "TOML" -> WhitespacePolicy.LINE_BREAKS_SIGNIFICANT
            "XML", "HTML", "XHTML" -> WhitespacePolicy.INSIGNIFICANT
            "Markdown" -> WhitespacePolicy.SIGNIFICANT
            "Python" -> WhitespacePolicy.INDENTATION_SIGNIFICANT
            "Rust" -> WhitespacePolicy.INSIGNIFICANT
            "JavaScript", "ECMAScript 6", "JSX Harmony", "Flow JS", "TypeScript", "TypeScript JSX" -> WhitespacePolicy.INSIGNIFICANT
            "go" -> WhitespacePolicy.LINE_BREAKS_SIGNIFICANT
            "CSS", "SCSS", "LESS" -> WhitespacePolicy.INSIGNIFICANT
            "PHP" -> WhitespacePolicy.INSIGNIFICANT
            "SQL" -> WhitespacePolicy.INSIGNIFICANT
            else -> WhitespacePolicy.SIGNIFICANT
        }

        /** The outline toggle's state for one diff window, shared by the viewers it shows one after another. */
        private const val CONTROLLER = "smartdiff.outline.controller"

        /** The outline controller attached to a diff editor, for its Expand Declaration action (outline/14 R2). */
        val EDITOR_KEY = Key.create<OutlineController>("smartdiff.outline.controller.editor")

        /** The outline attached to [viewer], or null if it has none. */
        fun of(viewer: FrameDiffTool.DiffViewer?): OutlineController? =
            viewer?.component?.getClientProperty(CONTROLLER) as? OutlineController
    }
}

/** How many times "Analyze This File Anyway" raises each limit (outline/05 R13). */
internal const val ANALYZE_ANYWAY_FACTOR = 10

/** [limits] raised [ANALYZE_ANYWAY_FACTOR] times, without overflowing (outline/05 R13). */
internal fun raised(limits: Limits): Limits = Limits(
    maxChars = (limits.maxChars.toLong() * ANALYZE_ANYWAY_FACTOR).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    maxDeclarations = (limits.maxDeclarations.toLong() * ANALYZE_ANYWAY_FACTOR).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    timeoutMillis = limits.timeoutMillis * ANALYZE_ANYWAY_FACTOR,
)
