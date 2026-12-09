package io.github.agadek.smartdiff.ui

/**
 * Greedy string tiling of an extraction target's body with a source's old tokens, for extractions across files
 * (relationships/10 R5). The UI may not reach the declaration engine's own detector (package rules), so this is a
 * small copy of its method over plain token hashes, with the thresholds of extraction detection
 * ([EXTRACTION-DETECTION.md] §4.4): runs of at least [MIN_TILE] tokens, [MIN_SHARE] of the body tiled, [MIN_REMOVED]
 * of the tiled source tokens removed, and a span of at most twice the tiled tokens.
 */
internal object CrossFileTiling {

    /** Bodies with fewer tokens match by chance. */
    const val MIN_TOKENS = 10

    /** The shortest run of tokens a tile may have. */
    const val MIN_TILE = 5

    /** The share of the target's body that must be tiled. */
    const val MIN_SHARE = 0.65

    /** The share of the tiled source tokens that must have been removed. */
    const val MIN_REMOVED = 0.75

    /** The work one change set's matching may do; over it, no extraction is linked. */
    const val MAX_WORK = 20_000_000L

    /** What tiling found: the share of the body covered, and the source tokens from [first] to [last], exclusive. */
    class Tiling(val covered: Double, val first: Int, val last: Int)

    /** Counts the work of one change set and checks cancellation as it goes. */
    class Budget(private val limit: Long, private val checkCanceled: () -> Unit = {}) {
        private var spent = 0L

        fun spend(work: Long) {
            spent += work
            checkCanceled()
            if (spent > limit) throw OverBudget()
        }
    }

    class OverBudget : RuntimeException(null, null, false, false)

    /** The tiling of [target] with [source], of which [removed] were deleted; null when it fails a threshold. */
    fun tile(target: IntArray, source: IntArray, removed: BooleanArray, budget: Budget): Tiling? {
        if (target.size < MIN_TOKENS || source.size < MIN_TILE) return null
        val inTarget = BooleanArray(target.size)
        val inSource = BooleanArray(source.size)
        var tiled = 0
        var removedCount = 0
        var first = Int.MAX_VALUE
        var last = 0
        while (true) {
            budget.spend(target.size.toLong() * source.size)
            // The longest free common run, first in the target and then in the source on a tie.
            var bestLength = 0
            var bestI = 0
            var bestJ = 0
            for (i in target.indices) {
                if (inTarget[i]) continue
                for (j in source.indices) {
                    var length = 0
                    while (i + length < target.size && j + length < source.size && !inTarget[i + length] &&
                        !inSource[j + length] && target[i + length] == source[j + length]
                    ) length++
                    if (length > bestLength) { bestLength = length; bestI = i; bestJ = j }
                }
            }
            if (bestLength < MIN_TILE) break
            for (k in 0 until bestLength) {
                inTarget[bestI + k] = true
                inSource[bestJ + k] = true
                if (removed[bestJ + k]) removedCount++
            }
            tiled += bestLength
            first = minOf(first, bestJ)
            last = maxOf(last, bestJ + bestLength)
        }
        if (tiled == 0 || tiled < MIN_SHARE * target.size) return null
        if (removedCount < MIN_REMOVED * tiled) return null
        if (last - first > 2 * tiled) return null
        return Tiling(tiled.toDouble() / target.size, first, last)
    }
}
