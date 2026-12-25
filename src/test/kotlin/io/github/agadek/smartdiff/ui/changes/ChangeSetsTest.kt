package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.ToolbarCount
import javax.swing.tree.TreePath

/** The whole change set's review progress in the review trees and the diff window (changes-tree/16, outline/55). */
class ChangeSetsTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)
    private val marks get() = ReviewedMarks.getInstance(project)
    private val sets get() = ChangeSets.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        marks.loadState(ReviewedMarksState())
        service.waitForSummaries()
        service.clear()
        sets.reset()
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

    private fun show(vararg names: String): TestReviewTree {
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, TestAdapter(), testRootDisposable)
        tree.showChanges(names.map(::change))
        service.waitForSummaries()
        tree.rebuildTree()
        settle()
        return tree
    }

    private fun settle() {
        service.waitForSummaries()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    private fun rows(tree: TestReviewTree) = ViewedFilesSync.rowsOf(tree.root)

    private fun progressRow(tree: TestReviewTree): ChangeSetProgressNode? =
        (0 until tree.root.childCount).map(tree.root::getChildAt).filterIsInstance<ChangeSetProgressNode>().singleOrNull()

    private fun markAll(vararg rows: ReviewSummaryNode) {
        ReviewedTreeMarks.mark(project, rows.map { ReviewedTreeMarks.targetOf(it)!! })
        settle()
        // The marks rebuild the trees after a delay; this rebuild shows them at once.
        ReviewTreeWatcher.getInstance().rebuildAll(project)
        settle()
    }

    fun `test changes-tree 16 R1 R2 R3 the tree's first row totals the review once a change is reviewed`() {
        // changes-tree/16-change-set-total R1, R2, R3
        val tree = show("Cart.java", "Order.java", "Tax.java")
        assertEquals(3, rows(tree).size)
        assertNull("nothing reviewed: the tree is as before", progressRow(tree))

        val perFile = rows(tree).first().review!!.index!!.markable.size
        markAll(rows(tree).first())
        tree.rebuildTree()
        settle()
        val row = progressRow(tree)
        assertNotNull(row)
        assertEquals("Review progress", row!!.textPresentation)
        assertEquals("1 of 3 files · $perFile of ${3 * perFile} changes reviewed", row.detail)
        assertSame("the row comes first", row, tree.root.getChildAt(0))
        assertFalse("it is not a file", row.isFile)
    }

    fun `test changes-tree 16 R3 a one-file tree has no total`() {
        val tree = show("Cart.java")
        markAll(rows(tree).first())
        tree.rebuildTree()
        settle()
        assertNull(progressRow(tree))
    }

    fun `test outline 55 R1 a file of the tree is found with its place`() {
        // outline/55-change-set-progress R1
        val tree = show("Cart.java", "Order.java", "Tax.java")
        val index = rows(tree)[1].review!!.index!!
        val (set, position) = sets.find(index.fileKey, index.context!!)!!
        assertEquals(1, position)
        assertEquals(3, set.files.size)
        assertNull("a review the tree does not show", sets.find(index.fileKey, io.github.agadek.smartdiff.ui.MarkContext("other", false)))
    }

    fun `test changes-tree 16 R5 R6 R7 Next Unreviewed File passes reviewed files and goes round`() {
        // changes-tree/16-change-set-total R5, R6, R7
        val tree = show("Cart.java", "Order.java", "Tax.java")
        markAll(rows(tree)[1])
        tree.rebuildTree()
        settle()
        val files = rows(tree)
        tree.selectionPath = TreePath(files[0].path)
        assertSame("the reviewed second file is passed", files[2].userObject, NextUnreviewedFileAction.next(project, tree)?.userObject)
        tree.selectionPath = TreePath(files[2].path)
        assertSame("it goes round to the first file", files[0].userObject, NextUnreviewedFileAction.next(project, tree)?.userObject)

        markAll(*rows(tree).toTypedArray())
        tree.rebuildTree()
        settle()
        tree.selectionPath = TreePath(rows(tree)[0].path)
        assertNull("every file reviewed", NextUnreviewedFileAction.next(project, tree))
    }

    fun `test outline 55 R2 R6 the toolbar's part and the panel's line`() {
        // outline/55-change-set-progress R2, R6
        val totals = ChangeSetTotals(files = 15, reviewedFiles = 9, changes = 130, reviewed = 52)
        assertEquals("File 4 of 15 · 52/130 reviewed in all", ChangeSetTotals.toolbarText(3, totals))
        assertEquals("File 1 of 15", ChangeSetTotals.toolbarText(0, totals.copy(reviewed = 0)))
        assertEquals(
            "13 changes · 2/13 reviewed  |  File 4 of 15 · 52/130 reviewed in all",
            ToolbarCount(13, 2, ChangeSetTotals.toolbarText(3, totals)).text,
        )
        assertEquals("9 of 15 files · 52 of 130 changes reviewed", totals.treeText)
        val done = totals.copy(reviewedFiles = 15, reviewed = 130)
        assertTrue(done.allReviewed)
        assertFalse("a file without a summary may still need a look", done.copy(unsummarized = 1).allReviewed)
        assertEquals("Pull request reviewed: all 130 changes in 15 files", ChangeSetTotals.doneText("pull request", done))
    }

    fun `test changes-tree 16 R4 the tooltip says what the counts leave out`() {
        val totals = ChangeSetTotals(files = 15, reviewedFiles = 9, changes = 130, reviewed = 52, unsummarized = 2)
        assertEquals("Counts only the files with a summary; 2 files have none yet.", totals.tooltip)
        assertNull(totals.copy(unsummarized = 0).tooltip)
    }
}
