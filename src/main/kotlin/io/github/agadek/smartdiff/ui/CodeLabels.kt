package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.event.VisibleAreaListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.ide.IdeTooltip
import com.intellij.ide.IdeTooltipManager
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.scale.JBUIScale
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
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
    /** The chip's tint (outline/43 R2). */
    val kind: CodeLabelKind = CodeLabelKind.QUIET,
    /** The row's labels and note in full, with parameter lists, for the chip's tooltip (outline/43 R4). */
    val fullText: String = text,
    /** The row the chip selects when clicked, or null for none (outline/43 R5). */
    val path: OutlinePath? = null,
)

/** The tint of a code label's chip (outline/43 R2). */
enum class CodeLabelKind(internal val fill: JBColor, internal val foreground: JBColor) {
    /** Quiet labels such as `formatting-only` or `rename candidate`: grey. */
    QUIET(JBColor(Color(0xEB, 0xEC, 0xF0), Color(0x39, 0x3B, 0x40)), JBColor(Color(0x5A, 0x5D, 0x6B), Color(0xA8, 0xAD, 0xBD))),

    /** Moved code: blue. */
    MOVE(JBColor(Color(0xE3, 0xEC, 0xFD), Color(0x25, 0x32, 0x4D)), JBColor(Color(0x2D, 0x5F, 0xC7), Color(0x8C, 0xB3, 0xFF))),

    /** Code extracted or inlined: purple. */
    LINK(JBColor(Color(0xF0, 0xE8, 0xFC), Color(0x37, 0x2C, 0x4A)), JBColor(Color(0x71, 0x3F, 0xC9), Color(0xC3, 0xA2, 0xF5))),
}

/** Draws a code label as a chip after a line's text (outline/24 R8, R9; outline/43 R1, R2). */
internal class CodeLabelRenderer(val text: String, val target: CodeLabelTarget? = null) : EditorCustomElementRenderer {

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = width(inlay.editor, text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        draw(inlay.editor, g, text, targetRegion.x + gap(inlay.editor), targetRegion.y, target?.kind ?: CodeLabelKind.QUIET)

    companion object {
        /** The space between the line's text and the label. */
        const val GAP = "  "

        /** The width of a label after a line's text, with its gap. */
        fun width(editor: Editor, text: String): Int = gap(editor) + chipWidth(editor, text)

        internal fun gap(editor: Editor): Int = editor.contentComponent.getFontMetrics(font(editor)).stringWidth(GAP)

        /** The width of [text]'s chip, padding included. */
        fun chipWidth(editor: Editor, text: String): Int =
            editor.contentComponent.getFontMetrics(font(editor)).stringWidth(text) + 2 * JBUIScale.scale(PADDING)

        /**
         * Draws [text] as a chip whose left edge is at [x], on the line whose top is [y]: a rounded fill in [kind]'s tint,
         * inset from the line's top and bottom, and the text in [kind]'s colour (outline/43 R1, R2; outline/24 R9).
         */
        fun draw(editor: Editor, g: Graphics, text: String, x: Int, y: Int, kind: CodeLabelKind) {
            val graphics = g.create() as Graphics2D
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                graphics.font = font(editor)
                val inset = JBUIScale.scale(1)
                val arc = JBUIScale.scale(ARC)
                graphics.color = kind.fill
                graphics.fillRoundRect(x, y + inset, chipWidth(editor, text), editor.lineHeight - 2 * inset, arc, arc)
                graphics.color = kind.foreground
                graphics.drawString(text, x + JBUIScale.scale(PADDING), y + editor.ascent)
            } finally {
                graphics.dispose()
            }
        }

        private fun font(editor: Editor) = editor.colorsScheme.getFont(EditorFontType.PLAIN)

        /** The chip's horizontal padding and corner arc, before scaling. */
        private const val PADDING = 5
        private const val ARC = 8
    }
}

/**
 * Draws a code label that does not fit after its line's text as a chip on a line of its own above it, indented as the
 * line's code is (outline/24 R15).
 */
internal class CodeLabelBlockRenderer(val text: String, val indent: Int, val target: CodeLabelTarget? = null) : EditorCustomElementRenderer {

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = indent + CodeLabelRenderer.chipWidth(inlay.editor, text)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        CodeLabelRenderer.draw(inlay.editor, g, text, targetRegion.x + indent, targetRegion.y, target?.kind ?: CodeLabelKind.QUIET)
}

