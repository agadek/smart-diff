package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffChangeUi
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.diff.util.Side
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseEventArea
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.IconLoader
import java.util.IdentityHashMap
import javax.swing.Icon
import javax.swing.JComponent

/**
 * The "Side-by-side viewer (SMART Diff)" in the diff's viewer list (technical specification §10): IntelliJ's own
 * side-by-side viewer, except that a change lying entirely on lines of changes the outline filter hides is shown as
 * excluded, like a change the IDE ignores, and next/previous change skips it. It is offered beside the native viewer
 * rather than in its place; the IDE remembers the viewer chosen for each kind of diff. It has its own icon, the
 * side-by-side mark with a filter funnel (outline/04 R10).
 */
class FilteringDiffTool : FrameDiffTool {

    override fun getName(): String = NAME

    /**
     * The viewer switcher's icon (outline/04 R10). The platform's public `FrameDiffTool.getIcon()` exists from 2026.2;
     * this plugin compiles against 2025.1, so the method is declared as a property without `override`. On a platform
     * that has it, the property's getter overrides the interface default at runtime and the switcher uses this icon.
     */
    val icon: Icon
        get() = IconLoader.getIcon(ICON_PATH, FilteringDiffTool::class.java)

    override fun canShow(context: DiffContext, request: DiffRequest): Boolean = SimpleDiffViewer.canShowRequest(context, request)

    override fun createComponent(context: DiffContext, request: DiffRequest): FrameDiffTool.DiffViewer = FilteringDiffViewer(context, request)

    companion object {
        const val NAME = "Side-by-side viewer (SMART Diff)"
        internal const val ICON_PATH = "/icons/smartDiffViewer.svg"
    }
}

class FilteringDiffViewer(context: DiffContext, request: DiffRequest) : SimpleDiffViewer(context, request) {

    /** Read by the comparison on a pooled thread; replaced on the event dispatch thread. */
    @Volatile
    var hiddenLines: HiddenLines = HiddenLines.NONE
        private set

    /**
     * The changed runs the viewer highlights in place of the native word highlights (declarations/10 R11). Read by the
     * comparison on a pooled thread; replaced on the event dispatch thread.
     */
    @Volatile
    var changedRuns: ChangedRuns = ChangedRuns.NONE
        private set

    /**
     * The lines whose changes are drawn in grey (outline/36 R2). Read by the comparison on a pooled thread; replaced on
     * the event dispatch thread.
     */
    @Volatile
    var quietLines: QuietLines = QuietLines.NONE
        private set

    /**
     * Fades the changes on [lines], highlights [runs] and draws the changes on [quiet] in grey from now on, comparing
     * the sides again if that changes anything. Every caller that clears the hidden lines clears the runs and the quiet
     * lines too (declarations/10 R16, outline/36 R8).
     */
    fun hide(lines: HiddenLines, runs: ChangedRuns = ChangedRuns.NONE, quiet: QuietLines = QuietLines.NONE) {
        if (lines == hiddenLines && runs == changedRuns && quiet == quietLines) return
        hiddenLines = lines
        changedRuns = runs
        quietLines = quiet
        rediff()
    }

    /**
     * Forgets the hidden lines and the changed runs without comparing again, for an edit that makes them stale; the
     * edit's own rediff shows every change with the native word highlights (declarations/10 R16).
     */
    fun forgetHidden() {
        hiddenLines = HiddenLines.NONE
        changedRuns = ChangedRuns.NONE
        quietLines = QuietLines.NONE
    }

    /** Disposed with the viewer; holds the listeners of the calmer divider (outline/44). */
    private val arrowsDisposable = Disposer.newDisposable("SMART Diff apply arrows")

    /** The UI of each change shown, to show or hide its apply arrows (outline/44 R2). */
    private val changeUis = IdentityHashMap<SimpleDiffChange, ArrowsChangeUi>()

    /** The change under the pointer, kept until the pointer is on another line of an editor (outline/44 R2, R3). */
    internal var pointedChange: SimpleDiffChange? = null
        private set

    /** The change with the caret of the editor the caret last moved in (outline/44 R2). */
    internal var caretChange: SimpleDiffChange? = null
        private set

    /** The side and line last pointed at, to find [pointedChange] again after the changes are replaced (outline/44 R2). */
    private var pointedLine: Pair<Side, Int>? = null

    /** The side the caret last moved in; null until it moves, when the current side counts (outline/44 R2). */
    private var caretSide: Side? = null

