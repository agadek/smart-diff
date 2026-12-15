package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.FoldRegion
import com.intellij.openapi.util.Key
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange

/** One foldable declaration: its range and name on each side, null where it has none, and its labels (outline/25 R5, R10). */
data class FoldTarget(
    val oldRange: TextRange?,
    val newRange: TextRange?,
    val labels: String,
    val oldName: String? = null,
    val newName: String? = null,
    /** Whether this is an import block of an import-only change, folded below its first line (outline/25 R21, R22). */
    val imports: Boolean = false,
)

/** The lines a fold hides: from [start], the first hidden line's text after its indentation, to [end], the last line's end (R8). */
data class FoldSpan(val start: Int, val end: Int, val lines: Int)

/** The "Fold Quiet Declarations in Code" state of one diff window, shared by the viewers it shows one after another (R3). */
internal object QuietFoldsChoice {
    val FOLD: Key<Boolean> = Key.create("smartdiff.fold.quiet.declarations")
}

/**
 * The folds of the foldable declarations in both editors (outline/25). Only the regions added here are changed: the
 * diff's own folds and the reviewer's folds stay as they are. A viewer that is not a two-sided text diff gets none.
 */
internal class QuietFolds(private val viewer: FrameDiffTool.DiffViewer) {

    private val regions = mutableListOf<FoldRegion>()

    /**
     * Replaces the folds with those of [targets]. A fold already in place with the same offsets stays, open or closed
     * (R12); a new one is added closed, unless it would overlap another fold without containing it (R13).
     */
    fun show(targets: List<FoldTarget>) {
        val two = viewer as? TwosideTextDiffViewer ?: return clear()
        val old = targets.mapNotNull { target -> target.oldRange?.let { Wanted(it, target.oldName, target.labels, target.imports) } }
        val new = targets.mapNotNull { target -> target.newRange?.let { Wanted(it, target.newName, target.labels, target.imports) } }
        regions.removeAll { !it.isValid }
        sync(two.editor1, old)
        sync(two.editor2, new)
    }

    fun clear() {
        val byEditor = regions.filter { it.isValid }.groupBy { it.editor }
        regions.clear()
        for ((editor, own) in byEditor) {
            editor.foldingModel.runBatchFoldingOperation { own.forEach(editor.foldingModel::removeFoldRegion) }
        }
    }

    /** The folds in place, for tests. */
    internal val shown: List<FoldRegion> get() = regions.filter { it.isValid }

    private data class Wanted(val range: TextRange, val name: String?, val labels: String, val imports: Boolean)

    private fun sync(editor: Editor, folds: List<Wanted>) {
        val text = editor.document.immutableCharSequence
        val wanted = LinkedHashMap<Pair<Int, Int>, String>()
        for ((range, name, labels, imports) in folds) {
            val span = (if (imports) importSpan(text, range) else span(text, range, name)) ?: continue
            wanted.putIfAbsent(span.start to span.end, placeholder(labels, span.lines))
        }
        val own = regions.filter { it.editor === editor }
        val model = editor.foldingModel
        model.runBatchFoldingOperation {
            for (region in own) {
                val key = region.startOffset to region.endOffset
                if (wanted[key] == region.placeholderText) {
                    wanted.remove(key)
                } else {
                    model.removeFoldRegion(region)
                    regions.remove(region)
                }
            }
            for ((key, placeholder) in wanted) {
                val region = model.addFoldRegion(key.first, key.second, placeholder) ?: continue
                region.isExpanded = false
                regions += region
            }
        }
    }

