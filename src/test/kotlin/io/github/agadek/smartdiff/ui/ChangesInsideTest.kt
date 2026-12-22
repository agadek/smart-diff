package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changes inside quiet declarations (outline/30), without the IDE. */
class ChangesInsideTest {

    private val text = "class OrderService {\n  void a() {}\n  void b() {}\n  void c() {}\n  void d() {}\n}\n"

    private fun method(name: String, start: Int, presence: Presence = Presence.MATCHED, content: Content = Content.CHANGED) = ChangeNode(
        Subject.Declaration(DeclarationKind.METHOD, name, ""),
        TextRange(start, start + 11).takeUnless { presence == Presence.ADDED },
        TextRange(start, start + 11).takeUnless { presence == Presence.REMOVED },
        presence,
        content = if (presence == Presence.MATCHED) content else Content.UNCHANGED,
    )

    private fun container(children: List<ChangeNode>, content: Content = Content.FORMATTING_ONLY, moved: Boolean = false) = ChangeNode(
        Subject.Declaration(DeclarationKind.CLASS, "OrderService", null),
        TextRange(0, text.length), TextRange(0, text.length), Presence.MATCHED,
        moved = moved, content = content, children = children,
    )

    private fun row(node: ChangeNode, hidden: Set<ChangeType> = emptySet()): OutlineItem {
        val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(node))
        return OutlineModel.build(result, text, text, formattingInline = false, hidden = hidden).single()
    }

    private val mixed = listOf(
        method("a", 23),
        method("b", 37, Presence.ADDED),
        method("c", 51, Presence.REMOVED),
        method("d", 65, content = Content.FORMATTING_ONLY),
    )

    @Test
    fun `test outline 30 R1 R2 R3 R4 a formatting-only class counts the behaviour changes inside`() {
        val item = row(container(mixed))
        assertEquals(3, ChangesInside.count(item))
        assertEquals("3 changes inside", ChangesInside.label(item))
        assertEquals(listOf("formatting-only", "3 changes inside"), rowLabelTexts(item, quiet = true))
    }

    @Test
    fun `test outline 30 R4 one change reads in the singular`() {
        assertEquals("1 change inside", ChangesInside.label(row(container(listOf(method("a", 23))))))
    }

    @Test
    fun `test outline 30 R2 a moved class counts too`() {
        val item = row(container(listOf(method("a", 23)), content = Content.UNCHANGED, moved = true))
        assertEquals(listOf(Tag.MOVED), item.tags)
        assertEquals(1, ChangesInside.count(item))
    }

    @Test
    fun `test outline 30 R2 a changed class and a pure container get no count`() {
        assertNull(ChangesInside.label(row(container(mixed, content = Content.CHANGED))))
        assertNull("a container shown only for its children has no labels at all", ChangesInside.label(row(container(mixed, content = Content.UNCHANGED))))
    }

    @Test
    fun `test outline 30 R5 no behaviour change inside gives no count`() {
        assertNull(ChangesInside.label(row(container(listOf(method("d", 65, content = Content.FORMATTING_ONLY))))))
    }

    @Test
    fun `test outline 30 R6 hidden rows do not count`() {
        val item = row(container(mixed), hidden = setOf(ChangeType.ADDED, ChangeType.REMOVED))
        assertEquals("1 change inside", ChangesInside.label(item))
    }

    @Test
    fun `test outline 30 R8 find in the outline matches the count`() {
        val query = OutlineFind.Query.of("changes inside")!!
        assertTrue(query.matches(row(container(mixed)), quiet = true))
        val noCount = row(container(listOf(method("d", 65, content = Content.FORMATTING_ONLY))))
        assertFalse("a quiet class with nothing inside has no count to match", query.matches(noCount, quiet = true))
    }

    @Test
    fun `test outline 30 R2 a renamed class counts too`() {
        // outline/30 R2, relationships/04 R25
        val inner = OutlineItem(ItemKind.CHANGE, "method total()", listOf(Tag.CHANGED))
        val item = OutlineItem(ItemKind.CHANGE, "class Cart → Basket", listOf(Tag.RENAMED), children = listOf(inner))
        assertEquals("1 change inside", ChangesInside.label(item))
    }
}
