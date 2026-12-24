package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.registry.Registry
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.ConfidencePolicy
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.registry.EngineRegistry

/** Settings | Tools | SMART Diff (technical specification §11). */
class SmartDiffSettingsTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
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

    // outline/38-minimised-outline-in-narrow-windows R1; settings/01-settings-page R52
    fun `test outline 38 R1 a narrow diff minimises the outline by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.minimiseOutlineWhenNarrow)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.minimiseOutlineWhenNarrow = false

        assertFalse(settings.state.minimiseOutlineWhenNarrow)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.minimiseOutlineWhenNarrow)
        settings.loadState(SmartDiffSettings.SettingsState().apply { minimiseOutlineWhenNarrow = false })
        assertFalse("a stored false value is read back", settings.minimiseOutlineWhenNarrow)
    }

    // outline/37-reviewed-code-fades R1, R8; settings/01-settings-page R51
    fun `test outline 37 R1 reviewed code fades by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.fadeReviewedCode)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.fadeReviewedCode = false

        assertFalse(settings.state.fadeReviewedCode)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.fadeReviewedCode)
        settings.loadState(SmartDiffSettings.SettingsState().apply { fadeReviewedCode = false })
        assertFalse("a stored false value is read back", settings.fadeReviewedCode)
    }

    fun `test defaults`() {
        settings.loadState(SmartDiffSettings.SettingsState())

        assertTrue("the outline opens by default", settings.showOutline)
        assertFalse("the outline opens full by default", settings.outlineMinimised)
        assertTrue("the Changes tree shows summaries by default", settings.showChangesSummary)
        // changes-tree/04-hide-and-filter R23, changes-tree/07-review-tree-summaries R12, settings/01-settings-page R10, R62
        assertFalse("the Changes tree starts without declarations", settings.showChangesDeclarations)
        assertTrue("the review trees show declarations by default", settings.showReviewTreeDeclarations)
        // changes-tree/05-changes-tree-caret-follow R4, settings/01-settings-page R13
        assertFalse("the Changes tree does not follow the caret by default", settings.followChangesTreeCaret)
        // outline/11-comment-only-changes R1
        assertFalse("comment-only changes are not marked by default", settings.markCommentOnly)
        // outline/12-reviewed-marks R12
        assertFalse("reviewed changes are shown by default", settings.hideReviewed)
        assertFalse("formatting-only changes are grouped by default", settings.formattingOnlyInline)
        // outline/11-comment-only-changes R1
        assertFalse("comment-only changes are not marked by default", settings.markCommentOnly)
        assertEquals(Limits.DEFAULT, settings.limits)
        assertEquals("nothing is hidden by default", emptySet<ChangeType>(), settings.hiddenChangeTypes)
        assertEquals("the container tree is the default outline view", OutlineView.CONTAINER_TREE, settings.outlineView)
        assertEquals("no relationship kind is hidden by default", emptySet<RelationshipKind>(), settings.hiddenRelationshipKinds)
    }

    // outline/12-reviewed-marks R12
    fun `test outline 12 R12 Hide Reviewed is off by default, persisted and a display setting`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertFalse("reviewed changes are shown by default", settings.hideReviewed)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.hideReviewed = true

        assertTrue(settings.state.hideReviewed)
        assertTrue(settings.hideReviewed)
        assertEquals("hiding does not compare files again", analysis, settings.analysisRevision)
        // changes-tree/09-review-progress R15, R16: the trees hide reviewed rows too, so they rebuild without comparing.
        assertEquals("hiding rebuilds the Changes tree", tree + 1, settings.treeRevision)

        settings.loadState(SmartDiffSettings.SettingsState().apply { hideReviewed = true })
        assertTrue("a stored true value is read back", settings.hideReviewed)
    }

    // settings/01 R27, R28; changes-tree/08 R14, R17
    fun `test settings 01 R27 R28 generated files are marked and not summarized by default, and both change the trees`() {
        // settings/01-settings-page R27, R28; changes-tree/08-generated-files R14, R17
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("generated files are marked by default", settings.markGeneratedFiles)
        assertFalse("generated files are not summarized by default", settings.summarizeGeneratedFiles)

        val analysis = settings.analysisRevision
        val tree = settings.treeRevision
        settings.summarizeGeneratedFiles = true
        assertTrue(settings.state.summarizeGeneratedFiles)
        assertEquals("summarizing computes the summaries again", analysis + 1, settings.analysisRevision)
        assertEquals("summarizing rebuilds the trees", tree + 1, settings.treeRevision)
        settings.markGeneratedFiles = false
        assertFalse(settings.state.markGeneratedFiles)
        assertEquals(analysis + 2, settings.analysisRevision)
        assertEquals("turning marking off rebuilds the trees", tree + 2, settings.treeRevision)

        settings.loadState(SmartDiffSettings.SettingsState().apply { markGeneratedFiles = false; summarizeGeneratedFiles = true })
        assertFalse("a stored value is read back", settings.markGeneratedFiles)
        assertTrue(settings.summarizeGeneratedFiles)
    }

    // outline/11-comment-only-changes R1, R2, R12
    fun `test comment-only marking is persisted and is a display setting`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.markCommentOnly = true

        assertTrue(settings.state.markCommentOnly)
        assertTrue(settings.markCommentOnly)
        assertEquals("marking does not compare files again", analysis, settings.analysisRevision)
        assertEquals("marking does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.loadState(SmartDiffSettings.SettingsState().apply { markCommentOnly = true })
        assertTrue("a stored true value is read back", settings.markCommentOnly)
    }

    // outline/11-comment-only-changes R2; settings/01-settings-page R19
    fun `test the settings page round-trips comment-only marking`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.markCommentOnly = true
        val configurable = AllSettingsPages()
        try {
            assertNotNull(configurable.createComponent())
            configurable.reset()
            assertFalse(configurable.isModified)
            configurable.apply()
        } finally {
            configurable.disposeUIResources()
        }
        assertTrue("applying the page keeps the option", settings.markCommentOnly)
    }

    // outline/15-compact-outline-header R1, R11; settings/01-settings-page R29
    fun `test outline 15 R1 the compact header is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("the compact header is on by default", settings.compactOutlineHeader)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.compactOutlineHeader = false

        assertFalse(settings.state.compactOutlineHeader)
        assertFalse(settings.compactOutlineHeader)
        assertEquals("the header does not compare files again", analysis, settings.analysisRevision)
        assertEquals("the header does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.compactOutlineHeader)

        settings.loadState(SmartDiffSettings.SettingsState().apply { compactOutlineHeader = false })
        assertFalse("a stored false value is read back", settings.compactOutlineHeader)
    }

    // outline/17-quieter-outline-rows R1, R13; settings/01-settings-page R31
    fun `test outline 17 R1 quieter rows are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("quieter rows are on by default", settings.quieterOutlineRows)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.quieterOutlineRows = false

        assertFalse(settings.state.quieterOutlineRows)
        assertFalse(settings.quieterOutlineRows)
        assertEquals("the rows do not compare files again", analysis, settings.analysisRevision)
        assertEquals("the rows do not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.quieterOutlineRows)

        settings.loadState(SmartDiffSettings.SettingsState().apply { quieterOutlineRows = false })
        assertFalse("a stored false value is read back", settings.quieterOutlineRows)
    }

    // outline/16-review-navigation R1, R15; settings/01-settings-page R30
    fun `test outline 16 R1 review navigation is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("review navigation is on by default", settings.reviewNavigation)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.reviewNavigation = false

        assertFalse(settings.state.reviewNavigation)
        assertFalse(settings.reviewNavigation)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.reviewNavigation)

        settings.loadState(SmartDiffSettings.SettingsState().apply { reviewNavigation = false })
        assertFalse("a stored false value is read back", settings.reviewNavigation)
    }

    // outline/18-find-in-outline R1, R15; settings/01-settings-page R32
    fun `test outline 18 R1 find is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("find is on by default", settings.findInOutline)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.findInOutline = false

        assertFalse(settings.state.findInOutline)
        assertFalse(settings.findInOutline)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.findInOutline)

        settings.loadState(SmartDiffSettings.SettingsState().apply { findInOutline = false })
        assertFalse("a stored false value is read back", settings.findInOutline)
    }

    // outline/16-review-navigation R21; settings/01-settings-page R36
    fun `test outline 16 R21 hidden unreviewed changes are mentioned by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.mentionHiddenUnreviewed)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.mentionHiddenUnreviewed = false

        assertFalse(settings.state.mentionHiddenUnreviewed)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.mentionHiddenUnreviewed)
        settings.loadState(SmartDiffSettings.SettingsState().apply { mentionHiddenUnreviewed = false })
        assertFalse("a stored false value is read back", settings.mentionHiddenUnreviewed)
    }

    // outline/21-review-across-files R1, R15; settings/01-settings-page R37
    fun `test outline 21 R1 review across files is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.reviewAcrossFiles)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.reviewAcrossFiles = false

        assertFalse(settings.state.reviewAcrossFiles)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.reviewAcrossFiles)
        settings.loadState(SmartDiffSettings.SettingsState().apply { reviewAcrossFiles = false })
        assertFalse("a stored false value is read back", settings.reviewAcrossFiles)
    }

    // outline/40-end-of-review R1; settings/01-settings-page R53
    fun `test outline 40 R1 the end-of-review panel is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.endOfReviewPanel)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.endOfReviewPanel = false

        assertFalse(settings.state.endOfReviewPanel)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.endOfReviewPanel)
        settings.loadState(SmartDiffSettings.SettingsState().apply { endOfReviewPanel = false })
        assertFalse("a stored false value is read back", settings.endOfReviewPanel)
    }

    // relationships/09-moves-across-files R1, R24, R25; settings/01-settings-page R38
    fun `test relationships 09 R1 cross-file moves are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.linkCrossFileMoves)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.linkCrossFileMoves = false

        assertFalse(settings.state.linkCrossFileMoves)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertTrue("it rebuilds the trees", settings.treeRevision > tree)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.linkCrossFileMoves)
        settings.loadState(SmartDiffSettings.SettingsState().apply { linkCrossFileMoves = false })
        assertFalse("a stored false value is read back", settings.linkCrossFileMoves)
    }

    // outline/24-labels-in-the-code R1, R14; settings/01-settings-page R41
    fun `test outline 24 R1 labels in the code are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.labelsInCode)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.labelsInCode = false

        assertFalse(settings.state.labelsInCode)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.labelsInCode)
        settings.loadState(SmartDiffSettings.SettingsState().apply { labelsInCode = false })
        assertFalse("a stored false value is read back", settings.labelsInCode)
    }

    // outline/41-colors-by-kind-of-change R1, R2, R23; settings/01-settings-page R54, R55
    fun `test outline 41 R1 R2 colors by kind are on by default and the contrast is 10`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.colorChangesByKind)
        assertEquals(10, settings.wordHighlightContrast)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.colorChangesByKind = false
        settings.wordHighlightContrast = 25

        assertFalse("the stored value of outline/36's setting", settings.state.quietChangesInCode)
        assertEquals(25, settings.state.wordHighlightContrast)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.colorChangesByKind)
        assertEquals(25, settings.wordHighlightContrast)
        // R1: a user who turned "Show quiet changes in grey" off finds this off.
        settings.loadState(SmartDiffSettings.SettingsState().apply { quietChangesInCode = false })
        assertFalse("a stored false value is read back", settings.colorChangesByKind)
        // R2: a stored value out of range is read as its nearest bound.
        settings.loadState(SmartDiffSettings.SettingsState().apply { wordHighlightContrast = 99 })
        assertEquals(40, settings.wordHighlightContrast)
        settings.loadState(SmartDiffSettings.SettingsState().apply { wordHighlightContrast = -5 })
        assertEquals(0, settings.wordHighlightContrast)
        settings.wordHighlightContrast = 41
        assertEquals(40, settings.state.wordHighlightContrast)
    }

    // outline/46-toolbar-count R1; settings/01-settings-page R60
    fun `test outline 46 R1 counting the outline's changes in the toolbar is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.outlineCountInToolbar)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.outlineCountInToolbar = false

        assertFalse(settings.state.outlineCountInToolbar)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.outlineCountInToolbar)
        settings.loadState(SmartDiffSettings.SettingsState().apply { outlineCountInToolbar = false })
        assertFalse("a stored false value is read back", settings.outlineCountInToolbar)
    }

    // outline/47-side-titles R1; settings/01-settings-page R61
    fun `test outline 47 R1 labelling the sides Before and After is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.sideTitleTags)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.sideTitleTags = false

        assertFalse(settings.state.sideTitleTags)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.sideTitleTags)
        settings.loadState(SmartDiffSettings.SettingsState().apply { sideTitleTags = false })
        assertFalse("a stored false value is read back", settings.sideTitleTags)
    }

    // outline/44-calmer-divider R1; settings/01-settings-page R58
    fun `test outline 44 R1 apply arrows only where you point is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.arrowsWherePointing)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.arrowsWherePointing = false

        assertFalse(settings.state.arrowsWherePointing)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.arrowsWherePointing)
        settings.loadState(SmartDiffSettings.SettingsState().apply { arrowsWherePointing = false })
        assertFalse("a stored false value is read back", settings.arrowsWherePointing)
    }

    // outline/42-follow-moved-code R1; settings/01-settings-page R57
    fun `test outline 42 R1 following moved code is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.followMovedCode)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.followMovedCode = false

        assertFalse(settings.state.followMovedCode)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)
        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.followMovedCode)
        settings.loadState(SmartDiffSettings.SettingsState().apply { followMovedCode = false })
        assertFalse("a stored false value is read back", settings.followMovedCode)
    }

    // changes-tree/12-refactoring-only-commits R18; settings/01-settings-page R45
    fun `test changes-tree 12 R18 marking refactoring-only commits is on by default and rebuilds the trees`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.markRefactoringOnlyCommits)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.markRefactoringOnlyCommits = false

        assertFalse(settings.state.markRefactoringOnlyCommits)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertTrue("it rebuilds the trees", settings.treeRevision > tree)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.markRefactoringOnlyCommits)
        settings.loadState(SmartDiffSettings.SettingsState().apply { markRefactoringOnlyCommits = false })
        assertFalse("a stored false value is read back", settings.markRefactoringOnlyCommits)
    }

    // outline/28-comment-marks R1, R18; settings/01-settings-page R44
    fun `test outline 28 R1 review comment marks are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.reviewCommentMarks)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.reviewCommentMarks = false

        assertFalse(settings.state.reviewCommentMarks)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.reviewCommentMarks)
        settings.loadState(SmartDiffSettings.SettingsState().apply { reviewCommentMarks = false })
        assertFalse("a stored false value is read back", settings.reviewCommentMarks)
    }

    // outline/29-review-thread-details R1, R23; settings/01-settings-page R46
    fun `test outline 29 R1 review thread details are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.reviewThreadDetails)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.reviewThreadDetails = false

        assertFalse(settings.state.reviewThreadDetails)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.reviewThreadDetails)
        settings.loadState(SmartDiffSettings.SettingsState().apply { reviewThreadDetails = false })
        assertFalse("a stored false value is read back", settings.reviewThreadDetails)
    }

    // outline/26-review-buttons R1, R15, R24; settings/01-settings-page R43
    fun `test outline 26 R1 R24 review buttons are on and Show Only Review Later is off by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.showReviewButtons)
        assertFalse(settings.onlyReviewLater)
        val analysis = settings.analysisRevision

        settings.showReviewButtons = false
        settings.onlyReviewLater = true

        assertFalse(settings.state.showReviewButtons)
        assertTrue(settings.state.onlyReviewLater)
        assertEquals("neither compares files again", analysis, settings.analysisRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.showReviewButtons)
        assertTrue("changing another setting keeps it", settings.onlyReviewLater)
        settings.loadState(SmartDiffSettings.SettingsState().apply { showReviewButtons = false; onlyReviewLater = true })
        assertFalse("a stored false value is read back", settings.showReviewButtons)
        assertTrue("a stored true value is read back", settings.onlyReviewLater)
    }

    // outline/52-clear-outline-filters R3, R5, R6
    fun `test outline 52 R5 R6 at most one Show choice is on and Clear Filter resets every stored filter`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertEquals(ShowOnly.ALL, settings.showOnly)
        settings.onlyReviewLater = true
        assertEquals(ShowOnly.REVIEW_LATER, settings.showOnly)
        settings.onlyChangedSinceReview = true
        assertEquals(ShowOnly.CHANGED_SINCE_REVIEW, settings.showOnly)
        assertFalse("choosing one turns the other off", settings.onlyReviewLater)
        settings.showOnly = ShowOnly.REVIEW_LATER
        assertTrue(settings.onlyReviewLater)
        assertFalse(settings.onlyChangedSinceReview)

        settings.loadState(SmartDiffSettings.SettingsState().apply { onlyReviewLater = true; onlyChangedSinceReview = true })
        assertEquals("both from an earlier version show every change", ShowOnly.ALL, settings.showOnly)

        settings.hiddenChangeTypes = setOf(ChangeType.ADDED)
        settings.hiddenRelationshipKinds = setOf(RelationshipKind.RENAME)
        settings.hideReviewed = true
        settings.showOnly = ShowOnly.CHANGED_SINCE_REVIEW
        settings.clearFilter()
        assertEquals(emptySet<ChangeType>(), settings.hiddenChangeTypes)
        assertEquals(emptySet<RelationshipKind>(), settings.hiddenRelationshipKinds)
        assertFalse(settings.hideReviewed)
        assertEquals(ShowOnly.ALL, settings.showOnly)
    }

    // outline/25-fold-quiet-declarations R1, R4; settings/01-settings-page R42
    fun `test outline 25 R1 folding quiet declarations is off by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertFalse(settings.foldQuietDeclarations)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.foldQuietDeclarations = true

        assertTrue(settings.state.foldQuietDeclarations)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertTrue("changing another setting keeps it", settings.foldQuietDeclarations)
        settings.loadState(SmartDiffSettings.SettingsState().apply { foldQuietDeclarations = true })
        assertTrue("a stored true value is read back", settings.foldQuietDeclarations)
    }

    // outline/23-riskiest-changes-first R1, R12; settings/01-settings-page R40
    fun `test outline 23 R1 behaviour changes first is off by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertFalse(settings.riskiestChangesFirst)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.riskiestChangesFirst = true

        assertTrue(settings.state.riskiestChangesFirst)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertTrue("changing another setting keeps it", settings.riskiestChangesFirst)
        settings.loadState(SmartDiffSettings.SettingsState().apply { riskiestChangesFirst = true })
        assertTrue("a stored true value is read back", settings.riskiestChangesFirst)
    }

    // outline/22-old-and-new-signature R1, R8, R9; settings/01-settings-page R39
    fun `test outline 22 R1 old and new signature is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.showOldSignature)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.showOldSignature = false

        assertFalse(settings.state.showOldSignature)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertTrue("it redraws the trees", settings.treeRevision > tree)
        settings.loadState(SmartDiffSettings.SettingsState().apply { showOldSignature = false })
        assertFalse("a stored false value is read back", settings.showOldSignature)
    }

    // outline/35-key-hints-toggle R1, R7; settings/01-settings-page R49
    fun `test outline 35 R1 key hints are shown by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.showKeyHints)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.showKeyHints = false

        assertFalse(settings.state.showKeyHints)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the trees", tree, settings.treeRevision)
        settings.loadState(SmartDiffSettings.SettingsState().apply { showKeyHints = false })
        assertFalse("a stored false value is read back", settings.showKeyHints)
    }

    // outline/31-outline-review-keys R1, R10; settings/01-settings-page R48
    fun `test outline 31 R1 single-key review shortcuts are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.singleKeyReview)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.singleKeyReview = false

        assertFalse(settings.state.singleKeyReview)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the trees", tree, settings.treeRevision)
        settings.loadState(SmartDiffSettings.SettingsState().apply { singleKeyReview = false })
        assertFalse("a stored false value is read back", settings.singleKeyReview)
    }

    // outline/30-changes-inside-quiet-declarations R1, R7; settings/01-settings-page R47
    fun `test outline 30 R1 changes inside quiet declarations is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.showChangesInside)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.showChangesInside = false

        assertFalse(settings.state.showChangesInside)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertTrue("it redraws the trees", settings.treeRevision > tree)
        settings.loadState(SmartDiffSettings.SettingsState().apply { showChangesInside = false })
        assertFalse("a stored false value is read back", settings.showChangesInside)
    }

    // outline/38-minimised-outline-in-narrow-windows R9; outline/48-smart-diff-viewer-notice R4, R5
    fun `test outline 38 R9 and outline 48 R4 the outline use and the viewer notice places are kept`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertFalse("the outline has not been used", settings.outlineUsed)
        assertEquals("no place is done", emptySet<String>(), settings.smartDiffViewerNoticeDone)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.outlineUsed = true
        settings.smartDiffViewerNoticeDone = linkedSetOf("ChangesView", "Default")

        assertTrue(settings.state.outlineUsed)
        assertEquals("ChangesView,Default", settings.state.smartDiffViewerNoticeDone)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertTrue("changing another setting keeps them", settings.outlineUsed)
        assertEquals(setOf("ChangesView", "Default"), settings.smartDiffViewerNoticeDone)

        settings.loadState(SmartDiffSettings.SettingsState().apply { outlineUsed = true; smartDiffViewerNoticeDone = "VcsLogView" })
        assertTrue("a stored value is read back", settings.outlineUsed)
        assertEquals(setOf("VcsLogView"), settings.smartDiffViewerNoticeDone)
    }

    // outline/20-label-legend R1, R10, R12; settings/01-settings-page R34
    fun `test outline 20 R1 the legend is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("the legend is on by default", settings.labelLegend)
        assertFalse("the notice has not shown", settings.labelLegendHintShown)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.labelLegend = false
        settings.labelLegendHintShown = true

        assertFalse(settings.state.labelLegend)
        assertTrue(settings.state.labelLegendHintShown)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.labelLegend)
        assertTrue("and that the notice has shown", settings.labelLegendHintShown)

        settings.loadState(SmartDiffSettings.SettingsState().apply { labelLegend = false; labelLegendHintShown = true })
        assertFalse("a stored value is read back", settings.labelLegend)
        assertTrue(settings.labelLegendHintShown)
    }

    // outline/19-relationship-gutter-marker R1, R14; settings/01-settings-page R33
    fun `test outline 19 R1 grouped markers are on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("grouped markers are on by default", settings.groupRelationshipMarkers)
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.groupRelationshipMarkers = false

        assertFalse(settings.state.groupRelationshipMarkers)
        assertEquals("it does not compare files again", analysis, settings.analysisRevision)
        assertEquals("it does not rebuild the Changes tree", tree, settings.treeRevision)

        settings.showOutline = !settings.showOutline
        assertFalse("changing another setting keeps it", settings.groupRelationshipMarkers)
        settings.loadState(SmartDiffSettings.SettingsState().apply { groupRelationshipMarkers = false })
        assertFalse("a stored false value is read back", settings.groupRelationshipMarkers)
    }

    // outline/13 R1, R13; settings/01 R20
    fun `test outline 13 R13 the settings page has the checkbox`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            assertFalse(configurable.isModified)
            val box = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
                .single { it.text == "Mark moved code in the editors" }
            assertTrue("the checkbox starts on", box.isSelected)

            box.isSelected = false
            assertTrue("isModified follows the checkbox", configurable.isModified)
            configurable.apply()
            assertFalse("applying writes the setting", settings.markMovedCode)
            assertFalse(configurable.isModified)
        } finally {
            configurable.disposeUIResources()
        }

        settings.loadState(SmartDiffSettings.SettingsState().apply { markMovedCode = false })
        val reopened = AllSettingsPages()
        try {
            val panel = reopened.createComponent()!!
            reopened.reset()
            val box = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
                .single { it.text == "Mark moved code in the editors" }
            assertFalse("the checkbox reads the stored value", box.isSelected)
            assertFalse(reopened.isModified)
            box.isSelected = true
            assertTrue(reopened.isModified)
            reopened.apply()
            assertTrue(settings.markMovedCode)
        } finally {
            reopened.disposeUIResources()
        }
    }

    // declarations/10-fine-grained-differencing R1; settings/01 R23
    fun `test declarations 10 R1 the changed-token checkbox is on by default and stored`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue(settings.highlightChangedTokens)
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            val box = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
                .single { it.text == "Highlight changed tokens in the SMART Diff viewer" }
            assertTrue("the checkbox starts on", box.isSelected)
            box.isSelected = false
            assertTrue(configurable.isModified)
            configurable.apply()
            assertFalse("applying writes the setting", settings.highlightChangedTokens)
            assertFalse("the stored state keeps it", settings.state.highlightChangedTokens)
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test R2 the outline view is stored and the container tree is the default`() {
        // relationships/06-refactorings-view R2
        settings.loadState(SmartDiffSettings.SettingsState())
        assertEquals(OutlineView.CONTAINER_TREE, settings.outlineView)

        settings.outlineView = OutlineView.REFACTORINGS
        assertEquals("REFACTORINGS", settings.state.outlineView)
        assertEquals(OutlineView.REFACTORINGS, settings.outlineView)

        settings.loadState(SmartDiffSettings.SettingsState().apply { outlineView = "SOMETHING_ELSE" })
        assertEquals("an unknown stored view keeps the container tree", OutlineView.CONTAINER_TREE, settings.outlineView)
    }

    fun `test R14 hidden relationship kinds are stored by name and unknown names are ignored`() {
        // relationships/06-refactorings-view R14
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.hiddenRelationshipKinds = setOf(RelationshipKind.MOVE, RelationshipKind.INLINE)

        assertEquals("MOVE,INLINE", settings.state.hiddenRelationshipKinds)
        assertEquals(setOf(RelationshipKind.MOVE, RelationshipKind.INLINE), settings.hiddenRelationshipKinds)

        settings.loadState(SmartDiffSettings.SettingsState().apply { hiddenRelationshipKinds = "RENAME, UNKNOWN" })
        assertEquals(setOf(RelationshipKind.RENAME), settings.hiddenRelationshipKinds)
    }

    fun `test R2 R14 the outline view and kind filter are display-only`() {
        // relationships/06-refactorings-view R2, R14; settings/01 R14
        settings.loadState(SmartDiffSettings.SettingsState())
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.outlineView = OutlineView.REFACTORINGS
        settings.hiddenRelationshipKinds = setOf(RelationshipKind.RENAME)

        assertEquals("a view choice does not compare files again", analysis, settings.analysisRevision)
        assertEquals("a view choice does not rebuild the Changes tree", tree, settings.treeRevision)
    }

    fun `test the changes tree toggles share the settings page values`() {
        // changes-tree/04-hide-and-filter R5
        settings.loadState(SmartDiffSettings.SettingsState())

        settings.showChangesSummary = false
        settings.showChangesDeclarations = true

        assertFalse("the summary toggle writes the settings page value", settings.state.showChangesSummary)
        assertTrue("the declarations toggle writes the settings page value", settings.state.localChangesDeclarations)
        assertFalse(settings.showChangesSummary)
        assertTrue(settings.showChangesDeclarations)
    }

    fun `test the review trees have their own declarations setting`() {
        // changes-tree/07-review-tree-summaries R12
        settings.loadState(SmartDiffSettings.SettingsState())
        val tree = settings.treeRevision
        val analysis = settings.analysisRevision

        settings.showReviewTreeDeclarations = false

        assertFalse(settings.state.reviewTreeDeclarations)
        assertEquals("the trees are rebuilt", tree + 1, settings.treeRevision)
        assertEquals("nothing is compared again", analysis, settings.analysisRevision)
        settings.showChangesDeclarations = true
        assertFalse("the Changes tree's setting leaves the review trees alone", settings.showReviewTreeDeclarations)
    }

    fun `test declarations turned off by an earlier version stay off in the review trees`() {
        // changes-tree/07-review-tree-summaries R23
        settings.loadState(SmartDiffSettings.SettingsState().apply { showChangesDeclarations = false })
        assertFalse(settings.showReviewTreeDeclarations)
        assertFalse(settings.showChangesDeclarations)
        assertTrue("the former field is cleared", settings.state.showChangesDeclarations)

        settings.showReviewTreeDeclarations = true
        settings.loadState(settings.state)
        assertTrue("turning them on again lasts", settings.showReviewTreeDeclarations)
    }

    fun `test the outline and the Changes tree share one filter`() {
        // changes-tree/04-hide-and-filter R19; outline/03-change-type-filter R11
        settings.loadState(SmartDiffSettings.SettingsState())
        assertEquals("the shared filter starts with nothing hidden", emptySet<ChangeType>(), settings.hiddenChangeTypes)

        settings.hiddenChangeTypes = setOf(ChangeType.MOVED, ChangeType.FORMATTING_ONLY)

        assertEquals("MOVED,FORMATTING_ONLY", settings.state.hiddenChangeTypes)
        assertEquals("the former tree filter is not written", "", settings.state.hiddenChangesTreeChangeTypes)
    }

    fun `test a stored tree filter moves into the shared filter only when the outline's is empty`() {
        // changes-tree/04-hide-and-filter R21
        settings.loadState(SmartDiffSettings.SettingsState().apply { hiddenChangesTreeChangeTypes = "RENAMED, REMOVED" })
        assertEquals("the tree's value is used, and unknown names are ignored", setOf(ChangeType.REMOVED), settings.hiddenChangeTypes)
        assertEquals("the former field is cleared", "", settings.state.hiddenChangesTreeChangeTypes)

        settings.loadState(
            SmartDiffSettings.SettingsState().apply {
                hiddenChangeTypes = "ADDED"
                hiddenChangesTreeChangeTypes = "MOVED"
            },
        )
        assertEquals("the outline's stored value wins", setOf(ChangeType.ADDED), settings.hiddenChangeTypes)
        assertEquals("the former field is cleared", "", settings.state.hiddenChangesTreeChangeTypes)
    }

    fun `test changing the follow setting is display-only`() {
        // settings/01-settings-page R14
        settings.loadState(SmartDiffSettings.SettingsState())
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.followChangesTreeCaret = true

        assertTrue(settings.followChangesTreeCaret)
        assertEquals("following does not clear summaries", analysis, settings.analysisRevision)
        assertEquals("following does not rebuild the tree", tree, settings.treeRevision)
    }

    fun `test only the changes tree and analysis settings move the tree revision`() {
        // settings/01-settings-page R14; outline, merge and follow display settings do not rebuild the tree
        settings.loadState(SmartDiffSettings.SettingsState())
        val tree = settings.treeRevision

        settings.followChangesTreeCaret = true
        settings.showOutline = false
        settings.outlineMinimised = true
        settings.mergeGroupedBySide = false
        settings.mergeHideBothSides = true
        assertEquals("display-only settings keep the tree revision", tree, settings.treeRevision)

        settings.showChangesSummary = false
        assertEquals("a Changes tree display setting moves the tree revision", tree + 1, settings.treeRevision)

        // changes-tree/04-hide-and-filter R19: the shared filter is the tree's filter
        settings.hiddenChangeTypes = setOf(ChangeType.MOVED)
        assertEquals("the shared filter moves the tree revision", tree + 2, settings.treeRevision)
    }

    fun `test only analysis settings move the analysis revision`() {
        // changes-tree/04-hide-and-filter R6, R18: display toggles and filters keep the summary cache
        settings.loadState(SmartDiffSettings.SettingsState())
        val before = settings.analysisRevision

        settings.showChangesSummary = false
        settings.showChangesDeclarations = true
        settings.hiddenChangeTypes = setOf(ChangeType.ADDED)
        assertEquals("display settings keep the revision", before, settings.analysisRevision)

        settings.formattingOnlyInline = true
        assertEquals("the formatting-only layout moves the revision", before + 1, settings.analysisRevision)

        settings.limits = Limits.DEFAULT.copy(maxChars = Limits.DEFAULT.maxChars - 1)
        assertEquals("an analysis limit moves the revision", before + 2, settings.analysisRevision)
    }

    fun `test outline 02 R14 the minimised state is stored`() {
        // outline/02-outline-toggle R14
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.outlineMinimised = true

        assertTrue(settings.state.outlineMinimised)
        assertTrue(settings.outlineMinimised)
    }

    fun `test hidden change types are stored by name and unknown names are ignored`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.hiddenChangeTypes = setOf(ChangeType.MOVED, ChangeType.FORMATTING_ONLY)

        assertEquals("MOVED,FORMATTING_ONLY", settings.state.hiddenChangeTypes)
        assertEquals(setOf(ChangeType.MOVED, ChangeType.FORMATTING_ONLY), settings.hiddenChangeTypes)

        settings.loadState(SmartDiffSettings.SettingsState().apply { hiddenChangeTypes = "RENAMED, ADDED" })
        assertEquals(setOf(ChangeType.ADDED), settings.hiddenChangeTypes)
    }

    fun `test out-of-range limits fall back to their defaults`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply { maxChars = 0; timeoutMillis = -1 })

        assertEquals(Limits.DEFAULT, settings.limits)
    }

    fun `test R15 R30 the confidence thresholds come from the registry and a malformed value keeps the default`() {
        // relationships/02-relationship-model R15, R30
        val key = Registry.get(SmartDiffSettings.CONFIDENCE_KEY)
        val previous = key.asString()
        try {
            assertEquals("the declared default is the policy's default", "0.82,0.7", previous)
            assertEquals(ConfidencePolicy.DEFAULT, settings.confidence)

            key.setValue("0.9,0.8")
            assertEquals(ConfidencePolicy(high = 0.9, medium = 0.8), settings.confidence)

            key.setValue("")
            assertEquals("an empty value keeps the default", ConfidencePolicy.DEFAULT, settings.confidence)

            key.setValue("high,medium")
            assertEquals("a malformed value keeps the default", ConfidencePolicy.DEFAULT, settings.confidence)
            key.setValue("0.9,0.95")
            assertEquals("medium above high keeps the default", ConfidencePolicy.DEFAULT, settings.confidence)
        } finally {
            key.setValue(previous)
        }
    }

    fun `test the settings page lists each dedicated language with an engine`() {
        // languages/15-html R21; languages/13-xml R21; languages/14-markdown R1
        settings.useStructureViewFallback = false
        val engines = EngineRegistry.getInstance(ProjectManager.getInstance().defaultProject).engines()

        val languages = SmartDiffConfigurable.languagesWithEngines(engines).map { (language, _) -> language.id }

        assertEquals(
            listOf("Groovy", "HTML", "JAVA", "JSON", "JSON5", "kotlin", "Markdown", "Properties", "Python", "Scala", "Shell Script", "TOML", "XHTML", "XML", "yaml"),
            languages,
        )
    }

    fun `test the settings page also lists fallback languages while the fallback is on`() {
        settings.useStructureViewFallback = true
        val engines = EngineRegistry.getInstance(ProjectManager.getInstance().defaultProject).engines()

        val languages = SmartDiffConfigurable.languagesWithEngines(engines).map { (language, _) -> language.id }

        assertTrue("JSON is listed through the structure-view fallback: $languages", "JSON" in languages)
        assertTrue("YAML is listed through the structure-view fallback: $languages", "yaml" in languages)
        assertTrue("the dedicated languages are still listed: $languages", listOf("JAVA", "kotlin", "Python", "Scala").all { it in languages })
    }

    fun `test R10 R18 the structure-view fallback setting is on by default and round-trips`() {
        // languages/06-structure-view-fallback R10; settings/01-settings-page R18
        settings.loadState(SmartDiffSettings.SettingsState())
        assertTrue("the fallback is on by default", settings.useStructureViewFallback)

        settings.useStructureViewFallback = false
        val configurable = AllSettingsPages()
        try {
            assertNotNull(configurable.createComponent())
            configurable.reset()
            assertFalse("the page shows the stored value", configurable.isModified)
            configurable.apply()
        } finally {
            configurable.disposeUIResources()
        }
        assertFalse("applying the page keeps the value", settings.useStructureViewFallback)

        settings.useStructureViewFallback = true
        assertTrue("a new settings state defaults to on", SmartDiffSettings.SettingsState().useStructureViewFallback)
    }

    fun `test R2 the settings page round-trips the outline view`() {
        // relationships/06-refactorings-view R2
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.outlineView = OutlineView.REFACTORINGS
        val configurable = AllSettingsPages()
        try {
            assertNotNull(configurable.createComponent())
            configurable.reset()
            assertFalse(configurable.isModified)
            configurable.apply()
        } finally {
            configurable.disposeUIResources()
        }
        assertEquals("applying the page keeps the chosen view", OutlineView.REFACTORINGS, settings.outlineView)
    }

    fun `test the settings page opens and saves without changes`() {
        val configurable = AllSettingsPages()
        try {
            assertNotNull(configurable.createComponent())
            configurable.reset()
            assertFalse(configurable.isModified)
            configurable.apply()
        } finally {
            configurable.disposeUIResources()
        }
    }

    fun `test the settings page is registered under Tools`() {
        val page = Configurable.APPLICATION_CONFIGURABLE.extensionList.singleOrNull { it.id == "io.github.agadek.smartdiff.settings" }

        assertNotNull("the settings page is not registered", page)
        assertEquals("tools", page!!.parentId)
    }

    // declarations/08-equivalence-rules R1, R3; settings/01-settings-page R22
    fun `test rewrite-only marking is off and every rule is on by default`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        assertFalse("rewrite-only changes are not marked by default", settings.markRewriteOnly)
        assertEquals(emptySet<String>(), settings.disabledEquivalenceRules)
        assertEquals(EquivalenceRule.entries.toSet(), settings.enabledEquivalenceRules)
        assertEquals("no rules apply while the option is off", emptySet<EquivalenceRule>(), settings.rewriteOnlyRules)
    }

    // declarations/09-kotlin-scala-equivalence-rules R2, R3
    fun `test the Kotlin and Scala rules are on for a user who turned a Java rule off`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = EquivalenceRule.JAVA_STRING_ESCAPES.name
        })
        val added = EquivalenceRule.entries.filter { it.language == "Kotlin" || it.language == "Scala" }
        assertEquals(7, added.size)
        assertTrue(settings.rewriteOnlyRules.containsAll(added))
        assertFalse(EquivalenceRule.JAVA_STRING_ESCAPES in settings.rewriteOnlyRules)

        settings.disabledEquivalenceRules = setOf(EquivalenceRule.KOTLIN_STRING_ESCAPES.name)
        assertTrue("turning a Kotlin rule off leaves Java's on", EquivalenceRule.JAVA_STRING_ESCAPES in settings.rewriteOnlyRules)
        assertTrue("and Scala's", EquivalenceRule.SCALA_STRING_ESCAPES in settings.rewriteOnlyRules)
    }

    // declarations/08-equivalence-rules R1, R2, R3, R17
    fun `test rewrite-only marking and the rules are persisted and are display settings`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val analysis = settings.analysisRevision
        val tree = settings.treeRevision

        settings.markRewriteOnly = true
        settings.disabledEquivalenceRules = setOf(EquivalenceRule.JAVA_STRING_ESCAPES.name)

        assertTrue(settings.state.markRewriteOnly)
        assertEquals(EquivalenceRule.JAVA_STRING_ESCAPES.name, settings.state.disabledEquivalenceRules)
        assertEquals(
            EquivalenceRule.entries.toSet() - EquivalenceRule.JAVA_STRING_ESCAPES,
            settings.rewriteOnlyRules,
        )
        assertEquals("marking does not compare files again", analysis, settings.analysisRevision)
        assertTrue("the review trees rebuild their refactoring-only row (changes-tree/12 R7)", settings.treeRevision > tree)

        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = "JAVA_NUMERIC_LITERALS, NO_SUCH_RULE"
        })
        assertTrue("a stored true value is read back", settings.markRewriteOnly)
        assertFalse(EquivalenceRule.JAVA_NUMERIC_LITERALS in settings.rewriteOnlyRules)
        assertTrue("a rule no stored name turns off stays on", EquivalenceRule.JAVA_REDUNDANT_PARENTHESES in settings.rewriteOnlyRules)
    }

    // declarations/11-javascript-python-go-equivalence-rules R2, R3
    fun `test the JavaScript, Python and Go rules are on for a user who turned another rule off`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = "${EquivalenceRule.JAVA_STRING_ESCAPES.name}, ${EquivalenceRule.KOTLIN_STRING_ESCAPES.name}"
        })
        val added = EquivalenceRule.entries.filter { it.language in setOf("JavaScript and TypeScript", "Python", "Go") }
        assertEquals(13, added.size)
        assertTrue(settings.rewriteOnlyRules.containsAll(added))

        settings.disabledEquivalenceRules = setOf(EquivalenceRule.PYTHON_STRING_QUOTES.name)
        assertFalse(EquivalenceRule.PYTHON_STRING_QUOTES in settings.rewriteOnlyRules)
        assertTrue("turning a Python rule off leaves JavaScript's on", EquivalenceRule.JS_STRING_QUOTES in settings.rewriteOnlyRules)
        assertTrue("and Go's", EquivalenceRule.GO_STRING_LITERALS in settings.rewriteOnlyRules)
        assertTrue("and Kotlin's", EquivalenceRule.KOTLIN_STRING_ESCAPES in settings.rewriteOnlyRules)
    }

    // declarations/12-rust-equivalence-rules R2
    fun `test the Rust rules are on for a user who turned other rules off`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = "${EquivalenceRule.JAVA_STRING_ESCAPES.name}, ${EquivalenceRule.GO_TRAILING_COMMAS.name}"
        })
        val added = EquivalenceRule.entries.filter { it.language == "Rust" }
        assertEquals(5, added.size)
        assertTrue(settings.rewriteOnlyRules.containsAll(added))

        settings.disabledEquivalenceRules = setOf(EquivalenceRule.RUST_TRAILING_COMMAS.name)
        assertFalse(EquivalenceRule.RUST_TRAILING_COMMAS in settings.rewriteOnlyRules)
        assertTrue("turning a Rust rule off leaves the other Rust rules on", EquivalenceRule.RUST_USE_ORDER in settings.rewriteOnlyRules)
        assertTrue("and Go's", EquivalenceRule.GO_TRAILING_COMMAS in settings.rewriteOnlyRules)
        assertTrue("and Python's", EquivalenceRule.PYTHON_TRAILING_COMMAS in settings.rewriteOnlyRules)
    }

    // declarations/14-css-equivalence-rules R2
    fun `test the stylesheet rules are on for a user who turned other rules off`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = "${EquivalenceRule.JAVA_STRING_ESCAPES.name}, ${EquivalenceRule.PHP_TRAILING_COMMAS.name}"
        })
        val added = EquivalenceRule.entries.filter { it.language == "CSS, SCSS and Less" }
        assertEquals(6, added.size)
        assertTrue(settings.rewriteOnlyRules.containsAll(added))

        settings.disabledEquivalenceRules = setOf(EquivalenceRule.CSS_ZERO_LENGTHS.name)
        assertFalse(EquivalenceRule.CSS_ZERO_LENGTHS in settings.rewriteOnlyRules)
        assertTrue("turning a stylesheet rule off leaves the other stylesheet rules on", EquivalenceRule.CSS_CASE in settings.rewriteOnlyRules)
        assertTrue("and PHP's", EquivalenceRule.PHP_TRAILING_COMMAS in settings.rewriteOnlyRules)
        assertTrue("and Rust's", EquivalenceRule.RUST_TRAILING_COMMAS in settings.rewriteOnlyRules)
    }

    // declarations/13-php-equivalence-rules R2
    fun `test the PHP rules are on for a user who turned other rules off`() {
        settings.loadState(SmartDiffSettings.SettingsState().apply {
            markRewriteOnly = true
            disabledEquivalenceRules = "${EquivalenceRule.JAVA_STRING_ESCAPES.name}, ${EquivalenceRule.RUST_TRAILING_COMMAS.name}"
        })
        val added = EquivalenceRule.entries.filter { it.language == "PHP" }
        assertEquals(7, added.size)
        assertTrue(settings.rewriteOnlyRules.containsAll(added))

        settings.disabledEquivalenceRules = setOf(EquivalenceRule.PHP_TRAILING_COMMAS.name)
        assertFalse(EquivalenceRule.PHP_TRAILING_COMMAS in settings.rewriteOnlyRules)
        assertTrue("turning a PHP rule off leaves the other PHP rules on", EquivalenceRule.PHP_USE_ORDER in settings.rewriteOnlyRules)
        assertTrue("and Rust's", EquivalenceRule.RUST_TRAILING_COMMAS in settings.rewriteOnlyRules)
        assertTrue("and Go's", EquivalenceRule.GO_TRAILING_COMMAS in settings.rewriteOnlyRules)
    }

    // declarations/08-equivalence-rules R2, R3; settings/01-settings-page R22
    fun `test the settings page round-trips rewrite-only marking and its rules`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val configurable = AllSettingsPages()
        try {
            val panel = configurable.createComponent()!!
            configurable.reset()
            assertFalse(configurable.isModified)
            val boxes = UIUtil.findComponentsOfType(panel, JBCheckBox::class.java)
            val mark = boxes.single { it.text == "Mark rewrite-only changes" }
            // declarations/09 R2: the rule checkboxes appear in declaration order, so the Java, Kotlin and Scala groups
            // follow each other and a display name shared by several languages is told apart by its position.
            val names = EquivalenceRule.entries.map { it.displayName }.toSet()
            val rules = boxes.filter { it.text in names }
            assertEquals(EquivalenceRule.entries.map { it.displayName }, rules.map { it.text })
            // settings/04 R5: each language's group starts with its "All <language> rules" box.
            val labels = UIUtil.findComponentsOfType(panel, com.intellij.util.ui.ThreeStateCheckBox::class.java).map { it.text }
            val groups = EquivalenceRule.entries.map { it.language }.distinct()
            // declarations/11 R2: the JavaScript and TypeScript, Python and Go groups follow Scala; declarations/12 R2: Rust
            // follows Go; declarations/13 R2: PHP follows Rust; declarations/14 R2: CSS, SCSS and Less follow PHP.
            assertEquals(listOf("Java", "Kotlin", "Scala", "JavaScript and TypeScript", "Python", "Go", "Rust", "PHP", "CSS, SCSS and Less"), groups)
            assertEquals(groups.map(OutlineSettingsPage::allRulesText), labels)
            val hide = boxes.single { it.text == ChangeType.REWRITE_ONLY.text }
            assertFalse("the option starts off", mark.isSelected)
            assertTrue("every rule starts on", rules.all { it.isSelected })
            assertTrue("the rules are enabled only with the option", rules.none { it.isEnabled })
            assertFalse("rewrite-only can be hidden only with the option", hide.isEnabled)

            mark.isSelected = true
            assertTrue("the rules follow the option", rules.all { it.isEnabled })
            assertTrue(hide.isEnabled)
            rules[EquivalenceRule.JAVA_REDUNDANT_PARENTHESES.ordinal].isSelected = false
            assertTrue(configurable.isModified)
            configurable.apply()
            assertFalse(configurable.isModified)
        } finally {
            configurable.disposeUIResources()
        }
        assertTrue("applying the page writes the option", settings.markRewriteOnly)
        assertEquals(setOf(EquivalenceRule.JAVA_REDUNDANT_PARENTHESES.name), settings.disabledEquivalenceRules)
    }
}
