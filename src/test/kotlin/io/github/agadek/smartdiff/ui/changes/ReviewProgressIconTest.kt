package io.github.agadek.smartdiff.ui.changes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The progress ring before a file name (changes-tree/09 R1, R2), without the IDE. */
class ReviewProgressIconTest {

    @Test
    fun `test changes-tree 09 R1 the ring is filled by the reviewed share`() {
        // changes-tree/09-review-progress R1
        assertEquals(144.0, ReviewProgressIcon.angle(2, 5), 0.01)
        assertEquals("a first change of many shows", 30.0, ReviewProgressIcon.angle(1, 100), 0.01)
        assertEquals("a last change left shows", 330.0, ReviewProgressIcon.angle(99, 100), 0.01)
    }

    @Test
    fun `test changes-tree 09 R2 only a fully reviewed file is done`() {
        // changes-tree/09-review-progress R2
        assertFalse(ReviewProgressIcon(null, 4, 5).isDone)
        assertTrue(ReviewProgressIcon(null, 5, 5).isDone)
    }
}
