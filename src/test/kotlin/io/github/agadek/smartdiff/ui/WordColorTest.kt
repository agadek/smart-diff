package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import kotlin.math.abs

/** outline/41-colors-by-kind-of-change R10 */
class WordColorTest {

    private val dark = Color(0x1e1f22)
    private val light = Color(0xffffff)
    private val darcula = Color(0x2b2b2b)

    /** The UX design's line and word colors at contrast 10 (outline/41 details, Word colors). */
    private val table = listOf(
        Triple(dark, 0x0c3b11, 0x1c5921), Triple(dark, 0x5d1f0b, 0x853319), Triple(dark, 0x0d2f70, 0x1b489f),
        Triple(dark, 0x2a1935, 0x462f55), Triple(dark, 0x2e1c00, 0x4c340b), Triple(dark, 0x003042, 0x0c4c64),
        Triple(dark, 0x3e1416, 0x61282a),
        Triple(light, 0xc3daad, 0xa0bc84), Triple(light, 0xffc1b7, 0xe79c91), Triple(light, 0xb7d2ff, 0x91b2e8),
        Triple(light, 0xffe0ff, 0xe2bde2), Triple(light, 0xe4eab0, 0xc4ca82), Triple(light, 0xc2e1ed, 0x9cc2d1),
        Triple(light, 0xf2dfd3, 0xd5beaf),
        Triple(darcula, 0x053400, 0x15510b), Triple(darcula, 0x4f1c04, 0x753111), Triple(darcula, 0x081761, 0x162e90),
        Triple(darcula, 0x2c1d37, 0x483457), Triple(darcula, 0x261300, 0x442a0b), Triple(darcula, 0x03304a, 0x114b6e),
        Triple(darcula, 0x2d0a16, 0x4e1e2d),
    )

    @Test
    fun `the design's table at contrast 10`() {
        for ((background, line, word) in table) {
            val got = WordColor.of(Color(line), background, 10)
            val want = Color(word)
            val off = maxOf(abs(got.red - want.red), abs(got.green - want.green), abs(got.blue - want.blue))
            assertTrue("${Integer.toHexString(line)}: $got, not $want", off <= 1)
        }
    }

    @Test
    fun `contrast 0 is the line color`() {
        val line = Color(0x0d2f70)
        assertSame(line, WordColor.of(line, dark, 0))
    }

    @Test
    fun `lighter on a dark background and darker on a light one, more so as contrast grows`() {
        for (contrast in listOf(5, 10, 20, 30, 40)) {
            val onDark = WordColor.toOklab(WordColor.of(Color(0x0d2f70), dark, contrast))[0]
            val onLight = WordColor.toOklab(WordColor.of(Color(0xb7d2ff), light, contrast))[0]
            assertEquals(WordColor.toOklab(Color(0x0d2f70))[0] + contrast / 100.0, onDark, 0.01)
            assertEquals(WordColor.toOklab(Color(0xb7d2ff))[0] - contrast / 100.0, onLight, 0.01)
        }
    }

    @Test
    fun `out of range contrasts are clamped and alpha is kept`() {
        val line = Color(0x0d, 0x2f, 0x70, 128)
        assertEquals(WordColor.of(line, dark, 40), WordColor.of(line, dark, 99))
        assertEquals(128, WordColor.of(line, dark, 10).alpha)
        assertSame(line, WordColor.of(line, dark, -3))
    }
}
