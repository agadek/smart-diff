package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** outline/36-quiet-changes-in-code R2, R7 */
class QuietLinesTest {

    private val old = "class A {\n    int a() { return 1; }\n\n    int b() { return 2; }\n}\n"
    private val new = "class A {\n    int a() { return 3; }\n\n    int b() {\n        return 2;\n    }\n\n}\n"

    private fun range(text: String, from: String, to: String): TextRange {
        val start = text.indexOf(from)
        return TextRange(start, text.indexOf(to, start) + to.length)
    }

    private val quiet = QuietLines.of(
        listOf(range(old, "int b()", "2; }")),
        listOf(range(new, "int b()", "    }")),
        old,
        new,
    )

    @Test
    fun `a change on the quiet declaration's lines is quiet`() {
        // R2: old line 3 against new lines 3 to 5
        assertTrue(quiet.covers(3, 4, 3, 6))
    }

    @Test
    fun `blank lines next to the quiet lines do not stop a change being quiet`() {
        // R2: the empty line 2 on both sides, and the empty new line 6
        assertTrue(quiet.covers(2, 4, 2, 7))
    }

    @Test
    fun `a change with a line outside the quiet ranges is not quiet`() {
        // R7: line 1 is the changed method a()
        assertFalse(quiet.covers(1, 4, 1, 6))
        assertFalse(quiet.covers(1, 2, 1, 2))
    }

    @Test
    fun `a change of blank lines only is not quiet`() {
        // R2: at least one line lies on a quiet range
        assertFalse(quiet.covers(2, 3, 6, 7))
    }

    @Test
    fun `an insertion counts its one side`() {
        assertTrue(quiet.covers(4, 4, 3, 6))
    }

    @Test
    fun `no ranges give none`() {
        assertSame(QuietLines.NONE, QuietLines.of(emptyList(), emptyList(), old, new))
        assertFalse(QuietLines.NONE.covers(0, 5, 0, 5))
        assertTrue(QuietLines.NONE.isEmpty)
    }

    @Test
    fun `equal ranges give equal lines`() {
        val again = QuietLines.of(listOf(range(old, "int b()", "2; }")), listOf(range(new, "int b()", "    }")), old, new)
        assertEquals(quiet, again)
    }
}
