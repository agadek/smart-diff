package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.fragments.LineFragmentImpl
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffChangeUi
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.diff.util.DiffUtil
import com.intellij.diff.util.Side
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseEventArea
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.IconLoader
import com.intellij.util.ui.JBUI
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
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
     * The kind of every line, whose color each change is drawn in (outline/41 R4 to R8). Read by the comparison on a
     * pooled thread; replaced on the event dispatch thread.
     */
    @Volatile
    var kindLines: KindLines = KindLines.NONE
        private set

    /** The word highlight contrast the kinds are drawn with (outline/41 R10). */
    @Volatile
    var wordHighlightContrast: Int = SmartDiffSettings.DEFAULT_WORD_HIGHLIGHT_CONTRAST
        private set

    /**
     * Fades the changes on [lines], highlights [runs] and draws each change in the color of its kind in [kinds] at
     * [contrast] from now on, comparing the sides again if that changes anything. Every caller that clears the hidden
     * lines clears the runs and the kinds too (declarations/10 R16, outline/41 R24).
     */
    fun hide(
        lines: HiddenLines,
        runs: ChangedRuns = ChangedRuns.NONE,
        kinds: KindLines = KindLines.NONE,
        contrast: Int = wordHighlightContrast,
    ) {
        if (lines == hiddenLines && runs == changedRuns && kinds == kindLines && contrast == wordHighlightContrast) return
        hiddenLines = lines
        changedRuns = runs
        kindLines = kinds
        wordHighlightContrast = contrast
        rediff()
    }

    /**
     * Forgets the hidden lines and the changed runs without comparing again, for an edit that makes them stale; the
     * edit's own rediff shows every change with the native word highlights (declarations/10 R16). The kinds stay, with
     * the edited lines unknown and the lines after them moved with [edit], so the changes away from it keep their colors
     * (outline/41 R24); without [edit] they are dropped too.
     */
    fun forgetHidden(edit: LineEdit? = null) {
        hiddenLines = HiddenLines.NONE
        changedRuns = ChangedRuns.NONE
        kindLines = edit?.let { kindLines.edited(it.newSide, it.startLine, it.oldEndLine, it.newEndLine) } ?: KindLines.NONE
    }

    /** Lines `[startLine, oldEndLine)` of one side replaced with `[startLine, newEndLine)`. */
    data class LineEdit(val newSide: Boolean, val startLine: Int, val oldEndLine: Int, val newEndLine: Int)

    /**
     * Redraws the changes in the current colors, for a changed color scheme: highlighters keep the colors they were made
     * with (outline/41 R23).
     */
    fun recolor() {
        if (!kindLines.isEmpty) rediff()
    }

    /** Whether [side]'s editor can be edited, for a [KindDiffChangeUi]'s accept operations (outline/41 R22). */
    internal fun editable(side: Side): Boolean = isEditable(side)

    /** Whether this is a diff of local changes, whose left accept action is "Revert", as in the platform. */
    internal fun forLocalChanges(): Boolean =
        DiffUtil.isUserDataFlagSet(DiffUserDataKeysEx.LAST_REVISION_WITH_LOCAL, context) && !isEditable(Side.LEFT) && isEditable(Side.RIGHT)

    /** Disposed with the viewer; holds the listeners of the calmer divider (outline/44) and the chips of outline/61. */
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

    /**
     * The mostly different changes whose words the reader asked to see (outline/61 R5, R6). Read by the comparison on a
     * pooled thread; changed on the event dispatch thread.
     */
    private val shownWords: MutableSet<MostlyDifferentKey> = ConcurrentHashMap.newKeySet()

    /** The chips of the mostly different changes (outline/61 R4, R5); created in [onInit]. */
    private var mostlyDifferentChips: MostlyDifferentChips? = null

    /** Shows or hides the words of the mostly different change [key] and compares again (outline/61 R5). */
    internal fun toggleWords(key: MostlyDifferentKey) {
        if (!shownWords.remove(key)) shownWords += key
        rediff()
    }

    /** The chips in place, for tests. */
    internal val mostlyDifferentChipsShown get() = mostlyDifferentChips?.shownChips.orEmpty()

    /** The chips, for tests that replace their visible width or read a chip's text. */
    internal val mostlyDifferentChipsForTest get() = mostlyDifferentChips

    /** The changes whose words are shown, for tests (outline/61 R6). */
    internal val shownWordsForTest: Set<MostlyDifferentKey> get() = shownWords

    override fun onInit() {
        super.onInit()
        val editors = listOf(editor1 to Side.LEFT, editor2 to Side.RIGHT)
        mostlyDifferentChips = MostlyDifferentChips(editors, ::toggleWords).also { Disposer.register(arrowsDisposable, it) }
        // outline/46 R9: the count keeps a margin from the window's right edge, as the outline's header does.
        statusPanel.border = JBUI.Borders.empty(0, 2, 0, STATUS_RIGHT_MARGIN)
        for ((editor, side) in editors) {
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
        mostlyDifferentChips = null
        Disposer.dispose(arrowsDisposable)
        changeUis.clear()
        super.onDispose()
    }

    /**
     * A change colored by its kind draws its kind's words and its own apply operations (outline/41 R10, R22); every change
     * shows its arrows only where the pointer or the caret is (outline/44 R2).
     */
    override fun createUi(change: SimpleDiffChange): SimpleDiffChangeUi =
        (if (change is KindDiffChange) KindDiffChangeUi(this, change) else ArrowsChangeUi(this, change)).also { changeUis[change] = it }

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
        val byWord = highlightsByWord()
        val runs = changedRuns.takeIf { byWord } ?: ChangedRuns.NONE
        val kinds = kindLines
        val contrast = wordHighlightContrast
        // outline/61 R9, R10 and outline/62 R4, R7: the texts find mostly different changes whenever the viewer highlights
        // words or characters, and join highlights when it highlights words, outline or not.
        val texts = if (changes != null && byWord) documentTexts() else null
        val joinWords = textSettings.highlightPolicy == HighlightPolicy.BY_WORD
        val mostly = mutableListOf<MostlyDifferentKey>()
        if (changes == null || (lines.isEmpty && runs.isEmpty && kinds.isEmpty && texts == null)) {
            shownWords.clear()
            return afterApply(super.apply(changes, isContentsEqual), emptyList())
        }
        val filtered = changes.map { change ->
            val oldStart = change.getStartLine(Side.LEFT)
            val oldEnd = change.getEndLine(Side.LEFT)
            val newStart = change.getStartLine(Side.RIGHT)
            val newEnd = change.getEndLine(Side.RIGHT)
            val hidden = lines.covers(oldStart, oldEnd, newStart, newEnd)
            // declarations/10 R11 to R14: the same lines and offsets, so index, next and previous change, the gutter
            // actions and fading are as before; only the word highlights come from the runs. A fragment the runs cannot
            // map, for example after the document changed, keeps the native one.
            var fragment = runs.fragment(change.fragment) ?: change.fragment
            val skipped = change.isSkipped || hidden
            // outline/61 R1 to R3, R8: a mostly different change that is not faded shows no words unless asked to.
            if (!skipped && texts != null && MostlyDifferent.test(fragment, texts.first, texts.second)) {
                val key = MostlyDifferentKey(oldStart, oldEnd, newStart, newEnd)
                mostly += key
                if (key !in shownWords) fragment = LineFragmentImpl(fragment, null)
            }
            // outline/62 R1 to R5, R7: after the test above, the words left are joined over small gaps, by words only.
            if (texts != null && joinWords) fragment = JoinedWords.join(fragment, texts.first, texts.second)
            // outline/41 R9, R20, R22: a change of a kind keeps its lines, index and actions and is drawn in the kind's
            // colors, unless it is faded.
            val kind = if (skipped) null else kinds.kindOf(oldStart, oldEnd, newStart, newEnd)
            when {
                kind != null -> KindDiffChange(
                    change.index, withoutWords(fragment), change.isExcluded, skipped, kind, contrast, fragment.innerFragments,
                )
                fragment === change.fragment && skipped == change.isSkipped -> change
                else -> SimpleDiffChange(change.index, fragment, change.isExcluded, skipped)
            }
        }
        // R6: a change that is gone forgets its shown words, so one that comes back at the same lines shows none.
        shownWords.retainAll(mostly.toSet())
        return afterApply(super.apply(filtered, isContentsEqual), mostly)
    }

    /** Both documents' text now, for the measure of outline/61 R1. */
    private fun documentTexts(): Pair<CharSequence, CharSequence> = ReadAction.compute<Pair<CharSequence, CharSequence>, RuntimeException> {
        editor1.document.immutableCharSequence to editor2.document.immutableCharSequence
    }

    /**
     * [applied], then the arrows found again on the new changes (outline/44 R2) and the chips of the [mostly] different
     * changes among them placed (outline/61 R4).
     */
    private fun afterApply(applied: Runnable, mostly: List<MostlyDifferentKey>): Runnable = Runnable {
        applied.run()
        findArrowChangesAgain()
        mostlyDifferentChips?.show(mostly) { it in shownWords }
    }

    /** [fragment] with an empty, non-null list of inner fragments, so the platform draws no words of its own (R10). */
    private fun withoutWords(fragment: LineFragment): LineFragment =
        if (fragment.innerFragments == null) fragment else LineFragmentImpl(fragment, emptyList())

    /**
     * The side titles, after a "Before" and an "After" tag while the setting is on and the left side is the earlier
     * version (outline/47 R2, R6).
     */
    override fun createTitles(): List<JComponent?> =
        SideTitles.tag(super.createTitles(), SideTitles.leftIsEarlier(myRequest.change(), project))

    /**
     * The toolbar's count: while the outline has changes and the setting is on, the outline's changes and reviewed
     * ones; otherwise the native `N differences` (outline/46 R2, R4).
     */
    override fun getStatusTextMessage(): String? {
        val count = OutlineController.of(this)?.toolbarCount()
        statusPanel.toolTipText = count?.let {
            ToolbarCount.tooltip(KeymapUtil.getFirstKeyboardShortcutText("SmartDiff.NextChange"), KeymapUtil.getFirstKeyboardShortcutText("SmartDiff.PreviousChange")) +
                it.changeSetTooltip?.let { extra -> " $extra" }.orEmpty()
        }
        return count?.text ?: super.getStatusTextMessage()
    }

    /** Updates the toolbar's count after the outline or its reviewed marks changed (outline/46 R3). */
    internal fun outlineChanged() = statusPanel.update()

    /** The toolbar's count as it reads now, for tests. */
    internal fun statusText(): String? = getStatusTextMessage()

    /** The tooltip of the toolbar's count, for tests. */
    internal fun statusTooltip(): String? = statusPanel.toolTipText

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
internal open class ArrowsChangeUi(private val owner: FilteringDiffViewer, change: SimpleDiffChange) : SimpleDiffChangeUi(owner, change) {

    private var installed = false

    override fun doInstallActionHighlighters() {
        installed = true
        if (owner.showsArrows(myChange)) installArrows()
    }

    /** Adds the change's apply and revert arrows: the platform's own, unless a subclass draws its own (outline/41 R22). */
    protected open fun installArrows() {
        super.doInstallActionHighlighters()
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
            installArrows()
        } else if (!show && myOperations.isNotEmpty()) {
            myOperations.forEach { it.dispose() }
            myOperations.clear()
        }
    }

    /** How many gutter operations the change has now, for tests. */
    internal val arrowCount: Int get() = myOperations.size
}

/** The toolbar count's margin from the window's right edge, in unscaled pixels (outline/46 R9). */
private const val STATUS_RIGHT_MARGIN = 10
