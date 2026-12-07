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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which declarations get a relationship marker, and which rows it leads to (outline/19), without an editor. */
class RelationshipTargetsTest {

    private val text = "x".repeat(200)

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")

    private fun at(start: Int) = TextRange(start, start + 5)

    /** Moved, renamed and changed; code was extracted out of it into [target], and [gone] was inlined into it. */
    private val main = ChangeNode(method("sum"), at(10), at(50), Presence.MATCHED, moved = true, content = Content.CHANGED, renamedFrom = method("total"))
    private val target = ChangeNode(method("helper"), null, at(70), Presence.ADDED)
    private val gone = ChangeNode(method("gone"), at(30), null, Presence.REMOVED)
    private val plain = ChangeNode(method("plain"), at(90), at(90), Presence.MATCHED, content = Content.CHANGED)
    private val reference = Evidence.Reference(method("sum"), at(90), at(90))

    private val move = link(RelationshipKind.MOVE, "total", 10, "sum", 50)
    private val rename = link(RelationshipKind.RENAME, "total", 10, "sum", 50, listOf(Evidence.Name("total", "sum"), reference))
    private val extraction = link(RelationshipKind.EXTRACT, "total", 10, "helper", 70)
    private val inlining = link(RelationshipKind.INLINE, "gone", 30, "sum", 50)

    private fun link(kind: RelationshipKind, old: String, oldStart: Int, new: String, newStart: Int, evidence: List<Evidence> = emptyList()) = Relationship(
        setOf(kind),
        listOf(RelationshipEndpoint(method(old), at(oldStart))),
        listOf(RelationshipEndpoint(method(new), at(newStart))),
        Confidence.HIGH,
        evidence,
    )

    private fun result(vararg relationships: Relationship, changes: List<ChangeNode> = listOf(main, target, gone, plain)) =
        ComparisonResult(EngineId("e"), "1", Status.ANALYZED, changes = changes, relationships = relationships.toList())

    private fun targets(
        result: ComparisonResult,
        view: OutlineView,
        hidden: Set<ChangeType> = emptySet(),
        hiddenKinds: Set<RelationshipKind> = emptySet(),
    ): List<RelationshipTarget> {
        val items = if (view == OutlineView.REFACTORINGS) {
            RefactoringsModel.build(result, text, text, formattingInline = false, hidden = hidden, hiddenKinds = hiddenKinds)
        } else {
            OutlineModel.build(result, text, text, false, hidden)
        }
        return RelationshipTargets.from(items, result, view)
    }

    private fun shown(targets: List<RelationshipTarget>) = targets.map { target -> Triple(target.oldRange?.start, target.newRange?.start, target.rows.map { it.title }) }

    // outline/19-relationship-gutter-marker R2, R3
    @Test
    fun `test outline 19 R2 R3 a moved, extracted-from and renamed method is one target with three rows`() {
        val result = result(move, rename, extraction)
        for (view in OutlineView.entries) {
            assertEquals(
                "$view",
                setOf(
                    Triple<Int?, Int?, Set<String>>(10, 50, setOf("moved total → sum", "rename total → sum, 1 usage", "extracted helper from total")),
                    Triple<Int?, Int?, Set<String>>(null, 70, setOf("extracted helper from total")),
                ),
                shown(targets(result, view)).map { (old, new, titles) -> Triple(old, new, titles.toSet()) }.toSet(),
            )
        }
        assertEquals("in line order", listOf(50, 70), targets(result, OutlineView.CONTAINER_TREE).map { it.newRange!!.start })
    }

    // outline/19-relationship-gutter-marker R2
    @Test
    fun `test outline 19 R2 a declaration is marked on each side where it exists`() {
        val inlined = targets(result(inlining), OutlineView.CONTAINER_TREE)
        assertEquals(setOf(30 to null, 10 to 50), inlined.map { it.oldRange?.start to it.newRange?.start }.toSet())
        assertTrue("a rename no usage follows has no marker", targets(result(link(RelationshipKind.RENAME, "total", 10, "sum", 50)), OutlineView.CONTAINER_TREE).isEmpty())
        val both = rename.copy(kinds = setOf(RelationshipKind.RENAME, RelationshipKind.MOVE), evidence = emptyList())
        assertEquals("but with a move it has", 1, targets(result(both), OutlineView.CONTAINER_TREE).size)
        assertTrue("no relationship, no marker", targets(result(), OutlineView.REFACTORINGS).isEmpty())
    }

    // outline/19-relationship-gutter-marker R8
    @Test
    fun `test outline 19 R8 hidden relationships are not listed and a declaration left with none has no target`() {
        val result = result(move, extraction)
        assertEquals(
            listOf(Triple<Int?, Int?, List<String>>(10, 50, listOf("moved total → sum"))),
            shown(targets(result, OutlineView.REFACTORINGS, hiddenKinds = setOf(RelationshipKind.EXTRACT))),
        )
        assertTrue(targets(result, OutlineView.REFACTORINGS, hiddenKinds = setOf(RelationshipKind.EXTRACT, RelationshipKind.MOVE)).isEmpty())
        // The change type filter takes the added method's row out of the container tree.
        assertEquals(listOf(50), targets(result, OutlineView.CONTAINER_TREE, hidden = setOf(ChangeType.ADDED)).map { it.newRange!!.start })
    }

