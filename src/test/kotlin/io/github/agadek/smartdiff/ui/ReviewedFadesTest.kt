package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which outline rows fade in the editors (outline/37 R2, R4). */
class ReviewedFadesTest {

    private fun row(title: String, reviewed: Boolean, vararg children: OutlineItem, kind: ItemKind = ItemKind.CHANGE, old: Int? = 0, new: Int? = 0) =
        OutlineItem(
            kind, title,
            oldRange = old?.let { TextRange(it, it + 5) }, newRange = new?.let { TextRange(it, it + 5) },
            children = children.toList(), reviewed = reviewed,
        )

    @Test
    fun `outline 37 R4 a reviewed container is one target and its members are not visited`() {
        val tree = listOf(row("class A", true, row("method a()", true), row("method b()", true)))
        assertEquals(listOf("class A"), ReviewedFades.targets(tree).map { it.title })
    }

    @Test
    fun `outline 37 R4 a reviewed member of a container that is not reviewed is its own target`() {
        val tree = listOf(row("class A", false, row("method a()", true), row("method b()", false)))
        assertEquals(listOf("method a()"), ReviewedFades.targets(tree).map { it.title })
    }

    @Test
    fun `outline 37 R2 groups are walked into and rows that are not reviewed give none`() {
        val group = row("Formatting-only", true, row("method f()", true, new = 40), kind = ItemKind.FORMATTING_GROUP, old = null, new = null)
        val tree = listOf(group, row("method g()", false), row("class Moved", true, kind = ItemKind.CODE_MOVE))
        val targets = ReviewedFades.targets(tree)
        assertEquals(listOf("method f()", "class Moved"), targets.map { it.title })
        assertEquals(TextRange(40, 45), targets.first().newRange)
    }

    @Test
    fun `outline 37 R2 a reviewed row on one side only keeps its one range`() {
        val targets = ReviewedFades.targets(listOf(row("method added()", true, old = null, new = 7)))
        assertEquals(listOf(ReviewedTarget(null, TextRange(7, 12), "method added()")), targets)
    }

    @Test
    fun `outline 37 R3 the tooltip names the row`() {
        assertEquals("method a(): reviewed", ReviewedFades.tooltip("method a()"))
    }
}
