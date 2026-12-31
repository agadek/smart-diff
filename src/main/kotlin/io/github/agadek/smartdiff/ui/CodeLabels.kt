package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.event.VisibleAreaListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.ide.IdeTooltip
import com.intellij.ide.IdeTooltipManager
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
    /** The chip's text while the declaration is framed: every label, `changed` and `added` included, then the note (outline/58 R1). */
    val framedText: String = text,
    /** [framedText] in full, for the tooltip while the declaration is framed (outline/58 R1). */
    val framedFullText: String = fullText,
    /** Whether the row shows the `reviewed` mark, which adds a `reviewed` chip (outline/58 R3). */
    val reviewed: Boolean = false,
) {
    /** The label's text: [framedText] when [framed], else [text] (outline/58 R1, R2). */
    fun text(framed: Boolean): String = if (framed) framedText else text

    /** Whether this target shows anything: a label, or the `reviewed` chip (outline/24 R2; outline/58 R3). */
    fun showsAnything(framed: Boolean): Boolean = text(framed).isNotEmpty() || reviewed
}

/**
 * What a code label's chip is tinted by (outline/43 R2): the change kind whose color it takes, or null for code extracted
 * or inlined, which has a color of its own.
 */
enum class CodeLabelKind(internal val changeKind: ChangeKind?) {
    ADDED(ChangeKind.ADDED),
    REMOVED(ChangeKind.REMOVED),

    /** Also `rename candidate` and `signature changed`. */
    CHANGED(ChangeKind.CHANGED),

    /** Moved code. */
    MOVE(ChangeKind.MOVED),

    /** Code extracted or inlined. */
    LINK(null),

    USAGES_RENAMED(ChangeKind.USAGES_RENAMED),
    REWRITE_ONLY(ChangeKind.REWRITE_ONLY),
    COMMENT_ONLY(ChangeKind.COMMENT_ONLY),

    /** `formatting-only`, and any label without a kind. */
    QUIET(ChangeKind.FORMATTING_ONLY),
    ;

    /**
     * The chip's fill in [scheme]: a shade stronger than the kind's line color, as its word color is, so the chip shows on
     * a line of its own kind (outline/43 R2).
     */
    internal fun fill(scheme: EditorColorsScheme): Color =
        WordColor.of(changeKind?.let { KindColors.fill(it, scheme) } ?: MarkerColors.related(scheme), scheme.defaultBackground, FILL_CONTRAST)

    /** The chip's text in [scheme], in the hue of its fill. */
    internal fun foreground(scheme: EditorColorsScheme): Color = fill(scheme).let { ReadableColor.of(it, it, TEXT_CONTRAST) }

    companion object {
        private const val FILL_CONTRAST = 10
        internal const val TEXT_CONTRAST = 4.5

        /** The kind of a row with [tags]: one that needs reading comes before the quiet ones, in the order of outline/41 R4. */
        internal fun of(tags: Collection<Tag>): CodeLabelKind {
            val kinds = tags.mapNotNull { it.changeKind }
            val kind = kinds.firstOrNull { !it.quiet } ?: kinds.maxByOrNull { it.rank } ?: return QUIET
            return entries.first { it.changeKind == kind }
        }
    }
}

/**
 * Draws a code label as a chip after a line's text (outline/24 R8, R9; outline/43 R1, R2), followed by a `reviewed` chip
 * when [target] is reviewed (outline/58 R3). An empty [text] draws only the `reviewed` chip.
 */
internal class CodeLabelRenderer(val text: String, val target: CodeLabelTarget? = null) : EditorCustomElementRenderer {

    private val reviewed: Boolean get() = target?.reviewed == true

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = width(inlay.editor, text, reviewed)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        drawAll(inlay.editor, g, text, reviewed, targetRegion.x + gap(inlay.editor), targetRegion.y, target?.kind ?: CodeLabelKind.QUIET)

