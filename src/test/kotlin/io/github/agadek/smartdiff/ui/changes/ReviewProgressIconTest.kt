package io.github.agadek.smartdiff.ui.changes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import kotlin.math.pow

/** The progress ring in place of a file icon (changes-tree/09 R1, R2), without the IDE. */
class ReviewProgressIconTest {

    @Test
    fun `test changes-tree 09 R1 the ring is filled by the reviewed share`() {
        // changes-tree/09-review-progress R1
        assertEquals(144.0, ReviewProgressIcon.angle(2, 5), 0.01)
        assertEquals("a first change of many shows", 30.0, ReviewProgressIcon.angle(1, 100), 0.01)
        assertEquals("a last change left shows", 330.0, ReviewProgressIcon.angle(99, 100), 0.01)
    }

    @Test
    fun `test changes-tree 09 R2 only a fully reviewed file is done`() {
        // changes-tree/09-review-progress R2
        assertFalse(ReviewProgressIcon(null, 4, 5).isDone)
        assertTrue(ReviewProgressIcon(null, 5, 5).isDone)
    }

    @Test
    fun `test changes-tree 09 R1 the ring takes the file icon's place and size`() {
        // changes-tree/09-review-progress R1
        val file = object : javax.swing.Icon {
            override fun paintIcon(c: java.awt.Component?, g: java.awt.Graphics, x: Int, y: Int) = Unit
            override fun getIconWidth() = 16
            override fun getIconHeight() = 16
        }
        assertEquals("the names stay in one column", 16, ReviewProgressIcon(file, 1, 2).iconWidth)
        assertEquals(16, ReviewProgressIcon(file, 1, 2).iconHeight)
    }

    @Test
    fun `test changes-tree 09 R23 both parts of the ring stand out from a selected row in every bundled theme`() {
        // changes-tree/09-review-progress R23
        for ((background, text) in SELECTIONS) assertVisible(Color(background), Color(text), selected = true)
    }

    @Test
    fun `test changes-tree 09 R23 both parts of the ring stand out from a row that is not selected`() {
        // changes-tree/09-review-progress R23; without an IDE the theme is a light one
        for (background in listOf(0xFFFFFF, 0xF7F8FA)) assertVisible(Color(background), Color.BLACK, selected = false)
        // The track of the dark themes: Dark, Darcula and High contrast.
        for ((background, text) in listOf(0x2B2D30 to 0xDFE1E5, 0x3C3F41 to 0xBBBBBB, 0x000000 to 0xFFFFFF)) {
            assertTrue(contrast(over(ReviewProgressIcon.track(Color(text), false), Color(background)), Color(background)) >= 3.0)
        }
    }

    private fun assertVisible(background: Color, text: Color, selected: Boolean) {
        for (color in listOf(ReviewProgressIcon.progress(text, selected), ReviewProgressIcon.track(text, selected))) {
            val contrast = contrast(over(color, background), background)
            assertTrue("$color on $background: $contrast", contrast >= 3.0)
        }
    }

    private fun over(color: Color, background: Color): Color {
        fun mix(top: Int, bottom: Int) = (top * color.alpha + bottom * (255 - color.alpha)) / 255
        return Color(mix(color.red, background.red), mix(color.green, background.green), mix(color.blue, background.blue))
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    /** The WCAG relative luminance. */
    private fun luminance(color: Color): Double {
        fun part(value: Int) = (value / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * part(color.red) + 0.7152 * part(color.green) + 0.0722 * part(color.blue)
    }

    private companion object {
        /** The background and text of selected rows in Light, Dark, Darcula and High contrast, with and without the focus. */
        val SELECTIONS = listOf(
            0xD4E2FF to 0x000000, 0x2675BF to 0xFFFFFF, 0xDFE1E5 to 0x000000, 0xD5D5D5 to 0x000000, 0x2E436E to 0xDFE1E5,
            0x43454A to 0xDFE1E5, 0x2F65CA to 0xDEDEDE, 0x0D293E to 0xBBBBBB, 0x3333FF to 0xFFFFFF, 0x000000 to 0xFFFFFF,
        )
    }
}
