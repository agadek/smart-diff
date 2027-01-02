package io.github.agadek.smartdiff.ui

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.JDOMUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import com.intellij.util.xmlb.XmlSerializer
import java.awt.Component
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JEditorPane
import javax.swing.JLabel

/** Presets, the short parent page and the collapsed Advanced groups (settings/05-calmer-settings). */
class SettingsPresetsTest : BasePlatformTestCase() {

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

    fun `test settings 05 R5 Reviewer is the defaults, Everything turns every switch on`() {
        // settings/05-calmer-settings R5, R6
        assertEquals("the defaults match Reviewer", SettingsPreset.REVIEWER, SettingsPresets.matching(settings))
        for (switch in SettingsPresets.SWITCHES) {
            assertEquals(switch.setting.name, switch.setting.get(settings), switch.reviewer)
            assertTrue(switch.setting.name, switch.everything)
        }
        val minimalOn = SettingsPresets.SWITCHES.filter { it.minimal }.map { it.setting.name }.toSet()
        assertTrue(
            "Minimal keeps the main switches",
            minimalOn.containsAll(setOf("showOutline", "labelsInCode", "showReviewButtons", "showChangesSummary")),
        )
        assertTrue("Minimal is the shortest", minimalOn.size < SettingsPresets.SWITCHES.count { it.reviewer })
        assertFalse("R6: the Viewed sync is not part of a preset", SettingsPresets.SWITCHES.any { it.setting.name == "tickViewedFiles" })
    }

    fun `test settings 05 R2 R6 a preset sets its switches and nothing else`() {
        // settings/05-calmer-settings R2, R6
        settings.hiddenChangeTypes = setOf(ChangeType.MOVED)
        settings.useStructureViewFallback = false
        SettingsPresets.apply(settings, SettingsPreset.MINIMAL)
        assertEquals(SettingsPreset.MINIMAL, SettingsPresets.matching(settings))
        assertFalse(settings.markMovedCode)
        assertTrue(settings.showOutline)
        assertEquals("filters stay", setOf(ChangeType.MOVED), settings.hiddenChangeTypes)
        assertFalse("what is analyzed stays", settings.useStructureViewFallback)

        SettingsPresets.apply(settings, SettingsPreset.EVERYTHING)
        assertEquals(SettingsPreset.EVERYTHING, SettingsPresets.matching(settings))
        assertTrue(settings.foldQuietDeclarations)
        assertFalse("the Viewed sync stays off", settings.tickViewedFiles)

        settings.foldQuietDeclarations = false
        assertNull("one changed switch matches no preset", SettingsPresets.matching(settings))
    }

    fun `test outline 65 R11 presets keep the position`() {
        // outline/65-outline-position R11
        settings.outlinePosition = OutlinePosition.LEFT
        for (preset in SettingsPreset.entries) {
            SettingsPresets.apply(settings, preset)
            assertEquals(preset.name, OutlinePosition.LEFT, settings.outlinePosition)
        }
    }

    fun `test settings 05 R1 to R4 the buttons apply a preset to every open page, and Undo puts it back`() {
        // settings/05-calmer-settings R1, R2, R3, R4
        var told = 0
        val connection = ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
        connection.subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { told++ })
        val pages = AllSettingsPages()
        try {
            val panel = pages.createComponent()
            pages.reset()
            assertEquals(SettingsPreset.entries.map { it.text }, buttons(panel).map { it.text })
            assertTrue(labels(panel).toString(), SmartDiffConfigurable.matchesText(SettingsPreset.REVIEWER) in labels(panel))
            val undo = UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == SmartDiffConfigurable.UNDO }
            assertFalse("no Undo before a preset", undo.isVisible)

            // An unapplied change on a child page is dropped by the preset (R2).
            findBox(panel, "Find in the outline").isSelected = false
            buttons(panel).single { it.text == SettingsPreset.MINIMAL.text }.doClick()
            assertEquals("stored right away", SettingsPreset.MINIMAL, SettingsPresets.matching(settings))
            assertTrue("open diffs are told", told > 0)
            assertFalse("the child pages show the preset", findBox(panel, "Mark moved code in the editors").isSelected)
            assertTrue("an unapplied change is dropped", findBox(panel, "Find in the outline").isSelected)
            assertFalse("nothing is left to apply", pages.isModified)
            assertTrue(labels(panel).toString(), SmartDiffConfigurable.matchesText(SettingsPreset.MINIMAL) in labels(panel))
            assertTrue("Undo shows", undo.isVisible)

