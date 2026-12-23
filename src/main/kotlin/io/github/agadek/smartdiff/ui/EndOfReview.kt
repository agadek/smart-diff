package io.github.agadek.smartdiff.ui

/**
 * What the end-of-review panel says (outline/37): how many of the file's changes are reviewed, how many are flagged for
 * later and how many review threads are unresolved, an optional note such as "Passed 2 reviewed files", and whether
 * "Copy Structural Summary" can run.
 */
internal data class EndOfReview(
    val reviewed: Int,
    val total: Int,
    val later: Int,
    val unresolved: Int,
    val canCopy: Boolean,
    val note: String? = null,
) {
    /** `All 7 changes reviewed`, or `5 of 7 changes reviewed` while some are flagged for later (outline/37 R3). */
    val title: String
        get() {
            val counted = when {
                later > 0 -> "$reviewed of $total ${changes(total)} reviewed"
                total == 1 -> "The only change is reviewed"
                else -> "All $total changes reviewed"
            }
            return listOfNotNull(note, counted).joinToString(". ")
        }

    companion object {
        fun laterText(later: Int): String = "$later flagged for later:"

        fun unresolvedText(unresolved: Int): String =
            "$unresolved unresolved ${if (unresolved == 1) "comment" else "comments"}:"

        private fun changes(n: Int): String = if (n == 1) "change" else "changes"
    }
}
