package io.github.agadek.smartdiff.ui.review

import com.intellij.collaboration.ui.codereview.editor.CodeReviewCommentableEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorGutterControlsModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewInlayModel
import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.ToggleAction
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.DiffContents
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.OutlineView
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.ShowOnly
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.github.api.data.GHActor
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel.CommentItem
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel
import java.awt.Point
import javax.swing.JLabel
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/**
 * Comment marks in a real side-by-side diff, with a fake of the gutter model the GitHub and GitLab plugins put on the
 * editors of a pull request diff (outline/28), and with a fake editor model holding the GitHub plugin's real thread
 * inlays, read by the registered GitHub thread source (outline/29).
 */
class CommentMarksEditorTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = SmartDiffSettings.getInstance().state
        SmartDiffSettings.getInstance().labelLegendHintShown = true
        // The rows these tests read are the container tree's, whatever view an earlier test left.
        SmartDiffSettings.getInstance().outlineView = OutlineView.CONTAINER_TREE
        ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        ReviewCommentsAdapter.pluginsEnabledForTests = true
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            ReviewCommentsAdapter.pluginsEnabledForTests = null
            ApiGuard.resetForTests()
            savedSettings?.let(SmartDiffSettings.getInstance()::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 28 R2 R6 R7 marks follow the model as it appears, changes and goes`() {
        // outline/28-comment-marks R2, R6, R7: each poll stands for the 500 ms timer
        val (viewer, outline) = open()
        outline.pollComments()
        assertFalse("no review model, no marks", outline.showsCommentMarks)

        val model = FakeModel(setOf(1))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        outline.pollComments()
        assertTrue(outline.showsCommentMarks)
        assertEquals(1, marks(outline, "hello()"))
        assertEquals(0, marks(outline, "count()"))

        model.lines(setOf(1, 3))
        outline.pollComments()
        assertEquals(1, marks(outline, "count()"))

        model.lines(setOf(3))
        outline.pollComments()
        assertEquals("a hidden or resolved thread is not counted", 0, marks(outline, "hello()"))

        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, null)
        outline.pollComments()
        assertFalse(outline.showsCommentMarks)
        assertEquals(0, marks(outline, "count()"))
    }

    fun `test outline 28 R5 R8 R16 the accessible name and the status line say it, the row text does not`() {
        // outline/28-comment-marks R5, R8, R16
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(setOf(1, 3)))
        outline.pollComments()
        val item = row(outline, "hello()")
        assertTrue(accessibleName(outline, "hello()"), accessibleName(outline, "hello()").endsWith(", Review comments on 1 line"))
        assertFalse("the row's text has no mark", item.title.contains("Review"))
        assertTrue(outline.panel.statusLine.accessibleContext.accessibleName, outline.panel.statusLine.accessibleContext.accessibleName.contains("Comments on 2 lines"))
    }

    fun `test outline 28 R18 the setting off removes the marks without comparing again`() {
        // outline/28-comment-marks R1, R17, R18
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(setOf(1)))
        outline.pollComments()
        val shown = outline.state
        setCommentMarks(false)
        assertFalse(outline.showsCommentMarks)
        assertFalse(isVisible(viewerContext(viewer), NEXT))
        assertSame("no new comparison", shown, outline.state)
        setCommentMarks(true)
        assertEquals(1, marks(outline, "hello()"))
    }

    fun `test outline 28 R9 R11 next and previous step through the marked rows`() {
        // outline/28-comment-marks R9, R11
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(setOf(1, 3)))
        outline.pollComments()
        outline.panel.tree.clearSelection()
        perform(viewerContext(viewer), NEXT)
        assertSame(row(outline, "hello()"), outline.panel.selectedItem())
        perform(viewerContext(viewer), NEXT)
        assertSame("bye() has no mark", row(outline, "count()"), outline.panel.selectedItem())
        assertEquals("the commented line is brought into view", 3, viewer.editor2.caretModel.logicalPosition.line)
        perform(editorContext(viewer.editor1), NEXT)
        assertSame("it stays at the last one", row(outline, "count()"), outline.panel.selectedItem())
        perform(editorContext(viewer.editor2), PREVIOUS)
        assertSame(row(outline, "hello()"), outline.panel.selectedItem())
    }

    fun `test outline 28 R10 rows hidden by Hide Reviewed are skipped`() {
        // outline/28-comment-marks R10
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(setOf(1, 3)))
        outline.pollComments()
        outline.toggleReviewed(row(outline, "count()"))
        outline.setHideReviewed(true)
        outline.panel.tree.clearSelection()
        perform(viewerContext(viewer), NEXT)
        assertSame(row(outline, "hello()"), outline.panel.selectedItem())
        perform(viewerContext(viewer), NEXT)
        assertSame("the hidden row is skipped", row(outline, "hello()"), outline.panel.selectedItem())
    }

    fun `test outline 28 R12 R13 R15 show review threads toggles each commented line of the row`() {
        // outline/28-comment-marks R12, R13, R15
        val (viewer, outline) = open()
        val model = FakeModel(setOf(1, 3))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        outline.pollComments()
        select(outline, "hello()")
        assertTrue(isEnabled(viewerContext(viewer), SHOW))
        perform(viewerContext(viewer), SHOW)
        assertEquals(listOf(1), model.toggled)

        outline.panel.tree.clearSelection()
        viewer.editor2.caretModel.moveToOffset(viewer.editor2.document.getLineStartOffset(3) + 6)
        perform(editorContext(viewer.editor2), SHOW)
        assertEquals("from the editor, the caret's row", listOf(1, 3), model.toggled)

        val path = TreePath((node(outline, "hello()")).path)
        val bounds = outline.panel.tree.getPathBounds(path)!!
        assertSame(row(outline, "hello()"), outline.panel.commentMarkAt(Point(bounds.x + bounds.width - 3, bounds.y + bounds.height / 2)))
        assertNull("the row's title is not the mark", outline.panel.commentMarkAt(Point(bounds.x + 3, bounds.y + bounds.height / 2)))
    }

    fun `test outline 28 R14 R17 the actions are registered without shortcuts and hidden outside a review diff`() {
        // outline/28-comment-marks R14, R17
        val keymap = KeymapManager.getInstance().activeKeymap
        for (id in listOf(NEXT, PREVIOUS, SHOW)) {
            assertNotNull(ActionManager.getInstance().getAction(id))
            assertEquals("$id has no default shortcut", 0, keymap.getShortcuts(id).size)
        }
        val (viewer, outline) = open()
        outline.pollComments()
        for (id in listOf(NEXT, PREVIOUS, SHOW)) assertFalse(isVisible(viewerContext(viewer), id))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(emptySet()))
        outline.pollComments()
        assertTrue(isVisible(viewerContext(viewer), NEXT))
        assertFalse("no marked row", isEnabled(viewerContext(viewer), NEXT))
        ReviewCommentsAdapter.pluginsEnabledForTests = false
        outline.pollComments()
        assertFalse("without the GitHub and GitLab plugins they are hidden", isVisible(viewerContext(viewer), NEXT))
    }

    fun `test outline 29 R3 R6 R8 R12 marks count the threads and show the unresolved ones`() {
        // outline/29-review-thread-details R3, R4, R6, R7, R8, R12
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel())
        outline.pollComments()
        assertTrue(outline.showsThreadDetails)
        assertEquals(1, marks(outline, "hello()"))
        assertEquals("R4: the hidden resolved thread counts", 1, marks(outline, "bye()"))
        assertEquals(2, marks(outline, "count()"))
        assertTrue(drawn(outline, "hello()"), drawn(outline, "hello()").endsWith("  1"))
        assertTrue("R6: K/N while some are resolved", drawn(outline, "count()").endsWith("  1/2"))
        assertTrue("R7: N in grey when all are resolved", drawn(outline, "bye()").endsWith("  1"))
        assertTrue(accessibleName(outline, "count()"), accessibleName(outline, "count()").endsWith(", 2 review threads, 1 unresolved"))
        assertTrue(accessibleName(outline, "bye()"), accessibleName(outline, "bye()").endsWith(", 1 review thread, resolved"))
        assertTrue(accessibleName(outline, "hello()"), accessibleName(outline, "hello()").endsWith(", 1 review thread, unresolved"))
        val status = outline.panel.statusLine.accessibleContext.accessibleName
        assertTrue(status, status.contains("Comments on 2 lines, 2 unresolved"))
    }

    fun `test outline 29 R11 R23 marks follow resolving and replying without comparing again`() {
        // outline/29-review-thread-details R11, R23: each poll stands for the 500 ms timer
        val (viewer, outline) = open()
        val threads = listOf(FakeThread(1), FakeThread(3))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel(setOf(1, 3), threads))
        outline.pollComments()
        val shown = outline.state
        assertEquals(1, outline.panel.commentMarks().unresolved(row(outline, "hello()")))

        threads[0].resolved.value = true
        outline.pollComments()
        assertEquals("resolved", 0, outline.panel.commentMarks().unresolved(row(outline, "hello()")))
        assertTrue(accessibleName(outline, "hello()").endsWith(", 1 review thread, resolved"))

        threads[1].comments.value = threads[1].comments.value + comment("bo")
        outline.pollComments()
        assertEquals("answered", 1, outline.panel.commentMarks().rows.getValue(row(outline, "count()")).threads.single().replies)

        setThreadDetails(false)
        assertFalse(outline.showsThreadDetails)
        assertTrue("outline/28 marks", accessibleName(outline, "count()").endsWith(", Review comments on 1 line"))
        setThreadDetails(true)
        assertTrue(outline.showsThreadDetails)
        assertSame("no new comparison", shown, outline.state)
    }

    fun `test outline 29 R13 R14 R20 next and previous unresolved skip resolved rows`() {
        // outline/29-review-thread-details R13, R14, R20
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel())
        outline.pollComments()
        outline.panel.tree.clearSelection()
        perform(viewerContext(viewer), NEXT_UNRESOLVED)
        assertSame(row(outline, "hello()"), outline.panel.selectedItem())
        perform(viewerContext(viewer), NEXT_UNRESOLVED)
        assertSame("bye() has only a resolved thread", row(outline, "count()"), outline.panel.selectedItem())
        assertEquals("the unresolved thread's line is brought into view", 3, viewer.editor2.caretModel.logicalPosition.line)
        perform(editorContext(viewer.editor1), NEXT_UNRESOLVED)
        assertSame("it stays at the last one", row(outline, "count()"), outline.panel.selectedItem())
        perform(editorContext(viewer.editor2), PREVIOUS_UNRESOLVED)
        assertSame(row(outline, "hello()"), outline.panel.selectedItem())
        perform(editorContext(viewer.editor2), PREVIOUS_UNRESOLVED)
        assertSame("it stays at the first one", row(outline, "hello()"), outline.panel.selectedItem())
    }

    fun `test outline 29 R19 the actions are registered without shortcuts and hidden without details`() {
        // outline/29-review-thread-details R19
        val keymap = KeymapManager.getInstance().activeKeymap
        for (id in listOf(NEXT_UNRESOLVED, PREVIOUS_UNRESOLVED)) {
            assertNotNull(ActionManager.getInstance().getAction(id))
            assertEquals("$id has no default shortcut", 0, keymap.getShortcuts(id).size)
        }
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(setOf(1)))
        outline.pollComments()
        assertTrue("outline/28's actions are shown", isVisible(viewerContext(viewer), NEXT))
        assertFalse("a model without threads gives no details", isVisible(viewerContext(viewer), NEXT_UNRESOLVED))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel())
        outline.pollComments()
        assertTrue(isVisible(viewerContext(viewer), NEXT_UNRESOLVED))
        assertTrue(isEnabled(viewerContext(viewer), PREVIOUS_UNRESOLVED))
    }

    fun `test outline 29 R15 to R18 show only unresolved comments`() {
        // outline/29-review-thread-details R15, R16, R17, R18
        val settings = SmartDiffSettings.getInstance()
        val hiddenTypes = settings.hiddenChangeTypes
        val (viewer, outline) = open()
        val entry = { onlyUnresolvedEntry(outline) }
        assertFalse("R15: hidden outside a review diff", updated(entry()).isVisible)
        val threads = listOf(FakeThread(1), FakeThread(2, resolved = true), FakeThread(3))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel(setOf(1, 3), threads))
        outline.pollComments()
        assertTrue(updated(entry()).isVisible)
        assertFalse("R17: off in a new window", outline.onlyUnresolvedComments)

        entry().setSelected(TestActionEvent.createTestEvent(entry()), true)
        assertTrue(outline.onlyUnresolvedComments)
        assertEquals("R16: the container stays", listOf("class Greeter", "hello()", "count()"), titles(outline))
        val summary = (outline.state as OutlineState.Shown).summaryParts.joinToString(" · ") { it.text }
        assertTrue(summary, summary.contains("1 hidden"))
        assertEquals("R17: the shared filter is unchanged", hiddenTypes, settings.hiddenChangeTypes)
        assertFalse(settings.onlyReviewLater)

        threads[0].resolved.value = true
        threads[2].resolved.value = true
        outline.pollComments()
        assertEquals("R18", emptyList<String>(), titles(outline))
        assertEquals(OutlinePanel.NO_UNRESOLVED_COMMENTS, emptyTitle(outline))

        threads[2].resolved.value = false
        outline.pollComments()
        assertEquals("a reopened thread's row comes back", listOf("class Greeter", "count()"), titles(outline))

        val (_, another) = open()
        assertFalse("R17: a new diff window starts off", another.onlyUnresolvedComments)

        setThreadDetails(false)
        assertEquals("without details the flag hides nothing", listOf("class Greeter", "hello()", "bye()", "count()"), titles(outline))
    }

    fun `test outline 40 R5 the end-of-review panel offers the unresolved comment`() {
        // outline/40-end-of-review R2, R3, R5
        SmartDiffSettings.getInstance().endOfReviewPanel = true
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel(lines = setOf(3), threads = listOf(FakeThread(3))))
        outline.pollComments()
        assertTrue(outline.showsThreadDetails)
        select(outline, "hello()")
        repeat(3) { outline.markAndNext() }

        val shown = outline.panel.endOfReview
        assertNotNull("R2: every change is reviewed, so the panel shows", shown)
        assertEquals("R3", "All 3 changes reviewed", shown!!.accessibleContext.accessibleName)
        val texts = UIUtil.findComponentsOfType(shown, JLabel::class.java).map { it.text.trim() }
        assertTrue(texts.toString(), "1 unresolved comment:" in texts)
        assertEquals(listOf(OutlinePanel.GO_TO_FIRST, "Copy Structural Summary"), outline.panel.endOfReviewLinks.map { it.text })

        // R5: Go to First selects the row with the unresolved thread, as Next Unresolved Comment does.
        outline.panel.endOfReviewLinks.first().doClick()
        assertSame(row(outline, "count()"), outline.panel.selectedItem())
    }

    fun `test outline 29 R25 with show only review later both rules apply`() {
        // outline/29-review-thread-details R25
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel())
        outline.pollComments()
        outline.toggleLater(row(outline, "bye()"))
        outline.toggleLater(row(outline, "count()"))
        outline.setShowOnly(ShowOnly.REVIEW_LATER)
        outline.setOnlyUnresolvedComments(true)
        assertEquals("flagged and unresolved", listOf("class Greeter", "count()"), titles(outline))
        outline.toggleLater(row(outline, "count()"))
        assertEquals(emptyList<String>(), titles(outline))
        assertEquals(OutlinePanel.NO_UNRESOLVED_COMMENTS, emptyTitle(outline))
        outline.setShowOnly(ShowOnly.ALL)
        outline.setOnlyUnresolvedComments(false)
        outline.toggleLater(row(outline, "bye()"))
        outline.setShowOnly(ShowOnly.REVIEW_LATER)
        outline.setOnlyUnresolvedComments(true)
        assertEquals("no row flagged", emptyList<String>(), titles(outline))
        assertEquals("no flagged row still says it", OutlinePanel.NO_UNRESOLVED_COMMENTS, emptyTitle(outline))
    }

    fun `test outline 29 R22 a turned off guard falls back to line counts`() {
        // outline/29-review-thread-details R22, R24
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, threadsModel())
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREADS_GITHUB, NoClassDefFoundError("GHPREditorMappedComponentModel\$Thread"))
        outline.pollComments()
        assertTrue(outline.showsCommentMarks)
        assertFalse(outline.showsThreadDetails)
        assertEquals("the lines of outline/28", 1, marks(outline, "count()"))
        assertTrue(accessibleName(outline, "count()").endsWith(", Review comments on 1 line"))
        assertFalse(isVisible(viewerContext(viewer), NEXT_UNRESOLVED))
        assertTrue(isVisible(viewerContext(viewer), NEXT))
    }

    /** Changes the setting as the settings page's Apply does, which tells open outlines. */
    private fun setThreadDetails(on: Boolean) {
        SmartDiffSettings.getInstance().reviewThreadDetails = on
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Changes the setting as the settings page's Apply does, which tells open outlines. */
    private fun setCommentMarks(on: Boolean) {
        SmartDiffSettings.getInstance().reviewCommentMarks = on
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** hello() with an unresolved thread, bye() with a hidden resolved one, count() with one of each. */
    private fun threadsModel(
        lines: Set<Int> = setOf(1, 3),
        threads: List<FakeThread> = listOf(FakeThread(1), FakeThread(2, resolved = true), FakeThread(3), FakeThread(3, resolved = true)),
    ) = FakeThreadsModel(lines, threads)

    /** A GitHub thread, in the plugin's real inlay class, whose resolved state and comments the test changes. */
    private class FakeThread(line: Int, resolved: Boolean = false) {
        val resolved = MutableStateFlow(resolved)
        val comments = MutableStateFlow(listOf(comment("ana")))
        val inlay: CodeReviewInlayModel = ThreadInlayFakes.gitHubThread(
            fake(
                GHPRCompactReviewThreadViewModel::class.java,
                mapOf("getId" to "thread-${ids++}", "getComments" to comments, "isResolved" to this.resolved),
            ),
            line,
        )
    }

    /** The editor model both plugins put on a review editor: gutter controls and the threads' inlays (outline/29 details §1). */
    private class FakeThreadsModel(lines: Set<Int>, threads: List<FakeThread>) : CodeReviewEditorModel<CodeReviewInlayModel> {
        override val gutterControlsState = MutableStateFlow<CodeReviewEditorGutterControlsModel.ControlsState?>(GutterState(lines))
        override val inlays = MutableStateFlow<Collection<CodeReviewInlayModel>>(threads.map { it.inlay })
        override fun requestNewComment(lineIdx: Int) = Unit
        override fun toggleComments(lineIdx: Int) = Unit
    }

    private class GutterState(override val linesWithComments: Set<Int>) : CodeReviewEditorGutterControlsModel.ControlsState {
        override fun isLineCommentable(lineIdx: Int): Boolean = true
    }

    private class FakeModel(lines: Set<Int>) : CodeReviewEditorGutterControlsModel {
        val toggled = mutableListOf<Int>()
        override val gutterControlsState = MutableStateFlow<CodeReviewEditorGutterControlsModel.ControlsState?>(State(lines))
        override fun requestNewComment(lineIdx: Int) = Unit
        override fun toggleComments(lineIdx: Int) {
            toggled.add(lineIdx)
        }

        fun lines(lines: Set<Int>) {
            gutterControlsState.value = State(lines)
        }

        private class State(override val linesWithComments: Set<Int>) : CodeReviewEditorGutterControlsModel.ControlsState {
            override fun isLineCommentable(lineIdx: Int): Boolean = true
        }
    }

    private fun open(): Pair<TwosideTextDiffViewer, OutlineController> {
        val request = SimpleDiffRequest(
            "Greeter.java",
            DiffContents.vcsRevision(project, OLD, "/repo/Greeter.java"),
            DiffContents.vcsRevision(project, NEW, "/repo/Greeter.java"),
            "abc123",
            "def456",
        )
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        val viewer = created.last { it.first === request }.second as TwosideTextDiffViewer
        val outline = OutlineController.of(viewer) ?: error("no outline attached")
        PlatformTestUtil.waitWithEventsDispatching({ "no outline; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        return viewer to outline
    }

    private fun node(outline: OutlineController, title: String): DefaultMutableTreeNode {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return root.depthFirstEnumeration().asSequence().map { it as DefaultMutableTreeNode }
            .firstOrNull { (it.userObject as? OutlineItem)?.title?.contains(title) == true }
            ?: error("no row $title")
    }

    private fun row(outline: OutlineController, title: String): OutlineItem = node(outline, title).userObject as OutlineItem

    private fun marks(outline: OutlineController, title: String): Int = outline.panel.commentMarks().count(row(outline, title))

    /** The rows the tree shows, by their name, depth first. */
    private fun titles(outline: OutlineController): List<String> {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return root.preorderEnumeration().toList().map { it as DefaultMutableTreeNode }
            .mapNotNull { (it.userObject as? OutlineItem)?.title }
            .map { title -> listOf("hello()", "bye()", "count()").firstOrNull { title.contains(it) } ?: title }
    }

    /** The row's text as the renderer draws it, comment mark included. */
    private fun drawn(outline: OutlineController, title: String): String {
        val tree = outline.panel.tree
        val node = node(outline, title)
        val row = tree.getRowForPath(TreePath(node.path))
        val component = tree.cellRenderer.getTreeCellRendererComponent(tree, node, false, false, node.isLeaf, row, false)
        return (component as SimpleColoredComponent).getCharSequence(false).toString()
    }

    /** The first line of the empty outline's text; what the filter hides follows it (outline/52 R2). */
    private fun emptyTitle(outline: OutlineController): String =
        (outline.panel.tree.emptyText.wrappedFragmentsIterable.first() as SimpleColoredComponent).getCharSequence(false).toString()

    private fun onlyUnresolvedEntry(outline: OutlineController): ToggleAction {
        val filter = outline.panel.classicToolbar.actionGroup.getChildren(null)
            .single { it.templatePresentation.text == OutlinePanel.FILTER } as DefaultActionGroup
        return filter.getChildren(null).single { it.templatePresentation.text == OutlinePanel.ONLY_UNRESOLVED_COMMENTS } as ToggleAction
    }

    private fun updated(action: ToggleAction) = TestActionEvent.createTestEvent(action).also(action::update).presentation

    private fun select(outline: OutlineController, title: String) {
        val path = TreePath(node(outline, title).path)
        outline.panel.tree.selectionPath = path
        assertSame(row(outline, title), outline.panel.selectedItem())
    }

    private fun accessibleName(outline: OutlineController, title: String): String {
        val tree = outline.panel.tree
        val node = node(outline, title)
        val row = tree.getRowForPath(TreePath(node.path))
        val component = tree.cellRenderer.getTreeCellRendererComponent(tree, node, false, false, node.isLeaf, row, false)
        return component.accessibleContext.accessibleName
    }

    private fun viewerContext(viewer: TwosideTextDiffViewer): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(DiffDataKeys.DIFF_VIEWER, viewer).build()

    private fun editorContext(editor: Editor): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(CommonDataKeys.EDITOR, editor).build()

    private fun updated(context: DataContext, id: String) = ActionManager.getInstance().getAction(id).let { action ->
        TestActionEvent.createTestEvent(action, context).also(action::update).presentation
    }

    private fun isVisible(context: DataContext, id: String) = updated(context, id).isVisible

    private fun isEnabled(context: DataContext, id: String) = updated(context, id).isEnabled

    private fun perform(context: DataContext, id: String) {
        val action = ActionManager.getInstance().getAction(id)
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
    }

    companion object {
        const val NEXT = "SmartDiff.NextCommentedChange"
        const val PREVIOUS = "SmartDiff.PreviousCommentedChange"
        const val SHOW = "SmartDiff.ShowReviewThreads"
        const val NEXT_UNRESOLVED = "SmartDiff.NextUnresolvedComment"
        const val PREVIOUS_UNRESOLVED = "SmartDiff.PreviousUnresolvedComment"

        private var ids = 0

        fun comment(login: String): CommentItem = CommentItem.Comment(
            fake(
                GHPRReviewThreadCommentViewModel::class.java,
                mapOf("getAuthor" to fake(GHActor::class.java, mapOf("getLogin" to login)), "isPending" to MutableStateFlow(false), "getBodyVm" to null),
            ),
        )

        const val OLD = "class Greeter {\n    String hello() { return \"hi\"; }\n    String bye() { return \"bye\"; }\n    int count() { return 1; }\n}\n"
        const val NEW = "class Greeter {\n    String hello() { return \"hello\"; }\n    String bye() { return \"ciao\"; }\n    int count() { return 2; }\n}\n"
    }
}
