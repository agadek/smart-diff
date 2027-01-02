package io.github.agadek.smartdiff.ui.merge

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.DiffManagerEx
import com.intellij.diff.DiffRequestFactory
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.merge.MergeContext
import com.intellij.diff.merge.MergeResult
import com.intellij.diff.merge.MergeTool
import com.intellij.diff.merge.TextMergeRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.ThreesideTextDiffViewer
import com.intellij.diff.util.ThreeSide
import com.intellij.icons.AllIcons
import com.intellij.ide.highlighter.JavaFileType
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.impl.ActionToolbarImpl
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.lines.TestLineEngine
import io.github.agadek.smartdiff.engine.lines.TestLineEngineFactory
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.DiffContents
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.OutlinePosition
import io.github.agadek.smartdiff.ui.OutlineSplitter
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.ToggleOutlineAction
import io.github.agadek.smartdiff.ui.outlineMinimumWidth
import io.github.agadek.smartdiff.ui.scrollFrame
import java.awt.Component
import java.awt.Container
import java.awt.event.ActionEvent
import java.awt.event.ActionListener
import java.awt.event.KeyEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath
import org.junit.Assert.assertNotEquals

/**
 * The merge outline in a three-sided diff (merge outline spec 02 and three-sided diff spec 03): attachment, side names,
 * group and container rows, three-pane selection and the outline toggle.
 */
class MergeOutlineIntegrationTest : BasePlatformTestCase() {

