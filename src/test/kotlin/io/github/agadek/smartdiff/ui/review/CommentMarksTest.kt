package io.github.agadek.smartdiff.ui.review

import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.review.CommentMarks.Node
import io.github.agadek.smartdiff.ui.review.CommentMarks.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.IdentityHashMap

/** Which rows get a comment mark, without an editor (outline/28 R2 to R5, R8), and their threads (outline/29 R3, R4, R6 to R8, R12). */
class CommentMarksTest {

    private val old = IdentityHashMap<OutlineItem, IntRange>()
    private val new = IdentityHashMap<OutlineItem, IntRange>()

    private fun row(title: String, oldLines: IntRange?, newLines: IntRange?, vararg children: OutlineItem, changed: Boolean = true): OutlineItem {
        val item = OutlineItem(ItemKind.CHANGE, title, tags = if (changed) listOf(Tag.CHANGED) else emptyList(), children = children.toList())
        oldLines?.let { old[item] = it }
        newLines?.let { new[item] = it }
        return item
    }

    private fun node(item: OutlineItem): Node = Node(item, item.children.map(::node))

    private fun count(roots: List<OutlineItem>, oldLines: Set<Int>, newLines: Set<Int>) =
        CommentMarks.count(roots.map(::node), oldLines, newLines) { item, side -> if (side == Side.OLD) old[item] else new[item] }

    @Test
    fun `test outline 28 R2 R3 a line counts for the innermost row on its side`() {
        // outline/28-comment-marks R2, R3
        val method = row("method greet()", 2..4, 2..5)
        val inner = row("method nested()", null, 12..14)
        val nested = row("class Inner", null, 10..16, inner)
        val outer = row("class Greeter", 0..8, 0..20, method, nested)
        val result = count(listOf(outer), oldLines = setOf(3), newLines = setOf(3, 13, 18))
        assertEquals("one old and one new line in the method", 2, result.count(method))
        assertEquals(1, result.count(inner))
        assertEquals("the class's own line after its members", 1, result.count(outer))
        assertEquals(0, result.count(nested))
        assertEquals(4, result.total)
        assertEquals(0, result.outside)
    }

    @Test
    fun `test outline 28 R4 a container shown only for its children gets no mark`() {
        // outline/28-comment-marks R4, R8
        val method = row("method greet()", null, 2..4)
        val container = row("class Greeter", null, 0..10, method, changed = false)
        val result = count(listOf(container), emptySet(), setOf(3, 8))
        assertEquals(1, result.count(method))
        assertEquals(0, result.count(container))
        assertEquals("the container's other line is outside the outline", 1, result.outside)
        assertEquals("Comments on 2 lines, 1 outside the outline", CommentMarks.statusText(result))
    }

    @Test
    fun `test outline 28 R3 a moved method counts its old side's line`() {
        // outline/28-comment-marks R3
        val moved = row("method moved()", 20..24, 2..6)
        val result = count(listOf(moved), oldLines = setOf(21), newLines = emptySet())
        assertEquals(1, result.count(moved))
        assertEquals(Side.OLD to 21, result.rows.getValue(moved).first)
    }

    @Test
    fun `test outline 28 R11 the new side's first line wins`() {
        // outline/28-comment-marks R11
        val method = row("method greet()", 2..4, 6..9)
        val result = count(listOf(method), oldLines = setOf(2), newLines = setOf(8, 7))
        assertEquals(Side.NEW to 7, result.rows.getValue(method).first)
        assertEquals(listOf(7, 8), result.rows.getValue(method).new)
    }

    @Test
    fun `test outline 28 R8 lines outside every row`() {
        // outline/28-comment-marks R8
        val method = row("method greet()", null, 2..4)
        val result = count(listOf(method), emptySet(), setOf(40))
        assertEquals(0, result.count(method))
        assertEquals(1, result.outside)
        assertEquals("Comments on 1 line, 1 outside the outline", CommentMarks.statusText(result))
        assertNull(CommentMarks.statusText(count(listOf(method), emptySet(), emptySet())))
    }

    @Test
    fun `test outline 28 R5 the mark's text`() {
        // outline/28-comment-marks R5
        assertEquals("Review comments on 1 line", CommentMarks.text(1))
        assertEquals("Review comments on 3 lines", CommentMarks.text(3))
    }