            undo.doClick()
            assertEquals("Undo puts the switches back", SettingsPreset.REVIEWER, SettingsPresets.matching(settings))
            assertTrue(findBox(panel, "Mark moved code in the editors").isSelected)
            assertFalse(undo.isVisible)

            findBox(panel, "Mark moved code in the editors").isSelected = false
            pages.apply()
            pages.reset()
            assertTrue(labels(panel).toString(), SmartDiffConfigurable.CUSTOM in labels(panel))
        } finally {
            pages.disposeUIResources()
        }
    }

    fun `test settings 05 R1 R3 an applied change renames the match and ends Undo`() {
        // settings/05-calmer-settings R1, R3
        val pages = AllSettingsPages()
        try {
            val panel = pages.createComponent()
            pages.reset()
            val undo = UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == SmartDiffConfigurable.UNDO }
            buttons(panel).single { it.text == SettingsPreset.EVERYTHING.text }.doClick()
            assertTrue("Undo shows", undo.isVisible)

            findBox(panel, "Mark moved code in the editors").isSelected = false
            pages.apply()
            assertTrue("the label follows Apply without a reset: ${labels(panel)}", SmartDiffConfigurable.CUSTOM in labels(panel))
            assertFalse("Undo would revert the applied change", undo.isVisible)
            assertFalse(settings.markMovedCode)
        } finally {
            pages.disposeUIResources()
        }
    }

    fun `test settings 05 R10 settings saved with the retired switches still load`() {
        // settings/05-calmer-settings R10
        val xml = """
            <SettingsState>
              <option name="mentionHiddenUnreviewed" value="false" />
              <option name="reviewThreadDetails" value="false" />
              <option name="markMovedCode" value="false" />
              <option name="hiddenChangeTypes" value="${ChangeType.MOVED.name}" />
            </SettingsState>
        """.trimIndent()
        val state = XmlSerializer.deserialize(JDOMUtil.load(xml), SmartDiffSettings.SettingsState::class.java)
        settings.loadState(state)
        assertFalse("other values stay", settings.markMovedCode)
        assertEquals(setOf(ChangeType.MOVED), settings.hiddenChangeTypes)
        assertTrue("the rest keep their defaults", settings.reviewCommentMarks)
    }

    fun `test settings 05 R8 the viewer group says how to pick the viewer`() {
        // settings/05-calmer-settings R8
        val page = SmartDiffConfigurable()
        try {
            val panel = page.createComponent()!!
            // A comment row is an editor pane, so read its plain text rather than a label's.
            val texts = UIUtil.findComponentsOfType(panel, JEditorPane::class.java).map { it.document.getText(0, it.document.length) }
            assertTrue(texts.toString(), texts.any { it.contains(FilteringDiffTool.NAME) && it.contains("viewer menu") })
        } finally {
            page.disposeUIResources()
        }
    }

    fun `test settings 05 R9 the Advanced groups start collapsed`() {
        // settings/05-calmer-settings R9
        val advanced = mapOf(
            OutlineSettingsPage() to listOf("Minimize the outline in narrow diff windows", "Find in the outline"),
            CodeSettingsPage() to listOf("Group relationship markers in the editor gutter", "Follow moved code in the editors"),
            ReviewSettingsPage() to listOf("Continue review navigation in the next file", "Show key hints at the bottom of the outline"),
        )
        for ((page, texts) in advanced) {
            try {
                val panel = page.createComponent()!!
                page.reset()
                for (text in texts) assertFalse("$text starts hidden", shown(findBox(panel, text), panel))
                assertTrue("the rest shows", UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).filter { it.text !in texts }
                    .any { shown(it, panel) })
            } finally {
                page.disposeUIResources()
            }
        }
    }

    private fun shown(component: Component, root: JComponent): Boolean =
        generateSequence(component) { it.parent }.takeWhile { it !== root }.all { it.isVisible }

    private fun buttons(panel: JComponent): List<JButton> =
        UIUtil.findComponentsOfType(panel, JButton::class.java).filter { button -> SettingsPreset.entries.any { it.text == button.text } }

    private fun labels(panel: JComponent): List<String> = UIUtil.findComponentsOfType(panel, JLabel::class.java).mapNotNull { it.text }

    private fun findBox(panel: JComponent, text: String): JBCheckBox =
        UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).first { it.text == text }
}
