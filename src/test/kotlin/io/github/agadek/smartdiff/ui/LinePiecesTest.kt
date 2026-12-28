package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** declarations/10-fine-grained-differencing R34, outline/41-colors-by-kind-of-change R10 */
class LinePiecesTest {

    private val text = "    if (a) return true\n    if (b) return false  \n    return c\n"

    private fun texts(start: Int, end: Int) = LinePieces.of(start, end, text).map { text.substring(it.start, it.end) }

    @Test
    fun `a range inside one line is one piece`() {
        val start = text.indexOf("return true")
        assertEquals(listOf(TextRange(start, start + 6)), LinePieces.of(start, start + 6, text))
        assertEquals(listOf(TextRange(3, 3)), LinePieces.of(3, 3, text))
        assertEquals("indentation inside a line is kept", listOf("    "), texts(0, 4))
    }

    @Test
    fun `a range across lines leaves out line breaks, indentation and space at the end of a line`() {
        val start = text.indexOf("return true")
        val end = text.indexOf("return c") + "return".length
        assertEquals(listOf("return true", "if (b) return false", "return"), texts(start, end))
    }

    @Test
    fun `the range's own edges are kept`() {
        val end = text.indexOf("if (b)") + 2
        assertEquals("a run that starts with indentation keeps it", listOf("    if (a) return true", "if"), texts(0, end))
    }

    @Test
    fun `whitespace across a line break gives no piece`() {
        val start = text.indexOf("true") + 4
        assertEquals(emptyList<String>(), texts(start, text.indexOf("if (b)")))
    }
}
