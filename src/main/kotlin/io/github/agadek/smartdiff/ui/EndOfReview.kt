package io.github.agadek.smartdiff.ui

/**
 * What the end-of-review panel says (outline/40): how many of the file's changes are reviewed, how many are flagged for
 * later and how many review threads are unresolved, an optional note such as "Passed 2 reviewed files", whether
 * "Copy Structural Summary" can run, and the unreviewed changes the outline hides (outline/53 R7).
 */
internal data class EndOfReview(
    val reviewed: Int,
    val total: Int,
    val later: Int,
    val unresolved: Int,
    val canCopy: Boolean,
    val note: String? = null,
    val hidden: HiddenChanges = HiddenChanges.NONE,
    /**
     * The whole change set's line (outline/55 R6, R7): `Pull request reviewed: all 130 changes in 15 files` in place of
     * the file's count once every change of the set is reviewed, otherwise `Pull request: 120 of 130 changes reviewed`
     * after it; null when the diff is not opened from a change set.
     */
    val changeSet: String? = null,
    /** Whether [changeSet] says the whole set is reviewed, so it takes the file's count's place. */
    val changeSetDone: Boolean = false,
) {
    /**
     * `All 7 changes reviewed`, or `5 of 7 changes reviewed` while some are flagged for later (outline/40 R3), or
     * `All shown changes reviewed` while hidden ones are left (outline/53 R7).
     */
    val title: String
        get() {
            val counted = when {
                hidden.count > 0 && later == 0 -> "All shown changes reviewed"
                later > 0 -> "$reviewed of $total ${changes(total)} reviewed"
                total == 1 -> "The only change is reviewed"
                else -> "All $total changes reviewed"
            }
            if (changeSetDone && changeSet != null && hidden.count == 0 && later == 0) return listOfNotNull(note, changeSet).joinToString(". ")
            return listOfNotNull(note, counted, changeSet).joinToString(". ")
        }

    companion object {
        fun laterText(later: Int): String = "$later to review later:"

        fun unresolvedText(unresolved: Int): String =
            "$unresolved unresolved ${if (unresolved == 1) "comment" else "comments"}:"

        /** The links after the hidden changes (outline/53 R7). */
        fun showThemText(hidden: Int): String = if (hidden == 1) "Show It" else "Show Them"

        fun markThemText(hidden: Int): String = if (hidden == 1) "Mark It Reviewed" else "Mark Them Reviewed"

        private fun changes(n: Int): String = if (n == 1) "change" else "changes"
    }
}

/**
 * The changes no shown row stands for that are neither reviewed nor flagged for later (outline/53 R7). [kinds] has the
 * label of each, such as `formatting-only`; [canShow] says whether a filter or the find field hides them.
 */
internal data class HiddenChanges(val kinds: List<String>, val canShow: Boolean) {
    val count: Int get() = kinds.size

    /** `6 formatting-only changes are hidden and not reviewed`, or with several kinds how many there are of each. */
    val text: String
        get() {
            val counts = kinds.groupingBy { it }.eachCount()
            val kind = counts.keys.singleOrNull()?.let { "$it " }.orEmpty()
            val sentence = "$count $kind${if (count == 1) "change is" else "changes are"} hidden and not reviewed"
            return if (counts.size > 1) sentence + counts.entries.joinToString(", ", ": ") { "${it.value} ${it.key}" } else sentence
        }

    companion object {
        val NONE = HiddenChanges(emptyList(), canShow = false)
    }
}
