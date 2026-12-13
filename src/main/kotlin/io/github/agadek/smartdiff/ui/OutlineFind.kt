package io.github.agadek.smartdiff.ui

import com.intellij.ui.SpeedSearchComparator

/** Finding rows of the outline by their text (outline/18); a filter over the rows shown, which it never changes. */
internal object OutlineFind {

    /** What the find field looks for, matched as the platform's speed search does: without case, and by camel-case initials. */
    class Query private constructor(private val pattern: String) {
        // A match may start anywhere in the text. The flag for camel case would split the text typed, not match initials.
        private val comparator = SpeedSearchComparator(false)

        /** The parts of [text] that match, or none when it does not match (R6). */
        fun ranges(text: String): List<IntRange> =
            comparator.matchingFragments(pattern, text)?.filter { it.length > 0 }?.map { it.startOffset until it.endOffset }.orEmpty()

        private fun matches(text: String): Boolean = comparator.matchingFragments(pattern, text) != null

        /** Whether the title or one of the labels [item] is drawn with matches (R4). */
        fun matches(item: OutlineItem, quiet: Boolean): Boolean =
            matches(SignatureTitles.shown(item)) || rowLabelTexts(item, quiet).any(::matches)

        companion object {
            /** The query of the field's [text], or null when it is blank and every row stays. */
            fun of(text: String): Query? = text.trim().takeIf { it.isNotEmpty() }?.let(::Query)
        }
    }

    /** A row that stays: one that [matches], or one above such a row. [item] is the row itself, with all its children. */
    class Row(val item: OutlineItem, val matches: Boolean, val children: List<Row>)

    /** The rows of [items] that match [query] and the rows above them; every row matches a null query. */
    fun filter(items: List<OutlineItem>, query: Query?, quiet: Boolean): List<Row> = items.mapNotNull { item ->
        val children = filter(item.children, query, quiet)
        val matches = query == null || query.matches(item, quiet)
        if (matches || children.isNotEmpty()) Row(item, matches, children) else null
    }

    /** How many of [rows] and the rows under them match (R7). */
    fun count(rows: List<Row>): Int = rows.sumOf { (if (it.matches) 1 else 0) + count(it.children) }

    /** The parts of [drawn] that match, where [drawn] is [full] or a shortened form of it: those in their common start. */
    fun drawnRanges(query: Query, full: String, drawn: String): List<IntRange> {
        val ranges = query.ranges(full)
        if (full == drawn) return ranges
        val common = full.commonPrefixWith(drawn).length
        return ranges.filter { it.first < common }.map { it.first..minOf(it.last, common - 1) }
    }
}
