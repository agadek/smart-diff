package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.DiffFragmentImpl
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

    /** The highlight of [oldWord] in [old] and [newWord] in [new], from their [n]th occurrence. */
    private fun word(old: String, oldWord: String, new: String, newWord: String, n: Int = 0): DiffFragment {
        fun at(text: String, w: String): Int {
            var i = -1
            repeat(n + 1) { i = text.indexOf(w, i + 1) }
            return i
        }
        val o = at(old, oldWord)
        val w = at(new, newWord)
        return DiffFragmentImpl(o, o + oldWord.length, w, w + newWord.length)
    }

    @Test
    fun `R1 gaps that join`() {
        assertTrue("one punctuation character", JoinedWords.joinable(","))
        assertTrue("with whitespace around it", JoinedWords.joinable(" ,  "))
        assertTrue("a short keyword", JoinedWords.joinable(" let "))
        assertTrue("a one-letter name", JoinedWords.joinable("i"))
        assertTrue("nothing", JoinedWords.joinable(""))
        assertTrue("only spaces", JoinedWords.joinable("   "))
    }

    @Test
    fun `R1 gaps that do not join`() {
        assertFalse("a 4-letter word", JoinedWords.joinable(" trim "))
        assertFalse("two punctuation characters", JoinedWords.joinable("::"))
        assertFalse("a word and punctuation", JoinedWords.joinable("x."))
        assertFalse("two short words", JoinedWords.joinable("a b"))
        assertFalse("a line break", JoinedWords.joinable(",\n"))
    }

    @Test
    fun `R1 R2 highlights split by a comma join into one on both sides`() {
        val old = "f(alpha, beta)"
        val new = "f(gamma, delta)"
        val joined = JoinedWords.join(change(old, new, listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta"))), old, new)!!
        assertEquals(1, joined.size)
        assertEquals("alpha, beta", old.substring(joined[0].startOffset1, joined[0].endOffset1))
        assertEquals("gamma, delta", new.substring(joined[0].startOffset2, joined[0].endOffset2))
    }

    @Test
    fun `R1 a gap that joins on one side only keeps both highlights`() {
        val old = "alpha, beta"
        val new = "gamma value delta"
        val inner = listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta"))
        assertSame(inner, JoinedWords.join(change(old, new, inner), old, new))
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
        val joined = JoinedWords.join(change(old, new, inner), old, new)!!
        assertEquals(1, joined.size)
        assertEquals("(key, value) = (key", old.substring(joined[0].startOffset1, joined[0].endOffset1))
        assertEquals("[k, v] = [k", new.substring(joined[0].startOffset2, joined[0].endOffset2))
    }

    @Test
    fun `R1 an insertion or deletion is not joined`() {
        val old = "a | b"
        val new = "x | (b"
        // `a` to `x`, and `(` inserted before `b`: on the old side the insertion is a point after the space.
        val inner = listOf(DiffFragmentImpl(0, 1, 0, 1), DiffFragmentImpl(4, 4, 4, 5))
        assertSame(inner, JoinedWords.join(change(old, new, inner), old, new))
    }

    @Test
    fun `a change that does not fit the texts keeps its highlights`() {
        val old = "f(alpha, beta)"
        val new = "f(gamma, delta)"
        val inner = listOf(word(old, "alpha", new, "gamma"), word(old, "beta", new, "delta"))
        assertSame(inner, JoinedWords.join(change(old, new, inner), old.take(3), new))
    }
}
