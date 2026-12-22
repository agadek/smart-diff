package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color

/** The red of a removed declaration's label (outline/01 R29). */
class RemovedColorTest {

    private fun luminance(color: Color): Double {
        fun channel(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    @Test
    fun `test outline 01 R29 removed is red and readable in light and dark themes`() {
        // outline/01-structural-outline R29
        // White is the light themes' panel background, 0x2B2D30 the New UI dark one and 0x3C3F41 Darcula's.
        for ((shade, backgrounds) in listOf(REMOVED_LIGHT to listOf(Color.WHITE), REMOVED_DARK to listOf(Color(0x2B2D30), Color(0x3C3F41)))) {
            assertTrue("$shade is red, not grey", shade.red - maxOf(shade.green, shade.blue) >= 0x70)
            for (background in backgrounds) assertTrue("$shade is readable on $background", contrast(shade, background) >= 4.5)
        }
        assertEquals(REMOVED_COLOR, tagColor(Tag.REMOVED))
    }
}
