package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.chains.SimpleDiffRequestChain
import com.intellij.diff.impl.CacheDiffRequestChainProcessor
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/**
 * Review navigation across the files of a diff window (outline/21): the diffs are shown by a
 * `CacheDiffRequestChainProcessor`, the processor of a diff window that shows several files, so "Compare Next File"
 * and "Compare Previous File" are the platform's own.
 */
class ReviewAcrossFilesTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        // The production data context of the window's components, from which 2026.3's global "Compare Next File" reads
        // the window's file list (DiffDataKeys.PREV_NEXT_FILE_ITERABLE).
        com.intellij.ide.impl.HeadlessDataManager.fallbackToProductionDataManager(testRootDisposable)
        savedSettings = settings.state
        settings.labelLegendHintShown = true
        // The end-of-review panel of outline/40 is under test in its own tests; these check the one-line message.
        settings.endOfReviewPanel = false
        ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        // Registered after the plugin's own extension, so the outline is attached when this one runs.
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            savedSettings?.let(settings::loadState)
            ReviewAcrossFiles.clock = System::currentTimeMillis
            ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 21 R2 R3 the second press opens the next file at its first unreviewed change`() {
        // outline/21-review-across-files R2, R3, R11, R13
        val a = file("A")
        val b = file("B")
        val c = file("C")
        val window = Window(a, b, c)
        val first = window.outline(a)
        select(first, "method hello()  changed")
        mark(first)
        assertEquals("method bye()  added", first.panel.selectedItem()?.label)
        mark(first)
        assertEquals("the hint follows the message", "All changes reviewed. Press again to go to the next file", first.panel.statusLine.text)
        assertFalse("the first press stays in the file", window.shown(b))

        // Another row between the presses cancels the second one (R11).
        select(first, "method hello()  changed, reviewed")
        mark(first)
        assertFalse(window.shown(b))
        assertEquals("All changes reviewed. Press again to go to the next file", first.panel.statusLine.text)

        mark(first)
        val second = window.outline(b)
        awaitSelection(second, "method hello()  changed")
        assertTrue("nothing is marked in the file entered (R13)", second.reviewed.reviewed.isEmpty())
        assertFalse(window.shown(c))
    }

    fun `test outline 21 R4 R6 a reviewed file is passed`() {
        // outline/21-review-across-files R4, R6, R13
        val a = file("A")
        val b = file("B")
        val c = file("C")
        markEverything(b)
        val window = Window(a, b, c)
        val first = window.outline(a)
        reviewToTheEnd(first)
        mark(first)
        val third = window.outline(c)
        awaitSelection(third, "method hello()  changed")
        assertTrue("the reviewed file was shown on the way", window.shown(b))
        assertEquals("Passed 1 reviewed file", third.panel.statusLine.text)
        assertTrue(third.reviewed.reviewed.isEmpty())
    }

    fun `test outline 26 R27 a file with only reviewed and flagged changes is passed`() {
        // outline/26-review-buttons R27
        val a = file("A")
        val b = file("B")
        val c = file("C")
        markAndFlag(b)
        val window = Window(a, b, c)
        val first = window.outline(a)
        reviewToTheEnd(first)
        mark(first)
        val third = window.outline(c)
        awaitSelection(third, "method hello()  changed")
        assertTrue("the file was shown on the way", window.shown(b))
        assertEquals("Passed 1 reviewed file", third.panel.statusLine.text)
    }

    fun `test outline 21 R5 R10 it stops at a file without an outline and goes on at once from there`() {
        // outline/21-review-across-files R5, R10
        settings.compareLinesWithoutEngine = false
        val a = file("A")
        val text = SimpleDiffRequest(
            "notes.txt",
            DiffContents.vcsRevision(project, "one\n", "/repo/notes.txt"),
            DiffContents.vcsRevision(project, "two\n", "/repo/notes.txt"),
            "abc123",
            "def456",
        )
        val c = file("C")
        val window = Window(a, text, c)
        val first = window.outline(a)
        reviewToTheEnd(first)
        mark(first)
        val plain = window.viewer(text)
        assertNull("no outline for plain text", OutlineController.of(plain))
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("it stops there", window.shown(c))

        val context = window.context(plain)
        assertTrue("offered without a change row", isOffered(MARK_AND_NEXT, context))
        assertTrue(isOffered(PREVIOUS_CHANGE, context))
        perform(MARK_AND_NEXT, context)
        val third = window.outline(c)
        awaitSelection(third, "method hello()  changed")
    }

    fun `test outline 21 R7 R12 the last file shows the message without a second press`() {
        // outline/21-review-across-files R7, R12
        val a = file("A")
        val b = file("B")
        markEverything(b)
        val window = Window(a, b)
        val first = window.outline(a)
        reviewToTheEnd(first)
        mark(first)
        val second = window.outline(b)
        PlatformTestUtil.waitWithEventsDispatching(
            { "no message; the status line says ${second.panel.statusLine.text}" },
            { second.panel.statusLine.text == "All changes reviewed" },
            10,
        )
        second.panel.stopStatusMessage()
        mark(second)
        assertEquals("no file after the last one", "All changes reviewed", second.panel.statusLine.text)
    }

    fun `test outline 40 R2 R3 R7 the panel at the end of the last file keeps the passed files`() {
        // outline/40-end-of-review R2, R3, R7, R8
        settings.endOfReviewPanel = true
        val a = file("A")
        val b = file("B")
        val c = file("C")
        markEverything(b)
        markEverything(c)
        val window = Window(a, b, c)
        val first = window.outline(a)
        reviewToTheEnd(first)
        assertNull("R2: a next file is still to go, so no panel", first.panel.endOfReview)
        assertEquals("All changes reviewed. Press again to go to the next file", first.panel.statusLine.text)

        mark(first)
        val third = window.outline(c)
        PlatformTestUtil.waitWithEventsDispatching("no panel in the last file", { third.panel.endOfReview != null }, 10)
        val title = "Passed 1 reviewed file. All 2 changes reviewed"
        assertEquals("R3", title, third.panel.endOfReview!!.accessibleContext.accessibleName)

        // R3, R7: a rebuild keeps the note while the panel stays up.
        settings.quieterOutlineRows = !settings.quieterOutlineRows
        publishSettings()
        assertEquals(title, third.panel.endOfReview?.accessibleContext?.accessibleName)

        // R7: switching review navigation off takes the panel away.
        settings.reviewNavigation = false
        publishSettings()
        assertNull(third.panel.endOfReview)
    }

    fun `test outline 21 R8 R9 next and previous change cross files`() {
        // outline/21-review-across-files R8, R9
        val a = file("A")
        val b = file("B")
        val window = Window(a, b)
        val first = window.outline(a)
        select(first, "method bye()  added")
        perform(NEXT_CHANGE, first)
        assertEquals("Press again to go to the next file", first.panel.statusLine.text)
        assertEquals("method bye()  added", first.panel.selectedItem()?.label)
        perform(NEXT_CHANGE, first)
        val second = window.outline(b)
        awaitSelection(second, "method hello()  changed")

        perform(PREVIOUS_CHANGE, second)
        assertEquals("Press again to go to the previous file", second.panel.statusLine.text)
        val before = created.size
        perform(PREVIOUS_CHANGE, second)
        val back = window.outline(a, since = before)
        awaitSelection(back, "method bye()  added")
        perform(PREVIOUS_CHANGE, back)
        assertEquals("the first change of the first file stays", "method hello()  changed", back.panel.selectedItem()?.label)
        perform(PREVIOUS_CHANGE, back)
        assertEquals("no file before the first one", "method hello()  changed", back.panel.selectedItem()?.label)
    }

    fun `test outline 21 R14 with the setting off the actions stop at the end of the file`() {
        // outline/21-review-across-files R14, R15
        settings.reviewAcrossFiles = false
        val a = file("A")
        val b = file("B")
        val window = Window(a, b)
        val first = window.outline(a)
        reviewToTheEnd(first)
        assertEquals("All changes reviewed", first.panel.statusLine.text)
        mark(first)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("All changes reviewed", first.panel.statusLine.text)
        assertFalse(window.shown(b))
        select(first, "method bye()  added, reviewed")
        perform(NEXT_CHANGE, first)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse(window.shown(b))

        // The setting applies at the next press (R15).
        settings.reviewAcrossFiles = true
        mark(first)
        mark(first)
        window.outline(b)
    }

    fun `test outline 21 a step is never taken by the file it started from`() {
        // outline/21-review-across-files-details "Going to the other file": the window did not switch
        val a = file("A")
        val b = file("B")
        val window = Window(a, b)
        val first = window.outline(a)
        reviewToTheEnd(first)
        // The step is pending but the window stays at this file, as when its action finds no file when performed.
        ReviewAcrossFiles.go(window.processor.context, STAYS, ReviewStep.MARK_AND_NEXT, passed = 0, source = first.viewer)
        first.panel.stopStatusMessage()
        first.refresh()
        PlatformTestUtil.waitWithEventsDispatching({ "no result; state is ${first.state}" }, { first.state is OutlineState.Shown }, 10)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("the reviewed file does not pass itself", window.shown(b))
        assertFalse(first.panel.statusLine.text.startsWith("Passed"))
        assertNull("the step was dropped", ReviewAcrossFiles.take(window.processor.context, null))
    }

    fun `test outline 21 a pending step is taken only by another viewer`() {
        // outline/21-review-across-files-details "Going to the other file"
        val context = UserDataHolderBase()
        val source = Any()
        ReviewAcrossFiles.go(context, STAYS, ReviewStep.NEXT, passed = 0, source = source)
        assertNull("its own viewer drops it", ReviewAcrossFiles.take(context, source))
        assertNull("dropped, not kept", ReviewAcrossFiles.take(context, Any()))

        ReviewAcrossFiles.go(context, STAYS, ReviewStep.NEXT, passed = 2, source = source)
        assertEquals(2, ReviewAcrossFiles.take(context, Any())?.passed)
        assertNull("taken once", ReviewAcrossFiles.take(context, Any()))
    }

    fun `test outline 21 a pending step older than 60 s is dropped`() {
        // outline/21-review-across-files-details "Going to the other file", 60 s
        val context = UserDataHolderBase()
        var now = 1_000_000L
        ReviewAcrossFiles.clock = { now }
        ReviewAcrossFiles.go(context, STAYS, ReviewStep.MARK_AND_NEXT, passed = 1, source = Any())
        now += ReviewAcrossFiles.PENDING_MILLIS
        assertEquals("taken at 60 s", 1, ReviewAcrossFiles.take(context, Any())?.passed)

        ReviewAcrossFiles.go(context, STAYS, ReviewStep.MARK_AND_NEXT, passed = 1, source = Any())
        now += ReviewAcrossFiles.PENDING_MILLIS + 1
        assertNull("dropped after 60 s", ReviewAcrossFiles.take(context, Any()))
        assertNull("and not kept", ReviewAcrossFiles.take(context, Any()))
    }

    /** A diff window that shows [requests] one after another, opened at the first. */
    private inner class Window(vararg val requests: SimpleDiffRequest) {
        val processor = CacheDiffRequestChainProcessor(project, SimpleDiffRequestChain(requests.toList())).also {
            Disposer.register(testRootDisposable, it)
            it.updateRequest()
        }

        fun shown(request: DiffRequest, since: Int = 0): Boolean = created.drop(since).any { it.first === request }

        /** The viewer of [request], shown at or after the [since]th viewer created in this test. */
        fun viewer(request: DiffRequest, since: Int = 0): FrameDiffTool.DiffViewer {
            PlatformTestUtil.waitWithEventsDispatching("${request.title} was not shown", { shown(request, since) }, 10)
            return created.last { it.first === request }.second
        }

        fun outline(request: DiffRequest, since: Int = 0): OutlineController {
            val outline = OutlineController.of(viewer(request, since)) ?: error("no outline attached to ${request.title}")
            PlatformTestUtil.waitWithEventsDispatching({ "no result; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
            return outline
        }

        fun context(viewer: FrameDiffTool.DiffViewer): DataContext = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(DiffDataKeys.DIFF_VIEWER, viewer)
            .add(DiffDataKeys.DIFF_CONTEXT, processor.context)
            .build()
    }

    /** A Java file in the project, so its marks are kept: `hello()` changed and `bye()` added. */
    private fun file(name: String): SimpleDiffRequest {
        val old = "class $name {\n    String hello() { return \"hi\"; }\n}\n"
        val new = "class $name {\n    String hello() { return \"hello\"; }\n\n    void bye() {}\n}\n"
        val local = projectFile("across/$name.java", new)
        return SimpleDiffRequest("$name.java", DiffContents.vcsRevision(project, old, "/repo/$name.java"), DiffContents.localFile(project, local), "HEAD", "Current")
    }

    /** Marks every change of [request]'s file in a diff of its own, as a review of it earlier would. */
    private fun markEverything(request: SimpleDiffRequest) {
        val copy = SimpleDiffRequest(request.title, request.contents[0], request.contents[1], "HEAD", "Current")
        val window = Window(copy)
        val outline = window.outline(copy)
        reviewToTheEnd(outline)
        assertTrue(outline.reviewed.markable.all { it in outline.reviewed.reviewed })
        Disposer.dispose(window.processor)
    }

    /** Flags the first change of [request]'s file for later and marks the other one reviewed. */
    private fun markAndFlag(request: SimpleDiffRequest) {
        val copy = SimpleDiffRequest(request.title, request.contents[0], request.contents[1], "HEAD", "Current")
        val window = Window(copy)
        val outline = window.outline(copy)
        select(outline, "method hello()  changed")
        outline.flagSelected(true)
        select(outline, "method bye()  added")
        outline.markSelected(true)
        assertTrue(outline.reviewed.markable.all { it in outline.reviewed.reviewed || it in outline.reviewed.later })
        assertFalse(outline.reviewed.later.isEmpty())
        Disposer.dispose(window.processor)
    }

    /** Marks both changes of an A-to-C file, ending at the end of the file with nothing left. */
    private fun reviewToTheEnd(outline: OutlineController) {
        select(outline, "method hello()  changed")
        mark(outline)
        mark(outline)
    }

    private fun mark(outline: OutlineController) = perform(MARK_AND_NEXT, outline)

    /** Tells open outlines that the settings changed, as the settings page's Apply does. */
    private fun publishSettings() = ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

    private fun perform(id: String, outline: OutlineController) = perform(
        id,
        SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(DiffDataKeys.DIFF_VIEWER, outline.viewer).build(),
    )

    private fun perform(id: String, context: DataContext) {
        val action = ActionManager.getInstance().getAction(id)
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
    }

    private fun isOffered(id: String, context: DataContext): Boolean {
        val action = ActionManager.getInstance().getAction(id)
        val event = TestActionEvent.createTestEvent(action, context)
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    private fun select(outline: OutlineController, label: String) {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList().map { it as DefaultMutableTreeNode }
            .single { (it.userObject as? OutlineItem)?.label == label }
        outline.panel.tree.selectionPath = TreePath(node.path)
    }

    private fun awaitSelection(outline: OutlineController, label: String) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "the selection is ${outline.panel.selectedItem()?.label}" },
            { outline.panel.selectedItem()?.label == label },
            10,
        )
    }

    private fun projectFile(relative: String, text: String): VirtualFile {
        val base = requireNotNull(project.basePath) { "the light test project needs a base path" }
        VfsRootAccess.allowRootAccess(testRootDisposable, base)
        val target = java.io.File(base, relative)
        target.parentFile.mkdirs()
        target.writeText(text)
        return LocalFileSystem.getInstance().refreshAndFindFileByIoFile(target)!!
    }

    private companion object {
        /** A file list whose steps go nowhere, so the window stays at the file shown. */
        val STAYS = object : DiffWindowFiles.Steps {
            override fun canGo(forward: Boolean) = true
            override fun go(forward: Boolean) = Unit
        }

        const val MARK_AND_NEXT = "SmartDiff.MarkReviewedAndNext"
        const val NEXT_CHANGE = "SmartDiff.NextChange"
        const val PREVIOUS_CHANGE = "SmartDiff.PreviousChange"
    }
}
