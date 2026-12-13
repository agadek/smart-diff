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
import org.junit.Assert.assertNull
import org.junit.Test

/** Old and new signature (outline/22), without the IDE. */
class SignatureTitlesTest {

    private fun row(node: ChangeNode): OutlineItem {
        val text = "class A {\n  void applyDiscount() {}\n}\n"
        val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(node))
        return OutlineModel.build(result, text, text, formattingInline = false).single()
    }

    private fun changed(old: String?, new: String, kind: DeclarationKind = DeclarationKind.METHOD) = ChangeNode(
        Subject.Declaration(kind, "applyDiscount", new),
        TextRange(10, 36), TextRange(10, 36), Presence.MATCHED,
        signatureChanged = true, oldSignature = old, content = Content.CHANGED,
    )

    @Test
    fun `test outline 22 R2 R3 a changed parameter type shows old and new`() {
        val item = row(changed("Order, double", "Order, BigDecimal"))
        assertEquals("method applyDiscount(Order, double → BigDecimal)", SignatureTitles.signatureTitle(item))
        assertEquals("method applyDiscount(Order, double → BigDecimal)", SignatureTitles.shown(item))
        assertEquals("the row's own title stays for paths and marks", "method applyDiscount(Order, BigDecimal)", item.title)
    }

    @Test
    fun `test outline 22 R4 added and removed parameters are marked`() {
        assertEquals("Order, +int", SignatureTitles.diff("Order", "Order, int"))
        assertEquals("${SignatureTitles.MINUS}Order, int", SignatureTitles.diff("Order, int", "int"))
        assertEquals("+Order", SignatureTitles.diff("", "Order"))
        assertEquals("${SignatureTitles.MINUS}Order", SignatureTitles.diff("Order", ""))
    }

    @Test
    fun `test outline 22 R5 a reorder and a mixed change`() {
        assertEquals("+b, a, ${SignatureTitles.MINUS}b", SignatureTitles.diff("a, b", "b, a"))
        assertEquals("String, int → long, +boolean", SignatureTitles.diff("String, int", "String, long, boolean"))
    }

    @Test
    fun `test outline 22 R3 parameters are split outside brackets`() {
        assertEquals(listOf("Map<String, Int>", "(Int) -> Unit", "x"), SignatureTitles.parameters("Map<String, Int>, (Int) -> Unit, x"))
        assertEquals(emptyList<String>(), SignatureTitles.parameters(""))
        assertEquals("Map<String, Int> → Map<String, Long>", SignatureTitles.diff("Map<String, Int>", "Map<String, Long>"))
    }

    @Test
    fun `test outline 22 R6 a row without an old signature keeps its title`() {
        val item = row(changed(null, "Order, BigDecimal"))
        assertNull(SignatureTitles.signatureTitle(item))
        assertEquals(item.title, SignatureTitles.shown(item))
    }

    @Test
    fun `test outline 22 R7 a rename candidate keeps its own title`() {
        @Suppress("DEPRECATION")
        val node = changed("Order, double", "Order, BigDecimal").copy(renamedFrom = Subject.Declaration(DeclarationKind.METHOD, "discount", "Order, double"))
        assertNull(SignatureTitles.signatureTitle(row(node)))
    }
}
