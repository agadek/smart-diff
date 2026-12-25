package io.github.agadek.smartdiff.ui.merge

/** The conflict blocks left in the project's other conflicted files when the merge window opened (merge/09 R7). */
data class OtherConflicts(val conflicts: Int, val files: Int)

/**
 * How the review keys step through the merge outline's conflicting rows, and the header line that counts them
 * (merge/09-step-through-conflicts R1 to R4, R6, R7). Plain Kotlin over the shown rows, so it is testable without an IDE.
 */
object MergeConflictSteps {

    /** The rows that hold a conflict, depth first in the outline's order. */
    fun rows(items: List<MergeOutlineItem>): List<MergeOutlineItem> = items.flatMap { item ->
        val here = if (!item.isGroup && item.conflict != null) listOf(item) else emptyList()
        here + rows(item.children)
    }

    /** The next row (or previous, when not [forward]) after [selected]; the first or last when none is selected; null at an end (R1, R2). */
    fun step(rows: List<MergeOutlineItem>, selected: MergeOutlineItem?, forward: Boolean): MergeOutlineItem? {
        if (rows.isEmpty()) return null
        val index = selected?.let(rows::indexOf) ?: -1
        if (index < 0) return if (forward) rows.first() else rows.last()
        return rows.getOrNull(if (forward) index + 1 else index - 1)
    }

    /** The first row after [selected] whose conflict is not resolved, starting again at the top; null when none is left (R3, R4). */
    fun nextUnresolved(rows: List<MergeOutlineItem>, selected: MergeOutlineItem?): MergeOutlineItem? {
        val start = selected?.let(rows::indexOf) ?: -1
        val ordered = rows.drop(start + 1) + rows.take(start + 1)
        return ordered.firstOrNull { it.conflict?.resolved == false && it != selected }
    }

    /** The header line (R6, R7), or null while no row holds a conflict. */
    fun status(rows: List<MergeOutlineItem>, selected: MergeOutlineItem?, others: OtherConflicts?): String? {
        if (rows.isEmpty()) return null
        val index = selected?.let(rows::indexOf) ?: -1
        val here = if (index >= 0) {
            "Conflict ${index + 1} of ${rows.size} in this file"
        } else {
            (if (rows.size == 1) "1 conflict" else "${rows.size} conflicts") + " in this file"
        }
        val elsewhere = others?.takeIf { it.files > 0 && it.conflicts > 0 }?.let {
            " · ${it.conflicts} left in ${it.files} other ${if (it.files == 1) "file" else "files"}"
        }
        return here + elsewhere.orEmpty()
    }

    /** The key hints under the rows while the keys are on (R8). */
    const val KEY_HINTS = "J K next or previous conflict · Space next unresolved"
}
