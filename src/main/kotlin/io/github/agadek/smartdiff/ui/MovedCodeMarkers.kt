package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.JBColor
import com.intellij.ui.LayeredIcon
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.TextRange
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.JList
import javax.swing.SwingConstants

/** One moved row to mark in both editors (outline/13 R2). */
data class MovedTarget(
    val path: OutlinePath,
    val title: String,
    val oldRange: TextRange,
    val newRange: TextRange,
)

/** A gutter icon on a moved declaration's first line, shared by both sides (outline/13 R4, R5, R7). */
internal class MovedCodeGutterIcon(
    private val target: MovedTarget,
    private val newSide: Boolean,
    tooltip: String,
    private val onClick: (OutlinePath) -> Unit,
) : GutterIconRenderer() {

    private val tooltipTextValue = tooltip

    override fun getIcon(): Icon = AllIcons.Actions.MoveTo2

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.LEFT

    override fun getTooltipText(): String = tooltipTextValue

    override fun getClickAction(): AnAction = object : DumbAwareAction() {
        override fun actionPerformed(e: AnActionEvent) {
            onClick(target.path)
        }
    }

    override fun equals(other: Any?): Boolean =
        other is MovedCodeGutterIcon && newSide == other.newSide && target == other.target

    override fun hashCode(): Int = 31 * target.hashCode() + if (newSide) 1 else 0
}

/** The gutter icon of a declaration's relationships, on its first line (outline/19 R4 to R7). */
internal class RelationshipGutterIcon(
    internal val target: RelationshipTarget,
    private val newSide: Boolean,
    private val onClick: (OutlinePath) -> Unit,
    private val chooser: (List<RelationshipRow>, AnActionEvent, (RelationshipRow) -> Unit) -> Unit,
    /** Offers a cross-file move's two actions (relationships/09 R21). */
    private val crossFile: (CrossFileLink, AnActionEvent) -> Unit = { _, _ -> },
) : GutterIconRenderer() {

    private val rows get() = target.rows

    private val iconValue: Icon = when {
        rows.size > 1 -> RelationshipCountIcon.of(rows.size)
        RelationshipKind.MOVE in rows.single().kinds -> AllIcons.Actions.MoveTo2
        else -> AllIcons.Nodes.Related
    }

    override fun getIcon(): Icon = iconValue

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.LEFT

    override fun getTooltipText(): String =
        rows.joinToString("<br>", "<html>", "</html>") { OutlinePanel.escape(it.title) }

    override fun getAccessibleName(): String = rows.joinToString(", ") { it.title }

    override fun getClickAction(): AnAction = object : DumbAwareAction() {
        override fun actionPerformed(e: AnActionEvent) {
            if (rows.size == 1) open(rows.single(), e) else chooser(rows, e) { open(it, e) }
        }

        private fun open(row: RelationshipRow, e: AnActionEvent) {
            val link = row.crossFile
            if (link != null) crossFile(link, e) else onClick(row.path)
        }
    }

    override fun equals(other: Any?): Boolean =
        other is RelationshipGutterIcon && newSide == other.newSide && target === other.target

    override fun hashCode(): Int = 31 * System.identityHashCode(target) + if (newSide) 1 else 0

    companion object {
        /** Lists [rows] under the clicked icon (R7). */
        fun choose(rows: List<RelationshipRow>, e: AnActionEvent, chosen: (RelationshipRow) -> Unit) {
            val popup = JBPopupFactory.getInstance().createPopupChooserBuilder(rows)
                .setRenderer(object : SimpleListCellRenderer<RelationshipRow>() {
                    override fun customize(list: JList<out RelationshipRow>, value: RelationshipRow?, index: Int, selected: Boolean, hasFocus: Boolean) {
                        text = value?.title ?: ""
                    }
                })
                .setItemChosenCallback { chosen(it) }
                .createPopup()
            val mouse = e.inputEvent as? MouseEvent
            if (mouse != null) popup.show(RelativePoint(mouse)) else popup.showInBestPositionFor(e.dataContext)
        }

        /** Lists the Go to action and "Compare with Original" for [link] under the clicked icon (relationships/09 R21, relationships/10 R16). */
        fun chooseCrossFileAction(link: CrossFileLink, e: AnActionEvent, goTo: (CrossFileLink) -> Unit, compare: (CrossFileLink) -> Unit) {
            val goToText = OutlinePanel.goToText(link)
            val actions = listOf(goToText, OutlinePanel.COMPARE_WITH_ORIGINAL)
            val popup = JBPopupFactory.getInstance().createPopupChooserBuilder(actions)
                .setTitle(link.note)
                .setItemChosenCallback { if (it == goToText) goTo(link) else compare(link) }
                .createPopup()
            val mouse = e.inputEvent as? MouseEvent
            if (mouse != null) popup.show(RelativePoint(mouse)) else popup.showInBestPositionFor(e.dataContext)
        }
    }
}

