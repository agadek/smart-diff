package io.github.agadek.smartdiff.ui.merge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The review keys over the merge outline's conflicting rows, and the line that counts them (merge/09). */
class MergeConflictStepsTest {

    private fun row(title: String, resolved: Boolean?) = MergeOutlineItem(
        MergeOutlineItem.Kind.CHANGE,
        title,
        conflict = resolved?.let { if (it) ConflictMark(true, "resolved") else ConflictMark.UNRESOLVED },
    )

    private val a = row("method a()", resolved = false)
    private val b = row("method b()", resolved = true)
    private val c = row("method c()", resolved = false)
    private val plain = row("method d()", resolved = null)
    private val items = listOf(
        MergeOutlineItem(MergeOutlineItem.Kind.GROUP, "Conflicts", children = listOf(a, b, c)),
        MergeOutlineItem(MergeOutlineItem.Kind.GROUP, "Changed in main only", children = listOf(plain)),
    )

    // merge/09-step-through-conflicts R1
    @Test
    fun `the rows are those with a conflict, in the outline's order`() {
        assertEquals(listOf(a, b, c), MergeConflictSteps.rows(items))
    }

    // merge/09-step-through-conflicts R1, R2
    @Test
    fun `J and K step and stop at the ends`() {
        val rows = MergeConflictSteps.rows(items)
        assertEquals(a, MergeConflictSteps.step(rows, null, forward = true))
        assertEquals(c, MergeConflictSteps.step(rows, null, forward = false))
        assertEquals(a, MergeConflictSteps.step(rows, plain, forward = true))
        assertEquals(b, MergeConflictSteps.step(rows, a, forward = true))
        assertNull(MergeConflictSteps.step(rows, c, forward = true))
        assertNull(MergeConflictSteps.step(rows, a, forward = false))
    }

    // merge/09-step-through-conflicts R3, R4
    @Test
    fun `Space goes to the next unresolved row and wraps`() {
        val rows = MergeConflictSteps.rows(items)
        assertEquals(c, MergeConflictSteps.nextUnresolved(rows, a))
        assertEquals(a, MergeConflictSteps.nextUnresolved(rows, c))
        assertEquals(a, MergeConflictSteps.nextUnresolved(rows, null))
        assertNull(MergeConflictSteps.nextUnresolved(listOf(b), b))
        assertNull(MergeConflictSteps.nextUnresolved(listOf(a), a))
    }

    // merge/09-step-through-conflicts R6, R7
    @Test
    fun `the line counts this file and the other files`() {
        val rows = MergeConflictSteps.rows(items)
        assertEquals("Conflict 2 of 3 in this file", MergeConflictSteps.status(rows, b, null))
        assertEquals("3 conflicts in this file", MergeConflictSteps.status(rows, plain, OtherConflicts(0, 0)))
        assertEquals("1 conflict in this file · 5 left in 3 other files", MergeConflictSteps.status(listOf(a), null, OtherConflicts(5, 3)))
        assertEquals("Conflict 1 of 1 in this file · 1 left in 1 other file", MergeConflictSteps.status(listOf(a), a, OtherConflicts(1, 1)))
        assertNull(MergeConflictSteps.status(emptyList(), null, OtherConflicts(5, 3)))
    }

    // merge/09-step-through-conflicts R7
    @Test
    fun `conflict blocks are the lines Git starts them with`() {
        assertEquals(2, MergeOtherConflicts.blocks("a\n<<<<<<< HEAD\nx\n=======\ny\n>>>>>>> b\n<<<<<<< HEAD\n"))
        assertEquals(0, MergeOtherConflicts.blocks("no conflict << here"))
    }
}
