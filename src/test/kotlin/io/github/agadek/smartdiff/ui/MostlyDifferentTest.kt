package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.DiffFragmentImpl
import com.intellij.diff.fragments.LineFragmentImpl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** outline/61-mostly-different-changes R1 */
class MostlyDifferentTest {

    private val old = "alphaBravo();\ncharlieDelta();\nechoFoxtrot();\n"
    private val new = "golfHotel();\nindiaJuliet();\nkiloLima();\n"

    /** A change over the whole of [oldText] and [newText] with [inner] as its word highlights. */
    private fun change(oldText: String, newText: String, inner: List<DiffFragment>?) = LineFragmentImpl(
        0, oldText.count { it == '\n' }, 0, newText.count { it == '\n' },
        0, oldText.length, 0, newText.length, inner,
    )

    /** One inner fragment per line pair, over the name before `()`; a line without a pair gets an empty range opposite. */
    private fun names(oldText: String, newText: String): List<DiffFragment> {
        fun spans(text: String): List<IntRange> {
            var start = 0
            return text.split('\n').filter { it.isNotBlank() }.map { it.trimStart() }.map { line ->
                val at = text.indexOf(line, start)
                start = at + line.length
                val name = line.indexOf('(')
                at until at + (if (name < 0) line.length else name)
            }
        }
        val o = spans(oldText)
        val n = spans(newText)
        return (0 until maxOf(o.size, n.size)).map { i ->
            val a = o.getOrNull(i)
            val b = n.getOrNull(i)
            DiffFragmentImpl(a?.first ?: oldText.length, a?.let { it.last + 1 } ?: oldText.length, b?.first ?: newText.length, b?.let { it.last + 1 } ?: newText.length)
        }
    }

    @Test
    fun `R1 a change whose names all differ is mostly different`() {
        assertTrue(MostlyDifferent.test(change(old, new, names(old, new)), old, new))
    }

    @Test
    fun `R1 a change needs word highlights`() {
        assertFalse("compared by lines", MostlyDifferent.test(change(old, new, null), old, new))
        assertFalse("no words differ", MostlyDifferent.test(change(old, new, emptyList()), old, new))
    }

    @Test
    fun `R1 a change needs lines on both sides`() {
        val inserted = LineFragmentImpl(0, 0, 0, 3, 0, 0, 0, new.length, emptyList())
        assertFalse(MostlyDifferent.test(inserted, old, new))
    }

    @Test
    fun `R1 a change needs 3 lines that are not blank on one side`() {
        val oldTwo = "alphaBravo();\n\n   \ncharlieDelta();\n"
        val newTwo = "golfHotel();\nindiaJuliet();\n"
        assertFalse("blank lines do not count", MostlyDifferent.test(change(oldTwo, newTwo, names(oldTwo, newTwo)), oldTwo, newTwo))
        val newThree = "golfHotel();\nindiaJuliet();\nkiloLima();\n"
        assertTrue("3 lines on the larger side are enough", MostlyDifferent.test(change(oldTwo, newThree, names(oldTwo, newThree)), oldTwo, newThree))
    }

    @Test
    fun `R1 each side needs 60 percent of its code highlighted`() {
        val oneName = names(old, new).take(1)
        assertFalse("one name of three", MostlyDifferent.test(change(old, new, oneName), old, new))
        // Old side: every name highlighted; new side: an inserted line only, a small share of its code.
        val newMostlySame = "alphaBravo();\ncharlieDelta();\nechoFoxtrot();\nx();\n"
        val oneSided = listOf(DiffFragmentImpl(0, old.length, 0, 0), DiffFragmentImpl(old.length, old.length, old.length, newMostlySame.length))
        assertFalse("high on one side only", MostlyDifferent.test(change(old, newMostlySame, oneSided), old, newMostlySame))
    }

    @Test
    fun `R1 whitespace is left out of the share`() {
        // The indentation is not highlighted: counted, it would bring the old side under 60%.
        val oldIndented = "        alphaBravo();\n        charlieDelta();\n        echoFoxtrot();\n"
        val newIndented = "    golfHotel();\n    indiaJuliet();\n    kiloLima();\n"
        assertTrue(MostlyDifferent.test(change(oldIndented, newIndented, names(oldIndented, newIndented)), oldIndented, newIndented))
    }

    @Test
    fun `R1 a change of fewer than 3 lines on both sides is decided without reading the text`() {
        val unreadable = object : CharSequence {
            override val length = 1000
            override fun get(index: Int): Char = throw AssertionError("the text was read")
            override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = throw AssertionError("the text was read")
        }
        val twoLines = LineFragmentImpl(0, 2, 0, 2, 0, 20, 0, 20, listOf(DiffFragmentImpl(0, 20, 0, 20)))
        assertFalse(MostlyDifferent.test(twoLines, unreadable, unreadable))
    }

    @Test
    fun `R1 a change that does not fit the texts is not mostly different`() {
        assertFalse(MostlyDifferent.test(change(old, new, names(old, new)), old.take(5), new))
    }
}
