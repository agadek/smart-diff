package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import java.awt.Color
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
        // outline/20-label-legend R4, R5; with "Color changes by kind" off, the entries keep this order (outline/41 R25).
        settings.colorChangesByKind = false
        val expected: List<Any> = Tag.entries + LabelLegend.ReviewedLabel + LabelLegend.ReviewLaterLabel + LabelLegend.ChangedSinceReviewLabel + LabelLegend.ROW_COLORS.map { LabelLegend.RowColor(it) } +
            RelationshipKind.entries + Confidence.entries
        assertEquals(expected, entries().map { it.key })
        assertEquals(listOf(ChangeType.CHANGED, ChangeType.ADDED, ChangeType.REMOVED), LabelLegend.ROW_COLORS)
        assertEquals("the labels the diff colors show are the row colors explained", OutlineModel.SHOWN_BY_DIFF.toSet(), LabelLegend.ROW_COLORS.flatMap { it.tags }.toSet())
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
        // outline/51-one-color-per-kind R7
        assertEquals("▲ changed since review", changed.text)
        assertEquals("the marker is not read out", CHANGED_SINCE_REVIEW_LABEL, changed.spoken)
        assertEquals(LabelColors.changedSinceReview(), changed.attributes.fgColor)
        assertFalse("not the color of an ordinary change", LabelColors.changedSinceReview() == tagColor(Tag.CHANGED))
        assertEquals(changed.text to changed.attributes, entries().single { it.key == LabelLegend.ChangedSinceReviewLabel }.fragments.single().let { it.text to it.attributes })
        // outline/39 R3 with outline/41 R19: with "Color changes by kind" on, the entry has no swatch and still follows the review-later flag.
        settings.colorChangesByKind = true
        val byKind = entries()
        val entry = byKind.single { it.key == LabelLegend.ChangedSinceReviewLabel }
        assertNull(entry.kind)
        assertEquals(changed.text to changed.attributes, entry.fragments.single().let { it.text to it.attributes })
        assertEquals(byKind.indexOfFirst { it.key == LabelLegend.ReviewLaterLabel } + 1, byKind.indexOf(entry))
        settings.colorChangesByKind = false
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
        settings.colorChangesByKind = false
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
        settings.colorChangesByKind = false
        val opened = mutableListOf<String>()
        val panel = LabelLegend.panel(settings) { opened += it }
        val link = UIUtil.findComponentsOfType(panel, HyperlinkLabel::class.java).single { it.text != LabelLegend.SHOW_TIPS_AGAIN }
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

    fun `test outline 41 R19 R25 swatches, the kinds that need reading first and the colors link`() {
        // outline/41-colors-by-kind-of-change R19, R25
        val strong = entries().take(3)
        assertEquals(listOf(ChangeKind.ADDED, ChangeKind.REMOVED, ChangeKind.CHANGED), strong.map { it.kind })
        assertTrue(strong.all { it.key is LabelLegend.RowColor })
        val quiet = entries().drop(3).takeWhile { it.kind?.quiet == true }
        assertEquals(listOf(Tag.MOVED, Tag.RENAMED, Tag.USAGES_RENAMED, Tag.REWRITE_ONLY, Tag.COMMENT_ONLY, Tag.FORMATTING_ONLY), quiet.map { it.key })
        assertTrue("every quiet entry is listed after them", entries().drop(3 + quiet.size).none { it.kind?.quiet == true })

        val opened = mutableListOf<String>()
        val savedOpener = KindColors.opener
        KindColors.opener = { opened += "colors" }
        try {
            val panel = LabelLegend.panel(settings) {}
            val lines = UIUtil.findComponentsOfType(panel, SimpleColoredComponent::class.java)
            val swatched = lines.filter { it.icon != null }.map { it.getCharSequence(false).toString() }
            assertEquals("one swatch per kind entry", entries().count { it.kind != null }, swatched.size)
            val swatches = lines.mapNotNull { it.icon as? Swatch }
            assertEquals("every swatch is a bordered swatch", swatched.size, swatches.size)
            for (swatch in swatches) assertFalse("a swatch's border differs from its fill", swatch.border.rgb == swatch.color.rgb)
            // The border is at least 3:1 against the light popups (New UI, classic) and the dark ones (Dark, Darcula, its popups).
            for (background in listOf(0xf7f8fa, 0xffffff, 0xf2f2f2)) assertTrue(contrast(Swatch.border(Color(background)).rgb and 0xffffff, background) >= 3.0)
            for (background in listOf(0x2b2d30, 0x1e1f22, 0x2b2b2b, 0x3c3f41)) assertTrue(contrast(Swatch.border(Color(background)).rgb and 0xffffff, background) >= 3.0)
            val labels = UIUtil.findComponentsOfType(panel, JLabel::class.java).map { it.text }
            assertTrue(LabelLegend.CAN_SKIM in labels)
            val links = UIUtil.findComponentsOfType(panel, HyperlinkLabel::class.java)
            assertEquals(listOf(LabelLegend.CHANGE_COLORS, LabelLegend.DOCUMENTATION, LabelLegend.SHOW_TIPS_AGAIN), links.map { it.text })
            links.first().doClick()
            assertEquals(listOf("colors"), opened)
        } finally {
            KindColors.opener = savedOpener
        }

        // R25: with the setting off, no swatches, no sub-heading and no colors link.
        settings.colorChangesByKind = false
        val off = LabelLegend.panel(settings) {}
        assertTrue(UIUtil.findComponentsOfType(off, SimpleColoredComponent::class.java).none { it.icon != null })
        assertFalse(LabelLegend.CAN_SKIM in UIUtil.findComponentsOfType(off, JLabel::class.java).map { it.text })
        assertEquals(listOf(LabelLegend.DOCUMENTATION, LabelLegend.SHOW_TIPS_AGAIN), UIUtil.findComponentsOfType(off, HyperlinkLabel::class.java).map { it.text })
    }

    fun `test outline 41 R27 every kind is named by a legend entry and its color key`() {
        // outline/41-colors-by-kind-of-change R27
        val labels = entries().map { it.label }.toSet()
        for (kind in ChangeKind.entries) {
            assertTrue("${kind.label} is a legend label", kind.label in labels)
            assertEquals(kind.label, KindColors.displayName(kind).lowercase())
        }
    }

    /** The WCAG contrast ratio of two sRGB colors. */
    private fun contrast(a: Int, b: Int): Double {
        fun luminance(rgb: Int): Double {
            fun channel(shift: Int) = ((rgb shr shift) and 0xff) / 255.0
            fun linear(c: Double) = if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
            return 0.2126 * linear(channel(16)) + 0.7152 * linear(channel(8)) + 0.0722 * linear(channel(0))
        }
        val (high, low) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (high + 0.05) / (low + 0.05)
    }
}

