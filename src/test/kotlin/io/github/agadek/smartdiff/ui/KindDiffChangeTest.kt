package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragmentImpl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** outline/41-colors-by-kind-of-change R9 */
class KindDiffChangeTest {

    private val word = DiffFragmentImpl(4, 9, 4, 12)
    private val empty = DiffFragmentImpl(3, 3, 5, 5)

    @Test
    fun `a two-sided change with words colors only its words`() {
        assertTrue(KindDiffChange.wordsOnly(false, ChangeKind.CHANGED, listOf(word), bothSides = true))
        assertTrue(KindDiffChange.wordsOnly(false, ChangeKind.COMMENT_ONLY, listOf(empty, word), bothSides = true))
        assertTrue("a word on one side is enough", KindDiffChange.wordsOnly(false, ChangeKind.CHANGED, listOf(DiffFragmentImpl(2, 2, 2, 7)), bothSides = true))
    }

    @Test
    fun `other changes keep their line fill`() {
        assertFalse("lines on one side only", KindDiffChange.wordsOnly(false, ChangeKind.ADDED, listOf(word), bothSides = false))
        assertFalse("no words", KindDiffChange.wordsOnly(false, ChangeKind.CHANGED, null, bothSides = true))
        assertFalse("an empty list", KindDiffChange.wordsOnly(false, ChangeKind.CHANGED, emptyList(), bothSides = true))
        assertFalse("words without text", KindDiffChange.wordsOnly(false, ChangeKind.CHANGED, listOf(empty), bothSides = true))
        assertFalse("formatting-only", KindDiffChange.wordsOnly(false, ChangeKind.FORMATTING_ONLY, listOf(word), bothSides = true))
        assertFalse("faded", KindDiffChange.wordsOnly(true, ChangeKind.CHANGED, listOf(word), bothSides = true))
    }
}