    // outline/19-relationship-gutter-marker R4, R8
    @Test
    fun `test outline 19 R8 a kind hidden in the refactorings view stays in the container tree`() {
        val result = result(move, extraction)
        val hiddenKinds = setOf(RelationshipKind.MOVE)
        val method = targets(result, OutlineView.CONTAINER_TREE, hiddenKinds = hiddenKinds).single { it.newRange == at(50) }
        assertEquals(listOf("moved total → sum", "extracted helper from total"), method.rows.map { it.title })
        assertEquals(
            "a moved method without another relationship keeps the move marker",
            setOf(RelationshipKind.MOVE),
            targets(result(move), OutlineView.CONTAINER_TREE, hiddenKinds = hiddenKinds).single().rows.single().kinds,
        )
        assertEquals(
            "the refactorings view follows the filter",
            listOf("extracted helper from total"),
            targets(result, OutlineView.REFACTORINGS, hiddenKinds = hiddenKinds).single { it.newRange == at(50) }.rows.map { it.title },
        )
    }

    // outline/19-relationship-gutter-marker R8, R15
    @Test
    fun `test outline 19 R15 a row the tree shows only as a container has no target`() {
        val outer = ChangeNode(
            Subject.Declaration(DeclarationKind.CLASS, "Outer", null), TextRange(0, 40), TextRange(40, 80), Presence.MATCHED, moved = true,
            children = listOf(ChangeNode(method("inner"), at(5), at(45), Presence.MATCHED, content = Content.CHANGED)),
        )
        val moved = Relationship(
            setOf(RelationshipKind.MOVE),
            listOf(RelationshipEndpoint(outer.subject, outer.oldRange!!)), listOf(RelationshipEndpoint(outer.subject, outer.newRange!!)),
            Confidence.HIGH, emptyList(),
        )
        val result = result(moved, changes = listOf(outer))
        assertEquals(1, targets(result, OutlineView.CONTAINER_TREE).size)
        assertTrue(targets(result, OutlineView.CONTAINER_TREE, hidden = setOf(ChangeType.MOVED)).isEmpty())
    }

    // outline/19-relationship-gutter-marker R6, R7, R15
    @Test
    fun `test outline 19 R15 the rows the relationships lead to`() {
        val result = result(move, extraction, inlining)
        val tree = targets(result, OutlineView.CONTAINER_TREE).single { it.newRange == at(50) }.rows.associate { it.title to it.path.steps.last().title }
        val own = OutlineModel.title(main)
        assertEquals(
            mapOf("moved total → sum" to own, "extracted helper from total" to "method helper()", "inlined gone into sum" to "method gone()"),
            tree,
        )
        val back = targets(result, OutlineView.CONTAINER_TREE).single { it.newRange == at(70) }.rows.single()
        assertEquals("the other end's way back", own, back.path.steps.last().title)
        val hidden = targets(result, OutlineView.CONTAINER_TREE, hidden = setOf(ChangeType.ADDED)).single { it.newRange == at(50) }.rows
        assertEquals("the own row while the other end is hidden", own, hidden.single { it.title.startsWith("extracted") }.path.steps.last().title)

        val view = targets(result, OutlineView.REFACTORINGS).flatMap { it.rows }
        assertTrue("the refactorings view leads to the relationship's row", view.all { it.path.steps.map { step -> step.title } == listOf("Refactorings", it.title) })
    }

    // outline/19-relationship-gutter-marker R2, R15, R16
    @Test
    fun `test outline 19 R15 R16 a code move is listed on its declaration and leads to its own row`() {
        val move = io.github.agadek.smartdiff.engine.api.CodeMove(
            oldRange = TextRange(91, 92), newRange = TextRange(93, 94), source = method("plain"), sourceRange = at(90), content = Content.UNCHANGED,
        )
        val changed = plain.copy(codeMoves = listOf(move))
        val link = link(RelationshipKind.CODE_MOVE, "plain", 90, "plain", 90, listOf(Evidence.Content(1, 1, TextRange(91, 92), TextRange(93, 94))))
        val result = result(link, changes = listOf(changed))
        val target = targets(result, OutlineView.CONTAINER_TREE).single()
        assertEquals("one target at the declaration", at(90) to at(90), target.oldRange to target.newRange)
        assertEquals("moved code in plain", target.rows.single().title)
        assertTrue(target.rows.single().path.steps.last().title, target.rows.single().path.steps.last().kind == ItemKind.CODE_MOVE)
        val items = OutlineModel.build(result, text, text, false)
        assertNull("the statements' own marker is elsewhere", MovedCodeMarkers.targets(items).firstOrNull { it.newRange.start == 90 })
        assertEquals(listOf(93), MovedCodeMarkers.targets(items).map { it.newRange.start })
    }
}
