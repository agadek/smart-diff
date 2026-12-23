package io.github.agadek.smartdiff.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The texts of the end-of-review panel (outline/37). */
class EndOfReviewTest {

    @Test
    fun `outline 37 R3 the title counts the reviewed changes and names passed files`() {
        // outline/37-end-of-review R3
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
    fun `outline 37 R4 R5 the lines name what is left`() {
        // outline/37-end-of-review R4, R5
        assertEquals("2 flagged for later:", EndOfReview.laterText(2))
        assertEquals("1 unresolved comment:", EndOfReview.unresolvedText(1))
        assertEquals("3 unresolved comments:", EndOfReview.unresolvedText(3))
    }
}
