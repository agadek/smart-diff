package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shortening an outline row to a width (outline/17 R7), with one unit of width per character. */
class RowShortenerTest {

    private fun text(row: RowShortener.Row) = if (row.labels.isEmpty()) row.title else row.title + "  " + row.labels.joinToString(", ")

    private fun shorten(width: Int, title: String, vararg labels: String): String =
        text(RowShortener.shorten(title, labels.toList()) { text(it).length <= width })

    // outline/17-quieter-outline-rows R7
    @Test
    fun `test outline 17 R7 a row that fits is unchanged`() {
        assertEquals("method a(int,int)  changed", shorten(26, "method a(int,int)", "changed"))
    }

    @Test
    fun `test outline 17 R7 parameters are shortened first, then labels, then the title`() {
        val title = "method applyDiscount(Order,BigDecimal)"
        val labels = arrayOf("added", "extracted from total()")
        assertEquals("method applyDiscount(Order,…)  added, extracted from total()", shorten(61, title, *labels))
        assertEquals("method applyDiscount(…)  added, extracted from total()", shorten(58, title, *labels))
        assertEquals("method applyDiscount(…)  added, extracted fr…", shorten(45, title, *labels))
        assertEquals("the first label stays", "method applyDiscount(…)  added…", shorten(31, title, *labels))
        assertEquals("method applyD…  added…", shorten(22, title, *labels))
        assertEquals("the shortest form when nothing fits", "m…  added…", shorten(1, title, *labels))
    }

    @Test
    fun `test outline 17 R7 a single label is never cut`() {
        assertEquals("method na…  signature changed", shorten(29, "method name()", "signature changed"))
    }

    @Test
    fun `test outline 17 R7 generics and names are kept`() {
        assertEquals(
            listOf("method put(Map<K,V>,…)", "method put(…)"),
            RowShortener.shorterParameters("method put(Map<K,V>,List<String>)"),
        )
        assertEquals(
            listOf("function map<T,R>((T) -> R,…)", "function map<T,R>(…)"),
            RowShortener.shorterParameters("function map<T,R>((T) -> R,Int)"),
        )
        assertEquals(listOf("method a(int) → b(…)", "method a(…) → b(…)"), RowShortener.shorterParameters("method a(int) → b(int)"))
        assertEquals("an empty list, a count and a plain name stay", emptyList<String>(), RowShortener.shorterParameters("method a() of Uncertain (3)"))
    }

    @Test
    fun `test outline 17 R7 every width gives the longest form that fits`() {
        val title = "extracted applyDiscount(Order,Map<K,V>) from total"
        val labels = listOf("changed", "code extracted to applyDiscount()", "reviewed")
        var previous = 0
        for (width in 20..120) {
            val row = RowShortener.shorten(title, labels) { text(it).length <= width }
            assertTrue("$width: ${text(row)}", text(row).length <= width)
            assertTrue("a wider row never shows less: $width", text(row).length >= previous || row.labels == labels)
            assertEquals("labels keep their order", "changed", row.labels.first().removeSuffix("…"))
            previous = text(row).length
        }
    }

    @Test
    fun `test outline 17 R7 a surrogate pair is not split`() {
        val row = RowShortener.shorten("key 😀😀😀", emptyList()) { text(it).length <= 8 }
        assertEquals("key 😀…", row.title)
    }
}
