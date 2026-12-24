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
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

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

    override fun createUi(change: SimpleDiffChange): SimpleDiffChangeUi =
        if (change is KindDiffChange) KindDiffChangeUi(this, change) else super.createUi(change)

    /** Whether [side]'s editor can be edited, for a [KindDiffChangeUi]'s accept operations (outline/41 R22). */
    internal fun editable(side: Side): Boolean = isEditable(side)

    /** Whether this is a diff of local changes, whose left accept action is "Revert", as in the platform. */
    internal fun forLocalChanges(): Boolean =
        DiffUtil.isUserDataFlagSet(DiffUserDataKeysEx.LAST_REVISION_WITH_LOCAL, context) && !isEditable(Side.LEFT) && isEditable(Side.RIGHT)

    override fun apply(changes: List<SimpleDiffChange>?, isContentsEqual: Boolean): Runnable {
        val lines = hiddenLines
        val runs = changedRuns.takeIf { highlightsByWord() } ?: ChangedRuns.NONE
        val kinds = kindLines
        val contrast = wordHighlightContrast
        if (changes == null || (lines.isEmpty && runs.isEmpty && kinds.isEmpty)) return super.apply(changes, isContentsEqual)
        val filtered = changes.map { change ->
            val oldStart = change.getStartLine(Side.LEFT)
            val oldEnd = change.getEndLine(Side.LEFT)
            val newStart = change.getStartLine(Side.RIGHT)
            val newEnd = change.getEndLine(Side.RIGHT)
            val hidden = lines.covers(oldStart, oldEnd, newStart, newEnd)
            // declarations/10 R11 to R14: the same lines and offsets, so index, next and previous change, the gutter
            // actions and fading are as before; only the word highlights come from the runs. A fragment the runs cannot
            // map, for example after the document changed, keeps the native one.
            val fragment = runs.fragment(change.fragment) ?: change.fragment
            val skipped = change.isSkipped || hidden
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
        return super.apply(filtered, isContentsEqual)
    }

    /** [fragment] with an empty, non-null list of inner fragments, so the platform draws no words of its own (R10). */
    private fun withoutWords(fragment: LineFragment): LineFragment =
        if (fragment.innerFragments == null) fragment else LineFragmentImpl(fragment, emptyList())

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
