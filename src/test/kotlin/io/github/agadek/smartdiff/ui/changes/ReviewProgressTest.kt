package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.util.BooleanGetter
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesViewModifier
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.openapi.vcs.changes.ui.NoneChangesGroupingFactory
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.treeStructure.Tree
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.ReviewedMarksState
import io.github.agadek.smartdiff.ui.ShowOnly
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
        settings.showChangesDeclarations = true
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

    fun `test R1 R4 R13 R20 one mark shows the N over M reviewed progress and the reviewed label`() {
        // changes-tree/09-review-progress R1, R4, R13, R20
        val change = cart()
        val index = summary(change).review!!
        markTitled(index, "isEmpty")

        val node = file(change)

        assertEquals("1 changed · 1 added · 1/2 reviewed", node.summary)
        assertEquals(listOf("class Cart", "  method total()  changed", "  method isEmpty()  added, reviewed"), rows(node))
    }

    fun `test R1 R2 R3 R21 a file row draws its progress before the name and the reviewed text only in the tooltip`() {
        // changes-tree/09-review-progress R1, R2, R3, R21
        val change = cart()
        val index = summary(change).review!!

        val plain = render(file(change))
        assertFalse("no ring without a reviewed change", plain.icon is ReviewProgressIcon)

        markTitled(index, "isEmpty")
        val partly = file(change)
        val drawn = render(partly)
        assertEquals(ReviewProgressIcon(plain.icon, 1, 2), drawn.icon)
        assertEquals("a selected row tells the ring", ReviewProgressIcon(plain.icon, 1, 2, selected = true), render(partly, selected = true).icon)
        assertEquals("the row's text is as without marks", plain.getCharSequence(false).toString(), drawn.getCharSequence(false).toString())
        assertEquals("1 changed · 1 added · 1/2 reviewed", drawn.toolTipText)
        assertEquals("1 changed · 1 added · 1/2 reviewed", partly.tooltip)

        marks.add(fileKey, index.marksOf(index.markable))
        assertTrue((render(file(change)).icon as ReviewProgressIcon).isDone)
    }

    private fun render(node: ChangesBrowserNode<*>, selected: Boolean = false): ChangesBrowserNodeRenderer =
        ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false).also { node.render(it, selected, false, false) }

    fun `test R2 R5 every change reviewed gives all reviewed and a reviewed container`() {
        // changes-tree/09-review-progress R2, R5
        val change = cart()
        val index = summary(change).review!!
        marks.add(fileKey, index.marksOf(index.markable))

        val node = file(change)

        assertEquals("1 changed · 1 added · all reviewed", node.summary)
        assertEquals(listOf("class Cart  reviewed", "  method total()  changed, reviewed", "  method isEmpty()  added, reviewed"), rows(node))
    }

    fun `test changes-tree 09 R13 outline 39 R6 a mark on other text is changed since review, and a tree rebuild keeps it`() {
        // changes-tree/09-review-progress R13, R14; outline/39-changed-since-review R6; outline/12 R18
        val change = cart()
        val index = summary(change).review!!
        val path = index.paths.getValue(index.markable.first { index.paths[it]!!.endsWith("isEmpty()") })
        marks.add(fileKey, listOf(ReviewedMark(fileKey, path, "0".repeat(64), context = index.context!!.key)))

        assertEquals("1 changed · 1 added · 1 changed since review", file(change).summary)
        val node = file(change)
        assertEquals("1 changed · 1 added · 1 changed since review", node.summary)
        assertEquals(
            listOf("class Cart", "  method total()  changed", "  method isEmpty()  added, changed since review"),
            rows(node),
        )
        assertEquals("the stale mark stays", listOf(ReviewedMark.REVIEWED), marks.marksFor(fileKey).map { it.state })
    }

    fun `test changes-tree 04 R24 Changed Since Review Only hides the other rows of the tree`() {
        // changes-tree/04-hide-and-filter R24; outline/39-changed-since-review R5
        val change = cart()
        val index = summary(change).review!!
        val path = index.paths.getValue(index.markable.first { index.paths[it]!!.endsWith("isEmpty()") })
        marks.add(fileKey, listOf(ReviewedMark(fileKey, path, "0".repeat(64), context = index.context!!.key)))
        settings.showOnly = ShowOnly.CHANGED_SINCE_REVIEW

        val node = file(change)

        assertEquals(listOf("class Cart", "  method isEmpty()  added, changed since review"), rows(node))
        assertEquals("1 changed · 1 added · 1 hidden · 1 changed since review", node.summary)
    }

    fun `test outline 12 R18 a mark on other text from another review is only read by the tree`() {
        // outline/12-reviewed-marks R18; changes-tree/09-review-progress R13
        val change = cart()
        val index = summary(change).review!!
        val path = index.paths.getValue(index.markable.first { index.paths[it]!!.endsWith("isEmpty()") })
        marks.add(fileKey, listOf(ReviewedMark(fileKey, path, "0".repeat(64), context = "other|working")))

        assertEquals("1 changed · 1 added", file(change).summary)
        assertEquals("the mark stays", listOf(ReviewedMark.REVIEWED), marks.marksFor(fileKey).map { it.state })
    }

    fun `test R15 Hide Reviewed leaves out reviewed rows, counts them and keeps the file row`() {
        // changes-tree/09-review-progress R15, R17; changes-tree/04 R22
        val change = cart()
        markTitled(summary(change).review!!, "isEmpty")
        settings.hideReviewed = true

        val node = file(change)

        assertEquals("1 changed · 1 added · 1 hidden · 1/2 reviewed", node.summary)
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
        assertEquals("1 changed · 1 added · 1/2 reviewed", file(change).summary)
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

    fun `test changes-tree 13 R1 R2 R3 the menus keep the reviewed marks and put the rest in a submenu`() {
        // changes-tree/13-smart-diff-submenu R1 to R3
        val manager = ActionManager.getInstance()
        val group = manager.getAction(ReviewedTreeMenus.MENU_GROUP_ID) as com.intellij.openapi.actionSystem.DefaultActionGroup
        val top = group.getChildren(manager).filter { it !is com.intellij.openapi.actionSystem.Separator }.map { manager.getId(it) }
        assertEquals(listOf("SmartDiff.ChangesTree.MarkReviewed", "SmartDiff.ChangesTree.UnmarkReviewed", ReviewedTreeMenus.SUBMENU_ID), top)
        val submenu = manager.getAction(ReviewedTreeMenus.SUBMENU_ID) as com.intellij.openapi.actionSystem.DefaultActionGroup
        assertTrue(submenu.isPopup)
        assertEquals("SMART Diff", submenu.templatePresentation.text)
        assertEquals(
            listOf(
                "SmartDiff.ChangesTree.ReviewLater", "SmartDiff.ChangesTree.RemoveReviewLater", "SmartDiff.ChangesTree.ClearReviewed",
                "SmartDiff.ChangesTree.NextUnreviewedFile", "SmartDiff.ChangesTree.ShowOverview", "SmartDiff.ChangesTree.CopyStructuralSummary", "SmartDiff.ChangesTree.CopyRefactorings", "SmartDiff.ChangesTree.CompareMovedCode",
                "SmartDiff.ReviewComments",
            ),
            submenu.getChildren(manager).filter { it !is com.intellij.openapi.actionSystem.Separator }.map { manager.getId(it) },
        )
        ReviewedTreeMenus.installNow()
        for (id in ReviewedTreeMenus.MENU_IDS) {
            val menu = manager.getAction(id) as? com.intellij.openapi.actionSystem.DefaultActionGroup ?: continue
            assertFalse("$id has no separate copy group", menu.containsAction(manager.getAction(CopySummaryMenus.GROUP_ID)))
            assertFalse("$id has no separate comments group", menu.containsAction(manager.getAction("SmartDiff.ReviewComments")))
        }
    }

    fun `test changes-tree 13 R2 the comment actions hide outside a review tree`() {
        // changes-tree/13-smart-diff-submenu R2: in Local Changes the submenu's comment section shows nothing.
        val manager = ActionManager.getInstance()
        val comments = manager.getAction("SmartDiff.ReviewComments") as com.intellij.openapi.actionSystem.DefaultActionGroup
        val context = com.intellij.openapi.actionSystem.impl.SimpleDataContext.getProjectContext(project)
        for (action in comments.getChildren(manager)) {
            val event = com.intellij.testFramework.TestActionEvent.createTestEvent(action, context)
            action.update(event)
            assertFalse("${manager.getId(action)} is hidden in a plain tree", event.presentation.isVisible)
        }
    }

    fun `test changes-tree 13 R4 the view options have a SMART Diff header`() {
        // changes-tree/13-smart-diff-submenu R4
        val manager = ActionManager.getInstance()
        val group = manager.getAction("SmartDiff.ChangesTree") as com.intellij.openapi.actionSystem.DefaultActionGroup
        val first = group.getChildren(manager).first()
        assertTrue(first is com.intellij.openapi.actionSystem.Separator)
        assertEquals("SMART Diff", (first as com.intellij.openapi.actionSystem.Separator).text)
    }

    fun `test R11 the actions bind no shortcut and the menus get them`() {
        // changes-tree/09-review-progress R6, R11
        val manager = ActionManager.getInstance()
        for (id in listOf("SmartDiff.ChangesTree.MarkReviewed", "SmartDiff.ChangesTree.UnmarkReviewed", "SmartDiff.ChangesTree.ClearReviewed")) {
            assertTrue(id, manager.getAction(id).shortcutSet.shortcuts.isEmpty())
        }
        ReviewedTreeMenus.installNow()
        val menu = manager.getAction("ChangesViewPopupMenu") as com.intellij.openapi.actionSystem.DefaultActionGroup
        // changes-tree/13 R1: the menus get the reviewed marks with the "SMART Diff" submenu.
        assertTrue(menu.containsAction(manager.getAction(ReviewedTreeMenus.MENU_GROUP_ID)))
        ReviewedTreeMenus.installNow()
        assertEquals("added once", 1, menu.getChildren(manager).count { it === manager.getAction(ReviewedTreeMenus.MENU_GROUP_ID) })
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

        assertEquals(" · 1/2 reviewed", service.review(summary, scope).progress.suffix)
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

    fun `test outline 26 R31 a flagged row shows review later and the summary K for later`() {
        // outline/26-review-buttons R31 (R18 to R20, R29)
        val change = cart()
        val row = declarations(file(change)).single { it.item.title == "method isEmpty()" }

        ReviewedTreeMarks.flag(project, ReviewedTreeMarks.targets(selected(row)))

        assertEquals("1 changed · 1 added · 1 to review later", file(change).summary)
        assertEquals(listOf("class Cart", "  method total()  changed", "  method isEmpty()  added, review later"), rows(file(change)))
        val total = declarations(file(change)).single { it.item.title == "method total()" }
        ReviewedTreeMarks.mark(project, ReviewedTreeMarks.targets(selected(total)))
        assertEquals("1 changed · 1 added · 1/2 reviewed · 1 to review later", file(change).summary)
        val container = declarations(file(change)).single { it.item.title == "class Cart" }
        ReviewedTreeMarks.flag(project, ReviewedTreeMarks.targets(selected(container)))
        assertEquals("R19: every change flagged", listOf("class Cart  review later", "  method total()  changed, review later", "  method isEmpty()  added, review later"), rows(file(change)))
        assertEquals("R17: flagging removes the reviewed mark", "1 changed · 1 added · 2 to review later", file(change).summary)
    }

    fun `test outline 26 R32 Review Later and Remove Review Later follow the tree's rules`() {
        // outline/26-review-buttons R32 (changes-tree/09 R6 to R10)
        val change = cart()
        val file = file(change)
        val targets = ReviewedTreeMarks.targets(selected(file))
        assertTrue(ReviewedTreeMarks.canFlag(targets))
        assertFalse(ReviewedTreeMarks.canUnflag(targets))

        ReviewedTreeMarks.flag(project, targets)

        assertEquals(2, marks.marksFor(fileKey).count { it.isLater })
        val again = ReviewedTreeMarks.targets(selected(file(change)))
        assertFalse(ReviewedTreeMarks.canFlag(again))
        assertTrue(ReviewedTreeMarks.canUnflag(again))
        assertTrue("Mark as Reviewed still applies to a flagged change", ReviewedTreeMarks.canMark(again))
        ReviewedTreeMarks.unflag(project, again)
        assertTrue(marks.marksFor(fileKey).isEmpty())
        assertEquals("1 changed · 1 added", file(change).summary)

        val manager = ActionManager.getInstance()
        val group = manager.getAction(ReviewedTreeMenus.GROUP_ID) as com.intellij.openapi.actionSystem.DefaultActionGroup
        val ids = group.getChildren(manager).mapNotNull { manager.getId(it) }
        assertEquals(
            listOf("SmartDiff.ChangesTree.MarkReviewed", "SmartDiff.ChangesTree.UnmarkReviewed", "SmartDiff.ChangesTree.ReviewLater", "SmartDiff.ChangesTree.RemoveReviewLater", "SmartDiff.ChangesTree.ClearReviewed", "SmartDiff.ChangesTree.NextUnreviewedFile"),
            ids,
        )
        for (id in listOf("SmartDiff.ChangesTree.ReviewLater", "SmartDiff.ChangesTree.RemoveReviewLater")) {
            assertTrue(id, manager.getAction(id).shortcutSet.shortcuts.isEmpty())
        }
    }

    fun `test outline 26 R33 Show Only Review Later hides unflagged rows and keeps the file row`() {
        // outline/26-review-buttons R33
        val change = cart()
        val row = declarations(file(change)).single { it.item.title == "method isEmpty()" }
        ReviewedTreeMarks.flag(project, ReviewedTreeMarks.targets(selected(row)))
        settings.onlyReviewLater = true

        val node = file(change)

        assertEquals(listOf("class Cart", "  method isEmpty()  added, review later"), rows(node))
        assertEquals("the class is not counted as hidden", "1 changed · 1 added · 1 hidden · 1 to review later", node.summary)
        val hidden = cart("${project.basePath}/src/Other.java")
        assertTrue("a file with nothing flagged keeps its row", files(listOf(hidden)).getValue(hidden).summary.isNotEmpty())
    }

    fun `test outline 26 R36 Clear Reviewed Marks removes the file's flags too`() {
        // outline/26-review-buttons R36
        val change = cart()
        val row = declarations(file(change)).single { it.item.title == "method isEmpty()" }
        ReviewedTreeMarks.flag(project, ReviewedTreeMarks.targets(selected(row)))
        val targets = ReviewedTreeMarks.targets(selected(file(change)))
        assertTrue("a flag alone enables Clear", ReviewedTreeMarks.canClear(targets))

        val undo = ReviewedTreeMarks.clear(project, targets)

        assertTrue(marks.marksFor(fileKey).isEmpty())
        assertEquals("1 changed · 1 added", file(change).summary)

        // outline/54 R16: Undo puts the flag back.
        undo()
        assertTrue(marks.marksFor(fileKey).single().isLater)
    }

    fun `test outline 54 R15 clearing in a tree asks first and names the file`() {
        // outline/54-one-key-per-action R15
        val change = cart()
        val row = declarations(file(change)).single { it.item.title == "method isEmpty()" }
        ReviewedTreeMarks.mark(project, ReviewedTreeMarks.targets(selected(row)))
        val targets = ReviewedTreeMarks.targets(selected(file(change)))
        val action = ActionManager.getInstance().getAction("SmartDiff.ChangesTree.ClearReviewed") as ClearReviewedInTreeAction
        assertEquals("Clear Reviewed Marks…", action.templatePresentation.text)
        val questions = mutableListOf<String>()
        com.intellij.openapi.ui.TestDialogManager.setTestDialog({ message -> questions += message; com.intellij.openapi.ui.Messages.NO }, testRootDisposable)
        action.run(project, targets)
        assertEquals("Cancel keeps the marks", 1, marks.marksFor(fileKey).size)
        assertEquals(listOf("Remove every reviewed mark and review-later flag of ${fileKey.substringAfterLast('/')}?"), questions)
        com.intellij.openapi.ui.TestDialogManager.setTestDialog(com.intellij.openapi.ui.TestDialog.YES, testRootDisposable)
        action.run(project, targets)
        assertTrue(marks.marksFor(fileKey).isEmpty())
        assertEquals("Reviewed marks of 3 files cleared", io.github.agadek.smartdiff.ui.ClearMarks.done(listOf("a", "b", "c")))
    }

    fun `test outline 26 R30 the buttons show on a hovered declaration or file row and toggle its state`() {
        // outline/26-review-buttons R30
        val change = cart()
        val root = files(listOf(change)).getValue(change).root as ChangesBrowserNode<*>
        val tree = changesTree(root)
        val buttons = TreeReviewButtons.install(tree)
        assertSame("installed once", buttons, TreeReviewButtons.install(tree))

        val row = rowOf(tree) { it is DeclarationNode && it.item.title == "method isEmpty()" }
        buttons.hover(tree.getRowBounds(row).y + 1)
        assertTrue(buttons.isVisible)
        assertEquals("outline/26 R4: no comment button outside a pull or merge request tree", io.github.agadek.smartdiff.ui.RowButtons.buttons(false), buttons.buttons(tree.getPathForRow(row)))
        assertEquals("the right edge of the visible tree", tree.visibleRect.width, buttons.bounds.x + buttons.bounds.width)
        tree.setSelectionRow(0)
        buttons.click(io.github.agadek.smartdiff.ui.RowButtons.Button.REVIEWED)
        assertEquals("only the row's change is marked", 1, marks.marksFor(fileKey).size)
        assertEquals("the selection stays", 0, tree.minSelectionRow)

        val fileRow = rowOf(tree) { it is SummaryChangeNode }
        buttons.hover(tree.getRowBounds(fileRow).y + 1)
        assertTrue(buttons.isVisible)
        buttons.click(io.github.agadek.smartdiff.ui.RowButtons.Button.LATER)
        assertEquals("the whole file is flagged", 2, marks.marksFor(fileKey).count { it.isLater })
    }

    fun `test outline 26 R30 no buttons on a row without a summary, or with the setting off`() {
        // outline/26-review-buttons R30, R14
        val text = Change(
            SimpleContentRevision("a\n", VcsUtil.getFilePath("${project.basePath}/notes.txt", false), "1"),
            SimpleContentRevision("b\n", VcsUtil.getFilePath("${project.basePath}/notes.txt", false), "2"),
        )
        val (plainRoot, _) = tree(listOf(text))
        val plainTree = changesTree(plainRoot)
        val plainButtons = TreeReviewButtons.install(plainTree)
        plainButtons.hover(plainTree.getRowBounds(plainTree.rowCount - 1).y + 1)
        assertFalse("a row without a summary", plainButtons.isVisible)

        val change = cart()
        val tree = changesTree(files(listOf(change)).getValue(change).root as ChangesBrowserNode<*>)
        val buttons = TreeReviewButtons.install(tree)
        settings.showReviewButtons = false
        buttons.hover(tree.getRowBounds(rowOf(tree) { it is SummaryChangeNode }).y + 1)
        assertFalse("the setting off", buttons.isVisible)
    }

    fun `test outline 26 R30 the tooltips name the tree's actions and never Space`() {
        // outline/26-review-buttons R30, R5, R9
        val change = cart()
        val tree = changesTree(files(listOf(change)).getValue(change).root as ChangesBrowserNode<*>)
        val buttons = TreeReviewButtons.install(tree)
        val row = rowOf(tree) { it is DeclarationNode && it.item.title == "method isEmpty()" }
        buttons.hover(tree.getRowBounds(row).y + 1)
        val target = buttons.target()!!
        val reviewed = io.github.agadek.smartdiff.ui.RowButtons.Button.REVIEWED
        val later = io.github.agadek.smartdiff.ui.RowButtons.Button.LATER
        assertEquals("Mark as Reviewed", buttons.tooltip(reviewed, target))
        assertEquals("Review Later", buttons.tooltip(later, target))

        ReviewedTreeMarks.mark(project, listOf(target))
        val marked = ReviewedTreeMarks.targetOf(declarations(file(change)).single { it.item.title == "method isEmpty()" })!!
        assertEquals("Unmark Reviewed", buttons.tooltip(reviewed, marked))
        assertFalse(buttons.tooltip(reviewed, marked).contains("Space"))
    }

    fun `test outline 26 R30 R12 the buttons follow a scroll and hide when the pointer is gone`() {
        // outline/26-review-buttons R30, R12
        val change = cart()
        val tree = changesTree(files(listOf(change)).getValue(change).root as ChangesBrowserNode<*>)
        val pane = javax.swing.JScrollPane(tree)
        val rowHeight = tree.getRowBounds(0).height
        pane.setSize(800, rowHeight * 2 + pane.insets.top + pane.insets.bottom + pane.horizontalScrollBar.preferredSize.height)
        pane.doLayout()
        pane.viewport.doLayout()
        val buttons = TreeReviewButtons.install(tree)
        val isEmpty = rowOf(tree) { it is DeclarationNode && it.item.title == "method isEmpty()" }
        val total = rowOf(tree) { it is DeclarationNode && it.item.title == "method total()" }

        buttons.hover(tree.getRowBounds(total).y + 1)
        assertTrue(buttons.isVisible)
        // The row now under the pointer after a scroll gets the buttons.
        buttons.relocate(java.awt.Point(10, tree.getRowBounds(isEmpty).y + 1))
        assertEquals(tree.getRowBounds(isEmpty).y, buttons.bounds.y)
        assertEquals("method isEmpty()", (buttons.path?.lastPathComponent as? DeclarationNode)?.item?.title)

        // A scroll with no pointer over the tree hides them.
        pane.viewport.viewPosition = java.awt.Point(0, tree.getRowBounds(isEmpty).y)
        assertFalse(buttons.isVisible)
    }

    fun `test outline 26 R30 the buttons stay left of a scrollbar drawn over the tree`() {
        // outline/26-review-buttons R30: the new UI's scrollbar is not opaque and lies over the viewport.
        val change = cart()
        val tree = changesTree(files(listOf(change)).getValue(change).root as ChangesBrowserNode<*>)
        val pane = javax.swing.JScrollPane(tree)
        pane.setSize(800, 600)
        pane.doLayout()
        pane.viewport.doLayout()
        val bar = pane.verticalScrollBar
        bar.isOpaque = false
        bar.isVisible = true
        val viewport = pane.viewport.bounds
        bar.setBounds(viewport.x + viewport.width - 12, viewport.y, 12, viewport.height)
        val buttons = TreeReviewButtons.install(tree)
        val row = rowOf(tree) { it is DeclarationNode && it.item.title == "method isEmpty()" }

        val strip = buttons.strip(tree.getPathForRow(row))!!
        val barX = javax.swing.SwingUtilities.convertPoint(pane, bar.x, 0, tree).x
        assertEquals("right next to the scrollbar", barX, strip.x + strip.width)
        bar.isOpaque = true
        assertEquals("an opaque scrollbar is beside the viewport", tree.visibleRect.x + tree.visibleRect.width, buttons.strip(tree.getPathForRow(row))!!.let { it.x + it.width })
    }

    /** A Changes tree showing [root] with every row expanded, sized so its rows and buttons have room. */
    private fun changesTree(root: ChangesBrowserNode<*>): ChangesTree {
        val tree = object : ChangesTree(project, false, false) {
            override fun rebuildTree() = Unit
        }
        tree.model = DefaultTreeModel(root)
        tree.setSize(800, 600)
        var i = 0
        while (i < tree.rowCount) tree.expandRow(i++)
        return tree
    }

    private fun rowOf(tree: ChangesTree, predicate: (Any?) -> Boolean): Int =
        (0 until tree.rowCount).first { predicate(tree.getPathForRow(it).lastPathComponent) }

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
