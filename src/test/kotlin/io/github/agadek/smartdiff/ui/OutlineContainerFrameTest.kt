package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/** Selecting a container shown only for its children scrolls to it without framing it (outline/01 R30). */
class OutlineContainerFrameTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()

    override fun setUp() {
        super.setUp()
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    fun `test selecting a container shown only for its children does not frame it`() {
        // outline/01-structural-outline R30
        val outline = open(CONTAINER_OLD, CONTAINER_NEW)
        select(outline) { it.title == "class Greeter" }

        val item = outline.panel.selectedItem()!!
        assertTrue("the class row has no label of its own", item.isContainerOnly)
        assertEmpty("no frame is drawn around the class", frames(outline))
    }

    fun `test selecting a changed child is still framed on both sides`() {
        // outline/01-structural-outline R17, R30
        val outline = open(CONTAINER_OLD, CONTAINER_NEW)
        select(outline) { it.title.startsWith("method hello") }

        assertEquals(2, frames(outline).size)
    }

    fun `test a container with a change of its own is still framed`() {
        // outline/01-structural-outline R30
        val outline = open(CONTAINER_OLD, OWN_CHANGE_NEW)
        select(outline) { it.title == "class Greeter" }

        val item = outline.panel.selectedItem()!!
        assertFalse("the class row has a label of its own", item.isContainerOnly)
        assertEquals(2, frames(outline).size)
    }

    private fun frames(outline: OutlineController) = outline.navigator.shown.filter { it.customRenderer != null }

    private fun open(old: String, new: String): OutlineController {
        val request = SimpleDiffRequest(
            "Greeter.java",
            DiffContents.vcsRevision(project, old, "/repo/Greeter.java"),
            DiffContents.vcsRevision(project, new, "/repo/Greeter.java"),
            "abc123",
            "def456",
        )
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        val viewer = created.last { it.first === request }.second as TwosideTextDiffViewer
        val outline = OutlineController.of(viewer) ?: error("no outline attached")
        PlatformTestUtil.waitWithEventsDispatching({ "no outline; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        return outline
    }

    private fun select(outline: OutlineController, matches: (OutlineItem) -> Boolean) {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList().map { it as DefaultMutableTreeNode }
            .single { (it.userObject as? OutlineItem)?.let(matches) == true }
        outline.panel.tree.selectionPath = TreePath(node.path)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }

    private companion object {
        const val CONTAINER_OLD = "class Greeter {\n    String hello() { return \"hi\"; }\n\n    int count() { return 1; }\n}\n"
        const val CONTAINER_NEW = "class Greeter {\n    String hello() { return \"hello\"; }\n\n    int count() { return 1; }\n}\n"
        const val OWN_CHANGE_NEW = "class Greeter implements Runnable {\n    String hello() { return \"hello\"; }\n\n    int count() { return 1; }\n\n    public void run() {}\n}\n"
    }
}
