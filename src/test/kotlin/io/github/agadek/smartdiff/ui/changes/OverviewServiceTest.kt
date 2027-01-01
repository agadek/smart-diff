package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.Change
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.TreeSpeedSearch
import com.intellij.ui.speedSearch.SpeedSearchSupply
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.Tag
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/** The overview following its tree, and its view (changes-tree/17 R4, R5, R7, R13 to R17, R19). */
class OverviewServiceTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val summaries get() = ChangesSummaryService.getInstance(project)
    private val overview get() = OverviewService.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        summaries.waitForSummaries()
        summaries.clear()
        ChangeSets.getInstance(project).reset()
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
            overview.view = null
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    private class Shown(val tree: TestReviewTree, val adapter: TestAdapter, val summaries: ReviewTreeSummaries, val changes: List<Change>)

    private fun show(vararg names: String): Shown {
        val tree = TestReviewTree(project)
        val adapter = TestAdapter()
        val disposable = Disposer.newDisposable(testRootDisposable, "review tree")
        val review = ReviewTreeSummaries(project, tree, adapter, disposable)
        val changes = names.map { ReviewTreeFixtures.modified(it) }
        tree.showChanges(changes)
        settle()
        tree.rebuildTree()
        settle()
        return Shown(tree, adapter, review, changes)
    }

    private fun settle() {
        summaries.waitForSummaries()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        overview.flush()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    private fun behaviour() = overview.overview?.groups?.firstOrNull { it.group == OverviewGroup.BEHAVIOUR }?.files.orEmpty().flatMap { it.rows }

    private fun DefaultMutableTreeNode.child(at: Int) = getChildAt(at) as DefaultMutableTreeNode

    private fun OverviewPanel.selected() = (tree.selectionPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject

    private fun reads(shown: Shown) = shown.changes.sumOf { change ->
        listOfNotNull(change.beforeRevision, change.afterRevision).sumOf { (it as CountingRevision).reads }
    }

    fun `test changes-tree 17 R7 R14 R17 the overview shows its tree's set and follows it`() {
        // changes-tree/17-change-set-overview R7, R14, R17
        val first = show("Cart.java", "Order.java")
        val read = reads(first)
        overview.show(OverviewService.ownerOf(project, first.tree)!!)
        settle()
        assertEquals("R20: the class named as its file is left out", listOf("total", "count", "Cart.total", "Cart.count"), behaviour().map { it.name })
        assertEquals(listOf("Cart.java", "Cart.java", "Order.java", "Order.java"), behaviour().map { it.filePath.substringAfterLast('/') })
        assertEquals("commit", overview.kind)
        assertEquals("R17: the overview compares no file", read, reads(first))

        var views = 0
        overview.view = { views++ }
        val second = show("Tax.java")
        assertEquals("an event for another tree changes nothing", 0, views)

        first.tree.showChanges(first.changes.take(1))
        settle()
        assertEquals("R7: the tree's new set is shown", listOf("Cart.java"), behaviour().map { it.filePath.substringAfterLast('/') }.distinct())

        overview.show(OverviewService.ownerOf(project, second.tree)!!)
        settle()
        assertEquals("R14: another tree replaces the one shown", listOf("Tax.java"), behaviour().map { it.filePath.substringAfterLast('/') }.distinct())
    }

    fun `test changes-tree 17 R15 a closed tree and summaries turned off leave a message`() {
        // changes-tree/17-change-set-overview R15
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        assertNotNull(overview.overview)

        settings.showChangesSummary = false
        settings.showReviewTreeDeclarations = false
        shown.tree.rebuildTree()
        settle()
        assertNull(overview.overview)
        assertEquals(OverviewService.SUMMARIES_OFF, overview.message)

        settings.showChangesSummary = true
        settings.showReviewTreeDeclarations = true
        shown.tree.rebuildTree()
        settle()
        assertEquals("turned on again, the rows come back", 4, behaviour().size)
        assertNull(overview.message)

        Disposer.dispose(shown.summaries)
        settle()
        assertNull(overview.overview)
        assertEquals(OverviewService.CLOSED, overview.message)
    }

    fun `test changes-tree 17 R4 R5 R7 R19 the view groups files and rows, opens them and keeps its state`() {
        // changes-tree/17-change-set-overview R4, R5, R7, R19
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        val panel = OverviewPanel(overview)
        Disposer.register(testRootDisposable, panel)
        val root = panel.tree.model.root as DefaultMutableTreeNode
        val group = root.child(0)
        assertEquals("Behaviour changes", (group.userObject as OverviewPanel.GroupEntry).title)
        assertEquals("4 in 2 files", (group.userObject as OverviewPanel.GroupEntry).count)
        assertTrue("R4: behaviour changes start expanded", panel.tree.isExpanded(TreePath(group.path)))
        val order = group.child(1)
        val file = (order.userObject as OverviewPanel.FileEntry).file
        assertEquals("R19: a file row with its counts", "Order.java" to "1 changed · 1 added", file.name to file.counts)
        assertFalse("R4: file rows start collapsed", panel.tree.isExpanded(TreePath(order.path)))
        assertEquals("Commit", panel.tabName())
        assertEquals(overview.overview!!.progress, panel.progress.text)
        assertTrue(panel.progress.text.startsWith("0 of 2 files · 0 of "))

        panel.tree.selectionPath = TreePath(order.path)
        assertTrue(panel.openSelected())
        assertEquals("R5: a file row opens its file at its first change", shown.changes[1] to behaviour()[2].path.toString(), shown.adapter.opened.last().let { it.first to it.second.toString() })
        panel.tree.selectionPath = TreePath(order.child(1).path)
        assertTrue(panel.openSelected())
        assertEquals("R5: a change row opens its file at the declaration", behaviour()[3].path.toString(), shown.adapter.opened.last().second.toString())

        // R7: a new build keeps the selected row and the expanded file, then a collapsed group.
        shown.tree.rebuildTree()
        settle()
        panel.refresh()
        assertEquals("Cart.count", (panel.selected() as OverviewRow).name)
        val again = (panel.tree.model.root as DefaultMutableTreeNode).child(0)
        assertTrue(panel.tree.isExpanded(TreePath(again.child(1).path)))
        assertFalse(panel.tree.isExpanded(TreePath(again.child(0).path)))
        panel.tree.collapsePath(TreePath(again.path))
        shown.tree.rebuildTree()
        settle()
        panel.refresh()
        assertFalse(panel.tree.isExpanded(TreePath((panel.tree.model.root as DefaultMutableTreeNode).child(0).path)))
    }

    fun `test changes-tree 17 R16 typing finds a change inside a collapsed file`() {
        // changes-tree/17-change-set-overview R16
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        val panel = OverviewPanel(overview)
        Disposer.register(testRootDisposable, panel)
        val search = SpeedSearchSupply.getSupply(panel.tree, true) as TreeSpeedSearch
        search.findAndSelectElement("Cart.count")
        assertEquals("Cart.count", (panel.selected() as OverviewRow).name)
        val file = (panel.tree.model.root as DefaultMutableTreeNode).child(0).child(1)
        assertTrue("the file of the change found is expanded", panel.tree.isExpanded(TreePath(file.path)))
    }

    fun `test changes-tree 17 R5 a row opens the file it was built from while a newer set is pending`() {
        // changes-tree/17-change-set-overview R5
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        val row = behaviour()[2]
        assertTrue(row.filePath, row.filePath.endsWith("/Order.java"))

        val sets = ChangeSets.getInstance(project)
        sets.record(shown.tree, ChangeSet("commit", sets.of(shown.tree)!!.files.reversed()))
        assertTrue(overview.open(row))
        assertEquals("the shown row's file opens, not the pending set's", shown.changes[1], shown.adapter.opened.single().first)

        // Another tree: its rows are not shown yet, and the old row opens nothing of it.
        val other = show("Tax.java", "Fee.java")
        overview.show(other.tree)
        assertNull(overview.overview)
        assertFalse(overview.open(row))
        assertTrue(other.adapter.opened.isEmpty())
    }

    fun `test changes-tree 17 R1 Show Overview needs a tree with a set of its own`() {
        // changes-tree/17-change-set-overview R1
        val tree = TestReviewTree(project)
        assertNull("a review tree without summaries, such as one whose hook is off, has no owner", OverviewService.ownerOf(project, tree))
        val shown = show("Cart.java")
        assertSame(shown.tree, OverviewService.ownerOf(project, shown.tree))
    }

    fun `test changes-tree 17 R15 a build that ends after its tree was closed leaves the message`() {
        // changes-tree/17-change-set-overview R15
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        val sets = ChangeSets.getInstance(project)
        val set = sets.of(shown.tree)!!
        val built = OverviewModel.build(set, sets.totals(set), sets::marksOf)
        sets.forget(shown.tree)
        settle()
        assertEquals(OverviewService.CLOSED, overview.message)

        overview.showBuilt(shown.tree, set, built)
        assertNull("the stale rows do not come back", overview.overview)
        assertEquals(OverviewService.CLOSED, overview.message)

        shown.tree.rebuildTree()
        settle()
        assertNotNull("a tree shown again, as after its tool window was hidden, gets its rows back", overview.overview)
    }

    fun `test changes-tree 17 R5 a row opens its file when the tree shows it as a plain row`() {
        // changes-tree/17-change-set-overview R5, R11
        settings.showChangesSummary = false
        settings.hiddenChangeTypes = ChangeType.entries.toSet()
        val shown = show("Cart.java", "Order.java")
        assertTrue("the tree keeps the platform's rows", shown.tree.fileRows().none { it is ReviewSummaryNode })
        overview.show(shown.tree)
        settle()
        val row = behaviour().first { it.filePath.endsWith("/Order.java") }
        assertTrue(overview.open(row))
        assertEquals(shown.changes[1], shown.adapter.opened.single().first)
    }

    fun `test changes-tree 17 R7 the selection stays on its file when another has the same name`() {
        // changes-tree/17-change-set-overview R7
        val shown = show("app/Cart.java", "lib/Cart.java")
        overview.show(shown.tree)
        settle()
        val panel = OverviewPanel(overview)
        Disposer.register(testRootDisposable, panel)
        val group = (panel.tree.model.root as DefaultMutableTreeNode).child(0)
        panel.tree.selectionPath = TreePath(group.child(1).child(0).path)
        shown.tree.rebuildTree()
        settle()
        panel.refresh()
        val selected = panel.selected() as OverviewRow
        assertTrue(selected.filePath, selected.filePath.endsWith("lib/Cart.java"))
        val files = (panel.tree.model.root as DefaultMutableTreeNode).child(0).let { g -> (0 until g.childCount).map { (g.child(it).userObject as OverviewPanel.FileEntry).file.folder } }
        assertEquals("R19: files of the same name show their folders", listOf("app", "lib"), files)
    }

    fun `test changes-tree 17 R7 a set with the same rows is not drawn again`() {
        // changes-tree/17-change-set-overview R7
        val shown = show("Cart.java", "Order.java")
        overview.show(shown.tree)
        settle()
        var views = 0
        overview.view = { views++ }
        shown.tree.rebuildTree()
        settle()
        assertEquals("a rebuild with the same summaries and marks draws nothing", 0, views)
        assertNotNull(overview.overview)

        shown.tree.showChanges(shown.changes.take(1))
        settle()
        assertTrue("a set with other rows is drawn", views > 0)
    }

    fun `test changes-tree 17 R1 the tool window opens beside the Git tool window, not over it`() {
        // changes-tree/17-change-set-overview R1
        val xml = javaClass.classLoader.getResourceAsStream("META-INF/smartdiff-vcs.xml")!!.use { it.readBytes().decodeToString() }
        val window = Regex("""<toolWindow id="${OverviewService.TOOL_WINDOW_ID}"[^>]*>""").find(xml)!!.value
        assertTrue(window, window.contains("anchor=\"right\""))
    }

    fun `test changes-tree 17 R4 R8 the minor group starts collapsed and Not summarized expanded`() {
        // changes-tree/17-change-set-overview R4, R8
        val file = ChangeSetFile(
            null, null, generated = false,
            summary = FileSummary("1 formatting-only", listOf(OutlineItem(ItemKind.CHANGE, "method a", listOf(Tag.FORMATTING_ONLY))), review = ReviewIndex(null, "l", emptySet(), emptyMap(), emptyMap())),
            change = ReviewTreeFixtures.modified("A.java"),
        )
        val owner = Any()
        val pending = ChangeSetFile(null, null, generated = false, pending = true, change = ReviewTreeFixtures.modified("Big.java"))
        ChangeSets.getInstance(project).record(owner, ChangeSet("commit", listOf(file, pending)))
        overview.show(owner)
        settle()
        val panel = OverviewPanel(overview)
        Disposer.register(testRootDisposable, panel)
        val group = (panel.tree.model.root as DefaultMutableTreeNode).getChildAt(0) as DefaultMutableTreeNode
        assertEquals(OverviewGroup.MINOR.title, (group.userObject as OverviewPanel.GroupEntry).title)
        assertEquals("1 in 1 file", (group.userObject as OverviewPanel.GroupEntry).count)
        assertFalse(panel.tree.isExpanded(TreePath(group.path)))
        val notSummarized = (panel.tree.model.root as DefaultMutableTreeNode).child(1)
        assertEquals(OverviewModel.NOT_SUMMARIZED, (notSummarized.userObject as OverviewPanel.GroupEntry).title)
        assertTrue("R8: Not summarized starts expanded", panel.tree.isExpanded(TreePath(notSummarized.path)))
    }
}
