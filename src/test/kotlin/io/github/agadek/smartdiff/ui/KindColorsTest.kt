package io.github.agadek.smartdiff.ui

import com.intellij.diff.util.TextDiffType
import com.intellij.openapi.diff.DiffColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Color

/** The color keys of the change kinds and their page (outline/41 R9, R13, R14 to R17). */
class KindColorsTest : BasePlatformTestCase() {

    private val light = mapOf(
        ChangeKind.ADDED to 0xc3daad, ChangeKind.REMOVED to 0xffc1b7, ChangeKind.CHANGED to 0xb7d2ff, ChangeKind.MOVED to 0xffe0ff,
        ChangeKind.COMMENT_ONLY to 0xe4eab0, ChangeKind.REWRITE_ONLY to 0xc2e1ed, ChangeKind.FORMATTING_ONLY to 0xf6f6f6,
        ChangeKind.USAGES_RENAMED to 0xf2dfd3,
    )
    private val dark = mapOf(
        ChangeKind.ADDED to 0x0c3b11, ChangeKind.REMOVED to 0x5d1f0b, ChangeKind.CHANGED to 0x0d2f70, ChangeKind.MOVED to 0x291832,
        ChangeKind.COMMENT_ONLY to 0x2e1c00, ChangeKind.REWRITE_ONLY to 0x003042, ChangeKind.FORMATTING_ONLY to 0x272727,
        ChangeKind.USAGES_RENAMED to 0x3e1416,
    )

    fun `test outline 41 R14 R15 the page lists eight keys and previews each`() {
        // outline/41-colors-by-kind-of-change R14, R15, R27
        val page = SmartDiffColorSettingsPage()
        assertEquals("SMART Diff", page.displayName)
        val names = page.attributeDescriptors.map { it.displayName }
        assertEquals(
            listOf("Added", "Removed", "Changed", "Moved", "Comment-only", "Rewrite-only", "Formatting-only", "Usages renamed")
                .map { "Diff by kind of change//$it" },
            names,
        )
        assertEquals(ChangeKind.entries.map(KindColors::key), page.attributeDescriptors.map { it.key })
        val tags = page.additionalHighlightingTagToDescriptorMap!!
        assertEquals(8, tags.size)
        for ((tag, key) in tags) {
            assertEquals("one change of each kind in the preview", 1, Regex("<$tag>").findAll(page.demoText).count())
            assertTrue(key in page.attributeDescriptors.map { it.key })
        }
    }

    fun `test outline 41 R16 R17 the default colors of the schemes`() {
        // outline/41-colors-by-kind-of-change R16, R17
        val manager = EditorColorsManager.getInstance()
        val default = manager.getScheme("Default") ?: error("no Default scheme")
        val darcula = manager.getScheme("Darcula") ?: error("no Darcula scheme")
        for (kind in ChangeKind.entries) {
            assertEquals("light ${kind.label}", Color(light.getValue(kind)), KindColors.line(kind, default))
            assertEquals("dark ${kind.label}", Color(dark.getValue(kind)), KindColors.line(kind, darcula))
        }
        val contrast = manager.getScheme("High contrast") ?: return
        val base = mapOf(ChangeKind.ADDED to DiffColors.DIFF_INSERTED, ChangeKind.REMOVED to DiffColors.DIFF_DELETED)
        for (kind in ChangeKind.entries) {
            val expected = contrast.getAttributes(base[kind] ?: DiffColors.DIFF_MODIFIED)?.backgroundColor
            assertEquals("high contrast ${kind.label}", expected, KindColors.line(kind, contrast))
        }
    }

    fun `test outline 41 R9 R13 a kind's type fills with its line color and marks with its word color`() {
        // outline/41-colors-by-kind-of-change R9, R10, R13
        val scheme = EditorColorsManager.getInstance().globalScheme
        for (kind in ChangeKind.entries) {
            val type = KindDiffType.of(kind, 10)
            assertSame("one instance per kind and contrast", type, KindDiffType.of(kind, 10))
            val line = KindColors.line(kind, scheme) ?: KindDiffType.base(kind).getColor(null)
            assertEquals(line, type.getColor(null))
            assertEquals(line, type.getIgnoredColor(null))
            val word = WordColor.of(line, scheme.defaultBackground, 10)
            assertEquals(word, type.getMarkerColor(null))
            assertEquals(word, KindDiffType.of(kind, 10, word = true).getColor(null))
            assertNotSame(TextDiffType.MODIFIED, type)
        }
    }
}
