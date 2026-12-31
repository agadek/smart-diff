package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.util.Side
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.markup.TextAttributes
import java.awt.Graphics
import java.awt.Rectangle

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
        if (fragment.startLine1 >= fragment.endLine1 || fragment.startLine2 >= fragment.endLine2) return false
        if (fragment.endOffset1 > oldText.length || fragment.endOffset2 > newText.length) return false
        val old = Side.LEFT.measure(fragment, oldText, inner)
        val new = Side.RIGHT.measure(fragment, newText, inner)
        if (maxOf(old.lines, new.lines) < MIN_LINES) return false
        return old.share >= MIN_SHARE && new.share >= MIN_SHARE
    }

    private class Measure(val lines: Int, val share: Double)

    private fun Side.measure(fragment: LineFragment, text: CharSequence, inner: List<DiffFragment>): Measure {
        val start = getStartOffset(fragment)
        val end = getEndOffset(fragment)
        val covered = BooleanArray(end - start)
        for (part in inner) {
            for (i in getStartOffset(part) until minOf(getEndOffset(part), covered.size)) covered[i] = true
        }
        var lines = 0
        var lineHasCode = false
        var total = 0
        var changed = 0
        for (i in start until end) {
            val c = text[i]
            if (c == '\n') {
                if (lineHasCode) lines++
                lineHasCode = false
            } else if (!c.isWhitespace()) {
                lineHasCode = true
                total++
                if (covered[i - start]) changed++
            }
        }
        if (lineHasCode) lines++
        return Measure(lines, if (total == 0) 0.0 else changed.toDouble() / total)
    }
}

/**
 * A mostly different change shown: its lines on both sides, which also key whether its words are shown (outline/61 R6).
 */
data class MostlyDifferentKey(val oldStart: Int, val oldEnd: Int, val newStart: Int, val newEnd: Int)

/** Draws a mostly different change's chip after its first line (outline/61 R4, R5). */
internal class MostlyDifferentRenderer(val key: MostlyDifferentKey, val wordsShown: Boolean) : EditorCustomElementRenderer {

    val text: String get() = text(wordsShown)

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = CodeLabelRenderer.width(inlay.editor, text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        CodeLabelRenderer.draw(inlay.editor, g, text, targetRegion.x + CodeLabelRenderer.gap(inlay.editor), targetRegion.y, CodeLabelKind.CHANGED)

    companion object {
        /** The chip's text for a change whose words are [shown] or not. */
        fun text(shown: Boolean): String = if (shown) HIDE else SHOW

        const val SHOW = "mostly different · show words"
        const val HIDE = "mostly different · hide words"
    }
}

/**
 * Draws a mostly different change's chip on a line of its own above its first line, [indent] pixels in, when it does
 * not fit after that line (outline/61 R12).
 */
internal class MostlyDifferentBlockRenderer(val key: MostlyDifferentKey, val wordsShown: Boolean, val indent: Int) : EditorCustomElementRenderer {

    val text: String get() = MostlyDifferentRenderer.text(wordsShown)

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = indent + CodeLabelRenderer.chipWidth(inlay.editor, text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        CodeLabelRenderer.draw(inlay.editor, g, text, targetRegion.x + indent, targetRegion.y, CodeLabelKind.CHANGED)
}

/**
 * The chips of the mostly different changes in both editors of a SMART Diff viewer (outline/61 R4, R5). A press on a
 * chip calls [onClick] with its change's key.
 */
internal class MostlyDifferentChips(
    private val editors: List<Pair<Editor, Side>>,
    private val onClick: (MostlyDifferentKey) -> Unit,
) {
    private val inlays = mutableListOf<Inlay<*>>()

    /** The width of [Editor]'s visible area, which decides where a chip goes (R12); replaced in tests. */
    internal var visibleWidth: (Editor) -> Int = { it.scrollingModel.visibleArea.width }

    private val clickListener = object : EditorMouseListener {
        override fun mousePressed(e: EditorMouseEvent) {
            if (click(e.inlay)) e.consume()
        }
    }

    init {
        editors.forEach { (editor, _) -> editor.addEditorMouseListener(clickListener) }
    }

    /** Toggles the words of the change whose chip [inlay] is; false when it is not one of these chips. */
    internal fun click(inlay: Inlay<*>?): Boolean {
        if (inlay == null || inlay !in inlays) return false
        val key = when (val renderer = inlay.renderer) {
            is MostlyDifferentRenderer -> renderer.key
            is MostlyDifferentBlockRenderer -> renderer.key
            else -> return false
        }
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
                val words = shown(key)
                // R12: a chip past the visible width goes above the line, as a code label does (outline/24 R15).
                val inlay = if (CodeLabels.fits(width, editor.offsetToXY(lineEnd).x, CodeLabelRenderer.width(editor, MostlyDifferentRenderer.text(words)))) {
                    editor.inlayModel.addAfterLineEndElement(lineEnd, true, MostlyDifferentRenderer(key, words))
                } else {
                    val code = (lineStart until lineEnd).firstOrNull { !text[it].isWhitespace() } ?: lineStart
                    val indent = editor.offsetToXY(code).x - editor.offsetToXY(lineStart).x
                    editor.inlayModel.addBlockElement(lineStart, false, true, 0, MostlyDifferentBlockRenderer(key, words, indent))
                }
                inlay?.let(inlays::add)
            }
        }
    }

    /** The chips in place, for tests. */
    internal val shownChips: List<Inlay<*>> get() = inlays.filter { it.isValid }

    private fun remove() {
        val removed = inlays.toList()
        inlays.clear()
        removed.forEach { it.dispose() }
    }

    fun dispose() {
        editors.forEach { (editor, _) -> if (!editor.isDisposed) editor.removeEditorMouseListener(clickListener) }
        remove()
    }
}
