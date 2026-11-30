package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.Tag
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

    // changes-tree/10-copy-summary R4 to R10: the full feature-file example exactly
    @Test
    fun `R4 to R10 the three-file example is exact`() {
        val files = listOf(
            SummaryMarkdown.FileEntry(
                "src/Cart.java", "1 changed · 1 extracted · 1 rename candidate",
                listOf(
                    row(
                        "class Cart",
                        children = listOf(
                            row("method total() → sum()", Tag.RENAME_CANDIDATE),
                            row("method tax()", Tag.ADDED, note = "extracted, extracted from method total()"),
                        ),
                    ),
                ),
            ),
            SummaryMarkdown.FileEntry("src/NewService.java", "1 added", listOf(row("class NewService", Tag.ADDED))),
            SummaryMarkdown.FileEntry("src/generated/Large.java", "not analyzed: too large"),
        )

        assertEquals(
            """
            - `src/Cart.java`: 1 changed, 1 extracted, 1 rename candidate
              - `class Cart`
                - `class Cart` › `method total() → sum()`: rename candidate
                - `class Cart` › `method tax()`: added, extracted, extracted from method total()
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
        val files = listOf(SummaryMarkdown.FileEntry("A.java", "summary", everyTag + relationships))

        val text = SummaryMarkdown.format(files).text

        for (tag in Tag.entries) assertTrue(tag.text, ": ${tag.text}" in text)
        assertTrue("relationship note and confidence", "rename candidate, 12 usages, high" in text)
        assertTrue("extraction", "extracted from method source()" in text)
        assertTrue("inlining", "inlined into method target()" in text)
        assertTrue("moved code", "`moved code lines 40–46 → 12–18`: moved" in text)
        assertFalse("review state is local and not copied", "reviewed" in text)
    }

    // changes-tree/10-copy-summary R11, R17
    @Test
    fun `R11 R17 paths and titles are safe code spans with no HTML or footer`() {
        val file = SummaryMarkdown.FileEntry(
            "src/a`b_[x]<tag>.kt",
            "1 changed <unsafe>",
            listOf(row(" `fun *x*()` ", Tag.CHANGED, note = "from <old> & [new]")),
        )

        val text = SummaryMarkdown.format(listOf(file)).text

        assertTrue("a delimiter longer than the path's run", "``src/a`b_[x]<tag>.kt``" in text)
        assertTrue("a padded span for leading and trailing spaces/backticks", "``  `fun *x*()`  ``" in text)
        assertTrue("no raw HTML in summary", "&lt;unsafe&gt;" in text)
        assertTrue("no raw HTML in note", "&lt;old&gt; &amp; \\[new\\]" in text)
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
