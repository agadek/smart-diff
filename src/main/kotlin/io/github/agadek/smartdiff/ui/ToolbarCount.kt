package io.github.agadek.smartdiff.ui

/**
 * What the SMART Diff viewer's toolbar counts while the outline has changes (outline/46 R2): the outline's [changes],
 * the [reviewed] ones among them, counted as the outline's summary counts them.
 */
data class ToolbarCount(
    val changes: Int,
    val reviewed: Int,
    /** The change set's part, such as `File 4 of 15 · 52/130 reviewed in all` (outline/55 R2); null outside a change set. */
    val changeSet: String? = null,
    /** Its tooltip, while the set's counts leave files out (outline/55 R4). */
    val changeSetTooltip: String? = null,
) {

    /** `13 changes · 2/13 reviewed`; the reviewed part only while one is reviewed, as in the summary (outline/46 R2). */
    val text: String
        get() = listOfNotNull(
            plural(changes, "change"),
            "$reviewed/$changes reviewed".takeIf { reviewed > 0 },
        ).joinToString(OutlineModel.SUMMARY_SEPARATOR) + changeSet?.let { "$CHANGE_SET_SEPARATOR$it" }.orEmpty()

    companion object {
        /** Between the file's count and the change set's part (outline/55 R2). */
        const val CHANGE_SET_SEPARATOR = "  |  "

        fun plural(n: Int, noun: String): String = if (n == 1) "1 $noun" else "$n ${noun}s"

        /**
         * What the count counts and what the arrows next to it do, which step through the differences of the text, not
         * through these changes (outline/46 R7). The shortcuts are left out while the actions have none.
         */
        fun tooltip(nextShortcut: String, previousShortcut: String): String {
            val next = if (nextShortcut.isEmpty()) "Next Change" else "Next Change ($nextShortcut)"
            val previous = if (previousShortcut.isEmpty()) "Previous Change" else "Previous Change ($previousShortcut)"
            return "The changes the outline lists. $next and $previous step through them; the toolbar's arrows step through the differences in the text."
        }
    }
}
