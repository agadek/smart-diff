package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.ui.SummaryPart
import io.github.agadek.smartdiff.ui.SummaryRole
import io.github.agadek.smartdiff.ui.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How a file row draws its summary in the Changes tree and the review trees (changes-tree/01 R15 to R18). */
class TreeSummaryTextTest {

    @Test
    fun `test changes-tree 01 R15 R16 behaviour counts lead in colour and many quieter counts fold`() {
        // changes-tree/01-changes-tree-summary R15, R16
        assertEquals(
            listOf(
                SummaryPart("7 changed", Tag.CHANGED), SummaryPart("3 added", Tag.ADDED), SummaryPart("1 removed", Tag.REMOVED),
                SummaryPart("+10 quiet"),
            ),
            TreeSummaryText.parts("7 changed · 2 extracted · 3 added · 1 removed · 2 moved · 6 formatting-only"),
        )
    }

    @Test
    fun `test changes-tree 01 R15 R16 a short summary keeps every count, behaviour first`() {
        // changes-tree/01-changes-tree-summary R15, R16
        assertEquals(
            listOf(SummaryPart("1 changed", Tag.CHANGED), SummaryPart("2 extracted", role = SummaryRole.RELATED)),
            TreeSummaryText.parts("1 changed · 2 extracted"),
        )
        assertEquals(
            listOf(SummaryPart("1 changed", Tag.CHANGED), SummaryPart("1 rename candidate", Tag.RENAME_CANDIDATE), SummaryPart("1 moved", Tag.MOVED), SummaryPart("2 formatting-only", Tag.FORMATTING_ONLY)),
            TreeSummaryText.parts("1 changed · 1 moved · 2 formatting-only · 1 rename candidate"),
        )
    }

    @Test
    fun `test changes-tree 01 R18 parts without a label keep their place at the end`() {
        // changes-tree/01-changes-tree-summary R18
        assertEquals(
            listOf(SummaryPart("2 changed", Tag.CHANGED), SummaryPart("1 added", Tag.ADDED), SummaryPart("+3 quiet"), SummaryPart("1 hidden"), SummaryPart("1/2 reviewed")),
            TreeSummaryText.parts("2 changed · 1 added · 1 moved · 1 formatting-only · 1 comment-only · 1 hidden · 1/2 reviewed"),
        )
        assertEquals(listOf(SummaryPart("not analyzed: too large")), TreeSummaryText.parts("not analyzed: too large"))
        assertEquals(listOf(SummaryPart("generated")), TreeSummaryText.parts("generated"))
    }

    @Test
    fun `test changes-tree 01 R17 a folded summary lists every count in the tooltip`() {
        // changes-tree/01-changes-tree-summary R17
        val summary = "7 changed · 2 extracted · 3 added · 1 removed · 2 moved · 6 formatting-only"
        assertEquals(summary, TreeSummaryText.tooltip(summary, null))
        assertEquals("<html>generated: lock file<br>$summary</html>", TreeSummaryText.tooltip(summary, "generated: lock file"))
        assertNull(TreeSummaryText.tooltip("1 changed · 2 extracted", null))
        assertEquals("generated: lock file", TreeSummaryText.tooltip("generated", "generated: lock file"))
    }
}
