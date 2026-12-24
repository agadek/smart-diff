package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The order the review navigation steps through the outline's rows in (outline/16), without a viewer. */
class ReviewNavigationTest {

    private val a = node("a")
    private val b = node("b")
    private val c = node("c")
    private val formatting = node("f", content = Content.FORMATTING_ONLY)
    private val outer = container("Outer", a, b)
    private val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(outer, c, formatting))

    /** The container tree's rows: `Outer` (a container), `a`, `b`, `c`, the formatting-only group and `f`. */
    private fun rows(hidden: Set<ChangeType> = emptySet(), reviewed: Set<ChangeNode> = emptySet(), hideReviewed: Boolean = false) =
        ReviewNavigation.rows(OutlineModel.build(result, "", "", false, hidden, WhitespacePolicy.INSIGNIFICANT, false, reviewed, hideReviewed))

    private fun titles(rows: List<ReviewNavigation.Row>) = rows.filter { it.isChange }.map { it.item.title }

    private fun title(rows: List<ReviewNavigation.Row>, index: Int?) = index?.let { rows[it].item.title }

    private fun index(rows: List<ReviewNavigation.Row>, title: String) = rows.indexOfFirst { it.item.title == title }

    private fun unreviewed(reviewed: Set<ChangeNode>): (OutlineItem) -> Boolean = { item -> item.node != null && item.node !in reviewed }

    // outline/16-review-navigation R5, R10
    @Test
    fun `test outline 16 R5 R10 groups, containers, evidence and hidden rows are skipped`() {
        assertEquals(listOf("class Outer", "method a()", "method b()", "method c()", "Formatting-only (1)", "method f()"), rows().map { it.item.title })
        assertEquals(listOf("method a()", "method b()", "method c()", "method f()"), titles(rows()))
        assertEquals("a hidden type is gone", listOf("method f()"), titles(rows(hidden = setOf(ChangeType.CHANGED))))
        assertEquals("a reviewed row is gone with Hide Reviewed", listOf("method b()", "method c()", "method f()"), titles(rows(reviewed = setOf(a), hideReviewed = true)))
        val evidence = OutlineItem(ItemKind.RELATIONSHIP, "r", children = listOf(OutlineItem(ItemKind.USAGE, "u"), OutlineItem(ItemKind.EVIDENCE, "e")))
        assertEquals(listOf("r"), titles(ReviewNavigation.rows(listOf(evidence))))
    }

    // outline/16-review-navigation R5, R18
    @Test
    fun `test outline 16 R5 R18 next and previous change`() {
        val rows = rows()
        assertEquals("method a()", title(rows, ReviewNavigation.next(rows, null)))
        assertEquals("method a()", title(rows, ReviewNavigation.next(rows, index(rows, "class Outer"))))
        assertEquals("method c()", title(rows, ReviewNavigation.next(rows, index(rows, "method b()"))))
        assertEquals("the group is skipped", "method f()", title(rows, ReviewNavigation.next(rows, index(rows, "method c()"))))
        assertNull("nothing below the last row", ReviewNavigation.next(rows, rows.lastIndex))
        assertEquals("method f()", title(rows, ReviewNavigation.previous(rows, null)))
        assertEquals("method c()", title(rows, ReviewNavigation.previous(rows, rows.lastIndex)))
        assertNull("only the container is above", ReviewNavigation.previous(rows, index(rows, "method a()")))
        assertNull(ReviewNavigation.next(emptyList(), null))
        assertNull(ReviewNavigation.previous(emptyList(), null))
    }

    // outline/16-review-navigation R2, R3
    @Test
    fun `test outline 16 R2 R3 the next unreviewed row is below, then from the top`() {
        val rows = rows()
        fun next(from: String?, vararg reviewed: ChangeNode) =
            title(rows, ReviewNavigation.nextUnreviewed(rows, from?.let { index(rows, it) }, unreviewed(reviewed.toSet())))
        assertEquals("method b()", next("method a()", a))
        assertEquals("a reviewed row is skipped", "method c()", next("method a()", a, b))
        assertEquals("it continues from the top", "method a()", next("method f()", formatting))
        assertEquals("method b()", next("method f()", formatting, a))
        assertEquals("no selection starts at the top", "method b()", next(null, a))
        assertEquals("a row that is not a change only moves on", "method a()", next("class Outer"))
    }

    // outline/16-review-navigation R19
    @Test
    fun `test outline 16 R19 a row no mark can be put on is passed`() {
        val rows = ReviewNavigation.rows(listOf(OutlineItem(ItemKind.CHANGE, "x"), OutlineItem(ItemKind.UNANALYZED_RANGE, "u"), OutlineItem(ItemKind.CHANGE, "y")))
        assertEquals("y", title(rows, ReviewNavigation.nextUnreviewed(rows, 0) { it.kind == ItemKind.CHANGE && it.title == "y" }))
        assertEquals("Next Change stops at it", "u", title(rows, ReviewNavigation.next(rows, 0)))
    }

    // outline/16-review-navigation R4
    @Test
    fun `test outline 16 R4 nothing left keeps the selection`() {
        val rows = rows()
        val all = unreviewed(setOf(a, b, c, formatting))
        for (from in rows.indices) assertNull(ReviewNavigation.nextUnreviewed(rows, from, all))
        assertNull("the selected row itself is not next", ReviewNavigation.nextUnreviewed(rows, index(rows, "method b()"), unreviewed(setOf(a, c, formatting))))
    }

    // outline/16-review-navigation R11
    @Test
    fun `test outline 16 R11 the refactorings view steps through relationships and other changes`() {
        val rename = Relationship(
            setOf(RelationshipKind.RENAME),
            listOf(RelationshipEndpoint(method("old"), TextRange(50, 51))),
            listOf(RelationshipEndpoint(method("new"), TextRange(50, 51))),
            Confidence.HIGH,
            listOf(Evidence.Name("old", "new"), Evidence.Reference(method("new"), TextRange(60, 61), TextRange(60, 61))),
        )
        val text = "x".repeat(100)
        val rows = ReviewNavigation.rows(RefactoringsModel.build(result.copy(relationships = listOf(rename)), text, text, formattingInline = false))
        assertEquals(listOf("rename old → new, 1 usage", "method a()", "method b()", "method c()", "method f()"), titles(rows))
        val none = ReviewNavigation.rows(RefactoringsModel.build(result, "", "", formattingInline = false))
        assertEquals("the placeholder is not a change", listOf("method a()", "method b()", "method c()", "method f()"), titles(none))
    }

    // outline/16-review-navigation R17
    @Test
    fun `test outline 16 R17 mark and next with Hide Reviewed on`() {
        fun markAndNext(selected: String, already: Set<ChangeNode>, marked: ChangeNode): String? {
            val before = rows(reviewed = already, hideReviewed = true)
            val reviewed = already + marked
            val after = rows(reviewed = reviewed, hideReviewed = true)
            assertNull("the marked row left the tree", ReviewNavigation.find(after, before[index(before, selected)].item))
            val next = ReviewNavigation.nextUnreviewed(before, index(before, selected), unreviewed(reviewed)) ?: return null
            val place = ReviewNavigation.find(after, before[next].item)
            assertNotNull("the next row is in the new tree", place)
            return after[place!!].item.title
        }
        assertEquals("method b()", markAndNext("method a()", emptySet(), a))
        assertEquals("the row after the marked row's old place", "method c()", markAndNext("method b()", emptySet(), b))
        assertEquals("from the last row to the top", "method a()", markAndNext("method f()", emptySet(), formatting))
        assertEquals("method c()", markAndNext("method f()", setOf(a, b), formatting))
        assertNull(markAndNext("method f()", setOf(a, b, c), formatting))
    }

    // outline/16-review-navigation R2
    @Test
    fun `test outline 16 R2 rows with the same title are told apart`() {
        val first = node("same", start = 10)
        val second = node("same", start = 20)
        fun build() = ReviewNavigation.rows(OutlineModel.build(ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = listOf(first, second)), "", "", false))
        val before = build()
        val after = build()
        assertEquals(0, ReviewNavigation.find(after, before[0].item))
        assertEquals(1, ReviewNavigation.find(after, before[1].item))
    }

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")

    private fun node(name: String, content: Content = Content.CHANGED, start: Int = 0) =
        ChangeNode(method(name), TextRange(start, start + 1), TextRange(start, start + 1), Presence.MATCHED, content = content)

    private fun container(name: String, vararg children: ChangeNode) = ChangeNode(
        Subject.Declaration(DeclarationKind.CLASS, name, null), TextRange(0, 9), TextRange(0, 9), Presence.MATCHED, children = children.toList(),
    )

    // outline/26-review-buttons R25, R26
    @Test
    fun `test outline 26 R25 R26 mark and next passes flagged rows and Next Change stops at them`() {
        val rows = ReviewNavigation.rows(
            OutlineModel.build(result, "", "", false, emptySet(), WhitespacePolicy.INSIGNIFICANT, false, setOf(a), false, later = setOf(b)),
        )
        val toDo: (OutlineItem) -> Boolean = { item -> item.node != null && item.node !in setOf(a, b) }
        assertEquals("a flagged row is passed", "method c()", title(rows, ReviewNavigation.nextUnreviewed(rows, index(rows, "method a()"), toDo)))
        assertEquals("Next Change stops at it", "method b()", title(rows, ReviewNavigation.next(rows, index(rows, "method a()"))))
        assertEquals("Previous Change stops at it", "method b()", title(rows, ReviewNavigation.previous(rows, index(rows, "method c()"))))
        assertNull(ReviewNavigation.nextUnreviewed(rows, null) { item -> item.node != null && item.node !in setOf(a, b, c, formatting) })
        assertEquals("All changes reviewed, 1 to review later", OutlinePanel.allReviewedText(0, 1))
        assertEquals(OutlinePanel.ALL_REVIEWED, OutlinePanel.allReviewedText(0, 0))
    }
}
