package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.DiffFragmentImpl
import com.intellij.diff.fragments.LineFragment

/**
 * Joins the word highlights of a change that only a single character or a short word separates (outline/62 R1 to R3).
 */
internal object JoinedWords {

    /** The longest word between two highlights that still joins them (R1). */
    const val MAX_WORD = 3

    /**
     * [fragment]'s inner fragments, relative to its start offsets, with those that only a joinable gap separates on both
     * sides joined; the same list when nothing joins or the fragment does not fit [oldText] and [newText].
     */
    fun join(fragment: LineFragment, oldText: CharSequence, newText: CharSequence): List<DiffFragment>? {
        val inner = fragment.innerFragments ?: return null
        if (inner.size < 2 || fragment.endOffset1 > oldText.length || fragment.endOffset2 > newText.length) return inner
        val sorted = inner.sortedWith(compareBy<DiffFragment>({ it.startOffset1 }, { it.startOffset2 }))
        val joined = mutableListOf<DiffFragment>()
        var open = sorted.first()
        for (next in sorted.drop(1)) {
            val oldGap = gap(oldText, fragment.startOffset1, open.endOffset1, next.startOffset1)
            val newGap = gap(newText, fragment.startOffset2, open.endOffset2, next.startOffset2)
            open = if (open.hasText() && next.hasText() && oldGap != null && newGap != null && joinable(oldGap) && joinable(newGap)) {
                DiffFragmentImpl(open.startOffset1, maxOf(open.endOffset1, next.endOffset1), open.startOffset2, maxOf(open.endOffset2, next.endOffset2))
            } else {
                joined += open
                next
            }
        }
        joined += open
        return if (joined.size == inner.size) inner else joined
    }

    /** The text between relative offsets [from] and [to] of a change starting at [start], or null when they do not fit. */
    private fun gap(text: CharSequence, start: Int, from: Int, to: Int): CharSequence? =
        if (from > to || start + to > text.length) null else text.subSequence(start + from, start + to)

    /**
     * Whether [gap] lets the highlights on either side of it join: no line break and, apart from whitespace, nothing, one
     * character that is not a letter, a digit or `_`, or one word of at most [MAX_WORD] of them (R1).
     */
    internal fun joinable(gap: CharSequence): Boolean {
        if ('\n' in gap) return false
        val code = gap.filterNot { it.isWhitespace() }
        if (code.isEmpty()) return true
        // A word must be one piece: whitespace inside it, as in `a b`, makes two tokens.
        if (gap.trim().length != code.length) return false
        return if (code.all(::isWordChar)) code.length <= MAX_WORD else code.length == 1
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'

    /**
     * Whether this highlight covers text on both sides: an insertion or deletion is a point on one side, which may lie
     * past whitespace, so joining it would end a highlight in whitespace (R1).
     */
    private fun DiffFragment.hasText() = startOffset1 < endOffset1 && startOffset2 < endOffset2
}
