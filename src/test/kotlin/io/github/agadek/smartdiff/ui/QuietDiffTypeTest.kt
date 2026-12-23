package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.TextDiffType
import com.intellij.openapi.editor.Editor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.awt.Color

/** outline/36-quiet-changes-in-code R3, R4 */
class QuietDiffTypeTest {

    private class Fixed(private val color: Color, private val ignored: Color, private val marker: Color?) : TextDiffType {
        override fun getName() = "Fixed"
        override fun getColor(editor: Editor?) = color
        override fun getIgnoredColor(editor: Editor?) = ignored
        override fun getMarkerColor(editor: Editor?) = marker
    }

    @Test
    fun `the colours turn grey with the same luminance`() {
        // R3, R4
        val base = Fixed(Color(0x30, 0x3D, 0x55), Color(0x28, 0x30, 0x40, 0x80), Color(0x43, 0x6E, 0xB0))
        val quiet = QuietDiffType.of(base)
        assertEquals(Color(0x3B, 0x3B, 0x3B), quiet.getColor(null))
        assertEquals("alpha is kept", Color(0x2F, 0x2F, 0x2F, 0x80), quiet.getIgnoredColor(null))
        assertEquals(Color(0x68, 0x68, 0x68), quiet.getMarkerColor(null))
        assertEquals("Fixed", quiet.name)
    }

    @Test
    fun `no marker colour stays none`() {
        assertNull(QuietDiffType.of(Fixed(Color.BLUE, Color.BLUE, null)).getMarkerColor(null))
    }

    @Test
    fun `one grey type per base type`() {
        val base = Fixed(Color.GREEN, Color.GREEN, Color.GREEN)
        val quiet = QuietDiffType.of(base)
        assertSame(quiet, QuietDiffType.of(base))
        assertSame("a grey type is its own", quiet, QuietDiffType.of(quiet))
        assertSame(base, quiet.base)
    }
}
