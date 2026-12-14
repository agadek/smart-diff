package io.github.agadek.smartdiff.ui.review

/**
 * Which lines "Comment on This Change" opens the comment editor on (outline/27 R4 to R7, details §3). Pure: lines are
 * 0-based, and a row's lines are those of its range on the side the comment goes to.
 */
internal object CommentTarget {

    /** At most this many lines of a row are tried for R6, so the action's update stays cheap. */
    const val MAX_ROW_LINES = 2_000

    /** One change of the diff, as lines on each side; an end is exclusive, so a side without lines has start == end. */
    data class Fragment(val start: Int, val end: Int)

    /**
     * The line ranges to try, in order: the lines of the first change in [rowLines] (R4), each of them alone (R5), then
     * each line of [rowLines] (R6), without repeats. [fragments] are the diff's changes on the comment's side, in order.
     */
    fun candidates(rowLines: IntRange, fragments: List<Fragment>): List<IntRange> {
        if (rowLines.isEmpty()) return emptyList()
        val result = LinkedHashSet<IntRange>()
        firstChange(rowLines, fragments)?.let { change ->
            if (change.first != change.last) result += change
            for (line in change) result += line..line
        }
        val last = minOf(rowLines.last, rowLines.first + MAX_ROW_LINES - 1)
        for (line in rowLines.first..last) result += line..line
        return result.toList()
    }

    /** The first candidate that [accepts] takes, or null when it takes none (R7). */
    fun pick(candidates: List<IntRange>, accepts: (IntRange) -> Boolean): IntRange? = candidates.firstOrNull(accepts)

    /**
     * The lines of the first fragment that meets [rowLines], cut to them; a fragment without lines on this side, a
     * deletion seen from the other side, gives the line after it, or the row's last line when it is at the row's end.
     */
    internal fun firstChange(rowLines: IntRange, fragments: List<Fragment>): IntRange? {
        for (fragment in fragments) {
            if (fragment.end > fragment.start) {
                val first = maxOf(fragment.start, rowLines.first)
                val last = minOf(fragment.end - 1, rowLines.last)
                if (first <= last) return first..last
            } else if (fragment.start in rowLines.first..rowLines.last + 1) {
                val line = minOf(fragment.start, rowLines.last)
                return line..line
            }
        }
        return null
    }
}
