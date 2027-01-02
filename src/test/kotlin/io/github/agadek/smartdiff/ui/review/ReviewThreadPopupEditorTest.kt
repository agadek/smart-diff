package io.github.agadek.smartdiff.ui.review

import com.intellij.collaboration.ui.codereview.editor.CodeReviewCommentableEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorGutterControlsModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewInlayModel
import com.intellij.collaboration.util.Hideable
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
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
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
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.OutlineView
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.github.api.data.GHActor
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel.CommentItem
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel
import java.awt.Point
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.KeyStroke
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/**
 * The thread popup in a real side-by-side diff, with the GitHub plugin's real thread inlays around fake view models
 * whose writing members record their calls (outline/64). The popup is built but not shown: the controller's shower is
 * replaced, so the tests read and press what the popup holds.
 */
class ReviewThreadPopupEditorTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = SmartDiffSettings.getInstance().state
        SmartDiffSettings.getInstance().labelLegendHintShown = true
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

    fun `test outline 64 R1 R20 a click on the mark opens the popup only with thread details`() {
        // outline/64-reply-and-resolve-review-threads R1, R20
        val (viewer, outline) = open()
        val gutter = GutterOnly(setOf(3))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, gutter)
        outline.pollComments()
        assertFalse(outline.showsThreadDetails)
        click(outline, "count()", clicks = 1)
        assertNull("R20: without details a click opens nothing", outline.openThreadPopup)
        click(outline, "count()", clicks = 2)
        assertEquals("outline/28 R13: the double-click still shows the threads", listOf(3), gutter.toggled)

        val threads = listOf(FakeThread(3), FakeThread(3, resolved = true))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), threads))
        outline.pollComments()
        click(outline, "count()", clicks = 1)
        val popup = outline.openThreadPopup
        assertNotNull("R1", popup)
        assertSame("R1: the click selects the row", row(outline, "count()"), outline.panel.selectedItem())
        assertTrue(popup!!.model.title, popup.model.title.endsWith("· 1 unresolved"))
    }

    fun `test outline 64 R2 R3 the action opens the popup from the outline and either editor`() {
        // outline/64-reply-and-resolve-review-threads R2, R3
        val (viewer, outline) = open()
        assertFalse("R3: hidden outside a review diff", isVisible(viewerContext(viewer)))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(1, 3), listOf(FakeThread(1), FakeThread(3))))
        outline.pollComments()
        assertTrue(isVisible(viewerContext(viewer)))
        KeymapManager.getInstance().activeKeymap.let { assertEquals("R3: no default shortcut", 0, it.getShortcuts(ACTION).size) }

        select(outline, "hello()")
        perform(viewerContext(viewer))
        assertTrue("R2: the selected row", outline.openThreadPopup!!.model.title.contains("hello()"))

        outline.panel.clearSelection()
        viewer.editor2.caretModel.moveToOffset(viewer.editor2.document.getLineStartOffset(3) + 8)
        perform(editorContext(viewer.editor2))
        assertTrue("R2: the row at the caret", outline.openThreadPopup!!.model.title.contains("count()"))
    }

    fun `test outline 64 R8 R9 R10 resolve and reopen follow the view model within one poll`() {
        // outline/64-reply-and-resolve-review-threads R8, R9, R10
        val (viewer, outline) = open()
        val thread = FakeThread(3)
        val stuck = FakeThread(3, changes = false)
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(thread, stuck)))
        outline.pollComments()
        val popup = openPopup(outline, "count()")
        assertEquals(2, outline.panel.commentMarks().unresolved(row(outline, "count()")))

        press(popup, thread, "Resolve")
        assertEquals("R8", listOf("changeResolvedState"), thread.calls)
        assertTrue(thread.resolved.value)
        assertEquals("R9: the popup shows it", "Reopen", entry(popup, thread).state!!.label)
        assertEquals("R9: the mark shows it", 1, outline.panel.commentMarks().unresolved(row(outline, "count()")))

        press(popup, stuck, "Resolve")
        assertEquals("R10: the plugin dropped the change", "Resolve", entry(popup, stuck).state!!.label)

        press(popup, thread, "Reopen")
        assertFalse(thread.resolved.value)
        assertEquals("Resolve", entry(popup, thread).state!!.label)
    }

    fun `test outline 64 R12 reply shows a thread hidden with its gutter icon, scrolls to it and starts the plugin's reply`() {
        // outline/64-reply-and-resolve-review-threads R12
        val (viewer, outline) = open()
        val hidden = FakeThread(3)
        val other = FakeThread(3)
        (hidden.inlay as Hideable).setHidden(true)
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(hidden, other)))
        outline.pollComments()
        val popup = openPopup(outline, "count()")
        assertEquals(ReviewThreadVisibility.HIDDEN_BY_TOGGLE, entry(popup, hidden).thread.visibility)
        press(popup, hidden, "Reply")
        assertNull("the popup closes", outline.openThreadPopup)
        assertFalse("the thread is shown", (hidden.inlay as Hideable).hiddenState.value)
        assertTrue("the line's other thread stays shown", other.inlay.isVisible.value)
        assertEquals(listOf("startWritingReply"), hidden.calls)
    }

    fun `test outline 64 R24 reply is disabled on a thread the view option hides`() {
        // outline/64-reply-and-resolve-review-threads R24
        val (viewer, outline) = open()
        val byView = FakeThread(3)
        val both = FakeThread(3)
        byView.view.value = false
        both.view.value = false
        (both.inlay as Hideable).setHidden(true)
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(byView, both)))
        outline.pollComments()
        val popup = openPopup(outline, "count()")
        val reply = entry(popup, byView).reply!!
        assertFalse(reply.enabled)
        assertEquals(ReviewThreadPopupModel.HIDDEN_BY_VIEW, reply.tooltip)

        assertTrue("hidden both ways reads as hidden with the icon", entry(popup, both).reply!!.enabled)
        press(popup, both, "Reply")
        assertSame("the popup stays open", popup, outline.openThreadPopup)
        assertTrue("the thread is hidden again", (both.inlay as Hideable).hiddenState.value)
        assertFalse(entry(popup, both).reply!!.enabled)
        assertEquals(emptyList<String>(), both.calls)

        both.view.value = true
        outline.pollComments()
        val again = openPopup(outline, "count()")
        assertTrue("the next popup tries again once the option shows it", entry(again, both).reply!!.enabled)
        press(again, both, "Reply")
        assertEquals(listOf("startWritingReply"), both.calls)
    }

    fun `test outline 64 R14 next unresolved starts from the popup's row and shows the next row's threads`() {
        // outline/64-reply-and-resolve-review-threads R14
        val (viewer, outline) = open()
        val threads = listOf(FakeThread(1), FakeThread(2, resolved = true), FakeThread(2), FakeThread(3))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(1, 2, 3), threads))
        outline.pollComments()
        val popup = openPopup(outline, "hello()")
        assertTrue(popup.model.hasNext)
        // The selection moves to the last row, as after opening the popup from an editor's caret; the popup's own row
        // is still where "Next Unresolved" starts.
        select(outline, "count()")
        nextLink(popup).doClick()
        assertSame(row(outline, "bye()"), outline.panel.selectedItem())
        assertTrue(popup.model.title.contains("bye()"))
        threads[2].resolved.value = true
        outline.pollComments()
        nextLink(popup).doClick()
        assertSame("the next row with an unresolved thread", row(outline, "count()"), outline.panel.selectedItem())
        assertTrue(popup.model.title.contains("count()"))
        assertFalse("nothing after the last one", popup.model.hasNext)
    }

    fun `test outline 64 R15 up and down move between threads, tab between buttons and escape closes`() {
        // outline/64-reply-and-resolve-review-threads R15
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(FakeThread(3), FakeThread(3))))
        outline.pollComments()
        val popup = openPopup(outline, "count()")
        for (key in listOf(KeyEvent.VK_UP, KeyEvent.VK_DOWN)) {
            val panel = popup.entryPanels.first()
            val name = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke(key, 0))
            assertNotNull("a binding for $key", panel.actionMap.get(name))
        }
        assertTrue("each thread can take the focus", popup.entryPanels.all { it.isFocusable })

        // Tab follows Swing's focus order, which is the order of the buttons in the thread's panel.
        val first = popup.entryPanels.first()
        val (state, reply) = popup.buttons.first()
        assertEquals(listOf("Resolve", "Reply"), listOf(state.text, reply.text))
        assertTrue("both buttons take the focus", state.isFocusable && reply.isFocusable)
        assertEquals("Tab goes from the state button to Reply", listOf(state, reply), UIUtil.findComponentsOfType(first, JButton::class.java))

        val escape = popup.component.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0))
        assertNotNull("a binding for Escape", escape)
        popup.component.actionMap.get(escape).actionPerformed(ActionEvent(first, ActionEvent.ACTION_PERFORMED, null))
        assertNull("Escape closes the popup", outline.openThreadPopup)
    }

    fun `test outline 64 R17 the popup closes with the file and when its threads are gone`() {
        // outline/64-reply-and-resolve-review-threads R17
        val (viewer, outline) = open()
        val model = FakeThreadsModel(setOf(3), listOf(FakeThread(3)))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        outline.pollComments()
        openPopup(outline, "count()")
        model.inlays.value = emptyList()
        outline.pollComments()
        assertNull("no threads left", outline.openThreadPopup)

        model.inlays.value = listOf(FakeThread(3).inlay)
        outline.pollComments()
        openPopup(outline, "count()")
        Disposer.dispose(outline)
        assertNull("the diff closed", outline.openThreadPopup)
    }

    fun `test outline 64 R18 R25 the popup stays when the filter hides its row, in its order`() {
        // outline/64-reply-and-resolve-review-threads R18, R25
        val (viewer, outline) = open()
        val first = FakeThread(3)
        val second = FakeThread(3, resolved = true)
        val model = FakeThreadsModel(setOf(3), listOf(first, second))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        outline.pollComments()
        outline.setOnlyUnresolvedComments(true)
        val popup = openPopup(outline, "count()")
        val order = popup.model.order
        press(popup, first, "Resolve")
        assertFalse("R18: the filter hides the row", titles(outline).contains("count()"))
        assertSame("R18: the popup stays", popup, outline.openThreadPopup)
        assertTrue(popup.model.title.endsWith("all resolved"))
        assertEquals("R25: the resolved thread keeps its place", order, popup.model.order)

        val third = FakeThread(3)
        model.inlays.value = listOf(first.inlay, second.inlay, third.inlay)
        outline.pollComments()
        assertEquals("R25: a new thread goes last", order + entry(popup, third).key, popup.model.order)
    }

    fun `test outline 64 R19 without the writing members the popup has no buttons`() {
        // outline/64-reply-and-resolve-review-threads R19
        val (viewer, outline) = open()
        ApiGuard.turnOff(GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB, NoSuchMethodError("changeResolvedState"))
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(FakeThread(3))))
        outline.pollComments()
        assertTrue("the details stay", outline.showsThreadDetails)
        val popup = openPopup(outline, "count()")
        assertEquals(ReviewThreadPopupModel.NO_ACTIONS, popup.model.message)
        assertTrue(popup.buttons.all { it.isEmpty() })
    }

    fun `test outline 64 R21 the popup opens from the refactorings view`() {
        // outline/64-reply-and-resolve-review-threads R21
        SmartDiffSettings.getInstance().outlineView = OutlineView.REFACTORINGS
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(FakeThread(3))))
        outline.pollComments()
        click(outline, "count()", clicks = 1)
        assertNotNull(outline.openThreadPopup)
    }

    fun `test outline 64 R22 the rows are the same with the popup open`() {
        // outline/64-reply-and-resolve-review-threads R22
        val (viewer, outline) = open()
        viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeThreadsModel(setOf(3), listOf(FakeThread(3))))
        outline.pollComments()
        val before = titles(outline).map { drawn(outline, it) }
        openPopup(outline, "count()")
        assertEquals(before, titles(outline).map { drawn(outline, it) })
    }

    /** A GitHub thread in the plugin's real inlay class, whose resolve and reply calls the test reads. */
    private class FakeThread(line: Int, resolved: Boolean = false, changes: Boolean = true) {
        val resolved = MutableStateFlow(resolved)
        val view = MutableStateFlow(true)
        val calls = mutableListOf<String>()
        val author = "reviewer-${ids++}"
        val vm: GHPRCompactReviewThreadViewModel = fake(
            GHPRCompactReviewThreadViewModel::class.java,
            mapOf(
                "getId" to "thread-$author",
                "getComments" to MutableStateFlow(listOf(comment(author))),
                "isResolved" to this.resolved,
                "getCanChangeResolvedState" to MutableStateFlow(true),
                "isBusy" to MutableStateFlow(false),
                "getCanCreateReplies" to MutableStateFlow(true),
                "changeResolvedState" to FakeCall {
                    calls += "changeResolvedState"
                    if (changes) this.resolved.value = !this.resolved.value
                },
                "startWritingReply" to FakeCall { calls += "startWritingReply" },
            ),
        )
        val inlay: CodeReviewInlayModel = ThreadInlayFakes.gitHubThread(vm, line, view)
    }

    private class FakeThreadsModel(lines: Set<Int>, threads: List<FakeThread>) : CodeReviewEditorModel<CodeReviewInlayModel> {
        override val gutterControlsState = MutableStateFlow<CodeReviewEditorGutterControlsModel.ControlsState?>(GutterState(lines))
        override val inlays = MutableStateFlow<Collection<CodeReviewInlayModel>>(threads.map { it.inlay })
        override fun requestNewComment(lineIdx: Int) = Unit
        override fun toggleComments(lineIdx: Int) = Unit
    }

    private class GutterOnly(lines: Set<Int>) : CodeReviewEditorGutterControlsModel {
        val toggled = mutableListOf<Int>()
        override val gutterControlsState = MutableStateFlow<CodeReviewEditorGutterControlsModel.ControlsState?>(GutterState(lines))
        override fun requestNewComment(lineIdx: Int) = Unit
        override fun toggleComments(lineIdx: Int) {
            toggled += lineIdx
        }
    }

    private class GutterState(override val linesWithComments: Set<Int>) : CodeReviewEditorGutterControlsModel.ControlsState {
        override fun isLineCommentable(lineIdx: Int): Boolean = true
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
        // The popup is built and kept, but never put on the screen.
        outline.threadPopupShower = { _, _ -> }
        return viewer to outline
    }

    private fun openPopup(outline: OutlineController, title: String): ReviewThreadPopup {
        outline.showThreadPopup(row(outline, title), outline.panel.markPoint(row(outline, title))!!)
        return outline.openThreadPopup ?: error("no popup for $title")
    }

    /** The popup's entry of [thread], by its author, which each fake thread has of its own. */
    private fun entry(popup: ReviewThreadPopup, thread: FakeThread): ReviewThreadPopupModel.Entry =
        popup.model.entries.single { it.thread.author == thread.author }

    /** Presses the button labelled [label] of [thread]'s entry, as a click does. */
    private fun press(popup: ReviewThreadPopup, thread: FakeThread, label: String) {
        val index = popup.model.entries.indexOf(entry(popup, thread))
        popup.buttons[index].single { it.text == label }.doClick()
    }

    private fun nextLink(popup: ReviewThreadPopup): com.intellij.ui.components.ActionLink =
        com.intellij.util.ui.UIUtil.findComponentsOfType(popup.component, com.intellij.ui.components.ActionLink::class.java)
            .single { it.text == ReviewThreadPopup.NEXT_UNRESOLVED }

    /** Sends [clicks] left clicks to the comment mark of the row named [title]. */
    private fun click(outline: OutlineController, title: String, clicks: Int) {
        val tree = outline.panel.tree
        tree.setSize(800, 400)
        tree.doLayout()
        val bounds = tree.getPathBounds(TreePath(node(outline, title).path)) ?: error("row $title not shown")
        val y = bounds.y + bounds.height / 2
        val x = (bounds.x until bounds.x + bounds.width).firstOrNull { outline.panel.commentMarkAt(Point(it, y)) != null }
            ?: error("no comment mark on $title")
        // The tree's Swing UI throws HeadlessException on a press in a headless JVM, as on CI, so the clicks go only to
        // the outline's own listeners and the platform's click listener, which double-click detection uses.
        val listeners = tree.mouseListeners.filter {
            it.javaClass.name.startsWith("io.github.agadek.") || it.javaClass.name.startsWith("com.intellij.ui.ClickListener")
        }
        for (count in 1..clicks) {
            val time = System.currentTimeMillis()
            fun event(id: Int) = MouseEvent(tree, id, time, 0, x, y, count, false, MouseEvent.BUTTON1)
            listeners.forEach { it.mousePressed(event(MouseEvent.MOUSE_PRESSED)) }
            listeners.forEach { it.mouseReleased(event(MouseEvent.MOUSE_RELEASED)) }
            listeners.forEach { it.mouseClicked(event(MouseEvent.MOUSE_CLICKED)) }
        }
    }

    private fun node(outline: OutlineController, title: String): DefaultMutableTreeNode {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return root.depthFirstEnumeration().asSequence().map { it as DefaultMutableTreeNode }
            .firstOrNull { (it.userObject as? OutlineItem)?.title?.contains(title) == true }
            ?: error("no row $title")
    }

    private fun row(outline: OutlineController, title: String): OutlineItem = node(outline, title).userObject as OutlineItem

    private fun titles(outline: OutlineController): List<String> {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return root.preorderEnumeration().toList().map { it as DefaultMutableTreeNode }
            .mapNotNull { (it.userObject as? OutlineItem)?.title }
            .map { title -> listOf("hello()", "bye()", "count()").firstOrNull { title.contains(it) } ?: title }
    }

    private fun drawn(outline: OutlineController, title: String): String {
        val tree = outline.panel.tree
        val node = node(outline, title)
        val row = tree.getRowForPath(TreePath(node.path))
        val component = tree.cellRenderer.getTreeCellRendererComponent(tree, node, false, false, node.isLeaf, row, false)
        return (component as SimpleColoredComponent).getCharSequence(false).toString()
    }

    private fun select(outline: OutlineController, title: String) {
        outline.panel.tree.selectionPath = TreePath(node(outline, title).path)
    }

    private fun viewerContext(viewer: TwosideTextDiffViewer): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(DiffDataKeys.DIFF_VIEWER, viewer).build()

    private fun editorContext(editor: com.intellij.openapi.editor.Editor): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(CommonDataKeys.EDITOR, editor).build()

    private fun isVisible(context: DataContext): Boolean = ActionManager.getInstance().getAction(ACTION).let { action ->
        TestActionEvent.createTestEvent(action, context).also(action::update).presentation.isVisible
    }

    private fun perform(context: DataContext) {
        val action = ActionManager.getInstance().getAction(ACTION)
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
    }

    companion object {
        const val ACTION = OutlinePanel.REPLY_OR_RESOLVE_ACTION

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