    companion object {
        /** The space between the line's text and the label. */
        const val GAP = "  "

        /** The text of the chip that marks a reviewed declaration (outline/58 R3), the outline's wording for the mark. */
        const val REVIEWED = "reviewed"

        /** The width of a label after a line's text, with its gap. */
        fun width(editor: Editor, text: String, reviewed: Boolean = false): Int = gap(editor) + chipsWidth(editor, text, reviewed)

        internal fun gap(editor: Editor): Int = editor.contentComponent.getFontMetrics(font(editor)).stringWidth(GAP)

        /** The width of [text]'s chip, padding included. */
        fun chipWidth(editor: Editor, text: String): Int =
            editor.contentComponent.getFontMetrics(font(editor)).stringWidth(text) + 2 * JBUIScale.scale(PADDING)

        /** The width of [text]'s chip, when it has text, and of the `reviewed` chip after it, when [reviewed] (outline/58 R3). */
        fun chipsWidth(editor: Editor, text: String, reviewed: Boolean): Int {
            val label = if (text.isEmpty()) 0 else chipWidth(editor, text)
            if (!reviewed) return label
            val between = if (text.isEmpty()) 0 else JBUIScale.scale(BETWEEN)
            return label + between + chipWidth(editor, REVIEWED)
        }

        /** Draws [text]'s chip in [kind]'s tint at [x], when it has text, then the `reviewed` chip after it when [reviewed]. */
        fun drawAll(editor: Editor, g: Graphics, text: String, reviewed: Boolean, x: Int, y: Int, kind: CodeLabelKind) {
            var left = x
            if (text.isNotEmpty()) {
                draw(editor, g, text, left, y, kind)
                left += chipWidth(editor, text) + JBUIScale.scale(BETWEEN)
            }
            // outline/58 R4: grey, in the quiet tint, as the reviewed code itself fades.
            if (reviewed) draw(editor, g, REVIEWED, left, y, CodeLabelKind.QUIET)
        }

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
                graphics.color = kind.fill(editor.colorsScheme)
                graphics.fillRoundRect(x, y + inset, chipWidth(editor, text), editor.lineHeight - 2 * inset, arc, arc)
                graphics.color = kind.foreground(editor.colorsScheme)
                graphics.drawString(text, x + JBUIScale.scale(PADDING), y + editor.ascent)
            } finally {
                graphics.dispose()
            }
        }

        private fun font(editor: Editor) = editor.colorsScheme.getFont(EditorFontType.PLAIN)

        /** The chip's horizontal padding and corner arc, and the space between two chips, before scaling. */
        private const val PADDING = 5
        private const val ARC = 8
        private const val BETWEEN = 4
    }
}

/**
 * Draws a code label that does not fit after its line's text as a chip on a line of its own above it, indented as the
 * line's code is (outline/24 R15).
 */
