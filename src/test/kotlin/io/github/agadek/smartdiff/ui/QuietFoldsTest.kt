package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The foldable declarations and fold spans of outline/25, without an editor. */
class QuietFoldsTest {

    private fun row(
        title: String,
        vararg tags: Tag,
        old: TextRange? = TextRange(0, 5),
        new: TextRange? = TextRange(10, 15),
        children: List<OutlineItem> = emptyList(),
        kind: ItemKind = ItemKind.CHANGE,
    ) = OutlineItem(kind, title, tags.toList(), old, new, children = children)

    @Test
    fun `test outline 25 R5 rows with only quiet labels are foldable`() {
        // outline/25-fold-quiet-declarations R5
        val rows = listOf(
            row("moved()", Tag.MOVED),
            row("formatted()", Tag.FORMATTING_ONLY),
            row("comments()", Tag.COMMENT_ONLY),
            row("rewritten()", Tag.REWRITE_ONLY),
            row("renamed()", Tag.RENAME_CANDIDATE, Tag.MOVED),
            row("changed()", Tag.CHANGED),
            row("movedAndChanged()", Tag.MOVED, Tag.CHANGED),
            row("signature()", Tag.SIGNATURE_CHANGED),
            row("added()", Tag.ADDED, old = null),
            row("removed()", Tag.REMOVED, new = null),
            row("uncertain()", Tag.UNCERTAIN),
            row("unanalyzed()", Tag.UNANALYZED),
            row("usages()", Tag.USAGES_RENAMED),
            row("none()", old = null, new = null),
        )
        assertEquals(
            listOf("moved", "formatting-only", "comment-only", "rewrite-only", "rename candidate, moved"),
            QuietFolds.targets(rows).map { it.labels },
        )
    }

    @Test
    fun `test outline 25 R5 R11 a quiet row with a changed child is not folded but its quiet children are`() {
        // outline/25-fold-quiet-declarations R5, R11
        val quietChild = row("inner()", Tag.FORMATTING_ONLY, old = TextRange(20, 25), new = TextRange(30, 35))
        val changedChild = row("other()", Tag.CHANGED)
        val outer = row("Outer", Tag.MOVED, children = listOf(quietChild, changedChild))
        assertEquals(listOf(TextRange(30, 35)), QuietFolds.targets(listOf(outer)).map { it.newRange })

        val quietOuter = row("Outer", Tag.MOVED, children = listOf(quietChild))
        assertEquals("only the outer declaration folds", listOf("moved"), QuietFolds.targets(listOf(quietOuter)).map { it.labels })

        val container = row("Container", children = listOf(quietChild))
        assertEquals("a container shown for its children is not folded", listOf("formatting-only"), QuietFolds.targets(listOf(container)).map { it.labels })

        val grouped = row("Formatting", kind = ItemKind.FORMATTING_GROUP, old = null, new = null, children = listOf(quietChild))
        assertEquals("rows in a group are found", 1, QuietFolds.targets(listOf(grouped)).size)
    }

    @Test
    fun `test outline 25 R5 the names come from the change node`() {
        // outline/25-fold-quiet-declarations R5, R8
        val node = ChangeNode(
            Subject.Declaration(DeclarationKind.METHOD, "total", ""), TextRange(0, 5), TextRange(10, 15), Presence.MATCHED,
            renamedFrom = Subject.Declaration(DeclarationKind.METHOD, "sum", ""),
        )
        val item = OutlineItem(ItemKind.CHANGE, "method total()", listOf(Tag.RENAME_CANDIDATE), TextRange(0, 5), TextRange(10, 15), node = node)
        val target = QuietFolds.targets(listOf(item)).single()
        assertEquals("sum", target.oldName)
        assertEquals("total", target.newName)
    }

