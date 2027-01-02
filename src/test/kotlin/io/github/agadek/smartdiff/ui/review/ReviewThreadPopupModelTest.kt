package io.github.agadek.smartdiff.ui.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the thread popup shows, without a UI (outline/64 R4 to R7, R11, R16, R19, R24, R25; details §4). */
class ReviewThreadPopupModelTest {

    private class Handle(val name: String) : ReviewThreadHandle {
        override fun changeResolvedState() = Unit
        override fun show(): Boolean = true
        override fun startReply() = Unit
        override fun toString() = name
    }

    private fun thread(
        line: Int,
        author: String? = "ana",
        resolved: Boolean = false,
        replies: Int = 0,
        text: String? = "Why?",
        canChange: Boolean = true,
        canReply: Boolean = true,
        visibility: ReviewThreadVisibility = ReviewThreadVisibility.SHOWN,
        handle: ReviewThreadHandle? = Handle("t$line"),
    ) = ReviewThreadInfo(line, resolved, author, text, replies, visibility, canChange, canReply, handle)

    @Test
    fun `test outline 64 R4 the title says how many are unresolved`() {
        // outline/64-reply-and-resolve-review-threads R4
        assertEquals("total(Order) · 2 unresolved", ReviewThreadPopupModel.of("total(Order)", emptyList(), listOf(thread(3), thread(5), thread(7, resolved = true)), false).title)
        assertEquals("total(Order) · all resolved", ReviewThreadPopupModel.of("total(Order)", emptyList(), listOf(thread(3, resolved = true)), false).title)
    }

    @Test
    fun `test outline 64 R5 R6 every thread, in the tooltip's order, with lines counted from 1`() {
        // outline/64-reply-and-resolve-review-threads R5, R6
        val threads = (0 until 8).map { thread(20 - it, author = "a$it", resolved = it % 3 == 0, replies = it) }
        val model = ReviewThreadPopupModel.of("total(Order)", listOf(thread(4, author = "old", text = null)), threads, true)
        assertEquals("R6: every thread, none cut off", 9, model.entries.size)
        assertEquals("unresolved first, then by line", ReviewThreadPreview.ordered(listOf(thread(4, author = "old", text = null)) + threads).map { it.author }, model.entries.map { it.thread.author })
        val old = model.entries.single { it.thread.author == "old" }
        assertEquals("old · old line 5", old.header)
        assertNull("a thread without text shows its author only", old.text)
        val resolved = model.entries.single { it.thread.author == "a3" }
        assertEquals("a3 · line 18", resolved.header)
        assertEquals("Why?", resolved.text)
        assertEquals(listOf("resolved", "+3 replies"), resolved.notes)
        assertTrue(model.hasNext)
    }

    @Test
    fun `test outline 64 R7 R11 R16 the buttons, their states and accessible names`() {
        // outline/64-reply-and-resolve-review-threads R7, R11, R16
        val model = ReviewThreadPopupModel.of(
            "total(Order)", emptyList(),
            listOf(thread(1), thread(2, author = "bo", resolved = true), thread(3, author = null, canChange = false, canReply = false)),
            false,
        )
        val (open, reopen, locked) = model.entries.sortedBy { it.thread.line }
        assertEquals(ReviewThreadPopupModel.Button("Resolve", true, "Resolve thread by ana"), open.state)
        assertEquals(ReviewThreadPopupModel.Button("Reply", true, "Reply to thread by ana"), open.reply)
        assertEquals(ReviewThreadPopupModel.Button("Reopen", true, "Reopen thread by bo"), reopen.state)
        assertEquals("R7: busy or not allowed", ReviewThreadPopupModel.Button("Resolve", false, "Resolve thread by Review thread"), locked.state)
        assertFalse("R11: not allowed", locked.reply!!.enabled)
        assertNull(model.message)
    }

    @Test
    fun `test outline 64 R19 without handles the popup lists the threads without buttons`() {
        // outline/64-reply-and-resolve-review-threads R19
        val model = ReviewThreadPopupModel.of("total(Order)", emptyList(), listOf(thread(1, handle = null), thread(2, handle = null)), false)
        assertEquals(ReviewThreadPopupModel.NO_ACTIONS, model.message)
        assertTrue(model.entries.all { it.state == null && it.reply == null })
    }

    @Test
    fun `test outline 64 R24 reply is disabled on a thread the view option hides`() {
        // outline/64-reply-and-resolve-review-threads R24
        val toggled = Handle("toggled")
        val model = ReviewThreadPopupModel.of(
            "total(Order)", emptyList(),
            listOf(
                thread(1, visibility = ReviewThreadVisibility.HIDDEN_BY_VIEW),
                thread(2, visibility = ReviewThreadVisibility.HIDDEN_BY_TOGGLE),
                thread(3, visibility = ReviewThreadVisibility.HIDDEN_BY_TOGGLE, handle = toggled),
            ),
            false,
            hiddenByView = setOf(toggled),
        ).entries.sortedBy { it.thread.line }
        assertEquals(ReviewThreadPopupModel.Button("Reply", false, "Reply to thread by ana", ReviewThreadPopupModel.HIDDEN_BY_VIEW), model[0].reply)
        assertTrue("hidden with the gutter icon can be shown", model[1].reply!!.enabled)
        assertFalse("hidden both ways, found by Reply", model[2].reply!!.enabled)
        assertTrue("resolving stays possible", model[0].state!!.enabled)
    }

    @Test
    fun `test outline 64 R25 the order stays after resolving and a new thread goes last`() {
        // outline/64-reply-and-resolve-review-threads R25
        val a = Handle("a")
        val b = Handle("b")
        val c = Handle("c")
        val first = ReviewThreadPopupModel.of("x", emptyList(), listOf(thread(1, handle = a), thread(2, handle = b)), false)
        assertEquals(listOf<Any>(a, b), first.order)
        val resolved = ReviewThreadPopupModel.of(
            "x", emptyList(), listOf(thread(1, resolved = true, handle = a), thread(2, handle = b), thread(0, handle = c)), false, first.order,
        )
        assertEquals("a resolved thread keeps its place; a new one goes last", listOf<Any>(a, b, c), resolved.order)
        val gone = ReviewThreadPopupModel.of("x", emptyList(), listOf(thread(2, handle = b), thread(0, handle = c)), false, resolved.order)
        assertEquals(listOf<Any>(b, c), gone.order)
    }
}
