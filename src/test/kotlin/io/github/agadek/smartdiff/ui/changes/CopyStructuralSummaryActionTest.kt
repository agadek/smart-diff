package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.NoneChangesGroupingFactory
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.treeStructure.Tree
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/** Tree action, background summaries and clipboard effects for changes-tree/10. */
class CopyStructuralSummaryActionTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.showChangesDeclarations = true
        service.run { waitForSummaries(); clear() }
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
            StructuralSummaryCopy.clipboardWriter = { com.intellij.openapi.ide.CopyPasteManager.getInstance().setContents(java.awt.datatransfer.StringSelection(it)) }
            StructuralSummaryCopy.statusWriter = { project, text -> com.intellij.openapi.wm.WindowManager.getInstance().getStatusBar(project)?.info = text }
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    // changes-tree/10-copy-summary R1, R2, R4
    fun `test R1 R2 R4 action menus, file container and empty selection, duplicate removal and tree order`() {
        val manager = ActionManager.getInstance()
        CopySummaryMenus.installNow()
        val action = manager.getAction("SmartDiff.ChangesTree.CopyStructuralSummary") as CopyStructuralSummaryAction
        val group = manager.getAction(ReviewedTreeMenus.MENU_GROUP_ID)
        val menu = manager.getAction("ChangesViewPopupMenu") as DefaultActionGroup
        assertTrue("the context menu has the plugin's group", menu.containsAction(group))
        // changes-tree/13 R2: the copy action is in the "SMART Diff" submenu.
        assertTrue((manager.getAction(ReviewedTreeMenus.SUBMENU_ID) as DefaultActionGroup).getChildren(manager).contains(action))

        val a = node(modified("A.java"))
        val b = node(modified("B.java"))
        val container = TestContainerNode("folder")
        container.add(a)
        container.add(b)
        val root = TestContainerNode("root")
        root.add(container)
        val tree = Tree(DefaultTreeModel(root))

        tree.clearSelection()
        val empty = event(action, tree)
        action.update(empty)
        assertFalse("disabled with no file", empty.presentation.isEnabled)

        tree.selectionPath = TreePath(container.path)
        val folder = event(action, tree)
        action.update(folder)
        assertTrue("a directory with files enables it", folder.presentation.isEnabled)
        assertEquals(listOf("A.java", "B.java"), StructuralSummaryCopy.selectedFiles(tree).map { it.change.afterRevision!!.file.name })

        // Even if the selected paths are reversed and overlap, files are copied once in tree order.
        tree.selectionPaths = arrayOf(TreePath(b.path), TreePath(container.path), TreePath(a.path))
        assertEquals(listOf("A.java", "B.java"), StructuralSummaryCopy.selectedFiles(tree).map { it.change.afterRevision!!.file.name })
    }

    // changes-tree/10-copy-summary R2; review fix: update needs only a short enabled check
    fun `test R2 action update stops at the selected file without sorting the whole tree`() {
        val action = ActionManager.getInstance().getAction("SmartDiff.ChangesTree.CopyStructuralSummary") as CopyStructuralSummaryAction
        val file = node(modified("A.java"))
        val root = TrapRootNode().apply { add(file) }
        val tree = Tree(DefaultTreeModel(root)).apply { selectionPath = TreePath(file.path) }
        val event = event(action, tree)

        action.update(event)

        assertTrue(event.presentation.isEnabledAndVisible)
    }

    // changes-tree/10-copy-summary R6
    fun `test R6 fallback change types are added deleted and modified`() {
        val path = VcsUtil.getFilePath("${project.basePath}/X.txt", false)
        val old = SimpleContentRevision("old", path, "1")
        val new = SimpleContentRevision("new", path, "2")
        assertEquals("added", StructuralSummaryCopy.changeType(Change(null, new)))
        assertEquals("deleted", StructuralSummaryCopy.changeType(Change(old, null)))
        assertEquals("modified", StructuralSummaryCopy.changeType(Change(old, new)))
    }

    // changes-tree/10-copy-summary R12, R16
    fun `test R12 R16 copy writes plain text and one status line`() {
        var clipboard: String? = null
        var status: String? = null
        StructuralSummaryCopy.clipboardWriter = { clipboard = it }
        StructuralSummaryCopy.statusWriter = { _, text -> status = text }
        val output = SummaryMarkdown.format(listOf(SummaryMarkdown.FileEntry("A.java", "1 changed")))

        StructuralSummaryCopy.copy(project, output)

        assertEquals("- `A.java`: 1 changed", clipboard)
        assertEquals("Structural summary copied (1 file)", status)
    }

    // changes-tree/10-copy-summary R14
    fun `test R14 a pending summary is computed off the UI thread before copying`() {
        val engine = CheckedEngine()
        mask(engine)
        val path = VcsUtil.getFilePath("${project.basePath}/Pending.java", false)
        val change = Change(CheckedRevision("class X {}", path), CheckedRevision("class X { int a; }", path))
        val file = node(change)
        val root = TestContainerNode("root").apply { add(file) }
        val tree = Tree(DefaultTreeModel(root)).apply { selectionPath = TreePath(file.path) }
        val selected = StructuralSummaryCopy.selectedFiles(tree)

        val entries = ApplicationManager.getApplication().executeOnPooledThread<List<SummaryMarkdown.FileEntry>> {
            StructuralSummaryCopy.entries(project, tree, selected, Cancellation.NONE)
        }.get(20, TimeUnit.SECONDS)

        assertEquals(1, engine.calls.get())
        assertEquals("1 changed", entries.single().summary)
        assertTrue(entries.single().items.isNotEmpty())
    }

    // changes-tree/10-copy-summary R9; outline/17 R6; review fix: the Changes-view copy follows quieter rows
    fun `test R9 the Changes view copy follows the quieter rows setting`() {
        mask(CheckedEngine())
        val file = node(modified("Quiet.java"))
        val root = TestContainerNode("root").apply { add(file) }
        val tree = Tree(DefaultTreeModel(root)).apply { selectionPath = TreePath(file.path) }
        val selected = StructuralSummaryCopy.selectedFiles(tree)
        fun copied() = ApplicationManager.getApplication().executeOnPooledThread<SummaryMarkdown.FileEntry> {
            StructuralSummaryCopy.entries(project, tree, selected, Cancellation.NONE).single()
        }.get(20, TimeUnit.SECONDS)

        assertTrue("quieter rows are on by default", copied().quietRows)
        settings.quieterOutlineRows = false
        assertFalse("with quieter rows off, high confidence is copied", copied().quietRows)
    }

    // changes-tree/10-copy-summary R14
    fun `test R14 copying one pending file keeps every other ready and pending summary cached`() {
        // Review fix: awaitSummaries pins selected keys without narrowing the tree's retained set.
        val engine = BlockingEngine("C.java")
        mask(engine)
        val a = modified("A.java")
        val b = modified("B.java")
        val c = modified("C.java")
        service.summaries(listOf(a, b))
        service.waitForSummaries()
        assertEquals(2, service.changesScope.size())
        service.summaries(listOf(a, b, c))
        assertTrue("C started and stays pending", engine.blocked.await(10, TimeUnit.SECONDS))
        val awaitStarted = java.util.concurrent.CountDownLatch(1)

        val copied = ApplicationManager.getApplication().executeOnPooledThread<List<FileSummary?>> {
            service.awaitSummaries(listOf(c), Cancellation { awaitStarted.countDown() })
        }
        assertTrue("copy wait started", awaitStarted.await(10, TimeUnit.SECONDS))
        assertEquals("A, B and C stay cached", 3, service.changesScope.size())
        engine.release.countDown()
        assertNotNull(copied.get(10, TimeUnit.SECONDS).single())

        assertTrue("A is still ready", service.summaries(listOf(a, b)).all { it != null })
        assertEquals(mapOf("A.java" to 1, "B.java" to 1, "C.java" to 1), engine.calls.toSortedMap())
    }

    // changes-tree/10-copy-summary R15
    fun `test R15 a failure reason is copied`() {
        val engine = CheckedEngine(fail = true)
        mask(engine)
        val change = modified("Failed.java")
        val file = node(change)
        val root = TestContainerNode("root").apply { add(file) }
        val tree = Tree(DefaultTreeModel(root)).apply { selectionPath = TreePath(file.path) }

        val entries = ApplicationManager.getApplication().executeOnPooledThread<List<SummaryMarkdown.FileEntry>> {
            StructuralSummaryCopy.entries(project, tree, StructuralSummaryCopy.selectedFiles(tree), Cancellation.NONE)
        }.get(20, TimeUnit.SECONDS)

        assertEquals("not analyzed: analysis failed", entries.single().summary)
    }

    private fun event(action: CopyStructuralSummaryAction, tree: Tree) = TestActionEvent.createTestEvent(
        action,
        SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(PlatformDataKeys.CONTEXT_COMPONENT, tree)
            .build(),
    )

    private fun modified(name: String): Change {
        val path = VcsUtil.getFilePath("${project.basePath}/$name", false)
        return Change(SimpleContentRevision("class X {}", path, "1"), SimpleContentRevision("class X { int a; }", path, "2"))
    }

    private fun node(change: Change) = TestChangeNode(project, change)

    private class TestChangeNode(project: Project, change: Change) : ChangesBrowserChangeNode(project, change, null)

    private class TestContainerNode(private val text: String) : ChangesBrowserNode<String>(text) {
        override fun getTextPresentation(): String = text
    }

    /** Old action updates sorted the whole root and reached this method; the enabled check must not. */
    private class TrapRootNode : ChangesBrowserNode<String>("root") {
        override fun getTextPresentation(): String = "root"
        override fun depthFirstEnumeration(): java.util.Enumeration<javax.swing.tree.TreeNode> =
            error("action update walked the whole tree")
    }

    private fun mask(engine: ComparisonEngine) {
        ExtensionTestUtil.maskExtensions(
            ComparisonEngineFactory.EP_NAME,
            listOf(object : ComparisonEngineFactory { override fun create(project: Project?) = engine }),
            testRootDisposable,
        )
        service.clear()
    }

    private class BlockingEngine(private val blockedFile: String) : ComparisonEngine {
        override val id = EngineId("smartdiff.test.copy.blocking")
        override val displayName = "Blocking copy test"
        override val version = "1"
        val blocked = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val calls = java.util.concurrent.ConcurrentHashMap<String, Int>()

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls.merge(request.fileName ?: "", 1, Int::plus)
            if (request.fileName == blockedFile) {
                blocked.countDown()
                while (!release.await(10, TimeUnit.MILLISECONDS)) cancellation.checkCanceled()
            }
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(
                    ChangeNode(
                        Subject.Declaration(DeclarationKind.CLASS, "X", null),
                        TextRange(0, request.oldText.length), TextRange(0, request.newText.length),
                        Presence.MATCHED, content = Content.CHANGED,
                    ),
                ),
            )
        }
    }

    private class CheckedEngine(private val fail: Boolean = false) : ComparisonEngine {
        override val id = EngineId("smartdiff.test.copy")
        override val displayName = "Copy test"
        override val version = "1"
        val calls = AtomicInteger()

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            check(!ApplicationManager.getApplication().isDispatchThread) { "comparison ran on the UI thread" }
            calls.incrementAndGet()
            if (fail) return ComparisonResult.failed(this, "test failure")
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(
                    ChangeNode(
                        Subject.Declaration(DeclarationKind.CLASS, "X", null),
                        TextRange(0, request.oldText.length), TextRange(0, request.newText.length),
                        Presence.MATCHED, content = Content.CHANGED,
                    ),
                ),
            )
        }
    }
}
