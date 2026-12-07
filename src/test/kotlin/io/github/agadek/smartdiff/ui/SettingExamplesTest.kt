package io.github.agadek.smartdiff.ui

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import javax.swing.JComponent
import javax.swing.JLabel

/** The pictures in the help of the settings whose effect can be seen (settings/03-setting-help-examples). */
class SettingExamplesTest : BasePlatformTestCase() {

    fun `test settings 03 R1 the settings with a picture are checkboxes on the page`() {
        // settings/03-setting-help-examples R1
        val texts = SettingHelp.byText.keys
        assertEquals("pictures of settings that are not on the page", emptyList<String>(), SettingExamples.TEXTS - texts)
        assertEquals("each setting once", SettingExamples.TEXTS.size, SettingExamples.TEXTS.toSet().size)
        for (text in texts) {
            assertEquals("a picture exactly for the listed settings: $text", text in SettingExamples.TEXTS, SettingExamples.of(text) != null)
        }
    }

    fun `test settings 03 R1 R2 the help icon of a setting with a picture shows it`() {
        // settings/03-setting-help-examples R1, R2; settings/02-setting-help R8
        withPage { panel ->
            val icons = UIUtil.findComponentsOfType(panel, JLabel::class.java).filter { it.getClientProperty(SettingHelp.KEY) != null }
            val withPicture = icons.filterIsInstance<SettingHelpIcon>()
            assertEquals("one icon with a picture per listed setting", SettingExamples.TEXTS.sorted(), withPicture.map { it.setting }.sorted())
            for (icon in withPicture) assertSame(icon.setting, SettingHelp.of(icon.setting), icon.help)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).filter { it.text in SettingExamples.TEXTS }
            assertEquals("each listed setting is a checkbox on the page", SettingExamples.TEXTS.size, boxes.size)
        }
    }

    fun `test settings 03 R3 the On and Off pictures differ`() {
        // settings/03-setting-help-examples R3
        for (text in SettingExamples.TEXTS) {
            val example = SettingExamples.of(text)!!
            assertTrue("on picture of $text", example.on.lines.isNotEmpty())
            assertTrue("off picture of $text", example.off.lines.isNotEmpty())
            assertFalse("on and off pictures differ for $text", example.on.signature == example.off.signature)
        }
    }

    fun `test settings 03 R4 pictures draw rows as the plugin does`() {
        // settings/03-setting-help-examples R4; relationships/08 R12, declarations/10 R11, outline/16 R13
        val codeMove = SettingExamples.of("Detect code moved inside declarations")!!.on.lines.map { it.text }
        assertTrue(codeMove.toString(), "moved code lines 12–14 → 18–20  moved" in codeMove)
        val tokens = SettingExamples.of("Highlight changed tokens in the SMART Diff viewer")!!.on.lines
        assertTrue("changed lines keep their line colour", tokens.all { it.background != null })
        val status = SettingExamples.of("Review navigation in the outline")!!.on.lines.last().text
        assertTrue(status, status.startsWith("1 of 2 reviewed · "))
    }

    fun `test settings 03 R4 an editor picture takes the editor scheme's background`() {
        // settings/03-setting-help-examples R4
        val view = SettingExamples.of("Mark moved code in the editors")!!.on
        assertTrue(view.editor)
        assertEquals(EditorColorsManager.getInstance().globalScheme.defaultBackground, SettingExamples.render(view).background)
        val tree = SettingExamples.of("Mark comment-only changes")!!.on
        assertEquals(UIUtil.getTreeBackground(), SettingExamples.render(tree).background)
    }

    fun `test settings 03 R2 R5 the popup has both texts and both pictures`() {
        // settings/03-setting-help-examples R2, R5
        for (text in SettingExamples.TEXTS) {
            val help = SettingHelp.of(text)
            val content = SettingHelpIcon(help, text).popupContent()
            val labels = UIUtil.findComponentsOfType(content, JLabel::class.java).map { it.text }
            assertTrue("on text of $text", labels.any { it.contains("On:") && it.contains(OutlinePanel.escape(help.on)) })
            assertTrue("off text of $text", labels.any { it.contains("Off:") && it.contains(OutlinePanel.escape(help.off)) })
            assertTrue("captions of $text", labels.containsAll(listOf(SettingExamples.ON, SettingExamples.OFF)))
            val example = SettingExamples.of(text)!!
            val drawn = UIUtil.findComponentsOfType(content, SimpleColoredComponent::class.java).map { it.getCharSequence(false).toString() }
            for (line in example.on.lines + example.off.lines) {
                if (line.text.isNotEmpty()) assertTrue("$text draws \"${line.text}\"", line.text in drawn)
            }
            val size = content.preferredSize
            assertTrue("$text has a size", size.width > 0 && size.height > 0)
        }
    }

    private fun withPage(check: (JComponent) -> Unit) {
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            check(panel)
        } finally {
            configurable.disposeUIResources()
        }
    }
}
