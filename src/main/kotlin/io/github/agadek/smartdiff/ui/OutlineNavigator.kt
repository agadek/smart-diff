package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.SyncScrollSupport
import com.intellij.diff.util.DiffUtil
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.LogicalPosition
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.wm.IdeFocusManager
import com.intellij.ui.ColorUtil
import com.intellij.ui.scale.JBUIScale
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.BasicStroke
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import kotlin.math.roundToInt

/**
 * Shows a selected outline item in the diff editors (technical specification §10): each side's editor scrolls to the
 * item's range on that side and frames its lines, plus the item's detail spans.
 *
 * The frame is drawn over the diff's own colors rather than replacing them, so the change stays readable inside it,
 * and it is marked on the editor's scrollbar. A container shown only for its changed children is scrolled to but not
 * framed, since it has no change of its own (outline/01 R30).
 */
internal class OutlineNavigator(
    private val controller: OutlineController,
    private val oldEditor: Editor?,
    private val newEditor: Editor?,
    private val scrollSupport: () -> SyncScrollSupport.Support?,
    private val syncScrollEnabled: () -> Boolean,
    /** Told which row the frame is on, or null when it is on none, so its code label can name its kind (outline/58 R1, R2). */
    private val onFramed: (OutlineItem?) -> Unit = {},
) {

    private val highlighters = mutableListOf<RangeHighlighter>()
    private val frames = mutableListOf<RangeHighlighter>()
    private var frameSync: FrameScrollSync? = null

    /**
     * Highlights [item] on both sides and, when [scroll], scrolls each side to it. When both ranges are present while
     * Synchronize scrolling is on and [scroll] is true, the platform's sync stays paused and [frameSync] keeps the
     * frames aligned until one leaves view or the selection is released; otherwise the row is only framed.
     */
    fun select(item: OutlineItem?, scroll: Boolean = true) {
        clearHighlights()
        // outline/01 R30: a container shown only for its children is not framed, so it gets no code label either.
        onFramed(item?.takeUnless { it.isContainerOnly })
        if (item == null || item.isGroup) return
        val oldRanges = listOfNotNull(item.oldRange) + item.frames.mapNotNull { it.old }
        val newRanges = listOfNotNull(item.newRange) + item.frames.mapNotNull { it.new }
        val framed = !item.isContainerOnly
        val follows = scroll && framed && oldRanges.size == 1 && newRanges.size == 1 && oldEditor != null && newEditor != null &&
            followsSynchronizedScrolling()
        // declarations/10 R17: a row built from a node also highlights its changed runs, while the setting is on.
        val runs = item.node?.highlightedRuns.orEmpty().takeIf { SmartDiffSettings.getInstance().highlightChangedTokens }.orEmpty()
        val highlighted = item.details + runs
        val showEditors = {
            withSyncDisabled {
                oldEditor?.let { show(it, oldRanges, highlighted.mapNotNull { it.old }.distinct(), scroll, framed) }
                newEditor?.let { show(it, newRanges, highlighted.mapNotNull { it.new }.distinct(), scroll, framed) }
            }
        }
        if (scroll) controller.withSuppressedCaretFollow(showEditors) else showEditors()
        if (follows && frames.size == 2) {
            frameSync = FrameScrollSync(
                listOf(oldEditor!!, newEditor!!),
                frames.toList(),
                scrollSupport()?.asScrollPause(),
            ).also { it.start() }
        }
    }

    /**
     * Scrolls the other editor so the other end of the moved [item] sits where the caret's end sits in its editor, and
     * keeps the pair aligned as a selected row does while Synchronize scrolling is on (outline/42 R2, R3). [item] must be
     * the selected row, framed on both sides; the caret's editor does not scroll.
     */
    fun follow(item: OutlineItem, fromOld: Boolean) {
        val oldRange = item.oldRange ?: return
        val newRange = item.newRange ?: return
        if (oldEditor == null || newEditor == null || frames.size != 2) return
        val (master, slave) = if (fromOld) oldEditor to newEditor else newEditor to oldEditor
        val (masterRange, slaveRange) = if (fromOld) oldRange to newRange else newRange to oldRange
        val top = FrameScrollMapping(scrollFrame(master, masterRange), scrollFrame(slave, slaveRange))
            .map(master.scrollingModel.visibleArea.y.toDouble())
            .roundToInt()
            .coerceAtLeast(0)
        withSyncDisabled {
            slave.scrollingModel.disableAnimation()
            try {
                slave.scrollingModel.scrollVertically(top)
            } finally {
                slave.scrollingModel.enableAnimation()
            }
        }
        followedTop = top
        if (followsSynchronizedScrolling()) {
            frameSync = FrameScrollSync(listOf(oldEditor, newEditor), frames.toList(), scrollSupport()?.asScrollPause())
                .also { it.start() }
        }
    }

    /** The top the last [follow] scrolled the other editor to, for tests; cleared with the selection. */
    internal var followedTop: Int? = null
        private set

    /** Stops keeping the pair aligned, for a document change; the highlighters stay until the next result. */
    fun releaseScrollSync() {
        frameSync?.stop()
        frameSync = null
    }

    /**
     * Moves the caret into the new side's editor, or the old side's when the item is only there (Enter or double-click).
     * Does nothing when that side has no editor; it never moves the caret using a range from the other document.
     */
    fun navigate(item: OutlineItem) {
        val (editor, range) = when {
            item.newRange != null && newEditor != null -> newEditor to item.newRange
            item.oldRange != null && oldEditor != null -> oldEditor to item.oldRange
            else -> return
        }
        editor.caretModel.moveToOffset(clamp(editor, range.start))
        editor.scrollingModel.scrollToCaret(ScrollType.MAKE_VISIBLE)
        IdeFocusManager.getGlobalInstance().requestFocus(editor.contentComponent, true)
    }

    /** The highlighters of the selected item, for tests. */
    val shown: List<RangeHighlighter> get() = highlighters.toList()

    fun clear() {
        clearHighlights()
        onFramed(null)
    }

    private fun clearHighlights() {
        releaseScrollSync()
        followedTop = null
        highlighters.forEach { it.dispose() }
        highlighters.clear()
        frames.clear()
    }

    /** Runs [action] with synchronized scrolling paused, for this selection's own scrolls and for expanding (outline/14). */
    internal fun withSyncDisabled(action: () -> Unit) {
        val support = scrollSupport()
        support?.enterDisableScrollSection()
        try {
            action()
        } finally {
            support?.exitDisableScrollSection()
        }
    }

    /** Whether the platform is currently synchronizing this viewer's scrolling for the user. */
    private fun followsSynchronizedScrolling(): Boolean = syncScrollEnabled()

    private fun show(editor: Editor, ranges: List<TextRange>, details: List<TextRange>, scroll: Boolean, framed: Boolean) {
        ranges.forEachIndexed { index, range ->
            if (framed) frame(editor, range)
            if (scroll && index == 0) {
                // Without animation, so the scroll is done before synchronized scrolling resumes.
                DiffUtil.scrollEditor(editor, editor.document.getLineNumber(clamp(editor, range.start)), false)
            }
        }
        val text = editor.document.immutableCharSequence
        // declarations/10 R34: a detail across lines is drawn line by line, without indentation or line ends.
        details.filter { showsAsDetail(it, text) }
            .flatMap { LinePieces.of(it.start, it.end, text) }
            .forEach { add(editor, it, DETAIL, HighlighterTargetArea.EXACT_RANGE) }
    }

    private fun frame(editor: Editor, range: TextRange) {
        val highlighter = add(editor, range, null, HighlighterTargetArea.LINES_IN_RANGE)
        highlighter.customRenderer = Frame
        highlighter.setErrorStripeMarkColor(MarkerColors.frame(editor.colorsScheme))
        highlighter.isThinErrorStripeMark = false
        frames += highlighter
    }

    private fun add(editor: Editor, range: TextRange, key: TextAttributesKey?, area: HighlighterTargetArea): RangeHighlighter {
        // The documents may have changed since the comparison; its next result replaces these ranges.
        val start = clamp(editor, range.start)
        val end = clamp(editor, range.end).coerceAtLeast(start)
        return editor.markupModel.addRangeHighlighter(key, start, end, HighlighterLayer.SELECTION - 1, area).also { highlighters += it }
    }

    /** A rounded frame with a light fill around the lines of the selected item, across the editor's visible width. */
    private object Frame : CustomHighlighterRenderer {
        override fun paint(editor: Editor, highlighter: RangeHighlighter, g: Graphics) {
            if (!highlighter.isValid) return
            val document = editor.document
            val first = document.getLineNumber(highlighter.startOffset)
            val last = document.getLineNumber(maxOf(highlighter.startOffset, highlighter.endOffset - 1))
            val top = editor.logicalPositionToXY(LogicalPosition(first, 0)).y
            val bottom = editor.logicalPositionToXY(LogicalPosition(last, 0)).y + editor.lineHeight
            val area = editor.scrollingModel.visibleArea
            val inset = JBUIScale.scale(2)
            val arc = JBUIScale.scale(8)
            val x = area.x + inset
            val width = area.width - 2 * inset - 1
            val g2 = g.create() as Graphics2D
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val color = MarkerColors.frame(editor.colorsScheme)
                g2.color = ColorUtil.withAlpha(color, 0.12)
                g2.fillRoundRect(x, top, width, bottom - top - 1, arc, arc)
                g2.color = color
                g2.stroke = BasicStroke(JBUIScale.scale(2f))
                g2.drawRoundRect(x, top, width, bottom - top - 1, arc, arc)
            } finally {
                g2.dispose()
            }
        }
    }

    private fun clamp(editor: Editor, offset: Int) = offset.coerceIn(0, editor.document.textLength)

    internal companion object {
        private val DETAIL: TextAttributesKey = EditorColors.SEARCH_RESULT_ATTRIBUTES

        /**
         * Whether a detail or highlighted run's side is drawn: one that holds only whitespace across a line break has nothing
         * to read and would paint a band over blank lines and the diff's own colors (declarations/10 R33).
         */
        internal fun showsAsDetail(range: TextRange, text: CharSequence): Boolean {
            val start = range.start.coerceIn(0, text.length)
            val end = range.end.coerceIn(start, text.length)
            var lineBreak = false
            for (i in start until end) {
                val c = text[i]
                if (!c.isWhitespace()) return true
                if (c == '\n') lineBreak = true
            }
            return !lineBreak
        }
    }
}