    companion object {
        /** The labels that leave a declaration foldable (R5). */
        val FOLDABLE_TAGS: Set<Tag> = setOf(Tag.MOVED, Tag.FORMATTING_ONLY, Tag.COMMENT_ONLY, Tag.REWRITE_ONLY, Tag.RENAME_CANDIDATE)

        /**
         * The foldable declarations among [items], children included, in the order the rows are listed; inside a
         * foldable declaration no other is taken (R5, R11).
         */
        fun targets(items: List<OutlineItem>): List<FoldTarget> {
            val targets = mutableListOf<FoldTarget>()
            fun visit(level: List<OutlineItem>) {
                for (item in level) {
                    if (foldable(item)) {
                        val node = item.node
                        val newName = (node?.subject as? Subject.Declaration)?.name
                        val oldName = (node?.renamedFrom as? Subject.Declaration)?.name ?: newName
                        targets += FoldTarget(item.oldRange, item.newRange, item.tags.joinToString(", ") { it.text }, oldName, newName)
                    } else {
                        visit(item.children)
                    }
                }
            }
            visit(items)
            return targets
        }

        /** The labels of an import fold's placeholder (outline/25 R24). */
        const val IMPORTS_ONLY = "imports only"

        /**
         * The import blocks of an import-only change of [fileRegion], one target per block and side; none for a change
         * that is not import-only or a result without a file region (outline/25 R17 to R21).
         */
        fun importTargets(fileRegion: ChangeNode?): List<FoldTarget> =
            fileRegion?.importOnlyBlocks.orEmpty().map { FoldTarget(it.old, it.new, IMPORTS_ONLY, imports = true) }

        /** A declaration row with at least one label, all foldable, and nothing under it with another label (R5). */
        fun foldable(item: OutlineItem): Boolean =
            item.kind == ItemKind.CHANGE && item.tags.isNotEmpty() && (item.oldRange != null || item.newRange != null) && quiet(item)

        private fun quiet(item: OutlineItem): Boolean =
            (item.kind == ItemKind.CHANGE || item.kind == ItemKind.FILE_REGION) &&
                item.tags.all { it in FOLDABLE_TAGS } && item.children.all(::quiet)

        /**
         * The lines of [range] in [text] after the header line, the line with [name] outside comments as for code
         * labels (outline/24 R5); null when fewer than two lines follow it (R8, R9). Trailing blank text of the range
         * is not counted.
         */
        fun span(text: CharSequence, range: TextRange, name: String?): FoldSpan? {
            val start = range.start.coerceIn(0, text.length)
            var end = range.end.coerceIn(start, text.length)
            while (end > start && text[end - 1].isWhitespace()) end--
            if (end <= start) return null
            val header = CodeLabels.headerOffset(text, TextRange(start, end), name).coerceIn(start, end)
            val headerEnd = lineEnd(text, header)
            if (headerEnd >= end) return null
            return hiddenAfter(text, headerEnd, end)
        }

        /**
         * The lines of an import block [range] after its first line; null when fewer than two lines follow it
         * (outline/25 R22, R23). Blank text at either end of the range is not counted.
         */
        fun importSpan(text: CharSequence, range: TextRange): FoldSpan? {
            var start = range.start.coerceIn(0, text.length)
            while (start < text.length && text[start].isWhitespace()) start++
            var end = range.end.coerceIn(start, text.length)
            while (end > start && text[end - 1].isWhitespace()) end--
            if (end <= start) return null
            val firstEnd = lineEnd(text, start)
            if (firstEnd >= end) return null
            return hiddenAfter(text, firstEnd, end)
        }

        /** The span from the line after the line that ends at [headerEnd] to the end of the line of [end] - 1. */
        private fun hiddenAfter(text: CharSequence, headerEnd: Int, end: Int): FoldSpan? {
            val lastEnd = lineEnd(text, end - 1)
            val lines = (headerEnd until lastEnd).count { text[it] == '\n' }
            if (lines < 2) return null
            var first = headerEnd + 1
            val firstEnd = lineEnd(text, first)
            while (first < firstEnd && (text[first] == ' ' || text[first] == '\t')) first++
            if (first >= lastEnd) return null
            return FoldSpan(first, lastEnd, lines)
        }

        /** The placeholder: the row's labels and the number of hidden lines, such as `… moved, 14 lines` (R10). */
        fun placeholder(labels: String, lines: Int): String = "… $labels, $lines lines"

        private fun lineEnd(text: CharSequence, offset: Int): Int {
            var i = offset
            while (i < text.length && text[i] != '\n') i++
            return i
        }
    }
}
