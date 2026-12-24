package io.github.agadek.smartdiff.ui

import com.intellij.openapi.util.BooleanGetter
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.ui.changes.TreeSummaryText
import io.github.agadek.smartdiff.ui.merge.ConflictMark
import io.github.agadek.smartdiff.ui.merge.MergeOutlineItem
import io.github.agadek.smartdiff.ui.merge.MergeSideLabel
import io.github.agadek.smartdiff.ui.merge.appendMergeItem
import java.awt.Color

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
        assertEquals(LabelColors.changedSinceReview(), summaryColor(TreeSummaryText.parts("1 changed · 1 changed since review").first()))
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

    fun `test outline 51 R2 R4 every text of a selected row is readable on the selection`() {
        // outline/51-one-color-per-kind R2, R4
        val items = Tag.entries.map { OutlineItem(ItemKind.CHANGE, "row", listOf(it, Tag.CHANGED), note = "extracted from total", changedSinceReview = true) } +
            OutlineItem(ItemKind.CHANGE, "row", listOf(Tag.MOVED), note = "moved unchanged to A.java", confidence = Confidence.LOW, reviewed = true)
        for (selection in SELECTIONS) {
            val background = Color(selection)
            val row = SimpleColoredComponent().also { it.background = background }
            for (item in items) {
                row.clear()
                appendItem(row, item)
                assertReadable(row, background)
            }
            val file = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false).also { it.background = background }
            TreeSummaryText.render(file, "  ", "1 changed · 1 extracted · 1 moved · 1 hidden · 1 changed since review", null)
            assertReadable(file, background)
            val merge = SimpleColoredComponent().also { it.background = background }
            appendMergeItem(merge, MergeOutlineItem(MergeOutlineItem.Kind.CHANGE, "row", left = MergeSideLabel("main", "changed", listOf(Tag.CHANGED), "row"), note = "note", conflict = ConflictMark.UNRESOLVED))
            assertReadable(merge, background)
        }
    }

    private fun assertReadable(row: SimpleColoredComponent, background: Color) {
        val iterator = row.iterator()
        while (iterator.hasNext()) {
            val text = iterator.next()
            val color = iterator.textAttributes.fgColor ?: continue
            assertTrue("'$text' $color on $background", ReadableColor.contrast(color, background) >= 4.5)
        }
    }

    private companion object {
        /** The selected rows of Light, Dark, Darcula and High contrast, with and without the focus. */
        val SELECTIONS = listOf(0xD4E2FF, 0x2675BF, 0xDFE1E5, 0xD5D5D5, 0x2E436E, 0x43454A, 0x2F65CA, 0x0D293E, 0x3333FF, 0x000000)
    }
}
