package io.github.agadek.smartdiff.ui.review

import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.ReviewNavigation
import java.util.IdentityHashMap

/**
 * Which outline rows get a comment mark, from the lines of each editor that have a review thread (outline/28 R2 to R4,
 * R8; details §1), and with thread details the threads of each row (outline/29 R3, R4, R6 to R8, R12; details §4). Pure:
 * the rows, the lines, the threads and each row's line range on each side are given.
 */
internal object CommentMarks {

    enum class Side { OLD, NEW }

    /** A row as the outline shows it, with the children it shows. */
    class Node(val item: OutlineItem, val children: List<Node>)

    /** A row's commented lines on each side, in order, and with thread details its threads on each side, in line order. */
    class Lines(
        val old: List<Int>,
        val new: List<Int>,
        val oldThreads: List<ReviewThreadInfo> = emptyList(),
        val newThreads: List<ReviewThreadInfo> = emptyList(),
    ) {
        val count: Int get() = old.size + new.size

        /** Every thread of the row, old side first. */
        val threads: List<ReviewThreadInfo> get() = oldThreads + newThreads

        /** The number of the row's unresolved threads (outline/29 R6). */
        val unresolved: Int get() = oldThreads.count { !it.resolved } + newThreads.count { !it.resolved }

        /**
         * The line outline/28 R11 brings into view: the first on the new side, or else the first on the old side; for a
         * row marked only by hidden resolved threads, the first thread's line.
         */
        val first: Pair<Side, Int>?
            get() = new.firstOrNull()?.let { Side.NEW to it } ?: old.firstOrNull()?.let { Side.OLD to it }
                ?: newThreads.firstOrNull()?.let { Side.NEW to it.line } ?: oldThreads.firstOrNull()?.let { Side.OLD to it.line }

        /** The line outline/29 R14 brings into view: the first with an unresolved thread on the new side, or else on the old side. */
        val firstUnresolved: Pair<Side, Int>?
            get() = newThreads.firstOrNull { !it.resolved }?.let { Side.NEW to it.line }
                ?: oldThreads.firstOrNull { !it.resolved }?.let { Side.OLD to it.line }
    }

    /**
     * The marks of one outline: the commented lines, and with [details] the threads, of each marked row, by identity; the
     * number of commented lines in the file; how many of them are on no shown change row (outline/28 R8); and with
     * [details] the number of unresolved threads in the file, on a shown row or not (outline/29 R12).
     */
    class Result(
        val rows: Map<OutlineItem, Lines>,
        val total: Int,
        val outside: Int,
        val details: Boolean = false,
        val unresolvedTotal: Int = 0,
    ) {
        /** The number the mark shows: the row's threads with [details] (outline/29 R3), otherwise its commented lines. */
        fun count(item: OutlineItem): Int = rows[item]?.let { if (details) it.oldThreads.size + it.newThreads.size else it.count } ?: 0

        /** The row's unresolved threads, 0 without [details] (outline/29 R6). */
        fun unresolved(item: OutlineItem): Int = if (details) rows[item]?.unresolved ?: 0 else 0

        /** Whether any shown row has an unresolved thread. */
        val hasUnresolved: Boolean get() = details && rows.values.any { it.unresolved > 0 }

        companion object {
            val EMPTY = Result(emptyMap(), 0, 0)
        }
    }

