package io.github.agadek.smartdiff.ui

import com.intellij.openapi.project.ProjectManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.TitledSeparator
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import javax.swing.JComponent

/** The settings page entry for the line comparison (engines/04). */
class SmartDiffConfigurableTest : BasePlatformTestCase() {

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

    fun `test engines 04 R1 R21 the checkbox is on by default and is stored`() {
        // engines/04-moved-lines R1, R21
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show moved lines in files without an engine")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.compareLinesWithoutEngine)
        } finally {
            configurable.disposeUIResources()
        }

        settings.loadState(SmartDiffSettings.SettingsState().apply { compareLinesWithoutEngine = false })
        val reopened = SmartDiffConfigurable()
        try {
            val panel = reopened.createComponent()!!
            reopened.reset()
            assertFalse("the checkbox reads the stored value", findBox(panel, "Show moved lines in files without an engine").isSelected)
        } finally {
            reopened.disposeUIResources()
        }
    }

    fun `test outline 15 R1 the compact header checkbox is in the Interface group and is stored`() {
        // outline/15-compact-outline-header R1; settings/01-settings-page R29
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Compact outline header")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val separators = UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).map { it.text }
            assertTrue("the Interface group comes before the engines: $separators", separators.indexOf("Interface") in 0 until separators.indexOf("Default Comparison Engine"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.compactOutlineHeader)
        } finally {
            configurable.disposeUIResources()
        }

        settings.loadState(SmartDiffSettings.SettingsState().apply { compactOutlineHeader = false })
        val reopened = SmartDiffConfigurable()
        try {
            val panel = reopened.createComponent()!!
            reopened.reset()
            assertFalse("the checkbox reads the stored value", findBox(panel, "Compact outline header").isSelected)
        } finally {
            reopened.disposeUIResources()
        }
    }

    fun `test outline 17 R1 the quieter rows checkbox is in the Interface group and is stored`() {
        // outline/17-quieter-outline-rows R1; settings/01-settings-page R31
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Quieter outline rows")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            assertEquals("one Interface group", 1, UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).count { it.text == "Interface" })
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals("the settings are in task order", boxes.indexOf("Compact outline header") + 1, boxes.indexOf("Quieter outline rows"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.quieterOutlineRows)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 16 R1 the review navigation checkbox is in the Interface group and is stored`() {
        // outline/16-review-navigation R1; settings/01-settings-page R30
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Review navigation in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            assertEquals("one Interface group", 1, UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).count { it.text == "Interface" })
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            val first = boxes.indexOf("Compact outline header")
            assertEquals(listOf("Compact outline header", "Quieter outline rows", "Review navigation in the outline"), boxes.subList(first, first + 3))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewNavigation)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 18 R1 the find checkbox is in the Interface group and is stored`() {
        // outline/18-find-in-outline R1; settings/01-settings-page R32
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Find in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            assertEquals("one Interface group", 1, UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).count { it.text == "Interface" })
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals("the settings are in order", boxes.indexOf("Review navigation in the outline") + 4, boxes.indexOf("Find in the outline"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.findInOutline)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 16 R21 the hidden changes checkbox follows review navigation`() {
        // outline/16-review-navigation R21; settings/01-settings-page R36
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val navigation = findBox(panel, "Review navigation in the outline")
            val box = findBox(panel, "Mention hidden unreviewed changes when all shown ones are reviewed")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue(box.isEnabled)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
            assertEquals("right under its setting", boxes.indexOf(navigation) + 1, boxes.indexOf(box))

            navigation.isSelected = false
            assertFalse("enabled only with review navigation", box.isEnabled)
            navigation.isSelected = true
            assertTrue(box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.mentionHiddenUnreviewed)
            assertTrue(settings.reviewNavigation)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 21 R1 the checkbox is under review navigation and is stored`() {
        // outline/21-review-across-files R1; settings/01-settings-page R37
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val navigation = findBox(panel, "Review navigation in the outline")
            val hidden = findBox(panel, "Mention hidden unreviewed changes when all shown ones are reviewed")
            val box = findBox(panel, "Continue review navigation in the next file")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue(box.isEnabled)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
            assertEquals("after the hidden changes checkbox", boxes.indexOf(hidden) + 1, boxes.indexOf(box))
            assertTrue("after review navigation", boxes.indexOf(navigation) < boxes.indexOf(box))

            navigation.isSelected = false
            assertFalse("enabled only with review navigation", box.isEnabled)
            navigation.isSelected = true
            assertTrue(box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewAcrossFiles)
            assertTrue(settings.reviewNavigation)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 23 R1 the behaviour changes first checkbox is in the Interface group, off and stored`() {
        // outline/23-riskiest-changes-first R1; settings/01-settings-page R40
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "List behaviour changes first")
            assertFalse("the checkbox starts off", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals("after the legend", boxes.indexOf("Show label legend and first-run hint") + 1, boxes.indexOf("List behaviour changes first"))
            assertTrue("before the relationship markers", boxes.indexOf("List behaviour changes first") < boxes.indexOf("Group relationship markers in the editor gutter"))

            box.isSelected = true
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertTrue("applying stores the setting", settings.riskiestChangesFirst)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test changes-tree 12 R18 the checkbox is in the Interface group`() {
        // changes-tree/12-refactoring-only-commits R18; settings/01-settings-page R45
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Mark refactoring-only commits in the Git log")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the review thread details checkbox (settings/01 R45, R46)",
                boxes.indexOf("Show review thread details in the outline") + 1,
                boxes.indexOf("Mark refactoring-only commits in the Git log"),
            )

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.markRefactoringOnlyCommits)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 28 R1 the checkbox is in the Interface group`() {
        // outline/28-comment-marks R1; settings/01-settings-page R44
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show review comments in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the review buttons checkbox",
                boxes.indexOf("Show review buttons on changes") + 1,
                boxes.indexOf("Show review comments in the outline"),
            )

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewCommentMarks)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 29 R1 R2 the checkbox follows the comment marks checkbox`() {
        // outline/29-review-thread-details R1, R2; settings/01-settings-page R46
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show review thread details in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "right after the review comments checkbox",
                boxes.indexOf("Show review comments in the outline") + 1,
                boxes.indexOf("Show review thread details in the outline"),
            )
            val comments = findBox(panel, "Show review comments in the outline")
            assertTrue(box.isEnabled)
            comments.isSelected = false
            assertFalse("enabled only with review comments", box.isEnabled)
            comments.isSelected = true
            assertTrue(box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewThreadDetails)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 31 R1 the single-key checkbox follows review navigation and is stored`() {
        // outline/31-outline-review-keys R1; settings/01-settings-page R48
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Single-key review shortcuts in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the next file checkbox",
                boxes.indexOf("Continue review navigation in the next file") + 1,
                boxes.indexOf("Single-key review shortcuts in the outline"),
            )
            findBox(panel, "Review navigation in the outline").isSelected = false
            assertTrue("not tied to review navigation", box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.singleKeyReview)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 26 R1 the checkbox is in the Interface group`() {
        // outline/26-review-buttons R1; settings/01-settings-page R43
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show review buttons on changes")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the fold checkbox",
                boxes.indexOf("Fold quiet declarations in the code") + 1,
                boxes.indexOf("Show review buttons on changes"),
            )

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.showReviewButtons)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 25 R1 the checkbox is in the Interface group`() {
        // outline/25-fold-quiet-declarations R1; settings/01-settings-page R42
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Fold quiet declarations in the code")
            assertFalse("the checkbox starts off", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the code labels checkbox",
                boxes.indexOf("Show change labels in the code") + 1,
                boxes.indexOf("Fold quiet declarations in the code"),
            )

            box.isSelected = true
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertTrue("applying stores the setting", settings.foldQuietDeclarations)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 24 R1 the checkbox is in the Interface group`() {
        // outline/24-labels-in-the-code R1; settings/01-settings-page R41
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show change labels in the code")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the behaviour changes first checkbox",
                boxes.indexOf("List behaviour changes first") + 1,
                boxes.indexOf("Show change labels in the code"),
            )

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.labelsInCode)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 20 R1 the legend checkbox is in the Interface group and is stored`() {
        // outline/20-label-legend R1, R10; settings/01-settings-page R34
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show label legend and first-run hint")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            assertEquals("one Interface group", 1, UIUtil.findComponentsOfType(panel, TitledSeparator::class.java).count { it.text == "Interface" })
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals("the settings are in order", boxes.indexOf("Find in the outline") + 1, boxes.indexOf("Show label legend and first-run hint"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.labelLegend)
            assertFalse("the page does not change the notice", settings.labelLegendHintShown)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 19 R1 the grouped markers checkbox is in the Interface group and follows moved code`() {
        // outline/19-relationship-gutter-marker R1, R11; settings/01-settings-page R33
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val moved = findBox(panel, "Mark moved code in the editors")
            val box = findBox(panel, "Group relationship markers in the editor gutter")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue(box.isEnabled)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertTrue("after the other interface settings", boxes.indexOf("Group relationship markers in the editor gutter") > boxes.indexOf("Show label legend and first-run hint"))

            moved.isSelected = false
            assertFalse("enabled only with moved-code markers", box.isEnabled)
            moved.isSelected = true
            assertTrue(box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.groupRelationshipMarkers)
            assertTrue(settings.markMovedCode)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test engines 04 R17 the default engine table has no Lines row`() {
        // engines/04-moved-lines R17: the line engine is not registered on the extension point.
        val engines = EngineRegistry.getInstance(ProjectManager.getInstance().defaultProject).engines()
        assertTrue("the line engine is not registered", engines.none { it.id.value == "smartdiff.lines" })
        assertTrue("no language offers a Lines default", SmartDiffConfigurable.languagesWithEngines(engines).none { (_, choices) ->
            choices.any { it.displayName == "Lines" }
        })
    }

    private fun findBox(panel: JComponent, text: String): JBCheckBox =
        UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).first { it.text == text }
}
