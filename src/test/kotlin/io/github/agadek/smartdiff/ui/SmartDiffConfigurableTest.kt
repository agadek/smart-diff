package io.github.agadek.smartdiff.ui

import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableGroup
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.options.ex.Settings
import com.intellij.openapi.project.ProjectManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBRadioButton
import com.intellij.util.ui.ThreeStateCheckBox
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JSpinner
import org.jetbrains.concurrency.Promise
import org.jetbrains.concurrency.resolvedPromise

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
            assertEquals(boxes.indexOf("Minimize the outline in narrow diff windows") + 1, boxes.indexOf("Quieter outline rows"))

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
            assertEquals(boxes.indexOf("Fold minor declarations in the editors") + 1, boxes.indexOf("Fade reviewed code in the editors"))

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
            assertEquals("the settings are in task order", boxes.indexOf("Minimize the outline in narrow diff windows") + 1, boxes.indexOf("Quieter outline rows"))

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

    fun `test outline 21 R1 the checkbox is under review navigation and is stored`() {
        // outline/21-review-across-files R1; settings/01-settings-page R37
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val navigation = findBox(panel, "Review navigation in the outline")
            val box = findBox(panel, "Continue review navigation in the next file")
            assertTrue("the checkbox starts on", box.isSelected)
            assertTrue(box.isEnabled)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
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

    fun `test outline 65 R1 the position buttons follow the first checkbox and store the setting`() {
        // outline/65-outline-position R1; settings/01-settings-page R64; settings/04-settings-pages R3
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val radios = UIUtil.findComponentsOfType(panel, JBRadioButton::class.java)
            val texts = radios.map { it.text }
            val choices = listOf("Right of the code", "Left of the code", "Below the code")
            val first = texts.indexOf(choices.first())
            assertTrue(
                "the position buttons come before the formatting-only ones: $texts",
                first >= 0 && first < texts.indexOf("Collapsed in a group"),
            )
            assertEquals(choices, texts.subList(first, first + 3))
            assertTrue("the right is chosen by default", radios[first].isSelected)
            assertFalse(configurable.isModified)

            radios[first + 2].doClick()
            assertTrue("isModified follows the buttons", configurable.isModified)
            configurable.apply()
            assertEquals("applying stores the setting", OutlinePosition.BELOW, settings.outlinePosition)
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
            val box = findBox(panel, "List behavior changes first")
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

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying stores the setting", settings.reviewCommentMarks)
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
                "after the end-of-review checkbox",
                boxes.indexOf("Show what is left at the end of a review") + 1,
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
                "after the next file checkbox, in Advanced",
                boxes.indexOf("Continue review navigation in the next file") + 1,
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
            val box = findBox(panel, "Fold minor declarations in the editors")
            assertFalse("the checkbox starts off", box.isSelected)
            assertFalse(configurable.isModified)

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
            assertEquals("last in the viewer group", boxes.indexOf("Show apply arrows only where you point") + 1, boxes.indexOf("Count the outline's changes in the toolbar"))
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

    fun `test outline 44 R1 the apply arrows checkbox follows the changed token checkbox and stores the setting`() {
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

    fun `test settings 06 R8 the rating link opens the reviews page and ends the notification`() {
        // settings/06-rate-smart-diff R8
        val configurable = SmartDiffConfigurable()
        val savedBrowse = RatingPrompt.browse
        val savedState = RatingPromptState.getInstance().state
        val browsed = mutableListOf<String>()
        RatingPrompt.browse = { browsed += it }
        try {
            RatingPromptState.getInstance().loadState(RatingPromptState.Stored())
            val panel = configurable.createComponent()!!
            val links = UIUtil.findComponentsOfType(panel, ActionLink::class.java).map { it.text }
            assertEquals("after the reset link", links.indexOf(SmartDiffConfigurable.RESET_TIPS) + 1, links.indexOf(RatingPrompt.SETTINGS_LINK))
            UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == RatingPrompt.SETTINGS_LINK }.doClick()
            assertEquals(listOf(RatingPrompt.REVIEWS_URL), browsed)
            assertTrue(RatingPromptState.getInstance().done)
        } finally {
            RatingPrompt.browse = savedBrowse
            RatingPromptState.getInstance().loadState(savedState)
            configurable.disposeUIResources()
        }
    }

    fun `test settings 07 R1 R3 the Markdown Review line shows only while it is installed and enabled`() {
        // settings/07-name-markdown-review R1, R3
        val savedEnabled = MarkdownReviewNotice.enabled
        try {
            for (shown in listOf(true, false)) {
                MarkdownReviewNotice.enabled = { shown }
                val configurable = SmartDiffConfigurable()
                try {
                    val panel = configurable.createComponent()!!
                    val labels = UIUtil.findComponentsOfType(panel, JLabel::class.java).map { it.text }
                    val line = labels.indexOf(SmartDiffConfigurable.MARKDOWN_REVIEW_LINE)
                    assertEquals("enabled $shown", shown, line >= 0)
                    val links = UIUtil.findComponentsOfType(panel, ActionLink::class.java).map { it.text }
                    assertEquals(shown, SmartDiffConfigurable.MARKDOWN_REVIEW_LINK in links)
                    if (shown) assertTrue("before the presets", line < labels.indexOf(SmartDiffConfigurable.START_FROM))
                } finally {
                    configurable.disposeUIResources()
                }
            }
        } finally {
            MarkdownReviewNotice.enabled = savedEnabled
        }
    }

    fun `test settings 07 R2 the link selects Markdown Review's page in the open Settings dialog`() {
        // settings/07-name-markdown-review R2
        val page = object : SearchableConfigurable {
            override fun getId() = MarkdownReviewNotice.SETTINGS_ID
            override fun getDisplayName() = "Markdown Review"
            override fun createComponent(): JComponent? = null
            override fun isModified() = false
            override fun apply() {}
        }
        val dialog = RecordingSettings(page)
        (DataManager.getInstance() as HeadlessDataManager).setTestDataProvider(
            { id -> dialog.takeIf { Settings.KEY.`is`(id) } }, testRootDisposable,
        )
        val savedEnabled = MarkdownReviewNotice.enabled
        MarkdownReviewNotice.enabled = { true }
        val configurable = SmartDiffConfigurable()
        try {
            val panel = configurable.createComponent()!!
            UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == SmartDiffConfigurable.MARKDOWN_REVIEW_LINK }.doClick()
            assertEquals(listOf<Configurable>(page), dialog.selected)
        } finally {
            MarkdownReviewNotice.enabled = savedEnabled
            configurable.disposeUIResources()
        }
    }

    /** A Settings dialog that holds one page and records which page is selected. */
    private class RecordingSettings(page: Configurable) : Settings(listOf(object : ConfigurableGroup {
        override fun getDisplayName() = "Tools"
        override fun getConfigurables(): Array<Configurable> = arrayOf(page)
    })) {
        val selected = mutableListOf<Configurable>()
        override fun selectImpl(configurable: Configurable?): Promise<in Any> {
            configurable?.let(selected::add)
            return resolvedPromise()
        }
        override fun getConfigurableWithInitializedUiComponentImpl(configurable: Configurable, initializeUiComponentIfNotYet: Boolean) = configurable
        override fun checkModifiedImpl(configurable: Configurable) {}
        override fun setSearchText(option: String?) {}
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
            val box = findBox(panel, SmartDiffConfigurable.COLOR_BY_KIND)
            assertTrue("the checkbox starts on", box.isSelected)
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java).map { it.text }
            assertEquals("first in the viewer group", boxes.indexOf("Show label legend and first-run hint") + 1, boxes.indexOf(SmartDiffConfigurable.COLOR_BY_KIND))

            val spinner = UIUtil.findComponentsOfType(panel, JSpinner::class.java).single()
            assertEquals(10, spinner.value)
            assertTrue(spinner.isEnabled)
            val link = UIUtil.findComponentsOfType(panel, ActionLink::class.java).single { it.text == SmartDiffConfigurable.CHANGE_COLORS }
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
            val box = findBox(panel, "Show change labels in the editors")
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
            listOf(
                "Show structural outline automatically", "Show change labels in the editors", "Show review buttons on changes",
                "Show structural summary in the Changes tree", "Show label legend and first-run hint",
                "Color changes by kind", "Label the sides Before and After", "Highlight changed tokens in the SMART Diff viewer",
                "Show apply arrows only where you point", "Count the outline's changes in the toolbar",
            ),
            listOf("List behavior changes first", "Mark comment-only changes", "Mark rewrite-only changes") + rules +
                ChangeType.entries.map { it.text } + RelationshipKind.entries.map(::relationshipKindText) + listOf(
                    "Minimize the outline in narrow diff windows", "Quieter outline rows", "Show old and new signature",
                    "Show changes inside minor declarations", "Find in the outline",
                ),
            listOf(
                "Fold minor declarations in the editors", "Fade reviewed code in the editors", "Mark moved code in the editors",
                "Group relationship markers in the editor gutter", "Follow moved code in the editors",
            ),
            listOf(
                "Review navigation in the outline", "Show what is left at the end of a review", "Single-key review shortcuts in the outline",
                "Show review comments in the outline", "Continue review navigation in the next file", "Show key hints at the bottom of the outline",
            ),
            listOf(
                "Show declarations in the Changes tree", "Show declarations in the Git log and pull requests",
                "Follow the caret in the Changes tree",
                "Mark generated files", "Summarize generated files in the Changes tree", "Mark refactoring-only commits in the Git log",
                "Mark fully reviewed files as viewed in pull requests",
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
            val titles = SmartDiffConfigurable.CHILD_PAGES.map { it.first }
            assertEquals("the overview links each child page", titles, parent.filter { it in titles })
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