/**
 * The code labels of the container tree's rows in both editors (outline/24). The targets come from the rows, so the
 * change type filter applies to them without repeating its rules. A viewer that is not a two-sided text diff gets none.
 */
internal class CodeLabels(
    private val viewer: FrameDiffTool.DiffViewer,
    /** Selects a chip's row in the outline (outline/43 R5). */
    private val onClick: (OutlinePath) -> Unit = {},
) {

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

    /** Clicking a chip selects its row; a press in the gap before it is left to the editor (outline/43 R5). */
    private val clickListener = object : EditorMouseListener {
        override fun mousePressed(e: EditorMouseEvent) {
            if (click(e.inlay, e.mouseEvent.point)) e.consume()
        }

        override fun mouseExited(e: EditorMouseEvent) = hideTooltip()
    }

    /** A chip under the pointer shows its full text (outline/43 R4). */
    private val hoverListener = object : EditorMouseMotionListener {
        override fun mouseMoved(e: EditorMouseEvent) {
            val target = targetOf(e.inlay)?.takeIf { onChip(e.inlay!!, e.mouseEvent.point) }
            if (target == null) {
                hideTooltip()
                return
            }
            if (tooltipTarget === target) return
            hideTooltip()
            val tip = IdeTooltip(e.editor.contentComponent, e.mouseEvent.point, JBLabel(tooltipText(target)))
            tooltip = tip
            tooltipTarget = target
            IdeTooltipManager.getInstance().show(tip, false)
        }
    }

    private var tooltip: IdeTooltip? = null
    private var tooltipTarget: CodeLabelTarget? = null

    private fun hideTooltip() {
        tooltip?.let { IdeTooltipManager.getInstance().hide(it) }
        tooltip = null
        tooltipTarget = null
    }

    /**
     * Selects the row of the chip [inlay] draws when [point], in the editor's content coordinates, is on the chip itself
     * rather than in the gap before it; null [point] counts as on the chip. False when it is not one of these chips or
     * the point is in the gap (outline/43 R5).
     */
    internal fun click(inlay: Inlay<*>?, point: Point? = null): Boolean {
        if (inlay != null && point != null && !onChip(inlay, point)) return false
        val path = targetOf(inlay)?.path ?: return false
        hideTooltip()
        onClick(path)
        return true
    }

    /** Whether [point] is on the chip [inlay] draws, past the gap an after-line-end label leaves before it (outline/43 R4, R5). */
    internal fun onChip(inlay: Inlay<*>, point: Point): Boolean {
        val bounds = inlay.bounds ?: return true
        val start = when (val renderer = inlay.renderer) {
            is CodeLabelRenderer -> bounds.x + CodeLabelRenderer.gap(inlay.editor)
            is CodeLabelBlockRenderer -> bounds.x + renderer.indent
            else -> bounds.x
        }
        return point.x >= start
    }

    /** The target of the chip [inlay] draws, or null when it is not one of these labels. */
    internal fun targetOf(inlay: Inlay<*>?): CodeLabelTarget? {
        if (inlay == null || inlay !in inlays) return null
        return when (val renderer = inlay.renderer) {
            is CodeLabelRenderer -> renderer.target
            is CodeLabelBlockRenderer -> renderer.target
            else -> null
        }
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
            add(two.editor1, targets.mapNotNull { target -> target.oldRange?.let { Placed(it, target.oldName, target) } })
            add(two.editor2, targets.mapNotNull { target -> target.newRange?.let { Placed(it, target.newName, target) } })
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
        hideTooltip()
        listened.forEach {
            it.scrollingModel.removeVisibleAreaListener(widthListener)
            it.removeEditorMouseListener(clickListener)
            it.removeEditorMouseMotionListener(hoverListener)
        }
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
        editor.addEditorMouseListener(clickListener)
        editor.addEditorMouseMotionListener(hoverListener)
        listened += editor
    }

    /** The labels in place, for tests. */
    internal val shown: List<Inlay<*>> get() = inlays.filter { it.isValid }

    /** A label to place: the declaration's range on one side, its name there, and its target. */
    private data class Placed(val range: TextRange, val name: String?, val target: CodeLabelTarget)

    private fun add(editor: Editor, labels: List<Placed>) {
        val document = editor.document
        val text = document.immutableCharSequence
        val width = editor.scrollingModel.visibleArea.width
        placedWidths[editor] = width
        val lines = HashSet<Int>()
        for ((range, name, target) in labels) {
            val label = target.text
            val line = document.getLineNumber(headerOffset(text, range, name).coerceIn(0, document.textLength))
            if (!lines.add(line)) continue
            val lineEnd = document.getLineEndOffset(line)
            // R15: a label that would run past the visible width goes on a line of its own above the header line.
            if (fits(width, editor.offsetToXY(lineEnd).x, CodeLabelRenderer.width(editor, label))) {
                editor.inlayModel.addAfterLineEndElement(lineEnd, true, CodeLabelRenderer(label, target))?.let(inlays::add)
            } else {
                val lineStart = document.getLineStartOffset(line)
                val code = (lineStart until lineEnd).firstOrNull { !text[it].isWhitespace() } ?: lineStart
                val indent = editor.offsetToXY(code).x - editor.offsetToXY(lineStart).x
                editor.inlayModel.addBlockElement(lineStart, false, true, 0, CodeLabelBlockRenderer(label, indent, target))?.let(inlays::add)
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
            fun visit(level: List<OutlineItem>, parents: List<OutlineItem>) {
                for (item in level) {
                    val path = parents + item
                    if (item.kind == ItemKind.CHANGE) {
                        val text = text(item)
                        if (text.isNotEmpty() && (item.oldRange != null || item.newRange != null)) {
                            val node = item.node
                            val newName = (node?.subject as? Subject.Declaration)?.name
                            val oldName = (node?.renamedFrom as? Subject.Declaration)?.name ?: newName
                            targets += CodeLabelTarget(
                                item.oldRange, item.newRange, text, oldName, newName,
                                kind = kind(item), fullText = fullText(item), path = OutlinePath.of(path),
                            )
                        }
                    }
                    visit(item.children, path)
                }
            }
            visit(items, emptyList())
            return targets
        }

        /**
         * The chip's tint (outline/43 R2): purple for a note about extracted or inlined code, else blue for a move,
         * else grey.
         */
        fun kind(item: OutlineItem): CodeLabelKind {
            val node = item.node
            val note = item.note.orEmpty()
            return when {
                node != null && (node.extractedFrom.isNotEmpty() || node.extractedTo.isNotEmpty() ||
                    node.inlinedFrom.isNotEmpty() || node.inlinedInto.isNotEmpty()) -> CodeLabelKind.LINK
                node == null && LINK_PREFIXES.any { note.startsWith(it) } -> CodeLabelKind.LINK
                Tag.MOVED in item.tags || (node != null && node.codeMovedTo.isNotEmpty()) -> CodeLabelKind.MOVE
                node == null && MOVE_PREFIXES.any { note.startsWith(it) } -> CodeLabelKind.MOVE
                else -> CodeLabelKind.QUIET
            }
        }

        /** The fixed starts of a link note, for a row without a node; a declaration name inside a note never counts. */
        private val LINK_PREFIXES = listOf("extracted from ", "code extracted to ", "code inlined from ", "inlined into ")

        /** The fixed starts of a move note, for a row without a node. */
        private val MOVE_PREFIXES = listOf("code moved to ", "moved code ", "from ")

        /** The tooltip of [target]'s chip: its full text, and what a click does when it has a row (outline/43 R4, R5). */
        fun tooltipText(target: CodeLabelTarget): String =
            if (target.path != null) "${target.fullText} · click to select in the outline" else target.fullText

        /** A parameter list right after a name, with one level of nested parentheses (outline/43 R3). */
        private val PARAMETERS = Regex("""(?<=[\w$>\]])\((?:[^()]|\([^()]*\))*\)""")

        /** [text] without the parameter lists after names, such as `describeItems` for `describeItems(Order, StringBuilder)` (outline/43 R3). */
        fun withoutParameters(text: String): String = text.replace(PARAMETERS, "")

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
            val text = withoutParameters(fullText(item))
            return if (text.length > MAX_LENGTH) text.take(MAX_LENGTH - 1) + "…" else text
        }

        /** The row's labels other than those the diff colours show, then its note, in full (R3, R4; outline/43 R4). */
        fun fullText(item: OutlineItem): String =
            (item.tags.filter { it !in OutlineModel.COLORED_TAGS }.map { it.text } + listOfNotNull(item.note)).joinToString(", ")
    }
}
