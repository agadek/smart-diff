package io.github.agadek.smartdiff.ui

import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.ThreeStateCheckBox
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import javax.swing.JComponent
import javax.swing.JSpinner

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

    fun `test outline 38 R1 the narrow window checkbox is first on the Outline page and on by default`() {
        // outline/38-minimised-outline-in-narrow-windows R1; settings/01-settings-page R52
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Minimize the outline in narrow diff windows")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Minimize the outline in narrow diff windows") + 1, boxes.indexOf("Compact outline header"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.minimiseOutlineWhenNarrow)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 37 R1 the fade checkbox follows the grey checkbox and is on by default`() {
        // outline/37-reviewed-code-fades R1; settings/01-settings-page R51
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Fade reviewed code in the editors")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Color changes by kind") + 1, boxes.indexOf("Fade reviewed code in the editors"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.fadeReviewedCode)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test engines 04 R1 R21 the checkbox is on by default and is stored`() {
        // engines/04-moved-lines R1, R21
        val configurable = AllSettingsPages()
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
        val reopened = AllSettingsPages()
        try {
            val panel = reopened.createComponent()!!
            reopened.reset()
            assertFalse("the checkbox reads the stored value", findBox(panel, "Show moved lines in files without an engine").isSelected)
        } finally {
            reopened.disposeUIResources()
        }
    }

    fun `test outline 15 R1 the compact header checkbox is on by default and stored`() {
        // outline/15-compact-outline-header R1; settings/01-settings-page R29
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Compact outline header")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.compactOutlineHeader)
        } finally {
            configurable.disposeUIResources()
        }

        settings.loadState(SmartDiffSettings.SettingsState().apply { compactOutlineHeader = false })
        val reopened = AllSettingsPages()
        try {
            val panel = reopened.createComponent()!!
            reopened.reset()
            assertFalse("the checkbox reads the stored value", findBox(panel, "Compact outline header").isSelected)
        } finally {
            reopened.disposeUIResources()
        }
    }

    fun `test outline 17 R1 the quieter rows checkbox is on by default and stored`() {
        // outline/17-quieter-outline-rows R1; settings/01-settings-page R31
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Quieter outline rows")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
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

    fun `test outline 16 R1 the review navigation checkbox is on by default and stored`() {
        // outline/16-review-navigation R1; settings/01-settings-page R30
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Review navigation in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewNavigation)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 18 R1 the find checkbox is on by default and stored`() {
        // outline/18-find-in-outline R1; settings/01-settings-page R32
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Find in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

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
        val configurable = AllSettingsPages()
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
        val configurable = AllSettingsPages()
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
            // outline/40 R1: the end-of-review checkbox comes between them.
            val end = findBox(panel, "Show what is left at the end of a review")
            assertEquals("after the hidden changes checkbox", boxes.indexOf(hidden) + 1, boxes.indexOf(end))
            assertEquals("after the end-of-review checkbox", boxes.indexOf(end) + 1, boxes.indexOf(box))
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

    fun `test outline 23 R1 the behaviour changes first checkbox, off and stored`() {
        // outline/23-riskiest-changes-first R1; settings/01-settings-page R40
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "List behaviour changes first")
            assertFalse("the checkbox starts off", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = true
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertTrue("applying stores the setting", settings.riskiestChangesFirst)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test changes-tree 12 R18 the checkbox is on its page`() {
        // changes-tree/12-refactoring-only-commits R18; settings/01-settings-page R45
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Mark refactoring-only commits in the Git log")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.markRefactoringOnlyCommits)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 28 R1 the checkbox is on its page`() {
        // outline/28-comment-marks R1; settings/01-settings-page R44
        val configurable = AllSettingsPages()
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
        val configurable = AllSettingsPages()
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

    fun `test outline 31 R1 the single-key checkbox is on the Review page after review navigation and is stored`() {
        // outline/31-outline-review-keys R1; settings/01-settings-page R48; settings/04-settings-pages R4
        val configurable = ReviewSettingsPage()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Single-key review shortcuts in the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the toolbar count checkbox",
                boxes.indexOf("Count the outline's changes in the toolbar") + 1,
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

    fun `test outline 35 R1 R8 the key hints checkbox follows the single-key checkbox and is stored`() {
        // outline/35-key-hints-toggle R1, R8; settings/01-settings-page R49
        val configurable = ReviewSettingsPage()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show key hints at the bottom of the outline")
            assertTrue("the checkbox starts on", box.isSelected)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the single-key checkbox",
                boxes.indexOf("Single-key review shortcuts in the outline") + 1,
                boxes.indexOf("Show key hints at the bottom of the outline"),
            )
            findBox(panel, "Review navigation in the outline").isSelected = false
            assertFalse("R8: tied to review navigation", box.isEnabled)
            findBox(panel, "Review navigation in the outline").isSelected = true

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.showKeyHints)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 26 R1 the checkbox is on its page`() {
        // outline/26-review-buttons R1; settings/01-settings-page R43
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show review buttons on changes")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.showReviewButtons)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 25 R1 the checkbox is on its page`() {
        // outline/25-fold-quiet-declarations R1; settings/01-settings-page R42
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Fold minor declarations in the code")
            assertFalse("the checkbox starts off", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(
                "after the code labels checkbox",
                boxes.indexOf("Show change labels in the code") + 1,
                boxes.indexOf("Fold minor declarations in the code"),
            )

            box.isSelected = true
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertTrue("applying stores the setting", settings.foldQuietDeclarations)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 46 R1 the toolbar count checkbox follows the next file checkbox and stores the setting`() {
        // outline/46-toolbar-count R1; settings/01-settings-page R60
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Count the outline's changes in the toolbar")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Continue review navigation in the next file") + 1, boxes.indexOf("Count the outline's changes in the toolbar"))
            findBox(panel, "Review navigation in the outline").isSelected = false
            assertTrue("not tied to review navigation", box.isEnabled)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.outlineCountInToolbar)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 42 R1 the follow checkbox is on by default and stores the setting`() {
        // outline/42-follow-moved-code R1; settings/01-settings-page R57
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Follow moved code in the editors")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue("it does not depend on the moved-code markers", box.isEnabled)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.followMovedCode)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 44 R1 the apply arrows checkbox ends the In the Code page and stores the setting`() {
        // outline/44-calmer-divider R1; settings/01-settings-page R58
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show apply arrows only where you point")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Highlight changed tokens in the SMART Diff viewer") + 1, boxes.indexOf("Show apply arrows only where you point"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.arrowsWherePointing)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 47 R1 the side title checkbox comes before the changed token checkbox and stores the setting`() {
        // outline/47-side-titles R1; settings/01-settings-page R61
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Label the sides Before and After")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Highlight changed tokens in the SMART Diff viewer") - 1, boxes.indexOf("Label the sides Before and After"))

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.sideTitleTags)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 41 R1 to R3 the kind checkbox, its contrast and the colors link`() {
        // outline/41-colors-by-kind-of-change R1, R2, R3; settings/01-settings-page R54, R55, R56
        val configurable = AllSettingsPages()
        val savedOpener = KindColors.opener
        var opened = 0
        KindColors.opener = { opened++ }
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, CodeSettingsPage.COLOR_BY_KIND)
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals(boxes.indexOf("Fold minor declarations in the code") + 1, boxes.indexOf(CodeSettingsPage.COLOR_BY_KIND))

            val spinner = UIUtil.findComponentsOfType(panel, JSpinner::class.java).single()
            assertEquals(10, spinner.value)
            assertTrue(spinner.isEnabled)
            val link = UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == CodeSettingsPage.CHANGE_COLORS }
            link.doClick()
            assertEquals("the link opens the colors", 1, opened)

            spinner.value = 30
            box.isSelected = false
            assertFalse("the contrast is enabled only while the checkbox is on", spinner.isEnabled)
            assertFalse(link.isEnabled)
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.colorChangesByKind)
            assertEquals(30, settings.wordHighlightContrast)
        } finally {
            KindColors.opener = savedOpener
            configurable.disposeUIResources()
        }
    }

    fun `test outline 24 R1 the checkbox is on its page`() {
        // outline/24-labels-in-the-code R1; settings/01-settings-page R41
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show change labels in the code")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.labelsInCode)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 20 R1 the legend checkbox is on by default and stored`() {
        // outline/20-label-legend R1, R10; settings/01-settings-page R34
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = findBox(panel, "Show label legend and first-run hint")
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.labelLegend)
            assertFalse("the page does not change the notice", settings.labelLegendHintShown)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test outline 19 R1 the grouped markers checkbox follows moved code`() {
        // outline/19-relationship-gutter-marker R1, R11; settings/01-settings-page R33
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val moved = findBox(panel, "Mark moved code in the editors")
            val box = findBox(panel, "Group relationship markers in the editor gutter")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue(box.isEnabled)
            assertFalse(configurable.isModified)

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

    fun `test settings 04 R1 R2 the child pages are registered under SMART Diff in order`() {
        // settings/04-settings-pages R1, R2
        val children = Configurable.APPLICATION_CONFIGURABLE.extensionList
            .filter { it.parentId == SmartDiffSettingsPage.PARENT_ID }
            .sortedByDescending { it.groupWeight }
        assertEquals(SmartDiffConfigurable.CHILD_PAGES.map { it.first }, children.map { it.displayName })
        assertEquals(SmartDiffConfigurable.CHILD_PAGES.map { it.second }, children.map { it.id })
        assertEquals(
            listOf(
                OutlineSettingsPage::class, CodeSettingsPage::class, ReviewSettingsPage::class, ChangesTreeSettingsPage::class,
                MergeSettingsPage::class, AnalysisSettingsPage::class,
            ).map { it.java.name },
            children.map { it.instanceClass },
        )
    }

    fun `test settings 04 R2 R3 each page holds its settings`() {
        // settings/04-settings-pages R2, R3
        val rules = EquivalenceRule.entries.map { it.displayName }
        val expected = listOf(
            listOf("Show structural outline automatically", "Show label legend and first-run hint"),
            listOf(
                "Minimize the outline in narrow diff windows", "Compact outline header", "Quieter outline rows", "List behaviour changes first", "Show old and new signature",
                "Show changes inside minor declarations", "Find in the outline", "Mark comment-only changes", "Mark rewrite-only changes",
            ) + rules + ChangeType.entries.map { it.text } + RelationshipKind.entries.map(::relationshipKindText),
            listOf(
                "Show change labels in the code", "Fold minor declarations in the code", "Color changes by kind", "Fade reviewed code in the editors", "Mark moved code in the editors",
                "Group relationship markers in the editor gutter", "Follow moved code in the editors", "Label the sides Before and After", "Highlight changed tokens in the SMART Diff viewer", "Show apply arrows only where you point",
            ),
            listOf(
                "Review navigation in the outline", "Mention hidden unreviewed changes when all shown ones are reviewed",
                "Show what is left at the end of a review", "Continue review navigation in the next file", "Count the outline's changes in the toolbar", "Single-key review shortcuts in the outline", "Show key hints at the bottom of the outline",
                "Show review buttons on changes", "Show review comments in the outline",
                "Show review thread details in the outline",
            ),
            listOf(
                "Show structural summary in the Changes tree", "Show declarations in the Changes tree", "Show declarations in the Git log and pull requests",
                "Follow the caret in the Changes tree",
                "Mark generated files", "Summarize generated files in the Changes tree", "Mark refactoring-only commits in the Git log",
            ),
            listOf(MergeSettingsPage.GROUP_BY_SIDE, MergeSettingsPage.HIDE_BOTH_SIDES),
            listOf(
                "Use the IDE's structure view for other languages", "Show moved lines in files without an engine",
                "Compare languages the IDE cannot parse with Tree-sitter", "Detect code moved inside declarations",
                "Link code moved or extracted to another file",
            ),
        )
        val pages = AllSettingsPages()
        try {
            val texts = pages.pages.map { page ->
                UIUtil.findComponentsOfType(page.createComponent()!!, JBCheckBox::class.java).map { it.text }
            }
            assertEquals(expected, texts)
            val parent = UIUtil.findComponentsOfType(pages.pages.first().createComponent()!!, ActionLink::class.java).map { it.text }
            assertEquals("the overview links each child page", SmartDiffConfigurable.CHILD_PAGES.map { it.first }, parent)
        } finally {
            pages.disposeUIResources()
        }
    }

    fun `test settings 04 R5 R6 R7 each language's rules are behind one row`() {
        // settings/04-settings-pages R5 to R7
        settings.loadState(SmartDiffSettings.SettingsState().apply { markRewriteOnly = true })
        val java = EquivalenceRule.entries.filter { it.language == "Java" }
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()
            configurable.reset()
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
            val javaBoxes = boxes.filter { box -> java.any { it.displayName == box.text } }.take(java.size)
            assertTrue("the rules start hidden", javaBoxes.none { it.isVisible })
            fun counts() = UIUtil.findComponentsOfType(panel, javax.swing.JLabel::class.java).map { it.text }
            assertTrue(counts().toString(), OutlineSettingsPage.rulesCount(java.size, java.size) in counts())
            val show = UIUtil.findComponentsOfType(panel, ActionLink::class.java).first { it.text == OutlineSettingsPage.SHOW_RULES }
            show.doClick()
            assertTrue("the link shows the language's rules", javaBoxes.all { it.isVisible })
            assertEquals(OutlineSettingsPage.HIDE_RULES, show.text)

            val all = UIUtil.findComponentsOfType(panel, ThreeStateCheckBox::class.java).first { it.text == OutlineSettingsPage.allRulesText("Java") }
            assertEquals(ThreeStateCheckBox.State.SELECTED, all.state)
            javaBoxes.first().isSelected = false
            assertEquals("one rule off leaves the language mixed", ThreeStateCheckBox.State.DONT_CARE, all.state)
            assertTrue(counts().toString(), OutlineSettingsPage.rulesCount(java.size - 1, java.size) in counts())
            all.state = ThreeStateCheckBox.State.NOT_SELECTED
            all.doClick()
            assertTrue("a click on the language box turns all its rules on", javaBoxes.all { it.isSelected })
            all.doClick()
            assertTrue("and off", javaBoxes.none { it.isSelected })
            configurable.apply()
        } finally {
            configurable.disposeUIResources()
        }
        assertEquals(java.map { it.name }.toSet(), settings.disabledEquivalenceRules)
    }

    fun `test settings 04 R8 R9 R10 the merge options are on the Merge page`() {
        // settings/04-settings-pages R8 to R10; merge/02 R1, R15
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()
            configurable.reset()
            val grouped = findBox(panel, MergeSettingsPage.GROUP_BY_SIDE)
            val hide = findBox(panel, MergeSettingsPage.HIDE_BOTH_SIDES)
            assertTrue("grouped by side by default", grouped.isSelected)
            assertFalse(hide.isSelected)
            assertFalse("hiding both sides applies only to the container tree", hide.isEnabled)

            grouped.isSelected = false
            assertTrue(hide.isEnabled)
            hide.isSelected = true
            configurable.apply()
            assertFalse(settings.mergeGroupedBySide)
            assertTrue(settings.mergeHideBothSides)

            settings.mergeGroupedBySide = true
            configurable.reset()
            assertTrue("the page reads what the merge window stored", grouped.isSelected)
        } finally {
            configurable.disposeUIResources()
        }
    }

    private fun findBox(panel: JComponent, text: String): JBCheckBox =
        UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).first { it.text == text }
}
