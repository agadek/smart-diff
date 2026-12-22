package io.github.agadek.smartdiff.ui.merge

import io.github.agadek.smartdiff.engine.api.TextRange

/** Which side's version a resolved conflict's lines hold in the result pane (merge/07-conflict-marks R10, R13). */
enum class ConflictResolution { LEFT, RIGHT, BOTH }

/** Start and end lines, end exclusive. */
data class LineSpan(val start: Int, val end: Int)

/**
 * One conflict of the merge window (merge/07-conflict-marks-details): where it is in the base, each side's lines of it
 * and, once the result pane holds a side's version, its [resolution].
 */
data class MergeConflict(
    val baseRange: TextRange,
    val baseLines: LineSpan = LineSpan(0, 0),
    val leftLines: List<String> = emptyList(),
    val rightLines: List<String> = emptyList(),
    val resolution: ConflictResolution? = null,
)

/** A line fragment between the base (1) and the result (2), as the platform's line comparison gives it. */
data class LineFragmentSpan(val start1: Int, val end1: Int, val start2: Int, val end2: Int) {
    val delta: Int get() = (end2 - start2) - (end1 - start1)
    val isInsertion: Boolean get() = start1 == end1
}

/**
 * Finds a conflict's lines in the result pane and tells which side they hold (merge/07-conflict-marks R10, R11). Plain
 * Kotlin over the base-to-result line fragments, so it is testable without an IDE.
 */
object ConflictResolutions {

    fun resolve(conflict: MergeConflict, fragments: List<LineFragmentSpan>, resultLines: List<String>): ConflictResolution? {
        val s = conflict.baseLines.start
        val e = conflict.baseLines.end
        var before = 0
        var inside = 0
        var touched = false
        for (fragment in fragments) {
            val insertionAtEdge = fragment.isInsertion && (fragment.start1 == s || fragment.start1 == e)
            when {
                insertionAtEdge || (fragment.start1 >= s && fragment.end1 <= e && fragment.start1 < e) -> {
                    inside += fragment.delta
                    touched = true
                }
                fragment.end1 <= s -> before += fragment.delta
                fragment.start1 >= e -> Unit
                // A fragment over the conflict's first or last line and lines outside it: the conflict cannot be found.
                else -> return null
            }
        }
        // No fragment inside: the result still holds the base's lines.
        if (!touched) return null
        val start = s + before
        val end = e + before + inside
        if (start < 0 || end < start || end > resultLines.size) return null
        val lines = resultLines.subList(start, end)
        return when (lines) {
            conflict.leftLines -> ConflictResolution.LEFT
            conflict.rightLines -> ConflictResolution.RIGHT
            conflict.leftLines + conflict.rightLines, conflict.rightLines + conflict.leftLines -> ConflictResolution.BOTH
            else -> null
        }
    }

    /** The lines of [text] without their line breaks; a text ending in a line break has an empty last line, as in the editor. */
    fun lines(text: CharSequence): List<String> = text.toString().split('\n')

    /** The lines [span] of [lines], clamped to them. */
    fun slice(lines: List<String>, span: LineSpan): List<String> {
        val start = span.start.coerceIn(0, lines.size)
        return lines.subList(start, span.end.coerceIn(start, lines.size)).toList()
    }
}
