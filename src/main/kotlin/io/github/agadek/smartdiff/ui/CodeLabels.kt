package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.event.VisibleAreaListener
import com.intellij.openapi.editor.markup.TextAttributes
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints

/**
 * One code label: a declaration's range on each side, null where it has none, its text, and its name on each side, so
 * the label goes on the line with the name rather than on a doc comment or annotation above it (outline/24 R5).
 */
data class CodeLabelTarget(
    val oldRange: TextRange?,
    val newRange: TextRange?,
    val text: String,
    val oldName: String? = null,
    val newName: String? = null,
)

/** Draws a code label after a line's text in the editor's grey inlay colour (outline/24 R8, R9). */
internal class CodeLabelRenderer(val text: String) : EditorCustomElementRenderer {

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = width(inlay.editor, text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        draw(inlay.editor, g, GAP + text, targetRegion.x, targetRegion.y)

    companion object {
        /** The space between the line's text and the label. */
        const val GAP = "  "

        /** The width of a label after a line's text, with its gap. */
        fun width(editor: Editor, text: String): Int = editor.contentComponent.getFontMetrics(font(editor)).stringWidth(GAP + text)

        /** Draws [text] at ([x], [y]) in the editor's plain font and grey inlay colour (R8, R9). */
        fun draw(editor: Editor, g: Graphics, text: String, x: Int, y: Int) {
            val graphics = g.create() as Graphics2D
            try {
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                graphics.font = font(editor)
                graphics.color = editor.colorsScheme.getAttributes(DefaultLanguageHighlighterColors.INLAY_TEXT_WITHOUT_BACKGROUND)?.foregroundColor
                    ?: editor.colorsScheme.getColor(EditorColors.LINE_NUMBERS_COLOR)
                    ?: editor.colorsScheme.defaultForeground
                graphics.drawString(text, x, y + editor.ascent)
            } finally {
                graphics.dispose()
            }
        }

        private fun font(editor: Editor) = editor.colorsScheme.getFont(EditorFontType.PLAIN)
    }
}

/**
 * Draws a code label that does not fit after its line's text on a line of its own above it, indented as the line's code
 * is (outline/24 R15).
 */
internal class CodeLabelBlockRenderer(val text: String, private val indent: Int) : EditorCustomElementRenderer {

    override fun calcWidthInPixels(inlay: Inlay<*>): Int =
        indent + inlay.editor.contentComponent.getFontMetrics(inlay.editor.colorsScheme.getFont(EditorFontType.PLAIN)).stringWidth(text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        CodeLabelRenderer.draw(inlay.editor, g, text, targetRegion.x + indent, targetRegion.y)
}

/**
 * The code labels of the container tree's rows in both editors (outline/24). The targets come from the rows, so the
 * change type filter applies to them without repeating its rules. A viewer that is not a two-sided text diff gets none.
 */
internal class CodeLabels(private val viewer: FrameDiffTool.DiffViewer) {

    private val inlays = mutableListOf<Inlay<*>>()

    /** The targets shown, to place them again when an editor's width changes (R15). */
    private var targets: List<CodeLabelTarget> = emptyList()

    /** The width of each editor's visible area when its labels were placed. */
    private val placedWidths = HashMap<Editor, Int>()

    /** The editors whose width this listens to. */
    private val listened = mutableListOf<Editor>()

    private val widthListener = VisibleAreaListener { event ->
        val editor = event.editor
        if (!updating && targets.isNotEmpty() && placedWidths[editor] != editor.scrollingModel.visibleArea.width) show(targets)
    }

    /**
     * Whether the labels are being removed or placed. Removing or adding an inlay can change an editor's visible area,
     * and a call that comes back into [show] or [clear] then would leave the labels being replaced on screen next to
     * the new ones (R6, R15).
     */
    private var updating = false

    /** Replaces the labels with those of [targets], at most one per line and side (R6). */
    fun show(targets: List<CodeLabelTarget>) {
        if (updating) return
        updating = true
        try {
            remove()
            val two = viewer as? TwosideTextDiffViewer ?: return
            this.targets = targets
            listen(two.editor1)
            listen(two.editor2)
            add(two.editor1, targets.mapNotNull { target -> target.oldRange?.let { Triple(it, target.oldName, target.text) } })
            add(two.editor2, targets.mapNotNull { target -> target.newRange?.let { Triple(it, target.newName, target.text) } })
        } finally {
            updating = false
        }
    }

    fun clear() {
        if (updating) return
        updating = true
        try {
            remove()
        } finally {
            updating = false
        }
    }

    /** Stops listening first, so disposing an inlay cannot place the labels again, then disposes a copy of the list. */
    private fun remove() {
        listened.forEach { it.scrollingModel.removeVisibleAreaListener(widthListener) }
        listened.clear()
        targets = emptyList()
        placedWidths.clear()
        val removed = inlays.toList()
        inlays.clear()
        removed.forEach { it.dispose() }
    }