    private val viewers = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null
    private var savedSettingsOpener: ((com.intellij.openapi.project.Project?) -> Unit)? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        savedSettingsOpener = io.github.agadek.smartdiff.ui.OpenSmartDiffSettingsAction.settingsOpener
        ExtensionTestUtil.addExtensions(
            DiffExtension.EP_NAME,
            listOf(object : DiffExtension() {
                override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                    viewers += request to viewer
                }
            }),
            testRootDisposable,
        )
    }

    override fun tearDown() {
        try {
            savedSettingsOpener?.let { io.github.agadek.smartdiff.ui.OpenSmartDiffSettingsAction.settingsOpener = it }
            savedSettings?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test the three-sided diff gets grouped rows with side names`() {
        // merge/02-merge-outline R1, R4, R8; merge/03-three-sided-diffs R1, R7
        val outline = open().awaitShown()

        assertEquals("1 changed on both sides · 1 in feature only", (outline.state as MergeOutlineState.Shown).summary)
        assertEquals(listOf("Changed on both sides · main | feature", "Changed in feature only"), rows(outline).filter { !it.startsWith("  ") })
        assertTrue(rows(outline).joinToString("\n"), rows(outline).any { it.trim() == "method total(int)  main: changed  feature: changed" })
    }

    fun `test selecting a row frames all three panes`() {
        // merge/02-merge-outline R16; merge/03-three-sided-diffs R5
        val outline = open().awaitShown()
        select(outline, "method total(int)  main: changed  feature: changed")

        assertHighlightedAt(viewer(outline).getEditor(ThreeSide.LEFT), LEFT.indexOf("int total"))
        assertHighlightedAt(viewer(outline).getEditor(ThreeSide.BASE), BASE.indexOf("int total"))
        assertHighlightedAt(viewer(outline).getEditor(ThreeSide.RIGHT), RIGHT.indexOf("int total"))
        assertEquals("", outline.panel.absence.text)
    }

    fun `test the base and left panes keep their own texts`() {
        // merge/03-three-sided-diffs R1, R2
        val base = "// base comment\n$BASE"
        val outline = open(base = base, left = LEFT, right = base).awaitShown()
        val shown = outline.state as MergeOutlineState.Shown

        assertTrue(shown.summary, shown.summary.contains("in main only"))
        assertFalse(shown.summary, shown.summary.contains("both sides"))
        select(outline, rows(outline).first { it.contains("method total(int)") }.trim())
        assertHighlightedAt(viewer(outline).getEditor(ThreeSide.LEFT), LEFT.indexOf("int total"))
        assertHighlightedAt(viewer(outline).getEditor(ThreeSide.BASE), base.indexOf("int total"))
    }

    fun `test the outline toggle hides and restores the merge outline`() {
        // merge/02-merge-outline R18, R19
        val outline = open().awaitShown()
        val viewer = viewer(outline)
        val action = ActionManager.getInstance().getAction("SmartDiff.ToggleOutline") as ToggleOutlineAction
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getSimpleContext(com.intellij.diff.tools.util.DiffDataKeys.DIFF_VIEWER, viewer))

        action.update(event)
        assertTrue(event.presentation.isEnabledAndVisible)
        assertTrue(action.isSelected(event))

        action.setSelected(event, false)
        assertFalse(UIUtil.isAncestor(viewer.component, outline.panel))
        assertEquals(MergeOutlineState.Hidden, outline.state)

        action.setSelected(event, true)
        assertTrue(UIUtil.isAncestor(viewer.component, outline.panel))
        outline.awaitShown()
    }

    fun `test outline 09 R4 the merge outline keeps the same minimum width`() {
        // outline/09-outline-minimum-width R4
        val outline = open().awaitShown()

        assertTrue(
            "the merge outline keeps at least the two-sided minimum: ${outline.panel.minimumSize}",
            outline.panel.minimumSize.width >= outlineMinimumWidth(),
        )
    }

    fun `test outline 65 R4 the merge outline sits below the code`() {
        // outline/65-outline-position R4
        settings.outlinePosition = OutlinePosition.BELOW
        val outline = open().awaitShown()

        val splitter = outline.panel.parent as OutlineSplitter
        assertTrue("the editors and the outline are stacked", splitter.orientation)
        assertSame(outline.panel, splitter.secondComponent)
        assertTrue(UIUtil.isAncestor(viewer(outline).component, splitter))
        // outline/65 R12: below the code the merge outline can be made short too.
        assertTrue(outline.panel.minimumSize.height <= JBUI.scale(100))
    }

    fun `test the container layout and the merge filter rebuild the rows`() {
        // merge/02-merge-outline R2, R3, R13, R14, R15
        val outline = open().awaitShown()

        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        assertTrue(rows(outline).contains("class OrderService"))
        assertTrue(rows(outline).contains("  method total(int)  main: changed  feature: changed"))

        outline.setHidden(ChangeType.CHANGED, true)
        assertEquals(emptyList<String>(), rows(outline))
        assertEquals("The filter hides every change", outline.panel.tree.emptyText.text)

        outline.setHidden(ChangeType.CHANGED, false)
        assertTrue(rows(outline).contains("class OrderService"))

        // The layout is a setting, so a new viewer keeps it; the filter no longer hides the row.
        val next = open().awaitShown()
        assertEquals(MergeOutlineLayout.CONTAINER_TREE, (next.state as MergeOutlineState.Shown).layout)
        assertTrue(rows(next).contains("class OrderService"))
    }

    fun `test a row with an absent pane keeps the native synchronized scrolling`() {
        // merge/03-three-sided-diffs R12
        val outline = open(base = RIGHT_ADDED, left = RIGHT_ADDED, right = RIGHT).awaitShown()
        val viewer = viewer(outline)
        val sync = syncSupport(viewer) ?: error("the viewer has no synchronized scrolling")
        ThreeSide.values().forEach { EditorTestUtil.setEditorVisibleSize(viewer.getEditor(it), 80, 6) }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val row = rows(outline).first { it.contains("method extra()") }.trim()

        select(outline, row)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertFalse("an absent pane is not held by an incomplete pair", duringSyncScroll(sync))

        val left = viewer.getEditor(ThreeSide.LEFT)
        val base = viewer.getEditor(ThreeSide.BASE)
        val leftBefore = left.scrollingModel.verticalScrollOffset
        val baseBefore = base.scrollingModel.verticalScrollOffset
        left.scrollingModel.scrollVertically(leftBefore + left.lineHeight * 2)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertNotEquals("the left pane did not scroll", leftBefore, left.scrollingModel.verticalScrollOffset)
        assertNotEquals("the base pane did not follow through native sync", baseBefore, base.scrollingModel.verticalScrollOffset)
    }

    fun `test an added row says which panes are absent`() {
        // merge/02-merge-outline R17
        val outline = open(right = RIGHT_ADDED).awaitShown()
        val row = rows(outline).first { it.contains("method extra()") }.trim()
        select(outline, row)

        assertTrue(outline.panel.absence.text, outline.panel.absence.text.contains("left"))
        assertTrue(outline.panel.absence.text, outline.panel.absence.text.contains("base"))
    }

    fun `test one unanalyzed side keeps the other side and does not say only`() {
        // merge/02-merge-outline R22
        val engine = LeftFailsEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val outline = open().awaitShown()

        val shown = outline.state as MergeOutlineState.Shown
        assertTrue(shown.banner.orEmpty(), shown.banner.orEmpty().contains("main was not analyzed"))
        // merge/08-merge-outline-header R8, R9: a notes link, not a banner, holds the warning.
        assertTrue(outline.panel.notesLink.isVisible)
        assertEquals("1 note", outline.panel.notesLink.text)
        assertTrue(outline.panel.notesLink.toolTipText, outline.panel.notesLink.toolTipText.contains("main was not analyzed"))
        var popup: String? = null
        outline.panel.notesShower = { text, _ -> popup = text }
        outline.panel.notesLink.doClick()
        assertTrue(popup.orEmpty(), popup.orEmpty().contains("main was not analyzed"))
        assertFalse("no separator without Show all", outline.panel.linkSeparator.isVisible)

        // merge/08 R6, R8: with Show all and the notes link both shown, ` · ` stands between them.
        outline.setHidden(ChangeType.CHANGED, true)
        assertTrue(outline.panel.showAll.isVisible)
        assertTrue(outline.panel.notesLink.isVisible)
        assertTrue(outline.panel.linkSeparator.isVisible)
        assertEquals(" · ", outline.panel.linkSeparator.text)
        outline.setHidden(ChangeType.CHANGED, false)
        assertTrue(shown.items.isNotEmpty())
        assertTrue(shown.summary, !shown.summary.contains("only"))
    }

    fun `test merge 08 R1 R2 the shared filter does not hide merge rows, and the merge filter stays apart`() {
        // merge/08-merge-outline-header R1, R2
        settings.hiddenChangeTypes = setOf(ChangeType.CHANGED)
        val outline = open().awaitShown()
        assertTrue(rows(outline).joinToString("\n"), rows(outline).any { it.contains("method total(int)") })

        settings.hiddenChangeTypes = emptySet()
        outline.setHidden(ChangeType.ADDED, true)
        assertEquals(setOf(ChangeType.ADDED), settings.mergeHiddenChangeTypes)
        assertEquals("the merge filter leaves the shared one as it was", emptySet<ChangeType>(), settings.hiddenChangeTypes)
    }

    fun `test merge 08 R4 R5 R6 Show all and Clear Filter show every row again`() {
        // merge/08-merge-outline-header R4, R5, R6
        val outline = open().awaitShown()
        assertFalse(outline.panel.showAll.isVisible)
        assertFalse(outline.filterActive())

        outline.setHidden(ChangeType.CHANGED, true)
        assertTrue(outline.filterActive())
        assertTrue("Show all follows N hidden", outline.panel.showAll.isVisible)
        assertTrue((outline.state as MergeOutlineState.Shown).summary.endsWith("hidden"))

        outline.panel.showAll.doClick()
        assertFalse(outline.filterActive())
        assertFalse(outline.panel.showAll.isVisible)
        assertTrue(rows(outline).any { it.contains("method total(int)") })

        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        outline.setHideBothSides(true)
        assertTrue(outline.filterActive())
        filterAction(outline.panel, "Clear Filter").actionPerformed(TestActionEvent.createTestEvent())
        assertFalse(settings.mergeHideBothSides)
        assertEquals(emptySet<ChangeType>(), settings.mergeHiddenChangeTypes)
    }

    fun `test merge 09 R9 a three-sided diff has no conflict keys or line`() {
        // merge/09-step-through-conflicts R9
        settings.singleKeyReview = true
        settings.showKeyHints = true
        val outline = open().awaitShown()
        assertFalse(outline.panel.stepKey(KeyEvent.VK_J, 0))
        assertFalse(outline.panel.conflictLine.isVisible)
        assertFalse(outline.panel.keyHints.isVisible)
    }

    fun `test merge 08 R7 an outline the filter empties offers Clear Filter`() {
        // merge/08-merge-outline-header R7
        val outline = open().awaitShown()
        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        outline.setHidden(ChangeType.CHANGED, true)
        assertEquals(emptyList<String>(), rows(outline))
        assertEquals(listOf(MergeOutlinePanel.HIDES_EVERY_CHANGE, OutlinePanel.CLEAR_FILTER), emptyLines(outline))

        clickEmptyTextLink(outline, OutlinePanel.CLEAR_FILTER)
        assertEquals(emptySet<ChangeType>(), settings.mergeHiddenChangeTypes)
        assertFalse(outline.filterActive())
        assertTrue(rows(outline).contains("class OrderService"))
    }

    fun `test merge 08 R12 R13 R14 rows draw values without side names`() {
        // merge/08-merge-outline-header R12, R13, R14
        val outline = open(right = RIGHT_ADDED).awaitShown()
        val both = rendered(item(outline) { it.label.contains("method total(int)") })
        assertTrue(both, both.contains("changed | changed"))
        assertFalse(both, both.contains("main:") || both.contains("feature:"))
        val oneSide = rendered(item(outline) { it.label.contains("method extra()") })
        assertTrue(oneSide, oneSide.contains("added"))
        assertFalse(oneSide, oneSide.contains("feature:") || oneSide.contains("|"))

        // R13: a side without labels in a two-sided group draws `–`.
        val side = MergeSideLabel("main", "changed", listOf(Tag.CHANGED), "main")
        val dash = rendered(MergeOutlineItem(MergeOutlineItem.Kind.CHANGE, "method total(int)", left = side, sideNames = false, twoSided = true))
        assertEquals("method total(int)  changed | –", dash)
        // R14: a base-mismatch row names no side, since its heading does.
        val mismatch = rendered(MergeOutlineItem(MergeOutlineItem.Kind.CHANGE, "method total(int)", left = side, sideNames = false))
        assertEquals("method total(int)  changed", mismatch)
    }

    fun `test merge 08 R3 the merge filter is the SMART Diff Filter with a section and Clear Filter`() {
        // merge/08-merge-outline-header R3
        val outline = open().awaitShown()
        val filter = filterAction(outline.panel, "SMART Diff Filter") as ActionGroup
        val names = filter.getChildren(null).map { (it as? com.intellij.openapi.actionSystem.Separator)?.text ?: it.templatePresentation.text }
        assertEquals("Hide Change Types", names.first())
        assertEquals("Clear Filter", names.last())
        assertTrue(names.toString(), "Changed on both sides" in names)
    }

    fun `test the engine dropdown and refresh work in the merge outline`() {
        // merge/02-merge-outline R18
        ExtensionTestUtil.addExtensions(ComparisonEngineFactory.EP_NAME, listOf(TestLineEngineFactory()), testRootDisposable)
        val outline = open().awaitShown()

        assertTrue("the dropdown is shown with two engines", outline.panel.engines.isVisible)
        outline.refresh()
        outline.awaitShown()
        assertTrue(outline.panel.engines.isVisible)
    }

    fun `test the merge outline attaches for Kotlin and Scala`() {
        // merge/02-merge-outline R23
        for ((fileName, base, right) in listOf(
            Triple("Greeter.kt", KOTLIN_BASE, KOTLIN_RIGHT),
            Triple("Greeter.scala", SCALA2_BASE, SCALA2_RIGHT),
            Triple("Greeter.scala", SCALA3_BASE, SCALA3_RIGHT),
        )) {
            val outline = open(fileName = fileName, base = base, left = base, right = right).awaitShown()
            val shown = outline.state as MergeOutlineState.Shown
            assertTrue("$fileName: ${shown.summary}", shown.summary.contains("in feature only"))
            assertTrue("$fileName: ${shown.items}", shown.items.isNotEmpty())
        }
    }

    fun `test a three-sided diff without an engine gets no outline`() {
        // merge/03-three-sided-diffs R1, R4
        val request = SimpleDiffRequest(
            "notes.txt",
            DiffContents.vcsRevision(project, "one\n", "/repo/notes.txt"),
            DiffContents.vcsRevision(project, "base\n", "/repo/notes.txt"),
            DiffContents.vcsRevision(project, "two\n", "/repo/notes.txt"),
            "left",
            "Base",
            "right",
        )

        assertNull(MergeOutlineController.of(openViewer(request)))
    }

    fun `test a comparison over the time limit fails on the EDT`() {
        // merge/02-merge-outline R20
        val engine = SlowEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        settings.limits = Limits.DEFAULT.copy(timeoutMillis = 100)
        val outline = open()

        PlatformTestUtil.waitWithEventsDispatching(
            { "the outline is ${outline.state}" },
            { outline.state is MergeOutlineState.Failed },
            20,
        )
        assertTrue((outline.state as MergeOutlineState.Failed).reason.contains("timed out"))
        assertTrue("the engine was canceled", engine.canceled)
    }

    fun `test selecting a row keeps the panes aligned while its frames are in view`() {
        // merge/03-three-sided-diffs R6, R11
        val paddingBefore = (1..200).joinToString("\n") { "// before $it" }
        val paddingAfter = (1..200).joinToString("\n") { "// after $it" }
        val outline = open(
            base = "$paddingBefore\n$BASE$paddingAfter",
            left = "$paddingBefore\n$LEFT$paddingAfter",
            right = "$paddingBefore\n$RIGHT$paddingAfter",
        ).awaitShown()
        val viewer = viewer(outline)
        val sync = syncSupport(viewer) ?: error("the viewer has no synchronized scrolling")
        ThreeSide.values().forEach { EditorTestUtil.setEditorVisibleSize(viewer.getEditor(it), 80, 8) }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        val duringSelection = mutableListOf<Boolean>()
        val listener = com.intellij.openapi.editor.event.VisibleAreaListener {
            duringSelection += duringSyncScroll(sync)
        }
        val left = viewer.getEditor(ThreeSide.LEFT)
        left.scrollingModel.addVisibleAreaListener(listener)
        val item = try {
            selectFirstChange(outline)
        } finally {
            left.scrollingModel.removeVisibleAreaListener(listener)
        }

        assertTrue("the selection did not scroll a pane", duringSelection.isNotEmpty())
        assertTrue("a pane scrolled with synchronized scrolling active", duringSelection.all { it })
        assertTrue("the selection holds synchronized scrolling", duringSyncScroll(sync))

        val base = viewer.getEditor(ThreeSide.BASE)
        val right = viewer.getEditor(ThreeSide.RIGHT)
        val leftFrame = scrollFrame(left, requireNotNull(item.leftRange))
        val baseFrame = scrollFrame(base, requireNotNull(item.baseRange))
        val rightFrame = scrollFrame(right, requireNotNull(item.rightRange))
        val leftBefore = left.scrollingModel.visibleArea.y
        val baseBefore = base.scrollingModel.visibleArea.y
        val rightBefore = right.scrollingModel.visibleArea.y
        left.scrollingModel.scrollVertically(leftBefore + left.lineHeight * 3)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertTrue("a small scroll keeps the frames in view", duringSyncScroll(sync))
        assertNotEquals("the left pane did not scroll", leftBefore, left.scrollingModel.visibleArea.y)
        assertEquals(
            "the base frame stays in place",
            left.scrollingModel.visibleArea.y - leftFrame.start,
            base.scrollingModel.visibleArea.y - baseFrame.start,
            1.0,
        )
        assertEquals(
            "the right frame stays in place",
            left.scrollingModel.visibleArea.y - leftFrame.start,
            right.scrollingModel.visibleArea.y - rightFrame.start,
            1.0,
        )

        left.scrollingModel.scrollVertically(0)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("the pause ends when a frame leaves view", duringSyncScroll(sync))

        val baseAfterRelease = base.scrollingModel.verticalScrollOffset
        left.scrollingModel.scrollVertically(left.lineHeight * 2)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertNotEquals("the platform sync resumes", baseAfterRelease, base.scrollingModel.verticalScrollOffset)

        outline.panel.tree.selectionPath = null
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        selectFirstChange(outline)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue("the new selection holds synchronized scrolling", duringSyncScroll(sync))
        outline.panel.tree.selectionPath = null
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("clearing the selection releases the hold", duringSyncScroll(sync))
    }

    fun `test the outline never claims a merge is safe and never edits a pane`() {
        // merge/02-merge-outline R24
        val outline = open().awaitShown()
        val viewer = viewer(outline)
        val before = ThreeSide.values().map { viewer.getEditor(it).document.text }
        val shown = outline.state as MergeOutlineState.Shown
        val shownText = (listOf(shown.summary, shown.banner.orEmpty()) + rows(outline)).joinToString("\n")
        assertFalse(shownText, shownText.contains("safe", ignoreCase = true))
        assertFalse(shownText, shownText.contains("resolved", ignoreCase = true))

        assertNotNull(selectFirstChange(outline))
        val event = KeyEvent(outline.panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, '\n')
        outline.panel.tree.keyListeners.forEach { it.keyPressed(event) }

        assertEquals(before, ThreeSide.values().map { viewer.getEditor(it).document.text })
    }

    fun `test selecting a row on an unanalyzed side says so instead of not present`() {
        // merge/02-merge-outline R26
        val engine = LeftFailsEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val outline = open().awaitShown()

        selectFirstChange(outline)

        val note = outline.panel.absence.text
        assertTrue(note, note.contains("main was not analyzed"))
        assertFalse(note, note.contains("Not present"))
    }

    fun `test the changed on both sides filter entry is offered only in the container tree`() {
        // merge/02-merge-outline R33
        val outline = open().awaitShown()
        val action = filterAction(outline.panel, "Changed on both sides")
        val event = TestActionEvent.createTestEvent(action)

        action.update(event)
        assertFalse("the entry is offered while grouped by side", event.presentation.isEnabledAndVisible)

        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        action.update(event)
        assertTrue("the entry is missing from the container tree", event.presentation.isEnabledAndVisible)
    }

    fun `test the merge filter has no comment-only entry`() {
        // outline/11-comment-only-changes, out of scope: the merge outline never gains the comment-only entry
        val outline = open().awaitShown()
        val toolbar = findToolbar(outline.panel) ?: error("no merge outline toolbar")
        fun labels(group: ActionGroup): List<String?> = group.getChildren(null).flatMap { child ->
            listOf(child.templatePresentation.text) + (child as? ActionGroup)?.let(::labels).orEmpty()
        }
        val entries = labels(toolbar.actionGroup)
        assertTrue("the merge filter has change types: $entries", "Changed" in entries)
        assertFalse("the merge filter has no comment-only entry: $entries", ChangeType.COMMENT_ONLY.text in entries)
    }

    fun `test the native three-sided diff keeps its three panes`() {
        // merge/03-three-sided-diffs R3
        val outline = open().awaitShown()
        val viewer = viewer(outline)

        assertInstanceOf(viewer, ThreesideTextDiffViewer::class.java)
        assertEquals(listOf(LEFT, BASE, RIGHT), ThreeSide.values().map { viewer.getEditor(it).document.text })
    }

    fun `test a three-sided diff never shows merged without conflict`() {
        // merge/03-three-sided-diffs R8
        val outline = open().awaitShown()

        fun assertNoMergedNote() {
            val shown = outline.state as MergeOutlineState.Shown
            assertTrue(notes(shown.items).none { it.contains("merged without conflict") })
        }
        assertNoMergedNote()

        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        assertNoMergedNote()
    }

    fun `test an edit to a pane compares again after typing stops`() {
        // merge/03-three-sided-diffs R9
        val contents = editableContents()
        val outline = openRequest(threeSidedRequest(contents)).awaitShown()
        val before = outline.state as MergeOutlineState.Shown

        WriteCommandAction.runWriteCommandAction(project) {
            val document = contents[0].document
            document.insertString(document.text.lastIndexOf("}"), "    void extra() {}\n")
        }
        pumpFor(100)
        assertSame("the outline compared again before the 300 ms debounce", before, outline.state)

        PlatformTestUtil.waitWithEventsDispatching(
            { "the outline is ${outline.state}" },
            { outline.state.let { it is MergeOutlineState.Shown && it.joined !== before.joined } },
            20,
        )
        val after = outline.state as MergeOutlineState.Shown
        assertNotEquals(before.summary, after.summary)
        assertTrue(after.summary, after.summary.contains("in main only"))
    }

    fun `test a result computed before an edit is never shown`() {
        // merge/03-three-sided-diffs R10
        val engine = GatedEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val contents = editableContents()
        val outline = openRequest(threeSidedRequest(contents))

        assertTrue("the first comparisons did not start", engine.started.await(10, TimeUnit.SECONDS))
        try {
            WriteCommandAction.runWriteCommandAction(project) {
                val document = contents[0].document
                document.insertString(document.text.lastIndexOf("}"), "    void extra() {}\n")
            }
        } finally {
            engine.release.countDown()
        }

        PlatformTestUtil.waitWithEventsDispatching(
            { "the outline is ${outline.state}" },
            { outline.state !is MergeOutlineState.Loading },
            20,
        )
        val shown = outline.state as? MergeOutlineState.Shown
        assertNotNull("the outline did not show a result: ${outline.state}", shown)
        assertFalse(
            "a comparison from before the edit was shown",
            shown!!.joined.left.engineVersion.startsWith("stale") || shown.joined.right.engineVersion.startsWith("stale"),
        )
    }

    fun `test relationships 04 R19 the merge outline shows no grouped usages`() {
        // relationships/04-rename-grouping R19
        val old = "class Order {\n    int total() { return 2; }\n    int twice() { return total() * 2; }\n}\n"
        val new = "class Order {\n    int sum() { return 2; }\n    int twice() { return sum() * 2; }\n}\n"
        val outline = open(base = old, left = old, right = new).awaitShown()

        val labels = rows(outline).joinToString("\n")
        assertFalse(labels, labels.contains("usage"))
        assertFalse(labels, labels.contains("usages renamed"))
    }

    fun `test outline 10 R3 the merge outline has the settings button`() {
        // outline/10-outline-settings-button R3; merge/08-merge-outline-header R19 puts Hide after it
        val threeSided = open().awaitShown()
        val actions = toolbarActions(threeSided.panel).map { it.templatePresentation.text }
        assertEquals("settings should be last before Hide: $actions", listOf("SMART Diff Settings", "Hide"), actions.takeLast(2))

        val (viewer, mergeWindow) = openMergeWindow()
        try {
            val mergeActions = toolbarActions(mergeWindow.panel).map { it.templatePresentation.text }
            assertEquals("settings should be last before Hide: $mergeActions", listOf("SMART Diff Settings", "Hide"), mergeActions.takeLast(2))
            assertFalse("no refresh in merge window: $mergeActions", mergeActions.contains("Refresh"))
        } finally {
            Disposer.dispose(viewer)
        }
    }

    fun `test merge 08 R19 the Hide button ends the toolbar and hides the outline`() {
        // merge/08-merge-outline-header R19; outline/02-outline-toggle R7
        val threeSided = open().awaitShown()
        val hide = toolbarActions(threeSided.panel).last()
        assertSame(threeSided.panel.hideAction, hide)
        assertEquals(AllIcons.General.HideToolWindow, hide.templatePresentation.icon)
        hide.actionPerformed(TestActionEvent.createTestEvent(hide))
        assertFalse("Hide turns the three-sided diff's outline off", threeSided.isOutlineVisible)
        assertNull("the outline leaves the window", threeSided.panel.parent)

        val (viewer, mergeWindow) = openMergeWindow()
        try {
            val mergeHide = toolbarActions(mergeWindow.panel).last()
            assertSame(mergeWindow.panel.hideAction, mergeHide)
            mergeHide.actionPerformed(TestActionEvent.createTestEvent(mergeHide))
            assertFalse("Hide turns the merge window's outline off", mergeWindow.isOutlineVisible)
            assertNull("the outline leaves the merge window", mergeWindow.panel.parent)
        } finally {
            Disposer.dispose(viewer)
        }
    }

    fun `test outline 10 R5 applied display settings rebuild the merge outline`() {
        // outline/10-outline-settings-button R5
        val outline = open().awaitShown()
        outline.setLayout(MergeOutlineLayout.CONTAINER_TREE)
        val before = outline.state as MergeOutlineState.Shown
        val beforeRows = rows(outline)
        assertTrue("expected both-sides rows: $beforeRows", beforeRows.any { it.contains("main: changed") && it.contains("feature: changed") })

        settings.mergeHideBothSides = true
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

        val after = outline.state as MergeOutlineState.Shown
        assertSame(before.joined, after.joined)
        val afterRows = rows(outline)
        assertNotEquals(beforeRows, afterRows)
        assertFalse(afterRows.any { it.contains("main: changed") && it.contains("feature: changed") })
    }

    fun `test outline 10 R6 a hidden merge outline does not compare twice after it is shown`() {
        // outline/10-outline-settings-button R6
        val engine = CountingEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val outline = open().awaitShown()
        var calls = engine.calls

        outline.setOutlineVisible(false)
        settings.limits = settings.limits.copy(timeoutMillis = settings.limits.timeoutMillis + 1)
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertEquals(calls, engine.calls)

        outline.setOutlineVisible(true)
        PlatformTestUtil.waitWithEventsDispatching("shown compare", { engine.calls > calls }, 10)
        outline.awaitShown()
        calls = engine.calls

        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(calls, engine.calls)
    }

    private fun open(
        fileName: String = "OrderService.java",
        base: String = BASE,
        left: String = LEFT,
        right: String = RIGHT,
    ): MergeOutlineController {
        val request = SimpleDiffRequest(
            fileName,
            DiffContents.vcsRevision(project, left, "/repo/$fileName"),
            DiffContents.vcsRevision(project, base, "/repo/$fileName"),
            DiffContents.vcsRevision(project, right, "/repo/$fileName"),
            "main",
            "Base",
            "feature",
        )
        return openRequest(request)
    }

    private fun openRequest(request: SimpleDiffRequest): MergeOutlineController =
        MergeOutlineController.of(openViewer(request)) ?: error("no merge outline attached")

    private fun editableContents() = listOf(LEFT, BASE, RIGHT).map {
        DiffContentFactory.getInstance().createEditable(project, it, JavaFileType.INSTANCE)
    }

    private fun threeSidedRequest(contents: List<DocumentContent>) = SimpleDiffRequest(
        "OrderService.java", contents[0], contents[1], contents[2], "main", "Base", "feature",
    )

    private fun openViewer(request: SimpleDiffRequest): FrameDiffTool.DiffViewer {
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { viewers.any { it.first === request } }, 10)
        return viewers.last { it.first === request }.second
    }

    private fun MergeOutlineController.awaitShown(): MergeOutlineController {
        PlatformTestUtil.waitWithEventsDispatching(
            { "the outline is ${this.state}" },
            { this.state is MergeOutlineState.Shown },
            20,
        )
        return this
    }

    /** Dispatches queued events for [millis], without reaching a longer delay such as the comparison debounce. */
    private fun pumpFor(millis: Long) {
        val deadline = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < deadline) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            Thread.sleep(5)
        }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }

    private fun viewer(outline: MergeOutlineController): ThreesideTextDiffViewer =
        viewers.map { it.second }.filterIsInstance<ThreesideTextDiffViewer>().last { MergeOutlineController.of(it) === outline }

    private fun select(outline: MergeOutlineController, label: String) {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList()
            .map { it as DefaultMutableTreeNode }
            .single { (it.userObject as? MergeOutlineItem)?.label == label }
        outline.panel.tree.selectionPath = TreePath(node.path)
    }

    /** The lines of the empty outline's text. */
    private fun emptyLines(outline: MergeOutlineController): List<String> =
        outline.panel.tree.emptyText.wrappedFragmentsIterable.map { (it as SimpleColoredComponent).getCharSequence(false).toString() }

    /**
     * Runs the listener of the empty text's link named [text]. StatusText keeps each fragment's click
     * listeners in its private columns, not in the component's fragment tags, so the test reads them there.
     */
    private fun clickEmptyTextLink(outline: MergeOutlineController, text: String) {
        val status = outline.panel.tree.emptyText
        for ((component, listeners) in emptyTextFragments(status)) {
            val fragments = component.iterator()
            var index = 0
            while (fragments.hasNext()) {
                if (fragments.next() == text) {
                    val listener = listeners.getOrNull(index) ?: throw AssertionError("the $text link has no listener")
                    (listener as ActionListener).actionPerformed(ActionEvent(component, ActionEvent.ACTION_PERFORMED, text))
                    PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
                    return
                }
                index++
            }
        }
        fail("no $text link in the empty text")
    }

    /** Each fragment of [status] with its click listeners, one per appended text, read by reflection. */
    private fun emptyTextFragments(status: com.intellij.util.ui.StatusText): List<Pair<SimpleColoredComponent, List<*>>> {
        fun field(type: Class<*>, name: String) = type.getDeclaredField(name).apply { isAccessible = true }
        val columns = field(com.intellij.util.ui.StatusText::class.java, "columns").get(status) as List<*>
        return columns.flatMap { column ->
            (field(column!!.javaClass, "fragments").get(column) as List<*>).map { fragment ->
                val type = fragment!!.javaClass
                field(type, "myComponent").get(fragment) as SimpleColoredComponent to field(type, "myClickListeners").get(fragment) as List<*>
            }
        }
    }

    /** A row as the tree draws it. */
    private fun rendered(item: MergeOutlineItem): String =
        SimpleColoredComponent().also { appendMergeItem(it, item) }.getCharSequence(false).toString()

    private fun item(outline: MergeOutlineController, predicate: (MergeOutlineItem) -> Boolean): MergeOutlineItem {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return root.depthFirstEnumeration().toList()
            .mapNotNull { (it as DefaultMutableTreeNode).userObject as? MergeOutlineItem }
            .first { !it.isGroup && predicate(it) }
    }

    private fun rows(outline: MergeOutlineController): List<String> {
        val rows = mutableListOf<String>()
        fun visit(node: DefaultMutableTreeNode, depth: Int) {
            for (child in node.children()) {
                child as DefaultMutableTreeNode
                rows += "  ".repeat(depth) + (child.userObject as MergeOutlineItem).label
                visit(child, depth + 1)
            }
        }
        visit(outline.panel.tree.model.root as DefaultMutableTreeNode, 0)
        return rows
    }

    private fun selectFirstChange(outline: MergeOutlineController): MergeOutlineItem {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList()
            .map { it as DefaultMutableTreeNode }
            .first { (it.userObject as? MergeOutlineItem)?.isGroup == false }
        outline.panel.tree.selectionPath = TreePath(node.path)
        return node.userObject as MergeOutlineItem
    }

    private fun notes(items: List<MergeOutlineItem>): List<String> =
        items.flatMap { listOfNotNull(it.note) + notes(it.children) }

    private fun filterAction(panel: MergeOutlinePanel, name: String): AnAction {
        val toolbar = findToolbar(panel) ?: error("no merge outline toolbar")
        fun find(group: ActionGroup): AnAction? = group.getChildren(null).firstNotNullOfOrNull { child ->
            if (child.templatePresentation.text == name) child else (child as? ActionGroup)?.let(::find)
        }
        return find(toolbar.actionGroup) ?: error("no $name filter entry")
    }

    private fun findToolbar(component: Component): ActionToolbar? {
        if (component is ActionToolbarImpl) return component
        if (component is Container) {
            for (child in component.components) findToolbar(child)?.let { return it }
        }
        return null
    }

    private fun syncSupport(viewer: ThreesideTextDiffViewer): Any? {
        val field = ThreesideTextDiffViewer::class.java.getDeclaredField("mySyncScrollSupport")
        field.isAccessible = true
        return field.get(viewer)
    }

    private fun duringSyncScroll(sync: Any): Boolean =
        sync.javaClass.getMethod("isDuringSyncScroll").invoke(sync) as Boolean

    private fun assertHighlightedAt(editor: Editor, offset: Int) {
        assertTrue("offset $offset not found", offset >= 0)
        val starts = editor.markupModel.allHighlighters.map { it.startOffset }
        assertTrue("no highlighter starts at $offset; highlighters start at $starts", offset in starts)
    }

    private fun factory(engine: ComparisonEngine) = object : ComparisonEngineFactory {
        override fun create(project: Project?): ComparisonEngine = engine
    }

    private fun toolbarActions(panel: MergeOutlinePanel): List<AnAction> {
        val toolbar = findToolbar(panel) ?: return emptyList()
        return toolbar.actionGroup.getChildren(null).toList()
    }

    private fun openMergeWindow(): Pair<MergeTool.MergeViewer, MergeOutlineController> {
        val output = EditorFactory.getInstance().createDocument(BASE)
        val request = DiffRequestFactory.getInstance()
            .createMergeRequest(
                project,
                JavaFileType.INSTANCE,
                output,
                listOf(LEFT, BASE, RIGHT),
                "Merge",
                listOf("main", "Base", "feature"),
                null,
            ) as TextMergeRequest
        val context = object : MergeContext() {
            override fun getProject(): Project = this@MergeOutlineIntegrationTest.project
            override fun isFocusedInWindow(): Boolean = false
            override fun requestFocusInWindow() {}
            override fun finishMerge(result: MergeResult) {}
        }
        val tool = DiffManagerEx.getInstance().mergeTools.first { it.canShow(context, request) }
        val viewer = tool.createComponent(context, request)
        viewer.init()
        val outline = MergeOutlineController.of(viewer) ?: error("no merge outline in the merge window")
        outline.awaitShown()
        val result = outline.selection as? MergeResultPane
        if (result != null) {
            PlatformTestUtil.waitWithEventsDispatching({ "the result is not mapped" }, { result.isMapped }, 60)
        }
        return viewer to outline
    }

    private class CountingEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.merge.counting")
        override val displayName = "Counting merge (test)"
        override val version = "1"
        @Volatile var calls = 0
        override fun supports(languageId: String) = true
        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            return TestLineEngine().compare(request, cancellation).copy(engineId = id, engineVersion = version)
        }
    }

    /** Fails the left comparison and delegates the right one to the line engine, for the one-side status case. */
    private class LeftFailsEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.merge.leftFails")
        override val displayName = "Left fails (test)"
        override val version = "1"

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult =
            if (request.newText.toString() == LEFT) {
                ComparisonResult.failed(this, "left parse failed")
            } else {
                TestLineEngine().compare(request, cancellation)
            }
    }

    /** Blocks the first two comparisons, so a test can edit a pane while the result is still being computed. */
    private class GatedEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.merge.gated")
        override val displayName = "Gated merge (test)"
        override val version = "1"

        private val calls = AtomicInteger()
        val started = CountDownLatch(2)
        val release = CountDownLatch(1)

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            val call = calls.incrementAndGet()
            if (call <= 2) {
                started.countDown()
                release.await(10, TimeUnit.SECONDS)
                return TestLineEngine().compare(request, cancellation).copy(engineVersion = "stale-$call")
            }
            cancellation.checkCanceled()
            return TestLineEngine().compare(request, cancellation)
        }
    }

    /** Never finishes; it checks for cancellation until it is canceled. */
    private class SlowEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.merge.slow")
        override val displayName = "Slow merge (test)"
        override val version = "1"

        @Volatile
        var canceled = false

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            while (true) {
                try {
                    cancellation.checkCanceled()
                } catch (e: Throwable) {
                    canceled = true
                    throw e
                }
                Thread.sleep(5)
            }
        }
    }

    private companion object {
        const val BASE = "class OrderService {\n    int total(int a) {\n        return a;\n    }\n\n    boolean validate(int a) {\n        return a > 0;\n    }\n}\n"
        const val LEFT = "class OrderService {\n    int total(int a) {\n        return a + 1;\n    }\n\n    boolean validate(int a) {\n        return a > 0;\n    }\n}\n"
        const val RIGHT = "class OrderService {\n    int total(int a) {\n        return a * 2;\n    }\n\n    boolean validate(int a) {\n        return a >= 0;\n    }\n}\n"
        const val RIGHT_ADDED = "class OrderService {\n    int total(int a) {\n        return a * 2;\n    }\n\n    boolean validate(int a) {\n        return a >= 0;\n    }\n\n    void extra() {}\n}\n"
        const val KOTLIN_BASE = "class Greeter {\n    fun hello() = \"hi\"\n}\n"
        const val KOTLIN_RIGHT = "class Greeter {\n    fun hello() = \"hello\"\n}\n"
        const val SCALA2_BASE = "class Greeter {\n  def hello = \"hi\"\n}\n"
        const val SCALA2_RIGHT = "class Greeter {\n  def hello = \"hello\"\n}\n"
        const val SCALA3_BASE = "class Greeter:\n  def hello = \"hi\"\n"
        const val SCALA3_RIGHT = "class Greeter:\n  def hello = \"hello\"\n"
    }

    fun `test the merge filter has no rewrite-only entry`() {
        // declarations/08-equivalence-rules, out of scope: the merge outline never gains the rewrite-only entry
        val outline = open().awaitShown()
        val toolbar = findToolbar(outline.panel) ?: error("no merge outline toolbar")
        fun labels(group: ActionGroup): List<String?> = group.getChildren(null).flatMap { child ->
            listOf(child.templatePresentation.text) + (child as? ActionGroup)?.let(::labels).orEmpty()
        }
        val entries = labels(toolbar.actionGroup)
        assertTrue("the merge filter has change types: $entries", "Changed" in entries)
        assertFalse("the merge filter has no rewrite-only entry: $entries", ChangeType.REWRITE_ONLY.text in entries)
    }
}
