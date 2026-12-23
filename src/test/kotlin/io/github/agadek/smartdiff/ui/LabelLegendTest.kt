package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import java.io.File
import javax.swing.JLabel

/** The label legend's entries and content (outline/20). */
class LabelLegendTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    private fun entries() = LabelLegend.entries(settings)

    fun `test outline 20 R4 R5 every label, relationship, confidence word and row colour has one entry`() {
        // outline/20-label-legend R4, R5
        val expected: List<Any> = Tag.entries + LabelLegend.ReviewedLabel + LabelLegend.ReviewLaterLabel + LabelLegend.ChangedSinceReviewLabel + LabelLegend.ROW_COLORS.map { LabelLegend.RowColor(it) } +
            RelationshipKind.entries + Confidence.entries
        assertEquals(expected, entries().map { it.key })
        assertEquals(listOf(ChangeType.CHANGED, ChangeType.ADDED, ChangeType.REMOVED), LabelLegend.ROW_COLORS)
        assertEquals("the colored labels are the colors explained", OutlineModel.COLORED_TAGS.toSet(), LabelLegend.ROW_COLORS.flatMap { it.tags }.toSet())
        for (entry in entries()) {
            assertTrue("one sentence: ${entry.explanation}", entry.explanation.endsWith(".") && !entry.explanation.dropLast(1).contains(". "))
        }
    }

    fun `test outline 20 R4 R5 each label is drawn as the rows draw it`() {
        // outline/20-label-legend R4, R5
        for (tag in Tag.entries) {
            val row = SimpleColoredComponent()
            appendItem(row, OutlineItem(ItemKind.CHANGE, "row", listOf(tag)))
            val iterator = row.iterator().also { repeat(3) { _ -> it.next() } }
            val entry = entries().single { it.key == tag }
            assertEquals(tag.text, entry.label)
            assertEquals(iterator.fragment, entry.label)
            assertEquals(iterator.textAttributes, entry.fragments.single().attributes)
        }
        for (confidence in Confidence.entries) {
            val label = rowLabels(OutlineItem(ItemKind.RELATIONSHIP, "row", confidence = confidence), quiet = false).single()
            assertEquals(label.text to label.attributes, entries().single { it.key == confidence }.fragments.single().let { it.text to it.attributes })
        }
        // outline/12-reviewed-marks R4: a reviewed row has no `reviewed` label, it starts with the check mark the legend shows.
        assertEquals(emptyList<String>(), rowLabels(OutlineItem(ItemKind.CHANGE, "row", reviewed = true), quiet = false).map { it.text })
        val reviewed = SimpleColoredComponent().also { appendItem(it, OutlineItem(ItemKind.CHANGE, "row", reviewed = true)) }
        assertEquals("$REVIEWED_MARK row", reviewed.getCharSequence(false).toString())
        assertEquals(REVIEWED_MARK, entries().single { it.key == LabelLegend.ReviewedLabel }.label)
        // outline/26-review-buttons R18
        val later = rowLabels(OutlineItem(ItemKind.CHANGE, "row", later = true), quiet = false).single()
        assertEquals(later.text to later.attributes, entries().single { it.key == LabelLegend.ReviewLaterLabel }.fragments.single().let { it.text to it.attributes })
        // outline/39-changed-since-review R3
        val changed = rowLabels(OutlineItem(ItemKind.CHANGE, "row", changedSinceReview = true), quiet = false).single()
        assertEquals(CHANGED_SINCE_REVIEW_LABEL, changed.text)
        assertEquals(changed.text to changed.attributes, entries().single { it.key == LabelLegend.ChangedSinceReviewLabel }.fragments.single().let { it.text to it.attributes })
        assertEquals(
            listOf("rename a() → b()", "moved a()", "kind change trait → class A", "extracted b() from a()", "inlined a() into b()", "moved code a() → b()"),
            RelationshipKind.entries.map { kind -> entries().single { it.key == kind }.label },
        )
        for (type in LabelLegend.ROW_COLORS) {
            assertEquals(tagColor(type.tags.first()), entries().single { it.key == LabelLegend.RowColor(type) }.fragments.single().attributes.fgColor)
        }
    }

    fun `test outline 20 R6 opt-in labels are marked while their setting is off`() {
        // outline/20-label-legend R6
        fun optIn() = entries().filter { it.optIn }.map { it.key }
        assertEquals(listOf(Tag.COMMENT_ONLY, Tag.REWRITE_ONLY), optIn())
        settings.markCommentOnly = true
        assertEquals(listOf(Tag.REWRITE_ONLY), optIn())
        settings.markRewriteOnly = true
        assertEquals(emptyList<Any>(), optIn())
        settings.markCommentOnly = false
        val shown = UIUtil.findComponentsOfType(LabelLegend.panel(settings) {}, SimpleColoredComponent::class.java).map { it.getCharSequence(false).toString() }
        assertTrue(shown.toString(), "comment-only (opt-in)" in shown)
        assertTrue(shown.toString(), "rewrite-only" in shown)
    }

    fun `test outline 20 R7 each entry names a dictionary heading`() {
        // outline/20-label-legend R7
        val headings = File("docs/GLOSSARY.md").readLines().filter { it.startsWith("### ") }.map { it.removePrefix("### ").trim() }.toSet()
        assertTrue("the dictionary is read", headings.size > 50)
        for (entry in entries()) assertTrue("'${entry.label}' names '${entry.term}'", entry.term in headings)
    }

    fun `test outline 20 R8 the documentation link`() {
        // outline/20-label-legend R8
        val opened = mutableListOf<String>()
        val panel = LabelLegend.panel(settings) { opened += it }
        val link = UIUtil.findComponentsOfType(panel, HyperlinkLabel::class.java).single()
        assertEquals("More in the documentation", link.text)
        assertEquals("showing the legend opens nothing", emptyList<String>(), opened)
        link.doClick()
        assertEquals(listOf("https://github.com/agadek/smart-diff#features"), opened)
        val grid = link.parent
        assertSame("the link is the last line", link, grid.components.last())
        val lines = UIUtil.findComponentsOfType(panel, SimpleColoredComponent::class.java)
        assertEquals("one line for each entry", entries().size, lines.size)
        val explanations = UIUtil.findComponentsOfType(panel, JLabel::class.java).map { it.text }
        assertTrue(explanations.containsAll(entries().map { it.explanation }))
    }
}