    private fun thread(line: Int, resolved: Boolean = false) = ReviewThreadInfo(line, resolved, "ana", "Why?", 0)

    private fun threads(roots: List<OutlineItem>, oldLines: Set<Int>, newLines: Set<Int>, oldThreads: List<ReviewThreadInfo>, newThreads: List<ReviewThreadInfo>) =
        CommentMarks.count(roots.map(::node), oldLines, newLines, oldThreads, newThreads) { item, side -> if (side == Side.OLD) old[item] else new[item] }

    @Test
    fun `test outline 29 R3 R6 threads count for the innermost row, resolved and unresolved on one row`() {
        // outline/29-review-thread-details R3, R6
        val method = row("method greet()", 2..4, 2..5)
        val inner = row("method nested()", null, 12..14)
        val nested = row("class Inner", null, 10..16, inner)
        val outer = row("class Greeter", 0..8, 0..20, method, nested)
        val result = threads(
            listOf(outer), oldLines = setOf(3), newLines = setOf(3, 13),
            oldThreads = listOf(thread(3, resolved = true)), newThreads = listOf(thread(3), thread(3), thread(13)),
        )
        assertEquals("three threads on two lines of the method", 3, result.count(method))
        assertEquals(2, result.unresolved(method))
        assertEquals(1, result.count(inner))
        assertEquals(1, result.unresolved(inner))
        assertEquals(0, result.count(outer))
        assertEquals("the commented lines stay for Show Review Threads", listOf(3), result.rows.getValue(method).new)
        assertEquals(Side.NEW to 13, result.rows.getValue(inner).firstUnresolved)
        assertEquals("1 review thread, unresolved", CommentMarks.text(result, inner))
        assertEquals("3 review threads, 2 unresolved", CommentMarks.text(result, method))
    }

    @Test
    fun `test outline 29 R7 R8 a row whose threads are all resolved`() {
        // outline/29-review-thread-details R7, R8
        val method = row("method greet()", null, 2..6)
        val single = row("method bye()", null, 8..9)
        val result = threads(listOf(method, single), emptySet(), setOf(3, 4, 8), emptyList(), listOf(thread(3, true), thread(4, true), thread(8, true)))
        assertEquals(2, result.count(method))
        assertEquals(0, result.unresolved(method))
        assertEquals("2 review threads, all resolved", CommentMarks.text(result, method))
        assertEquals("1 review thread, resolved", CommentMarks.text(result, single))
        assertEquals("no unresolved part", "Comments on 3 lines", CommentMarks.statusText(result))
    }

    @Test
    fun `test outline 29 R4 a row with only hidden resolved threads is marked`() {
        // outline/29-review-thread-details R4: the plugin's gutter leaves hidden threads out of the commented lines.
        val method = row("method greet()", null, 2..6)
        val result = threads(listOf(method), emptySet(), emptySet(), emptyList(), listOf(thread(3, true)))
        assertEquals(1, result.count(method))
        assertEquals(Side.NEW to 3, result.rows.getValue(method).first)
        assertNull("no commented line and nothing unresolved", CommentMarks.statusText(result))
    }

    @Test
    fun `test outline 29 R12 the status line counts unresolved threads outside every row, in order`() {
        // outline/29-review-thread-details R12
        val method = row("method greet()", null, 2..4)
        val result = threads(listOf(method), emptySet(), setOf(3, 30), emptyList(), listOf(thread(3), thread(30), thread(30, true)))
        assertEquals(1, result.count(method))
        assertEquals(2, result.unresolvedTotal)
        assertEquals("Comments on 2 lines, 2 unresolved, 1 outside the outline", CommentMarks.statusText(result))
    }

    @Test
    fun `test outline 29 R22 without threads the marks count lines`() {
        // outline/29-review-thread-details R22
        val method = row("method greet()", null, 2..4)
        val result = count(listOf(method), emptySet(), setOf(3, 4))
        assertEquals(2, result.count(method))
        assertEquals(0, result.unresolved(method))
        assertEquals("Review comments on 2 lines", CommentMarks.text(result, method))
    }
}