    /**
     * Gives each line of [oldLines] and [newLines] to the innermost change row whose range on that side contains it
     * (outline/28 R3); a container shown only for its children, a group and a usage or evidence row are passed over (R4).
     * With [oldThreads] or [newThreads] given, each thread goes to a row by its line the same way, and a row is marked by
     * its threads instead of its lines, so a row with only hidden resolved threads is marked too (outline/29 R3, R4).
     * [range] answers a row's 0-based line range on a side, or null when the row is not on that side.
     */
    fun count(
        roots: List<Node>,
        oldLines: Set<Int>,
        newLines: Set<Int>,
        oldThreads: List<ReviewThreadInfo>? = null,
        newThreads: List<ReviewThreadInfo>? = null,
        range: (OutlineItem, Side) -> IntRange?,
    ): Result {
        val details = oldThreads != null || newThreads != null
        if (!details && oldLines.isEmpty() && newLines.isEmpty()) return Result.EMPTY
        fun rowAt(side: Side, line: Int): OutlineItem? = roots.firstNotNullOfOrNull { innermost(it, side, line, range) }
        val old = IdentityHashMap<OutlineItem, MutableList<Int>>()
        val new = IdentityHashMap<OutlineItem, MutableList<Int>>()
        var outside = 0
        fun assign(lines: Set<Int>, side: Side, into: IdentityHashMap<OutlineItem, MutableList<Int>>) {
            for (line in lines.sorted()) {
                val row = rowAt(side, line)
                if (row == null) outside++ else into.getOrPut(row) { mutableListOf() } += line
            }
        }
        assign(oldLines, Side.OLD, old)
        assign(newLines, Side.NEW, new)
        val rows = IdentityHashMap<OutlineItem, Lines>()
        if (!details) {
            (old.keys + new.keys).forEach { rows[it] = Lines(old[it].orEmpty(), new[it].orEmpty()) }
            return Result(rows, oldLines.size + newLines.size, outside)
        }
        val oldByRow = IdentityHashMap<OutlineItem, MutableList<ReviewThreadInfo>>()
        val newByRow = IdentityHashMap<OutlineItem, MutableList<ReviewThreadInfo>>()
        fun assignThreads(threads: List<ReviewThreadInfo>, side: Side, into: IdentityHashMap<OutlineItem, MutableList<ReviewThreadInfo>>) {
            for (thread in threads.sortedBy { it.line }) {
                rowAt(side, thread.line)?.let { into.getOrPut(it) { mutableListOf() } += thread }
            }
        }
        assignThreads(oldThreads.orEmpty(), Side.OLD, oldByRow)
        assignThreads(newThreads.orEmpty(), Side.NEW, newByRow)
        (oldByRow.keys + newByRow.keys).forEach {
            rows[it] = Lines(old[it].orEmpty(), new[it].orEmpty(), oldByRow[it].orEmpty(), newByRow[it].orEmpty())
        }
        val unresolved = oldThreads.orEmpty().count { !it.resolved } + newThreads.orEmpty().count { !it.resolved }
        return Result(rows, oldLines.size + newLines.size, outside, details = true, unresolvedTotal = unresolved)
    }

    private fun innermost(node: Node, side: Side, line: Int, range: (OutlineItem, Side) -> IntRange?): OutlineItem? {
        node.children.firstNotNullOfOrNull { innermost(it, side, line, range) }?.let { return it }
        if (!ReviewNavigation.row(node.item).isChange) return null
        return node.item.takeIf { range(it, side)?.contains(line) == true }
    }

    /** What the mark's tooltip and the row's accessible name say (outline/28 R5). */
    fun text(count: Int): String = if (count == 1) "Review comments on 1 line" else "Review comments on $count lines"

    /** What the mark's first tooltip line and the row's accessible name say for [item] (outline/28 R5, outline/29 R8). */
    fun text(result: Result, item: OutlineItem): String =
        if (result.details) ReviewThreadPreview.header(result.count(item), result.unresolved(item)) else text(result.count(item))

    /**
     * The status line's part, `Comments on N lines, K unresolved, M outside the outline`, each optional part left out
     * when its number is 0 (outline/28 R8, outline/29 R12), or null while no line of the file has a review thread.
     */
    fun statusText(result: Result): String? {
        val unresolved = if (result.details) result.unresolvedTotal else 0
        if (result.total == 0 && unresolved == 0) return null
        val lines = when (result.total) {
            0 -> null
            1 -> "Comments on 1 line"
            else -> "Comments on ${result.total} lines"
        }
        return listOfNotNull(
            lines,
            if (unresolved > 0) "$unresolved unresolved" else null,
            if (result.outside > 0) "${result.outside} outside the outline" else null,
        ).joinToString(", ")
    }
}