    @Test
    fun `test outline 25 R8 R9 the fold hides the lines after the header`() {
        // outline/25-fold-quiet-declarations R8, R9
        val text = "class A {\n    /** Adds. */\n    @Override\n    int add(int a) {\n        int b = a;\n        return b;\n    }\n}\n"
        val start = text.indexOf("    /**") + 4
        val end = text.indexOf("    }\n}") + 5
        val span = QuietFolds.span(text, TextRange(start, end + 1), "add")!!
        assertEquals("from the first hidden line's text", text.indexOf("int b"), span.start)
        assertEquals("to the end of the last line", text.indexOf("\n}\n"), span.end)
        assertEquals(3, span.lines)

        val short = "int one() {\n    return 1; }\n"
        assertNull("one line after the header is not folded", QuietFolds.span(short, TextRange(0, short.length), "one"))
        val single = "int one() { return 1; }"
        assertNull(QuietFolds.span(single, TextRange(0, single.length), "one"))
        val two = "int two() {\n    return 2;\n}"
        assertEquals(2, QuietFolds.span(two, TextRange(0, two.length), "two")!!.lines)
    }

    @Test
    fun `test outline 25 R8 without a name the header is the first line`() {
        // outline/25-fold-quiet-declarations R8
        val text = "def run():\n    a = 1\n    return a\n"
        val span = QuietFolds.span(text, TextRange(0, text.length), null)!!
        assertEquals(text.indexOf("a = 1"), span.start)
        assertEquals(text.length - 1, span.end)
    }

    @Test
    fun `test outline 25 R10 the placeholder shows the labels and the hidden lines`() {
        // outline/25-fold-quiet-declarations R10
        assertEquals("… moved, 14 lines", QuietFolds.placeholder("moved", 14))
    }

    @Test
    fun `test outline 25 R22 R23 an import block folds below its first line`() {
        // outline/25-fold-quiet-declarations R22, R23
        val text = "import a.B;\nimport a.C;\n// helpers\n\nimport a.D;\n\nclass A {}\n"
        val block = TextRange(0, text.indexOf("\n\nclass") + 1)
        val span = QuietFolds.importSpan(text, block)!!
        assertEquals("from the second line", text.indexOf("import a.C;"), span.start)
        assertEquals("to the end of the last import's line", text.indexOf("import a.D;") + "import a.D;".length, span.end)
        assertEquals(4, span.lines)

        val two = "import a.B;\nimport a.C;\n\nclass A {}\n"
        assertNull("one line after the first is not folded", QuietFolds.importSpan(two, TextRange(0, two.indexOf("\n\nclass") + 1)))
        val three = "import a.B;\nimport a.C;\nimport a.D;\n\nclass A {}\n"
        assertEquals(2, QuietFolds.importSpan(three, TextRange(0, three.indexOf("\n\nclass") + 1))!!.lines)
        val single = "import a.B;\n"
        assertNull(QuietFolds.importSpan(single, TextRange(0, single.length)))
    }

    @Test
    fun `test outline 25 R22 the first hidden line keeps its indentation`() {
        // outline/25-fold-quiet-declarations R22
        val text = "use a;\n    use b;\n    use c;\n"
        assertEquals(text.indexOf("use b;"), QuietFolds.importSpan(text, TextRange(0, text.length))!!.start)
    }

    @Test
    fun `test outline 25 R24 the placeholder of an import fold`() {
        // outline/25-fold-quiet-declarations R24
        assertEquals("… imports only, 6 lines", QuietFolds.placeholder(QuietFolds.IMPORTS_ONLY, 6))
    }

    @Test
    fun `test outline 25 R21 R25 the import targets are the blocks of an import-only change`() {
        // outline/25-fold-quiet-declarations R21, R25
        val region = ChangeNode(
            Subject.Region("file region"), TextRange(0, 5), TextRange(0, 9), Presence.MATCHED,
            importOnlyBlocks = listOf(RangePair(TextRange(0, 5), null), RangePair(null, TextRange(0, 9))),
        )
        assertEquals(
            listOf(TextRange(0, 5) to null, null to TextRange(0, 9)),
            QuietFolds.importTargets(region).map { it.oldRange to it.newRange },
        )
        assertEquals(emptyList<FoldTarget>(), QuietFolds.importTargets(region.copy(importOnlyBlocks = emptyList())))
        assertEquals(emptyList<FoldTarget>(), QuietFolds.importTargets(null))
    }
}
