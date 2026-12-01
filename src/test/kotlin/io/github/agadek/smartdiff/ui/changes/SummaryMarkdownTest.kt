package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Origin
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.RefactoringsModel
import io.github.agadek.smartdiff.ui.Tag
import java.util.EnumSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure Markdown formatting for changes-tree/10. */
class SummaryMarkdownTest {

    private fun row(
        title: String,
        vararg tags: Tag,
        note: String? = null,
        children: List<OutlineItem> = emptyList(),
        reviewed: Boolean = false,
        confidence: Confidence? = null,
        kind: ItemKind = ItemKind.CHANGE,
    ) = OutlineItem(kind, title, tags.toList(), children = children, note = note, confidence = confidence, reviewed = reviewed)

    /** The exact container and extraction rows that [OutlineModel] builds; the formatter does not hand-make them. */
    @Suppress("DEPRECATION")
    private fun cartEntry(): SummaryMarkdown.FileEntry {
        val old = "class Cart { int total() { return 1; } }"
        val new = "class Cart { int sum() { return 1; } int tax() { return 1; } }"
        fun range(text: String, piece: String): TextRange = text.indexOf(piece).let { TextRange(it, it + piece.length) }
        val oldTotalText = "int total() { return 1; }"
        val newSumText = "int sum() { return 1; }"
        val taxText = "int tax() { return 1; }"
        val oldTotalRange = range(old, oldTotalText)
        val total = Subject.Declaration(DeclarationKind.METHOD, "total", "")
        val sum = Subject.Declaration(DeclarationKind.METHOD, "sum", "")
        val tax = Subject.Declaration(DeclarationKind.METHOD, "tax", "")
        val result = ComparisonResult(
            EngineId("test"), "1", Status.ANALYZED,
            changes = listOf(
                ChangeNode(
                    Subject.Declaration(DeclarationKind.CLASS, "Cart", null),
                    TextRange(0, old.length), TextRange(0, new.length), Presence.MATCHED, content = Content.UNCHANGED,
                    children = listOf(
                        ChangeNode(
                            sum, oldTotalRange, range(new, newSumText), Presence.MATCHED,
                            content = Content.UNCHANGED, renamedFrom = total,
                        ),
                        ChangeNode(
                            tax, null, range(new, taxText), Presence.ADDED, content = Content.UNCHANGED,
                            extractedFrom = listOf(Origin(total, oldTotalRange, oldTotalRange)),
                        ),
                    ),
                ),
            ),
        )
        return SummaryMarkdown.FileEntry(
            "src/Cart.java",
            OutlineModel.summary(result, oldText = old, newText = new),
            OutlineModel.build(result, old, new, formattingInline = true),
        )
    }

    // changes-tree/10-copy-summary R4 to R10: the full feature-file example exactly
    @Test
    fun `R4 to R10 the three-file example is exact`() {
        val files = listOf(
            cartEntry(),
            SummaryMarkdown.FileEntry("src/NewService.java", "1 added", listOf(row("class NewService", Tag.ADDED))),
            SummaryMarkdown.FileEntry("src/generated/Large.java", "not analyzed: too large"),
        )

        assertEquals(
            """
            - `src/Cart.java`: 1 extracted, 1 rename candidate
              - `class Cart` › `method total → sum()`: rename candidate
              - `class Cart` › `method tax()`: added, extracted from total()
            - `src/NewService.java`: 1 added
              - `class NewService`: added
            - `src/generated/Large.java`: not analyzed: too large
            """.trimIndent(),
            SummaryMarkdown.format(files).text,
        )
    }

    // changes-tree/10-copy-summary R7, R9, R10
    @Test
    fun `R7 R9 R10 nesting and every label come from the unfiltered rows, without review state`() {
        val everyTag = Tag.entries.map { tag -> row(tag.name.lowercase(), tag, reviewed = true) }
        val relationships = listOf(
            row("rename total → sum", Tag.RENAME_CANDIDATE, note = "12 usages", confidence = Confidence.HIGH, kind = ItemKind.RELATIONSHIP),
            row("helper()", Tag.ADDED, note = "extracted from method source()"),
            row("source()", Tag.REMOVED, note = "inlined into method target()"),
            row("moved code lines 40–46 → 12–18", Tag.MOVED, kind = ItemKind.CODE_MOVE),
        )
        val files = listOf(SummaryMarkdown.FileEntry("A.java", "summary", everyTag + relationships, quietRows = false))

        val text = SummaryMarkdown.format(files).text

        for (tag in Tag.entries) assertTrue(tag.text, ": ${tag.text}" in text)
        assertTrue("relationship note and confidence", "rename candidate, 12 usages, high" in text)
        assertTrue("extraction", "extracted from method source()" in text)
        assertTrue("inlining", "inlined into method target()" in text)
        assertTrue("moved code", "`moved code lines 40–46 → 12–18`: moved" in text)
        assertFalse("review state is local and not copied", "reviewed" in text)
    }

