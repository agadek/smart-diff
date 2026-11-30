package io.github.agadek.smartdiff.ui

/**
 * The order "Next Change", "Previous Change" and "Mark Reviewed and Go to Next Unreviewed" step through the outline's
 * rows in (outline/16). It works on the rows the tree shows, depth first, and knows no viewer.
 */
internal object ReviewNavigation {

    /** One row of the shown tree and whether the actions stop at it (R5, R11). */
    class Row(val item: OutlineItem, val isChange: Boolean)

    /** [items] and everything under them, depth first; a relationship row's usages and evidence are not changes (R11). */
    fun rows(items: List<OutlineItem>): List<Row> = buildList {
        fun visit(item: OutlineItem) {
            add(row(item))
            item.children.forEach(::visit)
        }
        items.forEach(::visit)
    }

    fun row(item: OutlineItem): Row = Row(item, isChange(item))

    private fun isChange(item: OutlineItem): Boolean =
        !item.isGroup && !item.isContainerOnly && item.kind != ItemKind.EVIDENCE && item.kind != ItemKind.USAGE

    /** The index of the first change row below [from] that is [wanted], or null. Null [from] starts before the first row. */
    fun next(rows: List<Row>, from: Int?, wanted: (OutlineItem) -> Boolean = { true }): Int? =
        ((from ?: -1) + 1 until rows.size).firstOrNull { rows[it].isChange && wanted(rows[it].item) }

    /** The index of the last change row above [from] that is [wanted], or null. Null [from] starts after the last row. */
    fun previous(rows: List<Row>, from: Int?, wanted: (OutlineItem) -> Boolean = { true }): Int? =
        ((from ?: rows.size) - 1 downTo 0).firstOrNull { rows[it].isChange && wanted(rows[it].item) }

    /**
     * The index of the next [unreviewed] change row below [from], continuing once from the top (R3), or null when none is
     * left (R4). [rows] are those shown before the selected row was marked, so its place stays known when Hide Reviewed
     * takes it out of the tree (R17).
     */
    fun nextUnreviewed(rows: List<Row>, from: Int?, unreviewed: (OutlineItem) -> Boolean): Int? =
        next(rows, from, unreviewed) ?: next(rows, null) { unreviewed(it) }?.takeIf { it != from }

    /** The row of [rows] that shows what [item] showed in another build of the tree, or null when it is not there. */
    fun find(rows: List<Row>, item: OutlineItem): Int? =
        rows.indices.firstOrNull { rows[it].item === item }
            ?: rows.indices.firstOrNull { same(rows[it].item, item) }

    /** Titles are not unique in a file, so the ranges tell two rows apart too. */
    private fun same(a: OutlineItem, b: OutlineItem): Boolean =
        a.kind == b.kind && a.title == b.title && a.node === b.node && a.oldRange == b.oldRange && a.newRange == b.newRange &&
            a.frames == b.frames
}
