package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** outline/41-colors-by-kind-of-change R4 to R8, R24 */
class KindLinesTest {

    // Lines: 0 class, 1 a(), 2 blank, 3 b(), 4 blank, 5 c(), 6 }, 7 blank after the last line break, 8 the empty end.
    private val text = "class A {\n    int a() { return 1; }\n\n    int b() { return 2; }\n\n    int c() { return 3; }\n}\n\n"

    private fun range(from: String, to: String): TextRange {
        val start = text.indexOf(from)
        return TextRange(start, text.indexOf(to, start) + to.length)
    }

    private fun row(from: String, to: String, vararg tags: Tag, children: List<OutlineItem> = emptyList(), links: List<CrossFileLink> = emptyList()) =
        OutlineItem(ItemKind.CHANGE, from, tags.toList(), range(from, to), range(from, to), children = children, crossFileLinks = links)

    private fun kinds(vararg rows: OutlineItem) = KindLines.of(rows.toList(), null, text, text)

    /** The kind of a change of [lines] on both sides. */
    private fun KindLines.both(lines: IntRange) = kindOf(lines.first, lines.last + 1, lines.first, lines.last + 1)

    @Test
    fun `a quiet row takes the highest of its labels`() {
        // R4: moved > usages renamed (renamed counts) > rewrite-only > comment-only > formatting-only.
        assertEquals(ChangeKind.MOVED, kinds(row("int a()", "1; }", Tag.MOVED, Tag.FORMATTING_ONLY)).both(1..1))
        assertEquals(ChangeKind.USAGES_RENAMED, kinds(row("int a()", "1; }", Tag.RENAMED, Tag.COMMENT_ONLY)).both(1..1))
        assertEquals(ChangeKind.USAGES_RENAMED, kinds(row("int a()", "1; }", Tag.USAGES_RENAMED)).both(1..1))
        assertEquals(ChangeKind.REWRITE_ONLY, kinds(row("int a()", "1; }", Tag.REWRITE_ONLY, Tag.COMMENT_ONLY)).both(1..1))
        assertEquals(ChangeKind.COMMENT_ONLY, kinds(row("int a()", "1; }", Tag.COMMENT_ONLY, Tag.FORMATTING_ONLY)).both(1..1))
        assertEquals(ChangeKind.FORMATTING_ONLY, kinds(row("int a()", "1; }", Tag.FORMATTING_ONLY)).both(1..1))
    }

    @Test
    fun `a rename candidate and a changed row are must-read, shaped by their sides`() {
        // R4, R6, R8: a rename candidate is a behaviour change.
        assertEquals(ChangeKind.CHANGED, kinds(row("int a()", "1; }", Tag.RENAME_CANDIDATE)).both(1..1))
        assertEquals(ChangeKind.CHANGED, kinds(row("int a()", "1; }", Tag.MOVED, Tag.CHANGED)).both(1..1))
        val changed = kinds(row("int a()", "1; }", Tag.CHANGED))
        assertEquals(ChangeKind.REMOVED, changed.kindOf(1, 2, 1, 1))
        assertEquals(ChangeKind.ADDED, changed.kindOf(1, 1, 1, 2))
    }

    @Test
    fun `the innermost row wins, line by line`() {
        // R4, R8: a moved class with a changed method inside it.
        val inner = row("int b()", "2; }", Tag.CHANGED)
        val lines = kinds(row("class A", "\n}", Tag.MOVED, children = listOf(inner)))
        assertEquals(ChangeKind.MOVED, lines.both(1..1))
        assertEquals(ChangeKind.CHANGED, lines.both(3..3))
        // R8: a change across the moved and the changed lines is changed.
        assertEquals(ChangeKind.CHANGED, lines.both(1..3))
        // A quiet row inside a changed one keeps its own kind.
        val reformatted = kinds(row("class A", "\n}", Tag.CHANGED, children = listOf(row("int c()", "3; }", Tag.FORMATTING_ONLY))))
        assertEquals(ChangeKind.FORMATTING_ONLY, reformatted.both(5..5))
    }

    @Test
    fun `blank lines are judged only when a change has no other line`() {
        // R5: the blank line 2 between a moved a() and a reformatted b() takes the moved a() with it.
        val lines = kinds(row("int a()", "1; }", Tag.MOVED), row("int b()", "2; }", Tag.FORMATTING_ONLY))
        assertEquals(ChangeKind.MOVED, lines.both(1..2))
        assertEquals(ChangeKind.MOVED, lines.both(1..3))
        // R4: a blank line no row covers is formatting-only; a non-blank one is must-read.
        assertEquals(ChangeKind.FORMATTING_ONLY, lines.both(4..4))
        assertEquals(ChangeKind.FORMATTING_ONLY, lines.both(7..7))
        assertEquals(ChangeKind.CHANGED, lines.both(5..5))
        // A blank line inside a quiet row has the row's kind.
        val inside = kinds(row("class A", "\n}", Tag.COMMENT_ONLY))
        assertEquals(ChangeKind.COMMENT_ONLY, inside.both(2..2))
    }

