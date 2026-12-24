package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import kotlin.math.abs
import kotlin.math.atan2

/** Label text in the hue of a color key, readable on its background (outline/51 R2, outline/01 R29). */
class ReadableColorTest {

    private val lines = mapOf(
        "SmartDiffDefault.xml" to listOf(0xFFFFFF, 0xF7F8FA),
        "SmartDiffDark.xml" to listOf(0x2B2D30, 0x1E1F22),
        "SmartDiffDarcula.xml" to listOf(0x3C3F41, 0x2B2B2B),
        "SmartDiffHighContrast.xml" to listOf(0x000000),
    )

    private fun backgrounds(file: String): Map<String, Color> {
        val xml = javaClass.classLoader.getResource("colorSchemes/$file")!!.readText()
        return Regex("name=\"SMARTDIFF_((?:KIND_|RELATED_)\\w+)\">\\s*<value>\\s*<option name=\"BACKGROUND\" value=\"([0-9a-f]{6})\"")
            .findAll(xml).associate { it.groupValues[1] to Color(it.groupValues[2].toInt(16)) }
    }

    private fun hue(color: Color) = WordColor.toOklab(color).let { atan2(it[2], it[1]) }

    @Test
    fun `test outline 51 R2 each kind's text is readable in every bundled scheme and keeps its hue`() {
        // outline/51-one-color-per-kind R2
        for ((file, panels) in lines) {
            val colors = backgrounds(file)
            assertTrue("$file: ${colors.keys}", colors.size >= 6)
            for ((name, line) in colors) for (panel in panels) {
                val text = ReadableColor.of(line, Color(panel), LabelColors.CONTRAST)
                assertTrue("$file $name on ${panel.toString(16)}", ReadableColor.contrast(text, Color(panel)) >= LabelColors.CONTRAST - 0.1)
                val turn = abs(hue(text) - hue(line)).let { minOf(it, 2 * Math.PI - it) }
                assertTrue("$file $name keeps its hue: $turn", turn < 0.2)
            }
        }
    }

    @Test
    fun `test outline 51 R5 a chip's text is readable on its fill`() {
        // outline/51-one-color-per-kind R5, outline/43-code-label-chips R2
        val editors = mapOf("SmartDiffDefault.xml" to 0xFFFFFF, "SmartDiffDark.xml" to 0x1E1F22, "SmartDiffDarcula.xml" to 0x2B2B2B, "SmartDiffHighContrast.xml" to 0)
        for ((file, editor) in editors) for ((name, line) in backgrounds(file)) {
            val fill = WordColor.of(line, Color(editor), 10)
            val text = ReadableColor.of(fill, fill, CodeLabelKind.TEXT_CONTRAST)
            assertTrue("$file $name", ReadableColor.contrast(text, fill) >= CodeLabelKind.TEXT_CONTRAST - 0.1)
            assertTrue("$file $name shows on a line of its own kind", ReadableColor.contrast(fill, line) >= 1.3)
        }
    }

    @Test
    fun `test outline 01 R29 removed is red in light and dark themes`() {
        // outline/01-structural-outline R29
        for ((file, panels) in lines - "SmartDiffHighContrast.xml") {
            val text = ReadableColor.of(backgrounds(file).getValue("KIND_REMOVED"), Color(panels.first()), LabelColors.CONTRAST)
            assertTrue("$file $text is red", text.red - maxOf(text.green, text.blue) >= 0x40)
        }
    }

    @Test
    fun `test outline 51 R2 a background that leaves no room gets the furthest color`() {
        // outline/51-one-color-per-kind R2
        assertEquals(1.0, ReadableColor.contrast(Color.GRAY, Color.GRAY), 1e-9)
        assertEquals(21.0, ReadableColor.contrast(Color.BLACK, Color.WHITE), 1e-6)
        assertEquals(Color.BLACK, ReadableColor.of(Color.GRAY, Color(0x808080), 21.0))
    }
}