internal class CodeLabelBlockRenderer(
    val text: String,
    val indent: Int,
    val target: CodeLabelTarget? = null,
) : EditorCustomElementRenderer {

    private val reviewed: Boolean get() = target?.reviewed == true

    override fun calcWidthInPixels(inlay: Inlay<*>): Int = indent + CodeLabelRenderer.chipsWidth(inlay.editor, text, reviewed)

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) =
        CodeLabelRenderer.drawAll(inlay.editor, g, text, reviewed, targetRegion.x + indent, targetRegion.y, target?.kind ?: CodeLabelKind.QUIET)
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

    /** The ranges of the framed declaration, whose label also shows the labels the diff colours show (outline/58 R1, R2). */
    private var framed: Pair<TextRange?, TextRange?>? = null

    /** Whether [target] is the framed declaration (outline/58 R1). */
    internal fun isFramed(target: CodeLabelTarget): Boolean =
        framed?.let { (old, new) -> target.oldRange == old && target.newRange == new } == true

    /**
     * Notes that the selection frame is now on [item], or on nothing when null, and places the labels again when that
     * changes which declaration is framed (outline/58 R1, R2). A group or a row without a range frames no declaration.
     */
    fun frame(item: OutlineItem?) {
        val ranges = item?.takeUnless { it.isGroup || (it.oldRange == null && it.newRange == null) }?.let { it.oldRange to it.newRange }
        if (ranges == framed) return
        framed = ranges
        if (!updating && targets.isNotEmpty()) show(targets)
    }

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
            val tip = IdeTooltip(e.editor.contentComponent, e.mouseEvent.point, JBLabel(tooltipText(target, isFramed(target))))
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
            val isFramed = isFramed(target)
            // outline/24 R2, outline/58 R1, R3: a row with nothing to show leaves the line to the next one.
            if (!target.showsAnything(isFramed)) continue
            val label = target.text(isFramed)
            val line = document.getLineNumber(headerOffset(text, range, name).coerceIn(0, document.textLength))
            if (!lines.add(line)) continue
            val lineEnd = document.getLineEndOffset(line)
            // R15: a label that would run past the visible width goes on a line of its own above the header line.
            if (fits(width, lineEndX(editor, line) { it in inlays }, CodeLabelRenderer.width(editor, label, target.reviewed))) {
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
         * Where a chip placed after [line]'s text starts: after the text and after every other inlay already at the
         * line's end, those [own] accepts left out, so a code label and a mostly different chip on one line both count in
         * the fit check (R15; outline/61 R13).
         */
        fun lineEndX(editor: Editor, line: Int, own: (Inlay<*>) -> Boolean): Int =
            editor.offsetToXY(editor.document.getLineEndOffset(line)).x +
                editor.inlayModel.getAfterLineEndElementsForLogicalLine(line).filterNot(own).sumOf { it.widthInPixels }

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

        /**
         * The code labels of the declaration rows among [items], children included, in the order the rows are listed
         * (R2, R6). A row with no label, no note and no `reviewed` mark has none; a row whose only labels are those the
         * diff colours show has one with an empty [text], which shows only while it is framed (outline/58 R1).
         */
        fun targets(items: List<OutlineItem>): List<CodeLabelTarget> {
            val targets = mutableListOf<CodeLabelTarget>()
            fun visit(level: List<OutlineItem>, parents: List<OutlineItem>) {
                for (item in level) {
                    val path = parents + item
                    if (item.kind == ItemKind.CHANGE) {
                        val text = text(item)
                        val framedText = framedText(item)
                        if ((framedText.isNotEmpty() || item.reviewed) && (item.oldRange != null || item.newRange != null)) {
                            val node = item.node
                            val newName = (node?.subject as? Subject.Declaration)?.name
                            val oldName = (node?.renamedFrom as? Subject.Declaration)?.name ?: newName
                            targets += CodeLabelTarget(
                                item.oldRange, item.newRange, text, oldName, newName,
                                kind = kind(item), fullText = fullText(item), path = OutlinePath.of(path),
                                framedText = framedText, framedFullText = framedFullText(item), reviewed = item.reviewed,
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
         * What the chip is tinted by (outline/43 R2): a note about extracted or inlined code, else a move, else the kind of
         * the row's labels.
         */
        fun kind(item: OutlineItem): CodeLabelKind {
            val node = item.node
            val note = item.note.orEmpty()
            return when {
                node != null && (node.extractedFrom.isNotEmpty() || node.extractedTo.isNotEmpty() ||
                    node.inlinedFrom.isNotEmpty() || node.inlinedInto.isNotEmpty()) -> CodeLabelKind.LINK
                node == null && noteKind(note) == CodeLabelKind.LINK -> CodeLabelKind.LINK
                Tag.MOVED in item.tags || (node != null && node.codeMovedTo.isNotEmpty()) -> CodeLabelKind.MOVE
                node == null && noteKind(note) == CodeLabelKind.MOVE -> CodeLabelKind.MOVE
                else -> CodeLabelKind.of(item.tags)
            }
        }

        /** What [note] says by its fixed start: extracted or inlined code, a move, or null for anything else (outline/51 R3). */
        internal fun noteKind(note: String): CodeLabelKind? = when {
            LINK_PREFIXES.any { note.startsWith(it) } -> CodeLabelKind.LINK
            MOVE_PREFIXES.any { note.startsWith(it) } -> CodeLabelKind.MOVE
            else -> null
        }

        /** The fixed starts of a link note; a declaration name inside a note never counts. */
        private val LINK_PREFIXES = listOf("extracted from ", "code extracted to ", "code inlined from ", "inlined into ")

        /** The fixed starts of a move note, to or from another file included (relationships/09 R10). */
        private val MOVE_PREFIXES = listOf("code moved to ", "moved code ", "moved unchanged ", "moved with ", "from ")

        /**
         * The tooltip of [target]'s chip: its full text, [framed] or not, then `reviewed` when it has that chip, and what a
         * click does when it has a row (outline/43 R4, R5; outline/58 R1, R3).
         */
        fun tooltipText(target: CodeLabelTarget, framed: Boolean = false): String {
            val text = listOfNotNull(
                (if (framed) target.framedFullText else target.fullText).takeIf { it.isNotEmpty() },
                CodeLabelRenderer.REVIEWED.takeIf { target.reviewed },
            ).joinToString(", ")
            return if (target.path != null) "$text · click to select in the outline" else text
        }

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
        fun text(item: OutlineItem): String = cut(fullText(item))

        /** [full] without parameter lists, cut to [MAX_LENGTH] (R7; outline/43 R3). */
        private fun cut(full: String): String {
            val text = withoutParameters(full)
            return if (text.length > MAX_LENGTH) text.take(MAX_LENGTH - 1) + "…" else text
        }

        /** The row's labels other than those the diff colours show, then its note, in full (R3, R4; outline/43 R4). */
        fun fullText(item: OutlineItem): String =
            (item.tags.filter { it !in OutlineModel.SHOWN_BY_DIFF }.map { it.text } + listOfNotNull(item.note)).joinToString(", ")

        /** The framed row's label: all its labels in the outline's order, then its note, cut to [MAX_LENGTH] (outline/58 R1). */
        fun framedText(item: OutlineItem): String = cut(framedFullText(item))

        /** The framed row's label in full, with parameter lists (outline/58 R1; outline/43 R4). */
        fun framedFullText(item: OutlineItem): String = (item.tags.map { it.text } + listOfNotNull(item.note)).joinToString(", ")
    }
}