    // changes-tree/10-copy-summary R7, R9; outline/17 R6
    @Test
    fun `R7 R9 quiet rows omit high confidence and keep lower confidence`() {
        val items = listOf(
            row("certain", Tag.RENAME_CANDIDATE, confidence = Confidence.HIGH, kind = ItemKind.RELATIONSHIP),
            row("possible", Tag.RENAME_CANDIDATE, confidence = Confidence.MEDIUM, kind = ItemKind.RELATIONSHIP),
        )

        val quiet = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "summary", items))).text
        val loud = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "summary", items, quietRows = false))).text

        assertTrue("quiet rows omit high", "`certain`: rename candidate\n" in quiet)
        assertTrue("quiet rows keep medium", "`possible`: rename candidate, medium" in quiet)
        assertTrue("non-quiet rows keep high", "`certain`: rename candidate, high" in loud)
    }

    /** A high-confidence rename with one usage, in the refactorings view as [RefactoringsModel] really builds it. */
    private fun renameRows(evidenceInTooltip: Boolean): List<OutlineItem> {
        val text = "line1\nline2\nline3\nline4\nline5\nline6\n"
        val sum = Subject.Declaration(DeclarationKind.METHOD, "sum", "")
        val relationship = Relationship(
            EnumSet.of(RelationshipKind.RENAME),
            listOf(RelationshipEndpoint(Subject.Declaration(DeclarationKind.METHOD, "total", ""), TextRange(0, 5))),
            listOf(RelationshipEndpoint(sum, TextRange(0, 3))),
            Confidence.HIGH,
            listOf(Evidence.Name("total", "sum"), Evidence.Reference(sum, TextRange(7, 12), TextRange(7, 10)), Evidence.Score(0.9)),
        )
        val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED, relationships = listOf(relationship))
        return RefactoringsModel.build(result, text, text, formattingInline = false, evidenceInTooltip = evidenceInTooltip)
    }

    // changes-tree/10-copy-summary R9, R10; outline/17 R6
    @Test
    fun `R9 R10 a high-confidence relationship row is copied with quiet rows on, without high`() {
        val rows = renameRows(evidenceInTooltip = true)
        val relationship = rows.single { it.title == RefactoringsModel.REFACTORINGS }.children.single()
        assertEquals("the row the outline builds has no tag and no note", emptyList<Tag>(), relationship.tags)
        assertEquals(Confidence.HIGH, relationship.confidence)

        val output = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "1 rename candidate", rows, quietRows = true)))

        assertEquals(
            """
            - `A.java`: 1 rename candidate
              - `Refactorings` › `rename total → sum, 1 usage`
                - `Refactorings` › `rename total → sum, 1 usage` › `usage  line 2`: resolves to method sum()
            """.trimIndent(),
            output.text,
        )
        assertEquals("the counted lines follow the same rule", 2, output.declarationLines)
        assertEquals(0, output.omittedDeclarationLines)
    }

    // changes-tree/10-copy-summary R9; outline/17 R6
    @Test
    fun `R9 the same relationship row shows high with quiet rows off`() {
        val rows = renameRows(evidenceInTooltip = false)

        val text = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "1 rename candidate", rows, quietRows = false))).text

        assertTrue(text, "  - `Refactorings` › `rename total → sum, 1 usage`: high\n" in text)
        assertTrue("the evidence rows the outline shows are copied", "`name  total → sum`" in text)
    }

    // changes-tree/10-copy-summary R7, R10
    @Test
    fun `R7 R10 group and section rows and the no-refactorings message add no line, and the limit counts emitted rows only`() {
        val result = ComparisonResult(EngineId("e"), "1", Status.ANALYZED)
        val empty = RefactoringsModel.build(result, "", "", formattingInline = false, evidenceInTooltip = true)
        assertEquals("- `A.java`: no changes", SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "no changes", empty))).text)

        val grouped = listOf(
            OutlineItem(
                ItemKind.CHANGE, "class Cart",
                children = listOf(OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only (1)", children = listOf(row("method a()", Tag.FORMATTING_ONLY)))),
            ),
        )
        val output = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "1 formatting-only", grouped)))
        assertEquals(1, output.declarationLines)
        assertEquals(0, output.omittedDeclarationLines)
        assertTrue(output.text, output.text.endsWith(": formatting-only"))
    }

    // changes-tree/10-copy-summary R11, R17
    @Test
    fun `R11 R17 paths and titles are safe code spans with no HTML or footer`() {
        val file = SummaryMarkdown.FileEntry(
            "src/a`b_[x]<tag>.kt",
            "1 changed <unsafe>",
            listOf(row(" `fun *x*()` ", Tag.CHANGED, note = "from `old` <old> & [new]")),
        )

        val text = SummaryMarkdown.format(listOf(file)).text

        assertTrue("a delimiter longer than the path's run", "``src/a`b_[x]<tag>.kt``" in text)
        assertTrue("a padded span for leading and trailing spaces/backticks", "``  `fun *x*()`  ``" in text)
        assertTrue("no raw HTML in summary", "&lt;unsafe&gt;" in text)
        assertTrue("no raw HTML in note", "from \\`old\\` &lt;old&gt; &amp; \\[new\\]" in text)
        assertFalse("no footer", "SMART Diff" in text || "Summarized by" in text)
    }

    // changes-tree/10-copy-summary R13
    @Test
    fun `R13 the file limit ends with one omitted line`() {
        val files = (1..501).map { SummaryMarkdown.FileEntry("F$it.java", "1 changed") }

        val output = SummaryMarkdown.format(files)

        assertEquals(500, output.files)
        assertEquals(1, output.omittedFiles)
        assertEquals("- _1 file left out._", output.text.lineSequence().last())
        assertEquals(501, output.text.lineSequence().count())
    }

    // changes-tree/10-copy-summary R13
    @Test
    fun `R13 the declaration limit and both limits use one ending line`() {
        val rows = (1..2_001).map { row("m$it()", Tag.CHANGED) }
        val one = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "2001 changed", rows)))
        assertEquals(2_000, one.declarationLines)
        assertEquals(1, one.omittedDeclarationLines)
        assertEquals("- _1 declaration line left out._", one.text.lineSequence().last())

        val files = (1..501).map { index ->
            SummaryMarkdown.FileEntry("F$index.java", "5 changed", (1..5).map { row("m$it()", Tag.CHANGED) })
        }
        val both = SummaryMarkdown.format(files)
        assertEquals(500, both.files)
        assertEquals(2_000, both.declarationLines)
        assertEquals(1, both.omittedFiles)
        assertEquals(500, both.omittedDeclarationLines)
        assertEquals("- _1 file and 500 declaration lines left out._", both.text.lineSequence().last())
        assertEquals(1, both.text.lineSequence().count { "left out" in it })
    }

    // changes-tree/10-copy-summary R13
    @Test
    fun `R13 exact limits and empty selection add nothing`() {
        val files = (1..500).map { SummaryMarkdown.FileEntry("F$it.java", "4 changed", (1..4).map { n -> row("m$n()", Tag.CHANGED) }) }
        val exact = SummaryMarkdown.format(files)
        assertEquals(0, exact.omittedFiles)
        assertEquals(0, exact.omittedDeclarationLines)
        assertFalse("no limit line", "left out" in exact.text)
        assertEquals(SummaryMarkdown.Output("", 0, 0, 0, 0), SummaryMarkdown.format(emptyList()))
    }

    @Test
    fun `R11 code spans follow CommonMark backtick rules`() {
        assertEquals("`plain`", SummaryMarkdown.code("plain"))
        assertEquals("``a`b``", SummaryMarkdown.code("a`b"))
        assertEquals("```a``b```", SummaryMarkdown.code("a``b"))
        assertEquals("`` `edge ``", SummaryMarkdown.code("`edge"))
        assertEquals("`a*b_[c]`", SummaryMarkdown.code("a*b_[c]"))
    }
}
