package io.github.agadek.smartdiff.ui.changes

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffDialogHints
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.DiffRequestPanel
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.chains.DiffRequestChain
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.merge.MergeRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.BooleanGetter
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolder
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesViewModifier
import com.intellij.openapi.vcs.changes.ChangesViewNodeAction
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProducer
import com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProvider
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.openapi.vcs.changes.ui.NoneChangesGroupingFactory
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.openapi.vcs.changes.ui.VcsTreeModelData
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import com.intellij.util.ThreeState
import com.intellij.util.ui.UIUtil
import com.intellij.vcsUtil.VcsUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationProvider
import io.github.agadek.smartdiff.engine.declarations.psi.properties.PropertiesDeclarationProvider
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import java.awt.Window
import java.util.concurrent.TimeUnit

/** The structural summary after each file in the Local Changes and Commit tree, and its declarations under it. */
class ChangesSummaryTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.showChangesDeclarations = true
        // The light project, and so the summary cache, is shared by the tests.
        ChangesSummaryService.getInstance(project).run {
            waitForSummaries()
            clear()
        }
    }

    override fun tearDown() {
        try {
            saved?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test the modifier is registered for the Changes view`() {
        assertTrue(ChangesViewModifier.KEY.getExtensions(project).any { it is ChangesSummaryModifier })
    }

    fun `test changes-tree 01 R19 a Markdown file row counts sections`() {
        // changes-tree/01-changes-tree-summary R19
        fun change(path: String) = Change(null, SimpleContentRevision("", VcsUtil.getFilePath(path, false), "2"))
        assertTrue(TreeSummaryText.countsSections(change("/repo/README.md")))
        assertTrue(TreeSummaryText.countsSections(change("/repo/docs/Guide.MARKDOWN")))
        assertFalse(TreeSummaryText.countsSections(change("/repo/src/Cart.kt")))
        assertFalse(TreeSummaryText.countsSections(change("/repo/notes.txt")))
        assertFalse("a name without an extension is looked up by name only", TreeSummaryText.countsSections(change("/repo/Makefile")))
    }

    fun `test changes-tree 01 R19 a Markdown row and its tooltip both count sections`() {
        // changes-tree/01-changes-tree-summary R19
        val readme = Change(null, SimpleContentRevision("", VcsUtil.getFilePath("/repo/README.md", false), "2"))
        val cart = Change(null, SimpleContentRevision("", VcsUtil.getFilePath("/repo/Cart.kt", false), "2"))
        val summary = "1 changed · 1 added · 1/2 reviewed"
        fun changesRow(change: Change) =
            SummaryChangeNode(project, ChangesBrowserNode.createChange(project, change) as ChangesBrowserChangeNode, summary)
        assertEquals("1 section changed · 1 added · 1/2 reviewed", changesRow(readme).tooltip)
        assertEquals(summary, changesRow(cart).tooltip)
        val reviewRow = ReviewSummaryNode(ChangesBrowserNode.createChange(project, readme), readme, summary)
        assertTrue(reviewRow.sections)
        assertEquals("1 section changed · 1 added · 1/2 reviewed", (reviewRow.node as ChangesBrowserChangeNode).tooltip)
        assertFalse(ReviewSummaryNode(ChangesBrowserNode.createRoot(), cart, summary).sections)
    }

    fun `test a changed file shows its summary once it is computed`() {
        // changes-tree/03-coverage-and-scale R8
        val change = modified("Cart.java", OLD_CART, NEW_CART)

        assertNull("the first tree is built before the summary is known", summaryNode(change))
        ChangesSummaryService.getInstance(project).waitForSummaries()

        val node = summaryNode(change)
        assertNotNull("the next tree shows the summary", node)
        assertEquals("1 changed · 1 added", node!!.summary)
        assertSame(change, node.userObject)
    }

    fun `test the row shows the file name and then the summary`() {
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change)!!

        val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
        node.render(renderer, false, false, false)

        val text = renderer.getCharSequence(false).toString()
        assertTrue(text, text.startsWith("Cart.java"))
        assertTrue(text, text.endsWith("1 changed · 1 added"))
    }

    fun `test a changed file lists its outline rows under it, which select no change`() {
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change)!!

        assertEquals(listOf("class Cart", "  method total()  changed", "  method isEmpty()  added"), rows(node))
        assertFalse("a file starts collapsed", node.shouldExpandByDefault())
        val declarations = node.preorderEnumeration().toList().filterIsInstance<DeclarationNode>()
        assertTrue(declarations.none { it.isMeaningfulNode })
        assertEquals("the file's checkbox and selection count only the change", listOf(change), VcsTreeModelData.allUnder(node).userObjects())
        assertSame(node, declarations.last().fileNode)
        assertEquals("class Cart / method isEmpty()", declarations.last().path.toString())
    }

    fun `test a declaration row is drawn as the outline draws it`() {
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val added = summaryNode(change)!!.preorderEnumeration().toList().filterIsInstance<DeclarationNode>().last()

        val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
        added.render(renderer, false, false, false)

        assertEquals("method isEmpty()  added", renderer.getCharSequence(false).toString())
        assertEquals("method isEmpty()  added", added.textPresentation)
    }

    fun `test opening a declaration shows the file's diff with the declaration selected in the outline`() {
        assertTrue(ChangesViewNodeAction.EP_NAME.getExtensions(project).any { it is DeclarationNodeAction })
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        val other = modified("Other.java", OLD_CART, NEW_CART)
        summaryNode(change, listOf(change, other))
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change, listOf(change, other))!!
        val added = node.preorderEnumeration().toList().filterIsInstance<DeclarationNode>().last()
        val action = DeclarationNodeAction(project)
        val shown = mutableListOf<DiffRequestChain>()
        // Only while the action runs: the diff panel itself needs the platform's own DiffManager.
        val recording = Disposer.newDisposable(testRootDisposable)
        ApplicationManager.getApplication().replaceService(DiffManager::class.java, RecordingDiffManager(shown), recording)
        // The platform's request has titles that map the light project's directory to disk, which it is not.
        ExtensionTestUtil.addExtensions(ChangeDiffRequestProvider.EP_NAME, listOf(UntitledRequests(listOf(change, other))), testRootDisposable)
        val viewers = mutableListOf<FrameDiffTool.DiffViewer>()
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                viewers += viewer
            }
        }), testRootDisposable)

        assertFalse("a file row is left to the platform", action.handleDoubleClick(node))
        assertTrue(action.handleDoubleClick(added))
        Disposer.dispose(recording)

        val chain = shown.single()
        assertEquals("the other changes of the tree are next to it", 2, chain.requests.size)
        assertEquals(0, chain.index)
        val request = chain.requests[chain.index].process(UserDataHolderBase(), EmptyProgressIndicator())
        val panel = DiffManager.getInstance().createRequestPanel(project, testRootDisposable, null)
        settings.showOutline = false
        settings.outlineMinimised = true
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { viewers.isNotEmpty() }, 10)
        val outline = OutlineController.of(viewers.last())!!
        PlatformTestUtil.waitWithEventsDispatching({ "no outline; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)

        assertTrue("the outline is shown even when it is off by default", outline.isOutlineVisible)
        assertFalse("a remembered minimized state does not hide the selected row", outline.isMinimised)
        assertTrue("the full panel is shown for the selected row", UIUtil.isAncestor(viewers.last().component, outline.panel))
        assertEquals("method isEmpty()  added", outline.panel.selectedItem()?.label)
        assertNull("the request selects the row once", request.getUserData(OutlinePath.KEY))
    }

    fun `test a declaration click opens the file's diff without context when the diff action cannot be loaded`() {
        // changes-tree/02-changes-tree-declarations R16
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val added = summaryNode(change)!!.preorderEnumeration().toList().filterIsInstance<DeclarationNode>().last()
        val chains = mutableListOf<DiffRequestChain>()
        val recording = Disposer.newDisposable(testRootDisposable)
        ApplicationManager.getApplication().replaceService(DiffManager::class.java, RecordingDiffManager(shownChains = chains), recording)
        val action = DeclarationNodeAction(project) { p, changes, index, key, value ->
            ChangesDiff.show(p, changes, index, key, value, "smartdiff.test.MissingAction", "smartdiff.test.MissingContext")
        }

        assertTrue("the fallback opens the file's diff", action.handleDoubleClick(added))
        Disposer.dispose(recording)

        val request = process(chains.single())
        assertNull("the fallback has no declaration context", request.getUserData(OutlinePath.KEY))
        assertTrue("the request is the file's own diff", request is SimpleDiffRequest)
        val contents = (request as SimpleDiffRequest).contents.map { it as DocumentContent }
        assertEquals(listOf(OLD_CART, NEW_CART), contents.map { it.document.text })
        assertTrue("the title names the file", request.title.orEmpty().contains("Cart.java"))
        // outline/63-snippet-comparisons R5: the request carries its change, so it is not a snippet comparison.
        assertSame(change, request.getUserData(CrossFileMoveService.changeKey()!!))
    }

    fun `test the fallback loads revision content off the EDT`() {
        // changes-tree/02-changes-tree-declarations R16
        val path = VcsUtil.getFilePath("/repo/Cart.java", false)
        val before = CheckedRevision(OLD_CART, path)
        val after = CheckedRevision(NEW_CART, path)
        val change = Change(before, after)
        val chains = mutableListOf<DiffRequestChain>()
        val recording = Disposer.newDisposable(testRootDisposable)
        ApplicationManager.getApplication().replaceService(DiffManager::class.java, RecordingDiffManager(shownChains = chains), recording)

        // The click runs on the EDT; the fallback must only build the lazy request there.
        var shown = false
        ApplicationManager.getApplication().invokeAndWait {
            shown = ChangesDiff.show(
                project,
                listOf(change),
                0,
                OutlinePath.KEY,
                "class Cart",
                "smartdiff.test.MissingAction",
                "smartdiff.test.MissingContext",
            )
        }
        Disposer.dispose(recording)

        assertTrue("the fallback opens the file's diff", shown)
        assertFalse("opening the diff does not read the revisions", before.read || after.read)
        val request = process(chains.single())
        assertTrue("the diff window reads both revisions", before.read && after.read)
        val contents = (request as SimpleDiffRequest).contents.map { it as DocumentContent }
        assertEquals(listOf(OLD_CART, NEW_CART), contents.map { it.document.text })
    }

    fun `test the diff action is looked up through the platform and plugin classloaders`() {
        val loaders = ChangesDiff.classLoaders()

        assertSame("the Changes view's platform loader is tried first", ChangesViewModifier::class.java.classLoader, loaders.first())
        assertTrue("the plugin's loader is next", loaders.contains(ChangesDiff::class.java.classLoader))
    }

    fun `test the version of a local file is its modification stamp`() {
        val file = myFixture.addFileToProject("Local.java", "class Local {}").virtualFile
        val revision = SimpleContentRevision("class Local {}", path(file), VcsRevisionNumber.NULL)

        val version = ChangesSummaryService.version(revision)

        assertTrue("a local file has a state to compare: $version", version.startsWith("local:"))
        assertFalse("a local file is not just its missing state", version == "local")
    }

    fun `test the version of a deleted local file is local`() {
        val file = myFixture.addFileToProject("Deleted.java", "class Deleted {}").virtualFile
        ApplicationManager.getApplication().runWriteAction { file.delete(testRootDisposable) }
        assertFalse(file.isValid)
        val revision = SimpleContentRevision("class Deleted {}", path(file), VcsRevisionNumber.NULL)

        assertEquals("local", ChangesSummaryService.version(revision))
    }

    fun `test the summary is the outline's summary line, or the reason it was not analyzed`() {
        // changes-tree/03-coverage-and-scale R7; outline/05-analysis-fallback R7
        val engine = EngineId("test")
        fun failed(reason: String?) = ComparisonResult(engine, "1", Status.FAILED, fallbackReason = reason)

        assertEquals("no structural changes", ChangesSummaryService.summary(ComparisonResult(engine, "1", Status.ANALYZED)))
        assertEquals("not analyzed: too large", ChangesSummaryService.summary(ComparisonResult(engine, "1", Status.TOO_LARGE)))
        assertEquals("not analyzed: timed out", ChangesSummaryService.summary(failed("timed out after 100 ms")))
        assertEquals("not analyzed: parse errors", ChangesSummaryService.summary(failed("the old side could not be parsed")))
        assertEquals("not analyzed: analysis failed", ChangesSummaryService.summary(failed("engine test failed: boom")))
        assertEquals("not analyzed: analysis failed", ChangesSummaryService.summary(failed(null)))
        assertNull(ChangesSummaryService.summary(ComparisonResult(engine, "1", Status.UNSUPPORTED)))
    }

    fun `test relationships 04 R19 a project file with a rename groups its usages as its diff does`() {
        // relationships/04-rename-grouping R19, R3
        val oldText = "class Order {\n    int total() { return 2; }\n    int twice() { return total() * 2; }\n}\n"
        val newText = "class Order {\n    int sum() { return 2; }\n    int twice() { return sum() * 2; }\n}\n"
        val file = myFixture.addFileToProject("Order.java", newText).virtualFile
        val change = Change(SimpleContentRevision(oldText, path(file), "1"), SimpleContentRevision(newText, path(file), "2"))
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change)!!

        assertTrue(node.summary, node.summary.contains("usages renamed"))
        assertFalse("the renamed usage is not a behaviour change: ${node.summary}", node.summary.contains("changed"))
        assertTrue(rows(node).toString(), rows(node).any { it.trim() == "method twice()  usages renamed" })

        // The same change outside the project keeps the engine's result (R3).
        val outside = modified("Order.java", oldText, newText)
        summaryNode(outside)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val engineOnly = summaryNode(outside)!!
        assertFalse(engineOnly.summary, engineOnly.summary.contains("usages renamed"))
    }

    fun `test relationships 04 R19 a usage pass that timed out is retried once`() {
        // relationships/04-rename-grouping R19, R17
        val service = ChangesSummaryService.getInstance(project)
        var calls = 0
        service.passRunner = { file, request, result ->
            calls++
            if (calls == 1) ReferencePass.Outcome(result, ReferencePass.Status.TIMED_OUT)
            else ReferencePass.run(project, file, request, result, Cancellation.NONE)
        }
        try {
            val change = renamedOrder("Timed.java")
            summaryNode(change)
            service.waitForSummaries()
            val first = summaryNode(change)!!
            assertFalse("a timed-out pass keeps the engine's labels: ${first.summary}", first.summary.contains("usages renamed"))

            Thread.sleep(ChangesSummaryService.RETRY_DELAY_MILLIS + 100)
            summaryNode(change)
            service.waitForSummaries()
            val retried = summaryNode(change)!!
            assertEquals(2, calls)
            assertTrue("the retry groups the usages: ${retried.summary}", retried.summary.contains("usages renamed"))
        } finally {
            service.passRunner = null
        }
    }

    fun `test relationships 04 R19 a usage pass skipped while indexing runs again when indexing ends`() {
        // relationships/04-rename-grouping R19
        val service = ChangesSummaryService.getInstance(project)
        var dumb = true
        service.passRunner = { file, request, result ->
            if (dumb) ReferencePass.Outcome(result, ReferencePass.Status.NOT_GROUPED, dumb = true)
            else ReferencePass.run(project, file, request, result, Cancellation.NONE)
        }
        try {
            val change = renamedOrder("Indexing.java")
            summaryNode(change)
            service.waitForSummaries()
            val first = summaryNode(change)!!
            assertFalse(first.summary, first.summary.contains("usages renamed"))

            dumb = false
            project.messageBus.syncPublisher(DumbService.DUMB_MODE).exitDumbMode()
            summaryNode(change)
            service.waitForSummaries()
            val after = summaryNode(change)!!
            assertTrue("the summary is computed again with the pass: ${after.summary}", after.summary.contains("usages renamed"))
        } finally {
            service.passRunner = null
        }
    }

    fun `test relationships 04 R19 a usage pass skipped just before indexing ends runs again`() {
        // relationships/04-rename-grouping R19: indexing ends while the file is still being summarized, so the summary is
        // not in the cache yet when the end of indexing drops the ungrouped ones.
        val service = ChangesSummaryService.getInstance(project)
        var calls = 0
        service.passRunner = { file, request, result ->
            calls++
            if (calls == 1) {
                // Called on the summary thread: publishing the platform's event here would wait on the EDT this test holds.
                service.indexingEnded()
                ReferencePass.Outcome(result, ReferencePass.Status.NOT_GROUPED, dumb = true)
            } else {
                ReferencePass.run(project, file, request, result, Cancellation.NONE)
            }
        }
        try {
            val change = renamedOrder("LateIndexing.java")
            summaryNode(change)
            service.waitForSummaries()
            summaryNode(change)
            service.waitForSummaries()
            val after = summaryNode(change)!!
            assertEquals(2, calls)
            assertTrue("the summary is computed again with the pass: ${after.summary}", after.summary.contains("usages renamed"))
        } finally {
            service.passRunner = null
        }
    }

    fun `test relationships 04 R19 a usage pass skipped when indexing ends just before the summary is stored runs again`() {
        // relationships/04-rename-grouping R19: indexing ends after the pass, while the summary is not stored yet.
        val service = ChangesSummaryService.getInstance(project)
        var calls = 0
        var ended = false
        service.passRunner = { file, request, result ->
            calls++
            if (calls == 1) ReferencePass.Outcome(result, ReferencePass.Status.NOT_GROUPED, dumb = true)
            else ReferencePass.run(project, file, request, result, Cancellation.NONE)
        }
        service.beforeStore = {
            if (!ended) {
                ended = true
                service.indexingEnded()
            }
        }
        try {
            val change = renamedOrder("StoreIndexing.java")
            summaryNode(change)
            service.waitForSummaries()
            summaryNode(change)
            service.waitForSummaries()
            val after = summaryNode(change)!!
            assertEquals(2, calls)
            assertTrue("the summary is computed again with the pass: ${after.summary}", after.summary.contains("usages renamed"))
        } finally {
            service.passRunner = null
            service.beforeStore = null
        }
    }

    /** A change to a project Java file that renames `total` to `sum` and its one usage. */
    private fun renamedOrder(fileName: String): Change {
        val oldText = "class Order {\n    int total() { return 2; }\n    int twice() { return total() * 2; }\n}\n"
        val newText = "class Order {\n    int sum() { return 2; }\n    int twice() { return sum() * 2; }\n}\n"
        val file = myFixture.addFileToProject(fileName, newText).virtualFile
        return Change(SimpleContentRevision(oldText, path(file), "1"), SimpleContentRevision(newText, path(file), "2"))
    }

    fun `test relationships 04 R19 an engine result alone has no usage note`() {
        // relationships/04-rename-grouping R19: without the reference pass's evidence there is nothing to group
        val engine = EngineId("test")
        val renamed = ChangeNode(
            Subject.Declaration(DeclarationKind.METHOD, "sum", ""), TextRange(0, 1), TextRange(0, 1), Presence.MATCHED,
            renamedFrom = Subject.Declaration(DeclarationKind.METHOD, "total", ""),
        )
        val changed = ChangeNode(Subject.Declaration(DeclarationKind.METHOD, "twice", ""), TextRange(2, 3), TextRange(2, 3), Presence.MATCHED, content = Content.CHANGED)
        val result = ComparisonResult(engine, "1", Status.ANALYZED, changes = listOf(renamed, changed))

        val summary = ChangesSummaryService.summary(result)

        assertNotNull(summary)
        assertFalse(summary!!.contains("usage"))
        assertFalse(summary.contains("usages renamed"))
        assertEquals("1 changed", summary.substringBefore(" ·").trim())
    }

    fun `test R11 a fallback file gets a summary with its structure-view note`() {
        // languages/06-structure-view-fallback R11
        ExtensionTestUtil.maskExtensions(
            DeclarationProvider.EP_NAME,
            DeclarationProvider.EP_NAME.extensionList.filterNot { it is PropertiesDeclarationProvider },
            testRootDisposable,
        )
        val change = modified("service.properties", "port=8080\n", "port=9090\n")

        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()

        val node = summaryNode(change)!!
        assertTrue("summary names the structure view: ${node.summary}", node.summary.endsWith(" · structure view"))
        assertTrue("the fallback file has declaration rows", node.childCount > 0)
        assertTrue("rows use the item names without a kind word: ${rows(node)}", rows(node).none { it.startsWith("item ") })
    }

    fun `test a file over the size limit says it was not analyzed`() {
        settings.limits = Limits.DEFAULT.copy(maxChars = 10)
        val change = modified("Cart.java", OLD_CART, NEW_CART)

        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()

        val node = summaryNode(change)!!
        assertEquals("not analyzed: too large", node.summary)
        assertEquals(0, node.childCount)
        assertTrue("no declaration rows, so no expand arrow", node.isLeaf)
    }

    fun `test a file over the time limit says it timed out`() {
        // changes-tree/03-coverage-and-scale R10
        val engine = SlowEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        settings.limits = Limits.DEFAULT.copy(timeoutMillis = 100)
        val change = modified("Cart.java", OLD_CART, NEW_CART)

        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()

        val node = summaryNode(change)!!
        assertEquals("not analyzed: timed out", node.summary)
        assertEquals(0, node.childCount)
        assertTrue("no declaration rows, so no expand arrow", node.isLeaf)
        assertTrue("the engine was canceled", engine.canceled)
        assertEquals(1, engine.calls)

        // The reason stays visible while one retry is queued after the delay.
        Thread.sleep(ChangesSummaryService.RETRY_DELAY_MILLIS + 100)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertEquals("a timeout retries once", 2, engine.calls)

        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertEquals("the retry is not repeated", 2, engine.calls)
    }

    fun `test added and deleted files and other languages get no summary`() {
        // changes-tree/03-coverage-and-scale R6 (changes-tree/06, implemented 2026-11-15: added/deleted files get summaries);
        // outline/05-analysis-fallback R8
        val added = Change(null, SimpleContentRevision(NEW_CART, VcsUtil.getFilePath("/src/New.java", false), "2"))
        val deleted = Change(SimpleContentRevision(OLD_CART, VcsUtil.getFilePath("/src/Old.java", false), "1"), null)
        val text = modified("notes.txt", "a\n", "b\n")

        listOf(added, deleted, text).forEach { summaryNode(it, listOf(added, deleted, text)) }
        ChangesSummaryService.getInstance(project).waitForSummaries()

        val addedNode = summaryNode(added, listOf(added, deleted, text))
        assertNotNull("an added file gets a summary", addedNode)
        assertTrue(addedNode!!.summary.contains("added"))
        val deletedNode = summaryNode(deleted, listOf(added, deleted, text))
        assertNotNull("a deleted file gets a summary", deletedNode)
        assertTrue(deletedNode!!.summary.contains("removed"))
        assertNull("an unsupported language gets no summary", summaryNode(text, listOf(added, deleted, text)))
    }

    fun `test engines 04 R19 the Changes tree never uses the line comparison`() {
        // engines/04-moved-lines R19: no engine, no Changes tree summary, whatever the line setting is.
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, emptyList(), testRootDisposable)
        ChangesSummaryService.getInstance(project).clear()
        val text = modified("notes.txt", "a\n", "b\n")
        val java = modified("Greeter.java", OLD_CART, NEW_CART)
        val changes = listOf(text, java)
        changes.forEach { summaryNode(it, changes) }
        ChangesSummaryService.getInstance(project).waitForSummaries()

        assertNull("a plain-text file gets no summary", summaryNode(text, changes))
        assertNull("a file in a language without an engine gets no summary", summaryNode(java, changes))
    }

    fun `test no summary is shown when the setting is off`() {
        // changes-tree/01-changes-tree-summary R12; changes-tree/04-hide-and-filter R3
        val change = modified("Cart.java", OLD_CART, NEW_CART)
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()

        settings.showChangesSummary = false
        val node = summaryNode(change)

        assertTrue("the row has no summary text", node == null || node.summary.isEmpty())
        if (node != null) {
            val renderer = ChangesBrowserNodeRenderer(project, BooleanGetter { false }, false)
            node.render(renderer, false, false, false)
            assertFalse("no summary or reason is drawn", renderer.getCharSequence(false).toString().contains("changed"))
            assertTrue("the declaration rows are still there", node.childCount > 0)
        }
    }

    fun `test the first 500 file nodes are summarized and the rest keep the platform row`() {
        // changes-tree/03-coverage-and-scale R1, R2, R3
        maskEngines(InstantEngine())
        val changes = files(ChangesSummaryModifier.MAX_FILES + 1)

        tree(changes)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val (_, nodes) = tree(changes)

        assertEquals(changes.size, nodes.size)
        assertTrue(
            "the first 500 file nodes are summarized",
            nodes.take(ChangesSummaryModifier.MAX_FILES).all { it is SummaryChangeNode },
        )
        assertTrue("the file after the limit keeps the platform's row", nodes.last() !is SummaryChangeNode)
        assertTrue("the file after the limit has no declaration rows", nodes.last().isLeaf && nodes.last().childCount == 0)
    }

    fun `test a rebuild summarizes the same 500 file nodes`() {
        // changes-tree/03-coverage-and-scale R4
        maskEngines(InstantEngine())
        val changes = files(ChangesSummaryModifier.MAX_FILES + 2)

        tree(changes)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val first = summarized(tree(changes).second)
        val second = summarized(tree(changes).second)

        assertEquals(ChangesSummaryModifier.MAX_FILES, first.size)
        assertEquals(first, second)
    }

    fun `test a file after the limit stays in the tree and opens like the platform's row`() {
        // changes-tree/03-coverage-and-scale R9
        maskEngines(InstantEngine())
        val changes = files(ChangesSummaryModifier.MAX_FILES + 1)

        tree(changes)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val (root, nodes) = tree(changes)
        val afterLimit = nodes.drop(ChangesSummaryModifier.MAX_FILES)
        assertTrue("the tree has a file after the limit", afterLimit.isNotEmpty())
        val last = afterLimit.first()
        val change = last.userObject as Change

        assertFalse("the file after the limit keeps the platform's row", last is SummaryChangeNode)
        assertTrue("the file is still selectable and includable", change in VcsTreeModelData.allUnder(root).userObjects())
        assertFalse("the platform's own action opens it, not the declaration action", DeclarationNodeAction(project).handleDoubleClick(last))
    }


    fun `test an added file gets a summary of its added declarations`() {
        // changes-tree/06 R1
        // changes-tree/06 R3
        // changes-tree/06 R4
        val addedText = """
            // header
            class Cart {
                void total() {
                }

                void isEmpty() {
                }
            }
        """.trimIndent()
        val added = Change(null, SimpleContentRevision(addedText, VcsUtil.getFilePath("/repo/AddedCart.java", false), "2"))
        summaryNode(added)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(added)!!
        assertTrue("summary counts added declarations: ${node.summary}", node.summary.contains("added"))
        assertEquals(
            listOf("class Cart  added", "  method total()  added", "  method isEmpty()  added"),
            rows(node),
        )
        val declarations = node.preorderEnumeration().toList().filterIsInstance<DeclarationNode>()
        assertTrue(declarations.all { io.github.agadek.smartdiff.ui.Tag.ADDED in it.item.tags })

        // A second case asserts that a reported file region is counted.
        val regionAdded = """
            package p;
            class Only {
            }
        """.trimIndent()
        val regionChange = Change(null, SimpleContentRevision(regionAdded, VcsUtil.getFilePath("/repo/Region.java", false), "2"))
        summaryNode(regionChange)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val regionNode = summaryNode(regionChange)
        assertNotNull(regionNode)
        assertTrue(regionNode!!.summary.contains("added"))
    }

    fun `test a deleted file gets a summary of its removed declarations`() {
        // changes-tree/06 R2
        // changes-tree/06 R3
        // changes-tree/06 R4
        val deletedText = """
            // header
            class Cart {
                void total() {
                }

                void isEmpty() {
                }
            }
        """.trimIndent()
        val deleted = Change(SimpleContentRevision(deletedText, VcsUtil.getFilePath("/repo/DeletedCart.java", false), "1"), null)
        summaryNode(deleted)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(deleted)!!
        assertTrue("summary counts removed declarations: ${node.summary}", node.summary.contains("removed"))
        assertEquals(
            listOf("class Cart  removed", "  method total()  removed", "  method isEmpty()  removed"),
            rows(node),
        )
        val declarations = node.preorderEnumeration().toList().filterIsInstance<DeclarationNode>()
        assertTrue(declarations.all { io.github.agadek.smartdiff.ui.Tag.REMOVED in it.item.tags })
    }

    fun `test an empty added file keeps the platform row`() {
        // changes-tree/06 R1
        // changes-tree/06 R2
        val added = Change(null, SimpleContentRevision("", VcsUtil.getFilePath("/repo/Empty.java", false), "2"))
        summaryNode(added)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertNull("an empty added file has no summary", summaryNode(added))
    }

    fun `test a declaration row of an added or deleted file falls back to the file diff`() {
        // changes-tree/06 R7
        val addedText = """
            class Cart {
                void total() {
                }
            }
        """.trimIndent()
        val change = Change(null, SimpleContentRevision(addedText, VcsUtil.getFilePath("/repo/Fallback.java", false), "2"))
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val added = summaryNode(change)!!.preorderEnumeration().toList().filterIsInstance<DeclarationNode>().first()
        val chains = mutableListOf<DiffRequestChain>()
        val recording = Disposer.newDisposable(testRootDisposable)
        ApplicationManager.getApplication().replaceService(DiffManager::class.java, RecordingDiffManager(shownChains = chains), recording)
        val action = DeclarationNodeAction(project) { p, changes, index, key, value ->
            ChangesDiff.show(p, changes, index, key, value, "smartdiff.test.MissingAction", "smartdiff.test.MissingContext")
        }

        assertTrue("the fallback opens the file's diff", action.handleDoubleClick(added))
        Disposer.dispose(recording)

        val request = process(chains.single())
        assertNull("the fallback has no declaration context", request.getUserData(OutlinePath.KEY))
    }

    fun `test a renamed file keeps the modified-file summary`() {
        // changes-tree/06 R9
        val path1 = VcsUtil.getFilePath("/repo/OldName.java", false)
        val path2 = VcsUtil.getFilePath("/repo/NewName.java", false)
        val change = Change(SimpleContentRevision(OLD_CART, path1, "1"), SimpleContentRevision(NEW_CART, path2, "2"))
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change)
        assertNotNull(node)
        assertTrue(node!!.summary.contains("changed") || node.summary.contains("added"))
    }

    fun `test a moved file keeps the modified-file summary`() {
        // changes-tree/06 R9
        val path1 = VcsUtil.getFilePath("/old/Cart.java", false)
        val path2 = VcsUtil.getFilePath("/new/Cart.java", false)
        val change = Change(SimpleContentRevision(OLD_CART, path1, "1"), SimpleContentRevision(NEW_CART, path2, "2"))
        summaryNode(change)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(change)
        assertNotNull(node)
        assertTrue(node!!.summary.contains("changed") || node.summary.contains("added"))
    }

    fun `test a binary or unsupported added file has no summary`() {
        // changes-tree/06 R10
        val added = Change(null, SimpleContentRevision("hello", VcsUtil.getFilePath("/repo/image.png", false), "2"))
        summaryNode(added)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertNull(summaryNode(added))
    }

    fun `test a too-large added file shows the reason`() {
        // changes-tree/06 R11
        settings.limits = Limits.DEFAULT.copy(maxChars = 10)
        val added = Change(null, SimpleContentRevision(NEW_CART, VcsUtil.getFilePath("/repo/Large.java", false), "2"))
        summaryNode(added)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summaryNode(added)!!
        assertEquals("not analyzed: too large", node.summary)
        assertEquals(0, node.childCount)
    }

    fun `test added and deleted files count toward the 500-file limit`() {
        // changes-tree/06 R12
        maskEngines(InstantEngine())
        val first = (1..ChangesSummaryModifier.MAX_FILES).map { i ->
            val name = "File$i.java"
            if (i % 2 == 0) Change(null, SimpleContentRevision(NEW_CART, VcsUtil.getFilePath("/repo/$name", false), "2"))
            else Change(SimpleContentRevision(OLD_CART, VcsUtil.getFilePath("/repo/$name", false), "1"), null)
        }
        val after = Change(null, SimpleContentRevision(NEW_CART, VcsUtil.getFilePath("/repo/After.java", false), "2"))
        val changes = first + after

        tree(changes)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val (_, nodes) = tree(changes)

        assertTrue(nodes.take(ChangesSummaryModifier.MAX_FILES).all { it is SummaryChangeNode })
        assertTrue(nodes.last() !is SummaryChangeNode)
    }

    fun `test an added file's summary is computed off the EDT`() {
        // changes-tree/06 R13
        val path = VcsUtil.getFilePath("/repo/CheckedAdded.java", false)
        val added = Change(null, CheckedRevision(NEW_CART, path))
        summaryNode(added)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertNotNull(summaryNode(added))

        val deletedPath = VcsUtil.getFilePath("/repo/CheckedDeleted.java", false)
        val deleted = Change(CheckedRevision(OLD_CART, deletedPath), null)
        summaryNode(deleted)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertNotNull(summaryNode(deleted))
    }

    fun `test an edit to an added file gives it a new summary`() {
        // changes-tree/06 R14
        val path = VcsUtil.getFilePath("/repo/Edited.java", false)
        val v1 = Change(null, SimpleContentRevision("class A {}", path, "2"))
        summaryNode(v1)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val s1 = summaryNode(v1)!!.summary
        val v2 = Change(null, SimpleContentRevision("class A { void m() {} }", path, "3"))
        summaryNode(v2)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val s2 = summaryNode(v2)!!.summary
        assertTrue("a changed new-side version is a new cache key", s1 != s2)

        val deleted = Change(SimpleContentRevision("class A {}", path, "1"), null)
        summaryNode(deleted)
        ChangesSummaryService.getInstance(project).waitForSummaries()
        assertNotNull("an added and a deleted file at the same path do not share an entry", summaryNode(deleted))
    }


    private fun maskEngines(vararg engines: ComparisonEngine) {
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, engines.map(::factory), testRootDisposable)
    }

    private fun files(count: Int): List<Change> = (1..count).map { modified("File$it.java", OLD_CART, NEW_CART) }

    /**
     * Builds the tree for [changes] as the Changes view does. The file nodes are taken before the platform sorts
     * the model, in the depth-first order the modifier walks.
     */
    private fun tree(changes: List<Change>): Pair<ChangesBrowserNode<*>, List<ChangesBrowserChangeNode>> {
        val builder = TreeModelBuilder(project, NoneChangesGroupingFactory).setChanges(changes, null)
        ChangesSummaryModifier(project).modifyTreeModelBuilder(builder)
        val nodes = builder.myRoot.depthFirstEnumeration().toList().filterIsInstance<ChangesBrowserChangeNode>()
        builder.build()
        return builder.myRoot to nodes
    }

    /** Runs the lazy request on a pool thread, as the diff window does. */
    private fun process(chain: DiffRequestChain): DiffRequest {
        val producer = chain.requests.single()
        return ApplicationManager.getApplication()
            .executeOnPooledThread<DiffRequest> { producer.process(UserDataHolderBase(), EmptyProgressIndicator()) }
            .get(10, TimeUnit.SECONDS)
    }

    private fun summarized(nodes: List<ChangesBrowserChangeNode>): List<String> =
        nodes.filterIsInstance<SummaryChangeNode>()
            .map { (it.userObject as Change).afterRevision!!.file.name }

    /** An engine that analyzes every file at once, so a large tree needs no real comparison. */
    private class InstantEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.instant")
        override val displayName = "Instant (test)"
        override val version = "1"

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult =
            ComparisonResult(
                id,
                version,
                Status.ANALYZED,
                changes = listOf(
                    io.github.agadek.smartdiff.engine.api.ChangeNode(
                        io.github.agadek.smartdiff.engine.api.Subject.Declaration(
                            io.github.agadek.smartdiff.engine.api.DeclarationKind.CLASS,
                            "X",
                            null,
                        ),
                        io.github.agadek.smartdiff.engine.api.TextRange(0, 1).takeIf { request.oldText.isNotEmpty() },
                        io.github.agadek.smartdiff.engine.api.TextRange(0, 1).takeIf { request.newText.isNotEmpty() },
                        when {
                            request.oldText.isEmpty() -> io.github.agadek.smartdiff.engine.api.Presence.ADDED
                            request.newText.isEmpty() -> io.github.agadek.smartdiff.engine.api.Presence.REMOVED
                            else -> io.github.agadek.smartdiff.engine.api.Presence.MATCHED
                        },
                        content = when {
                            request.oldText.isEmpty() || request.newText.isEmpty() -> io.github.agadek.smartdiff.engine.api.Content.CHANGED
                            else -> io.github.agadek.smartdiff.engine.api.Content.CHANGED
                        },
                    ),
                ),
            )
    }

    private fun modified(fileName: String, oldText: String, newText: String): Change {
        val path = VcsUtil.getFilePath("/repo/$fileName", false)
        return Change(SimpleContentRevision(oldText, path, "1"), SimpleContentRevision(newText, path, "2"))
    }

    /** A path that resolves to [file], which the local path of a light test file does not. */
    private fun path(file: VirtualFile): FilePath =
        object : FilePath by VcsUtil.getFilePath(file.path, false) {
            override fun getVirtualFile(): VirtualFile = file
        }

    /** Builds the tree for [changes] as the Changes view does and returns the row of [change] if it has a summary. */
    private fun summaryNode(change: Change, changes: List<Change> = listOf(change)): SummaryChangeNode? {
        val builder = TreeModelBuilder(project, NoneChangesGroupingFactory).setChanges(changes, null)
        ChangesSummaryModifier(project).modifyTreeModelBuilder(builder)
        builder.build()
        val all = builder.myRoot.depthFirstEnumeration().toList().filterIsInstance<ChangesBrowserChangeNode>()
        assertEquals("every change keeps one row", changes.size, all.size)
        return all.filterIsInstance<SummaryChangeNode>().firstOrNull { it.userObject === change }
    }

    /** The rows under [node], indented by depth. */
    private fun rows(node: SummaryChangeNode): List<String> {
        val rows = mutableListOf<String>()
        fun visit(parent: ChangesBrowserNode<*>, depth: Int) {
            for (child in parent.children().toList()) {
                child as DeclarationNode
                rows += "  ".repeat(depth) + child.item.label
                visit(child, depth + 1)
            }
        }
        visit(node, 0)
        return rows
    }

    /** A factory for an engine that is not in the plugin's own extensions. */
    private fun factory(engine: ComparisonEngine) = object : ComparisonEngineFactory {
        override fun create(project: Project?): ComparisonEngine = engine
    }

    /** Never finishes; it checks for cancellation until it is canceled. */
    private class SlowEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.slow")
        override val displayName = "Slow (test)"
        override val version = "1"

        @Volatile
        var canceled = false

        @Volatile
        var calls = 0

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            while (true) {
                try {
                    cancellation.checkCanceled()
                } catch (e: Throwable) {
                    canceled = true
                    throw e
                }
                Thread.sleep(5)
            }
        }
    }

    /** The platform's diff request for [changes], without the titles that need a project on disk. */
    private class UntitledRequests(private val changes: List<Change>) : ChangeDiffRequestProvider {
        override fun isEquals(change1: Change, change2: Change): ThreeState = ThreeState.UNSURE
        override fun canCreate(project: Project?, change: Change): Boolean = changes.any { it === change }
        override fun process(presentable: ChangeDiffRequestProducer, context: UserDataHolder, indicator: ProgressIndicator): DiffRequest {
            val change = presentable.change
            val project = presentable.project
            return SimpleDiffRequest(
                presentable.name,
                ChangeDiffRequestProducer.createContent(project, change.beforeRevision, context, indicator),
                ChangeDiffRequestProducer.createContent(project, change.afterRevision, context, indicator),
                "old",
                "new",
            )
        }
    }

    /** Records the diffs the platform's diff action shows instead of opening windows. */
    private class RecordingDiffManager(
        private val shownChains: MutableList<DiffRequestChain> = mutableListOf(),
        private val shownRequests: MutableList<DiffRequest> = mutableListOf(),
    ) : DiffManager() {

        override fun showDiff(project: Project?, request: DiffRequest) {
            shownRequests += request
        }

        override fun showDiff(project: Project?, request: DiffRequest, hints: DiffDialogHints) {
            shownRequests += request
        }

        override fun showDiff(project: Project?, requests: DiffRequestChain, hints: DiffDialogHints) {
            shownChains += requests
        }

        override fun createRequestPanel(project: Project?, parent: Disposable, window: Window?): DiffRequestPanel = error("unexpected")
        override fun showMerge(project: Project?, request: MergeRequest) { error("unexpected") }
    }

    private companion object {
        val OLD_CART = """
            // cart
            class Cart {
                int total() {
                    return 1;
                }
            }
        """.trimIndent()

        val NEW_CART = """
            // cart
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

/** A revision whose content can only be read off the EDT, as a committed revision in the Changes view is. */
internal class CheckedRevision(private val text: String, file: FilePath) : ContentRevision {
    private val delegate = SimpleContentRevision(text, file, "1")

    @Volatile
    var read = false

    override fun getContent(): String {
        if (ApplicationManager.getApplication().isDispatchThread) {
            throw AssertionError("revision content is read on the EDT")
        }
        read = true
        return text
    }

    override fun getFile(): FilePath = delegate.file

    override fun getRevisionNumber(): VcsRevisionNumber = delegate.revisionNumber
}
