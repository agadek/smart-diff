package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The texts of the end-of-review panel (outline/40). */
class EndOfReviewTest {

    @Test
    fun `outline 40 R3 the title counts the reviewed changes and names passed files`() {
        // outline/40-end-of-review R3
        assertEquals("All 7 changes reviewed", EndOfReview(7, 7, 0, 0, canCopy = true).title)
        assertEquals("The only change is reviewed", EndOfReview(1, 1, 0, 0, canCopy = true).title)
        assertEquals("5 of 7 changes reviewed", EndOfReview(5, 7, 2, 0, canCopy = true).title)
        assertEquals("0 of 1 change reviewed", EndOfReview(0, 1, 1, 0, canCopy = true).title)
        assertEquals(
            "Passed 2 reviewed files. All 3 changes reviewed",
            EndOfReview(3, 3, 0, 0, canCopy = false, note = "Passed 2 reviewed files").title,
        )
    }

    @Test
    fun `outline 40 R4 R5 the lines name what is left`() {
        // outline/40-end-of-review R4, R5
        assertEquals("2 to review later:", EndOfReview.laterText(2))
        assertEquals("1 unresolved comment:", EndOfReview.unresolvedText(1))
        assertEquals("3 unresolved comments:", EndOfReview.unresolvedText(3))
    }

    @Test
    fun `outline 53 R7 the hidden changes are named by kind`() {
        // outline/53-roomier-outline R7
        fun hidden(vararg kinds: String) = HiddenChanges(kinds.toList(), canShow = true)
        assertEquals("1 formatting-only change is hidden and not reviewed", hidden("formatting-only").text)
        assertEquals("2 moved changes are hidden and not reviewed", hidden("moved", "moved").text)
        assertEquals("3 changes are hidden and not reviewed: 1 added, 2 moved", hidden("added", "moved", "moved").text)
        assertEquals("All shown changes reviewed", EndOfReview(3, 5, 0, 0, canCopy = true, hidden = hidden("moved", "moved")).title)
        assertEquals(
            "with some flagged for later, the title counts",
            "3 of 6 changes reviewed", EndOfReview(3, 6, 1, 0, canCopy = true, hidden = hidden("moved", "moved")).title,
        )
        assertEquals("Show It" to "Mark It Reviewed", EndOfReview.showThemText(1) to EndOfReview.markThemText(1))
        assertEquals("Show Them" to "Mark Them Reviewed", EndOfReview.showThemText(2) to EndOfReview.markThemText(2))
    }

    @Test
    fun `outline 53 R4 the status line leaves out hints that have no room`() {
        // outline/53-roomier-outline R4
        val parts = listOf("2/13 reviewed")
        val hints = listOf("Space next", "J/K move", "L later", "? keys")
        fun fit(room: Int, keepLast: Boolean = true) = StatusHints.fit(parts, hints, keepLast) { it.length <= room }
        assertEquals("2/13 reviewed · Space next · J/K move · L later · ? keys", fit(100))
        assertEquals("the key for the list of keys stays longest", "2/13 reviewed · Space next · J/K move · ? keys", fit(50))
        assertEquals("2/13 reviewed · ? keys", fit(25))
        assertEquals("2/13 reviewed · Space next", fit(30, keepLast = false))
        assertEquals("the progress always stays", "2/13 reviewed", fit(5))
        assertEquals("", StatusHints.fit(emptyList(), emptyList(), keepLast = true) { false })
    }
    @Test
    fun `outline 55 R6 R7 the change set's line in place of the count or after it`() {
        // outline/55-change-set-progress R6, R7
        val done = "Pull request reviewed: all 130 changes in 15 files"
        assertEquals(done, EndOfReview(7, 7, 0, 0, canCopy = true, changeSet = done, changeSetDone = true).title)
        assertEquals(
            "Passed 2 reviewed files. $done",
            EndOfReview(7, 7, 0, 0, canCopy = true, note = "Passed 2 reviewed files", changeSet = done, changeSetDone = true).title,
        )
        assertEquals(
            "5 of 7 changes reviewed. $done",
            EndOfReview(5, 7, 2, 0, canCopy = true, changeSet = done, changeSetDone = true).title,
        )
        assertEquals(
            "All shown changes reviewed. $done",
            EndOfReview(7, 7, 0, 0, canCopy = true, hidden = HiddenChanges(listOf("formatting-only"), canShow = true), changeSet = done, changeSetDone = true).title,
        )
        val left = "Pull request: 120 of 130 changes reviewed"
        assertEquals("All 7 changes reviewed. $left", EndOfReview(7, 7, 0, 0, canCopy = true, changeSet = left).title)
        assertEquals(
            "Passed 2 reviewed files. All 7 changes reviewed. $left",
            EndOfReview(7, 7, 0, 0, canCopy = true, note = "Passed 2 reviewed files", changeSet = left).title,
        )
    }
}
