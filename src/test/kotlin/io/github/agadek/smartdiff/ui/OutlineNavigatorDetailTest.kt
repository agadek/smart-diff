package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which sides of a selected row's details and highlighted runs are drawn (declarations/10 R33). */
class OutlineNavigatorDetailTest {

    private val text = "    }\n\n    public int applyDiscount(Order order) {\n        return  1;\n"

    @Test
    fun `R33 a side of only whitespace across a line break is not drawn`() {
        // declarations/10-fine-grained-differencing R33
        val gap = TextRange(text.indexOf("}") + 1, text.indexOf("public"))
        assertFalse(OutlineNavigator.showsAsDetail(gap, text))
    }

    @Test
    fun `R33 a side with a token, an empty side and whitespace inside a line are drawn`() {
        // declarations/10-fine-grained-differencing R33
        assertTrue(OutlineNavigator.showsAsDetail(TextRange(text.indexOf("}"), text.indexOf("public") + 6), text))
        assertTrue(OutlineNavigator.showsAsDetail(TextRange(3, 3), text))
        val doubled = text.indexOf("return") + "return".length
        assertTrue(OutlineNavigator.showsAsDetail(TextRange(doubled, doubled + 2), text))
    }
}
