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
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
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
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import kotlinx.coroutines.flow.MutableStateFlow
import java.awt.Point
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/**
 * Comment marks in a real side-by-side diff, with a fake of the gutter model the GitHub and GitLab plugins put on the
 * editors of a pull request diff (outline/28).
 */
class CommentMarksEditorTest : BasePlatformTestCase() {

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

    /** Changes the setting as the settings page's Apply does, which tells open outlines. */
    private fun setCommentMarks(on: Boolean) {
        SmartDiffSettings.getInstance().reviewCommentMarks = on
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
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

        const val OLD = "class Greeter {\n    String hello() { return \"hi\"; }\n    String bye() { return \"bye\"; }\n    int count() { return 1; }\n}\n"
        const val NEW = "class Greeter {\n    String hello() { return \"hello\"; }\n    String bye() { return \"ciao\"; }\n    int count() { return 2; }\n}\n"
    }
}
