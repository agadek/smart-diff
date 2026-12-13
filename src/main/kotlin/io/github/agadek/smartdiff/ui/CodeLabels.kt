package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.markup.TextAttributes
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints

/** One code label: the starts of a declaration's range on each side, null where it has none, and its text (outline/24 R5). */
data class CodeLabelTarget(val oldStart: Int?, val newStart: Int?, val text: String)

/** Draws a code label after a line's text in the editor's grey inlay colour (outline/24 R8, R9). */
internal class CodeLabelRenderer(val text: String) : EditorCustomElementRenderer {

    override fun calcWidthInPixels(inlay: Inlay<*>): Int {
        val metrics = inlay.editor.contentComponent.getFontMetrics(font(inlay.editor))
        return metrics.stringWidth(GAP + text)
    }

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) {
        val editor = inlay.editor
        val graphics = g.create() as Graphics2D
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            graphics.font = font(editor)
            graphics.color = editor.colorsScheme.getAttributes(DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND)?.foregroundColor
                ?: editor.colorsScheme.getColor(EditorColors.LINE_NUMBERS_COLOR)
                ?: editor.colorsScheme.defaultForeground
            graphics.drawString(GAP + text, targetRegion.x, targetRegion.y + editor.ascent)
        } finally {
            graphics.dispose()
        }
    }

    private fun font(editor: Editor) = editor.colorsScheme.getFont(EditorFontType.PLAIN)

    companion object {
        /** The space between the line's text and the label. */
        const val GAP = "  "
    }
}

/**
 * The code labels of the container tree's rows in both editors (outline/24). The targets come from the rows, so the
 * change type filter applies to them without repeating its rules. A viewer that is not a two-sided text diff gets none.
 */
internal class CodeLabels(private val viewer: FrameDiffTool.DiffViewer) {

    private val inlays = mutableListOf<Inlay<*>>()

    /** Replaces the labels with those of [targets], at most one per line and side (R6). */
    fun show(targets: List<CodeLabelTarget>) {
        clear()
        val two = viewer as? TwosideTextDiffViewer ?: return
        add(two.editor1, targets.mapNotNull { target -> target.oldStart?.let { it to target.text } })
        add(two.editor2, targets.mapNotNull { target -> target.newStart?.let { it to target.text } })
    }

    fun clear() {
        inlays.forEach { it.dispose() }
        inlays.clear()
    }

    /** The labels in place, for tests. */
    internal val shown: List<Inlay<*>> get() = inlays.filter { it.isValid }

    private fun add(editor: Editor, labels: List<Pair<Int, String>>) {
        val document = editor.document
        val lines = HashSet<Int>()
        for ((start, text) in labels) {
            val line = document.getLineNumber(start.coerceIn(0, document.textLength))
            if (!lines.add(line)) continue
            editor.inlayModel.addAfterLineEndElement(document.getLineEndOffset(line), true, CodeLabelRenderer(text))?.let(inlays::add)
        }
    }

    companion object {
        /** The longest label shown whole (R7). */
        const val MAX_LENGTH = 80

        /**
         * The code labels of the declaration rows among [items], children included, in the order the rows are listed
         * (R2, R6). A row whose [text] is empty has none.
         */
        fun targets(items: List<OutlineItem>): List<CodeLabelTarget> {
            val targets = mutableListOf<CodeLabelTarget>()
            fun visit(level: List<OutlineItem>) {
                for (item in level) {
                    if (item.kind == ItemKind.CHANGE) {
                        val text = text(item)
                        if (text.isNotEmpty() && (item.oldRange != null || item.newRange != null)) {
                            targets += CodeLabelTarget(item.oldRange?.start, item.newRange?.start, text)
                        }
                    }
                    visit(item.children)
                }
            }
            visit(items)
            return targets
        }

        /** The row's labels other than those the diff colours show, then its note, cut to [MAX_LENGTH] (R3, R4, R7). */
        fun text(item: OutlineItem): String {
            val parts = item.tags.filter { it !in OutlineModel.COLORED_TAGS }.map { it.text } + listOfNotNull(item.note)
            val text = parts.joinToString(", ")
            return if (text.length > MAX_LENGTH) text.take(MAX_LENGTH - 1) + "…" else text
        }
    }
}