/** The number of a declaration's relationships, as a badge at the lower right of an icon (outline/19 R4, R10). */
internal class RelationshipCountIcon(val text: String) : Icon {

    private val font: Font get() = UIUtil.getLabelFont().deriveFont(Font.BOLD, JBUIScale.scale(FONT_SIZE))

    override fun getIconHeight(): Int = JBUIScale.scale(HEIGHT)

    override fun getIconWidth(): Int = JBUIScale.scale(if (text.length > 1) WIDE else HEIGHT)

    override fun paintIcon(component: Component?, g: Graphics, x: Int, y: Int) {
        val graphics = g.create() as Graphics2D
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            graphics.color = BACKGROUND
            graphics.fillRoundRect(x, y, iconWidth, iconHeight, iconHeight, iconHeight)
            graphics.color = FOREGROUND
            graphics.font = font
            val metrics = graphics.fontMetrics
            graphics.drawString(text, x + (iconWidth - metrics.stringWidth(text)) / 2, y + (iconHeight - metrics.height) / 2 + metrics.ascent)
        } finally {
            graphics.dispose()
        }
    }

    companion object {
        private const val FONT_SIZE = 8f
        private const val HEIGHT = 10
        private const val WIDE = 14
        val BACKGROUND: JBColor = JBColor(0x2F5D8C, 0x9CC5EC)
        val FOREGROUND: JBColor = JBColor(0xFFFFFF, 0x1E1F22)

        /** The related-items icon with [count] on it. */
        fun of(count: Int): LayeredIcon = LayeredIcon(2).apply {
            setIcon(AllIcons.Nodes.Related, 0)
            setIcon(RelationshipCountIcon(if (count > 9) "9+" else "$count"), 1, SwingConstants.SOUTH_EAST)
        }
    }
}

/**
 * The gutter icons and scrollbar marks of the moved rows the outline shows (outline/13). The targets come from the
 * shown rows, so every filter of the outline applies to them without repeating its rules. The highlighters carry no
 * text attributes: they add a marker, not a colour, and leave the diff's own colours and the line text alone.
 */
