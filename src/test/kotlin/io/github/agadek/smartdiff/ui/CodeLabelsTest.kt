package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The code labels of outline/24 taken from rows, without an editor. */
class CodeLabelsTest {

    private fun row(
        title: String,
        vararg tags: Tag,
        old: TextRange? = TextRange(0, 5),
        new: TextRange? = TextRange(10, 15),
        note: String? = null,
        children: List<OutlineItem> = emptyList(),
        reviewed: Boolean = false,
    ) = OutlineItem(ItemKind.CHANGE, title, tags.toList(), old, new, children = children, note = note, reviewed = reviewed)

    @Test
    fun `test outline 24 R2 R4 quieter labels get a code label and diff-coloured ones do not`() {
        // outline/24-labels-in-the-code R2, R4
        val rows = listOf(
            row("moved()", Tag.MOVED),
            row("formatted()", Tag.FORMATTING_ONLY),
            row("changed()", Tag.CHANGED),
            row("signature()", Tag.SIGNATURE_CHANGED),
            row("added()", Tag.ADDED, old = null),
            row("removed()", Tag.REMOVED, new = null),
        )
        assertEquals(listOf("moved", "formatting-only"), CodeLabels.targets(rows).map { it.text })
    }

    @Test
    fun `test outline 24 R3 R4 the labels then the note, without changed or reviewed`() {
        // outline/24-labels-in-the-code R3, R4
        assertEquals("moved", CodeLabels.text(row("a()", Tag.MOVED, Tag.CHANGED)))
        assertEquals("rename candidate, moved", CodeLabels.text(row("a()", Tag.RENAME_CANDIDATE, Tag.MOVED)))
        assertEquals("comment-only, moved to Other.java", CodeLabels.text(row("a()", Tag.COMMENT_ONLY, note = "moved to Other.java")))
        assertEquals("extracted from summary", CodeLabels.text(row("a()", Tag.ADDED, note = "extracted from summary")))
        assertEquals("moved", CodeLabels.text(row("a()", Tag.MOVED, reviewed = true)))
        assertEquals("", CodeLabels.text(row("a()", Tag.CHANGED, reviewed = true)))
    }

    @Test
    fun `test outline 24 R2 a container shown for its children gets none`() {
        // outline/24-labels-in-the-code R2
        val child = row("inner()", Tag.REWRITE_ONLY, old = TextRange(20, 25), new = TextRange(30, 35))
        val targets = CodeLabels.targets(listOf(row("Outer", children = listOf(child))))
        assertEquals(listOf(CodeLabelTarget(20, 30, "rewrite-only")), targets)
    }

    @Test
    fun `test outline 24 R2 only declaration rows`() {
        // outline/24-labels-in-the-code R2
        val group = OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only", listOf(Tag.FORMATTING_ONLY), children = listOf(row("f()", Tag.FORMATTING_ONLY)))
        val region = OutlineItem(ItemKind.FILE_REGION, "File region", listOf(Tag.FORMATTING_ONLY), TextRange(0, 3), TextRange(0, 3))
        assertEquals(
            "the group's declaration row only, not the group or the file region",
            listOf(CodeLabelTarget(0, 10, "formatting-only")),
            CodeLabels.targets(listOf(group, region)),
        )
    }

    @Test
    fun `test outline 24 R5 R6 targets keep each side's start in tree order`() {
        // outline/24-labels-in-the-code R5, R6
        val removed = row("gone()", Tag.REMOVED, Tag.MOVED, new = null, old = TextRange(40, 45))
        val moved = row("moved()", Tag.MOVED, old = TextRange(50, 55), new = TextRange(5, 9))
        assertEquals(
            listOf(CodeLabelTarget(40, null, "moved"), CodeLabelTarget(50, 5, "moved")),
            CodeLabels.targets(listOf(removed, moved)),
        )
    }

    @Test
    fun `test outline 24 R7 a long label is cut`() {
        // outline/24-labels-in-the-code R7
        val exact = "x".repeat(CodeLabels.MAX_LENGTH)
        assertEquals(exact, CodeLabels.text(row("a()", note = exact)))
        val long = CodeLabels.text(row("a()", Tag.MOVED, note = "y".repeat(100)))
        assertEquals(CodeLabels.MAX_LENGTH, long.length)
        assertTrue(long.startsWith("moved, yyy"))
        assertTrue(long.endsWith("y…"))
    }
}
