package io.github.agadek.smartdiff.ui

/**
 * The order in which a summary's counts are read, shared by the outline's header and the trees' file rows (outline/52 R9,
 * changes-tree/01 R15, R16): behaviour changes first, then the minor ones, folded into one `+N minor` count when there
 * are more than [FOLD_AFTER] counts.
 */
internal object SummaryOrder {

    /** The most counts a summary shows before its minor counts fold into one. */
    const val FOLD_AFTER = 4

    /** The labels of behaviour changes, in the order they are shown. */
    internal val BEHAVIOUR: List<String> = listOf(
        Tag.CHANGED.text, Tag.ADDED.text, Tag.REMOVED.text, Tag.RENAME_CANDIDATE.text, Tag.UNCERTAIN.text, Tag.UNANALYZED.text,
    )

    /** The minor changes that move or rename code, in the order they are shown (changes-tree/17 R2). */
    internal val MOVES: List<String> = listOf(
        OutlineModel.EXTRACTED, OutlineModel.INLINED, Tag.MOVED.text, Tag.RENAMED.text, Tag.USAGES_RENAMED.text,
    )

    /** The minor changes that only change how code looks, in the order they are shown (changes-tree/17 R2). */
    internal val COSMETIC: List<String> = listOf(Tag.FORMATTING_ONLY.text, Tag.COMMENT_ONLY.text, Tag.REWRITE_ONLY.text)

    /** The labels of minor changes, in the order they are shown. */
    private val MINOR: List<String> = MOVES + COSMETIC

    /** The place of [label] in reading order; a label no summary counts, such as `signature changed`, comes last. */
    fun rank(label: String): Int = (BEHAVIOUR + MINOR).indexOf(label).let { if (it < 0) Int.MAX_VALUE else it }

    private val COUNT = Regex("""(\d+) (.+)""")

    /**
     * The count [n] of [label] as a summary shows it, such as `2 changed`. `usages renamed` names the declarations whose
     * usages were renamed, so it reads `1 with usages renamed`, never `1 usages renamed` (declarations/06 R6).
     */
    fun countText(n: Int, label: String): String = if (label == Tag.USAGES_RENAMED.text) "$n with $label" else "$n $label"

    /** The label a count such as `2 changed` or `1 with usages renamed` counts, or null for a part that is no count. */
    fun countedLabel(text: String): String? {
        val label = COUNT.matchEntire(text)?.groupValues?.get(2) ?: return null
        return if (label == "with ${Tag.USAGES_RENAMED.text}") Tag.USAGES_RENAMED.text else label
    }

    /**
     * A summary's parts in reading order: the [behaviour] counts, the [minor] ones, which are the single `+N minor` part
     * when there are many, and the [rest], such as `2 hidden`, as they were.
     */
    data class Ordered(val behaviour: List<SummaryPart>, val minor: List<SummaryPart>, val rest: List<SummaryPart>)

    /** [parts] in reading order; with [fold] off, every minor count is a part of its own. */
    fun order(parts: List<SummaryPart>, fold: Boolean = true): Ordered {
        val labels = parts.associateWith { countedLabel(it.text) }
        val behaviour = parts.filter { labels[it] in BEHAVIOUR }.sortedBy { BEHAVIOUR.indexOf(labels[it]) }
        val minor = parts.filter { labels[it] in MINOR }.sortedBy { MINOR.indexOf(labels[it]) }
        val rest = parts.filter { it !in behaviour && it !in minor }
        if (!fold || minor.isEmpty() || behaviour.size + minor.size <= FOLD_AFTER) return Ordered(behaviour, minor, rest)
        val total = minor.sumOf { COUNT.matchEntire(it.text)!!.groupValues[1].toInt() }
        return Ordered(behaviour, listOf(SummaryPart("+$total minor")), rest)
    }
}
