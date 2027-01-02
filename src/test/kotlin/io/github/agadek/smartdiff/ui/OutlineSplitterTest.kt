package io.github.agadek.smartdiff.ui

import com.intellij.ide.util.PropertiesComponent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.BorderLayout
import javax.swing.JPanel

/** Where the splitter puts the outline and the editors (outline/65). */
class OutlineSplitterTest : BasePlatformTestCase() {

    fun `test outline 65 R2 R3 R4 R7 each position places the outline and its default size`() {
        // outline/65-outline-position R2, R3, R4, R7
        val expected = mapOf(
            OutlinePosition.RIGHT to Triple(false, false, 0.25f),
            OutlinePosition.LEFT to Triple(false, true, 0.25f),
            OutlinePosition.BELOW to Triple(true, false, 0.3f),
        )
        for ((position, want) in expected) {
            val (vertical, outlineFirst, outlineShare) = want
            val splitter = OutlineSplitter(position, "smartdiff.test.${position.name}")
            val editors = JPanel()
            val outline = JPanel()
            splitter.editors = editors
            splitter.outline = outline

            assertEquals(position.name, vertical, splitter.orientation)
            assertSame(position.name, if (outlineFirst) outline else editors, splitter.firstComponent)
            assertSame(position.name, if (outlineFirst) editors else outline, splitter.secondComponent)
            val share = if (outlineFirst) position.defaultProportion else 1 - position.defaultProportion
            assertEquals(position.name, outlineShare, share, 0.001f)

            splitter.outline = null
            assertSame("hiding the outline keeps the editors", editors, splitter.editors)
        }
        assertEquals("R2: the right keeps the size it had before", DEFAULT_PROPORTION, OutlinePosition.RIGHT.defaultProportion)
        assertEquals(BorderLayout.EAST, OutlinePosition.RIGHT.stripEdge)
        assertEquals(BorderLayout.WEST, OutlinePosition.LEFT.stripEdge)
        assertEquals(BorderLayout.SOUTH, OutlinePosition.BELOW.stripEdge)
    }

    fun `test outline 65 R6 each position remembers its own size`() {
        // outline/65-outline-position R6
        val key = "smartdiff.test.outline.proportion"
        val properties = PropertiesComponent.getInstance()
        val keys = listOf(key, "$key.left", "$key.below")
        try {
            properties.setValue(key, "0.6")
            OutlineSplitter(OutlinePosition.LEFT, key).proportion = 0.4f
            OutlineSplitter(OutlinePosition.BELOW, key).proportion = 0.8f

            assertEquals("the right keeps its size", 0.6f, properties.getFloat(key, 0f), 0.001f)
            assertEquals(0.4f, properties.getFloat("$key.left", 0f), 0.001f)
            assertEquals(0.8f, properties.getFloat("$key.below", 0f), 0.001f)
        } finally {
            keys.forEach(properties::unsetValue)
        }
    }
}
