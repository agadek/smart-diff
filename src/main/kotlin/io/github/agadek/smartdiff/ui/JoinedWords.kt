package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.DiffFragmentImpl
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.fragments.LineFragmentImpl
import io.github.agadek.smartdiff.engine.api.CodeCharacters

/**
 * Joins the word highlights of a change that only a single character or a short word separates (outline/62 R1 to R3).
 */
internal object JoinedWords {

    /** The longest word between two highlights that still joins them (R1). */
    const val MAX_WORD = 3

    /**
     * [fragment] with those of its inner fragments that only a joinable gap separates on both sides joined; the same
     * fragment when nothing joins or it does not fit [oldText] and [newText].
     */
    fun join(fragment: LineFragment, oldText: CharSequence, newText: CharSequence): LineFragment {
        val inner = fragment.innerFragments ?: return fragment
        if (inner.size < 2 || fragment.endOffset1 > oldText.length || fragment.endOffset2 > newText.length) return fragment
        // Both sources come sorted on both sides: the platform's inner fragments and the changed runs (ChangedRuns).
        val joined = mutableListOf<DiffFragment>()
        var open = inner[0]
        for (i in 1 until inner.size) {
            val next = inner[i]
            open = if (joins(fragment, open, next, oldText, newText)) {
                DiffFragmentImpl(open.startOffset1, next.endOffset1, open.startOffset2, next.endOffset2)
            } else {
                joined += open
                next
            }
        }
        joined += open
        return if (joined.size == inner.size) fragment else LineFragmentImpl(fragment, joined)
    }

    /** Whether [open] and [next], inner fragments of [fragment], join over the gaps between them (R1). */
    private fun joins(fragment: LineFragment, open: DiffFragment, next: DiffFragment, oldText: CharSequence, newText: CharSequence): Boolean =
        open.hasText() && next.hasText() &&
            joinable(gap(oldText, fragment.startOffset1, open.endOffset1, next.startOffset1)) &&
            joinable(gap(newText, fragment.startOffset2, open.endOffset2, next.startOffset2))

    /** The text between relative offsets [from] and [to] of a change starting at [start]. */
    private fun gap(text: CharSequence, start: Int, from: Int, to: Int): CharSequence = text.subSequence(start + from, start + to)

    /**
     * Whether [gap] lets the highlights on either side of it join: no line break and, apart from whitespace, nothing, one
     * character that is not a word character, or one word of at most [MAX_WORD] of them (R1). Whitespace and word
     * characters are those of the changed runs (declarations/10 R27).
     */
    internal fun joinable(gap: CharSequence): Boolean {
        var length = 0
        var wordOnly = true
        var ended = false
        var i = 0
        while (i < gap.length) {
            val c = Character.codePointAt(gap, i)
            i += Character.charCount(c)
            if (c == '\n'.code || c == '\r'.code) return false
            if (CodeCharacters.isSpace(c)) {
                ended = length > 0
                continue
            }
            // A second piece after whitespace, as in `a b`, makes two tokens.
            if (ended) return false
            length++
            if (!CodeCharacters.isWordCharacter(c)) wordOnly = false
            // A long gap is decided as soon as it is too long for either form, without reading the rest.
            if (length > MAX_WORD || (!wordOnly && length > 1)) return false
        }
        return length == 0 || if (wordOnly) length <= MAX_WORD else length == 1
    }

    /**
     * Whether this highlight covers text on both sides: an insertion or deletion is a point on one side, which may lie
     * past whitespace, so joining it would end a highlight in whitespace (R1).
     */
    private fun DiffFragment.hasText() = startOffset1 < endOffset1 && startOffset2 < endOffset2
}