internal class MovedCodeMarkers(
    private val viewer: FrameDiffTool.DiffViewer,
    private val onClick: (OutlinePath) -> Unit,
) {

    private val highlighters = mutableListOf<RangeHighlighter>()
    private val relationships = mutableListOf<RangeHighlighter>()

    /** Lists several relationships to choose one of; a test seam. */
    internal var chooser: (List<RelationshipRow>, AnActionEvent, (RelationshipRow) -> Unit) -> Unit = RelationshipGutterIcon::choose

    /** Offers a cross-file move's actions when its row is chosen (relationships/09 R21); the outline sets it. */
    internal var crossFile: (CrossFileLink, AnActionEvent) -> Unit = { _, _ -> }

    /**
     * Replaces the markers with those of [targets] and of the declarations of [grouped]; a viewer that is not a two-sided
     * text diff gets none. A moved declaration that is in [grouped] keeps only its scrollbar mark (outline/19 R3, R9).
     */
    fun show(targets: List<MovedTarget>, grouped: List<RelationshipTarget> = emptyList()) {
        clear()
        val two = viewer as? TwosideTextDiffViewer ?: return
        val coveredOld = grouped.mapNotNullTo(HashSet()) { it.oldRange?.start }
        val coveredNew = grouped.mapNotNullTo(HashSet()) { it.newRange?.start }
        for (target in targets) {
            add(two.editor1, target.oldRange, target, newSide = false, otherRange = target.newRange, otherEditor = two.editor2, icon = target.oldRange.start !in coveredOld)
            add(two.editor2, target.newRange, target, newSide = true, otherRange = target.oldRange, otherEditor = two.editor1, icon = target.newRange.start !in coveredNew)
        }
        for (target in grouped) {
            target.oldRange?.let { addRelationships(two.editor1, it, target, newSide = false) }
            target.newRange?.let { addRelationships(two.editor2, it, target, newSide = true) }
        }
    }

    fun clear() {
        highlighters.forEach { it.dispose() }
        highlighters.clear()
        relationships.forEach { it.dispose() }
        relationships.clear()
    }

    /** The highlighters in place, for tests. */
    internal val shown: List<RangeHighlighter> get() = highlighters.toList()

    /** The relationship markers in place, for tests. */
    internal val shownRelationships: List<RangeHighlighter> get() = relationships.toList()

    private fun addRelationships(editor: Editor, range: TextRange, target: RelationshipTarget, newSide: Boolean) {
        val start = range.start.coerceIn(0, editor.document.textLength)
        val end = range.end.coerceIn(start, editor.document.textLength)
        if (start == end) return
        val highlighter = editor.markupModel.addRangeHighlighter(
            start,
            end,
            HighlighterLayer.ADDITIONAL_SYNTAX,
            null,
            HighlighterTargetArea.LINES_IN_RANGE,
        )
        highlighter.gutterIconRenderer = RelationshipGutterIcon(
            target, newSide, onClick, { rows, e, chosen -> chooser(rows, e, chosen) }, { link, e -> crossFile(link, e) },
        )
        relationships += highlighter
    }

    private fun add(
        editor: Editor,
        range: TextRange,
        target: MovedTarget,
        newSide: Boolean,
        otherRange: TextRange,
        otherEditor: Editor,
        icon: Boolean,
    ) {
        val start = range.start.coerceIn(0, editor.document.textLength)
        val end = range.end.coerceIn(start, editor.document.textLength)
        if (start == end) return
        val otherLine = otherEditor.document.getLineNumber(otherRange.start.coerceIn(0, otherEditor.document.textLength)) + 1
        val tooltip = if (newSide) "${target.title}: Moved from line $otherLine" else "${target.title}: Moved to line $otherLine"
        val highlighter = editor.markupModel.addRangeHighlighter(
            start,
            end,
            HighlighterLayer.ADDITIONAL_SYNTAX,
            null,
            HighlighterTargetArea.LINES_IN_RANGE,
        )
        if (icon) highlighter.gutterIconRenderer = MovedCodeGutterIcon(target, newSide, tooltip, onClick)
        highlighter.setErrorStripeMarkColor(MOVED_MARK)
        highlighter.isThinErrorStripeMark = true
        highlighter.errorStripeTooltip = tooltip
        highlighters += highlighter
    }

    companion object {
        /** Muted blue, with a lighter value for light themes and a brighter one for dark themes (R6). */
        val MOVED_MARK: JBColor = JBColor(0x4C78A8, 0x82B0DC)

        /**
         * The moved rows among [items], children included, in new-side line order. Group rows and rows without both
         * ranges cannot be marked; a row listed twice gets one target per row (outline/13 details).
         */
        fun targets(items: List<OutlineItem>): List<MovedTarget> {
            val targets = mutableListOf<MovedTarget>()
            fun visit(level: List<OutlineItem>, ancestors: List<OutlineItem>) {
                for (item in level) {
                    val path = ancestors + item
                    if (!item.isGroup && item.moved && item.oldRange != null && item.newRange != null) {
                        targets += MovedTarget(OutlinePath.of(path), item.title, item.oldRange!!, item.newRange!!)
                    }
                    visit(item.children, path)
                }
            }
            visit(items, emptyList())
            return targets.sortedBy { it.newRange.start }
        }
    }
}
