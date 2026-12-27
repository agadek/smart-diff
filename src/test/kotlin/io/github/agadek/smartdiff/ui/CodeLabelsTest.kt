package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val targets = CodeLabels.targets(rows)
        assertEquals(listOf("moved", "formatting-only", "", "", "", ""), targets.map { it.text })
        assertEquals("only the quieter ones show while not framed", listOf("moved", "formatting-only"), targets.filter { it.showsAnything(framed = false) }.map { it.text })
    }

    @Test
    fun `test outline 58 R1 a framed declaration's label also names the kinds the diff colours show`() {
        // outline/58-kind-and-reviewed-in-code-labels R1
        val targets = CodeLabels.targets(
            listOf(
                row("moved()", Tag.MOVED),
                row("changed()", Tag.CHANGED),
                row("signature()", Tag.SIGNATURE_CHANGED),
                row("added()", Tag.ADDED, old = null),
                row("removed()", Tag.REMOVED, new = null),
                row("both()", Tag.MOVED, Tag.CHANGED),
                row("noted()", Tag.ADDED, note = "extracted from summary(Order)"),
            ),
        )
        assertEquals(
            listOf("moved", "changed", "signature changed", "added", "removed", "moved, changed", "added, extracted from summary"),
            targets.map { it.text(framed = true) },
        )
        assertTrue("every one of them shows while framed", targets.all { it.showsAnything(framed = true) })
        assertEquals("added, extracted from summary(Order)", targets.last().framedFullText)
        assertTrue(CodeLabels.tooltipText(targets.last(), framed = true).startsWith("added, extracted from summary(Order) · "))
        assertEquals("not framed, the tooltip is outline/24's", "extracted from summary(Order) · click to select in the outline", CodeLabels.tooltipText(targets.last()))
    }

    @Test
    fun `test outline 58 R3 a reviewed declaration gets a reviewed chip`() {
        // outline/58-kind-and-reviewed-in-code-labels R3
        val targets = CodeLabels.targets(
            listOf(
                row("changed()", Tag.CHANGED, reviewed = true),
                row("moved()", Tag.MOVED, reviewed = true),
                row("open()", Tag.CHANGED),
                row("Outer", reviewed = true, children = listOf(row("inner()", Tag.CHANGED, reviewed = true, old = TextRange(20, 25), new = TextRange(30, 35)))),
            ),
        )
        assertEquals(listOf(true, true, false, true, true), targets.map { it.reviewed })
        assertTrue("a reviewed changed row shows its reviewed chip without a label", targets[0].showsAnything(framed = false))
        assertEquals("", targets[0].text)
        assertFalse(targets[2].showsAnything(framed = false))
        assertEquals("reviewed · click to select in the outline", CodeLabels.tooltipText(targets[0]))
        assertEquals("moved, reviewed · click to select in the outline", CodeLabels.tooltipText(targets[1]))
        assertEquals("changed, reviewed · click to select in the outline", CodeLabels.tooltipText(targets[0], framed = true))
    }

    @Test
    fun `test outline 24 R3 R4 the labels then the note, without changed or reviewed`() {
        // outline/24-labels-in-the-code R3, R4; outline/58 R3 shows `reviewed` as a chip of its own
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
        assertEquals(listOf(CodeLabelTarget(TextRange(20, 25), TextRange(30, 35), "rewrite-only", kind = CodeLabelKind.REWRITE_ONLY)), targets.withoutPaths())
    }

    @Test
    fun `test outline 24 R2 only declaration rows`() {
        // outline/24-labels-in-the-code R2
        val group = OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only", listOf(Tag.FORMATTING_ONLY), children = listOf(row("f()", Tag.FORMATTING_ONLY)))
        val region = OutlineItem(ItemKind.FILE_REGION, "File region", listOf(Tag.FORMATTING_ONLY), TextRange(0, 3), TextRange(0, 3))
        assertEquals(
            "the group's declaration row only, not the group or the file region",
            listOf(CodeLabelTarget(TextRange(0, 5), TextRange(10, 15), "formatting-only")),
            CodeLabels.targets(listOf(group, region)).withoutPaths(),
        )
    }

    @Test
    fun `test outline 24 R5 R6 targets keep each side's range in tree order`() {
        // outline/24-labels-in-the-code R5, R6
        val removed = row("gone()", Tag.REMOVED, Tag.MOVED, new = null, old = TextRange(40, 45))
        val moved = row("moved()", Tag.MOVED, old = TextRange(50, 55), new = TextRange(5, 9))
        assertEquals(
            listOf(
                CodeLabelTarget(TextRange(40, 45), null, "moved", kind = CodeLabelKind.MOVE, framedText = "removed, moved", framedFullText = "removed, moved"),
                CodeLabelTarget(TextRange(50, 55), TextRange(5, 9), "moved", kind = CodeLabelKind.MOVE),
            ),
            CodeLabels.targets(listOf(removed, moved)).withoutPaths(),
        )
    }

    @Test
    fun `test outline 24 R5 targets carry the old and the new name`() {
        // outline/24-labels-in-the-code R5
        val node = ChangeNode(
            Subject.Declaration(DeclarationKind.METHOD, "total", ""), TextRange(0, 5), TextRange(10, 15), Presence.MATCHED,
            renamedFrom = Subject.Declaration(DeclarationKind.METHOD, "sum", ""),
        )
        val item = OutlineItem(ItemKind.CHANGE, "total", listOf(Tag.RENAME_CANDIDATE), node.oldRange, node.newRange, node = node)
        assertEquals(
            listOf(CodeLabelTarget(TextRange(0, 5), TextRange(10, 15), "rename candidate", "sum", "total", CodeLabelKind.CHANGED)),
            CodeLabels.targets(listOf(item)).withoutPaths(),
        )
    }

    /** The targets without their rows' paths, which compare by identity. */
    private fun List<CodeLabelTarget>.withoutPaths() = map { it.copy(path = null) }

    @Test
    fun `test outline 43 R2 a chip is tinted by the kind of change`() {
        // outline/43-code-label-chips R2
        assertEquals(CodeLabelKind.QUIET, CodeLabels.kind(row("a()", Tag.FORMATTING_ONLY)))
        assertEquals("a rename candidate needs reading", CodeLabelKind.CHANGED, CodeLabels.kind(row("a()", Tag.RENAME_CANDIDATE)))
        assertEquals(CodeLabelKind.COMMENT_ONLY, CodeLabels.kind(row("a()", Tag.COMMENT_ONLY)))
        assertEquals(CodeLabelKind.REWRITE_ONLY, CodeLabels.kind(row("a()", Tag.FORMATTING_ONLY, Tag.REWRITE_ONLY)))
        assertEquals(CodeLabelKind.USAGES_RENAMED, CodeLabels.kind(row("a()", Tag.RENAMED)))
        assertEquals("a label without a kind", CodeLabelKind.QUIET, CodeLabels.kind(row("a()", Tag.UNANALYZED)))
        assertEquals(CodeLabelKind.MOVE, CodeLabels.kind(row("a()", Tag.MOVED)))
        assertEquals(CodeLabelKind.MOVE, CodeLabels.kind(row("a()", Tag.COMMENT_ONLY, note = "code moved to b()")))
        assertEquals(CodeLabelKind.LINK, CodeLabels.kind(row("a()", Tag.ADDED, note = "extracted from summary(Order)")))
        assertEquals(CodeLabelKind.LINK, CodeLabels.kind(row("a()", Tag.MOVED, note = "code inlined from c()")))
    }

    @Test
    fun `test outline 43 R2 a name in a note does not decide the tint`() {
        // outline/43-code-label-chips R2: the note's fixed start counts, not a word inside a declaration's name
        assertEquals(CodeLabelKind.MOVE, CodeLabels.kind(row("a()", Tag.COMMENT_ONLY, note = "code moved to extractedData()")))
        assertEquals(CodeLabelKind.MOVE, CodeLabels.kind(row("a()", Tag.COMMENT_ONLY, note = "from removedItems()")))
        assertEquals(CodeLabelKind.QUIET, CodeLabels.kind(row("a()", Tag.FORMATTING_ONLY, note = "uses inlinedCache")))
        assertEquals(CodeLabelKind.QUIET, CodeLabels.kind(row("a()", Tag.FORMATTING_ONLY, note = "calls movedItems()")))
    }

    @Test
    fun `test outline 43 R3 R4 the chip drops parameter lists and the tooltip keeps them`() {
        // outline/43-code-label-chips R3, R4
        val item = row("summary()", Tag.CHANGED, note = "code extracted to describeItems(Order, StringBuilder)")
        assertEquals("code extracted to describeItems", CodeLabels.text(item))
        val target = CodeLabels.targets(listOf(item)).single()
        assertEquals("code extracted to describeItems(Order, StringBuilder)", target.fullText)
        assertTrue(CodeLabels.tooltipText(target).startsWith("code extracted to describeItems(Order, StringBuilder)"))
        assertEquals("a nested list goes too", "from run", CodeLabels.withoutParameters("from run(() -> Unit)"))
        assertEquals("a generic signature goes too", "inlined into map", CodeLabels.withoutParameters("inlined into map(List<String>)"))
        assertEquals("a qualified name keeps its container", "extracted from Outer.summary", CodeLabels.withoutParameters("extracted from Outer.summary(Order)"))
        assertEquals("text without a list stays", "moved, formatting-only", CodeLabels.withoutParameters("moved, formatting-only"))
    }

    @Test
    fun `test outline 43 R5 a chip knows its row`() {
        // outline/43-code-label-chips R5
        val child = row("inner()", Tag.REWRITE_ONLY, old = TextRange(20, 25), new = TextRange(30, 35))
        val outer = row("Outer", children = listOf(child))
        val target = CodeLabels.targets(listOf(outer)).single()
        assertEquals(listOf(child), target.path!!.find(listOf(outer)).takeLast(1))
    }

    private fun header(text: String, name: String?): String {
        val offset = CodeLabels.headerOffset(text, TextRange(0, text.length), name)
        return text.substring(offset).substringBefore('\n')
    }

    @Test
    fun `test outline 24 R5 the header line skips doc comments, annotations and comments`() {
        // outline/24-labels-in-the-code R5
        assertEquals(
            "Javadoc and annotations",
            "placeOrder(Order order) {",
            header("/** Calls placeOrder on the queue. */\n    @Override\n    @Deprecated(since = \"2\")\n    void placeOrder(Order order) {\n    }", "placeOrder"),
        )
        assertEquals(
            "a block doc comment over several lines",
            "total(): Int =",
            header("/**\n     * The total, as total() returns it.\n     */\n    fun total(): Int =\n        1", "total"),
        )
        assertEquals(
            "line comments and a Python decorator",
            "run(self):",
            header("# run is the entry point\n    @staticmethod\n    def run(self):\n        pass", "run"),
        )
        assertEquals(
            "a Rust attribute",
            "parse() {}",
            header("// parse the input\n#[inline]\nfn parse() {}", "parse"),
        )
        assertEquals("an annotation on the header's line", "lists() {}", header("@Test fun lists() {}", "lists"))
        assertEquals("a whole word only", "x() {}", header("void xy() {}\nvoid x() {}", "x"))
    }

    @Test
    fun `test outline 24 R5 the range's start without a name or when it is not found`() {
        // outline/24-labels-in-the-code R5
        val text = "/** Doc. */\nvoid run() {}"
        assertEquals(0, CodeLabels.headerOffset(text, TextRange(0, text.length), null))
        assertEquals(0, CodeLabels.headerOffset(text, TextRange(0, text.length), "missing"))
        assertEquals("the first occurrence inside the range", 7, CodeLabels.headerOffset("run();\nrun x", TextRange(7, 12), "run"))
        assertEquals("none inside the range", 2, CodeLabels.headerOffset("run();\nrun x", TextRange(2, 6), "run"))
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

    @Test
    fun `test outline 24 R15 a label that runs past the visible width goes above its line`() {
        // outline/24-labels-in-the-code R15
        assertTrue("it fits", CodeLabels.fits(visibleWidth = 400, lineEndX = 250, labelWidth = 150))
        assertFalse("one pixel past the edge", CodeLabels.fits(visibleWidth = 400, lineEndX = 251, labelWidth = 150))
        assertTrue("an editor not laid out yet keeps it after the line", CodeLabels.fits(visibleWidth = 0, lineEndX = 900, labelWidth = 150))
    }
}
