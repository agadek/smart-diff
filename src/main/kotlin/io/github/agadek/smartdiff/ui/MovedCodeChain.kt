package io.github.agadek.smartdiff.ui

/**
 * The comparisons of "Compare Moved Code" (relationships/12): one [CrossFileLink] for each cross-file move and
 * extraction, whichever end it was found from, in the change set's order. It knows only links, so it runs without the IDE.
 */
object MovedCodeChain {

    /** What makes two links the two ends of one move or extraction (R9). */
    private data class Key(val kind: CrossFileKind, val removedPath: String, val removedStart: Int, val addedPath: String, val addedStart: Int)

    private fun key(link: CrossFileLink) = Key(
        link.kind,
        link.files[link.removedFile].path, link.removedEnd.range.start,
        link.files[link.addedFile].path, link.addedEnd.range.start,
    )

    /** The removed end's file in the change set, then its place in that file, then the added end's file and place (R10). */
    val ORDER: Comparator<CrossFileLink> =
        compareBy<CrossFileLink>({ it.removedFile }, { it.removedEnd.range.start }, { it.addedFile }, { it.addedEnd.range.start })

    /**
     * One link per move or extraction among [links], the first found of its two ends (R9), ordered by the removed end's
     * file in the change set, then its place in that file, then the added end's file and place (R10).
     */
    fun entries(links: Iterable<CrossFileLink>): List<CrossFileLink> {
        val seen = HashSet<Key>()
        return links.filter { seen.add(key(it)) }.sortedWith(ORDER)
    }

    /** The index of the move or extraction of [link], from either end, in [entries]; 0 when it is not there (R3, R7, R8). */
    fun indexOf(entries: List<CrossFileLink>, link: CrossFileLink?): Int = link?.let { find(entries, it) }?.coerceAtLeast(0) ?: 0

    /** Whether [entries] holds the move or extraction of [link]. */
    fun contains(entries: List<CrossFileLink>, link: CrossFileLink): Boolean = find(entries, link) >= 0

    /** The index of [link]'s move or extraction in [entries], or -1. */
    private fun find(entries: List<CrossFileLink>, link: CrossFileLink): Int {
        val key = key(link)
        return entries.indexOfFirst { key(it) == key }
    }

    /** The links of [items] and of every row under them, in row order (R4 to R6). */
    fun linksOf(items: List<OutlineItem>): List<CrossFileLink> {
        val found = mutableListOf<CrossFileLink>()
        fun visit(level: List<OutlineItem>) {
            for (item in level) {
                // relationships/15: groups are not comparisons of the chain.
                found += item.crossFileLinks.filterNot { it.kind.isExtractedType }
                visit(item.children)
            }
        }
        visit(items)
        return found
    }

    /** Whether [items] or a row under them has a link, stopping at the first (R6). */
    fun hasLinks(items: List<OutlineItem>): Boolean = items.any { item -> item.crossFileLinks.any { !it.kind.isExtractedType } || hasLinks(item.children) }
}
