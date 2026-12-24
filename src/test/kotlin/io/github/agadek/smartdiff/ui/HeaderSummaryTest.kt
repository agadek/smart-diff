package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The outline header's short form of the summary (outline/52 R9 to R11). */
class HeaderSummaryTest {

    private fun header(vararg parts: String, statusLine: Boolean = false, toolbar: Boolean = false): String =
        OutlineModel.summaryText(OutlinePanel.headerSummary(parts.map { SummaryPart(it, role = SummaryRole.of(it)) }, statusLine, toolbar))

    @Test
    fun `outline 52 R9 behaviour changes come first and up to four counts stay`() {
        assertEquals(
            "2 changed · 1 added · 1 extracted · 3 moved",
            header("2 changed", "1 extracted", "1 added", "3 moved"),
        )
    }

    @Test
    fun `outline 52 R9 more than four counts fold the minor ones and nothing else`() {
        assertEquals(
            "2 changed · 1 added · 1 removed · 1 uncertain · +6 minor · 2 hidden · tree-sitter",
            header("2 changed", "1 extracted", "1 added", "1 removed", "3 moved", "2 comment-only", "1 uncertain", "2 hidden", "tree-sitter"),
        )
        assertEquals(
            "behaviour changes never fold",
            "1 changed · 1 added · 1 removed · 1 rename candidate · 1 uncertain",
            header("1 changed", "1 added", "1 removed", "1 rename candidate", "1 uncertain"),
        )
        assertEquals("No structural changes", header("No structural changes"))
    }

    @Test
    fun `outline 53 R2 the unanalyzed count is a link`() {
        // outline/53-roomier-outline R2
        assertEquals("2 changed · 1 not analyzed", header("1 unanalyzed", "2 changed"))
    }

    @Test
    fun `outline 52 R11 the progress is shown once`() {
        val parts = arrayOf("2 changed", "1/2 reviewed", "1 to review later", "1 changed since review")
        assertEquals("1 changed since review · 2 changed · 1/2 reviewed · 1 to review later", header(*parts))
        assertEquals("the toolbar shows only the reviewed count", "1 changed since review · 2 changed · 1 to review later", header(*parts, toolbar = true))
        assertEquals("the status line shows all three", "2 changed", header(*parts, statusLine = true))
    }

    @Test
    fun `outline 46 R7 the tooltip leaves out shortcuts an action does not have`() {
        assertTrue(ToolbarCount.tooltip("Alt+Down", "").contains("Next Change (Alt+Down) and Previous Change step through them"))
    }
}
