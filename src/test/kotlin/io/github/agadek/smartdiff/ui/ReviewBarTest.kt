package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.chains.SimpleDiffRequestChain
import com.intellij.diff.impl.CacheDiffRequestChainProcessor
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.ide.highlighter.JavaFileType
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.HyperlinkLabel
import com.intellij.util.ui.UIUtil
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.changes.ChangeSets
import io.github.agadek.smartdiff.ui.changes.ChangesSummaryService
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService
import io.github.agadek.smartdiff.ui.changes.ReviewSummaryNode
import io.github.agadek.smartdiff.ui.changes.ReviewTreeFixtures
import io.github.agadek.smartdiff.ui.changes.ReviewTreeSummaries
import io.github.agadek.smartdiff.ui.changes.ReviewedTreeMarks
import io.github.agadek.smartdiff.ui.changes.TestAdapter
import io.github.agadek.smartdiff.ui.changes.TestReviewTree
import io.github.agadek.smartdiff.ui.changes.ViewedFilesSync
import java.awt.BorderLayout
import java.awt.Component
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel

/**
 * The review bar above a viewer without an outline (outline/60). The diff window is a `CacheDiffRequestChainProcessor`
 * forced to a viewer of its own that, like Markdown Review's rendered viewer, is no IDE text viewer and has a notice at
 * the top of its border layout. Its files are the changes of a review tree, so they belong to the tree's change set.
 */
class ReviewBarTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)
    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()

    override fun setUp() {
        super.setUp()
        com.intellij.ide.impl.HeadlessDataManager.fallbackToProductionDataManager(testRootDisposable)
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        service.waitForSummaries()
        service.clear()
        ChangeSets.getInstance(project).reset()
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
            ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 60 R1 R2 R3 R15 the bar shows above a viewer without an outline`() {
        // outline/60-review-bar R1, R2, R3, R15
        val review = Review("Cart.java", "Order.java", "Tax.java")
        val window = review.window()
        val viewer = window.rendered(0)
        val bar = bar(viewer)
        assertTrue(bar.isVisible)
        assertEquals("File 1 of 3 · ${ReviewBar.NO_OUTLINE}", bar.text())
        assertEquals(listOf(ReviewBar.MARK_AND_NEXT, ReviewBar.SKIP), links(bar))
        assertTrue("the viewer's own notice stays, under the bar", UIUtil.isAncestor(viewer.component, viewer.notice))
        assertTrue("the page stays", UIUtil.isAncestor(viewer.component, viewer.page))
    }

    fun `test outline 60 R5 R6 R10 Mark File Reviewed and Next marks the file and opens the next one`() {
        // outline/60-review-bar R5, R6, R10
        val review = Review("Cart.java", "Order.java", "Tax.java")
        val window = review.window()
        click(bar(window.viewer(0)), ReviewBar.MARK_AND_NEXT)
        val second = bar(window.viewer(1))
        settle()
        assertEquals("the tree counts the first file reviewed", review.markable(0), review.reviewed(0))
        assertEquals(0, review.reviewed(1))
        val perFile = review.markable(0)
        assertEquals("File 2 of 3 · $perFile/${3 * perFile} reviewed in all · ${ReviewBar.NO_OUTLINE}", second.text())

        // R10: a mark made in the tree updates the open bar.
        ReviewedTreeMarks.mark(project, listOf(ReviewedTreeMarks.targetOf(review.rows()[1])!!))
        settle()
        assertEquals("File 2 of 3 · ${2 * perFile}/${3 * perFile} reviewed in all · ${ReviewBar.ALL_REVIEWED}", second.text())
    }

    fun `test outline 60 R4 R7 Skip File marks nothing, and the last file only marks`() {
        // outline/60-review-bar R4, R7
        val review = Review("Cart.java", "Order.java", "Tax.java")
        val window = review.window()
        click(bar(window.viewer(0)), ReviewBar.SKIP)
        click(bar(window.viewer(1)), ReviewBar.SKIP)
        val last = bar(window.viewer(2))
        settle()
        assertEquals(0, review.reviewed(0) + review.reviewed(1))
        assertEquals(listOf(ReviewBar.MARK), links(last))

        val first = Review("Cart.java", "Order.java").window()
        val bar = bar(first.viewer(0))
        assertEquals(listOf(ReviewBar.MARK_AND_NEXT, ReviewBar.SKIP), links(bar))
        // R10: the open bar follows the setting, as the settings page's Apply tells it.
        settings.reviewAcrossFiles = false
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertEquals("with review across files off", listOf(ReviewBar.MARK), links(bar))
    }

    fun `test outline 60 R8 R9 a reviewed file offers Next File and Unmark Reviewed`() {
        // outline/60-review-bar R8, R9
        val review = Review("Cart.java", "Order.java")
        ReviewedTreeMarks.mark(project, listOf(ReviewedTreeMarks.targetOf(review.rows()[0])!!))
        settle()
        val bar = bar(review.window().viewer(0))
        settle()
        assertTrue(bar.text().endsWith(ReviewBar.ALL_REVIEWED))
        assertEquals(listOf(ReviewBar.NEXT, ReviewBar.UNMARK), links(bar))
        click(bar, ReviewBar.UNMARK)
        settle()
        assertEquals(0, review.reviewed(0))
        assertEquals(listOf(ReviewBar.MARK_AND_NEXT, ReviewBar.SKIP), links(bar))
    }

    fun `test outline 60 R11 Mark Reviewed and Next in the viewer marks the file and goes on`() {
        // outline/60-review-bar R11
        val review = Review("Cart.java", "Order.java")
        val window = review.window()
        val viewer = window.viewer(0)
        val action = ActionManager.getInstance().getAction("SmartDiff.MarkReviewedAndNext")
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(DiffDataKeys.DIFF_VIEWER, viewer)
            .add(DiffDataKeys.DIFF_CONTEXT, window.processor.context)
            .build()
        val event = TestActionEvent.createTestEvent(action, context)
        action.update(event)
        assertTrue(event.presentation.isEnabledAndVisible)
        action.actionPerformed(event)
        window.viewer(1)
        settle()
        assertEquals(review.markable(0), review.reviewed(0))
    }

    fun `test outline 60 R12 R13 a reviewed file with the bar is passed`() {
        // outline/60-review-bar R12, R13
        val review = Review("Cart.java", "Order.java", "Tax.java")
        ReviewedTreeMarks.mark(project, listOf(ReviewedTreeMarks.targetOf(review.rows()[1])!!))
        settle()
        val window = review.window()
        click(bar(window.viewer(0)), ReviewBar.MARK_AND_NEXT)
        val third = bar(window.viewer(2))
        settle()
        assertTrue(third.text(), third.text().startsWith("Passed 1 reviewed file · File 3 of 3"))
    }

    fun `test outline 60 R1 R14 no bar with the setting off, in a text viewer, or outside a change set`() {
        // outline/60-review-bar R1, R14
        val review = Review("Cart.java", "Order.java")
        settings.reviewNavigation = false
        val off = bar(review.window().viewer(0))
        off.render()
        assertFalse("hidden with review navigation off", off.isVisible)
        settings.reviewNavigation = true
        off.render()
        assertTrue(off.isVisible)

        val text = review.window(rendered = false).viewer(0)
        assertNull("an IDE text viewer gets no bar", ReviewBar.of(text))

        val alone = Review("Basket.java", "Invoice.java", inTree = false).window().viewer(0)
        assertFalse("a file of no change set", bar(alone).isVisible)
    }

    fun `test outline 60 R11 asking whether the file has a change to mark does not total the change set`() {
        // outline/60-review-bar R11: the action's update runs on the event dispatch thread at every update.
        val review = Review("Cart.java", "Order.java")
        val index = review.rows()[0].review!!.index!!
        val state = ReviewBar.State(0, { error("the totals are not needed") }, index, emptySet(), index.fileKey!!)
        assertEquals(index.markable.size, state.unreviewed.size)
        assertEquals(index.fileKey, state.markKey)
    }

    /** A review tree of [names] and a diff window over the same changes. */
    private inner class Review(vararg names: String, inTree: Boolean = true) {
        val changes = names.map { name ->
            val file = VcsUtil.getFilePath("${project.basePath}/src/$name", false)
            Change(SimpleContentRevision(ReviewTreeFixtures.OLD, file, "1"), SimpleContentRevision(ReviewTreeFixtures.NEW, file, "2"))
        }
        val tree = TestReviewTree(project)

        init {
            if (inTree) {
                ReviewTreeSummaries(project, tree, TestAdapter(), testRootDisposable)
                tree.showChanges(changes)
                service.waitForSummaries()
                tree.rebuildTree()
                settle()
            }
        }

        fun rows(): List<ReviewSummaryNode> = ViewedFilesSync.rowsOf(tree.root)

        fun markable(at: Int): Int = rows()[at].review!!.index!!.markable.size

        fun reviewed(at: Int): Int {
            val index = rows()[at].review!!.index!!
            return index.reviewed(ReviewedMarks.getInstance(project).marksFor(index.fileKey!!)).size
        }

        fun window(rendered: Boolean = true): Window {
            val requests = changes.map { change ->
                val factory = DiffContentFactory.getInstance()
                SimpleDiffRequest(
                    change.afterRevision!!.file.name,
                    factory.create(project, ReviewTreeFixtures.OLD, JavaFileType.INSTANCE),
                    factory.create(project, ReviewTreeFixtures.NEW, JavaFileType.INSTANCE),
                    "1",
                    "2",
                ).also { it.putUserData(CrossFileMoveService.changeKey()!!, change) }
            }
            return Window(requests, rendered)
        }
    }

    private inner class Window(val requests: List<SimpleDiffRequest>, rendered: Boolean) {
        val processor = CacheDiffRequestChainProcessor(
            project,
            SimpleDiffRequestChain(requests).also { if (rendered) it.putUserData(DiffUserDataKeysEx.FORCE_DIFF_TOOL, RenderedTool) },
        ).also {
            Disposer.register(testRootDisposable, it)
            it.updateRequest()
        }

        /** The viewer of the [at]th file, once the window shows it. */
        fun viewer(at: Int): FrameDiffTool.DiffViewer {
            val request = requests[at]
            PlatformTestUtil.waitWithEventsDispatching("${request.title} was not shown", { created.any { it.first === request } }, 10)
            return created.last { it.first === request }.second
        }

        fun rendered(at: Int): RenderedViewer = viewer(at) as RenderedViewer
    }

    private fun bar(viewer: FrameDiffTool.DiffViewer): ReviewBar = ReviewBar.of(viewer) ?: error("no review bar")

    private fun links(bar: ReviewBar): List<String> {
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        return UIUtil.findComponentsOfType(bar, HyperlinkLabel::class.java).filter { (it as Component).isVisible }.map { it.text }
    }

    private fun click(bar: ReviewBar, link: String) {
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        UIUtil.findComponentsOfType(bar, HyperlinkLabel::class.java).single { it.text == link }.doClick()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    private fun settle() {
        service.waitForSummaries()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    /** A viewer that, like Markdown Review's rendered one, is no IDE text viewer and has a notice above its page. */
    class RenderedViewer : FrameDiffTool.DiffViewer {
        val notice = JLabel("notice")
        val page = JLabel("page")
        private val root = JPanel(BorderLayout()).apply {
            add(notice, BorderLayout.NORTH)
            add(page, BorderLayout.CENTER)
        }

        override fun getComponent(): JComponent = root
        override fun getPreferredFocusedComponent(): JComponent = root
        override fun init(): FrameDiffTool.ToolbarComponents = FrameDiffTool.ToolbarComponents()
        override fun dispose() {}
    }

    private object RenderedTool : FrameDiffTool {
        override fun getName(): String = "Rendered (test)"
        override fun canShow(context: DiffContext, request: DiffRequest): Boolean = true
        override fun createComponent(context: DiffContext, request: DiffRequest): FrameDiffTool.DiffViewer = RenderedViewer()
    }
}
