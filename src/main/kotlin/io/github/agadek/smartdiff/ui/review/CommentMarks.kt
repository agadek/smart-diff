package io.github.agadek.smartdiff.ui.review

import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.ReviewNavigation
import java.util.IdentityHashMap

/**
 * Which outline rows get a comment mark, from the lines of each editor that have a review thread (outline/28 R2 to R4,
 * R8; details §1). Pure: the rows, the lines and each row's line range on each side are given.
 */
internal object CommentMarks {

    enum class Side { OLD, NEW }

    /** A row as the outline shows it, with the children it shows. */
    class Node(val item: OutlineItem, val children: List<Node>)

    /** A row's commented lines on each side, in order. */
    class Lines(val old: List<Int>, val new: List<Int>) {
        val count: Int get() = old.size + new.size

        /** The line R11 brings into view: the first on the new side, or else the first on the old side. */
        val first: Pair<Side, Int>
            get() = new.firstOrNull()?.let { Side.NEW to it } ?: (Side.OLD to old.first())
    }

    /**
     * The marks of one outline: the commented lines of each marked row, by identity; the number of commented lines in the
     * file; and how many of them are on no shown change row (R8).
     */
    class Result(val rows: Map<OutlineItem, Lines>, val total: Int, val outside: Int) {
        fun count(item: OutlineItem): Int = rows[item]?.count ?: 0

        companion object {
            val EMPTY = Result(emptyMap(), 0, 0)
        }
    }

    /**
     * Gives each line of [oldLines] and [newLines] to the innermost change row whose range on that side contains it
     * (R3); a container shown only for its children, a group and a usage or evidence row are passed over (R4).
     * [range] answers a row's 0-based line range on a side, or null when the row is not on that side.
     */
    fun count(
        roots: List<Node>,
        oldLines: Set<Int>,
        newLines: Set<Int>,
        range: (OutlineItem, Side) -> IntRange?,
    ): Result {
        if (oldLines.isEmpty() && newLines.isEmpty()) return Result.EMPTY
        val old = IdentityHashMap<OutlineItem, MutableList<Int>>()
        val new = IdentityHashMap<OutlineItem, MutableList<Int>>()
        var outside = 0
        fun assign(lines: Set<Int>, side: Side, into: IdentityHashMap<OutlineItem, MutableList<Int>>) {
            for (line in lines.sorted()) {
                val row = roots.firstNotNullOfOrNull { innermost(it, side, line, range) }
                if (row == null) outside++ else into.getOrPut(row) { mutableListOf() } += line
            }
        }
        assign(oldLines, Side.OLD, old)
        assign(newLines, Side.NEW, new)
        val rows = IdentityHashMap<OutlineItem, Lines>()
        (old.keys + new.keys).forEach { rows[it] = Lines(old[it].orEmpty(), new[it].orEmpty()) }
        return Result(rows, oldLines.size + newLines.size, outside)
    }

    private fun innermost(node: Node, side: Side, line: Int, range: (OutlineItem, Side) -> IntRange?): OutlineItem? {
        node.children.firstNotNullOfOrNull { innermost(it, side, line, range) }?.let { return it }
        if (!ReviewNavigation.row(node.item).isChange) return null
        return node.item.takeIf { range(it, side)?.contains(line) == true }
    }

    /** What the mark's tooltip and the row's accessible name say (R5). */
    fun text(count: Int): String = if (count == 1) "Review comments on 1 line" else "Review comments on $count lines"

    /** The status line's part (R8), or null while no line of the file has a review thread. */
    fun statusText(result: Result): String? {
        if (result.total == 0) return null
        val lines = if (result.total == 1) "Comments on 1 line" else "Comments on ${result.total} lines"
        return if (result.outside > 0) "$lines, ${result.outside} outside the outline" else lines
    }
}
