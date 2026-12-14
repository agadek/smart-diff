package io.github.agadek.smartdiff.ui.review

import io.github.agadek.smartdiff.ui.review.CommentTarget.Fragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The lines "Comment on This Change" tries, without an editor (outline/27 R4 to R7). */
class CommentTargetTest {

    @Test
    fun `test outline 27 R4 the first change in the row comes first`() {
        // outline/27-comment-on-a-change R4, R5, R6
        val candidates = CommentTarget.candidates(10..20, listOf(Fragment(2, 4), Fragment(12, 15), Fragment(18, 19)))
        assertEquals(listOf(12..14, 12..12, 13..13, 14..14, 10..10, 11..11), candidates.take(6))
        assertEquals("the range, its 3 lines, then the row's 8 other lines", 12, candidates.size)
    }

    @Test
    fun `test outline 27 R4 a fragment is cut to the row`() {
        // outline/27-comment-on-a-change R4
        assertEquals(10..11, CommentTarget.firstChange(10..20, listOf(Fragment(8, 12))))
        assertEquals(19..20, CommentTarget.firstChange(10..20, listOf(Fragment(19, 25))))
    }

    @Test
    fun `test outline 27 R4 a deletion inside the declaration gives the line after it`() {
        // outline/27-comment-on-a-change R4
        assertEquals(14..14, CommentTarget.firstChange(10..20, listOf(Fragment(14, 14))))
        assertEquals(20..20, CommentTarget.firstChange(10..20, listOf(Fragment(21, 21))))
        assertNull(CommentTarget.firstChange(10..20, listOf(Fragment(22, 22), Fragment(5, 8))))
    }

    @Test
    fun `test outline 27 R5 a plugin that takes single lines only gets the first one it accepts`() {
        // outline/27-comment-on-a-change R5
        val candidates = CommentTarget.candidates(10..20, listOf(Fragment(12, 15)))
        assertEquals(12..12, CommentTarget.pick(candidates) { it.first == it.last })
        assertEquals(13..13, CommentTarget.pick(candidates) { it == 13..13 })
    }

    @Test
    fun `test outline 27 R6 R7 a line outside the changes, then nothing`() {
        // outline/27-comment-on-a-change R6, R7
        val candidates = CommentTarget.candidates(10..20, listOf(Fragment(12, 15)))
        assertEquals(18..18, CommentTarget.pick(candidates) { it == 18..18 })
        assertNull(CommentTarget.pick(candidates) { false })
    }

    @Test
    fun `test outline 27 R4 a removed declaration's lines on the old side are tried the same way`() {
        // outline/27-comment-on-a-change R4: a removed declaration is one fragment on the old side
        assertEquals(listOf(3..6, 3..3), CommentTarget.candidates(3..6, listOf(Fragment(3, 7))).take(2))
    }

    @Test
    fun `test outline 27 details row lines are capped`() {
        // outline/27-comment-on-a-change details §3: at most 2,000 lines of a row for R6
        val candidates = CommentTarget.candidates(0..9_999, emptyList())
        assertEquals(CommentTarget.MAX_ROW_LINES, candidates.size)
        assertEquals(1_999..1_999, candidates.last())
    }
}
