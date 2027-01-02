package io.github.agadek.smartdiff.ui.review

import com.intellij.collaboration.ui.codereview.editor.CodeReviewCommentableEditorModel
import com.intellij.collaboration.ui.codereview.editor.CodeReviewEditorGutterControlsModel
import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.util.LineRange
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.KeyboardShortcut
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.ui.DiffContents
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlinePanel
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.swing.KeyStroke
import javax.swing.tree.DefaultMutableTreeNode

/**
 * "Comment on This Change" in a real side-by-side diff, with a fake of the review model the GitHub and GitLab plugins put
 * on the editors of a pull request diff (outline/27).
 */
class CommentOnChangeActionTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = SmartDiffSettings.getInstance().state
        SmartDiffSettings.getInstance().labelLegendHintShown = true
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
            CommentOnChangeAction.waitMillis = CommentOnChangeAction.WAIT_MILLIS
            savedSettings?.let(SmartDiffSettings.getInstance()::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 27 R1 R2 the action is registered and its shortcut does not clash`() {
        // outline/27-comment-on-a-change R1, R2
        val group = ActionManager.getInstance().getAction(OutlinePanel.REVIEW_COMMENTS_GROUP) as DefaultActionGroup
        // outline/28 R14: the comment mark actions follow it in the same group, and outline/29 R19 the unresolved ones after them, and outline/64 R3 the thread popup last.
        assertEquals(
            listOf(
                CommentOnChangeAction.ID, "SmartDiff.NextCommentedChange", "SmartDiff.PreviousCommentedChange", "SmartDiff.ShowReviewThreads",
                "SmartDiff.NextUnresolvedComment", "SmartDiff.PreviousUnresolvedComment", "SmartDiff.ReplyOrResolveThreads",
            ),
            group.childActionsOrStubs.map { ActionManager.getInstance().getId(it) },
        )
        val manager = KeymapManager.getInstance() as com.intellij.openapi.keymap.ex.KeymapManagerEx
        val names = listOf("\$default", "Mac OS X", "Mac OS X 10.5+", "Default for XWin", "Default for GNOME", "Default for KDE")
        val keymaps = names.mapNotNull(manager::getKeymap) + manager.activeKeymap
        assertTrue("the default keymap is checked", keymaps.any { it.name == "\$default" })
        val strokes = listOf("control alt shift QUOTE", "meta alt shift QUOTE").map(KeyStroke::getKeyStroke)
        for (keymap in keymaps) {
            val shortcuts = keymap.getShortcuts(CommentOnChangeAction.ID).filterIsInstance<KeyboardShortcut>()
            assertTrue("the action has its shortcut in ${keymap.name}: $shortcuts", shortcuts.any { it.firstKeyStroke in strokes })
            for (stroke in strokes) {
                val ids = keymap.getActionIds(stroke).toList()
                assertTrue("$stroke is free in ${keymap.name}: $ids", ids.all { it == CommentOnChangeAction.ID })
            }
        }

        val outline = open().awaitResult()
        val menu = outline.panel.reviewedActionGroup.childActionsOrStubs.toList()
        // outline/33 R1: the action follows the review-later actions; the navigation is in the Go To submenu.
        val later = menu.indexOf(ActionManager.getInstance().getAction(OutlinePanel.REMOVE_REVIEW_LATER_ACTION))
        assertSame("the action follows Remove Review Later", ActionManager.getInstance().getAction(CommentOnChangeAction.ID), menu[later + 1])
    }

    fun `test outline 27 R3 hidden outside a review diff and shown in one`() {
        // outline/27-comment-on-a-change R3
        val shown = open()
        val outline = shown.awaitResult()
        select(outline, "method hello()  changed")
        assertFalse("no review model, no action", isVisible(viewerContext(shown)))

        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel())
        assertTrue(isVisible(viewerContext(shown)))
        assertTrue(isEnabled(viewerContext(shown)))

        ReviewCommentsAdapter.pluginsEnabledForTests = false
        assertFalse("without the GitHub and GitLab plugins it is hidden", isVisible(viewerContext(shown)))
    }

    fun `test outline 27 R4 R8 R9 the comment editor opens on the first changed line`() {
        // outline/27-comment-on-a-change R4, R8, R9 (SMART Diff viewer and native viewer: both are SimpleDiffViewer)
        val shown = open()
        val outline = shown.awaitResult()
        val model = FakeModel()
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        select(outline, "method hello()  changed")
        perform(viewerContext(shown))
        awaitRequest(model)
        assertEquals(listOf<Any>(1), model.requests)
        assertEquals("the caret is on the commented line", 1, shown.viewer.editor2.caretModel.logicalPosition.line)
    }

    fun `test outline 27 R9 from an editor without a selected row the caret's row is used`() {
        // outline/27-comment-on-a-change R9
        val shown = open()
        val outline = shown.awaitResult()
        val model = FakeModel()
        val editor = shown.viewer.editor2
        editor.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        outline.panel.tree.clearSelection()
        editor.caretModel.moveToOffset(editor.document.getLineStartOffset(1) + 6)
        perform(editorContext(editor))
        awaitRequest(model)
        assertEquals(listOf<Any>(1), model.requests)
    }

    fun `test outline 27 R5 R6 a later line when the first is refused`() {
        // outline/27-comment-on-a-change R5, R6
        val shown = open()
        val outline = shown.awaitResult()
        val model = FakeModel(acceptsLine = { it == 3 }, acceptsRange = { false })
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        select(outline, "Greeter")
        perform(viewerContext(shown))
        awaitRequest(model)
        assertEquals(listOf<Any>(3), model.requests)
    }

    fun `test outline 27 R7 disabled with a reason when no line is accepted`() {
        // outline/27-comment-on-a-change R7
        val shown = open()
        val outline = shown.awaitResult()
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, FakeModel(acceptsLine = { false }))
        select(outline, "method hello()  changed")
        val action = ActionManager.getInstance().getAction(CommentOnChangeAction.ID)
        val event = TestActionEvent.createTestEvent(action, viewerContext(shown))
        action.update(event)
        assertTrue(event.presentation.isVisible)
        assertFalse(event.presentation.isEnabled)
        assertEquals(CommentOnChangeAction.NOT_IN_CHANGES, event.presentation.description)
    }

    fun `test outline 27 R11 a row opened from a review tree is commented on once the model arrives`() {
        // outline/27-comment-on-a-change R11, R12: the wait starts when the revealed row is shown
        val shown = open()
        val outline = shown.awaitResult()
        select(outline, "method hello()  changed")
        val path = OutlinePath.of(listOf(outline.panel.selectedItem()!!))
        PendingComments.arm(path)
        CommentOnChangeAction.revealed(outline, path)
        val model = FakeModel()
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        awaitRequest(model)
        assertEquals(listOf<Any>(1), model.requests)
        assertNull("the path is taken once", PendingComments.take(path))
    }

    fun `test outline 27 R12 nothing is requested when the model does not arrive in time`() {
        // outline/27-comment-on-a-change R12: after the limit the row stays selected and no editor opens
        CommentOnChangeAction.waitMillis = 300
        val shown = open()
        val outline = shown.awaitResult()
        select(outline, "method hello()  changed")
        val selected = outline.panel.selectedItem()
        val path = OutlinePath.of(listOf(selected!!))
        PendingComments.arm(path)
        CommentOnChangeAction.revealed(outline, path)
        dispatchFor(1_000)
        val model = FakeModel()
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        dispatchFor(1_000)
        assertEquals(emptyList<Any>(), model.requests)
        assertSame(selected, outline.panel.selectedItem())
    }

    private fun dispatchFor(millis: Long) {
        val until = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < until) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            Thread.sleep(20)
        }
    }

    private class FakeModel(
        val acceptsLine: (Int) -> Boolean = { true },
        val acceptsRange: (LineRange) -> Boolean = { true },
    ) : CodeReviewEditorGutterControlsModel, CodeReviewCommentableEditorModel.WithMultilineComments {
        val requests = mutableListOf<Any>()
        override val gutterControlsState: StateFlow<CodeReviewEditorGutterControlsModel.ControlsState?> = MutableStateFlow(null)
        override fun canCreateComment(lineIdx: Int): Boolean = acceptsLine(lineIdx)
        override fun requestNewComment(lineIdx: Int) {
            requests.add(lineIdx)
        }
        override fun toggleComments(lineIdx: Int) = Unit
        override fun canCreateComment(lineRange: LineRange): Boolean = acceptsRange(lineRange)
        override fun requestNewComment(lineRange: LineRange) {
            requests.add(lineRange.start until lineRange.end)
        }
    }

    private inner class Shown(val viewer: TwosideTextDiffViewer) {
        val outline: OutlineController = OutlineController.of(viewer) ?: error("no outline attached")

        fun awaitResult(): OutlineController {
            PlatformTestUtil.waitWithEventsDispatching({ "no outline; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
            return outline
        }
    }

    fun `test outline 26 R4 R10 the review buttons offer the comment only in a review diff and run it`() {
        // outline/26-review-buttons R4, R10 in the outline and the diff editors
        val shown = open()
        val outline = shown.awaitResult()
        val hello = rows(outline).single { it.title.contains("hello") }
        assertFalse("no review model, no comment button", outline.canComment(hello))

        val model = FakeModel()
        shown.viewer.editor2.putUserData(CodeReviewCommentableEditorModel.KEY, model)
        assertTrue(outline.canComment(hello))
        // outline/54 R10: the editors show the buttons while the outline is minimized.
        val minimised = io.github.agadek.smartdiff.ui.SmartDiffSettings.getInstance().outlineMinimised
        outline.setMinimised(true)
        io.github.agadek.smartdiff.ui.SmartDiffSettings.getInstance().outlineMinimised = minimised
        outline.editorButtons.show((outline.state as OutlineState.Shown).items)
        outline.editorButtons.hover(shown.viewer.editor2, io.github.agadek.smartdiff.ui.EditorReviewButtons.Side.NEW, NEW.indexOf("return \"hello\""))
        val renderer = outline.editorButtons.shown?.renderer as? io.github.agadek.smartdiff.ui.EditorReviewButtons.ButtonsRenderer
        assertNotNull("the editor shows the buttons on hello()", renderer)
        assertEquals("the editor's buttons end with the comment", io.github.agadek.smartdiff.ui.RowButtons.Button.COMMENT, renderer!!.buttons.last())

        outline.commentOn(hello)
        awaitRequest(model)
        assertEquals(listOf<Any>(1), model.requests)
    }

    private fun rows(outline: OutlineController): List<OutlineItem> {
        val all = mutableListOf<OutlineItem>()
        fun visit(items: List<OutlineItem>): Unit = items.forEach { all += it; visit(it.children) }
        visit((outline.state as OutlineState.Shown).items)
        return all
    }

    private fun open(): Shown {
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
        return Shown(created.last { it.first === request }.second as TwosideTextDiffViewer)
    }

    private fun select(outline: OutlineController, label: String) {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().asSequence().map { it as DefaultMutableTreeNode }
            .firstOrNull { (it.userObject as? OutlineItem)?.let { item -> item.label == label || item.title.contains(label) } == true }
            ?: error("no row $label")
        val path = OutlinePath.of(node.userObjectPath.drop(1).map { it as OutlineItem })
        assertTrue("row $label is selected", outline.panel.reveal(path, scrollEditors = false))
        assertSame(node.userObject, outline.panel.selectedItem())
    }

    private fun viewerContext(shown: Shown): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(DiffDataKeys.DIFF_VIEWER, shown.viewer).build()

    private fun editorContext(editor: Editor): DataContext =
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(CommonDataKeys.EDITOR, editor).build()

    private fun updated(context: DataContext) = ActionManager.getInstance().getAction(CommentOnChangeAction.ID).let { action ->
        TestActionEvent.createTestEvent(action, context).also(action::update).presentation
    }

    private fun isVisible(context: DataContext) = updated(context).isVisible

    private fun isEnabled(context: DataContext) = updated(context).isEnabled

    private fun perform(context: DataContext) {
        val action = ActionManager.getInstance().getAction(CommentOnChangeAction.ID)
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
    }

    private fun awaitRequest(model: FakeModel) =
        PlatformTestUtil.waitWithEventsDispatching("the comment editor was not requested", { model.requests.isNotEmpty() }, 15)

    companion object {
        const val OLD = "class Greeter {\n    String hello() { return \"hi\"; }\n}\n"
        const val NEW = "class Greeter {\n    String hello() { return \"hello\"; }\n\n    void bye() {}\n}\n"
    }
}