    /** The targets shown, for tests. */
    internal val shownTargets: List<CodeLabelTarget> get() = targets

    private fun listen(editor: Editor) {
        if (editor.isDisposed) return
        editor.scrollingModel.addVisibleAreaListener(widthListener)
        listened += editor
    }

    /** The labels in place, for tests. */
    internal val shown: List<Inlay<*>> get() = inlays.filter { it.isValid }

    private fun add(editor: Editor, labels: List<Triple<TextRange, String?, String>>) {
        val document = editor.document
        val text = document.immutableCharSequence
        val width = editor.scrollingModel.visibleArea.width
        placedWidths[editor] = width
        val lines = HashSet<Int>()
        for ((range, name, label) in labels) {
            val line = document.getLineNumber(headerOffset(text, range, name).coerceIn(0, document.textLength))
            if (!lines.add(line)) continue
            val lineEnd = document.getLineEndOffset(line)
            // R15: a label that would run past the visible width goes on a line of its own above the header line.
            if (fits(width, editor.offsetToXY(lineEnd).x, CodeLabelRenderer.width(editor, label))) {
                editor.inlayModel.addAfterLineEndElement(lineEnd, true, CodeLabelRenderer(label))?.let(inlays::add)
            } else {
                val lineStart = document.getLineStartOffset(line)
                val code = (lineStart until lineEnd).firstOrNull { !text[it].isWhitespace() } ?: lineStart
                val indent = editor.offsetToXY(code).x - editor.offsetToXY(lineStart).x
                editor.inlayModel.addBlockElement(lineStart, false, true, 0, CodeLabelBlockRenderer(label, indent))?.let(inlays::add)
            }
        }
    }

    companion object {
        /** The longest label shown whole (R7). */
        const val MAX_LENGTH = 80

        /**
         * Whether a label [labelWidth] wide fits after a line whose text ends at [lineEndX] in an editor whose visible
         * area is [visibleWidth] wide (R15). An editor not laid out yet, with no width, keeps every label after its line.
         */
        fun fits(visibleWidth: Int, lineEndX: Int, labelWidth: Int): Boolean = visibleWidth <= 0 || lineEndX + labelWidth <= visibleWidth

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
                            val node = item.node
                            val newName = (node?.subject as? Subject.Declaration)?.name
                            val oldName = (node?.renamedFrom as? Subject.Declaration)?.name ?: newName
                            targets += CodeLabelTarget(item.oldRange, item.newRange, text, oldName, newName)
                        }
                    }
                    visit(item.children)
                }
            }
            visit(items)
            return targets
        }

        /**
         * Where the declaration's header is in [range] of [text]: the first whole-word occurrence of [name] outside
         * comments, or else the range's start (R5). A comment is a `//` or `/* */` comment, or a line that starts with
         * `#` or `--`, so a doc comment or a Python or SQL comment that names the declaration is skipped, and an
         * annotation or attribute line without the name is passed over.
         */
        fun headerOffset(text: CharSequence, range: TextRange, name: String?): Int {
            val start = range.start.coerceIn(0, text.length)
            val end = range.end.coerceIn(start, text.length)
            if (name.isNullOrBlank()) return start
            var i = start
            var inBlock = false
            var lineStart = true
            while (i < end) {
                val c = text[i]
                if (inBlock) {
                    if (c == '*' && i + 1 < end && text[i + 1] == '/') {
                        inBlock = false
                        i += 2
                    } else {
                        if (c == '\n') lineStart = true
                        i++
                    }
                    continue
                }
                if (c == '\n') {
                    lineStart = true
                    i++
                    continue
                }
                if (lineStart && (c == ' ' || c == '\t')) {
                    i++
                    continue
                }
                val lineComment = lineStart && (c == '#' || (c == '-' && i + 1 < end && text[i + 1] == '-'))
                lineStart = false
                if (lineComment || (c == '/' && i + 1 < end && text[i + 1] == '/')) {
                    while (i < end && text[i] != '\n') i++
                    continue
                }
                if (c == '/' && i + 1 < end && text[i + 1] == '*') {
                    inBlock = true
                    i += 2
                    continue
                }
                if (i + name.length <= end && text.startsWith(name, i) &&
                    (i == 0 || !isWordChar(text[i - 1])) && (i + name.length == text.length || !isWordChar(text[i + name.length]))
                ) {
                    return i
                }
                i++
            }
            return start
        }

        private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '$'

        /** The row's labels other than those the diff colours show, then its note, cut to [MAX_LENGTH] (R3, R4, R7). */
        fun text(item: OutlineItem): String {
            val parts = item.tags.filter { it !in OutlineModel.COLORED_TAGS }.map { it.text } + listOfNotNull(item.note)
            val text = parts.joinToString(", ")
            return if (text.length > MAX_LENGTH) text.take(MAX_LENGTH - 1) + "…" else text
        }
    }
}
