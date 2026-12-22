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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order of outline/23 on rows built from a result, without an editor. */
class RiskOrderTest {

    private val text = "x".repeat(1000)
    private var next = 0

    private fun at(): TextRange = TextRange(next, next + 5).also { next += 10 }

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")

    private fun matched(name: String, content: Content = Content.UNCHANGED, moved: Boolean = false, children: List<ChangeNode> = emptyList()) =
        ChangeNode(method(name), at(), at(), Presence.MATCHED, moved = moved, content = content, children = children)

    private fun cls(name: String, moved: Boolean = false, content: Content = Content.UNCHANGED, children: List<ChangeNode>) =
        ChangeNode(Subject.Declaration(DeclarationKind.CLASS, name, null), at(), at(), Presence.MATCHED, moved = moved, content = content, children = children)

    private fun added(name: String) = ChangeNode(method(name), null, at(), Presence.ADDED)

    private fun rows(vararg changes: ChangeNode, formattingInline: Boolean = true): List<OutlineItem> =
        OutlineModel.build(
            ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = changes.toList()), text, text, formattingInline,
        )

    private fun titles(items: List<OutlineItem>): List<String> = items.map { it.title }

    @Test
    fun `R2 R3 R5 behaviour changes come first and keep their file order`() {
        // outline/23-riskiest-changes-first R2, R3, R5
        val items = rows(
            matched("a", moved = true),
            matched("b", Content.FORMATTING_ONLY),
            matched("c", Content.CHANGED),
            matched("d", moved = true),
            added("e"),
            matched("f", Content.CHANGED, moved = true),
        )
        assertEquals(
            listOf("method c()", "method e()", "method f()", "method a()", "method b()", "method d()"),
            titles(RiskOrder.sort(items)),
        )
    }

    @Test
    fun `R4 R6 a container ranks by the rows under it and keeps them`() {
        // outline/23-riskiest-changes-first R4, R6
        val items = rows(
            cls("Quiet", children = listOf(matched("q", moved = true))),
            cls("Moved", moved = true, children = listOf(matched("m", moved = true), matched("n", Content.CHANGED))),
            cls("Busy", children = listOf(matched("p", Content.FORMATTING_ONLY), matched("r", Content.CHANGED))),
        )
        val sorted = RiskOrder.sort(items)
        assertEquals(listOf("class Moved", "class Busy", "class Quiet"), titles(sorted))
        assertEquals("inside each container too", listOf("method n()", "method m()"), titles(sorted[0].children))
        assertEquals(listOf("method r()", "method p()"), titles(sorted[1].children))
    }

    @Test
    fun `R7 groups stay after the declaration rows`() {
        // outline/23-riskiest-changes-first R7
        val items = rows(
            matched("a", Content.FORMATTING_ONLY),
            matched("b", moved = true),
            matched("c", Content.CHANGED),
            formattingInline = false,
        )
        val sorted = RiskOrder.sort(items)
        assertEquals(listOf(ItemKind.CHANGE, ItemKind.CHANGE, ItemKind.FORMATTING_GROUP), sorted.map { it.kind })
        assertEquals(listOf("method c()", "method b()"), titles(sorted.take(2)))
    }

    @Test
    fun `R8 sections and relationship rows keep their order`() {
        // outline/23-riskiest-changes-first R8
        val relationship = OutlineItem(ItemKind.RELATIONSHIP, "moved a")
        val other = listOf(
            OutlineItem(ItemKind.CHANGE, "b", listOf(Tag.MOVED)),
            OutlineItem(ItemKind.CHANGE, "c", listOf(Tag.CHANGED)),
        )
        val items = listOf(
            OutlineItem(ItemKind.SECTION, "Refactorings", children = listOf(relationship)),
            OutlineItem(ItemKind.SECTION, "Other changes", children = other),
        )
        val sorted = RiskOrder.sort(items)
        assertEquals(listOf("Refactorings", "Other changes"), titles(sorted))
        assertSame(items[0], sorted[0])
        assertEquals(listOf("c", "b"), titles(sorted[1].children))
    }

    @Test
    fun `R11 rows already in order are returned as they are`() {
        // outline/23-riskiest-changes-first R11
        val items = rows(matched("a", Content.CHANGED), matched("b", moved = true))
        assertSame(items, RiskOrder.sort(items))
    }

    @Test
    fun `R10 the reviewed flag is kept on a reordered container`() {
        // outline/23-riskiest-changes-first R10
        val container = OutlineItem(
            ItemKind.CHANGE, "class A",
            children = listOf(OutlineItem(ItemKind.CHANGE, "b", listOf(Tag.MOVED)), OutlineItem(ItemKind.CHANGE, "c", listOf(Tag.CHANGED))),
        ).also { it.reviewed = true }
        val sorted = RiskOrder.sort(listOf(container))
        assertTrue(sorted[0].reviewed)
        assertEquals(listOf("c", "b"), titles(sorted[0].children))
    }

    @Test
    fun `R3 a confirmed rename is quiet and a rename candidate is a behaviour change`() {
        // outline/23-riskiest-changes-first R3, relationships/04-rename-grouping R25
        fun row(title: String, vararg tags: Tag) = OutlineItem(ItemKind.CHANGE, title, tags.toList())
        val sorted = RiskOrder.sort(listOf(row("renamed()", Tag.RENAMED), row("moved()", Tag.MOVED), row("candidate()", Tag.RENAME_CANDIDATE), row("both()", Tag.RENAMED, Tag.CHANGED)))
        assertEquals(listOf("candidate()", "both()", "renamed()", "moved()"), titles(sorted))
    }
}
