package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesViewModifier
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.NoneChangesGroupingFactory
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.treeStructure.Tree
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/** Review progress in the Changes tree and the review trees (changes-tree/09), on the Java provider's real result. */
class ReviewProgressTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null
    private val service get() = ChangesSummaryService.getInstance(project)
    private val marks get() = ReviewedMarks.getInstance(project)

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        marks.loadState(ReviewedMarksState())
        service.run {
            waitForSummaries()
            clear()
        }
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

    private val path get() = "${project.basePath}/src/Cart.java"
    private val fileKey get() = ReviewedMarks.keyOf(path, project.basePath)!!

    fun `test R3 with no mark the file row and its rows are as without this feature`() {
        // changes-tree/09-review-progress R3
        val node = file(cart())
        assertEquals("1 changed · 1 added", node.summary)
        assertEquals(listOf("class Cart", "  method total()  changed", "  method isEmpty()  added"), rows(node))
        assertTrue(declarations(node).none { it.item.reviewed })
    }

    fun `test R1 R4 R13 R20 one mark shows N of M reviewed and the reviewed label`() {
        // changes-tree/09-review-progress R1, R4, R13, R20
        val change = cart()
        val index = summary(change).review!!
        markTitled(index, "isEmpty")

        val node = file(change)

        assertEquals("1 changed · 1 added · 1 of 2 reviewed", node.summary)
        assertEquals(listOf("class Cart", "  method total()  changed", "  method isEmpty()  added, reviewed"), rows(node))
    }

    fun `test R2 R5 every change reviewed gives all reviewed and a reviewed container`() {
        // changes-tree/09-review-progress R2, R5
        val change = cart()
        val index = summary(change).review!!
        marks.add(fileKey, index.marksOf(index.markable))

        val node = file(change)

        assertEquals("1 changed · 1 added · all reviewed", node.summary)
        assertEquals(listOf("class Cart  reviewed", "  method total()  changed, reviewed", "  method isEmpty()  added, reviewed"), rows(node))
    }

    fun `test R13 R14 a mark on other text is not counted, and a tree rebuild keeps it`() {
        // changes-tree/09-review-progress R13, R14
        val change = cart()
        val index = summary(change).review!!
        val path = index.paths.getValue(index.markable.first { index.paths[it]!!.endsWith("isEmpty()") })
        marks.add(fileKey, listOf(ReviewedMark(fileKey, path, "0".repeat(64))))

        assertEquals("1 changed · 1 added", file(change).summary)
        assertEquals("1 changed · 1 added", file(change).summary)
        assertEquals("the stale mark stays", 1, marks.marksFor(fileKey).size)
    }

    fun `test R15 Hide Reviewed leaves out reviewed rows, counts them and keeps the file row`() {
        // changes-tree/09-review-progress R15, R17; changes-tree/04 R22
        val change = cart()
        markTitled(summary(change).review!!, "isEmpty")
        settings.hideReviewed = true

        val node = file(change)

        assertEquals("1 changed · 1 added · 1 hidden · 1 of 2 reviewed", node.summary)
        assertEquals(listOf("class Cart", "  method total()  changed"), rows(node))
    }

    fun `test R6 R7 R12 marking a file row marks every change and tells the outlines`() {
        // changes-tree/09-review-progress R6, R7, R12
        val change = cart()
        val published = mutableListOf<String>()
        project.messageBus.connect(testRootDisposable).subscribe(ReviewedMarks.CHANGED, ReviewedMarks.Listener { published += it })
        val node = file(change)
        val targets = ReviewedTreeMarks.targets(selected(node))
        assertTrue(ReviewedTreeMarks.canMark(targets))
        assertFalse(ReviewedTreeMarks.canUnmark(targets))

        ReviewedTreeMarks.mark(project, targets)

        assertEquals(listOf(fileKey), published)
        assertEquals(2, marks.marksFor(fileKey).size)
        assertEquals("1 changed · 1 added · all reviewed", file(change).summary)
    }

    fun `test R7 R12 marking a declaration or a container row marks only its changes, and an outline mark rebuilds the tree`() {
        // changes-tree/09-review-progress R7, R12
        val change = cart()
        var rebuilt = 0
        project.messageBus.connect(testRootDisposable).subscribe(ChangesViewModifier.TOPIC, ChangesViewModifier.ChangesViewModifierListener { rebuilt++ })
        val row = declarations(file(change)).single { it.item.title == "method isEmpty()" }

        ReviewedTreeMarks.mark(project, ReviewedTreeMarks.targets(selected(row)))

        assertTrue("a mark rebuilds the Changes tree", rebuilt > 0)
        assertEquals("1 changed · 1 added · 1 of 2 reviewed", file(change).summary)
        val container = declarations(file(change)).single { it.item.title == "class Cart" }
        ReviewedTreeMarks.mark(project, ReviewedTreeMarks.targets(selected(container)))
        assertEquals("1 changed · 1 added · all reviewed", file(change).summary)
    }

    fun `test R8 R9 unmark and clear, on several selected files`() {
        // changes-tree/09-review-progress R8, R9
        val first = cart()
        val second = cart("${project.basePath}/src/Other.java")
        val nodes = files(listOf(first, second))
        val both = ReviewedTreeMarks.targets(selected(*nodes.values.toTypedArray()))
        ReviewedTreeMarks.mark(project, both)
        assertEquals(2, marks.marksFor(fileKey).size)
        assertEquals(2, marks.marksFor(ReviewedMarks.keyOf("${project.basePath}/src/Other.java", project.basePath)!!).size)

        val again = files(listOf(first, second))
        val unmark = ReviewedTreeMarks.targets(selected(declarations(again.getValue(first)).single { it.item.title == "method total()" }))
        assertTrue(ReviewedTreeMarks.canUnmark(unmark))
        ReviewedTreeMarks.unmark(project, unmark)
        assertEquals(1, marks.marksFor(fileKey).size)

        val clear = ReviewedTreeMarks.targets(selected(*files(listOf(first, second)).values.toTypedArray()))
        assertTrue(ReviewedTreeMarks.canClear(clear))
        ReviewedTreeMarks.clear(project, clear)
        assertTrue(marks.marksFor(fileKey).isEmpty())
        assertEquals("1 changed · 1 added", file(first).summary)
    }

    fun `test R10 the actions are disabled without a summary, with a reason and with nothing to mark`() {
        // changes-tree/09-review-progress R10
        val text = Change(
            SimpleContentRevision("a\n", VcsUtil.getFilePath("${project.basePath}/notes.txt", false), "1"),
            SimpleContentRevision("b\n", VcsUtil.getFilePath("${project.basePath}/notes.txt", false), "2"),
        )
        val (root, _) = tree(listOf(text))
        val plain = root.depthFirstEnumeration().toList().filterIsInstance<ChangesBrowserChangeNode>().single()
        assertTrue("a row without a summary has no target", ReviewedTreeMarks.targets(selected(plain)).isEmpty())

        settings.limits = settings.limits.copy(maxChars = 10)
        val tooLarge = file(cart())
        assertTrue(tooLarge.summary.startsWith("not analyzed"))
        val targets = ReviewedTreeMarks.targets(selected(tooLarge))
        assertFalse(ReviewedTreeMarks.canMark(targets) || ReviewedTreeMarks.canUnmark(targets) || ReviewedTreeMarks.canClear(targets))
    }

    fun `test R11 the actions bind no shortcut and the menus get them`() {
        // changes-tree/09-review-progress R6, R11
        val manager = ActionManager.getInstance()
        for (id in listOf("SmartDiff.ChangesTree.MarkReviewed", "SmartDiff.ChangesTree.UnmarkReviewed", "SmartDiff.ChangesTree.ClearReviewed")) {
            assertTrue(id, manager.getAction(id).shortcutSet.shortcuts.isEmpty())
        }
        ReviewedTreeMenus.installNow()
        val menu = manager.getAction("ChangesViewPopupMenu") as com.intellij.openapi.actionSystem.DefaultActionGroup
        assertTrue(menu.containsAction(manager.getAction(ReviewedTreeMenus.GROUP_ID)))
        ReviewedTreeMenus.installNow()
        assertEquals("added once", 1, menu.getChildren(manager).count { it === manager.getAction(ReviewedTreeMenus.GROUP_ID) })
    }

    fun `test R17 the file row keeps its place and the tree's changes are the same`() {
        // changes-tree/09-review-progress R17
        val change = cart()
        val other = cart("${project.basePath}/src/Other.java")
        markTitled(summary(change).review!!, "isEmpty")
        files(listOf(change, other))
        val builder = TreeModelBuilder(project, NoneChangesGroupingFactory).setChanges(listOf(change, other), null)
        val before = builder.myRoot.depthFirstEnumeration().toList().filterIsInstance<ChangesBrowserChangeNode>().map { it.userObject }

        ChangesSummaryModifier(project).modifyTreeModelBuilder(builder)

        val after = builder.myRoot.depthFirstEnumeration().toList().filterIsInstance<ChangesBrowserChangeNode>()
        assertEquals(before, after.map { it.userObject })
        assertEquals(
            "the tree's changes are the files only",
            listOf(change, other),
            com.intellij.openapi.vcs.changes.ui.VcsTreeModelData.allUnder(builder.myRoot).userObjects(Change::class.java),
        )
    }

    fun `test R18 a review tree shows the same progress`() {
        // changes-tree/09-review-progress R18
        val change = cart()
        markTitled(summary(change).review!!, "isEmpty")
        val scope = service.createScope(testRootDisposable, refresh = {})

        service.summaries(listOf(change), scope)
        service.waitForSummaries()
        val summary = service.summaries(listOf(change), scope).single()!!

        assertEquals(" · 1 of 2 reviewed", service.review(summary, scope).progress.suffix)
    }

    fun `test R19 a file outside the project keeps tree marks in the tree's scope only`() {
        // changes-tree/09-review-progress R19
        val change = cart("/outside/Cart.java")
        val parent = Disposer.newDisposable()
        Disposer.register(testRootDisposable, parent)
        val scope = service.createScope(parent, refresh = {})
        service.summaries(listOf(change), scope)
        service.waitForSummaries()
        val summary = service.summaries(listOf(change), scope).single()!!
        assertNull(summary.review!!.fileKey)
        val review = service.review(summary, scope)
        val target = ReviewTarget(review, review.index!!, review.index!!.markable, isFileRow = true)

        ReviewedTreeMarks.mark(project, listOf(target))

        assertEquals(" · all reviewed", service.review(summary, scope).progress.suffix)
        assertTrue("nothing reaches the project's store", marks.state.marks.isEmpty())
        Disposer.dispose(parent)
        assertTrue(scope.localMarks.isEmpty())
    }

    private fun markTitled(index: ReviewIndex, name: String) {
        val node = index.markable.single { index.paths[it]!!.substringAfterLast('/').contains(name) }
        marks.add(fileKey, index.marksOf(listOf(node)))
    }

    private fun cart(path: String = this.path): Change {
        val file = VcsUtil.getFilePath(path, false)
        return Change(SimpleContentRevision(OLD_CART, file, "1"), SimpleContentRevision(NEW_CART, file, "2"))
    }

    private fun summary(change: Change): FileSummary {
        tree(listOf(change))
        service.waitForSummaries()
        return service.summaries(listOf(change)).single()!!
    }

    private fun tree(changes: List<Change>): Pair<ChangesBrowserNode<*>, Unit> {
        val builder = TreeModelBuilder(project, NoneChangesGroupingFactory).setChanges(changes, null)
        ChangesSummaryModifier(project).modifyTreeModelBuilder(builder)
        builder.build()
        return builder.myRoot to Unit
    }

    private fun files(changes: List<Change>): Map<Change, SummaryChangeNode> {
        tree(changes)
        service.waitForSummaries()
        val (root, _) = tree(changes)
        val nodes = root.depthFirstEnumeration().toList().filterIsInstance<SummaryChangeNode>()
        return changes.associateWith { change -> nodes.single { it.userObject === change } }
    }

    private fun file(change: Change): SummaryChangeNode = files(listOf(change)).getValue(change)

    private fun declarations(node: ChangesBrowserNode<*>): List<DeclarationNode> =
        node.preorderEnumeration().toList().filterIsInstance<DeclarationNode>()

    private fun rows(node: SummaryChangeNode): List<String> = declarations(node).map { row ->
        "  ".repeat(generateSequence(row.parent) { it.parent }.takeWhile { it is DeclarationNode }.count()) + row.item.label
    }

    /** A tree whose selection is [nodes], as the context menu sees it. */
    private fun selected(vararg nodes: ChangesBrowserNode<*>): Tree {
        val root = nodes.first().root as ChangesBrowserNode<*>
        return Tree(DefaultTreeModel(root)).apply { selectionPaths = nodes.map { TreePath(it.path) }.toTypedArray() }
    }

    private companion object {
        val OLD_CART = """
            class Cart {
                int total() {
                    return 1;
                }
            }
        """.trimIndent()

        val NEW_CART = """
            class Cart {
                int total() {
                    return 2;
                }

                boolean isEmpty() {
                    return total() == 0;
                }
            }
        """.trimIndent()
    }
}
