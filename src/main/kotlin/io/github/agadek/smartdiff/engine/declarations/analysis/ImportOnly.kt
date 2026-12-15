package io.github.agadek.smartdiff.engine.declarations.analysis

import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * Whether a file region change only touches imports (outline/25 R17 to R20). A pure function over the changed runs and
 * the import blocks, so other features can reuse it.
 */
internal object ImportOnly {

    /**
     * The blocks that hold a changed run, old side as `old` and new side as `new`, or an empty list when the change is
     * not import-only: the token comparison did not run ([runs] is null), found no run, or a run on a side lies
     * outside every block of that side (R17, R20). A block that holds no run is not listed. A side of a run that
     * [oldBlank] or [newBlank] says is only whitespace is left out: the comparison can put a blank line next to the
     * imports or anywhere else, and whitespace is no change of code (R17).
     */
    fun blocks(
        runs: List<RangePair>?,
        oldBlocks: List<TextRange>,
        newBlocks: List<TextRange>,
        oldBlank: (TextRange) -> Boolean = { false },
        newBlank: (TextRange) -> Boolean = { false },
    ): List<RangePair> {
        if (runs.isNullOrEmpty()) return emptyList()
        val oldHit = LinkedHashSet<TextRange>()
        val newHit = LinkedHashSet<TextRange>()
        for (run in runs) {
            run.old?.takeUnless(oldBlank)?.let { range ->
                oldBlocks.firstOrNull { it.contains(range) }?.let(oldHit::add) ?: return emptyList()
            }
            run.new?.takeUnless(newBlank)?.let { range ->
                newBlocks.firstOrNull { it.contains(range) }?.let(newHit::add) ?: return emptyList()
            }
        }
        if (oldHit.isEmpty() && newHit.isEmpty()) return emptyList()
        return oldBlocks.filter { it in oldHit }.map { RangePair(it, null) } +
            newBlocks.filter { it in newHit }.map { RangePair(null, it) }
    }

    private fun TextRange.contains(other: TextRange): Boolean = other.start >= start && other.end <= end
}