    override fun onInit() {
        super.onInit()
        for ((editor, side) in listOf(editor1 to Side.LEFT, editor2 to Side.RIGHT)) {
            editor.addEditorMouseMotionListener(object : EditorMouseMotionListener {
                override fun mouseMoved(e: EditorMouseEvent) = pointerMoved(editor, side, e)
            }, arrowsDisposable)
            editor.caretModel.addCaretListener(object : CaretListener {
                override fun caretPositionChanged(event: CaretEvent) = caretMoved(side, event.newPosition.line)
            }, arrowsDisposable)
        }
        ApplicationManager.getApplication().messageBus.connect(arrowsDisposable)
            .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { refreshArrows() })
    }

    override fun onDispose() {
        Disposer.dispose(arrowsDisposable)
        changeUis.clear()
        super.onDispose()
    }

    override fun createUi(change: SimpleDiffChange): SimpleDiffChangeUi = ArrowsChangeUi(this, change).also { changeUis[change] = it }

    /** Whether [change] shows its apply arrows now (outline/44 R2, R5). */
    internal fun showsArrows(change: SimpleDiffChange): Boolean =
        !SmartDiffSettings.getInstance().arrowsWherePointing || change === pointedChange || change === caretChange

    /** The UI of [change], for tests. */
    internal fun arrowsUi(change: SimpleDiffChange): ArrowsChangeUi? = changeUis[change]

    internal fun forget(change: SimpleDiffChange, ui: ArrowsChangeUi) {
        if (changeUis[change] === ui) changeUis.remove(change)
        if (pointedChange === change) pointedChange = null
        if (caretChange === change) caretChange = null
    }

    private fun pointerMoved(editor: Editor, side: Side, e: EditorMouseEvent) {
        val area = e.area
        if (area != EditorMouseEventArea.EDITING_AREA && area != EditorMouseEventArea.LINE_MARKERS_AREA &&
            area != EditorMouseEventArea.LINE_NUMBERS_AREA && area != EditorMouseEventArea.ANNOTATIONS_AREA
        ) return
        val line = editor.xyToLogicalPosition(e.mouseEvent.point).line
        if (pointedChange?.let { holds(it, side, line) } == true) return
        pointAt(side, line)
    }

    /**
     * The pointer is on [line] of [side]: that line's change shows its arrows; on a line with no change the last pointed
     * change keeps them, so the pointer can travel to the arrows (outline/44 R2, R3).
     */
    internal fun pointAt(side: Side, line: Int) {
        val change = changeAt(side, line) ?: return
        pointedLine = side to line
        if (change === pointedChange) return
        val previous = pointedChange
        pointedChange = change
        previous?.let { changeUis[it]?.refresh() }
        changeUis[change]?.refresh()
    }

    /** The caret is on [line] of [side] (outline/44 R2). */
    internal fun caretMoved(side: Side, line: Int) {
        caretSide = side
        val change = changeAt(side, line)
        if (change === caretChange) return
        val previous = caretChange
        caretChange = change
        previous?.let { changeUis[it]?.refresh() }
        change?.let { changeUis[it]?.refresh() }
    }

    /** The change whose lines on [side] hold [line]; an insertion holds the line it sits before (outline/44 R2). */
    private fun changeAt(side: Side, line: Int): SimpleDiffChange? = diffChanges.firstOrNull { holds(it, side, line) }

    private fun holds(change: SimpleDiffChange, side: Side, line: Int): Boolean {
        val start = change.getStartLine(side)
        val end = change.getEndLine(side)
        return if (start == end) line == start else line in start until end
    }

    /**
     * Finds the pointed and the caret's change again among new changes, which replaced the old ones and so cleared
     * them, and shows their arrows: after a recompare, and at open when the caret already sits in a change (outline/44 R2).
     */
    private fun findArrowChangesAgain() {
        val previous = listOfNotNull(pointedChange, caretChange)
        pointedChange = pointedLine?.let { (side, line) -> changeAt(side, line) }
        val side = caretSide ?: currentSide
        caretChange = changeAt(side, getEditor(side).caretModel.logicalPosition.line)
        (previous + listOfNotNull(pointedChange, caretChange)).distinct().forEach { changeUis[it]?.refresh() }
    }

    /** Shows or hides every change's arrows after the setting changed (outline/44 R4). */
    private fun refreshArrows() {
        changeUis.values.toList().forEach { it.refresh() }
    }

    override fun apply(changes: List<SimpleDiffChange>?, isContentsEqual: Boolean): Runnable {
        val lines = hiddenLines
        val runs = changedRuns.takeIf { highlightsByWord() } ?: ChangedRuns.NONE
        val quiet = quietLines
        if (changes == null || (lines.isEmpty && runs.isEmpty && quiet.isEmpty)) return afterApply(super.apply(changes, isContentsEqual))
        val filtered = changes.map { change ->
            val hidden = lines.covers(
                change.getStartLine(Side.LEFT), change.getEndLine(Side.LEFT),
                change.getStartLine(Side.RIGHT), change.getEndLine(Side.RIGHT),
            )
            // declarations/10 R11 to R14: the same lines and offsets, so index, next and previous change, the gutter
            // actions and fading are as before; only the word highlights come from the runs. A fragment the runs cannot
            // map, for example after the document changed, keeps the native one.
            val fragment = runs.fragment(change.fragment) ?: change.fragment
            val skipped = change.isSkipped || hidden
            // outline/36 R3 to R6: a quiet change keeps its lines, index and actions and is drawn grey, unless it is faded.
            val grey = !skipped && quiet.covers(
                change.getStartLine(Side.LEFT), change.getEndLine(Side.LEFT),
                change.getStartLine(Side.RIGHT), change.getEndLine(Side.RIGHT),
            )
            when {
                grey -> QuietDiffChange(change.index, fragment, change.isExcluded, skipped)
                fragment === change.fragment && skipped == change.isSkipped -> change
                else -> SimpleDiffChange(change.index, fragment, change.isExcluded, skipped)
            }
        }
        return afterApply(super.apply(filtered, isContentsEqual))
    }

    /** [applied], then the arrows found again on the new changes (outline/44 R2). */
    private fun afterApply(applied: Runnable): Runnable = Runnable {
        applied.run()
        findArrowChangesAgain()
    }

    /** The side titles, after a "Before" and an "After" tag while the setting is on (outline/47 R2). */
    override fun createTitles(): List<JComponent?> = SideTitles.tag(super.createTitles())

    /**
     * The toolbar's count: while the outline lists changes and the setting is on, the outline's changes and reviewed
     * ones, with the line blocks in grey after them; otherwise the native `N differences` (outline/46 R2, R4).
     */
    override fun getStatusTextMessage(): String? {
        val count = OutlineController.of(this)?.toolbarCount() ?: return super.getStatusTextMessage()
        return count.label(diffChanges.count { !it.isSkipped })
    }

    /** Updates the toolbar's count after the outline or its reviewed marks changed (outline/46 R3). */
    internal fun outlineChanged() = statusPanel.update()

    /** The toolbar's count as it reads now, for tests. */
    internal fun statusText(): String? = getStatusTextMessage()

    /**
     * Whether the viewer highlights words or characters; any other policy is left as the native viewer shows it
     * (declarations/10 R15). Splitting by words splits a change by its inner fragments, so replacing them would leave
     * the split and the highlights out of step.
     */
    private fun highlightsByWord(): Boolean {
        val policy = textSettings.highlightPolicy
        return policy == HighlightPolicy.BY_WORD || policy == HighlightPolicy.BY_CHAR
    }
}

