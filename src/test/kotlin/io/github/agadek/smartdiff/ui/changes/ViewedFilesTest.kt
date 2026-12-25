package io.github.agadek.smartdiff.ui.changes

import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeDetails
import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeListViewModel
import com.intellij.collaboration.util.RefComparisonChange
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.Notifications
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow

/** Fully reviewed files are ticked "Viewed" in their pull or merge request (changes-tree/15). */
class ViewedFilesTest : BasePlatformTestCase() {

    private class Ticks : ViewedFiles {
        override val place = "on GitHub"
        override var canSet = true
        val viewed = LinkedHashSet<String>()
        var calls = 0

        override fun isViewed(file: Any): Boolean = nameOf(file) in viewed

        override fun setViewed(files: List<Any>, viewed: Boolean) {
            calls++
            files.forEach { if (viewed) this.viewed += nameOf(it) else this.viewed -= nameOf(it) }
        }

        private fun nameOf(file: Any) = (file as Change).afterRevision!!.file.name
    }

    private class Adapter(var ticks: ViewedFiles?) : TestAdapter() {
        override val hasViewedFiles = true
        override fun viewedFiles(tree: ChangesTree) = ticks
    }

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)
    private val marks get() = ReviewedMarks.getInstance(project)
    private val said = mutableListOf<Notification>()
    private val ticks = Ticks()

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState().apply { tickViewedFiles = true })
        marks.loadState(ReviewedMarksState())
        service.waitForSummaries()
        service.clear()
        ViewedFilesSync.getInstance(project).reset()
        project.messageBus.connect(testRootDisposable).subscribe(Notifications.TOPIC, object : Notifications {
            override fun notify(notification: Notification) {
                said += notification
            }
        })
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
            marks.loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    private fun change(name: String): Change {
        val file = VcsUtil.getFilePath("${project.basePath}/src/$name", false)
        return Change(SimpleContentRevision(ReviewTreeFixtures.OLD, file, "1"), SimpleContentRevision(ReviewTreeFixtures.NEW, file, "2"))
    }

    private fun show(vararg names: String, adapter: Adapter = Adapter(ticks)): TestReviewTree {
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, adapter, testRootDisposable)
        tree.showChanges(names.map(::change))
        service.waitForSummaries()
        // The summaries' own rebuild comes after a delay; this one shows them at once.
        tree.rebuildTree()
        settle()
        assertEquals("every file has its summary", names.size, ViewedFilesSync.rowsOf(tree.root).size)
        return tree
    }

    private fun settle() {
        service.waitForSummaries()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    private fun rows(tree: TestReviewTree) = ViewedFilesSync.rowsOf(tree.root)

    private fun markAll(vararg rows: ReviewSummaryNode) {
        ReviewedTreeMarks.mark(project, rows.map { ReviewedTreeMarks.targetOf(it)!! })
        settle()
    }

    private fun click(name: String) {
        val notification = said.last()
        val action = notification.actions.single { it.templatePresentation.text == name } as NotificationAction
        action.actionPerformed(TestActionEvent.createTestEvent(), notification)
        settle()
    }

    fun `test changes-tree 15 R1 R2 the last reviewed change ticks the file and says so`() {
        // changes-tree/15-viewed-when-reviewed R1, R2
        val tree = show("Cart.java", "Order.java")
        val index = rows(tree).first().review!!.index!!
        val name = rows(tree).first().change.afterRevision!!.file.name
        val nodes = index.marksOf(index.markable)
        assertTrue("the file has several changes", nodes.size > 1)

        marks.add(index.fileKey!!, nodes.dropLast(1))
        settle()
        assertEquals("one change is left", emptySet<String>(), ticks.viewed)

        marks.add(index.fileKey!!, nodes)
        settle()
        assertEquals(setOf(name), ticks.viewed)
        assertEquals("All changes in $name reviewed. Also marked it Viewed on GitHub.", said.single().content)
        assertEquals(listOf("Undo Viewed", "Don't Do This"), said.single().actions.map { it.templatePresentation.text })
    }

    fun `test changes-tree 15 R2 files marked together are ticked and named together`() {
        val tree = show("Cart.java", "Order.java")
        markAll(*rows(tree).toTypedArray())
        assertEquals(setOf("Cart.java", "Order.java"), ticks.viewed)
        assertEquals(1, ticks.calls)
        assertEquals("All changes in 2 files reviewed. Also marked them Viewed on GitHub.", said.single().content)
    }

    fun `test changes-tree 15 R2 Undo takes the tick off and Don't Do This also turns the setting off`() {
        val tree = show("Cart.java", "Order.java")
        markAll(rows(tree)[0])
        click("Undo Viewed")
        assertEquals(emptySet<String>(), ticks.viewed)
        assertTrue(settings.tickViewedFiles)

        markAll(rows(tree)[1])
        assertEquals(1, ticks.viewed.size)
        click("Don't Do This")
        assertEquals(emptySet<String>(), ticks.viewed)
        assertFalse(settings.tickViewedFiles)
        assertTrue("it is not offered again", settings.tickViewedFilesAnswered)
    }

    fun `test changes-tree 15 R10 R11 files finished one after another share one balloon and its Undo`() {
        // changes-tree/15-viewed-when-reviewed R10, R11
        val tree = show("Cart.java", "Order.java", "Tax.java")
        markAll(rows(tree)[0])
        markAll(rows(tree)[1])
        assertEquals(2, ticks.viewed.size)
        val live = said.filterNot { it.isExpired }
        assertEquals("one balloon is left", 1, live.size)
        assertEquals("All changes in 2 files reviewed. Also marked them Viewed on GitHub.", live.single().content)
        assertEquals(ViewedFilesSync.GROUP, live.single().groupId)
        click("Undo All Viewed")
        assertEquals("the Undo takes both ticks off", emptySet<String>(), ticks.viewed)

        val sync = ViewedFilesSync.getInstance(project)
        val start = System.currentTimeMillis()
        sync.clock = { start + ViewedFilesSync.BATCH_MILLIS + 1 }
        try {
            markAll(rows(tree)[2])
            assertEquals("a later file gets a balloon of its own", "All changes in Tax.java reviewed. Also marked it Viewed on GitHub.", said.last().content)
        } finally {
            sync.clock = System::currentTimeMillis
        }
    }

    fun `test changes-tree 15 R3 R7 nothing is ticked where the request does not take ticks or has the tick`() {
        val tree = show("Cart.java", "Order.java")
        ticks.canSet = false
        markAll(rows(tree)[0])
        ticks.canSet = true
        ticks.viewed += rows(tree)[1].change.afterRevision!!.file.name
        markAll(rows(tree)[1])
        assertEquals(0, ticks.calls)
        assertEquals(0, said.size)
    }

    fun `test changes-tree 15 R4 the first reviewed file only offers the ticks, once`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val tree = show("Cart.java", "Order.java")
        val first = rows(tree)[0].change.afterRevision!!.file.name
        markAll(rows(tree)[0])
        assertEquals("All changes in $first reviewed. Mark such files Viewed on GitHub from now on?", said.single().content)
        assertEquals(listOf("Mark Viewed", "Don't Ask Again"), said.single().actions.map { it.templatePresentation.text })
        assertEquals("nothing is ticked before the answer", 0, ticks.calls)

        markAll(rows(tree)[1])
        assertEquals("one offer until the project is opened again", 1, said.size)

        click("Mark Viewed")
        assertEquals(setOf(first), ticks.viewed)
        assertTrue(settings.tickViewedFiles)
    }

    fun `test changes-tree 15 R5 a declined offer is not made again`() {
        settings.loadState(SmartDiffSettings.SettingsState())
        val tree = show("Cart.java")
        markAll(rows(tree)[0])
        click("Don't Ask Again")
        assertFalse(settings.tickViewedFiles)
        assertTrue(settings.tickViewedFilesAnswered)

        settings.loadState(SmartDiffSettings.SettingsState())
        settings.tickViewedFiles = false
        assertFalse("storing the same value answers nothing", settings.tickViewedFilesAnswered)
        settings.tickViewedFiles = true
        assertTrue(settings.tickViewedFilesAnswered)
    }

    fun `test changes-tree 15 R7 a file reviewed before is not ticked when its request is shown`() {
        val first = show("Cart.java", adapter = Adapter(null))
        markAll(rows(first)[0])
        show("Cart.java")
        assertEquals(0, ticks.calls)
    }

    fun `test changes-tree 15 R8 a hidden tree keeps the ticks it had`() {
        val adapter = Adapter(ticks)
        val tree = show("Cart.java", adapter = adapter)
        adapter.ticks = null
        tree.rebuildTree()
        settle()
        markAll(rows(tree)[0])
        assertEquals(setOf("Cart.java"), ticks.viewed)
    }

    /** What the plugins' 2025.1 view models declare. */
    interface Settable {
        fun isOnLatest(): Boolean
        fun setViewedState(changes: Iterable<RefComparisonChange>, viewed: Boolean)
    }

    /** What the 2026.3 view model of all changes declares, without `isOnLatest`. */
    interface SettableOnly {
        fun setViewedState(changes: Iterable<RefComparisonChange>, viewed: Boolean)
    }

    private fun model(vararg types: Class<*>, latest: Boolean = true, onSet: (List<Any?>) -> Unit = {}): CodeReviewChangeListViewModel =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CodeReviewChangeListViewModel.WithDetails::class.java, *types)) { proxy, method, args ->
            when (method.name) {
                "isOnLatest" -> latest
                "setViewedState" -> onSet(args.toList()).let { null }
                "getDetailsByChange" -> MutableStateFlow(mapOf("a" to CodeReviewChangeDetails(true, 0), "b" to CodeReviewChangeDetails(false, 0)))
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                else -> null
            }
        } as CodeReviewChangeListViewModel

    fun `test changes-tree 15 R3 R9 the ticks go through the view model of either platform version`() {
        assertFalse("one commit in 2026.3", CodeReviewViewedFiles(model(), "").canSet)
        assertFalse("an older commit in 2025.1", CodeReviewViewedFiles(model(Settable::class.java, latest = false), "").canSet)
        for (type in listOf(Settable::class.java, SettableOnly::class.java)) {
            val set = mutableListOf<List<Any?>>()
            val files = CodeReviewViewedFiles(model(type, onSet = { set += it }), "")
            assertTrue(files.canSet)
            assertEquals(listOf(true, false, null), listOf("a", "b", "c").map(files::isViewed))
            files.setViewed(listOf("a"), true)
            assertEquals(listOf(listOf(listOf("a"), true)), set)
        }
    }

    fun `test changes-tree 15 R1 a request's tree gives its view model`() {
        val tree = TestReviewTree(project)
        assertNull(GitHubTreeAdapter().viewedFiles(tree))
        val model = model(SettableOnly::class.java)
        (DataManager.getInstance() as HeadlessDataManager).setTestDataProvider(
            { id -> model.takeIf { CodeReviewChangeListViewModel.DATA_KEY.`is`(id) } }, testRootDisposable,
        )
        assertEquals("on GitHub", GitHubTreeAdapter().viewedFiles(tree)!!.place)
        assertEquals("in the merge request", GitLabTreeAdapter().viewedFiles(tree)!!.place)
        assertTrue(GitLabTreeAdapter().viewedFiles(tree)!!.canSet)
    }
}
