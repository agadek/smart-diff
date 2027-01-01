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
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.IconLoader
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
    /** The reviewed declaration that starts on the line, which the icon says and shows in grey (outline/54 R14). */
    private val reviewed: String? = null,
) : GutterIconRenderer() {

    private val tooltipTextValue = if (reviewed == null) tooltip else "$tooltip. ${ReviewedFades.tooltip(reviewed)}"

    override fun getIcon(): Icon = greyWhen(reviewed != null, AllIcons.Actions.MoveTo2)

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.LEFT

    override fun getTooltipText(): String = tooltipTextValue

    override fun getClickAction(): AnAction = object : DumbAwareAction() {
        override fun actionPerformed(e: AnActionEvent) {
            onClick(target.path)
        }
    }

    override fun equals(other: Any?): Boolean =
        other is MovedCodeGutterIcon && newSide == other.newSide && target == other.target && tooltipTextValue == other.tooltipTextValue

    override fun hashCode(): Int = 31 * target.hashCode() + if (newSide) 1 else 0
}

/** [icon], in grey on a reviewed declaration's line, as its text is (outline/54 R14). */
private fun greyWhen(reviewed: Boolean, icon: Icon): Icon = if (reviewed) IconLoader.getDisabledIcon(icon) else icon

/** The gutter icon of a declaration's relationships, on its first line (outline/19 R4 to R7). */
internal class RelationshipGutterIcon(
    internal val target: RelationshipTarget,
    private val newSide: Boolean,
    private val onClick: (OutlinePath) -> Unit,
    private val chooser: (List<RelationshipRow>, AnActionEvent, (RelationshipRow) -> Unit) -> Unit,
    /** Offers a cross-file move's two actions (relationships/09 R21). */
    private val crossFile: (CrossFileLink, AnActionEvent) -> Unit = { _, _ -> },
    /** The reviewed declaration that starts on the line, which the icon says and shows in grey (outline/54 R14). */
    private val reviewed: String? = null,
) : GutterIconRenderer() {

    private val rows get() = target.rows

    private val iconValue: Icon = greyWhen(
        reviewed != null,
        when {
            rows.size > 1 -> RelationshipCountIcon.of(rows.size)
            RelationshipKind.MOVE in rows.single().kinds -> AllIcons.Actions.MoveTo2
            else -> AllIcons.Nodes.Related
        },
    )

    /** What the icon says, one line for each relationship and one for a reviewed declaration. */
    private val lines: List<String> get() = rows.map { it.title } + listOfNotNull(reviewed?.let(ReviewedFades::tooltip))

    override fun getIcon(): Icon = iconValue

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.LEFT

    override fun getTooltipText(): String =
        lines.joinToString("<br>", "<html>", "</html>") { OutlinePanel.escape(it) }

    override fun getAccessibleName(): String = lines.joinToString(", ")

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
        other is RelationshipGutterIcon && newSide == other.newSide && target === other.target && reviewed == other.reviewed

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
            showUnderClick(popup, e)
        }

        /** Lists the Go to action and "Compare with Original" for [link] under the clicked icon (relationships/09 R21, relationships/10 R16). */
        fun chooseCrossFileAction(link: CrossFileLink, e: AnActionEvent, goTo: (CrossFileLink) -> Unit, compare: (CrossFileLink) -> Unit) {
            // relationships/15 R10, R15: a group's target offers Go to once for each of its sources.
            val choices = link.choices()
            val targets = choices.associateBy { choice ->
                OutlinePanel.goToText(choice) + if (choices.size > 1) ": ${choice.label}" else ""
            }
            val actions = targets.keys.toList() + OutlinePanel.COMPARE_WITH_ORIGINAL
            val popup = JBPopupFactory.getInstance().createPopupChooserBuilder(actions)
                .setTitle(link.note)
                .setItemChosenCallback { chosen -> targets[chosen]?.let(goTo) ?: compare(link) }
                .createPopup()
            showUnderClick(popup, e)
        }

        private fun showUnderClick(popup: JBPopup, e: AnActionEvent) {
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
            graphics.color = MarkerColors.badgeBackground()
            graphics.fillRoundRect(x, y, iconWidth, iconHeight, iconHeight, iconHeight)
            graphics.color = MarkerColors.badgeForeground()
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
     * text diff gets none. A line has one icon at most (outline/54 R13): the relationships of every declaration that starts
     * on it, or else its first moved declaration, while the others keep only their scrollbar marks (outline/19 R3, R9). An
     * icon on the first line of one of [reviewed] says so (outline/54 R14).
     */
    fun show(targets: List<MovedTarget>, grouped: List<RelationshipTarget> = emptyList(), reviewed: List<ReviewedTarget> = emptyList()) {
        clear()
        val two = viewer as? TwosideTextDiffViewer ?: return
        for (newSide in listOf(false, true)) {
            val editor = if (newSide) two.editor2 else two.editor1
            val icons = if (newSide) newIconLines else oldIconLines
            val titles = reviewedLines(editor, reviewed, newSide)
            val byLine = grouped.mapNotNull { target -> (if (newSide) target.newRange else target.oldRange)?.let { it to target } }
                .groupBy { (range, _) -> lineOf(editor, range) }
            for ((line, onLine) in byLine) {
                if (addRelationships(editor, onLine.first().first, merged(onLine.map { it.second }), newSide, titles[line])) icons += line
            }
            for (target in targets) {
                val line = lineOf(editor, if (newSide) target.newRange else target.oldRange)
                val icon = line !in icons
                if (add(two, target, newSide, icon, titles[line]) && icon) icons += line
            }
        }
    }

    /** The lines of each editor with an icon, which then get no other one (outline/54 R13, R14). */
    internal val oldIconLines = HashSet<Int>()
    internal val newIconLines = HashSet<Int>()

    /** The title of the first reviewed declaration that starts on each line of [editor]. */
    private fun reviewedLines(editor: Editor, reviewed: List<ReviewedTarget>, newSide: Boolean): Map<Int, String> {
        val titles = HashMap<Int, String>()
        for (target in reviewed) {
            val range = (if (newSide) target.newRange else target.oldRange) ?: continue
            val start = ReviewedFades.firstOffset(editor.document, range) ?: continue
            titles.putIfAbsent(editor.document.getLineNumber(start), target.title)
        }
        return titles
    }

    private fun lineOf(editor: Editor, range: TextRange): Int =
        editor.document.getLineNumber(range.start.coerceIn(0, editor.document.textLength))

    /** One target for the declarations that start on one line, each relationship listed once (outline/54 R13). */
    private fun merged(targets: List<RelationshipTarget>): RelationshipTarget {
        val first = targets.first()
        if (targets.size == 1) return first
        return RelationshipTarget(first.oldRange, first.newRange, targets.flatMap { it.rows }.distinctBy { row -> row.title to row.path.steps.map { it.kind to it.title } })
    }

    fun clear() {
        oldIconLines.clear()
        newIconLines.clear()
        highlighters.forEach { it.dispose() }
        highlighters.clear()
        relationships.forEach { it.dispose() }
        relationships.clear()
    }

    /** The highlighters in place, for tests. */
    internal val shown: List<RangeHighlighter> get() = highlighters.toList()

    /** The relationship markers in place, for tests. */
    internal val shownRelationships: List<RangeHighlighter> get() = relationships.toList()

    /** A highlighter without text attributes over the lines of [range], or null when the range is empty in [editor]. */
    private fun addHighlighter(editor: Editor, range: TextRange): RangeHighlighter? {
        val start = range.start.coerceIn(0, editor.document.textLength)
        val end = range.end.coerceIn(start, editor.document.textLength)
        if (start == end) return null
        return editor.markupModel.addRangeHighlighter(
            start,
            end,
            HighlighterLayer.ADDITIONAL_SYNTAX,
            null,
            HighlighterTargetArea.LINES_IN_RANGE,
        )
    }

    /** Adds the relationship marker of [target] and says whether it is there, as an empty range has none. */
    private fun addRelationships(editor: Editor, range: TextRange, target: RelationshipTarget, newSide: Boolean, reviewed: String?): Boolean {
        val highlighter = addHighlighter(editor, range) ?: return false
        highlighter.gutterIconRenderer = RelationshipGutterIcon(
            target, newSide, onClick, { rows, e, chosen -> chooser(rows, e, chosen) }, { link, e -> crossFile(link, e) }, reviewed,
        )
        relationships += highlighter
        return true
    }

    /** Adds the marks of a moved declaration on one side, with its [icon] or only the scrollbar mark; false when it has none. */
    private fun add(two: TwosideTextDiffViewer, target: MovedTarget, newSide: Boolean, icon: Boolean, reviewed: String?): Boolean {
        val editor = if (newSide) two.editor2 else two.editor1
        val otherEditor = if (newSide) two.editor1 else two.editor2
        val otherRange = if (newSide) target.oldRange else target.newRange
        val highlighter = addHighlighter(editor, if (newSide) target.newRange else target.oldRange) ?: return false
        val otherLine = otherEditor.document.getLineNumber(otherRange.start.coerceIn(0, otherEditor.document.textLength)) + 1
        val tooltip = if (newSide) "${target.title}: Moved from line $otherLine" else "${target.title}: Moved to line $otherLine"
        if (icon) highlighter.gutterIconRenderer = MovedCodeGutterIcon(target, newSide, tooltip, onClick, reviewed)
        highlighter.setErrorStripeMarkColor(MarkerColors.movedMark(editor.colorsScheme))
        highlighter.isThinErrorStripeMark = true
        highlighter.errorStripeTooltip = tooltip
        highlighters += highlighter
        return true
    }

    companion object {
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
