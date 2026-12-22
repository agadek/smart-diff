package io.github.agadek.smartdiff.ui

/**
 * The optional order that lists rows with a behaviour change before the quieter ones, inside each container
 * (outline/23). It only reorders siblings: no row leaves its container, and rows of the same rank keep their order.
 */
internal object RiskOrder {

    /** The labels that make a row a behaviour change (outline/23 R3); `renamed` is quiet, its usages confirm the pairing. */
    val BEHAVIOUR_TAGS: Set<Tag> = setOf(
        Tag.CHANGED, Tag.SIGNATURE_CHANGED, Tag.ADDED, Tag.REMOVED, Tag.RENAME_CANDIDATE, Tag.UNCERTAIN, Tag.UNANALYZED,
    )

    private const val BEHAVIOUR = 0
    private const val QUIET = 1
    private const val OTHER = 2

    /** [rows] with each list of siblings sorted by rank, at every level (R2, R5 to R8). */
    fun sort(rows: List<OutlineItem>): List<OutlineItem> {
        val sorted = rows.map(::sortChildren)
        val ranked = sorted.sortedBy(::rank)
        return if (ranked.indices.all { ranked[it] === rows[it] }) rows else ranked
    }

    private fun sortChildren(item: OutlineItem): OutlineItem {
        if (item.children.isEmpty()) return item
        val children = sort(item.children)
        if (children === item.children) return item
        return item.withChildren(children)
    }

    /** 0 for a declaration or file region row with a behaviour change, 1 for the other such rows, 2 for any other row. */
    private fun rank(item: OutlineItem): Int = when (item.kind) {
        ItemKind.CHANGE, ItemKind.FILE_REGION -> if (hasBehaviourChange(item)) BEHAVIOUR else QUIET
        else -> OTHER
    }

    /** Whether the row's own labels or the labels of a declaration row under it are a behaviour change (R3, R4). */
    fun hasBehaviourChange(item: OutlineItem): Boolean =
        item.tags.any { it in BEHAVIOUR_TAGS } || item.children.any(::descendantHasBehaviourChange)

    private fun descendantHasBehaviourChange(item: OutlineItem): Boolean = when (item.kind) {
        ItemKind.CHANGE, ItemKind.FILE_REGION -> hasBehaviourChange(item)
        else -> item.children.any(::descendantHasBehaviourChange)
    }
}
