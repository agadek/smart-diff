package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * The parts of a reported file region that changed (outline/01 R28). The file region is the source outside every
 * top-level declaration: in a YAML or JSON file it is the comments and blank lines between the top-level keys, spread
 * over the whole file. Its node spans from its first part to its last and lists the parts in its details, so a row built
 * from that span would frame the whole file and highlight every comment in it. Only the parts whose text differs are
 * framed instead, each without the blank space around its text.
 *
 * The parts are aligned by their text: the parts equal at the start and the end of both lists are unchanged, and the
 * parts between them are aligned by their longest common subsequence when that is small enough; every part left out of
 * the alignment changed.
 */
internal object FileRegionParts {

    /** The largest number of part pairs aligned one by one; beyond it every part between the equal ends changed. */
    private const val ALIGN_LIMIT = 250_000

    /** The changed parts of each side, in document order. Either list may be empty, but not both. */
    class Parts(val old: List<TextRange>, val new: List<TextRange>)

    /**
     * The changed parts of [region], or null when none can be told apart: no parts, a part outside its text, or parts
     * whose text is the same on both sides. The caller then keeps the region's own span.
     */
    fun changed(region: ChangeNode, oldText: CharSequence, newText: CharSequence): Parts? {
        val olds = region.details.filter { it.new == null }.mapNotNull { it.old }.sortedBy { it.start }
        val news = region.details.filter { it.old == null }.mapNotNull { it.new }.sortedBy { it.start }
        if (olds.isEmpty() && news.isEmpty()) return null
        if (olds.any { it.end > oldText.length } || news.any { it.end > newText.length }) return null
        val oldTexts = olds.map { oldText.subSequence(it.start, it.end).toString() }
        val newTexts = news.map { newText.subSequence(it.start, it.end).toString() }

        var prefix = 0
        while (prefix < olds.size && prefix < news.size && oldTexts[prefix] == newTexts[prefix]) prefix++
        var suffix = 0
        while (suffix < olds.size - prefix && suffix < news.size - prefix &&
            oldTexts[olds.size - 1 - suffix] == newTexts[news.size - 1 - suffix]
        ) suffix++

        val oldMiddle = prefix until olds.size - suffix
        val newMiddle = prefix until news.size - suffix
        val (oldKept, newKept) = align(oldMiddle, newMiddle, oldTexts, newTexts)
        val oldChanged = oldMiddle.filter { it !in oldKept }.map { trim(olds[it], oldText) }
        val newChanged = newMiddle.filter { it !in newKept }.map { trim(news[it], newText) }
        if (oldChanged.isEmpty() && newChanged.isEmpty()) return null
        return Parts(oldChanged, newChanged)
    }

    /**
     * [part] without the blank space around its text, so the line break that ends the declaration before it and the
     * blank lines around a comment are not framed. A part that is only blank space stays as it is.
     */
    private fun trim(part: TextRange, text: CharSequence): TextRange {
        var start = part.start
        var end = part.end
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        return if (start < end) TextRange(start, end) else part
    }

    /** The indexes of [oldRange] and [newRange] in a longest common subsequence of their texts. */
    private fun align(
        oldRange: IntRange,
        newRange: IntRange,
        oldTexts: List<String>,
        newTexts: List<String>,
    ): Pair<Set<Int>, Set<Int>> {
        val n = oldRange.count()
        val m = newRange.count()
        if (n == 0 || m == 0 || n.toLong() * m > ALIGN_LIMIT) return emptySet<Int>() to emptySet()
        val lengths = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                lengths[i][j] = if (oldTexts[oldRange.first + i] == newTexts[newRange.first + j]) {
                    lengths[i + 1][j + 1] + 1
                } else {
                    maxOf(lengths[i + 1][j], lengths[i][j + 1])
                }
            }
        }
        val oldKept = mutableSetOf<Int>()
        val newKept = mutableSetOf<Int>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                oldTexts[oldRange.first + i] == newTexts[newRange.first + j] -> {
                    oldKept += oldRange.first + i
                    newKept += newRange.first + j
                    i++
                    j++
                }
                lengths[i + 1][j] >= lengths[i][j + 1] -> i++
                else -> j++
            }
        }
        return oldKept to newKept
    }
}
