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
    fun `test changes-tree 01 R15 R16 behaviour counts lead in colour and many minor counts fold`() {
        // changes-tree/01-changes-tree-summary R15, R16
        assertEquals(
            listOf(
                SummaryPart("7 changed", Tag.CHANGED), SummaryPart("3 added", Tag.ADDED), SummaryPart("1 removed", Tag.REMOVED),
                SummaryPart("+10 minor"),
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
    fun `test declarations 06 R6 the usages renamed count keeps its colour and place`() {
        // declarations/06-change-labels R6
        assertEquals(
            listOf(SummaryPart("1 changed", Tag.CHANGED), SummaryPart("1 renamed", Tag.RENAMED), SummaryPart("1 with usages renamed", Tag.USAGES_RENAMED)),
            TreeSummaryText.parts("1 with usages renamed · 1 renamed · 1 changed"),
        )
    }

    @Test
    fun `test changes-tree 01 R18 parts without a label keep their place at the end`() {
        // changes-tree/01-changes-tree-summary R18
        assertEquals(
            listOf(SummaryPart("2 changed", Tag.CHANGED), SummaryPart("1 added", Tag.ADDED), SummaryPart("+3 minor"), SummaryPart("1 hidden"), SummaryPart("1 to review later")),
            TreeSummaryText.parts("2 changed · 1 added · 1 moved · 1 formatting-only · 1 comment-only · 1 hidden · 1/2 reviewed · 1 to review later"),
        )
        assertEquals(listOf(SummaryPart("not analyzed: too large")), TreeSummaryText.parts("not analyzed: too large"))
        assertEquals(listOf(SummaryPart("generated")), TreeSummaryText.parts("generated"))
    }

    @Test
    fun `test changes-tree 01 R17 a folded summary lists every count in the tooltip`() {
        // changes-tree/01-changes-tree-summary R17
        val summary = "7 changed · 2 extracted · 3 added · 1 removed · 2 moved · 6 formatting-only"
        val full = "7 changed · 3 added · 1 removed · 2 extracted · 2 moved · 6 formatting-only"
        assertEquals("in the row's order", full, TreeSummaryText.tooltip(summary, null))
        assertEquals("<html>generated: lock file<br>$full</html>", TreeSummaryText.tooltip(summary, "generated: lock file"))
        assertNull(TreeSummaryText.tooltip("1 changed · 2 extracted", null))
        assertEquals("generated: lock file", TreeSummaryText.tooltip("generated", "generated: lock file"))
    }

    @Test
    fun `test changes-tree 09 R1 R21 the reviewed part leaves the row for the tooltip`() {
        // changes-tree/09-review-progress R1, R2, R21
        for (reviewed in listOf("1/2 reviewed", "all reviewed")) {
            val summary = "1 changed · 1 added · $reviewed"
            assertEquals(listOf(SummaryPart("1 changed", Tag.CHANGED), SummaryPart("1 added", Tag.ADDED)), TreeSummaryText.parts(summary))
            assertEquals(summary, TreeSummaryText.tooltip(summary, null))
        }
    }

    @Test
    fun `test changes-tree 09 R22 changed since review comes before the counts`() {
        // changes-tree/09-review-progress R22
        assertEquals(
            listOf(SummaryPart("1 changed since review", role = SummaryRole.CHANGED_SINCE_REVIEW), SummaryPart("2 changed", Tag.CHANGED), SummaryPart("1 to review later")),
            TreeSummaryText.parts("2 changed · 1/4 reviewed · 1 to review later · 1 changed since review"),
        )
        assertEquals(
            "R21: the tooltip has the row's order and ends with the reviewed part",
            "1 changed since review · 2 changed · 1 to review later · 1/4 reviewed",
            TreeSummaryText.tooltip("2 changed · 1/4 reviewed · 1 to review later · 1 changed since review", null),
        )
    }

    @Test
    fun `test changes-tree 01 R19 a Markdown file first labelled count names sections`() {
        // changes-tree/01-changes-tree-summary R19
        assertEquals(
            listOf(SummaryPart("2 sections changed", Tag.CHANGED), SummaryPart("1 added", Tag.ADDED)),
            TreeSummaryText.parts("2 changed · 1 added", sections = true),
        )
        assertEquals(listOf(SummaryPart("1 section moved", Tag.MOVED)), TreeSummaryText.parts("1 moved", sections = true))
        assertEquals(
            "changed since review keeps its text; the first labelled count names sections",
            listOf(SummaryPart("1 changed since review", role = SummaryRole.CHANGED_SINCE_REVIEW), SummaryPart("3 sections added", Tag.ADDED)),
            TreeSummaryText.parts("3 added · 1 changed since review", sections = true),
        )
        assertEquals(
            "a label that is no verb keeps its text",
            listOf(SummaryPart("1 rename candidate", Tag.RENAME_CANDIDATE), SummaryPart("2 uncertain", Tag.UNCERTAIN)),
            TreeSummaryText.parts("1 rename candidate · 2 uncertain", sections = true),
        )
        assertEquals(listOf(SummaryPart("1 section renamed", Tag.RENAMED)), TreeSummaryText.parts("1 renamed", sections = true))
        assertEquals(listOf(SummaryPart("not analyzed: too large")), TreeSummaryText.parts("not analyzed: too large", sections = true))
        assertEquals("other files keep their counts", listOf(SummaryPart("2 changed", Tag.CHANGED)), TreeSummaryText.parts("2 changed"))
        assertEquals("1 section changed · 1 added · 1/2 reviewed", TreeSummaryText.tooltip("1 changed · 1 added · 1/2 reviewed", null, sections = true))
    }
}