/**
 * A change's highlights with its apply and revert arrows only while [FilteringDiffViewer.showsArrows] holds for it
 * (outline/44 R2). The arrows are the platform's own gutter operations, installed and disposed as a whole.
 */
internal class ArrowsChangeUi(private val owner: FilteringDiffViewer, change: SimpleDiffChange) : SimpleDiffChangeUi(owner, change) {

    private var installed = false

    override fun doInstallActionHighlighters() {
        installed = true
        if (owner.showsArrows(myChange)) super.doInstallActionHighlighters()
    }

    override fun destroyHighlighter() {
        super.destroyHighlighter()
        installed = false
        owner.forget(myChange, this)
    }

    override fun invalidate() {
        super.invalidate()
        installed = false
    }

    /** Adds or removes the arrows to match [FilteringDiffViewer.showsArrows], once the change's highlights are in place. */
    fun refresh() {
        if (!installed || !myChange.isValid || myChange.isDestroyed) return
        val show = owner.showsArrows(myChange)
        if (show && myOperations.isEmpty()) {
            super.doInstallActionHighlighters()
        } else if (!show && myOperations.isNotEmpty()) {
            myOperations.forEach { it.dispose() }
            myOperations.clear()
        }
    }

    /** How many gutter operations the change has now, for tests. */
    internal val arrowCount: Int get() = myOperations.size
}
