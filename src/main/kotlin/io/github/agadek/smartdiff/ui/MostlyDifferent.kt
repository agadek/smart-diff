package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.util.Side
import com.intellij.openapi.Disposable
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.InlayProperties
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import java.awt.Point

/**
 * Whether a change of the SMART Diff viewer is mostly different: its code differs almost everywhere, so its word
 * highlights carry no information (outline/61 R1).
 */
internal object MostlyDifferent {

    /** The fewest lines that are not blank, on the larger side (R1). */
    const val MIN_LINES = 3

    /** The least share of the characters that are not whitespace inside word highlights, on each side (R1). */
    const val MIN_SHARE = 0.6

    /**
     * Whether [fragment], over [oldText] and [newText], is mostly different: it has inner fragments, lines on both
     * sides, [MIN_LINES] lines that are not blank on one side, and on each side at least [MIN_SHARE] of its characters
     * that are not whitespace inside an inner fragment. A fragment that does not fit the texts is not.
     */
    fun test(fragment: LineFragment, oldText: CharSequence, newText: CharSequence): Boolean {
        val inner = fragment.innerFragments ?: return false
        val oldLines = fragment.endLine1 - fragment.startLine1
        val newLines = fragment.endLine2 - fragment.startLine2
        // Most changes have one or two lines: they are decided without reading the text.
        if (oldLines <= 0 || newLines <= 0 || maxOf(oldLines, newLines) < MIN_LINES) return false
        if (fragment.endOffset1 > oldText.length || fragment.endOffset2 > newText.length) return false
        if (maxOf(Side.LEFT.codeLines(fragment, oldText), Side.RIGHT.codeLines(fragment, newText)) < MIN_LINES) return false
        return Side.LEFT.share(fragment, oldText, inner) >= MIN_SHARE && Side.RIGHT.share(fragment, newText, inner) >= MIN_SHARE
    }

    /** The lines of [fragment] on this side that hold a character that is not whitespace. */
    private fun Side.codeLines(fragment: LineFragment, text: CharSequence): Int =
        text.subSequence(getStartOffset(fragment), getEndOffset(fragment)).lines().count { it.isNotBlank() }

    /**
     * The share of [fragment]'s characters on this side that are not whitespace and lie inside [inner], whose ranges are
     * relative to the fragment's start and do not overlap; 0 for a side without such characters.
     */
    private fun Side.share(fragment: LineFragment, text: CharSequence, inner: List<DiffFragment>): Double {
        val start = getStartOffset(fragment)
        val end = getEndOffset(fragment)
        fun code(from: Int, to: Int) = (from until to).count { !text[it].isWhitespace() }
        val total = code(start, end)
        if (total == 0) return 0.0
        val changed = inner.sumOf { code(start + getStartOffset(it), minOf(start + getEndOffset(it), end)) }
        return changed.toDouble() / total
    }
}

/**
 * A mostly different change shown: its lines on both sides, which also key whether its words are shown (outline/61 R6).
 */
data class MostlyDifferentKey(val oldStart: Int, val oldEnd: Int, val newStart: Int, val newEnd: Int)

/**
 * The chips of the mostly different changes in both editors of a SMART Diff viewer (outline/61 R4, R5, R12, R13), drawn as
 * code labels are. A press on a chip calls [onClick] with its change's key.
 */
internal class MostlyDifferentChips(
    private val editors: List<Pair<Editor, Side>>,
    private val onClick: (MostlyDifferentKey) -> Unit,
) : Disposable {

    /** Each chip in place and its change. */
    private val chips = LinkedHashMap<Inlay<*>, MostlyDifferentKey>()

    /** The width of [Editor]'s visible area, which decides where a chip goes (R12); replaced in tests. */
    internal var visibleWidth: (Editor) -> Int = { it.scrollingModel.visibleArea.width }

    init {
        val listener = object : EditorMouseListener {
            override fun mousePressed(e: EditorMouseEvent) {
                if (click(e.inlay, e.mouseEvent.point)) e.consume()
            }
        }
        editors.forEach { (editor, _) -> editor.addEditorMouseListener(listener, this) }
    }

    /**
     * Toggles the words of the change whose chip [inlay] is, when [point] is on the chip rather than in the gap before
     * it (outline/43 R5); null [point] counts as on the chip. False when it is not one of these chips or the point is in
     * the gap.
     */
    internal fun click(inlay: Inlay<*>?, point: Point? = null): Boolean {
        val key = inlay?.let(chips::get) ?: return false
        if (point != null && !CodeLabels.onChip(inlay, point)) return false
        onClick(key)
        return true
    }

    /** Replaces the chips with one per change of [keys] and side, reading [shown] for each one's text. */
    fun show(keys: List<MostlyDifferentKey>, shown: (MostlyDifferentKey) -> Boolean) {
        remove()
        for ((editor, side) in editors) {
            if (editor.isDisposed) continue
            val document = editor.document
            val text = document.immutableCharSequence
            val width = visibleWidth(editor)
            for (key in keys) {
                val line = if (side == Side.LEFT) key.oldStart else key.newStart
                if (line >= document.lineCount) continue
                val lineStart = document.getLineStartOffset(line)
                val lineEnd = document.getLineEndOffset(line)
                val target = CodeLabelTarget(null, null, text(shown(key)), kind = CodeLabelKind.CHANGED)
                // R12, R13: after the line's text and any code label on it, or above the line when that runs past the
                // visible width, as a code label does (outline/24 R15).
                val lineEndX = CodeLabels.lineEndX(editor, line) { it in chips }
                val inlay = if (CodeLabels.fits(width, lineEndX, CodeLabelRenderer.width(editor, target.text))) {
                    editor.inlayModel.addAfterLineEndElement(lineEnd, InlayProperties().relatesToPrecedingText(true).priority(AFTER_LABELS), CodeLabelRenderer(target.text, target))
                } else {
                    val code = (lineStart until lineEnd).firstOrNull { !text[it].isWhitespace() } ?: lineStart
                    val indent = editor.offsetToXY(code).x - editor.offsetToXY(lineStart).x
                    editor.inlayModel.addBlockElement(lineStart, false, true, AFTER_LABELS, CodeLabelBlockRenderer(target.text, indent, target))
                }
                inlay?.let { chips[it] = key }
            }
        }
    }

    /** The chips in place, for tests. */
    internal val shownChips: List<Inlay<*>> get() = chips.keys.filter { it.isValid }

    /** The text of the chip [inlay] draws, for tests. */
    internal fun textOf(inlay: Inlay<*>): String? = when (val renderer = inlay.renderer) {
        is CodeLabelRenderer -> renderer.text
        is CodeLabelBlockRenderer -> renderer.text
        else -> null
    }

    private fun remove() {
        val removed = chips.keys.toList()
        chips.clear()
        removed.forEach { it.dispose() }
    }

    override fun dispose() = remove()

    companion object {
        const val SHOW = "mostly different · show words"
        const val HIDE = "mostly different · hide words"

        /** The chip's text for a change whose words are [shown] or not (R4, R5). */
        fun text(shown: Boolean): String = if (shown) HIDE else SHOW

        /** Below a code label's default priority, so a chip after a line comes after the line's code label (R13). */
        private const val AFTER_LABELS = -1
    }
}
