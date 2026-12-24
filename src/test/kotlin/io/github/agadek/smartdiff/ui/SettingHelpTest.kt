package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.util.JDOMUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import com.intellij.util.xmlb.XmlSerializer
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import javax.swing.JComponent
import javax.swing.JLabel

/** The help icon of each settings checkbox (settings/02-setting-help). */
class SettingHelpTest : BasePlatformTestCase() {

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

    fun `test settings 02 R1 R6 R8 every checkbox has a help icon with the same help`() {
        // settings/02-setting-help R1, R6, R8
        withPage { panel ->
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
            assertTrue("the page has checkboxes", boxes.size > 20)
            val missing = boxes.filter { help(it) == null }.map { it.text }
            assertEquals("checkboxes without help", emptyList<String>(), missing)

            val icons = UIUtil.findComponentsOfType(panel, JLabel::class.java).filter { help(it) != null }
            assertEquals("one help icon per checkbox", boxes.size, icons.size)
            assertTrue("each icon is the context help icon", icons.all { it.icon == AllIcons.General.ContextHelp })
            assertEquals("each icon carries its checkbox's help", boxes.map { help(it) }, icons.map { help(it) })
        }
    }

    fun `test settings 02 R2 R3 R4 R8 every tooltip has an On and an Off paragraph`() {
        // settings/02-setting-help R2, R3, R4, R8
        withPage { panel ->
            for (box in UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)) {
                val help = help(box)!!
                assertTrue("on text of ${box.text}", help.on.isNotBlank())
                assertTrue("off text of ${box.text}", help.off.isNotBlank())
                assertEquals("two paragraphs for ${box.text}", "On: ${help.on}<p>Off: ${help.off}", help.description)
                assertFalse("on and off differ for ${box.text}", help.on == help.off)
            }
        }
        assertEquals("no help for a checkbox that is not on the page", emptySet<String>(), SettingHelp.byText.keys - pageTexts())
    }

    fun `test settings 02 R5 a dependent checkbox names the setting it depends on`() {
        // settings/02-setting-help R5
        val dependsOn = mapOf(
            "Summarize generated files in the Changes tree" to "Mark generated files",
            "Mention hidden unreviewed changes when all shown ones are reviewed" to "Review navigation in the outline",
            "Show what is left at the end of a review" to "Review navigation in the outline",
            "Continue review navigation in the next file" to "Review navigation in the outline",
            "Group relationship markers in the editor gutter" to "Mark moved code in the editors",
        )
        for ((text, parent) in dependsOn) {
            assertTrue("$text names $parent", SettingHelp.of(text).description.contains("\"$parent\""))
        }
        for (rule in EquivalenceRule.entries) {
            assertTrue(rule.name, SettingHelp.equivalenceRule(rule).description.contains("\"Mark rewrite-only changes\""))
        }
        assertTrue(SettingHelp.changeType(ChangeType.COMMENT_ONLY).description.contains("\"Mark comment-only changes\""))
        assertTrue(SettingHelp.changeType(ChangeType.REWRITE_ONLY).description.contains("\"Mark rewrite-only changes\""))
    }

    fun `test settings 02 R6 generated help names its item`() {
        // settings/02-setting-help R6
        for (type in ChangeType.entries) {
            assertTrue(type.name, SettingHelp.changeType(type).on.startsWith("Changes labelled \"${type.text}\""))
        }
        for (kind in RelationshipKind.entries) {
            assertTrue(kind.name, SettingHelp.relationshipKind(kind).description.contains(relationshipKindText(kind)))
        }
        for (rule in EquivalenceRule.entries) {
            val description = SettingHelp.equivalenceRule(rule).description
            assertTrue(rule.name, description.contains(rule.language) && description.contains(rule.displayName, ignoreCase = true))
        }
    }

    fun `test settings 02 R7 the help icons change no setting`() {
        // settings/02-setting-help R7
        val before = snapshot()
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            assertFalse("the page starts unmodified", configurable.isModified)
            configurable.apply()
            assertEquals("applying an untouched page keeps every setting", before, snapshot())
            val box = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).first { it.text == "Find in the outline" }
            box.isSelected = false
            configurable.apply()
            assertFalse("a checkbox with help is stored as before", settings.findInOutline)
        } finally {
            configurable.disposeUIResources()
        }
    }

    private fun snapshot(): String = JDOMUtil.write(XmlSerializer.serialize(settings.state))

    private fun help(component: JComponent): ToggleHelp? = component.getClientProperty(SettingHelp.KEY) as? ToggleHelp

    private fun pageTexts(): Set<String> {
        var texts = emptySet<String>()
        withPage { panel -> texts = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }.toSet() }
        return texts
    }

    private fun withPage(check: (JComponent) -> Unit) {
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            check(panel)
        } finally {
            configurable.disposeUIResources()
        }
    }
}
