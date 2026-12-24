package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import io.github.agadek.smartdiff.engine.api.TextRange
import javax.swing.Icon

/** One reviewed row to fade in both editors: its range on each side, null where it has none (outline/37 R2). */
data class ReviewedTarget(val oldRange: TextRange?, val newRange: TextRange?, val title: String)

/**
 * Reviewed declarations drawn faded in both editors of a two-sided diff (outline/37): their text in the editor's grey,
 * over the diff's own colours, and a check mark in the gutter at their first line, unless another marker is there. Only the highlighters added here
 * change; a viewer that is not a two-sided text diff gets none.
 */
internal class ReviewedFades(private val viewer: FrameDiffTool.DiffViewer) {

    private val highlighters = mutableListOf<RangeHighlighter>()

    /**
     * Replaces the fades with those of [targets] (R2 to R5). The lines in [oldIcons] and [newIcons] have a moved or
     * relationship marker, which says `reviewed` itself, so they get no check mark (outline/54 R14).
     */
    fun show(targets: List<ReviewedTarget>, oldIcons: Set<Int> = emptySet(), newIcons: Set<Int> = emptySet()) {
        clear()
        val two = viewer as? TwosideTextDiffViewer ?: return
        val oldLines = oldIcons.toHashSet()
        val newLines = newIcons.toHashSet()
        for (target in targets) {
            target.oldRange?.let { add(two.editor1, it, target.title, oldLines) }
            target.newRange?.let { add(two.editor2, it, target.title, newLines) }
        }
    }

    fun clear() {
        highlighters.forEach { it.dispose() }
        highlighters.clear()
    }

    /** The highlighters in place, for tests. */
    internal val shown: List<RangeHighlighter> get() = highlighters.filter { it.isValid }

    private fun add(editor: Editor, range: TextRange, title: String, icons: MutableSet<Int>) {
        val start = firstOffset(editor.document, range) ?: return
        val end = range.end.coerceIn(start, editor.document.textLength)
        val highlighter = editor.markupModel.addRangeHighlighter(
            MarkerColors.REVIEWED,
            start,
            end,
            LAYER,
            HighlighterTargetArea.EXACT_RANGE,
        )
        // outline/54 R13: one icon on a line.
        if (icons.add(editor.document.getLineNumber(start))) highlighter.gutterIconRenderer = ReviewedGutterIcon(title)
        highlighters += highlighter
    }

    /** The check mark at a reviewed declaration's first line (R3). */
    internal class ReviewedGutterIcon(private val title: String) : GutterIconRenderer() {
        override fun getIcon(): Icon = AllIcons.Actions.Checked
        override fun getAlignment(): Alignment = Alignment.RIGHT
        override fun getTooltipText(): String = tooltip(title)
        override fun isNavigateAction(): Boolean = false
        override fun equals(other: Any?): Boolean = other is ReviewedGutterIcon && other.title == title
        override fun hashCode(): Int = title.hashCode()
    }

    companion object {
        /** Above syntax and diff highlights, below the selection, so a selection still shows (R2). */
        const val LAYER = HighlighterLayer.SELECTION - 1

        private val MARKABLE = setOf(ItemKind.CHANGE, ItemKind.FILE_REGION, ItemKind.CODE_MOVE)

        fun tooltip(title: String): String = "$title: reviewed"

        /** The first offset of [range] in [document] that is not blank, or null when all of it is (R3). */
        fun firstOffset(document: Document, range: TextRange): Int? {
            val start = range.start.coerceIn(0, document.textLength)
            val end = range.end.coerceIn(start, document.textLength)
            val text = document.immutableCharSequence
            return (start until end).firstOrNull { !text[it].isWhitespace() }
        }

        /**
         * The reviewed rows among [items], in the order they are listed: a reviewed change row is taken whole and its
         * children are not visited; groups and rows that are not reviewed are walked into (R2, R4).
         */
        fun targets(items: List<OutlineItem>): List<ReviewedTarget> {
            val targets = mutableListOf<ReviewedTarget>()
            fun visit(level: List<OutlineItem>) {
                for (item in level) {
                    val markable = item.kind in MARKABLE
                    if (markable && item.reviewed && (item.oldRange != null || item.newRange != null)) {
                        targets += ReviewedTarget(item.oldRange, item.newRange, item.title)
                    } else {
                        visit(item.children)
                    }
                }
            }
            visit(items)
            return targets
        }
    }
}
