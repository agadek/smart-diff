package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.DiffFragmentImpl
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.fragments.LineFragmentImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** outline/62-joined-word-highlights R1 to R3 */
class JoinedWordsTest {

    /** A one-line change over the whole of [old] and [new] with [inner] as its word highlights. */
    private fun change(old: String, new: String, inner: List<DiffFragment>) =
        LineFragmentImpl(0, 1, 0, 1, 0, old.length, 0, new.length, inner)

    /** The highlight of the first [oldWord] in [old] and the first [newWord] in [new]. */
    private fun word(old: String, oldWord: String, new: String, newWord: String): DiffFragment {
        val o = old.indexOf(oldWord)
        val n = new.indexOf(newWord)
        return DiffFragmentImpl(o, o + oldWord.length, n, n + newWord.length)
    }

    /** The old and new text each inner fragment of [joined] highlights. */
    private fun texts(joined: LineFragment, old: String, new: String): List<Pair<String, String>> =
        joined.innerFragments!!.map { old.substring(it.startOffset1, it.endOffset1) to new.substring(it.startOffset2, it.endOffset2) }

    @Test
    fun `R1 gaps that join`() {
        assertTrue("one punctuation character", JoinedWords.joinable(","))
        assertTrue("with whitespace around it", JoinedWords.joinable(" ,  "))
        assertTrue("a short keyword", JoinedWords.joinable(" let "))
        assertTrue("a one-letter name", JoinedWords.joinable("i"))
        assertTrue("nothing", JoinedWords.joinable(""))
        assertTrue("only spaces", JoinedWords.joinable("   "))
        assertTrue("a no-break space counts as whitespace", JoinedWords.joinable("\u00A0in\u00A0"))
    }

    @Test
    fun `R1 gaps that do not join`() {
        assertFalse("a 4-letter word", JoinedWords.joinable(" trim "))
        assertFalse("two punctuation characters", JoinedWords.joinable("::"))
        assertFalse("a word and punctuation", JoinedWords.joinable("x."))
        assertFalse("two short words", JoinedWords.joinable("a b"))
        assertFalse("a line break", JoinedWords.joinable(",\n"))
        assertFalse("a long unchanged stretch", JoinedWords.joinable(" " + "x".repeat(10_000) + " "))
        assertFalse("a punctuation character and a letter", JoinedWords.joinable(".x"))
    }

    @Test
    fun `R1 R2 highlights split by a comma join into one on both sides`() {
        val old = "f(alpha, beta)"
        val new = "f(gamma, delta)"
        val joined = JoinedWords.join(change(old, new, listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta"))), old, new)
        assertEquals(listOf("alpha, beta" to "gamma, delta"), texts(joined, old, new))
    }

    @Test
    fun `R1 a gap that joins on one side only keeps both highlights`() {
        val old = "alpha, beta"
        val new = "gamma value delta"
        val fragment = change(old, new, listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta")))
        assertSame(fragment, JoinedWords.join(fragment, old, new))
    }

    @Test
    fun `R3 a row of highlights becomes one`() {
        val old = "let (key, value) = (key.trim(), value.trim());"
        val new = "let [k, v] = [k.trim_end(), v.trim_end()];"
        val inner = listOf(
            DiffFragmentImpl(4, 8, 4, 6), // "(key" / "[k"
            DiffFragmentImpl(10, 16, 8, 10), // "value)" / "v]"
            DiffFragmentImpl(19, 23, 13, 15), // "(key" / "[k"
        )
        val joined = JoinedWords.join(change(old, new, inner), old, new)
        assertEquals(listOf("(key, value) = (key" to "[k, v] = [k"), texts(joined, old, new))
    }

    @Test
    fun `R1 an insertion or deletion is not joined`() {
        val old = "a | b"
        val new = "x | (b"
        // `a` to `x`, and `(` inserted before `b`: on the old side the insertion is a point after the space.
        val fragment = change(old, new, listOf(DiffFragmentImpl(0, 1, 0, 1), DiffFragmentImpl(4, 4, 4, 5)))
        assertSame(fragment, JoinedWords.join(fragment, old, new))
    }

    @Test
    fun `R1 a change that does not fit the texts keeps its highlights`() {
        val old = "f(alpha, beta)"
        val new = "f(gamma, delta)"
        val fragment = change(old, new, listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta")))
        assertSame(fragment, JoinedWords.join(fragment, old.take(3), new))
    }
}
