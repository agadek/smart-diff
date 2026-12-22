package io.github.agadek.smartdiff.ui.merge

import io.github.agadek.smartdiff.engine.api.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** Finding a conflict in the result pane and telling which side it took (merge/07-conflict-marks R10, R11). */
class ConflictResolutionTest {

    // Base lines: 0 head, 1 x = 1, 2 tail. The conflict is line 1; left made it "x = 2", right "x = 3".
    private val conflict = MergeConflict(
        TextRange(5, 10),
        LineSpan(1, 2),
        leftLines = listOf("x = 2"),
        rightLines = listOf("x = 3"),
    )

    @Test
    fun `one side's lines resolve to that side`() {
        // merge/07-conflict-marks R10
        assertEquals(ConflictResolution.LEFT, resolve(listOf(LineFragmentSpan(1, 2, 1, 2)), "head", "x = 2", "tail"))
        assertEquals(ConflictResolution.RIGHT, resolve(listOf(LineFragmentSpan(1, 2, 1, 2)), "head", "x = 3", "tail"))
    }

    @Test
    fun `both sides in either order resolve to both`() {
        // merge/07-conflict-marks R10
        assertEquals(ConflictResolution.BOTH, resolve(listOf(LineFragmentSpan(1, 2, 1, 3)), "head", "x = 2", "x = 3", "tail"))
        assertEquals(ConflictResolution.BOTH, resolve(listOf(LineFragmentSpan(1, 2, 1, 3)), "head", "x = 3", "x = 2", "tail"))
    }

    @Test
    fun `the base's lines, a hand edit or a crossing fragment are not resolved`() {
        // merge/07-conflict-marks R11
        assertEquals(null, resolve(emptyList(), "head", "x = 1", "tail"))
        assertEquals(null, resolve(listOf(LineFragmentSpan(1, 2, 1, 2)), "head", "x = 4", "tail"))
        assertEquals(null, resolve(listOf(LineFragmentSpan(0, 2, 0, 2)), "top", "x = 2", "tail"))
    }

    @Test
    fun `changes before the conflict shift where it is`() {
        // merge/07-conflict-marks R10
        val fragments = listOf(LineFragmentSpan(0, 0, 0, 2), LineFragmentSpan(1, 2, 3, 4))
        assertEquals(ConflictResolution.RIGHT, resolve(fragments, "a", "b", "head", "x = 3", "tail"))
        // A change after it does not move it.
        assertEquals(ConflictResolution.LEFT, resolve(listOf(LineFragmentSpan(1, 2, 1, 2), LineFragmentSpan(2, 3, 2, 3)), "head", "x = 2", "end"))
    }

    @Test
    fun `a conflict with no base lines is found by its insertion`() {
        // merge/07-conflict-marks R10; details, edge cases
        val inserted = MergeConflict(TextRange(5, 5), LineSpan(1, 1), listOf("a()"), listOf("b()"))
        assertEquals(ConflictResolution.LEFT, ConflictResolutions.resolve(inserted, listOf(LineFragmentSpan(1, 1, 1, 2)), listOf("head", "a()", "tail")))
        assertEquals(null, ConflictResolutions.resolve(inserted, emptyList(), listOf("head", "tail")))
    }

    @Test
    fun `a side that removed the lines is taken by removing them`() {
        // merge/07-conflict-marks R10
        val removed = conflict.copy(leftLines = emptyList())
        assertEquals(ConflictResolution.LEFT, ConflictResolutions.resolve(removed, listOf(LineFragmentSpan(1, 2, 1, 1)), listOf("head", "tail")))
    }

    @Test
    fun `lines are split without their line breaks`() {
        assertEquals(listOf("a", "b", ""), ConflictResolutions.lines("a\nb\n"))
        assertEquals(listOf("b"), ConflictResolutions.slice(listOf("a", "b", ""), LineSpan(1, 2)))
        assertEquals(emptyList<String>(), ConflictResolutions.slice(listOf("a"), LineSpan(3, 5)))
    }

    private fun resolve(fragments: List<LineFragmentSpan>, vararg result: String) =
        ConflictResolutions.resolve(conflict, fragments, result.toList())
}