    @Test
    fun `an unanalyzed row keeps the diff's colors unless a must-read line is in the change`() {
        // R4, R7
        val lines = kinds(row("int a()", "1; }", Tag.UNANALYZED), row("int b()", "2; }", Tag.MOVED))
        assertNull(lines.both(1..1))
        assertNull(lines.both(1..3))
        assertEquals(ChangeKind.CHANGED, lines.both(1..5))
        val range = OutlineItem(ItemKind.UNANALYZED_RANGE, "lines", oldRange = range("int c()", "3; }"), newRange = range("int c()", "3; }"))
        assertNull(kinds(range).both(5..5))
    }

    @Test
    fun `a move to another file is moved only when its body is unchanged`() {
        // R4: `moved unchanged to …` against a move with edits.
        fun link(edits: Int?, kind: CrossFileKind = CrossFileKind.MOVE): CrossFileLink {
            val files = listOf(CrossFileFile("A.java", "A.java"), CrossFileFile("B.java", "B.java"))
            val candidate = MoveCandidate(true, Subject.Declaration(DeclarationKind.METHOD, "a", ""), TextRange(0, 10), OutlinePath.of(emptyList()), IntArray(0), -1)
            return CrossFileLink(true, candidate, 0, candidate, 1, files, "B.java", kind, edits = edits)
        }
        assertEquals(ChangeKind.MOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(0)))).kindOf(1, 2, 1, 1))
        assertEquals(ChangeKind.REMOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(2)))).kindOf(1, 2, 1, 1))
        assertEquals(ChangeKind.REMOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(null)))).kindOf(1, 2, 1, 1))
        assertEquals(ChangeKind.REMOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(0, CrossFileKind.EXTRACT)))).kindOf(1, 2, 1, 1))
        // relationships/14 R8: an end with several moves, such as a push down into two classes, is moved only when no
        // copy was edited, not by its first link alone.
        assertEquals(ChangeKind.MOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(0), link(0)))).kindOf(1, 2, 1, 1))
        assertEquals(ChangeKind.REMOVED, kinds(row("int a()", "1; }", Tag.REMOVED, links = listOf(link(0), link(2)))).kindOf(1, 2, 1, 1))
    }

    @Test
    fun `an edit makes its lines unknown and moves the lines after it`() {
        // R24: two lines inserted on the new side at line 2.
        val lines = kinds(row("int a()", "1; }", Tag.MOVED), row("int c()", "3; }", Tag.FORMATTING_ONLY))
        val edited = lines.edited(newSide = true, startLine = 2, oldEndLine = 3, newEndLine = 5)
        assertNull("the edited lines show the diff's colors", edited.kindOf(2, 3, 2, 5))
        assertEquals("the lines before keep their kind", ChangeKind.MOVED, edited.both(1..1))
        assertEquals("c() moved down two lines keeps its kind", ChangeKind.FORMATTING_ONLY, edited.kindOf(5, 6, 7, 8))
        assertFalse(edited == lines)
        assertTrue(KindLines.NONE.edited(true, 0, 1, 2).isEmpty)
    }

    @Test
    fun `a change that holds an edited line shows the diff's colors even with must-read lines`() {
        // R24: typing inside a changed method gives its change the diff's own colors until the next result.
        val lines = kinds(row("int a()", "1; }", Tag.CHANGED), row("int c()", "3; }", Tag.FORMATTING_ONLY))
        assertEquals(ChangeKind.CHANGED, lines.kindOf(0, 2, 0, 2))
        val edited = lines.edited(newSide = true, startLine = 1, oldEndLine = 2, newEndLine = 2)
        assertNull("the edited line of a() wins over its must-read lines", edited.kindOf(0, 2, 0, 2))
        assertNull("an edited line inside an added change", edited.kindOf(0, 0, 1, 2))
        assertEquals("c() keeps its kind", ChangeKind.FORMATTING_ONLY, edited.both(5..5))
        // R7 still holds for unanalyzed lines: must-read wins over unknown.
        val unanalyzed = kinds(row("int a()", "1; }", Tag.CHANGED), row("int b()", "2; }", Tag.UNANALYZED))
        assertEquals(ChangeKind.CHANGED, unanalyzed.kindOf(1, 4, 1, 4))
    }

    @Test
    fun `none colors nothing`() {
        // R24, R25
        assertTrue(KindLines.NONE.isEmpty)
        assertNull(KindLines.NONE.kindOf(0, 3, 0, 3))
        assertEquals(kinds(row("int a()", "1; }", Tag.MOVED)), kinds(row("int a()", "1; }", Tag.MOVED)))
    }
}
