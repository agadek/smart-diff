package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.ui.changes.TreeSummaryText

/** One color per kind in the labels and counts (outline/51). */
class LabelColorsTest : BasePlatformTestCase() {

    fun `test outline 51 R1 each label takes the color of its change kind`() {
        // outline/51-one-color-per-kind R1
        for (kind in ChangeKind.entries) assertTrue(kind.label, Tag.entries.any { it.changeKind == kind && tagColor(it) == LabelColors.kind(kind) })
        for (tag in listOf(Tag.SIGNATURE_CHANGED, Tag.RENAME_CANDIDATE)) assertEquals(tag.text, tagColor(Tag.CHANGED), tagColor(tag))
        assertEquals(tagColor(Tag.USAGES_RENAMED), tagColor(Tag.RENAMED))
        for (tag in listOf(Tag.UNCERTAIN, Tag.UNANALYZED)) assertNull(tag.text, tagColor(tag))
        assertEquals("the quiet kinds share a color", 1, ChangeKind.entries.filter { it.quiet && it != ChangeKind.MOVED }.map(LabelColors::kind).toSet().size)
    }

    fun `test outline 51 R2 R4 R7 every label is readable on the tree's background`() {
        // outline/51-one-color-per-kind R2, R4, R7
        val colors = ChangeKind.entries.map(LabelColors::kind) + LabelColors.related() + LabelColors.changedSinceReview() + LabelColors.secondary()
        for (color in colors) assertTrue("$color", ReadableColor.contrast(color, UIUtil.getTreeBackground()) >= 4.5)
        assertFalse(LabelColors.changedSinceReview() == LabelColors.kind(ChangeKind.CHANGED))
    }

    fun `test outline 51 R3 R7 the counts take the colors of their labels`() {
        // outline/51-one-color-per-kind R3, R7
        assertEquals(LabelColors.related(), summaryColor(SummaryPart("2 extracted", role = SummaryRole.of("2 extracted"))))
        assertEquals(SummaryRole.RELATED, SummaryRole.of("1 inlined"))
        assertEquals(LabelColors.changedSinceReview(), summaryColor(TreeSummaryText.parts("1 changed · 1 changed since review").last()))
        assertNull(summaryColor(SummaryPart("1/2 reviewed", role = SummaryRole.of("1/2 reviewed"))))
        assertNull(SummaryRole.of("1 changed"))
    }

    fun `test outline 51 R3 a note about moved or extracted code is known by its fixed start`() {
        // outline/51-one-color-per-kind R3
        assertEquals(CodeLabelKind.LINK, CodeLabels.noteKind("extracted from total"))
        assertEquals(CodeLabelKind.MOVE, CodeLabels.noteKind("moved unchanged to OrderRepository.java"))
        assertEquals(CodeLabelKind.MOVE, CodeLabels.noteKind("moved with 1 edit from OrderService.java"))
        assertNull(CodeLabels.noteKind("total → sum"))
    }
}
