package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import com.intellij.diff.DiffContext
import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.DiffManagerEx
import com.intellij.diff.DiffRequestPanel
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffTool
import com.intellij.diff.tools.fragmented.UnifiedDiffTool
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.openapi.vcs.LocalFilePath
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.diff.tools.simple.SimpleOnesideDiffViewer
import com.intellij.diff.contents.DiffContent
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.util.Side
import com.intellij.diff.util.DiffUtil
import com.intellij.openapi.diff.DiffBundle
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.icons.AllIcons
import com.intellij.ide.util.PropertiesComponent
import com.intellij.lang.Language
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.KeyboardShortcut
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ToggleAction
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.actionSystem.impl.ActionToolbarImpl
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.LogicalPosition
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.TestDialog
import com.intellij.openapi.ui.TestDialogManager
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.ColorUtil
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.InplaceButton
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.ui.changes.CrossFileMoveService
import io.github.agadek.smartdiff.ui.changes.StructuralSummaryCopy
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.Origin
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.lines.TestLineEngine
import io.github.agadek.smartdiff.engine.lines.TestLineEngineFactory
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import io.github.agadek.smartdiff.engine.registry.EngineDefaults
import io.github.agadek.smartdiff.references.ReferencePass
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.Rectangle
import java.awt.event.ActionEvent
import java.awt.event.FocusEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.KeyStroke
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.plaf.basic.BasicHTML
import javax.swing.text.Position
import javax.swing.text.View
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath

/**
 * The outline in IntelliJ's own diff (technical specification §12 integration test and abstraction test): diffs are
 * opened through `DiffManager.createRequestPanel`, which runs the same request processor as diff windows and editor tabs.
 */
class OutlineIntegrationTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null
    private var savedSettingsOpener: ((com.intellij.openapi.project.Project?) -> Unit)? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        savedSettingsOpener = OpenSmartDiffSettingsAction.settingsOpener
        // The one-time notice of outline/20 R9 is under test in its own test only.
        settings.labelLegendHintShown = true
        // The end-of-review panel of outline/40 is under test in its own tests; these check the one-line message.
        settings.endOfReviewPanel = false
        // The notice of outline/48 and the first-use rule of outline/38 R9 are under test in their own tests only.
        settings.smartDiffViewerNoticeDone = setOf(ViewerSwitch.DEFAULT_PLACE)
        settings.outlineUsed = true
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
            savedSettingsOpener?.let { OpenSmartDiffSettingsAction.settingsOpener = it }
            savedSettings?.let(settings::loadState)
            ReviewedMarks.getInstance(project).loadState(ReviewedMarksState())
            listOf("JAVA", "kotlin").forEach { EngineDefaults.getInstance().set(it, null) }
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test a Java diff shows the outline and selecting a node highlights both sides`() {
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()

        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor1.component))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor2.component))
        assertEquals("1 changed · 1 added", outline.panel.summary.fullText)
        assertEquals(listOf("class Greeter", "  method hello()  changed", "  method bye()  added"), rows(outline))

        select(outline, "method hello()  changed")
        assertHighlightedAt(shown.viewer.editor1, JAVA_OLD.indexOf("String hello()"))
        assertHighlightedAt(shown.viewer.editor2, JAVA_NEW.indexOf("String hello()"))
        assertEquals("", outline.panel.absence)
        assertEquals("each side gets a framed range, marked on the scrollbar", 2, outline.navigator.shown.count { it.customRenderer != null && it.getErrorStripeMarkColor(null) != null })

        select(outline, "method bye()  added")
        assertTrue("an absent side shows no highlight", outline.navigator.shown.none { it.document === shown.viewer.editor1.document })
        assertHighlightedAt(shown.viewer.editor2, JAVA_NEW.indexOf("void bye()"))
        assertEquals("Not present on the old side", outline.panel.absence)

        outline.navigator.navigate(outline.panel.selectedItem()!!)
        assertEquals(JAVA_NEW.indexOf("void bye()"), shown.viewer.editor2.caretModel.offset)
    }

    // declarations/10-fine-grained-differencing R11, R12
    fun `test a pure insertion inside a changed method keeps its native fragment`() {
        val old = "class C {\n    int a() {\n        x();\n        y();\n        return 1;\n    }\n}\n"
        val new = "class C {\n    int a() {\n        x();\n        log();\n        y();\n        return 2;\n    }\n}\n"
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(old, new, "C.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            shown.awaitResult()
            awaitChanges(viewer) { it.size == 2 && !viewer.changedRuns.isEmpty }
            fun change(line: Int) = viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == line }
            awaitChanges(viewer) { words(change(5))?.size == 1 }
            assertNull("the inserted line keeps the native fragment, without inner fragments", words(change(3)))
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // declarations/10-fine-grained-differencing R17
    fun `test selecting a changed row highlights its changed runs on both sides`() {
        val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
        val outline = shown.awaitResult()
        select(outline, "method a()  changed")
        val old = FORMATTED_OLD.indexOf("return 1") + "return ".length
        val new = FORMATTED_NEW.indexOf("return 3") + "return ".length
        fun runShown(editor: com.intellij.openapi.editor.Editor, offset: Int) = outline.navigator.shown.any {
            it.document === editor.document && it.startOffset == offset && it.endOffset == offset + 1
        }
        assertTrue("old side", runShown(shown.viewer.editor1, old))
        assertTrue("new side", runShown(shown.viewer.editor2, new))

        settings.highlightChangedTokens = false
        outline.navigator.select(outline.panel.selectedItem(), scroll = false)
        assertFalse("not while the setting is off", runShown(shown.viewer.editor1, old))
    }

    fun `test an inlined helper shows both notes and frames the new side`() {
        // relationships/05-inlining-detection R6, R7, R9, R10, R13
        val old = """
            class Order {
                String render(String name) {
                    return heading(name) + "!";
                }

                private String heading(String name) {
                    String h = "Report: " + name;
                    return h;
                }
            }
        """.trimIndent()
        val new = """
            class Order {
                String render(String name) {
                    String h = "Report: " + name;
                    return h + "!";
                }
            }
        """.trimIndent()
        val shown = open(history(old, new, "Order.java"))
        val outline = shown.awaitResult()

        assertEquals("1 changed · 1 inlined", outline.panel.summary.fullText)
        assertEquals(
            listOf(
                "class Order",
                "  method render(String)  changed, code inlined from heading(String)",
                "  method heading(String)  removed, inlined into render(String)",
            ),
            rows(outline),
        )

        select(outline, "method heading(String)  removed, inlined into render(String)")
        assertHighlightedAt(shown.viewer.editor1, old.indexOf("private String heading"))
        assertHighlightedAt(shown.viewer.editor2, new.indexOf("String h ="))

        select(outline, "method render(String)  changed, code inlined from heading(String)")
        assertHighlightedAt(shown.viewer.editor2, new.indexOf("String h ="))
    }

    fun `test a selected moved row keeps its frames aligned while scrolling`() {
        // outline/01-structural-outline R25
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        val item = selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue("the selection holds synchronized scrolling", sync.isDuringSyncScroll)

        val old = shown.viewer.editor1
        val new = shown.viewer.editor2
        val oldFrame = scrollFrame(old, requireNotNull(item.oldRange))
        val newFrame = scrollFrame(new, requireNotNull(item.newRange))
        old.scrollingModel.scrollVertically(old.scrollingModel.visibleArea.y + old.lineHeight * 3)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertTrue("a small scroll keeps both frames in view", sync.isDuringSyncScroll)
        assertEquals(
            "the old frame keeps the same place in view",
            old.scrollingModel.visibleArea.y - oldFrame.start,
            new.scrollingModel.visibleArea.y - newFrame.start,
            1.0,
        )
    }

    fun `test a fold inside a selected frame keeps the frames aligned`() {
        // outline/01-structural-outline R25
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        val item = selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue(sync.isDuringSyncScroll)

        val old = shown.viewer.editor1
        val new = shown.viewer.editor2
        val before = scrollFrame(old, requireNotNull(item.oldRange))
        old.foldingModel.runBatchFoldingOperation {
            old.foldingModel.addFoldRegion(
                old.document.getLineStartOffset(62),
                old.document.getLineEndOffset(63),
                "...",
            )?.isExpanded = false
        }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val folded = scrollFrame(old, requireNotNull(item.oldRange))
        assertTrue("the fold shortened the old frame", folded.end < before.end)
        assertTrue("the fold keeps the hold", sync.isDuringSyncScroll)

        old.scrollingModel.disableAnimation()
        try {
            old.scrollingModel.scrollVertically(old.scrollingModel.verticalScrollOffset + old.lineHeight * 5)
        } finally {
            old.scrollingModel.enableAnimation()
        }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        val oldFrame = scrollFrame(old, requireNotNull(item.oldRange))
        val newFrame = scrollFrame(new, requireNotNull(item.newRange))
        val oldProgress = (old.scrollingModel.visibleArea.y - oldFrame.start) / (oldFrame.end - oldFrame.start)
        val newProgress = (new.scrollingModel.visibleArea.y - newFrame.start) / (newFrame.end - newFrame.start)
        assertEquals("the frames keep the same progress after the fold", oldProgress, newProgress, 0.05)
    }

    fun `test a selected moved row releases synchronized scrolling when a frame leaves view`() {
        // outline/01-structural-outline R26
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue(sync.isDuringSyncScroll)

        shown.viewer.editor1.scrollingModel.scrollVertically(0)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertFalse("the pause ends with the frame out of view", sync.isDuringSyncScroll)
    }

    fun `test changing or clearing the selection replaces or releases the scroll hold`() {
        // outline/01-structural-outline R26
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue(sync.isDuringSyncScroll)

        // outline/01-structural-outline R30: the class is shown only for its moved method, so it is not framed or held.
        selectItem(outline) { it.title == "class Moved" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("selecting an unframed container releases the hold", sync.isDuringSyncScroll)

        selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue("the hold moves to the new selection", sync.isDuringSyncScroll)

        outline.panel.tree.selectionPath = null
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse("clearing the selection releases the hold", sync.isDuringSyncScroll)
    }

    fun `test an edit releases the scroll hold`() {
        // outline/01-structural-outline R26
        val local = myFixture.addFileToProject("local/Moved.java", MOVED_NEW).virtualFile
        val shown = open(
            SimpleDiffRequest(
                "local",
                DiffContents.vcsRevision(project, MOVED_OLD, "/repo/Moved.java"),
                DiffContents.localFile(project, local),
                "HEAD",
                "Current",
            ),
        )
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue(sync.isDuringSyncScroll)

        val document = shown.viewer.editor2.document
        WriteCommandAction.runWriteCommandAction(project) {
            document.insertString(0, "// edited\n")
        }

        assertFalse("the edit releases the hold before the next result", sync.isDuringSyncScroll)
    }

    fun `test disposing the diff releases the scroll hold`() {
        // outline/01-structural-outline R26
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        assertTrue(sync.isDuringSyncScroll)

        Disposer.dispose(shown.disposable)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertFalse("closing the diff releases the hold", sync.isDuringSyncScroll)
    }

    fun `test hiding a change type in the outline tells the Changes trees and the other outlines`() {
        // changes-tree/04-hide-and-filter R20; outline/03-change-type-filter R11
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val other = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).awaitResult()
        var notified = 0
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
            .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { notified++ })
        val treeRevision = settings.treeRevision

        outline.setHidden(ChangeType.ADDED, true)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertEquals("one settings change is published", 1, notified)
        assertTrue("the Changes tree rebuilds for the shared filter", settings.treeRevision > treeRevision)
        assertTrue("the other open outline hides added changes too", rows(other).none { it.endsWith("added") })
        outline.setHidden(ChangeType.ADDED, false)
    }

    fun `test hiding a change type rebuilds the outline and is remembered`() {
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        outline.setHidden(ChangeType.ADDED, true)

        assertEquals(setOf(ChangeType.ADDED), settings.hiddenChangeTypes)
        assertEquals(listOf("class Greeter", "  method hello()  changed"), rows(outline))
        assertEquals("1 changed · 1 added · 1 hidden", outline.panel.summary.fullText)

        outline.setHidden(ChangeType.CHANGED, true)
        assertEquals(emptyList<String>(), rows(outline))
        // outline/52 R2: the empty outline names what the filter hides and offers to clear it.
        assertEquals(listOf("The filter hides every change", "Hidden: Changed, Added", OutlinePanel.CLEAR_FILTER), emptyLines(outline))

        // Another diff starts with the same filter.
        assertEquals(emptyList<String>(), rows(open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).awaitResult()))

        outline.setHidden(ChangeType.ADDED, false)
        outline.setHidden(ChangeType.CHANGED, false)
        assertEquals(listOf("class Greeter", "  method hello()  changed", "  method bye()  added"), rows(outline))
    }

    fun `test outline 11 R2 R12 marking comment-only changes redraws without comparing again`() {
        val old = "class Notes {\n    // old words\n    int a() { return 1; }\n    int b() { return 2; }\n}\n"
        val new = "class Notes {\n    // new words\n    int a() { return 1; }\n    int b() { return 3; }\n}\n"
        val outline = open(history(old, new, "Notes.java")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        assertEquals(listOf("class Notes", "  method a()  changed", "  method b()  changed"), rows(outline))
        val selected = selectItem(outline) { it.title == "method b()" }

        settings.markCommentOnly = true
        publishSettingsChanged()

        assertEquals(listOf("class Notes", "  method a()  comment-only", "  method b()  changed"), rows(outline))
        assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
        assertEquals("1 changed · 1 comment-only", outline.panel.summary.fullText)
        assertEquals(selected.label, outline.panel.selectedItem()?.label)

        outline.setHidden(ChangeType.COMMENT_ONLY, true)
        assertEquals(listOf("class Notes", "  method b()  changed"), rows(outline))

        settings.markCommentOnly = false
        publishSettingsChanged()
        assertEquals(listOf("class Notes", "  method a()  changed", "  method b()  changed"), rows(outline))
        assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
    }

    fun `test the SMART Diff viewer fades the changes the filter hides`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            assertContainsElements(DiffManagerEx.getInstance().diffTools.map { it.name }, FilteringDiffTool.NAME)
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            awaitChanges(viewer) { it.size == 2 }
            assertTrue("nothing is faded while nothing is hidden", viewer.diffChanges.none { it.isSkipped })

            outline.setHidden(ChangeType.FORMATTING_ONLY, true)

            awaitChanges(viewer) { changes -> changes.any { it.isSkipped } }
            val (faded, kept) = viewer.diffChanges.partition { it.isSkipped }
            assertEquals("the reformatted method", listOf(3), faded.map { it.getStartLine(Side.RIGHT) })
            assertEquals("the changed method", 1, kept.size)

            outline.setOutlineVisible(false)
            awaitChanges(viewer) { changes -> changes.size == 2 && changes.none { it.isSkipped } }
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/41-colors-by-kind-of-change R9, R10; declarations/10-fine-grained-differencing R34
    fun `test a rewritten body colors only its changed code, line by line`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(IS_PREFIX_OLD, IS_PREFIX_NEW, "Lines.kt"))
            val viewer = shown.viewer as FilteringDiffViewer
            shown.awaitResult()
            awaitChanges(viewer) { changes -> changes.any { it is KindDiffChange } }
            val change = viewer.diffChanges.single() as KindDiffChange
            assertEquals(ChangeKind.CHANGED, change.kind)
            assertTrue("the change colors only its words", change.wordsOnly)
            // The word highlighters as drawn on each side: their text, one per line piece.
            fun drawn(side: Side): List<String> {
                val editor = viewer.getEditor(side)
                val lines = change.getStartLine(side) until change.getEndLine(side)
                return editor.markupModel.allHighlighters
                    .filter { it.lineMarkerRenderer == null && it.targetArea == HighlighterTargetArea.EXACT_RANGE && it.startOffset < it.endOffset }
                    .filter { editor.document.getLineNumber(it.startOffset) in lines }
                    .sortedBy { it.startOffset }
                    .map { editor.document.immutableCharSequence.substring(it.startOffset, it.endOffset) }
            }
            val old = drawn(Side.LEFT)
            val new = drawn(Side.RIGHT)
            val message = "old $old, new $new"
            assertTrue(message, old.isNotEmpty() && new.isNotEmpty())
            assertTrue("no piece crosses a line or starts or ends with whitespace: $message",
                (old + new).none { '\n' in it || it.first().isWhitespace() || it.last().isWhitespace() })
            assertTrue("the removed line is highlighted: $message", old.any { "startsWith(\"[[" in it } && old.any { "]]\")) return true" in it })
            assertTrue("the new comment is highlighted: $message", new.any { it.startsWith("// A `+` continuation") })
            assertTrue("the unchanged comparison is not highlighted on the new side: $message", new.none { "trimmed ==" in it })
            assertTrue("the unchanged last condition is not highlighted on the old side: $message",
                old.none { "startsWith(\"[\")" in it })
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/41-colors-by-kind-of-change R9
    fun `test an insertion inside a line shows a marker and no fill on the other side`() {
        val viewer = openKindViewer(
            "class C {\n    int g() {\n        return foo(a);\n    }\n}\n",
            "class C {\n    int g() {\n        return foo(a, b);\n    }\n}\n",
        )
        try {
            val change = viewer.diffChanges.single() as KindDiffChange
            assertTrue(change.wordsOnly)
            assertEquals("no line of the change is filled", emptySet<Int>(), fills(viewer, change, Side.LEFT) + fills(viewer, change, Side.RIGHT))
            val old = viewer.getEditor(Side.LEFT)
            assertTrue("the old line has the insertion marker",
                old.markupModel.allHighlighters.any { it.startOffset == it.endOffset && old.document.getLineNumber(it.startOffset) == 2 && it.lineMarkerRenderer == null })
        } finally {
            closeKindViewer()
        }
    }

    // outline/41-colors-by-kind-of-change R9
    fun `test a line changed only by a line break keeps its fill`() {
        val viewer = openKindViewer(
            "class C {\n    int g() {\n        int x = 1;\n        return foo(a, b);\n    }\n}\n",
            "class C {\n    int g() {\n        int x = 2;\n        return foo(a,\n                b);\n    }\n}\n",
        )
        try {
            val change = viewer.diffChanges.single() as KindDiffChange
            assertTrue(change.wordsOnly)
            assertEquals("the old return line is filled, the edited line is not", setOf(3), fills(viewer, change, Side.LEFT))
            assertEquals("the split call is filled, the edited line is not", setOf(3, 4), fills(viewer, change, Side.RIGHT))
        } finally {
            closeKindViewer()
        }
    }

    private var savedToolsOrder: List<String>? = null

    /** A SMART Diff viewer of [old] and [new] as `C.java`, once its changes are colored by kind. */
    private fun openKindViewer(old: String, new: String): FilteringDiffViewer {
        val diffSettings = DiffSettings.getSettings()
        savedToolsOrder = diffSettings.diffToolsOrder
        diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + diffSettings.diffToolsOrder
        val shown = open(history(old, new, "C.java"))
        val viewer = shown.viewer as FilteringDiffViewer
        shown.awaitResult()
        awaitChanges(viewer) { changes -> changes.isNotEmpty() && changes.all { it is KindDiffChange } }
        return viewer
    }

    private fun closeKindViewer() {
        savedToolsOrder?.let { DiffSettings.getSettings().diffToolsOrder = it }
    }

    /** The lines of [change] on [side] filled with its kind's line color in the text (R9). */
    private fun fills(viewer: FilteringDiffViewer, change: KindDiffChange, side: Side): Set<Int> {
        val editor = viewer.getEditor(side)
        val color = (change.diffType as KindDiffType).lineColor(editor)
        val lines = change.getStartLine(side) until change.getEndLine(side)
        return editor.markupModel.allHighlighters
            .filter { it.targetArea == HighlighterTargetArea.LINES_IN_RANGE && it.getTextAttributes(null)?.backgroundColor == color }
            .flatMap { editor.document.getLineNumber(it.startOffset)..editor.document.getLineNumber(maxOf(it.startOffset, it.endOffset - 1)) }
            .filter { it in lines }
            .toSet()
    }

    // outline/41-colors-by-kind-of-change R4, R6, R7, R9, R10, R11, R20, R22, R23, R24, R25
    fun `test the SMART Diff viewer colors each change by its kind`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            fun change(line: Int) = viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == line }
            fun kind(line: Int) = (change(line) as? KindDiffChange)?.kind
            awaitChanges(viewer) { it.size == 2 && kind(3) == ChangeKind.FORMATTING_ONLY }
            // R4, R6, R22: the reformatted b() is formatting-only and the changed a() changed, with their lines and index.
            assertEquals(ChangeKind.CHANGED, kind(1))
            assertSame(KindDiffType.of(ChangeKind.FORMATTING_ONLY, settings.wordHighlightContrast), change(3).diffType)
            assertEquals(listOf(1, 3), viewer.diffChanges.map { it.getStartLine(Side.RIGHT) })
            assertEquals(listOf(0, 1), viewer.diffChanges.map { it.index })
            // R9, R10: the platform draws no words of its own; the kind's words come from the change.
            assertEquals(emptyList<Any>(), change(1).fragment.innerFragments)
            assertFalse((change(1) as KindDiffChange).words.isNullOrEmpty())
            // R9: the changed a() colors only its words in the text; the formatting-only b() keeps its line fill.
            fun lineFills(change: SimpleDiffChange) = Side.entries.flatMap { side ->
                val editor = viewer.getEditor(side)
                val lines = change.getStartLine(side) until change.getEndLine(side)
                editor.markupModel.allHighlighters
                    .filter { it.lineMarkerRenderer != null && editor.document.getLineNumber(it.startOffset) in lines }
                    .mapNotNull { it.getTextAttributes(null)?.backgroundColor }
            }
            assertTrue((change(1) as KindDiffChange).wordsOnly)
            assertEquals(emptyList<Any>(), lineFills(change(1)))
            assertFalse(lineFills(change(3)).isEmpty())

            // R20: hiding formatting-only changes fades that change instead.
            outline.setHidden(ChangeType.FORMATTING_ONLY, true)
            awaitChanges(viewer) { change(3).isSkipped }
            assertNull(kind(3))
            outline.setHidden(ChangeType.FORMATTING_ONLY, false)
            awaitChanges(viewer) { kind(3) == ChangeKind.FORMATTING_ONLY }

            // R23: a new contrast and the setting off redraw without comparing again.
            val before = (outline.state as OutlineState.Shown).result
            settings.wordHighlightContrast = 20
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            awaitChanges(viewer) { (change(1) as? KindDiffChange)?.contrast == 20 }
            settings.colorChangesByKind = false
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            awaitChanges(viewer) { changes -> changes.size == 2 && changes.none { it is KindDiffChange } }
            assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
            settings.colorChangesByKind = true
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            awaitChanges(viewer) { kind(3) == ChangeKind.FORMATTING_ONLY }

            // R24: the outline off leaves no kind.
            outline.setOutlineVisible(false)
            awaitChanges(viewer) { changes -> changes.size == 2 && changes.none { it is KindDiffChange } }
            assertTrue(viewer.kindLines.isEmpty)
        } finally {
            settings.colorChangesByKind = true
            settings.wordHighlightContrast = SmartDiffSettings.DEFAULT_WORD_HIGHLIGHT_CONTRAST
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/41-colors-by-kind-of-change R24
    fun `test typing in a changed line gives only its change the diff's colors until the next result`() {
        // 150 one-line methods, 300 lines: two changed, two reformatted onto three lines.
        fun method(i: Int, value: Int = i, reformatted: Boolean = false) =
            if (reformatted) "    int m$i() {\n        return $value;\n    }\n\n" else "    int m$i() { return $value; }\n\n"
        val old = "class Many {\n" + (0 until 150).joinToString("") { method(it) } + "}\n"
        val new = "class Many {\n" + (0 until 150).joinToString("") {
            when (it) {
                10, 80 -> method(it, value = it * 100)
                40, 120 -> method(it, reformatted = true)
                else -> method(it)
            }
        } + "}\n"
        assertTrue("a 300-line file", old.count { it == '\n' } >= 300)
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val local = myFixture.addFileToProject("local/Many.java", new).virtualFile
            val shown = open(
                SimpleDiffRequest("local", DiffContents.vcsRevision(project, old, "/repo/Many.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
            )
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            awaitChanges(viewer) { changes -> changes.size == 4 && changes.all { it is KindDiffChange } }
            val document = viewer.editor2.document
            val edited = document.getLineNumber(document.text.indexOf("int m10()"))
            fun touchesEdit(change: SimpleDiffChange) = edited in change.getStartLine(Side.RIGHT) until maxOf(change.getEndLine(Side.RIGHT), change.getStartLine(Side.RIGHT) + 1)
            val kinds = viewer.diffChanges.filterNot(::touchesEdit).associate { it.getStartLine(Side.RIGHT) to (it as KindDiffChange).kind }
            assertEquals(listOf(ChangeKind.FORMATTING_ONLY, ChangeKind.CHANGED, ChangeKind.FORMATTING_ONLY), kinds.values.toList())
            assertEquals(ChangeKind.CHANGED, (viewer.diffChanges.single(::touchesEdit) as KindDiffChange).kind)

            val at = document.text.indexOf("return 1000;", document.getLineStartOffset(edited)) + "return 1000".length
            // 20 characters that leave valid Java, so the next result can analyze the method again.
            for ((i, char) in " + 1 + 2 + 3 + 4 + 5".withIndex()) {
                WriteCommandAction.runWriteCommandAction(project) { document.insertString(at + i, char.toString()) }
                outline.debounce.stop() // hold the result, so every keystroke is checked before the next comparison
                viewer.rediff()
                awaitChanges(viewer) { changes ->
                    val (touching, others) = changes.partition(::touchesEdit)
                    touching.size == 1 && touching.single() !is KindDiffChange &&
                        others.associate { it.getStartLine(Side.RIGHT) to (it as? KindDiffChange)?.kind } == kinds
                }
            }

            // The next result colors the edited change by its kind again.
            outline.refresh()
            awaitChanges(viewer) { changes -> changes.size == 4 && (changes.single(::touchesEdit) as? KindDiffChange)?.kind == ChangeKind.CHANGED }
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/46-toolbar-count R2, R3, R4; settings/01 R60
    fun `test outline 46 the SMART Diff viewer's toolbar counts the outline's changes`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            awaitChanges(viewer) { it.size == 2 }
            val changes = outline.reviewed.markable.size
            assertTrue("the outline lists changes", changes > 0)
            assertEquals("R2: the outline's changes alone", ToolbarCount.plural(changes, "change"), viewer.statusText())
            assertTrue("R7: ${viewer.statusTooltip()}", viewer.statusTooltip()!!.contains("the toolbar's arrows step through the differences in the text"))

            outline.panel.selectRow(outline.panel.changeRows().first { it.isChange }.item)
            outline.markSelected(true)
            val reviewed = outline.reviewed.markable.count { it in outline.reviewed.reviewed }
            assertTrue("a change is marked", reviewed > 0)
            assertTrue("R3: marking a change updates the count", viewer.statusText()!!.contains("$reviewed/$changes reviewed"))
            // outline/52 R11: the header does not repeat the progress the toolbar shows.
            assertTrue(outline.panel.summary.fullText, outline.panel.summary.fullText.contains("$reviewed/$changes reviewed"))
            assertFalse(outline.panel.summary.text, outline.panel.summary.text.contains("reviewed"))

            ChangeType.entries.forEach { outline.setHidden(it, true) }
            assertEquals("every row is hidden", emptyList<String>(), rows(outline))
            assertTrue("R2: a filter that hides every row keeps the count", viewer.statusText()!!.startsWith(ToolbarCount.plural(changes, "change")))
            outline.clearFilter()

            settings.outlineCountInToolbar = false
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            assertTrue("R4: with the setting off the toolbar counts the differences", viewer.statusText()!!.contains("2"))
            assertFalse("R4: with the setting off it does not count the outline's changes", viewer.statusText()!!.contains("change"))
            assertNull("R7: the native count has no tooltip of ours", viewer.statusTooltip())
        } finally {
            settings.clearFilter()
            settings.outlineCountInToolbar = true
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/47-side-titles R2, R4, R6; settings/01 R61
    fun `test outline 47 the SMART Diff viewer's side titles start with Before and After`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            fun tags(shown: Shown): List<Pair<String, String>> =
                UIUtil.findComponentsOfType(shown.viewer.component, JBLabel::class.java)
                    .filter { it.name == SideTitles.TAG_NAME }
                    .map { tag ->
                        val title = UIUtil.findComponentsOfType(tag.parent as JComponent, JBLabel::class.java).filter { it !== tag }
                        tag.text to title.joinToString(" ") { it.text ?: "" }
                    }
            val shown = open(changeHistory(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            assertTrue(shown.viewer is FilteringDiffViewer)
            val tagged = tags(shown)
            assertEquals("R2: one tag on each side", listOf(SideTitles.BEFORE, SideTitles.AFTER), tagged.map { it.first })
            assertTrue("R2: Before is the left title's", tagged[0].second.contains("abc123"))
            assertTrue("R2: After is the right title's", tagged[1].second.contains("def456"))

            settings.sideTitleTags = false
            assertEquals("R4: a diff opened with the setting off has no tags", emptyList<Pair<String, String>>(), tags(open(changeHistory(FORMATTED_OLD, FORMATTED_NEW, "Other.java"))))

            settings.sideTitleTags = true
            assertEquals("R6: a diff without a version control change has no tags", emptyList<Pair<String, String>>(), tags(open(history(FORMATTED_OLD, FORMATTED_NEW, "Files.java"))))
        } finally {
            settings.sideTitleTags = true
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/44-calmer-divider R2, R3, R4, R5; settings/01 R58; outline/41 R22: the arrows also survive a recompare
    fun `test outline 44 the SMART Diff viewer shows apply arrows only on the pointed and the caret change`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            shown.awaitResult()
            awaitChanges(viewer) { it.size == 2 && !viewer.changedRuns.isEmpty }
            fun change(line: Int) = viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == line }
            fun arrows(line: Int) = viewer.arrowsUi(change(line))!!.arrowCount
            // outline/41 R22: changes colored by their kind draw their own accept operations, under the same rule.
            awaitChanges(viewer) { changes -> changes.all { it is KindDiffChange } }
            assertTrue(listOf(1, 3).all { viewer.arrowsUi(change(it)) is KindDiffChangeUi })
            assertEquals("R2: the change the caret opens in has its arrows", listOf(2, 0), listOf(arrows(1), arrows(3)))
            viewer.editor2.caretModel.moveToLogicalPosition(LogicalPosition(0, 0))
            assertEquals("R2: no change has arrows while neither the pointer nor the caret is on one", listOf(0, 0), listOf(arrows(1), arrows(3)))

            viewer.pointAt(Side.RIGHT, 1)
            assertEquals("R2: the change under the pointer has both arrows", listOf(2, 0), listOf(arrows(1), arrows(3)))
            viewer.pointAt(Side.LEFT, change(3).getStartLine(Side.LEFT))
            assertEquals("R3: pointing at another change moves them, from either editor", listOf(0, 2), listOf(arrows(1), arrows(3)))
            viewer.pointAt(Side.RIGHT, 0)
            assertEquals("R3: a line with no change keeps the last pointed change", listOf(0, 2), listOf(arrows(1), arrows(3)))

            viewer.caretMoved(Side.RIGHT, 1)
            assertEquals("R2: the caret's change has them too", listOf(2, 2), listOf(arrows(1), arrows(3)))

            settings.arrowsWherePointing = false
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            viewer.caretMoved(Side.RIGHT, 0)
            viewer.pointAt(Side.RIGHT, 1)
            assertEquals("R5: with the setting off every change has them", listOf(2, 2), listOf(arrows(1), arrows(3)))

            settings.arrowsWherePointing = true
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            assertEquals("R4: turning it on hides the others at once", listOf(2, 0), listOf(arrows(1), arrows(3)))

            viewer.editor2.caretModel.moveToLogicalPosition(LogicalPosition(3, 0))
            assertEquals("R2: the real caret's change has them", listOf(2, 2), listOf(arrows(1), arrows(3)))
            val old = viewer.diffChanges.toList()
            viewer.rediff()
            awaitChanges(viewer) { changes -> changes.size == 2 && changes.none { change -> old.any { it === change } } }
            assertEquals("R2: after a recompare the pointed and the caret's change still have them", listOf(2, 2), listOf(arrows(1), arrows(3)))
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/41-colors-by-kind-of-change R22
    fun `test a changed-kind change offers append on Ctrl+click and apply otherwise, a skipped change none`() {
        // a() changed, d() reformatted onto three lines, c() added; the right side is editable.
        val old = "class Shelf {\n    int a() { return 1; }\n\n    int d() { return 4; }\n\n    int b() { return 2; }\n}\n"
        val new = "class Shelf {\n    int a() { return 10; }\n\n    int d() {\n        return 4;\n    }\n\n    int b() { return 2; }\n\n" +
            "    int c() { return 3; }\n}\n"
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val local = myFixture.addFileToProject("local/Shelf.java", new).virtualFile
            val shown = open(
                SimpleDiffRequest("local", DiffContents.vcsRevision(project, old, "/repo/Shelf.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
            )
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            awaitChanges(viewer) { changes -> changes.size == 3 && changes.all { it is KindDiffChange } }
            fun ofKind(kind: ChangeKind) = viewer.diffChanges.single { (it as? KindDiffChange)?.kind == kind }
            fun ui(change: SimpleDiffChange): KindDiffChangeUi {
                viewer.pointAt(Side.RIGHT, change.getStartLine(Side.RIGHT))
                return viewer.arrowsUi(change) as KindDiffChangeUi
            }
            val append = DiffBundle.message("action.presentation.diff.append.text")

            // A changed change with lines on both sides: append on Ctrl+click, apply otherwise.
            val changed = ui(ofKind(ChangeKind.CHANGED))
            assertEquals("the pointed change has both arrows", 2, changed.arrowCount)
            val withCtrl = changed.acceptRenderer(Side.LEFT, ctrlPressed = true)!!
            assertSame(DiffUtil.getArrowDownIcon(Side.LEFT), withCtrl.icon)
            assertEquals(append, withCtrl.tooltipText)
            val plain = changed.acceptRenderer(Side.LEFT, ctrlPressed = false)!!
            assertSame(DiffUtil.getArrowIcon(Side.LEFT), plain.icon)
            assertFalse(plain.tooltipText.orEmpty().startsWith(append))
            assertNull("nothing is taken into the read-only left side", changed.acceptRenderer(Side.RIGHT, ctrlPressed = true))

            // An insertion has no lines on the left, so Ctrl+click still applies.
            val added = ui(ofKind(ChangeKind.ADDED)).acceptRenderer(Side.LEFT, ctrlPressed = true)!!
            assertSame(DiffUtil.getArrowIcon(Side.LEFT), added.icon)

            // Running the append keeps the new line and adds the old one after it.
            withCtrl.handleMouseClick()
            val text = viewer.editor2.document.text
            assertTrue(text, text.indexOf("int a() { return 10; }") in 0 until text.indexOf("int a() { return 1; }"))

            // A faded change has no operations, even where the pointer is.
            outline.setHidden(ChangeType.FORMATTING_ONLY, true)
            awaitChanges(viewer) { changes -> changes.any { it.isSkipped } }
            val faded = viewer.diffChanges.single { it.isSkipped }
            viewer.pointAt(Side.RIGHT, faded.getStartLine(Side.RIGHT))
            assertEquals(0, viewer.arrowsUi(faded)!!.arrowCount)
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // declarations/10-fine-grained-differencing R11, R12, R14, R15, R16, R18
    fun `test the SMART Diff viewer highlights changed runs in place of the native word highlights`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(FORMATTED_OLD, FORMATTED_NEW, "Counter.java"))
            val viewer = shown.viewer as FilteringDiffViewer
            val outline = shown.awaitResult()
            awaitChanges(viewer) { it.size == 2 && !viewer.changedRuns.isEmpty }
            fun inner(line: Int) = words(viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == line })
            // R12: the re-wrapped method keeps its line colour with no word highlights, once the viewer compared again.
            awaitChanges(viewer) { inner(3)?.isEmpty() == true }
            // R11: the edited method shows its run, `1` against `3`, on the line `    int a() { return 1; }`.
            val run = inner(1)!!.single()
            assertEquals("1", FORMATTED_OLD.substring(16 + run.startOffset1, 16 + run.endOffset1))
            assertEquals("3", FORMATTED_NEW.substring(16 + run.startOffset2, 16 + run.endOffset2))
            // R14: the same changes, in the same order.
            assertEquals(listOf(1, 3), viewer.diffChanges.map { it.getStartLine(Side.RIGHT) })

            // R18: turning the setting off restores the native highlights without comparing again.
            val before = (outline.state as OutlineState.Shown).result
            settings.highlightChangedTokens = false
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            awaitChanges(viewer) { viewer.changedRuns.isEmpty && !inner(3).isNullOrEmpty() }
            assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)

            settings.highlightChangedTokens = true
            ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            awaitChanges(viewer) { inner(3)?.isEmpty() == true }

            // R15: highlighting by lines is left as the native viewer shows it.
            val policy = viewer.textSettings.highlightPolicy
            try {
                viewer.textSettings.highlightPolicy = HighlightPolicy.BY_LINE
                viewer.rediff()
                awaitChanges(viewer) { inner(3).isNullOrEmpty() && inner(1).isNullOrEmpty() }
            } finally {
                viewer.textSettings.highlightPolicy = policy
                viewer.rediff()
            }
            awaitChanges(viewer) { inner(3)?.isEmpty() == true }

            // R16: with the outline off, the native highlights show.
            outline.setOutlineVisible(false)
            awaitChanges(viewer) { viewer.changedRuns.isEmpty && !inner(3).isNullOrEmpty() }
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    fun `test losing the engine clears faded changes and shows NoEngine`() {
        // engines/04 R1: with the line comparison off, losing the engine keeps the NoEngine fallback.
        settings.compareLinesWithoutEngine = false
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        val registration = Disposer.newDisposable(testRootDisposable)
        try {
            ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(TestLineEngineFactory()), registration)
            diffSettings.diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder

            // LineEngine supports TEXT, so the plain-text skip does not apply and the result can be shown first.
            val viewer = openAny(history("one\n", "two\n", "notes.txt")) as FilteringDiffViewer
            val outline = OutlineController.of(viewer)!!
            awaitResult(outline) { it.result.engineId == TestLineEngine.ID }
            outline.setHidden(ChangeType.CHANGED, true)
            awaitChanges(viewer) { changes -> changes.any { it.isSkipped } }

            Disposer.dispose(registration)
            outline.refresh()

            val languageName = requireNotNull(Language.findLanguageByID("TEXT")?.displayName)
            assertEquals(OutlineState.NoEngine(languageName), outline.state)
            assertEquals("the no-engine message shows the native diff without faded marks", HiddenLines.NONE, viewer.hiddenLines)
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    fun `test a Kotlin diff shows the outline`() {
        val outline = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).awaitResult()

        assertEquals(listOf("class Greeter", "  function hello()  changed", "  function bye()  added"), rows(outline))
    }

    fun `test the outline attaches to local-change and compare-with diffs`() {
        for ((fileName, old, new) in listOf(Triple("Greeter.java", JAVA_OLD, JAVA_NEW), Triple("Greeter.kt", KOTLIN_OLD, KOTLIN_NEW))) {
            val local = DiffContents.localFile(project, myFixture.addFileToProject("local/$fileName", new).virtualFile)
            val localChange = SimpleDiffRequest("local change", DiffContents.vcsRevision(project, old, "/repo/$fileName"), local, "HEAD", "Current")
            assertEquals(fileName, "1 changed · 1 added", open(localChange).awaitResult().panel.summary.fullText)

            val compareWith = SimpleDiffRequest(
                "compare",
                DiffContents.localFile(project, myFixture.addFileToProject("a/$fileName", old).virtualFile),
                DiffContents.localFile(project, myFixture.addFileToProject("b/$fileName", new).virtualFile),
                "a",
                "b",
            )
            assertEquals(fileName, "1 changed · 1 added", open(compareWith).awaitResult().panel.summary.fullText)
        }
    }

    fun `test a revision with CRLF line ends is compared as LF text`() {
        val shown = open(history(JAVA_OLD.replace("\n", "\r\n"), JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()

        assertEquals(listOf("class Greeter", "  method hello()  changed", "  method bye()  added"), rows(outline))
        select(outline, "method hello()  changed")
        assertHighlightedAt(shown.viewer.editor1, JAVA_OLD.indexOf("String hello()"))
    }

    fun `test a rebuild keeps the selected row without scrolling the editors`() {
        // outline/01 R27
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        show(shown.viewer.editor1)
        show(shown.viewer.editor2)
        val selected = selectItem(outline) { it.title == "method moved()" }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        shown.viewer.editor1.scrollingModel.scrollVertically(0)
        shown.viewer.editor2.scrollingModel.scrollVertically(0)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        val oldArea = shown.viewer.editor1.scrollingModel.visibleArea
        val newArea = shown.viewer.editor2.scrollingModel.visibleArea

        outline.setHidden(ChangeType.ADDED, true)

        assertEquals("the old editor must not scroll on rebuild", oldArea, shown.viewer.editor1.scrollingModel.visibleArea)
        assertEquals("the new editor must not scroll on rebuild", newArea, shown.viewer.editor2.scrollingModel.visibleArea)
        assertEquals(selected.label, outline.panel.selectedItem()?.label)
        assertTrue("the row is framed again", outline.navigator.shown.isNotEmpty())
    }

    fun `test the toggle hides the outline and shows the native diff`() {
        val action = ActionManager.getInstance().getAction("SmartDiff.ToggleOutline") as ToggleOutlineAction
        val toolbar = ActionManager.getInstance().getAction(IdeActions.DIFF_VIEWER_TOOLBAR) as DefaultActionGroup
        // By id: 2026.3's toolbar holds the toggle under another action instance.
        val manager = ActionManager.getInstance()
        assertContainsElements(toolbar.childActionsOrStubs.map { manager.getId(it) }, "SmartDiff.ToggleOutline")

        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getSimpleContext(DiffDataKeys.DIFF_VIEWER, shown.viewer))
        action.update(event)
        assertTrue(event.presentation.isEnabledAndVisible)
        assertTrue(action.isSelected(event))

        action.setSelected(event, false)

        assertFalse(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor1.component))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor2.component))
        assertEquals(OutlineState.Hidden, outline.state)
        assertFalse(action.isSelected(event))

        // The choice applies to this diff window: the next file in it starts without the outline, another window with it.
        val next = shown.show(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))
        assertFalse(next.outline.isOutlineVisible)
        assertEquals(OutlineState.Hidden, next.outline.state)
        assertTrue(open(history(JAVA_OLD, JAVA_NEW, "Other.java")).outline.isOutlineVisible)

        action.setSelected(TestActionEvent.createTestEvent(action, SimpleDataContext.getSimpleContext(DiffDataKeys.DIFF_VIEWER, next.viewer)), true)
        assertTrue(UIUtil.isAncestor(next.viewer.component, next.outline.panel))
        next.awaitResult()
    }

    fun `test outline 02 R7 the header hide button turns the outline off for this diff window`() {
        // outline/02-outline-toggle R7
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        assertEquals(AllIcons.General.HideToolWindow, outline.panel.hideAction.templatePresentation.icon)

        outline.panel.hideAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.hideAction))

        assertFalse(outline.isOutlineVisible)
        assertEquals(OutlineState.Hidden, outline.state)
        assertFalse(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertFalse(UIUtil.isAncestor(shown.viewer.component, outline.strip))

        // The window keeps the choice for its next file; another window keeps its own.
        val next = shown.show(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))
        assertFalse(next.outline.isOutlineVisible)
        assertTrue(open(history(JAVA_OLD, JAVA_NEW, "Other.java")).outline.isOutlineVisible)
    }

    fun `test outline 02 R8 R9 R11 the minimise button shows the summary strip and restores the same result`() {
        // outline/02-outline-toggle R8, R9, R11
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()

        outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))

        assertTrue(outline.isMinimised)
        assertTrue(outline.isOutlineVisible)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.strip))
        assertFalse(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertTrue(outline.strip.toolTipText, outline.strip.toolTipText.contains("1 changed · 1 added"))
        assertTrue(
            outline.strip.restoreButton.accessibleContext.accessibleName.orEmpty().contains("1 changed · 1 added"),
        )

        val shownState = outline.state
        outline.strip.restoreButton.doClick()

        assertFalse(outline.isMinimised)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertFalse(UIUtil.isAncestor(shown.viewer.component, outline.strip))
        assertSame("restoring reuses the computed result", shownState, outline.state)
        assertEquals("1 changed · 1 added", outline.panel.summary.fullText)
    }

    fun `test outline 02 R9 minimising before a fallback result arrives names the fallback`() {
        // outline/02-outline-toggle R9
        val engine = DelayedFallbackEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.outline
        assertEquals(OutlineState.Loading, outline.state)

        outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))
        assertTrue(outline.isMinimised)
        assertTrue(outline.strip.toolTipText, outline.strip.toolTipText.contains("Comparing"))

        engine.finish()
        awaitResult(outline) { it.result.status == Status.FAILED }

        assertTrue(
            "the strip names the fallback: ${outline.strip.toolTipText}",
            outline.strip.toolTipText.contains("Analysis failed: analysis failed after a delay"),
        )
        assertFalse(outline.strip.toolTipText, outline.strip.toolTipText.contains("No structural changes"))
    }

    fun `test outline 02 R9 minimising after a fallback result names the fallback`() {
        // outline/02-outline-toggle R9
        val engine = ResultEngine()
        maskEngines(engine)
        for ((status, reason, expected) in listOf(
            Triple(Status.UNSUPPORTED, "not a source file", "Not supported: not a source file"),
            Triple(Status.TOO_LARGE, "file has 100 characters", "Too large to analyze: file has 100 characters"),
            Triple(Status.FAILED, "could not read the file", "Analysis failed: could not read the file"),
        )) {
            engine.status = status
            engine.reason = reason
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

            outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))

            assertTrue("$status: ${outline.strip.toolTipText}", outline.strip.toolTipText.contains(expected))
            assertFalse("$status: ${outline.strip.toolTipText}", outline.strip.toolTipText.contains("No structural changes"))
        }
    }

    fun `test outline 02 R10 Enter restores the strip and focus is visible`() {
        // outline/02-outline-toggle R10
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))
        val button = outline.strip.restoreButton

        val idle = button.border
        button.focusListeners.forEach { it.focusGained(FocusEvent(button, FocusEvent.FOCUS_GAINED)) }
        assertNotSame("focus shows a visible border for Tab", idle, button.border)

        val actionKey = button.inputMap.get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0))
        assertNotNull("Enter is bound to the strip", actionKey)
        requireNotNull(button.actionMap.get(actionKey))
            .actionPerformed(ActionEvent(button, ActionEvent.ACTION_PERFORMED, actionKey.toString()))

        assertFalse(outline.isMinimised)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))
    }

    fun `test outline 02 R10 clicking the strip restores the panel at its previous width`() {
        // outline/02-outline-toggle R10
        val key = "smartdiff.outline.proportion"
        val properties = PropertiesComponent.getInstance()
        val saved = properties.getValue(key)
        try {
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            outline.splitter.proportion = 0.6f
            val width = outline.splitter.proportion

            outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))
            outline.strip.restoreButton.doClick()

            assertEquals(width, outline.splitter.proportion, 0.001f)
        } finally {
            if (saved == null) properties.unsetValue(key) else properties.setValue(key, saved)
        }
    }

    fun `test outline 02 R12 the toggle has a default shortcut that does not clash and Keymap lists it`() {
        // outline/02-outline-toggle R12: Ctrl+Alt+Shift+G, Cmd+Option+Shift+G on macOS, bound to the toggle alone in the
        // active keymap and in every keymap that has it, on each IDE the tests run on.
        val actionId = "SmartDiff.ToggleOutline"
        assertNotNull(ActionManager.getInstance().getAction(actionId))
        val expected = listOf(KeyStroke.getKeyStroke("control alt shift G"), KeyStroke.getKeyStroke("meta alt shift G"))
        val active = KeymapManager.getInstance().activeKeymap
        assertTrue(
            "the toggle's default shortcut is missing from ${active.name}: ${active.getShortcuts(actionId).toList()}",
            active.getShortcuts(actionId).filterIsInstance<KeyboardShortcut>().any { it.firstKeyStroke in expected },
        )
        val keymaps = com.intellij.openapi.keymap.ex.KeymapManagerEx.getInstanceEx().allKeymaps
        val bound = keymaps.filter { keymap -> keymap.getShortcuts(actionId).filterIsInstance<KeyboardShortcut>().any { it.firstKeyStroke in expected } }
        assertTrue("the default and macOS keymaps have it: ${bound.map { it.name }}", bound.any { it.name == "\$default" } && bound.any { it.name.startsWith("Mac OS X") })
        for (keymap in bound) {
            for (shortcut in keymap.getShortcuts(actionId).filterIsInstance<KeyboardShortcut>()) {
                assertEquals(
                    "no other action is bound to ${shortcut.firstKeyStroke} in ${keymap.name}",
                    listOf(actionId),
                    keymap.getActionIds(shortcut.firstKeyStroke).toList(),
                )
            }
        }
    }

    fun `test outline 02 R13 the toggle is placed first in the diff toolbar`() {
        // outline/02-outline-toggle R13
        val action = ActionManager.getInstance().getAction("SmartDiff.ToggleOutline") as ToggleOutlineAction
        val toolbar = ActionManager.getInstance().getAction(IdeActions.DIFF_VIEWER_TOOLBAR) as DefaultActionGroup

        val order = toolbar.childActionsOrStubs.map { ActionManager.getInstance().getId(it) }
        assertEquals("SmartDiff.ToggleOutline", ActionManager.getInstance().getId(action))
        assertEquals("the first toolbar action stays visible in a narrow diff; order is $order", "SmartDiff.ToggleOutline", order.first())
    }

    fun `test outline 02 R14 the minimised state and width are remembered for the next diff`() {
        // outline/02-outline-toggle R14
        val key = "smartdiff.outline.proportion"
        val properties = PropertiesComponent.getInstance()
        val saved = properties.getValue(key)
        try {
            val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
            val outline = shown.awaitResult()
            outline.splitter.proportion = 0.6f
            outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))

            val next = shown.show(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))
            next.awaitResult()
            assertTrue("the next file in the window starts minimized", next.outline.isMinimised)
            assertTrue(UIUtil.isAncestor(next.viewer.component, next.outline.strip))
            assertEquals("the next diff keeps the width", 0.6f, next.outline.splitter.proportion, 0.01f)

            val another = open(history(JAVA_OLD, JAVA_NEW, "Other.java"))
            another.awaitResult()
            assertTrue("a new diff window starts minimized", another.outline.isMinimised)
            assertEquals("a new diff window keeps the width", 0.6f, another.outline.splitter.proportion, 0.01f)
        } finally {
            settings.outlineMinimised = false
            if (saved == null) properties.unsetValue(key) else properties.setValue(key, saved)
        }
    }

    fun `test outline 38 R2 R3 R5 R8 a narrow diff starts with the outline minimised`() {
        // outline/38-minimised-outline-in-narrow-windows R2, R3, R5, R8
        try {
            val wide = open(history(JAVA_OLD, JAVA_NEW, "Wide.java")).awaitResult()
            wide.diffShown(JBUI.scale(1800))
            assertFalse("a wide diff keeps the panel", wide.isMinimised)

            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            outline.diffShown(JBUI.scale(1200))
            assertTrue("a narrow diff minimises the outline", outline.isMinimised)
            assertTrue(UIUtil.isAncestor(outline.viewer.component, outline.strip))
            assertFalse("the remembered state stays as it was", settings.outlineMinimised)
            outline.diffShown(JBUI.scale(1200))
            assertTrue("a second call changes nothing", outline.isMinimised)

            settings.minimiseOutlineWhenNarrow = false
            val off = open(history(JAVA_OLD, JAVA_NEW, "Off.java")).awaitResult()
            off.diffShown(JBUI.scale(1200))
            assertFalse("the setting off keeps the panel", off.isMinimised)
            settings.minimiseOutlineWhenNarrow = true

            val hidden = open(history(JAVA_OLD, JAVA_NEW, "Hidden.java")).awaitResult()
            hidden.setOutlineVisible(false)
            hidden.diffShown(JBUI.scale(1200))
            assertFalse("a hidden outline stays hidden", hidden.isOutlineVisible)
            assertFalse(hidden.isMinimised)
        } finally {
            settings.outlineMinimised = false
            settings.minimiseOutlineWhenNarrow = true
        }
    }

    fun `test outline 38 R4 restoring keeps the outline open in the window`() {
        // outline/38-minimised-outline-in-narrow-windows R4
        try {
            val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
            val outline = shown.awaitResult()
            outline.diffShown(JBUI.scale(1200))
            outline.strip.restoreButton.doClick()
            assertFalse("the strip restores the panel", outline.isMinimised)

            val next = shown.show(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))
            next.awaitResult()
            next.outline.diffShown(JBUI.scale(1200))
            assertFalse("the next file of the window keeps the panel", next.outline.isMinimised)

            val another = open(history(JAVA_OLD, JAVA_NEW, "Other.java")).awaitResult()
            another.diffShown(JBUI.scale(1200))
            assertTrue("a new window minimises again", another.isMinimised)
        } finally {
            settings.outlineMinimised = false
        }
    }

    fun `test outline 38 R6 R7 the strip shows the changes left to review`() {
        // outline/38-minimised-outline-in-narrow-windows R6, R7
        try {
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            outline.diffShown(JBUI.scale(1200))
            assertEquals("two changes are left", 2, outline.strip.count)
            assertEquals("2", outline.strip.restoreButton.text)
            val before = (outline.state as OutlineState.Shown).result

            val mark = outline.panel.markReviewedAction
            select(outline, "method hello()  changed")
            mark.actionPerformed(TestActionEvent.createTestEvent(mark))
            assertEquals("one less after a mark", 1, outline.strip.count)
            select(outline, "method bye()  added")
            mark.actionPerformed(TestActionEvent.createTestEvent(mark))
            assertNull("no number once all are reviewed", outline.strip.count)
            assertTrue(outline.strip.restoreButton.text.isNullOrEmpty())
            assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
        } finally {
            settings.outlineMinimised = false
        }
    }

    fun `test outline 38 R6 the strip caps its number`() {
        // outline/38-minimised-outline-in-narrow-windows R6
        val strip = OutlineStrip {}
        strip.show("1 changed", 120)
        assertEquals("99+", strip.restoreButton.text)
        strip.show("1 changed", 7)
        assertEquals("7", strip.restoreButton.text)
        strip.show(null)
        assertTrue(strip.restoreButton.text.isNullOrEmpty())
        assertEquals("the tooltip is as before", "Structural outline, minimized", strip.toolTipText)
    }

    fun `test outline 65 R3 R4 R8 the outline and its strip follow the position`() {
        // outline/65-outline-position R3, R4, R8
        try {
            for ((position, edge) in listOf(OutlinePosition.LEFT to BorderLayout.WEST, OutlinePosition.BELOW to BorderLayout.SOUTH)) {
                settings.outlinePosition = position
                val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
                val splitter = outline.splitter
                assertEquals(position, splitter.position)
                assertEquals("below stacks the editors and the outline", position == OutlinePosition.BELOW, splitter.orientation)
                assertSame(outline.panel, splitter.outline)
                assertSame(outline.panel, if (position == OutlinePosition.LEFT) splitter.firstComponent else splitter.secondComponent)
                assertTrue("the editors stay in the splitter", UIUtil.isAncestor(splitter.editors!!, outline.newEditor!!.component))

                outline.setMinimised(true)
                val host = splitter.host
                assertSame("the strip sits at the outline's edge", outline.strip, (host.layout as BorderLayout).getLayoutComponent(edge))
                assertNull(splitter.outline)
                outline.setMinimised(false)
                assertSame(outline.panel, splitter.outline)
            }
        } finally {
            settings.outlineMinimised = false
        }
    }

    fun `test outline 65 R8 the strip leaves the viewer's bottom panel in place`() {
        // outline/65-outline-position R8
        try {
            settings.outlinePosition = OutlinePosition.BELOW
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            val layout = (outline.viewer.component as JPanel).layout as BorderLayout
            val south = layout.getLayoutComponent(BorderLayout.SOUTH)
            val center = layout.getLayoutComponent(BorderLayout.CENTER)
            assertSame("the splitter's holder takes the viewer's centre", outline.splitter.host, center)

            outline.setMinimised(true)
            assertSame("minimizing keeps the viewer's own bottom panel", south, layout.getLayoutComponent(BorderLayout.SOUTH))
            assertTrue(UIUtil.isAncestor(outline.viewer.component, outline.strip))
            outline.setMinimised(false)
            assertSame("restoring keeps it too", south, layout.getLayoutComponent(BorderLayout.SOUTH))
            assertNull("the strip is gone", outline.strip.parent)
        } finally {
            settings.outlineMinimised = false
        }
    }

    fun `test outline 65 R12 below the code the outline can be made short`() {
        // outline/65-outline-position R12
        val tall = Dimension(50, JBUI.scale(400))
        val below = OutlineSplitter(OutlinePosition.BELOW, "smartdiff.test.below")
        val panel = JPanel()
        below.outline = panel
        assertEquals(JBUI.scale(100), outlineMinimumSize(panel, tall).height)
        assertEquals("the minimum width still holds", outlineMinimumWidth(), outlineMinimumSize(panel, tall).width)

        val side = OutlineSplitter(OutlinePosition.LEFT, "smartdiff.test.left")
        side.outline = panel
        assertEquals("beside the code the height is as computed", JBUI.scale(400), outlineMinimumSize(panel, tall).height)

        settings.outlinePosition = OutlinePosition.BELOW
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        assertTrue("the outline panel asks for at most 100 px", outline.panel.minimumSize.height <= JBUI.scale(100))
    }

    fun `test outline 65 R5 a new position applies to the next file`() {
        // outline/65-outline-position R5
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        assertEquals("R2: the right by default", OutlinePosition.RIGHT, outline.splitter.position)

        settings.outlinePosition = OutlinePosition.LEFT
        assertEquals("the open file keeps its layout", OutlinePosition.RIGHT, outline.splitter.position)
        assertSame(outline.panel, outline.splitter.secondComponent)

        val next = shown.show(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))
        next.awaitResult()
        assertEquals("the next file uses the new position", OutlinePosition.LEFT, next.outline.splitter.position)
        assertSame(next.outline.panel, next.outline.splitter.firstComponent)
    }

    fun `test outline 65 R10 a narrow diff keeps the outline below the code`() {
        // outline/65-outline-position R10
        try {
            settings.outlinePosition = OutlinePosition.BELOW
            val below = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            below.diffShown(JBUI.scale(1200))
            assertFalse("below the code a narrow diff keeps the panel", below.isMinimised)

            settings.outlinePosition = OutlinePosition.LEFT
            val left = open(history(JAVA_OLD, JAVA_NEW, "Other.java")).awaitResult()
            left.diffShown(JBUI.scale(1200))
            assertTrue("on the left a narrow diff still minimizes", left.isMinimised)
        } finally {
            settings.outlineMinimised = false
        }
    }

    fun `test outline 65 R9 the strip below the code is a horizontal bar`() {
        // outline/65-outline-position R9
        val strip = OutlineStrip(OutlinePosition.BELOW) {}
        assertEquals("it fills the width", Int.MAX_VALUE, strip.maximumSize.width)
        assertEquals(strip.preferredSize.height, strip.maximumSize.height)
        assertTrue("it is a thin bar", strip.preferredSize.height in 1..JBUI.scale(32))
        assertEquals("the count sits beside the icon", SwingConstants.RIGHT, strip.restoreButton.horizontalTextPosition)
        strip.show("1 changed", 7)
        assertEquals("7", strip.restoreButton.text)

        val side = OutlineStrip(OutlinePosition.LEFT) {}
        assertEquals("a side strip fills the height", Int.MAX_VALUE, side.maximumSize.height)
        assertEquals("the count sits under the icon", SwingConstants.BOTTOM, side.restoreButton.verticalTextPosition)
    }

    fun `test outline 09 R1 the outline panel stops at its minimum width`() {
        // outline/09-outline-minimum-width R1
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val splitter = outline.splitter
        splitter.setSize(1200, 700)
        splitter.doLayout()

        assertEquals(outlineMinimumWidth(), outline.panel.minimumSize.width)

        splitter.proportion = 0.99f
        splitter.doLayout()

        assertEquals("the splitter keeps the panel at its minimum", outlineMinimumWidth(), outline.panel.width)
        assertTrue("the editors keep the rest of the width", (splitter.firstComponent?.width ?: 0) > 0)
    }

    fun `test outline 09 R2 the minimum holds for a fallback and while comparing`() {
        // outline/09-outline-minimum-width R2
        val engine = DelayedFallbackEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).outline

        assertEquals(OutlineState.Loading, outline.state)
        assertEquals(outlineMinimumWidth(), outline.panel.minimumSize.width)

        engine.finish()
        awaitResult(outline) { it.result.status == Status.FAILED }

        assertEquals("the fallback keeps the same minimum", outlineMinimumWidth(), outline.panel.minimumSize.width)
    }

    fun `test outline 09 R3 a remembered width below the minimum opens at the minimum`() {
        // outline/09-outline-minimum-width R3
        val key = "smartdiff.outline.proportion"
        val properties = PropertiesComponent.getInstance()
        val saved = properties.getValue(key)
        try {
            properties.setValue(key, "0.95")
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            val splitter = outline.splitter
            splitter.setSize(1200, 700)
            splitter.doLayout()

            assertEquals(outlineMinimumWidth(), outline.panel.width)
            assertTrue("the editors keep the rest of the width", (splitter.firstComponent?.width ?: 0) > 0)
        } finally {
            if (saved == null) properties.unsetValue(key) else properties.setValue(key, saved)
        }
    }

    fun `test outline 15 R2 R6 R7 the compact header's buttons and overflow menu`() {
        // outline/15-compact-outline-header R2, R6, R7; outline/10-outline-settings-button R10
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val buttons = actionsOf(panel.toolbar)
        assertEquals(listOf("Outline View", "SMART Diff Filter", "What the Labels Mean", "More", "Hide"), buttons.map { it.templatePresentation.text })
        assertSame("Hide is last, as in a tool window (outline/02 R7)", panel.hideAction, buttons.last())
        assertSame(panel.overflowAction, buttons[buttons.size - 2])
        assertTrue("the overflow opens as a menu", panel.overflowAction.isPopup)
        assertEquals(AllIcons.Actions.More, panel.overflowAction.templatePresentation.icon)

        val overflow = panel.overflowAction.childActionsOrStubs.toList()
        // changes-tree/10 R3 adds Copy Structural Summary before the existing actions.
        assertEquals(
            // outline/35 R4 adds Show Key Hints after the settings button, outline/41 R18 Change Colors… right after it,
            // outline/52 R8 the folding choice before the separator.
            listOf("Copy Structural Summary", OutlinePanel.FOLD_QUIET_DECLARATIONS, null, "Refresh", "SMART Diff Settings", "Change Colors…", "Show Key Hints", null, "Minimize"),
            overflow.map { it.templatePresentation.text.takeIf { _ -> it !is Separator } },
        )
        assertTrue(overflow[2] is Separator)
        assertTrue(overflow[7] is Separator)
        assertEquals("outline/10 R10: the settings button follows Refresh", AllIcons.General.GearPlain, (overflow[4] as OpenSmartDiffSettingsAction).templatePresentation.icon)
        assertTrue("the dropdown is on the first row", SwingUtilities.isDescendingFrom(panel.engines, panel.toolbar.component.parent))
    }

    fun `test outline 15 R2 R6 R7 the overflow menu's actions work`() {
        // outline/15-compact-outline-header R6, R7
        val engine = CountingEngine()
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        fun perform(text: String) {
            val action = outline.panel.overflowAction.childActionsOrStubs.first { it !is Separator && it.templatePresentation.text == text }
            action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))
        }
        perform("Refresh")
        awaitCallCount(engine, 2, outline)
        perform("Minimize")
        assertTrue(outline.isMinimised)
        outline.setMinimised(false)
        perform(actionsOf(outline.panel.toolbar).last())
        assertFalse(outline.isOutlineVisible)
    }

    fun `test outline 15 R3 the summary wraps instead of being cut off`() {
        // outline/15-compact-outline-header R3, R12
        maskEngines(manyChangesEngine())
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val text = (outline.state as OutlineState.Shown).summary
        assertEquals("1 changed · 1 added · 1 removed · 1 moved · 1 formatting-only", text)

        panel.setSize(1000, 600)
        layOut(panel)
        val wide = panel.summary.height
        assertTrue("one line in a wide panel", wide > 0)

        panel.setSize(panel.minimumSize.width, 600)
        layOut(panel)
        assertTrue("the summary takes more lines: $wide, ${panel.summary.height}", panel.summary.height >= 2 * wide - 2)
        assertEquals(panel.summary.preferredSize, panel.summary.size)
        assertTrue("the tree starts below the header", panel.header.height >= panel.summary.y + panel.summary.height)

        // R12: at every width a part's first and last characters are on the same line.
        val parts = listOf("1 changed", "1 added", "1 removed", "+2 minor")
        val lineCounts = mutableSetOf<Int>()
        for (width in panel.minimumSize.width..700 step 5) {
            panel.setSize(width, 600)
            layOut(panel)
            val label = panel.summary
            val view = label.getClientProperty(BasicHTML.propertyKey) as View
            val shape = Rectangle(0, 0, label.width - label.insets.left - label.insets.right, label.height)
            val shown = view.document.getText(0, view.document.length)
            fun line(position: Int) = view.modelToView(position, shape, Position.Bias.Forward).bounds.y
            var from = 0
            val lines = mutableSetOf<Int>()
            for (part in parts) {
                val start = shown.indexOf(part, from)
                assertTrue("'$part' with normal spaces is in '$shown'", start >= 0)
                from = start + part.length
                assertEquals("'$part' stays on one line at width $width", line(start), line(from - 1))
                val end = view.modelToView(from - 1, shape, Position.Bias.Forward).bounds
                assertTrue("'$part' is not cut off at width $width: $end in $shape", end.x + end.width <= shape.width && end.y + end.height <= shape.height)
                lines += line(start)
            }
            lineCounts += lines.size
        }
        assertTrue("the widths cover one line and several: $lineCounts", 1 in lineCounts && lineCounts.any { it > 1 })
        panel.setSize(panel.minimumSize.width, 600)
        layOut(panel)

        val html = panel.summary.text
        assertEquals("outline/52 R9: the minor counts are folded", "1 changed · 1 added · 1 removed · +2 minor", html.replace(Regex("<[^>]*>"), ""))
        assertEquals("outline/52 R10: the tooltip has them all", text, panel.summary.toolTipText)
        assertFalse("no ellipsis", html.contains("…") || html.contains("..."))
        assertEquals("the accessible name is the plain text", text, panel.summary.accessibleContext.accessibleName)

        panel.setSize(1000, 600)
        layOut(panel)
        assertEquals("a wider panel needs one line again", wide, panel.summary.height)
    }

    fun `test outline 15 R4 R5 the compact summary has the rows' colours`() {
        // outline/15-compact-outline-header R4, R5
        maskEngines(manyChangesEngine())
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        fun span(color: java.awt.Color, text: String) = "<span style='color:#${ColorUtil.toHex(color)};white-space:nowrap'>$text</span>"
        assertEquals(
            listOf(
                span(LabelColors.kind(ChangeKind.CHANGED), "1 changed"),
                span(LabelColors.kind(ChangeKind.ADDED), "1 added"),
                span(LabelColors.kind(ChangeKind.REMOVED), "1 removed"),
                span(LabelColors.secondary(), "+2 minor"),
            ).joinToString(" · ", "<html>", "</html>"),
            panel.summary.text,
        )
        assertEquals("the accessible name has the whole summary", "1 changed · 1 added · 1 removed · 1 moved · 1 formatting-only", panel.summary.accessibleContext.accessibleName)
        for (tag in OutlineModel.COLORED_TAGS) {
            val row = SimpleColoredComponent()
            appendItem(row, OutlineItem(ItemKind.CHANGE, "row", listOf(tag)))
            val attributes = row.iterator().also { it.next(); it.next(); it.next() }.textAttributes
            assertEquals("the row of $tag has the summary's color", tagColor(tag), attributes.fgColor)
        }
    }

    fun `test outline 15 R8 row 1 fits the minimum width`() {
        // outline/15-compact-outline-header R8
        settings.outlineView = OutlineView.REFACTORINGS
        val first = CountingEngine(id = EngineId("smartdiff.test.counting.a"), name = "Declarations")
        val second = CountingEngine(id = EngineId("smartdiff.test.counting.b"), name = "Tree-sitter")
        maskEngines(first, second)
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        assertTrue("the dropdown shows", panel.engines.isVisible)
        val toolbar = panel.toolbar as ActionToolbarImpl
        UIUtil.markAsShowing(panel, true)
        PlatformTestUtil.waitForFuture(toolbar.updateActionsAsync())
        assertEquals("view dropdown, filter, the help button of outline/20, the overflow (outline/32 R7) and Hide", 5, toolbar.components.count { it.isVisible })

        assertTrue(panel.minimumSize.width >= outlineMinimumWidth())
        panel.setSize(panel.minimumSize.width, 600)
        layOut(panel)
        for (part in listOf(panel.engines) + toolbar.components) {
            val bounds = SwingUtilities.convertRectangle(part.parent, part.bounds, panel)
            assertTrue("$bounds is inside ${panel.size}", bounds.width > 0 && bounds.x >= 0 && bounds.x + bounds.width <= panel.width)
        }
    }

    fun `test outline 15 R9 and outline 53 R2 the usage note stays under the summary and nothing else does`() {
        // outline/15-compact-outline-header R9; outline/53-roomier-outline R1, R2
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val result = ComparisonResult(EngineId("smartdiff.test"), "1", Status.PARTIAL, changes = emptyList())
        panel.show(OutlineState.Shown(result, listOf(SummaryPart("1 changed", Tag.CHANGED)), emptyList(), usageNote = "Resolving usages…"))
        panel.setSize(600, 600)
        layOut(panel)
        fun top(component: Component) = SwingUtilities.convertPoint(component, 0, 0, panel.header).y
        assertTrue(panel.usageNote.isVisible)
        assertTrue("the summary is under the buttons", top(panel.summary) >= top(panel.toolbar.component) + panel.toolbar.component.height)
        assertTrue("the note is under the summary", top(panel.usageNote) >= top(panel.summary) + panel.summary.height)
        val insets = panel.header.insets
        assertEquals("a partial result adds no line of its own", top(panel.usageNote) + panel.usageNote.height, panel.header.height - insets.bottom)
    }

    fun `test outline 17 R3 R8 the tooltip holds the evidence, confidence and full text`() {
        // outline/17-quieter-outline-rows R3, R4, R8
        val outline = openLongRows()
        val panel = outline.panel
        fitPanel(outline, 1000)

        val (row, rendered) = render(outline) { it.kind == ItemKind.RELATIONSHIP }
        assertTrue("a row with only evidence has no expand arrow", row.children.isEmpty())
        assertEquals("the row is drawn in full, without high", row.title, rendered.getCharSequence(false).toString())
        assertEquals(
            "<html>${row.title}<br>Evidence<br>content  43 of 43 tokens<br>container  Order → Service<br>confidence high</html>",
            rendered.toolTipText,
        )
        assertEquals("${row.title}\nEvidence\ncontent  43 of 43 tokens\ncontainer  Order → Service\nconfidence high", rendered.accessibleContext.accessibleName)
        // What the tree shows for the pointer, over the row and beside the rows.
        val rowBounds = panel.tree.getPathBounds(path(outline) { it.kind == ItemKind.RELATIONSHIP })!!
        fun tooltipAt(x: Int, y: Int) = panel.tree.getToolTipText(java.awt.event.MouseEvent(panel.tree, java.awt.event.MouseEvent.MOUSE_MOVED, 0L, 0, x, y, 0, false))
        assertEquals(rendered.toolTipText, tooltipAt(rowBounds.x + 2, rowBounds.y + 2))
        panel.tree.toolTipText = "fallback"
        assertEquals("the tree's own tooltip stays the fallback", "fallback", tooltipAt(rowBounds.x + 2, 5000))
        assertEquals(rendered.toolTipText, tooltipAt(rowBounds.x + 2, rowBounds.y + 2))

        val (plain, fitting) = render(outline) { it.title.startsWith("method applyDiscount") }
        assertEquals(plain.label, fitting.getCharSequence(false).toString())
        assertNull("a row that fits has no tooltip", fitting.toolTipText)
        assertEquals(plain.label, fitting.accessibleContext.accessibleName)

        fitPanel(outline, 260)
        val (long, shortened) = render(outline) { it.title.startsWith("method applyDiscount") }
        assertTrue(shortened.getCharSequence(false).toString(), shortened.getCharSequence(false).contains("…"))
        assertEquals("<html>${OutlinePanel.escape(long.label)}</html>", shortened.toolTipText)
        assertEquals(long.label, shortened.accessibleContext.accessibleName)
    }

    fun `test outline 17 R9 R10 rows fit after a resize and no horizontal scrollbar shows`() {
        // outline/17-quieter-outline-rows R9, R10
        val outline = openLongRows()
        val tree = outline.panel.tree
        val scrollPane = UIUtil.getParentOfType(JScrollPane::class.java, tree)!!
        val shownAt = LinkedHashMap<Int, String>()
        for (width in listOf(1000, 400, 300, 240, 1000)) {
            fitPanel(outline, width)
            assertFalse("no horizontal scrollbar at $width", scrollPane.horizontalScrollBar.isVisible)
            assertEquals("the tree is as wide as the viewport", scrollPane.viewport.width, tree.width)
            for (row in 0 until tree.rowCount) {
                val bounds = tree.getRowBounds(row)
                assertTrue("row $row fits at $width: $bounds in ${scrollPane.viewport.width}", bounds.x + bounds.width <= scrollPane.viewport.width)
            }
            shownAt[width] = render(outline) { it.title.startsWith("method applyDiscount") }.second.getCharSequence(false).toString()
        }
        assertTrue("a narrower outline shows less: $shownAt", shownAt.getValue(240).length < shownAt.getValue(400).length)
        assertFalse("a wide outline shows the whole row again", shownAt.getValue(1000).contains("…"))
    }

    fun `test outline 17 R12 with the setting off rows are unchanged`() {
        // outline/17-quieter-outline-rows R12; settings/01-settings-page R35
        settings.quieterOutlineRows = false
        val outline = openLongRows()
        val tree = outline.panel.tree
        fitPanel(outline, 260)

        val (row, rendered) = render(outline) { it.kind == ItemKind.RELATIONSHIP }
        assertEquals(listOf("content  43 of 43 tokens", "container  Order → Service"), row.children.map { it.label })
        assertEquals("${row.title}  high", rendered.getCharSequence(false).toString())
        assertNull(rendered.toolTipText)
        assertEquals(row.label, rendered.accessibleContext.accessibleName)
        val (long, full) = render(outline) { it.title.startsWith("method applyDiscount") }
        assertEquals("a long row is not shortened", long.label, full.getCharSequence(false).toString())
        assertFalse(tree.scrollableTracksViewportWidth)
        assertTrue("the rows scroll sideways", UIUtil.getParentOfType(JScrollPane::class.java, tree)!!.horizontalScrollBar.isVisible)
    }

    fun `test outline 15 R3 and outline 17 R9 R10 the header and quieter rows work together`() {
        // outline/15-compact-outline-header R3, R8; outline/17-quieter-outline-rows R4, R9, R10; settings/01 R35
        assertTrue("on by default", settings.quieterOutlineRows)
        val outline = openLongRows()
        val panel = outline.panel
        val scrollPane = UIUtil.getParentOfType(JScrollPane::class.java, panel.tree)!!
        fun assertTogether(quiet: Boolean) {
            fitPanel(outline, 240)
            assertTrue("the rows start below the header", scrollPane.height < panel.height - panel.header.parent.height + 1)
            assertEquals(quiet, !scrollPane.horizontalScrollBar.isVisible)
            assertEquals(quiet, render(outline) { it.kind == ItemKind.RELATIONSHIP }.first.children.isEmpty())
            val row = render(outline) { it.title.startsWith("method applyDiscount") }.second.getCharSequence(false).toString()
            assertEquals(row, quiet, row.contains("…"))
            assertEquals("the summary is not cut off", panel.summary.preferredSize.height, panel.summary.height)
        }
        assertTogether(quiet = true)
        for (quiet in listOf(false, true)) {
            settings.quieterOutlineRows = quiet
            publishSettingsChanged()
            assertTogether(quiet)
        }
    }

    fun `test outline 17 R13 switching the setting does not compare again`() {
        // outline/17-quieter-outline-rows R13
        val engine = longRowsEngine()
        maskEngines(engine)
        settings.outlineView = OutlineView.REFACTORINGS
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val result = (outline.state as OutlineState.Shown).result
        val calls = engine.calls
        select(outline, "method applyDiscount(BigDecimal,Map<String,BigDecimal>,Customer)  added, extracted from calculateInvoiceTotal()")

        for (quiet in listOf(false, true, false)) {
            settings.quieterOutlineRows = quiet
            publishSettingsChanged()
            assertEquals(quiet, render(outline) { it.kind == ItemKind.RELATIONSHIP }.first.children.isEmpty())
            assertEquals(quiet, outline.panel.tree.scrollableTracksViewportWidth)
            assertTrue("the selection stays", outline.panel.selectedItem()!!.title.startsWith("method applyDiscount"))
        }
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, engine.calls)
        assertSame("the result stays", result, (outline.state as OutlineState.Shown).result)
        assertSame("the diff is not reopened", outline, OutlineController.of(shown.viewer))
    }

    fun `test outline 23 R2 R9 R11 R12 behaviour changes first, navigation and switching without comparing again`() {
        // outline/23-riskiest-changes-first R2, R9, R11, R12
        val engine = CountingEngine(resultFactory = { _, _ ->
            fun method(name: String, old: TextRange?, new: TextRange?, presence: Presence, content: Content = Content.UNCHANGED, moved: Boolean = false) =
                ChangeNode(Subject.Declaration(DeclarationKind.METHOD, name, ""), old, new, presence, content = content, moved = moved)
            ComparisonResult(
                EngineId("smartdiff.test.risk"), "1", Status.ANALYZED,
                changes = listOf(
                    method("shifted", TextRange(0, 5), TextRange(10, 15), Presence.MATCHED, moved = true),
                    method("tidied", TextRange(6, 9), TextRange(6, 9), Presence.MATCHED, Content.FORMATTING_ONLY),
                    method("total", TextRange(20, 25), TextRange(20, 25), Presence.MATCHED, Content.CHANGED),
                    method("cancel", null, TextRange(30, 35), Presence.ADDED),
                ),
            )
        })
        maskEngines(engine)
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val result = (outline.state as OutlineState.Shown).result
        val calls = engine.calls
        val fileOrder = listOf("method shifted()  moved", "method total()  changed", "method cancel()  added", "Formatting-only (1)", "  method tidied()  formatting-only")
        assertEquals("off by default: file order", fileOrder, rows(outline))
        select(outline, "method shifted()  moved")

        settings.riskiestChangesFirst = true
        publishSettingsChanged()
        assertEquals(
            listOf("method total()  changed", "method cancel()  added", "method shifted()  moved", "Formatting-only (1)", "  method tidied()  formatting-only"),
            rows(outline),
        )
        assertEquals("the selection stays", "method shifted()  moved", outline.panel.selectedItem()?.label)
        perform("SmartDiff.NextChange", outline)
        assertEquals("navigation follows the shown order", "method tidied()  formatting-only", outline.panel.selectedItem()?.label)
        select(outline, "method total()  changed")
        perform("SmartDiff.NextChange", outline)
        assertEquals("method cancel()  added", outline.panel.selectedItem()?.label)

        settings.riskiestChangesFirst = false
        publishSettingsChanged()
        assertEquals("off again: file order", fileOrder, rows(outline))
        assertEquals("the selection stays", "method cancel()  added", outline.panel.selectedItem()?.label)
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, engine.calls)
        assertSame("the result stays", result, (outline.state as OutlineState.Shown).result)
    }

    fun `test outline 16 R2 R3 R4 mark and next steps through the unreviewed changes`() {
        // outline/16-review-navigation R2, R3, R4, R12
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val before = (outline.state as OutlineState.Shown).result
        panel.balloonShower = { fail("the status line shows the message") }
        fun mark() = perform("SmartDiff.MarkReviewedAndNext", outline)

        select(outline, "class Greeter")
        mark()
        assertEquals("a container row is not marked", "method hello()  changed", panel.selectedItem()?.label)
        select(outline, "method bye()  added")
        mark()
        assertEquals("it continues from the top", "method hello()  changed", panel.selectedItem()?.label)
        assertTrue(rows(outline).toString(), rows(outline).contains("  method bye()  added, reviewed"))
        assertTrue(panel.statusLine.text, panel.statusLine.text.startsWith("<html>1/2 reviewed · "))
        mark()
        assertEquals("nothing left keeps the selection", "method hello()  changed, reviewed", panel.selectedItem()?.label)
        assertEquals("All changes reviewed", panel.statusLine.text)
        panel.stopStatusMessage()
        panel.updateStatusLine()
        assertTrue(panel.statusLine.text, panel.statusLine.text.startsWith("<html>2/2 reviewed · "))
        assertSame("marking never compares again", before, (outline.state as OutlineState.Shown).result)
    }

    fun `test outline 40 R2 R3 R4 R6 R7 the end of a review shows what is left`() {
        // outline/40-end-of-review R1 to R4, R6, R7
        settings.endOfReviewPanel = true
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        panel.balloonShower = { fail("no balloon: the panel says it") }
        select(outline, "method hello()  changed")
        outline.flagSelected(true)
        select(outline, "method bye()  added")
        perform("SmartDiff.MarkReviewedAndNext", outline)

        assertNotNull("R2: nothing is left, so the panel shows", panel.endOfReview)
        assertEquals("R3", "1 of 2 changes reviewed", panel.endOfReview!!.accessibleContext.accessibleName)
        assertEquals(listOf(OutlinePanel.GO_TO_FIRST, "Copy Structural Summary"), panel.endOfReviewLinks.map { it.text })
        assertFalse("the one-line message is not shown", panel.statusLine.text.contains(OutlinePanel.ALL_REVIEWED))

        // R4: Go to First selects the flagged change.
        panel.endOfReviewLinks.first().doClick()
        assertEquals("method hello()  changed, review later", panel.selectedItem()?.label)

        // R6: Copy Structural Summary copies the file's summary.
        val copied = mutableListOf<String>()
        val writer = StructuralSummaryCopy.clipboardWriter
        StructuralSummaryCopy.clipboardWriter = { copied += it }
        try {
            panel.endOfReviewLinks.last().doClick()
        } finally {
            StructuralSummaryCopy.clipboardWriter = writer
        }
        assertTrue(copied.toString(), copied.single().isNotBlank())

        // R7: marking the flagged change keeps the panel up to date; unmarking a change takes it away.
        panel.markReviewedAction.actionPerformed(TestActionEvent.createTestEvent(panel.markReviewedAction))
        assertEquals("All 2 changes reviewed", panel.endOfReview?.accessibleContext?.accessibleName)
        assertEquals(listOf("Copy Structural Summary"), panel.endOfReviewLinks.map { it.text })
        panel.unmarkReviewedAction.actionPerformed(TestActionEvent.createTestEvent(panel.unmarkReviewedAction))
        assertNull("a change is left again", panel.endOfReview)
    }

    fun `test outline 40 R1 R8 with the setting off the one line stays`() {
        // outline/40-end-of-review R1, R2, R8
        settings.endOfReviewPanel = false
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        select(outline, "method hello()  changed")
        repeat(2) { perform("SmartDiff.MarkReviewedAndNext", outline) }
        assertNull(panel.endOfReview)
        assertEquals(OutlinePanel.ALL_REVIEWED, panel.statusLine.text)
        settings.endOfReviewPanel = true
    }

    fun `test outline 53 R6 R7 the end of the shown changes names the hidden ones`() {
        // outline/53-roomier-outline R6, R7
        settings.endOfReviewPanel = true
        // The header leaves out the progress while the SMART Diff viewer's toolbar has it (outline/52 R11).
        settings.outlineCountInToolbar = false
        val outline = mixedOutline()
        val panel = outline.panel
        fun end() {
            panel.tree.clearSelection()
            repeat(4) { perform("SmartDiff.MarkReviewedAndNext", outline) }
        }
        fun link(text: String) = panel.endOfReviewLinks.single { it.text == text }
        settings.hiddenChangeTypes = setOf(ChangeType.FORMATTING_ONLY)
        publishSettingsChanged()
        end()
        assertEquals("All shown changes reviewed", panel.endOfReview?.accessibleContext?.accessibleName)
        assertEquals("1 formatting-only change is hidden and not reviewed", panel.endOfReviewShown!!.hidden.text)
        assertEquals(listOf("Show It", "Mark It Reviewed", "Copy Structural Summary"), panel.endOfReviewLinks.map { it.text })
        assertFalse("R6: the panel stands in the status line's place", panel.statusLine.isVisible)
        assertTrue("the header has the progress meanwhile", panel.summary.text.contains("3/4 reviewed"))

        // The sentence wraps instead of being cut off in the narrowest outline.
        panel.setSize(panel.minimumSize.width, 600)
        layOut(panel)
        val sentence = UIUtil.findComponentsOfType(panel.endOfReview, OutlinePanel.WrappedLabel::class.java).last()
        assertEquals(sentence.preferredSize.height, sentence.height)
        assertTrue("two lines or more: ${sentence.height}", sentence.height > sentence.getFontMetrics(sentence.font).height * 3 / 2)
        for (part in panel.endOfReviewLinks) {
            val bounds = SwingUtilities.convertRectangle(part.parent, part.bounds, panel)
            assertTrue("${part.text} is inside: $bounds", bounds.width > 0 && bounds.x + bounds.width <= panel.width)
        }
        fun boundsIn(part: Component) = SwingUtilities.convertRectangle(part.parent, part.bounds, panel)
        val close = boundsIn(UIUtil.findComponentsOfType(panel.endOfReview, InplaceButton::class.java).single())
        assertTrue("the close button is inside: $close", close.width > 0 && close.height > 0 && close.x >= 0 && close.x + close.width <= panel.width)
        for (text in UIUtil.findComponentsOfType(panel.endOfReview, OutlinePanel.WrappedLabel::class.java)) {
            assertTrue("the text ends before the close button: ${boundsIn(text)}, $close", boundsIn(text).let { it.x + it.width } <= close.x)
        }

        link("Show It").doClick()
        assertTrue("the filter is cleared", settings.hiddenChangeTypes.isEmpty())
        assertEquals("the hidden change is selected", "method noise()", panel.selectedItem()?.title)
        assertNull("a shown change is left", panel.endOfReview)
        assertTrue("the status line is back", panel.statusLine.isVisible)

        settings.hiddenChangeTypes = setOf(ChangeType.FORMATTING_ONLY, ChangeType.ADDED)
        publishSettingsChanged()
        outline.clearReviewedMarks()
        end()
        assertEquals("2 changes are hidden and not reviewed: 1 added, 1 formatting-only", panel.endOfReviewShown!!.hidden.text)
        link("Mark Them Reviewed").doClick()
        assertEquals("All 4 changes reviewed", panel.endOfReview?.accessibleContext?.accessibleName)
        assertTrue(panel.summary.fullText.contains("4/4 reviewed"))

        // The find field hides changes too.
        settings.hiddenChangeTypes = emptySet()
        publishSettingsChanged()
        outline.clearReviewedMarks()
        find(outline, "one")
        end()
        assertEquals(3, panel.endOfReviewShown!!.hidden.count)
        link("Show Them").doClick()
        assertFalse(panel.findPanel.isVisible)
        assertEquals("method two()", panel.selectedItem()?.title)
        assertNull(panel.endOfReview)
    }

    fun `test outline 53 R5 the status line says which side a change is absent from`() {
        // outline/53-roomier-outline R4, R5
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val line = outline.panel.statusLine
        val hints = OutlineKeys.statusHints().joinToString(" · ")
        select(outline, "method bye()  added")
        assertEquals("Not present on the old side · $hints", line.accessibleContext.accessibleName)
        select(outline, "method hello()  changed")
        assertEquals(hints, line.accessibleContext.accessibleName)
        settings.reviewNavigation = false
        publishSettingsChanged()
        assertFalse(line.isVisible)
        select(outline, "method bye()  added")
        assertTrue("without review navigation it is all the line says", line.isVisible)
        assertEquals("Not present on the old side", line.accessibleContext.accessibleName)
    }

    fun `test outline 53 R8 R9 a long row has what it is related to on a second line`() {
        // outline/53-roomier-outline R8, R9
        val outline = openLongRows()
        val tree = outline.panel.tree
        fun second(renderer: ColoredTreeCellRenderer) = (renderer as OutlinePanel.SecondLine).secondLineText
        val note = "extracted from calculateInvoiceTotal()"
        fun height(): Int = tree.getPathBounds(path(outline) { it.note == note })!!.height

        fitPanel(outline, 1000)
        val (item, wide) = render(outline) { it.note == note }
        assertNull("a row that fits is one line", second(wide))
        assertTrue(wide.getCharSequence(false).contains(note))
        val oneLine = height()
        assertEquals("the theme's row height", JBUI.CurrentTheme.Tree.rowHeight(), oneLine)

        fitPanel(outline, 400)
        val narrow = render(outline) { it.note == note }.second
        assertEquals("↳ $note", second(narrow))
        assertFalse(narrow.getCharSequence(false).contains("extracted"))
        assertTrue("the label stays beside the title", narrow.getCharSequence(false).contains("added"))
        assertEquals("the accessible name has the whole row", item.label, narrow.accessibleContext.accessibleName)
        assertTrue("the row is higher: ${height()}", height() > oneLine)
        for (row in 1 until tree.rowCount) assertEquals("no row overlaps the one above", tree.getRowBounds(row - 1).let { it.y + it.height }, tree.getRowBounds(row).y)

        // It draws both lines without an error, at the size the tree gives it.
        val image = java.awt.image.BufferedImage(400, height(), java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val again = render(outline) { it.note == note }.second
        again.setSize(image.width, image.height)
        val graphics = image.createGraphics()
        again.paint(graphics)
        graphics.dispose()
        fun drawn(rows: IntRange) = rows.flatMap { y -> (0 until image.width).map { x -> image.getRGB(x, y) } }.distinct().size > 1
        assertTrue("the first line is drawn", drawn(0 until oneLine))
        assertTrue("the second line is drawn", drawn(oneLine until image.height))

        fitPanel(outline, 200)
        val shortest = render(outline) { it.note == note }.second
        assertTrue("a second line that does not fit is shortened: ${second(shortest)}", second(shortest)!!.contains("…"))
        assertEquals("and the tooltip has the whole row", "<html>${OutlinePanel.escape(item.label)}</html>", shortest.toolTipText)
        assertEquals("the second line starts under the title", 0, (shortest as OutlinePanel.SecondLine).secondLineStart)

        // On a reviewed row it starts under the title too, not under the check mark, and still ends inside the row.
        val unreviewedWidth = second(shortest)!!.length
        outline.toggleReviewed(item)
        val reviewed = render(outline) { it.note == note }.second
        assertTrue(reviewed.getCharSequence(false).startsWith("✓ "))
        val titleStart = (0 until reviewed.preferredSize.width).first { reviewed.findFragmentAt(it) == 1 } - (0 until 20).first { reviewed.findFragmentAt(it) == 0 }
        val start = (reviewed as OutlinePanel.SecondLine).secondLineStart
        assertTrue("the second line starts at $start, the title at $titleStart", start > 0 && kotlin.math.abs(start - titleStart) <= 1)
        assertTrue("the room for the check mark is taken off", second(reviewed)!!.length < unreviewedWidth)
        assertTrue("the row fits: ${tree.getPathBounds(path(outline) { it.note == note })}", tree.getPathBounds(path(outline) { it.note == note })!!.let { it.x + it.width } <= tree.width)
        outline.toggleReviewed(item)

        settings.quieterOutlineRows = false
        publishSettingsChanged()
        fitPanel(outline, 200)
        assertNull("with quieter rows off, rows stay one line", second(render(outline) { it.note == note }.second))
        assertEquals(oneLine, height())
    }

    fun `test outline 16 R4 the last message shows for a while and in a balloon without a status line`() {
        // outline/16-review-navigation R4
        assertEquals(3000, OutlinePanel.STATUS_MESSAGE_MILLIS)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val balloons = mutableListOf<String>()
        panel.balloonShower = { balloons += it }
        panel.statusMessage.initialDelay = 50
        select(outline, "method hello()  changed")
        repeat(2) { perform("SmartDiff.MarkReviewedAndNext", outline) }
        assertEquals("All changes reviewed", panel.statusLine.text)
        PlatformTestUtil.waitWithEventsDispatching("the message goes away", { panel.statusLine.text.startsWith("<html>2/2 reviewed") }, 10)
        assertTrue(balloons.isEmpty())

        outline.clearReviewedMarks()
        outline.setHideReviewed(true)
        select(outline, "method hello()  changed")
        repeat(2) { perform("SmartDiff.MarkReviewedAndNext", outline) }
        assertFalse("no row is left for a status line", panel.statusLine.isVisible)
        assertEquals(listOf("All changes reviewed"), balloons)
    }

    fun `test outline 16 R17 mark and next with Hide Reviewed goes on from the marked row's place`() {
        // outline/16-review-navigation R10, R17; a file in the project, whose marks are kept
        settings.hideReviewed = true
        val old = "class C {\n    int a() { return 1; }\n    int b() { return 1; }\n    int c() { return 1; }\n}\n"
        val new = old.replace("return 1", "return 2")
        val file = projectFile("local/C.java", new)
        val request = SimpleDiffRequest("C.java", DiffContents.vcsRevision(project, old, "/repo/C.java"), DiffContents.localFile(project, file), "HEAD", "Current")
        val outline = open(request).awaitResult()
        assertNotNull("the marks are kept for the file", outline.fileKey)
        select(outline, "method b()  changed")
        perform("SmartDiff.MarkReviewedAndNext", outline)
        assertEquals(listOf("class C", "  method a()  changed", "  method c()  changed"), rows(outline))
        assertEquals("the row after the marked row's place", "method c()  changed", outline.panel.selectedItem()?.label)
        perform("SmartDiff.MarkReviewedAndNext", outline)
        assertEquals("from the last row to the top", "method a()  changed", outline.panel.selectedItem()?.label)
    }

    fun `test outline 16 R6 the action shows the row in the editors`() {
        // outline/16-review-navigation R5, R6
        val filler = (1..200).joinToString("") { "    void f$it() {}\n" }
        val old = "class C {\n    int a() { return 1; }\n$filler    int b() { return 1; }\n}\n"
        val new = old.replace("return 1", "return 2")
        val shown = open(history(old, new, "C.java"))
        val outline = shown.awaitResult()
        val viewer = shown.viewer
        for (editor in listOf(viewer.editor1, viewer.editor2)) {
            EditorTestUtil.setEditorVisibleSize(editor, 100, 14)
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        }
        val focusBefore = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
        select(outline, "method a()  changed")

        perform("SmartDiff.NextChange", outline)

        assertEquals("method b()  changed", outline.panel.selectedItem()?.label)
        val y = viewer.editor2.logicalPositionToXY(viewer.editor2.offsetToLogicalPosition(new.indexOf("int b()"))).y
        val area = viewer.editor2.scrollingModel.visibleArea
        assertTrue("the row's first line at $y is in $area", y in area.y until area.y + area.height)
        assertTrue("the row is framed", outline.navigator.shown.any { it.document === viewer.editor2.document && it.startOffset == new.indexOf("int b()") })
        assertSame("keyboard focus stays", focusBefore, java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner)
        assertFalse(outline.panel.tree.isFocusOwner)

        perform("SmartDiff.NextChange", outline)
        assertEquals("nothing is below the last row", "method b()  changed", outline.panel.selectedItem()?.label)
        perform("SmartDiff.PreviousChange", outline)
        assertEquals("method a()  changed", outline.panel.selectedItem()?.label)
        perform("SmartDiff.PreviousChange", outline)
        assertEquals("only the container is above", "method a()  changed", outline.panel.selectedItem()?.label)

        // A row inside a collapsed container counts, and selecting it expands its path.
        outline.panel.tree.clearSelection()
        outline.panel.tree.collapseRow(0)
        perform("SmartDiff.PreviousChange", outline)
        assertEquals("no selection starts after the last row", "method b()  changed", outline.panel.selectedItem()?.label)
        assertTrue(outline.panel.tree.isVisible(outline.panel.tree.selectionPath))
    }

    fun `test outline 16 R7 R8 the actions are registered and their shortcuts do not clash`() {
        // outline/16-review-navigation R7, R8; outline/12-reviewed-marks R17
        val expected = mapOf(
            "SmartDiff.MarkReviewedAndNext" to "SPACE",
            "SmartDiff.NextChange" to "PERIOD",
            "SmartDiff.PreviousChange" to "COMMA",
        )
        assertEquals(expected.keys.toList(), OutlinePanel.REVIEW_NAVIGATION_ACTIONS)
        val group = ActionManager.getInstance().getAction("SmartDiff.ReviewNavigation") as DefaultActionGroup
        assertEquals(expected.keys.toList(), group.childActionsOrStubs.map { ActionManager.getInstance().getId(it) })

        val manager = KeymapManager.getInstance() as com.intellij.openapi.keymap.ex.KeymapManagerEx
        val names = listOf("\$default", "Mac OS X", "Mac OS X 10.5+", "Default for XWin", "Default for GNOME", "Default for KDE")
        // A bundled keymap of another operating system is not loaded here; the current one's are.
        val keymaps = names.mapNotNull(manager::getKeymap) + manager.activeKeymap
        assertTrue("the default keymap is checked", keymaps.any { it.name == "\$default" })
        for (keymap in keymaps) for ((id, key) in expected) {
            val shortcuts = keymap.getShortcuts(id).filterIsInstance<KeyboardShortcut>()
            val strokes = listOf("control alt shift $key", "meta alt shift $key").map(KeyStroke::getKeyStroke)
            assertTrue("$id has its shortcut in ${keymap.name}: $shortcuts", shortcuts.any { it.firstKeyStroke in strokes })
            for (stroke in strokes) {
                assertTrue(
                    "$stroke is free in ${keymap.name}: ${keymap.getActionIds(stroke).toList()}",
                    keymap.getActionIds(stroke).all { it == id },
                )
            }
        }

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val menu = outline.panel.reviewedActionGroup.childActionsOrStubs.toList()
        val unmark = menu.indexOfFirst { it.templatePresentation.text == "Unmark Reviewed" }
        // outline/26-review-buttons R21: Review Later and Remove Review Later come right after Unmark Reviewed.
        val actions = ActionManager.getInstance()
        assertSame(actions.getAction(OutlinePanel.REVIEW_LATER_ACTION), menu[unmark + 1])
        assertSame(actions.getAction(OutlinePanel.REMOVE_REVIEW_LATER_ACTION), menu[unmark + 2])
        // outline/33 R2: the navigation actions are in the "Go To" submenu.
        assertTrue(menu.contains(outline.panel.goToGroup))
        assertEquals(
            OutlinePanel.REVIEW_NAVIGATION_ACTIONS,
            outline.panel.goToGroup.childActionsOrStubs.take(OutlinePanel.REVIEW_NAVIGATION_ACTIONS.size).map { actions.getId(it) },
        )
    }

    fun `test outline 33 R1 R2 R3 the context menu is short and grouped`() {
        // outline/33-shorter-outline-context-menu R1 to R3
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val actions = ActionManager.getInstance()
        val menu = outline.panel.reviewedActionGroup.childActionsOrStubs.toList()
        val entries = menu.filter { it !is Separator }
        assertEquals(
            listOf(
                outline.panel.markReviewedAction, outline.panel.unmarkReviewedAction, actions.getAction(OutlinePanel.REVIEW_LATER_ACTION),
                actions.getAction(OutlinePanel.REMOVE_REVIEW_LATER_ACTION), actions.getAction(OutlinePanel.COMMENT_ON_CHANGE_ACTION),
                actions.getAction(OutlinePanel.SHOW_REVIEW_THREADS_ACTION), actions.getAction(OutlinePanel.REPLY_OR_RESOLVE_ACTION),
                outline.panel.expandDeclarationAction, outline.panel.goToCrossFileMoveAction, outline.panel.compareCrossFileMoveAction, outline.panel.compareMovedCodeAction,
                outline.panel.goToGroup, outline.panel.copySummaryAction, outline.panel.clearReviewedAction,
                outline.panel.startReviewOverAction,
            ),
            entries,
        )
        assertEquals(OutlinePanel.GO_TO_MENU, outline.panel.goToGroup.templatePresentation.text)
        assertTrue(outline.panel.goToGroup.isPopup)
        assertEquals(OutlinePanel.GO_TO_ACTIONS, outline.panel.goToGroup.childActionsOrStubs.map { actions.getId(it) })
        assertTrue("Clear Reviewed Marks and Start This Review Over come last, after a separator", menu[menu.size - 3] is Separator)
    }

    fun `test outline 16 R9 the actions work from an editor`() {
        // outline/16-review-navigation R9
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        for (editor in listOf(shown.viewer.editor2, shown.viewer.editor1)) {
            outline.panel.tree.clearSelection()
            val context = SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).add(CommonDataKeys.EDITOR, editor).build()
            assertTrue(isOffered("SmartDiff.NextChange", context))
            val action = ActionManager.getInstance().getAction("SmartDiff.NextChange")
            action.actionPerformed(TestActionEvent.createTestEvent(action, context))
            assertEquals("method hello()  changed", outline.panel.selectedItem()?.label)
        }
        assertTrue("from the outline's diff", isOffered("SmartDiff.PreviousChange", viewerContext(outline)))
        assertFalse("not without an outline", isOffered("SmartDiff.NextChange", SimpleDataContext.getProjectContext(project)))
        assertFalse("not in another editor", isOffered("SmartDiff.NextChange", SimpleDataContext.builder().add(CommonDataKeys.EDITOR, myFixture.run { configureByText("A.java", "class A {}"); editor }).build()))
        outline.setOutlineVisible(false)
        assertFalse("not while the outline is hidden", isOffered("SmartDiff.NextChange", viewerContext(outline)))
    }

    fun `test outline 16 R12 R13 the status line shows progress and shortcuts`() {
        // outline/16-review-navigation R12, R13
        // outline/31 R11: the Keymap shortcuts show while the single keys are off.
        settings.singleKeyReview = false
        val engine = DelayedFallbackEngine()
        val disposable = Disposer.newDisposable(testRootDisposable)
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), disposable)
        val loading = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).outline
        assertEquals(OutlineState.Loading, loading.state)
        assertFalse("not while comparing", loading.panel.statusLine.isVisible)
        engine.finish()
        awaitResult(loading) { it.result.status == Status.FAILED }
        assertFalse("not for a fallback", loading.panel.statusLine.isVisible)
        Disposer.dispose(disposable)
        val same = open(history(JAVA_OLD, JAVA_OLD + "\n", "Greeter.java"))
        awaitResult(same.outline) { true }
        assertEquals("only with a change row", same.outline.panel.hasChangeRows(), same.outline.panel.statusLine.isVisible)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val line = outline.panel.statusLine
        assertTrue(line.isVisible)
        fun text(id: String) = KeymapUtil.getFirstKeyboardShortcutText(id)
        fun expected() = listOf(
            "Mark Reviewed and Next " + text("SmartDiff.MarkReviewedAndNext"),
            "Next Change " + text("SmartDiff.NextChange"),
            "Previous Change " + text("SmartDiff.PreviousChange"),
        )
        assertEquals("only the shortcuts with nothing reviewed", expected().joinToString(" · "), line.accessibleContext.accessibleName)
        select(outline, "method hello()  changed")
        outline.markSelected(true)
        assertTrue(outline.panel.summary.fullText.endsWith("1/2 reviewed"))
        assertEquals((listOf("1/2 reviewed") + expected()).joinToString(" · "), line.accessibleContext.accessibleName)

        val keymap = KeymapManager.getInstance().activeKeymap
        val own = KeyboardShortcut(KeyStroke.getKeyStroke("control shift F12"), null)
        val previous = keymap.getShortcuts("SmartDiff.NextChange").toList()
        try {
            previous.forEach { keymap.removeShortcut("SmartDiff.NextChange", it) }
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            outline.panel.updateStatusLine()
            assertFalse("an action without a shortcut is left out", line.accessibleContext.accessibleName.contains("Next Change"))
            keymap.addShortcut("SmartDiff.NextChange", own)
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            outline.panel.updateStatusLine()
            assertTrue(line.accessibleContext.accessibleName, line.accessibleContext.accessibleName.contains("Next Change " + KeymapUtil.getShortcutText(own)))
        } finally {
            keymap.removeShortcut("SmartDiff.NextChange", own)
            previous.forEach { keymap.addShortcut("SmartDiff.NextChange", it) }
        }

        // outline/53 R4: one line, which leaves out the shortcuts that have no room; the accessible name keeps them.
        outline.panel.setSize(300, 600)
        layOut(outline.panel)
        assertEquals(line.preferredSize.height, line.height)
        assertTrue("one line: ${line.height}", line.height - line.insets.top - line.insets.bottom < line.getFontMetrics(line.font).height * 3 / 2)
        assertTrue(line.text, line.text.startsWith("<html>1/2 reviewed") && !line.text.contains("Previous Change"))
        assertTrue(line.accessibleContext.accessibleName.contains("Previous Change"))
        outline.panel.setSize(2000, 600)
        layOut(outline.panel)
        assertTrue("a wide outline has them all", line.text.contains("Previous Change"))
        assertEquals("it does not widen the outline", outlineMinimumWidth(), outline.panel.minimumSize.width)
    }

    fun `test outline 16 R11 and outline 17 R4 review navigation steps over quiet relationship rows`() {
        // outline/16-review-navigation R2, R5, R11; outline/17-quieter-outline-rows R2, R4; outline/15 R3
        fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")
        maskEngines(
            CountingEngine(resultFactory = { _, _ ->
                ComparisonResult(
                    EngineId("smartdiff.test.nav"), "1", Status.ANALYZED,
                    changes = listOf(
                        ChangeNode(method("source"), TextRange(0, 5), TextRange(0, 5), Presence.MATCHED, content = Content.CHANGED),
                        ChangeNode(method("other"), TextRange(6, 9), TextRange(6, 9), Presence.MATCHED, content = Content.CHANGED),
                        ChangeNode(method("target"), null, TextRange(10, 14), Presence.ADDED),
                    ),
                    relationships = listOf(
                        Relationship(
                            setOf(RelationshipKind.EXTRACT),
                            listOf(RelationshipEndpoint(method("source"), TextRange(0, 5))),
                            listOf(RelationshipEndpoint(method("target"), TextRange(10, 14))),
                            Confidence.HIGH,
                            listOf(Evidence.Content(4, 5, TextRange(1, 4), TextRange(11, 13))),
                        ),
                    ),
                )
            }),
        )
        settings.outlineView = OutlineView.REFACTORINGS
        assertTrue("both are on by default", settings.quieterOutlineRows && settings.reviewNavigation)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        fun step(id: String): String? {
            perform(id, outline)
            return panel.selectedItem()?.title
        }
        for (quiet in listOf(true, false, true)) {
            settings.quieterOutlineRows = quiet
            publishSettingsChanged()
            panel.tree.clearSelection()
            assertEquals("extracted target from source", step("SmartDiff.NextChange"))
            assertEquals("the evidence is in the tooltip", quiet, panel.selectedItem()!!.children.isEmpty())
            assertEquals("method source()", step("SmartDiff.NextChange"))
            assertEquals("method other()", step("SmartDiff.NextChange"))
            assertEquals("method other()", step("SmartDiff.NextChange"))
            assertEquals("method source()", step("SmartDiff.PreviousChange"))
            assertEquals("extracted target from source", step("SmartDiff.PreviousChange"))
            assertEquals("extracted target from source", step("SmartDiff.PreviousChange"))
        }
        assertEquals("marking the relationship marks both its declarations", "method other()", step("SmartDiff.MarkReviewedAndNext"))
        assertEquals("<html>2/3 reviewed", panel.statusLine.text.substringBefore(" · "))
        assertEquals("$REVIEWED_MARK extracted target from source", render(outline) { it.kind == ItemKind.RELATIONSHIP }.second.getCharSequence(false).toString().replace("  ", ", "))
        step("SmartDiff.MarkReviewedAndNext")
        assertEquals("All changes reviewed", panel.statusLine.text)
    }

    /** Three changed methods, an added one and a formatting-only one in a class, so a filter can hide some of them. */
    private fun mixedOutline(): OutlineController {
        fun method(name: String, at: Int, presence: Presence = Presence.MATCHED, content: Content = Content.CHANGED) = ChangeNode(
            Subject.Declaration(DeclarationKind.METHOD, name, ""),
            if (presence == Presence.ADDED) null else TextRange(at, at + 3), TextRange(at, at + 3), presence,
            content = if (presence == Presence.ADDED) Content.UNCHANGED else content,
        )
        maskEngines(
            CountingEngine(resultFactory = { _, _ ->
                ComparisonResult(
                    EngineId("smartdiff.test.hidden"), "1", Status.ANALYZED,
                    changes = listOf(
                        ChangeNode(
                            Subject.Declaration(DeclarationKind.CLASS, "Outer", null), TextRange(0, 30), TextRange(0, 30), Presence.MATCHED,
                            children = listOf(
                                method("one", 1), method("two", 5), method("fresh", 9, Presence.ADDED),
                                method("noise", 13, content = Content.FORMATTING_ONLY),
                            ),
                        ),
                    ),
                )
            }),
        )
        return open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
    }

    /** Marks every shown change from the first one on, and returns the message at the end. */
    private fun markAllShown(outline: OutlineController): String {
        val balloons = mutableListOf<String>()
        outline.panel.balloonShower = { balloons += it }
        outline.panel.stopStatusMessage()
        outline.panel.tree.clearSelection()
        repeat(10) {
            if (outline.panel.statusMessage.isRunning || balloons.isNotEmpty()) return@repeat
            perform("SmartDiff.MarkReviewedAndNext", outline)
        }
        return balloons.singleOrNull() ?: outline.panel.statusLine.text
    }

    fun `test outline 16 R20 the message counts hidden unreviewed changes`() {
        // outline/16-review-navigation R4, R20
        val outline = mixedOutline()
        assertEquals("nothing is hidden", "All changes reviewed", markAllShown(outline))
        assertTrue(outline.panel.summary.fullText.endsWith("4/4 reviewed"))

        fun hide(types: Set<ChangeType>, reviewed: Boolean = false) {
            outline.clearReviewedMarks()
            settings.hiddenChangeTypes = types
            settings.hideReviewed = reviewed
            publishSettingsChanged()
        }
        hide(setOf(ChangeType.ADDED))
        assertEquals("the change type filter", "All shown changes reviewed (1 hidden)", markAllShown(outline))
        assertEquals("the accessible name says it too", "All shown changes reviewed (1 hidden)", outline.panel.statusLine.accessibleContext.accessibleName)
        hide(setOf(ChangeType.ADDED, ChangeType.FORMATTING_ONLY))
        assertEquals("All shown changes reviewed (2 hidden)", markAllShown(outline))
        hide(setOf(ChangeType.CHANGED))
        assertEquals("All shown changes reviewed (2 hidden)", markAllShown(outline))

        hide(emptySet(), reviewed = true)
        assertEquals("Hide Reviewed alone hides nothing unreviewed", "All changes reviewed", markAllShown(outline))
        hide(setOf(ChangeType.ADDED), reviewed = true)
        assertEquals("Hide Reviewed with the filter, in a balloon", "All shown changes reviewed (1 hidden)", markAllShown(outline))

        hide(emptySet())
        find(outline, "one")
        assertEquals("the find field", "All shown changes reviewed (3 hidden)", markAllShown(outline))
        find(outline, "changed")
        outline.clearReviewedMarks()
        assertEquals("one and two match by their label", "All shown changes reviewed (2 hidden)", markAllShown(outline))
        perform(outline.panel.findCloseAction)

        // A hidden change that has its mark is not counted.
        hide(emptySet())
        select(outline, "method fresh()  added")
        outline.markSelected(true)
        settings.hiddenChangeTypes = setOf(ChangeType.ADDED, ChangeType.FORMATTING_ONLY)
        publishSettingsChanged()
        assertEquals("All shown changes reviewed (1 hidden)", markAllShown(outline))

        settings.outlineView = OutlineView.REFACTORINGS
        hide(setOf(ChangeType.ADDED))
        assertEquals("the refactorings view", "All shown changes reviewed (1 hidden)", markAllShown(outline))
    }

    fun `test outline 16 R14 R15 the setting off hides everything and switching does not compare`() {
        // outline/16-review-navigation R14, R15; settings/01-settings-page R35
        val engine = CountingEngine(resultFactory = { _, _ ->
            ComparisonResult(
                EngineId("smartdiff.test.nav"), "1", Status.ANALYZED,
                changes = listOf(ChangeNode(Subject.Declaration(DeclarationKind.METHOD, "a", ""), TextRange(0, 5), TextRange(0, 5), Presence.MATCHED, content = Content.CHANGED)),
            )
        })
        maskEngines(engine)
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val state = outline.state
        val calls = engine.calls
        val model = outline.panel.tree.model
        for (on in listOf(false, true, false)) {
            settings.reviewNavigation = on
            publishSettingsChanged()
            assertEquals(on, outline.panel.statusLine.isVisible)
            for (id in OutlinePanel.REVIEW_NAVIGATION_ACTIONS) {
                assertEquals(id, on, isOffered(id, viewerContext(outline)))
                if (!on) perform(id, outline)
            }
            if (!on) {
                assertNull("the actions do nothing", outline.panel.selectedItem())
                assertFalse("nothing is marked", outline.hasReviewedMarks())
            }
        }
        outline.panel.setSize(400, 600)
        layOut(outline.panel)
        assertEquals("nothing is below the tree", 0, outline.panel.statusLine.parent.height)
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, engine.calls)
        assertSame("the result stays", state, outline.state)
        assertSame("the rows are not rebuilt", model, outline.panel.tree.model)
        assertSame("the diff is not reopened", outline, OutlineController.of(shown.viewer))
    }

    fun `test outline 18 R2 R3 Find opens the field and typing does not`() {
        // outline/18-find-in-outline R2, R3; outline/12-reviewed-marks R2
        val shown = open(history(FIND_OLD, FIND_NEW, "Server.java"))
        val panel = shown.awaitResult().panel
        assertFalse("the field starts closed", panel.findPanel.isVisible)
        select(shown.outline, "method close()  changed")

        // outline/31 R2: letters the single review keys do not use.
        for (key in listOf('t', 'w', 's')) {
            val code = KeyEvent.getExtendedKeyCodeForChar(key.code)
            panel.tree.keyListeners.forEach {
                it.keyPressed(KeyEvent(panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, key))
                it.keyTyped(KeyEvent(panel.tree, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, key))
            }
        }
        assertFalse("typing does not open the field", panel.findPanel.isVisible)
        assertNull("no speed search takes the keys", com.intellij.ui.speedSearch.SpeedSearchSupply.getSupply(panel.tree, true))

        assertTrue("the tree has the Find shortcut", panel.findAction in ActionUtil.getActions(panel.tree))
        assertEquals(
            ActionManager.getInstance().getAction(IdeActions.ACTION_FIND).shortcutSet.shortcuts.toList(),
            panel.findAction.shortcutSet.shortcuts.toList(),
        )
        for (other in listOf(panel, shown.viewer.component, shown.viewer.editor2.contentComponent)) {
            assertFalse("only in the tree, not in $other", panel.findAction in ActionUtil.getActions(other as javax.swing.JComponent))
        }
        perform(panel.findAction)
        assertTrue(panel.findPanel.isVisible)
        panel.setSize(400, 600)
        layOut(panel)
        val top = SwingUtilities.convertPoint(panel.findPanel, 0, 0, panel).y
        assertTrue("under the header", top >= panel.header.height)
        assertTrue("above the rows", top + panel.findPanel.height <= SwingUtilities.convertPoint(panel.tree.parent, 0, 0, panel).y + 1)
        assertEquals("the field does not widen the outline", outlineMinimumWidth(), panel.minimumSize.width)
        assertEquals("an empty field hides nothing", listOf("class Server", "  method enableTLS()  changed", "  method handshake(TlsConfig)  changed", "  method close()  changed"), rows(shown.outline))
        assertEquals("", panel.findCount.text)
        assertEquals("the selection stays", "method close()  changed", panel.selectedItem()?.label)

        val space = KeyEvent(panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_SPACE, ' ')
        panel.tree.keyListeners.forEach { it.keyPressed(space) }
        assertTrue("Space still marks: ${rows(shown.outline)}", rows(shown.outline).contains("  method close()  changed, reviewed"))
    }

    fun `test outline 18 R4 R6 R7 the matching rows are shown, highlighted and counted`() {
        // outline/18-find-in-outline R4, R6, R13
        val outline = open(history(FIND_OLD, FIND_NEW, "Server.java")).awaitResult()
        val panel = outline.panel
        find(outline, "tls")
        assertEquals(listOf("class Server", "  method enableTLS()  changed", "  method handshake(TlsConfig)  changed"), rows(outline))
        val (_, rendered) = render(outline) { it.title == "method enableTLS()" }
        val fragments = buildList {
            val iterator = rendered.iterator()
            while (iterator.hasNext()) {
                iterator.next()
                add(iterator.fragment to iterator.textAttributes)
            }
        }
        assertEquals(listOf("method enable", "TLS", "()", "  ", "changed"), fragments.map { it.first })
        assertEquals(listOf("TLS"), fragments.filter { it.second.isSearchMatch }.map { it.first })
        assertEquals("the match keeps its color", fragments[0].second.fgColor, fragments[1].second.fgColor)
        assertEquals("a row above a match has none", listOf("class Server"), run {
            val (_, container) = render(outline) { it.title == "class Server" }
            val iterator = container.iterator()
            buildList { while (iterator.hasNext()) { iterator.next(); add(iterator.fragment) } }
        })
        assertEquals("a label is highlighted too", listOf("changed"), run {
            find(outline, "changed")
            val (_, row) = render(outline) { it.title == "method close()" }
            val iterator = row.iterator()
            buildList { while (iterator.hasNext()) { iterator.next(); if (iterator.textAttributes.isSearchMatch) add(iterator.fragment) } }
        })

        settings.outlineView = OutlineView.REFACTORINGS
        publishSettingsChanged()
        find(outline, "tls")
        assertEquals("both views", listOf("Other changes", "  class Server", "    method enableTLS()  changed", "    method handshake(TlsConfig)  changed"), rows(outline))
        find(outline, "nothing like it")
        assertEquals(emptyList<String>(), rows(outline))
        assertEquals(OutlinePanel.NO_MATCHING_ROWS, panel.tree.emptyText.text)
    }

    fun `test outline 18 R7 the count shows the matching rows`() {
        // outline/18-find-in-outline R7
        val outline = open(history(FIND_OLD, FIND_NEW, "Server.java")).awaitResult()
        val count = outline.panel.findCount
        find(outline, "tls")
        assertEquals("the row above them does not count", "2 matches", count.text)
        find(outline, "enabletls")
        assertEquals("1 match", count.text)
        find(outline, "zzz")
        assertEquals("0 matches", count.text)
        find(outline, "")
        assertEquals("", count.text)
        outline.panel.setSize(400, 600)
        layOut(outline.panel)
        find(outline, "tls")
        layOut(outline.panel)
        assertTrue("at the field's right end", count.x >= outline.panel.findField.x + outline.panel.findField.width)
    }

    fun `test outline 18 R8 R9 R10 Up Down Enter and Esc`() {
        // outline/18-find-in-outline R8, R9, R10
        val shown = open(history(FIND_OLD, FIND_NEW, "Server.java"))
        val outline = shown.awaitResult()
        val panel = outline.panel
        val actions = ActionUtil.getActions(panel.findField.textEditor)
        for ((action, key) in listOf(panel.findUpAction to "UP", panel.findDownAction to "DOWN", panel.findEnterAction to "ENTER", panel.findCloseAction to "ESCAPE")) {
            assertTrue(key, action in actions)
            assertTrue(key, action.shortcutSet.shortcuts.any { it is KeyboardShortcut && it.firstKeyStroke == KeyStroke.getKeyStroke(key) })
        }
        select(outline, "method close()  changed")
        find(outline, "tls")
        assertNull("the selected row is hidden", panel.selectedItem())

        perform(panel.findDownAction)
        assertEquals("the row above the matches is passed", "method enableTLS()  changed", panel.selectedItem()?.label)
        assertTrue("shown in the editors as a click does", outline.navigator.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == FIND_NEW.indexOf("void enableTLS") })
        perform(panel.findDownAction)
        assertEquals("method handshake(TlsConfig)  changed", panel.selectedItem()?.label)
        perform(panel.findDownAction)
        assertEquals("the last match stays", "method handshake(TlsConfig)  changed", panel.selectedItem()?.label)
        perform(panel.findUpAction)
        assertEquals("method enableTLS()  changed", panel.selectedItem()?.label)
        perform(panel.findUpAction)
        assertEquals("the first match stays", "method enableTLS()  changed", panel.selectedItem()?.label)
        assertTrue("stepping leaves the field open", panel.findPanel.isVisible)

        perform(panel.findEnterAction)
        assertEquals("Enter keeps the selection", "method enableTLS()  changed", panel.selectedItem()?.label)
        assertTrue("and the field", panel.findPanel.isVisible)

        perform(panel.findCloseAction)
        assertFalse(panel.findPanel.isVisible)
        assertEquals("", panel.findField.text)
        assertEquals(4, rows(outline).size)
        assertEquals("Esc keeps the selection", "method enableTLS()  changed", panel.selectedItem()?.label)

        // The row selected before a find that hides it comes back.
        select(outline, "method close()  changed")
        find(outline, "zzz")
        perform(panel.findCloseAction)
        assertEquals("method close()  changed", panel.selectedItem()?.label)
        assertEquals(0, panel.tree.emptyText.text.indexOf("No structural changes"))

        find(outline, "tls")
        outline.setMinimised(true)
        assertFalse("minimizing closes the field", panel.findPanel.isVisible)
        outline.setMinimised(false)
        find(outline, "tls")
        outline.setOutlineVisible(false)
        assertFalse("hiding closes the field", panel.findPanel.isVisible)
    }

    fun `test outline 18 R11 the summary and filters are untouched`() {
        // outline/18-find-in-outline R11
        val outline = open(history(FIND_OLD, FIND_NEW, "Server.java")).awaitResult()
        val panel = outline.panel
        val state = outline.state as OutlineState.Shown
        val before = settings.state
        val summary = panel.summary.fullText
        val compact = panel.summary.text
        select(outline, "class Server")
        find(outline, "tls")
        assertEquals(summary, panel.summary.fullText)
        assertEquals(compact, panel.summary.text)
        assertSame("the result and its rows stay", state, outline.state)
        assertEquals(before.hiddenChangeTypes, settings.state.hiddenChangeTypes)
        assertEquals(before.hideReviewed, settings.hideReviewed)
        // A shown row keeps the rows the field hides: marking the container still marks all its changes.
        assertEquals("class Server", panel.selectedItem()?.title)
        outline.markSelected(true)
        assertTrue(panel.summary.fullText, panel.summary.fullText.endsWith("3/3 reviewed"))
    }

    fun `test outline 18 R12 a new result is filtered again`() {
        // outline/18-find-in-outline R12
        val shown = open(history(FIND_OLD, FIND_NEW, "Server.java"))
        val outline = shown.awaitResult()
        find(outline, "tls")
        val first = (outline.state as OutlineState.Shown).result
        outline.refresh()
        assertEquals("the field stays while comparing", true, outline.panel.findPanel.isVisible)
        awaitResult(outline) { it.result !== first }
        assertEquals(listOf("class Server", "  method enableTLS()  changed", "  method handshake(TlsConfig)  changed"), rows(outline))
        assertEquals("2 matches", outline.panel.findCount.text)

        settings.hiddenChangeTypes = setOf(ChangeType.CHANGED)
        publishSettingsChanged()
        assertEquals("a filter change is applied under the find text", emptyList<String>(), rows(outline))
        settings.hiddenChangeTypes = emptySet()
        publishSettingsChanged()
        assertEquals(3, rows(outline).size)

        select(outline, "method handshake(TlsConfig)  changed")
        outline.markSelected(true)
        assertEquals(listOf("class Server", "  method enableTLS()  changed", "  method handshake(TlsConfig)  changed, reviewed"), rows(outline))
        assertEquals("method handshake(TlsConfig)  changed, reviewed", outline.panel.selectedItem()?.label)
    }

    fun `test outline 16 R16 the actions step through the find field's rows`() {
        // outline/16-review-navigation R10, R12, R16; outline/18-find-in-outline R16
        assertTrue("all three are on by default", settings.quieterOutlineRows && settings.reviewNavigation && settings.findInOutline)
        val outline = open(history(FIND_OLD, FIND_NEW, "Server.java")).awaitResult()
        val panel = outline.panel
        fun step(id: String): String? {
            perform(id, outline)
            return panel.selectedItem()?.title
        }
        find(outline, "e")
        assertEquals(4, rows(outline).size)
        find(outline, "tls")
        assertEquals("method enableTLS()", step("SmartDiff.NextChange"))
        assertEquals("method handshake(TlsConfig)", step("SmartDiff.NextChange"))
        assertEquals("the hidden row below is not a step", "method handshake(TlsConfig)", step("SmartDiff.NextChange"))
        assertEquals("method enableTLS()", step("SmartDiff.PreviousChange"))
        assertEquals("the container above is passed", "method enableTLS()", step("SmartDiff.PreviousChange"))

        assertEquals("method handshake(TlsConfig)", step("SmartDiff.MarkReviewedAndNext"))
        assertEquals("nothing shown is left", "method handshake(TlsConfig)", step("SmartDiff.MarkReviewedAndNext"))
        assertEquals("All shown changes reviewed (1 hidden)", panel.statusLine.text)
        panel.stopStatusMessage()
        assertEquals("the hidden row is not marked", listOf("class Server", "  method enableTLS()  changed, reviewed", "  method handshake(TlsConfig)  changed, reviewed"), rows(outline))

        find(outline, "nothing like it")
        assertFalse("no change row is shown", panel.statusLine.isVisible)
        perform(panel.findCloseAction)
        assertTrue(panel.statusLine.isVisible)
        assertEquals("<html>2/3 reviewed", panel.statusLine.text.substringBefore(" · "))
        assertEquals("every row counts again", "method close()", step("SmartDiff.MarkReviewedAndNext"))

        settings.hideReviewed = true
        outline.clearReviewedMarks()
        publishSettingsChanged()
        find(outline, "tls")
        panel.tree.clearSelection()
        step("SmartDiff.NextChange")
        assertEquals("with Hide Reviewed too", "method handshake(TlsConfig)", step("SmartDiff.MarkReviewedAndNext"))
        assertEquals(listOf("class Server", "  method handshake(TlsConfig)  changed"), rows(outline))
    }

    fun `test outline 18 R18 the caret and markers do not select hidden rows`() {
        // outline/18-find-in-outline R18; outline/07-outline-caret-follow R1; outline/13-moved-code-markers R7
        val shown = open(history(FIND_OLD, FIND_NEW, "Server.java"))
        val outline = shown.awaitResult()
        val panel = outline.panel
        select(outline, "method close()  changed")
        val path = panel.selectedPath()!!
        val item = panel.selectedItem()!!
        panel.tree.clearSelection()
        find(outline, "server")
        assertEquals("only the row above it stays", listOf("class Server"), rows(outline))
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false
        shown.viewer.editor2.caretModel.moveToOffset(item.newRange!!.start + 1)
        outline.fireCaretFollow()
        assertNull("caret follow selects nothing", panel.selectedItem())
        assertTrue("and leaves the field open", panel.findPanel.isVisible)

        assertFalse(panel.reveal(path, exact = true))
        outline.revealFromMarker(path)
        assertFalse("the marker closes the field", panel.findPanel.isVisible)
        assertEquals("method close()  changed", panel.selectedItem()?.label)
    }

    fun `test outline 18 R14 R15 the setting off removes the field and switching does not compare`() {
        // outline/18-find-in-outline R14, R15; settings/01-settings-page R35
        val engine = CountingEngine(resultFactory = { _, _ ->
            ComparisonResult(
                EngineId("smartdiff.test.find"), "1", Status.ANALYZED,
                changes = listOf("tls", "close").mapIndexed { i, name ->
                    ChangeNode(Subject.Declaration(DeclarationKind.METHOD, name, ""), TextRange(i * 5, i * 5 + 5), TextRange(i * 5, i * 5 + 5), Presence.MATCHED, content = Content.CHANGED)
                },
            )
        })
        maskEngines(engine)
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val panel = outline.panel
        val state = outline.state
        val calls = engine.calls
        find(outline, "tls")
        assertEquals(1, rows(outline).size)

        for (on in listOf(false, true, false)) {
            settings.findInOutline = on
            publishSettingsChanged()
            assertEquals("every row is back", listOf("method tls()  changed", "method close()  changed"), rows(outline))
            assertEquals(on, panel.findAction in ActionUtil.getActions(panel.tree))
            assertEquals(on, UIUtil.isAncestor(panel, panel.findPanel))
            assertFalse(panel.findPanel.isVisible)
            if (!on) {
                perform(panel.findAction)
                assertFalse("nothing opens it", panel.findPanel.isVisible)
            }
        }
        panel.setSize(400, 600)
        layOut(panel)
        assertEquals("only the header is above the rows", panel.header.preferredSize.height, panel.header.parent.height)
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, engine.calls)
        assertSame("the result stays", state, outline.state)
        assertSame("the diff is not reopened", outline, OutlineController.of(shown.viewer))
    }

    fun `test outline 20 R2 R11 the help button shows only while the setting is on`() {
        // outline/20-label-legend R2, R11; outline/10-outline-settings-button R11; outline/15-compact-outline-header R2
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val legend = panel.legendAction
        assertEquals(AllIcons.Actions.Help, legend.templatePresentation.icon)
        val presentation = TestActionEvent.createTestEvent(legend).also(legend::update).presentation
        assertEquals("the tooltip", "What the labels mean", presentation.text)
        assertNull("nothing repeats it", presentation.description)
        for (on in listOf(true, false, true)) {
            settings.labelLegend = on
            publishSettingsChanged()
            assertEquals(on, isShown(legend))
            val buttons = actionsOf(panel.toolbar)
            assertSame("before the overflow button", panel.overflowAction, buttons[buttons.indexOf(legend) + 1])
            val toolbar = panel.toolbar as ActionToolbarImpl
            UIUtil.markAsShowing(panel, true)
            PlatformTestUtil.waitForFuture(toolbar.updateActionsAsync())
            val shown = UIUtil.findComponentsOfType(toolbar, com.intellij.openapi.actionSystem.impl.ActionButton::class.java).map { it.action }
            assertEquals("the toolbar follows: $shown", on, legend in shown)
            if (!on) {
                panel.legendShower = { _, _ -> fail("the action does nothing while the setting is off") }
                perform(legend)
            }
        }
    }

    fun `test outline 31 R2 R3 R11 R12 single keys run the review actions in the tree`() {
        // outline/31-outline-review-keys R2, R3, R11, R12
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        fun press(code: Int, modifiers: Int = 0) {
            val event = KeyEvent(panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), modifiers, code, KeyEvent.CHAR_UNDEFINED)
            panel.tree.keyListeners.forEach { it.keyPressed(event) }
        }
        fun selected() = panel.selectedItem()?.label
        select(outline, "method hello()  changed")

        press(KeyEvent.VK_J)
        assertEquals("J goes to the next change", "method bye()  added", selected())
        press(KeyEvent.VK_K)
        assertEquals("K goes to the previous change", "method hello()  changed", selected())
        press(KeyEvent.VK_L)
        assertEquals("L flags the row", "method hello()  changed, review later", selected())
        press(KeyEvent.VK_L)
        assertEquals("L again takes the flag off", "method hello()  changed", selected())
        // outline/54 R1: Space goes on, Shift+Space only toggles.
        press(KeyEvent.VK_SPACE)
        assertEquals("Space marks and moves on", "method bye()  added", selected())
        assertTrue(panel.summary.fullText, panel.summary.fullText.endsWith("1/2 reviewed"))
        press(KeyEvent.VK_SPACE, java.awt.event.InputEvent.SHIFT_DOWN_MASK)
        assertEquals("Shift+Space marks and stays", "method bye()  added, reviewed", selected())
        press(KeyEvent.VK_SPACE, java.awt.event.InputEvent.SHIFT_DOWN_MASK)
        assertEquals("Shift+Space again unmarks", "method bye()  added", selected())
        press(KeyEvent.VK_J, java.awt.event.InputEvent.CTRL_DOWN_MASK)
        assertEquals("with Ctrl, J runs nothing", "method bye()  added", selected())

        settings.reviewNavigation = false
        press(KeyEvent.VK_K)
        assertEquals("K does nothing while its action is hidden", "method bye()  added", selected())
        // outline/54 R4: without review navigation, Space toggles the mark as Shift+Space does.
        press(KeyEvent.VK_SPACE)
        assertEquals("method bye()  added, reviewed", selected())
        press(KeyEvent.VK_SPACE, java.awt.event.InputEvent.SHIFT_DOWN_MASK)
        assertEquals("method bye()  added", selected())
        settings.reviewNavigation = true

        settings.singleKeyReview = false
        press(KeyEvent.VK_L)
        assertEquals("off, L does nothing", "method bye()  added", selected())
        press(KeyEvent.VK_SPACE, java.awt.event.InputEvent.SHIFT_DOWN_MASK)
        assertEquals("off, Shift+Space toggles the mark as before", "method bye()  added, reviewed", selected())
    }

    fun `test outline 31 R6 R9 R10 the keys popup and the status line hints`() {
        // outline/31-outline-review-keys R6, R9, R10
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val line = panel.statusLine
        assertTrue(line.isVisible)
        assertEquals("the single keys in one short line", OutlineKeys.statusHints().joinToString(" · "), line.accessibleContext.accessibleName)
        assertFalse("no action names", line.accessibleContext.accessibleName.contains("Next Change"))

        val popups = mutableListOf<com.intellij.ui.popup.AbstractPopup>()
        panel.keysShower = { popup, over ->
            popups += popup as com.intellij.ui.popup.AbstractPopup
            assertSame("over the tree", panel.tree, over)
        }
        val typed = KeyEvent(panel.tree, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, '?')
        panel.tree.keyListeners.forEach { it.keyTyped(typed) }
        val popup = popups.single()
        val text = UIUtil.findComponentsOfType(popup.content, javax.swing.JLabel::class.java).joinToString { it.text }
        assertTrue(text, text.contains(OutlineKeys.Key.MARK_AND_NEXT.text) && text.contains("Review later"))
        assertTrue("Esc closes it", popup.isCancelKeyEnabled)
        popup.cancel()

        settings.singleKeyReview = false
        panel.updateStatusLine()
        assertTrue("off, the Keymap shortcuts again", line.accessibleContext.accessibleName.startsWith("Mark Reviewed and Next"))
        panel.tree.keyListeners.forEach { it.keyTyped(typed) }
        assertEquals("off, ? opens nothing", 1, popups.size)
    }

    fun `test outline 35 R2 R3 R4 R7 R9 hiding the key hints keeps the progress and the keys`() {
        // outline/35-key-hints-toggle R2, R3, R4, R7, R9
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val line = panel.statusLine
        val hints = OutlineKeys.statusHints().joinToString(" · ")
        assertTrue(line.isVisible)
        assertEquals("R9: on, the line is as before", hints, line.accessibleContext.accessibleName)

        val action = panel.overflowAction.childActionsOrStubs.first { it.templatePresentation.text == OutlinePanel.SHOW_KEY_HINTS }
        assertSame("R4: the More menu's checkbox", panel.showKeyHintsAction, action)
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
        assertTrue((action as com.intellij.openapi.actionSystem.ToggleAction).isSelected(event))
        action.setSelected(event, false)
        assertFalse(settings.showKeyHints)
        assertEquals("R7: the open outline follows", "", line.accessibleContext.accessibleName)
        assertFalse("R2: with nothing to say, the line takes no room", line.isVisible)

        select(outline, "method hello()  changed")
        perform(panel.markReviewedAction)
        panel.updateStatusLine()
        assertTrue("R2: the progress stays", line.isVisible)
        assertFalse("R2: no keys", line.accessibleContext.accessibleName.contains(OutlineKeys.Key.NEXT.text + "/"))
        assertTrue(line.accessibleContext.accessibleName, line.accessibleContext.accessibleName.contains("reviewed"))

        val event2 = KeyEvent(panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_J, KeyEvent.CHAR_UNDEFINED)
        panel.tree.keyListeners.forEach { it.keyPressed(event2) }
        assertEquals("R3: J still moves", "method bye()  added", panel.selectedItem()?.label)

        action.setSelected(event, true)
        assertTrue("on again, the hints come back", line.accessibleContext.accessibleName.endsWith(hints))
    }

    fun `test outline 35 R2 a message shows in a line with no hints`() {
        // outline/35-key-hints-toggle R2
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val balloons = mutableListOf<String>()
        panel.balloonShower = { balloons += it }
        panel.setShowKeyHints(false)
        assertFalse(panel.statusLine.isVisible)
        panel.showStatusMessage(OutlinePanel.ALL_REVIEWED)
        assertTrue("the line shows the message", panel.statusLine.isVisible)
        assertEquals(OutlinePanel.ALL_REVIEWED, panel.statusLine.text)
        assertTrue("no balloon", balloons.isEmpty())
        panel.stopStatusMessage()
        panel.updateStatusLine()
        assertFalse("hidden again after the message", panel.statusLine.isVisible)
    }

    fun `test outline 35 R6 the keys popup's link switches the hints`() {
        // outline/35-key-hints-toggle R6
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val popups = mutableListOf<com.intellij.ui.popup.AbstractPopup>()
        panel.keysShower = { popup, _ -> popups += popup as com.intellij.ui.popup.AbstractPopup }
        panel.showKeys()
        val link = UIUtil.findComponentsOfType(popups.single().content, com.intellij.ui.HyperlinkLabel::class.java).single()
        assertEquals(OutlinePanel.HIDE_KEY_HINTS_LINK, link.text)
        link.doClick()
        assertFalse(settings.showKeyHints)
        assertTrue("the popup closes", popups.single().isDisposed)

        panel.showKeys()
        val next = UIUtil.findComponentsOfType(popups.last().content, com.intellij.ui.HyperlinkLabel::class.java).single()
        assertEquals(OutlinePanel.SHOW_KEY_HINTS_LINK, next.text)
        popups.last().cancel()
    }

    fun `test outline 20 R3 the legend opens and closes`() {
        // outline/20-label-legend R3
        val panel = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        val popups = mutableListOf<com.intellij.ui.popup.AbstractPopup>()
        panel.legendShower = { popup, under ->
            popups += popup as com.intellij.ui.popup.AbstractPopup
            assertTrue("under the outline's own component", SwingUtilities.isDescendingFrom(under, panel))
        }
        perform(panel.legendAction)
        val popup = popups.single()
        assertTrue("Esc closes it", popup.isCancelKeyEnabled)
        assertTrue("a click outside closes it", popup.isCancelOnClickOutside)
        assertEquals(LabelLegend.entries(settings).size, UIUtil.findComponentsOfType(popup.content, SimpleColoredComponent::class.java).count { it.getCharSequence(false).isNotEmpty() })
        popup.cancel()
        assertTrue(popup.isDisposed)
        perform(panel.legendAction)
        assertEquals("it opens again", 2, popups.size)
        popups.last().cancel()
    }

    fun `test outline 20 R9 R10 a dot points to the legend until it was opened`() {
        // outline/20-label-legend R9, R10, R11; outline/53-roomier-outline R1
        settings.labelLegendHintShown = false
        fun opened() = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult().panel
        fun shown(panel: OutlinePanel) = TestActionEvent.createTestEvent(panel.legendAction).also(panel.legendAction::update).presentation
        val first = opened()
        val second = opened()
        for (panel in listOf(first, second)) {
            assertSame(DotIcon.HELP, shown(panel).icon)
            assertEquals("New to SMART Diff? See what the labels mean", shown(panel).text)
            panel.setSize(600, 600)
            layOut(panel)
            assertEquals("nothing is between the header and the rows", panel.header.height, SwingUtilities.convertPoint(panel.tree.parent, 0, 0, panel).y)
        }

        var opens = 0
        first.legendShower = { popup, _ -> opens++; popup.cancel() }
        perform(first.legendAction)
        assertEquals(1, opens)
        assertTrue(settings.labelLegendHintShown)
        for (panel in listOf(first, second, opened())) {
            assertEquals("the dot leaves every outline for good", AllIcons.Actions.Help, shown(panel).icon)
            assertEquals("What the labels mean", shown(panel).text)
        }
    }

    fun `test outline 20 R12 switching does not compare again`() {
        // outline/20-label-legend R11, R12; settings/01-settings-page R35
        settings.labelLegendHintShown = false
        val engine = CountingEngine(resultFactory = { _, _ ->
            ComparisonResult(
                EngineId("smartdiff.test.legend"), "1", Status.ANALYZED,
                changes = listOf(ChangeNode(Subject.Declaration(DeclarationKind.METHOD, "a", ""), TextRange(0, 5), TextRange(0, 5), Presence.MATCHED, content = Content.CHANGED)),
            )
        })
        maskEngines(engine)
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val state = outline.state
        val calls = engine.calls
        val model = outline.panel.tree.model
        for (on in listOf(false, true, false)) {
            settings.labelLegend = on
            publishSettingsChanged()
            assertEquals(on, isShown(outline.panel.legendAction))
        }
        assertFalse("switching does not use up the dot", settings.labelLegendHintShown)
        outline.panel.setSize(400, 600)
        layOut(outline.panel)
        assertEquals("only the header is above the rows", outline.panel.header.preferredSize.height, outline.panel.header.parent.height)
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, engine.calls)
        assertSame("the result stays", state, outline.state)
        assertSame("the rows are not rebuilt", model, outline.panel.tree.model)
    }

    fun `test the outline starts hidden when the setting is off`() {
        settings.showOutline = false

        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))

        assertFalse(shown.outline.isOutlineVisible)
        assertEquals(OutlineState.Hidden, shown.outline.state)
        assertFalse(UIUtil.isAncestor(shown.viewer.component, shown.outline.panel))
    }

    fun `test a test-only engine appears in the dropdown and can be selected`() {
        ExtensionTestUtil.addExtensions(ComparisonEngineFactory.EP_NAME, listOf(TestLineEngineFactory()), testRootDisposable)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val engines = outline.panel.engines
        assertTrue("the dropdown is shown when two engines apply", engines.isVisible)
        assertEquals(listOf("Declarations", "Lines (test)"), (0 until engines.itemCount).map { engines.getItemAt(it).displayName })
        assertEquals("Declarations", (engines.selectedItem as ComparisonEngine).displayName)

        engines.selectedItem = (0 until engines.itemCount).map { engines.getItemAt(it) }.single { it.id == TestLineEngine.ID }

        val result = awaitResult(outline) { it.result.engineId == TestLineEngine.ID }
        assertEquals(TestLineEngine.ID, result.result.engineId)
        assertEquals(listOf("lines 2 changed to 2-4  changed"), rows(outline))
        assertEquals("the choice is stored for the language", TestLineEngine.ID, EngineDefaults.getInstance().get("JAVA"))
    }

    fun `test the dropdown is hidden with a single engine`() {
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertFalse(outline.panel.engines.isVisible)
    }

    fun `test editing a side compares again`() {
        val local = myFixture.addFileToProject("local/Greeter.java", JAVA_NEW).virtualFile
        val shown = open(SimpleDiffRequest("local", DiffContents.vcsRevision(project, JAVA_OLD, "/repo/Greeter.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.awaitResult()
        assertEquals("1 changed · 1 added", outline.panel.summary.fullText)

        val document = (shown.request.contents[1] as DocumentContent).document
        WriteCommandAction.runWriteCommandAction(project) {
            document.insertString(document.text.lastIndexOf("}"), "    void more() {}\n")
        }

        awaitResult(outline) { it.summary == "1 changed · 2 added" }
    }

    fun `test a result over the size limit shows a status message`() {
        // outline/05-analysis-fallback R3
        settings.limits = Limits.DEFAULT.copy(maxChars = 10)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertEquals(Status.TOO_LARGE, (outline.state as OutlineState.Shown).result.status)
        assertTrue(outline.panel.message.text, outline.panel.message.text.contains("Too large to analyze"))
        assertTrue("the reason is shown", outline.panel.message.text.contains("the limit is 10"))
        assertEquals(emptyList<String>(), rows(outline))
    }

    private fun messageLinks(outline: OutlineController): List<com.intellij.ui.components.ActionLink> =
        UIUtil.findComponentsOfType(outline.panel.messageLinks, com.intellij.ui.components.ActionLink::class.java)

    fun `test outline 05 R13 R14 a file over the limits can be analyzed anyway once`() {
        // outline/05-analysis-fallback R13, R14
        val largest = maxOf(JAVA_OLD.length, JAVA_NEW.length)
        settings.limits = Limits.DEFAULT.copy(maxChars = largest - 1)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        assertEquals(Status.TOO_LARGE, (outline.state as OutlineState.Shown).result.status)
        assertEquals(listOf(OutlinePanel.ANALYZE_ANYWAY, OutlinePanel.CHANGE_LIMITS), messageLinks(outline).map { it.text })
        assertTrue(outline.panel.messageLinks.isVisible)

        var opened = 0
        outline.panel.limitsOpener = { opened++ }
        messageLinks(outline).single { it.text == OutlinePanel.CHANGE_LIMITS }.doClick()
        assertEquals("Change Limits… opens the Analysis page", 1, opened)

        messageLinks(outline).single { it.text == OutlinePanel.ANALYZE_ANYWAY }.doClick()
        awaitResult(outline) { it.result.status == Status.ANALYZED }
        assertTrue("the rows are shown", rows(outline).isNotEmpty())
        assertEquals("the stored limits stay", largest - 1, settings.limits.maxChars)
    }

    fun `test outline 05 R14 a file still too large offers only the settings`() {
        // outline/05-analysis-fallback R14
        settings.limits = Limits.DEFAULT.copy(maxChars = 3)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        messageLinks(outline).single { it.text == OutlinePanel.ANALYZE_ANYWAY }.doClick()
        awaitResult(outline) { outline.analyzeAnyway && it.result.status == Status.TOO_LARGE }
        assertTrue("the raised limit is in the reason", outline.panel.message.text.contains("the limit is 30"))
        assertEquals(listOf(OutlinePanel.CHANGE_LIMITS), messageLinks(outline).map { it.text })
    }

    fun `test outline 05 R15 a failed analysis offers to report it without the code`() {
        // outline/05-analysis-fallback R15
        val engine = ResultEngine().apply {
            status = Status.FAILED
            reason = "the engine could not analyze the file"
        }
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        assertEquals(listOf(OutlinePanel.REPORT_PROBLEM), messageLinks(outline).map { it.text })
        val opened = mutableListOf<String>()
        outline.panel.browser = { opened += it }
        messageLinks(outline).single().doClick()
        val url = opened.single()
        assertTrue(url, url.startsWith(FallbackReport.ISSUES_URL + "?title="))
        val decoded = java.net.URLDecoder.decode(url, Charsets.UTF_8)
        assertTrue(decoded, decoded.contains("the engine could not analyze the file"))
        assertTrue(decoded, decoded.contains("Java"))
        assertFalse("no code in the report", decoded.contains("class Greeter"))

        engine.reason = "the old side could not be parsed"
        outline.refresh()
        awaitResult(outline) { it.result.fallbackReason == "the old side could not be parsed" }
        assertEquals("a parse error is the file's problem", emptyList<String>(), messageLinks(outline).map { it.text })
    }

    fun `test a failed comparison shows analysis failed with the reason`() {
        // outline/05-analysis-fallback R4
        val engine = ResultEngine().apply {
            status = Status.FAILED
            reason = "could not read the file"
        }
        maskEngines(engine)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertEquals(Status.FAILED, (outline.state as OutlineState.Shown).result.status)
        assertTrue(outline.panel.message.text, outline.panel.message.text.contains("Analysis failed"))
        assertTrue("the reason is shown", outline.panel.message.text.contains("could not read the file"))
        assertEquals(emptyList<String>(), rows(outline))
    }

    fun `test an unsupported result shows not supported with the reason`() {
        // outline/05-analysis-fallback R12
        val engine = ResultEngine().apply {
            status = Status.UNSUPPORTED
            reason = "not a source file"
        }
        maskEngines(engine)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertEquals(Status.UNSUPPORTED, (outline.state as OutlineState.Shown).result.status)
        assertTrue(outline.panel.message.text, outline.panel.message.text.contains("Not supported"))
        assertTrue("the reason is shown", outline.panel.message.text.contains("not a source file"))
        assertEquals(emptyList<String>(), rows(outline))
    }

    fun `test a partial comparison shows its rows and links to what was not analyzed`() {
        // outline/05-analysis-fallback R6; outline/53-roomier-outline R2, R3
        val engine = ResultEngine().apply {
            status = Status.PARTIAL
            reason = "some source could not be parsed and was not analyzed"
            changes = listOf(
                ChangeNode(
                    Subject.Declaration(DeclarationKind.CLASS, "Greeter", null),
                    TextRange(0, 1), TextRange(0, 1), Presence.MATCHED,
                    content = Content.CHANGED,
                ),
            )
            unanalyzed = listOf(RangePair(TextRange(0, 1), null))
        }
        maskEngines(engine)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertEquals(Status.PARTIAL, (outline.state as OutlineState.Shown).result.status)
        assertTrue("the analyzed rows are shown", rows(outline).contains("class Greeter  changed"))

        val panel = outline.panel
        fun click() {
            panel.setSize(400, 600)
            layOut(panel)
            val bounds = panel.summary.notAnalyzedBounds()!!
            fun event(id: Int) = MouseEvent(panel.summary, id, 0L, 0, bounds.x + bounds.width / 2, bounds.y + bounds.height / 2, 1, false, MouseEvent.BUTTON1)
            assertEquals("the tooltip says what it means", OutlinePanel.NOT_ANALYZED_TOOLTIP, panel.summary.getToolTipText(event(MouseEvent.MOUSE_MOVED)))
            panel.summary.mouseListeners.forEach { it.mouseClicked(event(MouseEvent.MOUSE_CLICKED)) }
        }
        assertEquals("1 changed · 1 not analyzed", panel.summary.text.replace(Regex("<[^>]*>"), ""))
        assertEquals("R2: the accessible name keeps the label's word", "1 changed · 1 unanalyzed", panel.summary.accessibleContext.accessibleName)
        click()
        assertEquals("R2: the group is selected", ItemKind.UNANALYZED_GROUP, panel.selectedItem()?.kind)

        find(outline, "Greeter")
        assertFalse(rows(outline).any { it.startsWith("Unanalyzed") })
        click()
        assertEquals("R3: the find field that hid it is closed", ItemKind.UNANALYZED_GROUP, panel.selectedItem()?.kind)
        assertFalse(panel.findPanel.isVisible)
    }

    fun `test every fallback keeps both editors and never claims the versions are the same`() {
        // outline/05-analysis-fallback R9, R10
        val engine = ResultEngine()
        maskEngines(engine)

        for ((status, reason) in listOf(
            Status.TOO_LARGE to "file has 100 characters, the limit is 10",
            Status.FAILED to "the engine could not analyze the file",
            Status.UNSUPPORTED to "not a source file",
        )) {
            engine.status = status
            engine.reason = reason
            val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
            val outline = shown.awaitResult()

            assertEquals(status.name, JAVA_OLD, shown.viewer.editor1.document.text)
            assertEquals(status.name, JAVA_NEW, shown.viewer.editor2.document.text)
            assertTrue(status.name, UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor1.component))
            assertTrue(status.name, UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor2.component))
            val message = outline.panel.message.accessibleContext.accessibleName.orEmpty()
            assertFalse("a fallback never says the versions behave the same", message.contains("behave the same", ignoreCase = true))
            assertFalse("a fallback never says there are no changes", message.contains("No structural changes", ignoreCase = true))
        }
    }

    fun `test a comparison over the time limit is canceled and shown as failed`() {
        // outline/05-analysis-fallback R5
        val engine = SlowEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)
        settings.limits = Limits.DEFAULT.copy(timeoutMillis = 100)

        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        val result = (outline.state as OutlineState.Shown).result
        assertEquals(Status.FAILED, result.status)
        assertEquals("timed out after 100 ms", result.fallbackReason)
        assertTrue(outline.panel.message.text, outline.panel.message.text.contains("timed out"))
        assertTrue(engine.canceled)
        // outline/05-analysis-fallback R13: a timeout offers the same links as a file over the limits.
        assertEquals(listOf(OutlinePanel.ANALYZE_ANYWAY, OutlinePanel.CHANGE_LIMITS), messageLinks(outline).map { it.text })
    }

    fun `test disposing the viewer cancels the comparison and releases the outline`() {
        val engine = SlowEngine()
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engine)), testRootDisposable)

        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        assertEquals(OutlineState.Loading, shown.outline.state)
        PlatformTestUtil.waitWithEventsDispatching("the engine did not start", { engine.started }, 10)

        Disposer.dispose(shown.disposable)

        PlatformTestUtil.waitWithEventsDispatching("the comparison was not canceled", { engine.canceled }, 10)
        assertEquals(OutlineState.Hidden, shown.outline.state)
        assertNull(OutlineController.of(shown.viewer))
    }

    fun `test a language without an engine shows the outline with an unsupported message`() {
        // engines/04 R1: the NoEngine fallback is what this state is tested with.
        settings.compareLinesWithoutEngine = false
        // outline/05-analysis-fallback R1, R2, R11
        // The light test IDE loads neither properties nor YAML; mask the engines so Kotlin, which is loaded, has none.
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(JavaOnlyEngine())), testRootDisposable)
        val viewer = openAny(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")) as TwosideTextDiffViewer
        val outline = OutlineController.of(viewer)
        assertNotNull("the outline is attached", outline)
        val controller = outline!!

        val languageName = requireNotNull(Language.findLanguageByID("kotlin")?.displayName)
        val state = controller.state as OutlineState.NoEngine
        assertEquals(languageName, state.languageName)
        val message = "No comparison engine supports $languageName files. The native diff shows every change."
        assertEquals(message, controller.panel.message.accessibleContext.accessibleName)
        assertTrue(controller.panel.message.text, controller.panel.message.text.contains(languageName))

        assertTrue(UIUtil.isAncestor(viewer.component, viewer.editor1.component))
        assertTrue(UIUtil.isAncestor(viewer.component, viewer.editor2.component))

        val action = ActionManager.getInstance().getAction("SmartDiff.ToggleOutline") as ToggleOutlineAction
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getSimpleContext(DiffDataKeys.DIFF_VIEWER, viewer))
        action.update(event)
        assertTrue(event.presentation.isEnabledAndVisible)
        assertTrue(action.isSelected(event))

        action.setSelected(event, false)
        assertFalse(UIUtil.isAncestor(viewer.component, controller.panel))
        assertEquals(OutlineState.Hidden, controller.state)
        assertFalse(action.isSelected(event))

        action.setSelected(event, true)
        assertTrue(UIUtil.isAncestor(viewer.component, controller.panel))
        assertEquals(languageName, (controller.state as OutlineState.NoEngine).languageName)
        assertTrue(controller.panel.message.text, controller.panel.message.text.contains(languageName))
    }

    fun `test the setting keeps the outline hidden in a fallback state`() {
        // engines/04 R1: keep the fallback path under test.
        settings.compareLinesWithoutEngine = false
        // outline/05-analysis-fallback R11
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(JavaOnlyEngine())), testRootDisposable)
        settings.showOutline = false

        val shown = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt"))

        assertFalse(shown.outline.isOutlineVisible)
        assertEquals(OutlineState.Hidden, shown.outline.state)
        assertFalse(UIUtil.isAncestor(shown.viewer.component, shown.outline.panel))
    }

    fun `test a plain-text diff gets no outline`() {
        // engines/04 R1: this is the behaviour with the line comparison switched off.
        settings.compareLinesWithoutEngine = false
        val viewer = openAny(history("one\n", "two\n", "notes.txt"))

        assertNull(OutlineController.of(viewer))
        val action = ActionManager.getInstance().getAction("SmartDiff.ToggleOutline") as ToggleOutlineAction
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getSimpleContext(DiffDataKeys.DIFF_VIEWER, viewer))
        action.update(event)
        assertFalse(event.presentation.isEnabledAndVisible)
    }

    fun `test relationships 04 R1 R2 the engine result is replaced by the grouped result`() {
        // relationships/04-rename-grouping R1, R2, R9, R10, R11
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline

        val shownState = awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        assertNull("the resolving note is gone when the pass finishes", shownState.usageNote)
        assertEquals("1 renamed · 1 with usages renamed", outline.panel.summary.fullText)
        assertTrue(rows(outline).any { it.contains("method total → sum()  renamed, 1 usage") })
        assertTrue(rows(outline).any { it.contains("method twice()  usages renamed") })
        assertFalse("the clipboard note is not shown", outline.panel.usageNote.isVisible)
    }

    fun `test relationships 04 R2 the outline shows a resolving note while the pass runs`() {
        // relationships/04-rename-grouping R2
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        val release = CountDownLatch(1)
        outline.passRunner = { request, result, cancellation ->
            release.await(10, TimeUnit.SECONDS)
            ReferencePass.runForBenchmark(project, request, result, cancellation)
        }
        outline.refresh()

        val resolving = awaitResult(outline) { it.usageNote == OutlineController.RESOLVING }
        assertTrue("the note is visible: ${outline.panel.usageNote.text}", outline.panel.usageNote.isVisible)
        assertEquals("Resolving usages…", outline.panel.usageNote.text)
        release.countDown()
        val grouped = awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        assertNull("the resolving note is gone when the pass finishes", grouped.usageNote)
    }

    fun `test relationships 04 R3 a clipboard diff keeps the engine result`() {
        // relationships/04-rename-grouping R3
        val outline = open(history(USAGE_OLD, USAGE_NEW, "Order.java")).awaitResult()

        assertEquals("1 changed · 1 rename candidate", outline.panel.summary.fullText)
        assertFalse(rows(outline).any { it.contains("usage") })
        assertFalse(outline.panel.usageNote.isVisible)
        assertEquals(null, (outline.state as OutlineState.Shown).usageNote)
    }

    fun `test relationships 04 R3 opening a diff reads the project file index off the EDT`() {
        // relationships/04-rename-grouping R3; issue #139: no slow-operation warning on the EDT
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val checks = AtomicInteger()
        val edtChecks = AtomicInteger()
        val previous = ReferencePass.inContentCheck
        ReferencePass.inContentCheck = { project, file ->
            checks.incrementAndGet()
            if (ApplicationManager.getApplication().isDispatchThread) edtChecks.incrementAndGet()
            ProjectFileIndex.getInstance(project).isInContent(file)
        }
        try {
            val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
            awaitResult(shown.outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        } finally {
            ReferencePass.inContentCheck = previous
        }

        assertTrue("the pass checks the file index", checks.get() > 0)
        assertEquals("the project file index is never read on the EDT", 0, edtChecks.get())
    }

    fun `test relationships 04 R3 a file outside the project keeps the engine result and no note`() {
        // relationships/04-rename-grouping R3; issue #139: no Resolving note lingers when the file is not applicable
        val file = Files.createTempFile("outside-project", ".java").toFile()
        file.writeText(USAGE_NEW)
        VfsRootAccess.allowRootAccess(testRootDisposable, file.canonicalFile.parentFile.absolutePath)
        val virtualFile = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)
        checkNotNull(virtualFile) { "the temp file was not found in the local file system" }
        try {
            val shown = open(SimpleDiffRequest("outside", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, virtualFile), "HEAD", "Current"))
            val outline = shown.outline
            val state = awaitResult(outline) { it.usageNote == null && labels(it.items).none { label -> label.contains("usages renamed") } }

            assertNull("the resolving note does not linger", state.usageNote)
            assertFalse(outline.panel.usageNote.isVisible)
            assertEquals("1 changed · 1 rename candidate", outline.panel.summary.fullText)
        } finally {
            file.delete()
        }
    }

    fun `test relationships 04 R8 the filter never hides a grouped usage`() {
        // relationships/04-rename-grouping R8; declarations/06-change-labels R14
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }

        outline.setHidden(ChangeType.CHANGED, true)

        assertTrue(rows(outline).any { it.contains("method twice()  usages renamed") })
        assertEquals("1 renamed · 1 with usages renamed", outline.panel.summary.fullText)
    }

    fun `test relationships 04 R2 replacing the model keeps the selection`() {
        // relationships/04-rename-grouping R2
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        val release = CountDownLatch(1)
        outline.passRunner = { request, result, cancellation ->
            release.await(10, TimeUnit.SECONDS)
            ReferencePass.runForBenchmark(project, request, result, cancellation)
        }
        outline.refresh()
        awaitResult(outline) { it.usageNote == OutlineController.RESOLVING }

        select(outline, "method total → sum()  rename candidate")
        release.countDown()

        awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        assertEquals("method total → sum()  renamed, 1 usage", outline.panel.selectedItem()?.label)
    }

    fun `test relationships 04 R11 selecting the rename frames every grouped usage`() {
        // relationships/04-rename-grouping R11
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }

        select(outline, "method total → sum()  renamed, 1 usage")

        val oldStart = USAGE_OLD.indexOf("total() * 2")
        val newStart = USAGE_NEW.indexOf("sum() * 2")
        assertTrue(
            "the old usage is highlighted: ${outline.navigator.shown.map { it.startOffset }}",
            outline.navigator.shown.any { it.document === shown.viewer.editor1.document && it.startOffset == oldStart },
        )
        assertTrue(
            "the new usage is highlighted: ${outline.navigator.shown.map { it.startOffset }}",
            outline.navigator.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == newStart },
        )
    }

    fun `test relationships 04 R17 a timed out pass shows usages not grouped`() {
        // relationships/04-rename-grouping R17
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        outline.passRunner = { _, result, _ -> ReferencePass.Outcome(result, ReferencePass.Status.TIMED_OUT) }
        outline.refresh()

        val state = awaitResult(outline) { it.usageNote == OutlineController.USAGES_NOT_GROUPED }
        assertTrue(outline.panel.usageNote.isVisible)
        assertEquals("usages not grouped", outline.panel.usageNote.text)
        assertFalse("no partial usage evidence is kept", labels(state.items).any { it.contains("usages renamed") })
    }

    fun `test relationships 04 R17 a dumb project shows usages not grouped`() {
        // relationships/04-rename-grouping R17
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        outline.passRunner = { _, result, _ -> ReferencePass.Outcome(result, ReferencePass.Status.NOT_GROUPED, dumb = true) }
        outline.refresh()

        awaitResult(outline) { it.usageNote == OutlineController.USAGES_NOT_GROUPED }
        assertTrue(outline.panel.usageNote.isVisible)
        assertEquals("usages not grouped", outline.panel.usageNote.text)
    }

    fun `test relationships 04 R16 an edit during the pass discards its result`() {
        // relationships/04-rename-grouping R16
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        val release = CountDownLatch(1)
        var calls = 0
        outline.passRunner = { request, result, cancellation ->
            if (calls++ == 0) {
                release.await(10, TimeUnit.SECONDS)
                ReferencePass.runForBenchmark(project, request, result, cancellation)
            } else {
                ReferencePass.Outcome(result, ReferencePass.Status.NOT_GROUPED)
            }
        }
        outline.refresh()
        awaitResult(outline) { it.usageNote == OutlineController.RESOLVING }

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, "// edited\n")
        }
        PlatformTestUtil.waitWithEventsDispatching("the edited comparison did not run", { calls >= 2 }, 20)
        release.countDown()

        val state = awaitResult(outline) { it.usageNote == null && labels(it.items).none { label -> label.contains("usages renamed") } }
        assertFalse(labels(state.items).any { it.contains("usages renamed") })
    }

    fun `test outline 32 R2 the filter menu has its sections in order`() {
        // outline/32-outline-filter-and-view-switcher R1, R2
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val filter = findAction(outline.panel, OutlinePanel.FILTER) as DefaultActionGroup
        assertTrue(filter.isPopup)
        val headers = filter.getChildren(null).filterIsInstance<Separator>().map { it.text }
        assertEquals(
            listOf(OutlinePanel.CHANGE_TYPES_SECTION, OutlinePanel.REVIEW_STATE_SECTION, OutlinePanel.SHOW_ONLY_SECTION, OutlinePanel.SHARED_FILTER),
            headers,
        )
        val entries = filter.getChildren(null).toList()
        assertSame("the relationship kinds are a section of the same menu", outline.panel.kindsAction, entries[entries.indexOfFirst { it is Separator && it.text == OutlinePanel.REVIEW_STATE_SECTION } - 1])
        assertFalse(outline.panel.kindsAction.isPopup)
        assertEquals(OutlinePanel.RELATIONSHIP_KINDS_SECTION, (outline.panel.kindsAction.getChildren(null).first() as Separator).text)
        assertEquals(ChangeType.entries.map { it.text }, entries.drop(1).take(ChangeType.entries.size).map { it.templatePresentation.text })
        // outline/52 R3, R5, R7: the menu only filters, and ends with Clear Filter.
        assertEquals(
            listOf(OutlinePanel.HIDE_REVIEWED, OutlinePanel.ONLY_UNRESOLVED_COMMENTS, OutlinePanel.SHOW_ONLY_SECTION, "All Changes", "Review Later Only", "Changed Since Review Only", OutlinePanel.SHARED_FILTER, OutlinePanel.CLEAR_FILTER),
            entries.takeLast(8).map { if (it is Separator) it.text else it.templatePresentation.text },
        )
        // outline/52 R8
        val more = outline.panel.overflowAction.getChildren(null).map { it.templatePresentation.text }
        assertEquals("folding follows Copy Structural Summary", OutlinePanel.FOLD_QUIET_DECLARATIONS, more[1])
        assertNull("no separate kinds button", toolbarActions(outline.panel).firstOrNull { it === outline.panel.kindsAction })
    }

    fun `test outline 52 R1 R3 Show all and Clear Filter turn every filter off`() {
        // outline/52-clear-outline-filters R1, R3
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val result = (outline.state as OutlineState.Shown).result
        val clear = panel.clearFilterAction
        fun enabled(): Boolean = TestActionEvent.createTestEvent(clear).also(clear::update).presentation.isEnabled
        panel.setSize(600, 600)
        layOut(panel)
        assertNull("nothing is hidden", panel.summary.showAllBounds())
        assertFalse(enabled())

        settings.hiddenRelationshipKinds = setOf(RelationshipKind.RENAME)
        settings.hideReviewed = true
        outline.setHidden(ChangeType.ADDED, true)
        layOut(panel)
        assertEquals("1 changed · 1 added · 1 hidden · Show all", panel.summary.text.replace(Regex("<[^>]*>"), ""))
        assertTrue(enabled())
        val link = panel.summary.showAllBounds()!!
        fun click(x: Int, y: Int) = panel.summary.dispatchEvent(
            MouseEvent(panel.summary, MouseEvent.MOUSE_CLICKED, 0L, 0, x, y, 1, false, MouseEvent.BUTTON1),
        )
        click(link.x / 2, link.y + link.height / 2)
        assertTrue("a click beside the link does nothing", panel.filterActive())
        // The link's box reaches the position after its last letter.
        val label = panel.summary
        val view = label.getClientProperty(BasicHTML.propertyKey) as View
        val after = view.document.getText(0, view.document.length).indexOf(OutlinePanel.SHOW_ALL) + OutlinePanel.SHOW_ALL.length
        val area = Rectangle(label.insets.left, 0, label.width - label.insets.left - label.insets.right, label.height)
        assertEquals(view.modelToView(after, area, Position.Bias.Forward).bounds.x.toFloat(), (link.x + link.width).toFloat(), 1.5f)
        click(link.x + link.width - 2, link.y + link.height / 2)

        assertFalse(panel.filterActive())
        assertEquals(emptySet<ChangeType>(), settings.hiddenChangeTypes)
        assertEquals(emptySet<RelationshipKind>(), settings.hiddenRelationshipKinds)
        assertFalse(settings.hideReviewed)
        assertEquals(listOf("class Greeter", "  method hello()  changed", "  method bye()  added"), rows(outline))
        assertSame("no new comparison", result, (outline.state as OutlineState.Shown).result)

        settings.showOnly = ShowOnly.REVIEW_LATER
        publishSettingsChanged()
        assertEquals(listOf("The filter hides every change", "Only review later", OutlinePanel.CLEAR_FILTER), emptyLines(outline))
        clear.actionPerformed(TestActionEvent.createTestEvent(clear))
        assertEquals(ShowOnly.ALL, settings.showOnly)
        assertEquals(3, rows(outline).size)
    }

    fun `test outline 52 R2 the empty outline's lines fit a narrow outline`() {
        // outline/52-clear-outline-filters R2
        settings.markCommentOnly = true
        settings.markRewriteOnly = true
        settings.hideReviewed = true
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        ChangeType.entries.forEach { outline.setHidden(it, true) }
        val lines = ShowOnly.entries.flatMap { outline.setShowOnly(it); emptyLines(outline) }.distinct()
        assertTrue("$lines", lines.containsAll(listOf("The filter hides every change", "Hidden: Formatting-only", "Hidden: reviewed changes", "Only changed since review")))
        for (type in ChangeType.entries) assertTrue("${type.text} is named in $lines", lines.any { type.text in it })
        val metrics = outline.panel.tree.getFontMetrics(outline.panel.tree.font)
        for (line in lines) assertTrue("'$line' is ${metrics.stringWidth(line)} px wide", metrics.stringWidth(line) <= JBUI.scale(200))
    }

    fun `test outline 52 R5 the Show choices exclude each other`() {
        // outline/52-clear-outline-filters R5
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val filter = findAction(outline.panel, OutlinePanel.FILTER) as DefaultActionGroup
        val choices = ShowOnly.entries.map { only -> filter.getChildren(null).single { it.templatePresentation.text == OutlinePanel.showOnlyText(only) } as ToggleAction }
        fun selected() = choices.map { it.isSelected(TestActionEvent.createTestEvent(it)) }
        fun choose(index: Int, state: Boolean = true) = choices[index].setSelected(TestActionEvent.createTestEvent(choices[index]), state)
        assertEquals(listOf(true, false, false), selected())
        choose(1)
        assertEquals(listOf(false, true, false), selected())
        choose(2)
        assertEquals(listOf(false, false, true), selected())
        choose(2, state = false)
        assertEquals("choosing it again keeps it", listOf(false, false, true), selected())
        choose(0)
        assertEquals(listOf(true, false, false), selected())
        assertEquals(3, rows(outline).size)
    }

    fun `test outline 32 R4 the filter button shows a dot while a filter hides rows`() {
        // outline/32-outline-filter-and-view-switcher R4
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val filter = findAction(outline.panel, OutlinePanel.FILTER) as DefaultActionGroup
        fun icon(): javax.swing.Icon? {
            val event = TestActionEvent.createTestEvent(filter)
            filter.update(event)
            return event.presentation.icon
        }
        assertFalse(outline.panel.filterActive())
        assertSame(AllIcons.General.Filter, icon())

        outline.setHidden(ChangeType.ADDED, true)
        assertTrue(outline.panel.filterActive())
        assertSame(DotIcon.FILTER, icon())
        outline.setHidden(ChangeType.ADDED, false)

        settings.markCommentOnly = false
        settings.hiddenChangeTypes = setOf(ChangeType.COMMENT_ONLY)
        assertFalse("a type that cannot show hides nothing", outline.panel.filterActive())
        settings.hiddenChangeTypes = emptySet()

        settings.hiddenRelationshipKinds = setOf(RelationshipKind.RENAME)
        assertFalse("relationship kinds count only in the refactorings view", outline.panel.filterActive())
        settings.outlineView = OutlineView.REFACTORINGS
        assertTrue(outline.panel.filterActive())
        settings.outlineView = OutlineView.CONTAINER_TREE
        settings.hiddenRelationshipKinds = emptySet()

        settings.hideReviewed = true
        assertTrue(outline.panel.filterActive())
        settings.hideReviewed = false
        settings.onlyReviewLater = true
        assertTrue(outline.panel.filterActive())
        settings.onlyReviewLater = false
        assertSame(AllIcons.General.Filter, icon())
    }

    fun `test outline 32 R5 R6 the view switcher names the view`() {
        // outline/32-outline-filter-and-view-switcher R5, R6
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val switcher = outline.panel.viewAction
        assertEquals(OutlinePanel.VIEW_SWITCHER, switcher.templatePresentation.text)
        fun text(): String {
            val event = TestActionEvent.createTestEvent(switcher)
            switcher.update(event)
            return event.presentation.text
        }
        assertEquals(OutlinePanel.TREE_VIEW, text())

        val choices = switcher.choiceGroup().getChildren(null).map { it as ToggleAction }
        assertEquals(listOf(OutlinePanel.TREE_VIEW, OutlinePanel.REFACTORINGS_VIEW), choices.map { it.templatePresentation.text })
        assertTrue("the shown view is checked", choices[0].isSelected(TestActionEvent.createTestEvent(choices[0])))
        choices[1].setSelected(TestActionEvent.createTestEvent(choices[1]), true)

        assertEquals(OutlineView.REFACTORINGS, settings.outlineView)
        assertEquals("Refactorings", rows(outline).first())
        assertEquals(OutlinePanel.REFACTORINGS_VIEW, text())
        assertTrue(choices[1].isSelected(TestActionEvent.createTestEvent(choices[1])))
        choices[0].setSelected(TestActionEvent.createTestEvent(choices[0]), true)
        assertEquals("class Greeter", rows(outline).first())
    }

    fun `test relationships 06 R1 the relationship-kind filter is hidden in the container tree`() {
        // relationships/06-refactorings-view R1
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val event = TestActionEvent.createTestEvent(outline.panel.kindsAction)

        settings.outlineView = OutlineView.CONTAINER_TREE
        outline.panel.kindsAction.update(event)
        assertFalse("the relationship-kind filter has no effect in the container tree", event.presentation.isVisible)

        settings.outlineView = OutlineView.REFACTORINGS
        outline.panel.kindsAction.update(event)
        assertTrue("the relationship-kind filter is shown in the refactorings view", event.presentation.isVisible)
    }

    fun `test relationships 06 R1 R2 R16 R18 the toolbar switches views and keeps the summary and native diff`() {
        // relationships/06-refactorings-view R1, R2, R16, R17, R18
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        val summary = outline.panel.summary.fullText
        assertEquals("the container tree is the default", OutlineView.CONTAINER_TREE, settings.outlineView)
        val containerRows = rows(outline)

        outline.setOutlineView(OutlineView.REFACTORINGS)

        assertEquals(OutlineView.REFACTORINGS, settings.outlineView)
        assertEquals(
            listOf(
                "Refactorings",
                "  No refactorings found",
                "Other changes",
                "  class Greeter",
                "    method hello()  changed",
                "    method bye()  added",
            ),
            rows(outline),
        )
        assertEquals("the summary line is the same in both views", summary, outline.panel.summary.fullText)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor1.component))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor2.component))

        outline.setOutlineView(OutlineView.CONTAINER_TREE)

        assertEquals(OutlineView.CONTAINER_TREE, settings.outlineView)
        assertEquals(containerRows, rows(outline))

        outline.setOutlineView(OutlineView.REFACTORINGS)
        outline.setOutlineVisible(false)
        assertFalse("the native diff stays when the outline is off", UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor1.component))
        assertTrue(UIUtil.isAncestor(shown.viewer.component, shown.viewer.editor2.component))
        outline.setOutlineVisible(true)
        awaitResult(outline) { state -> state.items.firstOrNull()?.title == "Refactorings" }
        assertEquals("the view choice survives hiding and showing the outline", "Refactorings", rows(outline).first())

        select(outline, "method bye()  added")
        assertEquals("Not present on the old side", outline.panel.absence)
    }

    fun `test relationships 06 R2 a settings page change rebuilds an open outline without comparing again`() {
        // relationships/06-refactorings-view R2
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val before = outline.state as OutlineState.Shown

        settings.outlineView = OutlineView.REFACTORINGS
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

        assertEquals("Refactorings", rows(outline).first())
        assertSame("the setting change reuses the kept result", before.result, (outline.state as OutlineState.Shown).result)

        settings.outlineView = OutlineView.CONTAINER_TREE
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

        assertEquals("class Greeter", rows(outline).first())
    }

    fun `test relationships 06 R17 the summary and hidden count are identical in both views`() {
        // relationships/06-refactorings-view R17
        val old = method("total")
        val new = method("sum")
        val engine = ResultEngine().apply {
            status = Status.ANALYZED
            changes = listOf(
                ChangeNode(new, TextRange(0, 5), TextRange(0, 3), Presence.MATCHED, content = Content.CHANGED, renamedFrom = old),
                ChangeNode(method("other"), TextRange(6, 11), TextRange(6, 11), Presence.MATCHED, content = Content.CHANGED),
            )
            relationships = listOf(
                Relationship(
                    java.util.EnumSet.of(RelationshipKind.RENAME),
                    listOf(RelationshipEndpoint(old, TextRange(0, 5))),
                    listOf(RelationshipEndpoint(new, TextRange(0, 3))),
                    Confidence.HIGH,
                    listOf(Evidence.Name("total", "sum")),
                ),
            )
        }
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()

        assertEquals("2 changed · 1 rename candidate", outline.panel.summary.fullText)
        val containerHidden = (outline.state as OutlineState.Shown).hiddenCount

        outline.setOutlineView(OutlineView.REFACTORINGS)

        assertEquals("the refactorings view uses the same summary line", "2 changed · 1 rename candidate", outline.panel.summary.fullText)
        assertEquals("the refactorings view counts the same hidden changes", containerHidden, (outline.state as OutlineState.Shown).hiddenCount)
        assertTrue(
            "the changed endpoint keeps its label: ${rows(outline)}",
            rows(outline).any { it.contains("method total → sum()  rename candidate, changed") },
        )

        outline.setHidden(ChangeType.CHANGED, true)
        assertEquals("2 changed · 1 rename candidate · 1 hidden", outline.panel.summary.fullText)
        val refactoringsHidden = (outline.state as OutlineState.Shown).hiddenCount

        outline.setOutlineView(OutlineView.CONTAINER_TREE)

        assertEquals("the container tree keeps the same summary after filtering", "2 changed · 1 rename candidate · 1 hidden", outline.panel.summary.fullText)
        assertEquals("both views count the same hidden change", refactoringsHidden, (outline.state as OutlineState.Shown).hiddenCount)
    }

    fun `test relationships 06 R10 R11 R12 selecting the rename frames every endpoint and usage with its own colour`() {
        // relationships/06-refactorings-view R10, R11, R12
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        outline.setOutlineView(OutlineView.REFACTORINGS)

        assertTrue(rows(outline).toString(), rows(outline).any { it.trimStart().startsWith("rename total → sum, 1 usage  high") })
        select(outline, "rename total → sum, 1 usage  high")

        val oldStart = USAGE_OLD.indexOf("int total()")
        val newStart = USAGE_NEW.indexOf("int sum()")
        val oldUsage = USAGE_OLD.indexOf("total() * 2")
        val newUsage = USAGE_NEW.indexOf("sum() * 2")
        assertTrue(
            "the old declaration is framed: ${outline.navigator.shown.map { it.startOffset }}",
            outline.navigator.shown.any { it.document === shown.viewer.editor1.document && it.startOffset == oldStart },
        )
        assertTrue(
            "the new declaration is framed: ${outline.navigator.shown.map { it.startOffset }}",
            outline.navigator.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == newStart },
        )
        assertTrue("the old usage is framed", outline.navigator.shown.any { it.document === shown.viewer.editor1.document && it.startOffset == oldUsage })
        assertTrue("the new usage is framed", outline.navigator.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == newUsage })

        val highs = outline.usageHighlights.shown
        assertEquals("one usage is highlighted on each side", 2, highs.size)
        assertEquals(
            "the usage has the first palette colour",
            setOf(MarkerColors.usage(0)),
            highs.map { it.textAttributesKey }.toSet(),
        )
        assertTrue("the palette stays above the navigator's usage detail", highs.all { it.layer >= HighlighterLayer.SELECTION })
        assertTrue("both editors have the usage colour", highs.any { it.document === shown.viewer.editor1.document } && highs.any { it.document === shown.viewer.editor2.document })

        outline.setOutlineView(OutlineView.CONTAINER_TREE)
        assertTrue("the container tree does not add usage colours", outline.usageHighlights.shown.isEmpty())
        assertEquals("the container tree is back", "method total → sum()  renamed, 1 usage", rows(outline).single { it.contains("renamed, 1 usage") }.trimStart())
    }

    fun `test relationships 06 R13 R14 the change filter and the kind filter work in the refactorings view`() {
        // relationships/06-refactorings-view R13, R14
        val local = myFixture.addFileToProject("local/Order.java", USAGE_NEW).virtualFile
        val shown = open(SimpleDiffRequest("usage", DiffContents.vcsRevision(project, USAGE_OLD, "/repo/Order.java"), DiffContents.localFile(project, local), "HEAD", "Current"))
        val outline = shown.outline
        awaitResult(outline) { state -> labels(state.items).any { it.contains("usages renamed") } }
        outline.setOutlineView(OutlineView.REFACTORINGS)

        outline.setHidden(ChangeType.CHANGED, true)

        assertTrue("a relationship has no change type: ${rows(outline)}", rows(outline).any { it.trimStart() == "rename total → sum, 1 usage  high" })
        assertTrue("a grouped usage is never hidden: ${rows(outline)}", rows(outline).any { it.trimStart() == "twice()  line 3" })

        outline.setHidden(ChangeType.CHANGED, false)
        outline.setHiddenRelationshipKind(RelationshipKind.RENAME, true)

        assertFalse("the hidden rename row is gone", rows(outline).any { it.trimStart().startsWith("rename total") })
        assertTrue("the hidden relationship leaves its declaration in Other changes", rows(outline).any { it.contains("method total → sum()  renamed, 1 usage") })
        assertTrue("the grouped usage stays", rows(outline).any { it.contains("method twice()  usages renamed") })

        outline.setHiddenRelationshipKind(RelationshipKind.RENAME, false)
        assertTrue(rows(outline).any { it.trimStart() == "rename total → sum, 1 usage  high" })
    }

    fun `test relationships 06 R15 a hidden relationship never hides a changed declaration`() {
        // relationships/06-refactorings-view R15
        val old = method("total")
        val new = method("sum")
        val engine = ResultEngine().apply {
            status = Status.ANALYZED
            changes = listOf(
                ChangeNode(
                    new, TextRange(0, 5), TextRange(0, 3), Presence.MATCHED,
                    content = Content.CHANGED, renamedFrom = old,
                ),
            )
            relationships = listOf(
                Relationship(
                    java.util.EnumSet.of(RelationshipKind.RENAME),
                    listOf(RelationshipEndpoint(old, TextRange(0, 5))),
                    listOf(RelationshipEndpoint(new, TextRange(0, 3))),
                    Confidence.HIGH,
                    listOf(Evidence.Name("total", "sum")),
                ),
            )
        }
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        outline.setOutlineView(OutlineView.REFACTORINGS)

        outline.setHiddenRelationshipKind(RelationshipKind.RENAME, true)

        assertTrue("the changed declaration is still shown", rows(outline).any { it.contains("method total → sum()") })
    }

    fun `test outline 10 R1 R10 the overflow menu has the settings button after refresh`() {
        // outline/10-outline-settings-button R1, R10
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val actions = outline.panel.overflowAction.childActionsOrStubs.map { it.templatePresentation.text }
        val settings = actions.indexOfFirst { it == "SMART Diff Settings" }
        val refresh = actions.indexOfFirst { it == "Refresh" }
        assertTrue("settings action missing: $actions", settings >= 0)
        assertEquals("settings should follow refresh: $actions", refresh + 1, settings)
        val action = outline.panel.overflowAction.childActionsOrStubs[settings] as OpenSmartDiffSettingsAction
        assertEquals(AllIcons.General.GearPlain, action.templatePresentation.icon)
        assertEquals("Open Settings | Tools | SMART Diff", action.templatePresentation.description)
    }

    fun `test outline 41 R18 Change Colors opens the color page`() {
        // outline/41-colors-by-kind-of-change R18
        val calls = mutableListOf<Any>()
        val savedOpener = KindColors.opener
        KindColors.opener = { calls += it }
        try {
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            val overflow = outline.panel.overflowAction.childActionsOrStubs.toList()
            val colors = overflow[overflow.indexOfFirst { it is OpenSmartDiffSettingsAction } + 1]
            assertTrue("right after Settings in the overflow menu", colors is OpenColorSettingsAction)
            assertEquals(AllIcons.Actions.Colors, colors.templatePresentation.icon)
            val event = TestActionEvent.createTestEvent(colors, SimpleDataContext.getProjectContext(project))
            colors.update(event)
            assertTrue(event.presentation.isEnabledAndVisible)
            colors.actionPerformed(event)
            assertEquals(1, calls.size)
        } finally {
            KindColors.opener = savedOpener
        }
    }

    fun `test outline 10 R2 the button opens the SMART Diff settings`() {
        // outline/10-outline-settings-button R2
        val calls = mutableListOf<Project?>()
        OpenSmartDiffSettingsAction.settingsOpener = { calls += it }
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val action = outline.panel.overflowAction.childActionsOrStubs.first { it is OpenSmartDiffSettingsAction }
        action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))
        assertEquals(1, calls.size)
        assertEquals(project, calls.single())
    }

    fun `test outline 10 R4 the button is enabled in every state`() {
        // engines/04 R1: keep the NoEngine state under test.
        settings.compareLinesWithoutEngine = false
        // outline/10-outline-settings-button R4
        val action = OpenSmartDiffSettingsAction()
        fun assertEnabled(contextOutline: OutlineController) {
            val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
            action.update(event)
            assertTrue("visible in ${contextOutline.state}", event.presentation.isVisible)
            assertTrue("enabled in ${contextOutline.state}", event.presentation.isEnabled)
        }

        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        assertEnabled(shown)

        run {
            val disposable = Disposer.newDisposable(testRootDisposable)
            try {
                ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(SlowEngine())), disposable)
                val loading = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).outline
                assertEquals(OutlineState.Loading, loading.state)
                assertEnabled(loading)
            } finally {
                Disposer.dispose(disposable)
            }
        }

        run {
            val disposable = Disposer.newDisposable(testRootDisposable)
            val failed = ResultEngine().apply { status = Status.FAILED; reason = "failed" }
            try {
                ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(failed)), disposable)
                val failedOutline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
                assertEquals(Status.FAILED, (failedOutline.state as OutlineState.Shown).result.status)
                assertEnabled(failedOutline)
            } finally {
                Disposer.dispose(disposable)
            }
        }

        run {
            val disposable = Disposer.newDisposable(testRootDisposable)
            val tooLarge = ResultEngine().apply { status = Status.TOO_LARGE; reason = "too large" }
            try {
                ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(tooLarge)), disposable)
                val largeOutline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
                assertEquals(Status.TOO_LARGE, (largeOutline.state as OutlineState.Shown).result.status)
                assertEnabled(largeOutline)
            } finally {
                Disposer.dispose(disposable)
            }
        }

        run {
            val disposable = Disposer.newDisposable(testRootDisposable)
            try {
                ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(JavaOnlyEngine())), disposable)
                val noEngineOutline = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).outline
                PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
                assertTrue(noEngineOutline.state is OutlineState.NoEngine)
                assertEnabled(noEngineOutline)
            } finally {
                Disposer.dispose(disposable)
            }
        }
    }

    fun `test outline 10 R5 applied display settings rebuild the open outline`() {
        // outline/10-outline-settings-button R5
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val before = outline.state as OutlineState.Shown
        assertTrue(rows(outline).any { it.contains("added") })

        settings.hiddenChangeTypes = setOf(ChangeType.ADDED)
        publishSettingsChanged()
        assertSame(before.result, (outline.state as OutlineState.Shown).result)
        assertFalse(rows(outline).any { it.contains("added") })
        assertTrue(outline.panel.summary.fullText.contains("hidden"))

        settings.formattingOnlyInline = true
        publishSettingsChanged()
        assertSame(before.result, (outline.state as OutlineState.Shown).result)

        settings.outlineView = OutlineView.REFACTORINGS
        publishSettingsChanged()
        assertSame(before.result, (outline.state as OutlineState.Shown).result)
    }

    fun `test outline 10 R6 analysis settings compare again`() {
        // outline/10-outline-settings-button R6
        val engineA = CountingEngine(id = EngineId("smartdiff.test.counting.a"), name = "A")
        val engineB = CountingEngine(id = EngineId("smartdiff.test.counting.b"), name = "B")
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(engineA), factory(engineB)), testRootDisposable)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        var total = engineA.calls + engineB.calls

        settings.limits = settings.limits.copy(timeoutMillis = settings.limits.timeoutMillis + 1)
        publishSettingsChanged()
        PlatformTestUtil.waitWithEventsDispatching("limits compare", { engineA.calls + engineB.calls > total }, 10)
        awaitResult(outline) { true }
        total = engineA.calls + engineB.calls

        EngineDefaults.getInstance().set("JAVA", engineB.id)
        publishSettingsChanged()
        PlatformTestUtil.waitWithEventsDispatching("engine compare", { engineA.calls + engineB.calls > total && engineB.calls > 0 }, 10)
        awaitResult(outline) { it.result.engineId == engineB.id }
        total = engineA.calls + engineB.calls

        publishSettingsChanged()
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(total, engineA.calls + engineB.calls)

        settings.showChangesSummary = !settings.showChangesSummary
        publishSettingsChanged()
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(total, engineA.calls + engineB.calls)
    }

    fun `test outline 10 R6 a hidden outline does not compare twice after it is shown`() {
        // outline/10-outline-settings-button R6
        val engine = CountingEngine()
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        var calls = engine.calls

        outline.setOutlineVisible(false)
        settings.limits = settings.limits.copy(timeoutMillis = settings.limits.timeoutMillis + 1)
        publishSettingsChanged()
        assertEquals(calls, engine.calls)

        outline.setOutlineVisible(true)
        PlatformTestUtil.waitWithEventsDispatching("shown compare", { engine.calls > calls }, 10)
        awaitResult(outline) { true }
        calls = engine.calls

        publishSettingsChanged()
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(calls, engine.calls)
    }

    fun `test outline 10 R7 a rebuild keeps the selected row`() {
        // outline/10-outline-settings-button R7
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        select(outline, "method hello()  changed")
        val selected = outline.panel.selectedItem()
        assertNotNull(selected)

        settings.hiddenChangeTypes = setOf(ChangeType.ADDED)
        publishSettingsChanged()

        assertNotNull(outline.panel.selectedItem())
        assertEquals(selected!!.label, outline.panel.selectedItem()!!.label)
        assertTrue(rows(outline).contains("  method hello()  changed"))
    }

    fun `test outline 10 R8 turning off automatic opening keeps an open outline`() {
        // outline/10-outline-settings-button R8
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))

        settings.showOutline = false
        publishSettingsChanged()

        assertTrue(outline.isOutlineVisible)
        assertEquals(OutlineState.Hidden.javaClass != outline.state.javaClass, true)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))
    }

    fun `test outline 11 R2 R12 toggling the filter menu redraws without comparing and keeps the selection`() {
        // outline/11-comment-only-changes R2, R12
        val documented = ChangeNode(
            Subject.Declaration(DeclarationKind.METHOD, "documented", ""),
            TextRange(0, 5), TextRange(0, 5), Presence.MATCHED,
            content = Content.CHANGED, commentOnly = true,
        )
        val engine = CountingEngine(resultFactory = { _, _ ->
            ComparisonResult(EngineId("smartdiff.test.counting"), "1", Status.ANALYZED, changes = listOf(documented))
        })
        maskEngines(engine)
        // A version control change, so the summary is not a snippet comparison's (outline/63 R5).
        val outline = open(changeHistory(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val calls = engine.calls
        assertEquals("method documented()  changed", rows(outline).single())

        val filter = findAction(outline.panel, OutlinePanel.FILTER) as DefaultActionGroup
        val commentOnly = filter.getChildren(null).single { it.templatePresentation.text == ChangeType.COMMENT_ONLY.text }
        val offEvent = TestActionEvent.createTestEvent(commentOnly)
        commentOnly.update(offEvent)
        assertFalse("the filter has no comment-only entry while the option is off", offEvent.presentation.isVisible)

        select(outline, "method documented()  changed")
        settings.markCommentOnly = true
        publishSettingsChanged()

        assertEquals("method documented()  comment-only", rows(outline).single())
        assertEquals("1 comment-only", outline.panel.summary.fullText)
        assertEquals("marking does not compare again", calls, engine.calls)
        assertEquals("the selection is kept", "method documented()  comment-only", outline.panel.selectedItem()?.label)
        val onEvent = TestActionEvent.createTestEvent(commentOnly)
        commentOnly.update(onEvent)
        assertTrue("the filter gains the entry while the option is on", onEvent.presentation.isVisible)

        settings.markCommentOnly = false
        publishSettingsChanged()
        assertEquals("method documented()  changed", rows(outline).single())
        assertEquals(calls, engine.calls)
    }

    fun `test a one-sided diff of an added file shows the outline and frames the shown side`() {
        // changes-tree/06 R6
        val added = """
            class Added {
                void hello() {
                }
            }
        """.trimIndent()
        val file = myFixture.addFileToProject("oneside/Added.java", added).virtualFile
        val request = SimpleDiffRequest(
            "Added.java",
            DiffContentFactory.getInstance().createEmpty(),
            DiffContentFactory.getInstance().create(project, file),
            "old",
            "new",
        )
        val viewer = openAny(request)
        assertTrue(viewer is SimpleOnesideDiffViewer)
        val outline = OutlineController.of(viewer)!!
        awaitResult(outline) { true }
        assertTrue(outline.panel.summary.fullText.contains("added"))
        val methodRow = rows(outline).firstOrNull { it.contains("method hello()") } ?: error("no method row: ${rows(outline)}")
        select(outline, methodRow.trim())
        assertTrue("the shown side is framed", outline.navigator.shown.isNotEmpty())
    }

    fun `test a one-sided diff of a deleted file frames the old side`() {
        // changes-tree/06 R6
        val deleted = """
            class Deleted {
                void hello() {
                }
            }
        """.trimIndent()
        val file = myFixture.addFileToProject("oneside/Deleted.java", deleted).virtualFile
        val request = SimpleDiffRequest(
            "Deleted.java",
            DiffContentFactory.getInstance().create(project, file),
            DiffContentFactory.getInstance().createEmpty(),
            "old",
            "new",
        )
        val viewer = openAny(request)
        assertTrue(viewer is SimpleOnesideDiffViewer)
        val outline = OutlineController.of(viewer)!!
        awaitResult(outline) { true }
        assertTrue(outline.panel.summary.fullText.contains("removed"))
        val methodRow = rows(outline).firstOrNull { it.contains("method hello()") } ?: error("no method row: ${rows(outline)}")
        select(outline, methodRow.trim())
        assertTrue("the shown side is framed", outline.navigator.shown.isNotEmpty())
    }

    fun `test outline 12 R2 the context menu and Space mark and unmark without a new comparison and keep the selection`() {
        // outline/12-reviewed-marks R2, R14
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        val group = outline.panel.reviewedActionGroup
        val mark = group.getChildren(null).single { it.templatePresentation.text == "Mark as Reviewed" }
        val unmark = group.getChildren(null).single { it.templatePresentation.text == "Unmark Reviewed" }
        val clear = group.getChildren(null).single { it.templatePresentation.text == OutlinePanel.CLEAR_REVIEWED }
        fun enabled(action: AnAction): Boolean {
            val event = TestActionEvent.createTestEvent(action)
            action.update(event)
            return event.presentation.isEnabled
        }

        select(outline, "method hello()  changed")
        assertTrue(enabled(mark))
        assertFalse("nothing is reviewed yet", enabled(unmark))
        assertFalse("there are no marks to clear", enabled(clear))

        mark.actionPerformed(TestActionEvent.createTestEvent(mark))

        assertEquals("method hello()  changed, reviewed", outline.panel.selectedItem()?.label)
        assertSame("marking never compares again", before, (outline.state as OutlineState.Shown).result)
        assertFalse(enabled(mark))
        assertTrue(enabled(unmark))
        assertTrue(enabled(clear))

        unmark.actionPerformed(TestActionEvent.createTestEvent(unmark))

        assertEquals("method hello()  changed", outline.panel.selectedItem()?.label)
        assertSame("unmarking never compares again", before, (outline.state as OutlineState.Shown).result)

        select(outline, "method bye()  added")
        // outline/54 R1: Shift+Space toggles while Space goes to the next change.
        fun space() = KeyEvent(outline.panel.tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), java.awt.event.InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SPACE, ' ')
        outline.panel.tree.keyListeners.forEach { it.keyPressed(space()) }
        assertEquals("Shift+Space marks the selected row", "method bye()  added, reviewed", outline.panel.selectedItem()?.label)
        outline.panel.tree.keyListeners.forEach { it.keyPressed(space()) }
        assertEquals("Shift+Space unmarks a fully reviewed row", "method bye()  added", outline.panel.selectedItem()?.label)
        assertSame(before, (outline.state as OutlineState.Shown).result)
    }

    fun `test outline 12 R11 Clear Reviewed Marks removes every mark of the file`() {
        // outline/12-reviewed-marks R11
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        val mark = outline.panel.markReviewedAction
        select(outline, "method hello()  changed")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))
        select(outline, "method bye()  added")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))
        assertEquals("1 changed · 1 added · 2/2 reviewed", outline.panel.summary.fullText)

        val clear = outline.panel.clearReviewedAction
        val event = TestActionEvent.createTestEvent(clear)
        clear.update(event)
        assertTrue(event.presentation.isEnabled)
        // outline/54 R15: it asks first, and "Cancel" keeps the marks.
        val questions = mutableListOf<String>()
        TestDialogManager.setTestDialog({ message -> questions += message; Messages.NO }, testRootDisposable)
        clear.actionPerformed(event)
        assertEquals("1 changed · 1 added · 2/2 reviewed", outline.panel.summary.fullText)
        assertEquals(listOf("Remove every reviewed mark and review-later flag of Greeter.java?"), questions)
        TestDialogManager.setTestDialog(TestDialog.YES, testRootDisposable)
        clear.actionPerformed(event)

        assertFalse("no reviewed count stays", outline.panel.summary.fullText.contains("reviewed"))
        assertEquals("1 changed · 1 added", outline.panel.summary.fullText)
        assertSame(before, (outline.state as OutlineState.Shown).result)
        val after = TestActionEvent.createTestEvent(clear)
        clear.update(after)
        assertFalse("Clear is disabled once the file has no marks", after.presentation.isEnabled)
    }

    fun `test outline 54 R16 Undo in the notification puts the cleared marks back`() {
        // outline/54-one-key-per-action R16: this diff's file is outside the project, so its marks are the outline's own.
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val notifications = mutableListOf<com.intellij.notification.Notification>()
        project.messageBus.connect(testRootDisposable).subscribe(
            com.intellij.notification.Notifications.TOPIC,
            object : com.intellij.notification.Notifications {
                override fun notify(notification: com.intellij.notification.Notification) {
                    notifications += notification
                }
            },
        )
        TestDialogManager.setTestDialog(TestDialog.YES, testRootDisposable)
        select(outline, "method hello()  changed")
        perform(OutlinePanel.REVIEW_LATER_ACTION, outline)
        select(outline, "method bye()  added")
        perform(outline.panel.markReviewedAction)

        perform(outline.panel.clearReviewedAction)
        assertFalse(rows(outline).toString(), rows(outline).any { "review" in it })
        val notification = notifications.single { it.groupId == ClearMarks.GROUP }
        assertEquals("Reviewed marks of Greeter.java cleared", notification.content)
        // A mark set after the clear stays when the old ones come back.
        select(outline, "method hello()  changed")
        perform(outline.panel.markReviewedAction)
        val undo = notification.actions.single()
        assertEquals(ClearMarks.UNDO, undo.templatePresentation.text)
        com.intellij.notification.Notification.fire(notification, undo, null)
        val after = rows(outline)
        assertTrue("the cleared mark is back: $after", after.contains("  method bye()  added, reviewed"))
        assertTrue("the newer mark stays: $after", after.contains("  method hello()  changed, reviewed"))
    }

    fun `test outline 54 R8 one shortcut flags a change and takes the flag off`() {
        // outline/54-one-key-per-action R8
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val action = ActionManager.getInstance().getAction(OutlinePanel.REVIEW_LATER_ACTION)
        val manager = KeymapManager.getInstance() as com.intellij.openapi.keymap.ex.KeymapManagerEx
        val strokes = listOf("control alt shift SEMICOLON", "meta alt shift SEMICOLON").map(KeyStroke::getKeyStroke)
        for (keymap in listOfNotNull(manager.getKeymap("\$default"), manager.activeKeymap)) {
            assertTrue(keymap.name, keymap.getShortcuts(OutlinePanel.REVIEW_LATER_ACTION).filterIsInstance<KeyboardShortcut>().any { it.firstKeyStroke in strokes })
            for (stroke in strokes) {
                assertTrue("$stroke in ${keymap.name}: ${keymap.getActionIds(stroke).toList()}", keymap.getActionIds(stroke).all { it == OutlinePanel.REVIEW_LATER_ACTION })
            }
        }
        fun event() = TestActionEvent.createTestEvent(action, viewerContext(outline)).also(action::update)
        select(outline, "method hello()  changed")
        assertEquals("Review Later", event().presentation.text)
        action.actionPerformed(event())
        assertEquals("method hello()  changed, review later", outline.panel.selectedItem()?.label)
        assertTrue(event().presentation.isEnabledAndVisible)
        assertEquals("Remove Review Later", event().presentation.text)
        action.actionPerformed(event())
        assertEquals("method hello()  changed", outline.panel.selectedItem()?.label)
    }

    fun `test outline 12 R14 a second outline of the same file updates`() {
        // outline/12-reviewed-marks R14
        val file = projectFile("local/Greeter.java", JAVA_NEW)
        fun request() = SimpleDiffRequest(
            "Greeter.java",
            DiffContents.vcsRevision(project, JAVA_OLD, "/repo/Greeter.java"),
            DiffContents.localFile(project, file),
            "HEAD", "Current",
        )
        val first = open(request()).awaitResult()
        val second = open(request()).awaitResult()
        assertNotNull("the local file has a project key", first.fileKey)
        assertEquals(first.fileKey, second.fileKey)
        val before = (second.state as OutlineState.Shown).result

        select(first, "method hello()  changed")
        first.panel.markReviewedAction.actionPerformed(TestActionEvent.createTestEvent(first.panel.markReviewedAction))

        assertTrue("the second outline shows the mark: ${rows(second)}", rows(second).any { it == "  method hello()  changed, reviewed" })
        assertSame("the second outline does not compare again", before, (second.state as OutlineState.Shown).result)
    }

    fun `test outline 26 R21 R22 R28 Review Later from the context menu, the status line and Clear Reviewed Marks`() {
        // outline/26-review-buttons R21, R22, R28
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val panel = outline.panel
        val before = (outline.state as OutlineState.Shown).result
        val context = viewerContext(outline)
        select(outline, "method hello()  changed")
        assertTrue("Review Later is offered on an unflagged row", isOffered(OutlinePanel.REVIEW_LATER_ACTION, context))
        assertFalse("Remove Review Later is not", isOffered(OutlinePanel.REMOVE_REVIEW_LATER_ACTION, context))

        perform(OutlinePanel.REVIEW_LATER_ACTION, outline)
        assertTrue(rows(outline).toString(), rows(outline).contains("  method hello()  changed, review later"))
        assertFalse("every change of the row is flagged", isOffered(OutlinePanel.REVIEW_LATER_ACTION, context))
        assertTrue(isOffered(OutlinePanel.REMOVE_REVIEW_LATER_ACTION, context))
        panel.stopStatusMessage()
        panel.updateStatusLine()
        assertTrue("with nothing reviewed it starts the line: ${panel.statusLine.text}", panel.statusLine.text.startsWith("<html>1 to review later"))

        select(outline, "method bye()  added")
        perform(panel.markReviewedAction)
        panel.stopStatusMessage()
        panel.updateStatusLine()
        assertTrue("it follows the reviewed count: ${panel.statusLine.text}", panel.statusLine.text.startsWith("<html>1/2 reviewed · 1 to review later"))
        assertTrue(panel.summary.fullText, panel.summary.fullText.contains("1/2 reviewed · 1 to review later"))
        assertFalse("outline/52 R11: the header leaves them to the status line", panel.summary.text.contains("review"))

        select(outline, "method hello()  changed, review later")
        perform(OutlinePanel.REMOVE_REVIEW_LATER_ACTION, outline)
        assertTrue(rows(outline).toString(), rows(outline).contains("  method hello()  changed"))
        perform(OutlinePanel.REVIEW_LATER_ACTION, outline)

        TestDialogManager.setTestDialog(TestDialog.YES, testRootDisposable)
        val clear = panel.clearReviewedAction
        clear.actionPerformed(TestActionEvent.createTestEvent(clear))
        assertFalse("Clear Reviewed Marks removes the flags too: ${rows(outline)}", rows(outline).any { "review later" in it })
        assertEquals("1 changed · 1 added", panel.summary.fullText)
        assertSame("flagging never compares again", before, (outline.state as OutlineState.Shown).result)
    }

    fun `test outline 26 R23 a second outline of the same file shows the flag`() {
        // outline/26-review-buttons R23
        val file = projectFile("local/Greeter.java", JAVA_NEW)
        fun request() = SimpleDiffRequest(
            "Greeter.java",
            DiffContents.vcsRevision(project, JAVA_OLD, "/repo/Greeter.java"),
            DiffContents.localFile(project, file),
            "HEAD", "Current",
        )
        val first = open(request()).awaitResult()
        val second = open(request()).awaitResult()
        val before = (second.state as OutlineState.Shown).result

        select(first, "method hello()  changed")
        first.flagSelected(true)

        assertTrue("the second outline shows the flag: ${rows(second)}", rows(second).any { it == "  method hello()  changed, review later" })
        assertSame("the second outline does not compare again", before, (second.state as OutlineState.Shown).result)
    }

    fun `test outline 12 R8 another outline with different text does not drop the mark on rebuild`() {
        // outline/12-reviewed-marks R8
        val localText = "class Two {\n    int shared() { return 2; }\n}\n"
        val firstOld = "class Two {\n    int shared() { return 1; }\n}\n"
        val secondOld = "class Two {\n    int shared() { return 0; }\n}\n"
        val file = projectFile("local/Two.java", localText)
        val first = open(
            SimpleDiffRequest(
                "Two.java", DiffContents.vcsRevision(project, firstOld, "/repo/Two.java"),
                DiffContents.localFile(project, file), "HEAD", "Current",
            ),
        ).awaitResult()
        val second = open(
            SimpleDiffRequest(
                "Two.java", DiffContents.vcsRevision(project, secondOld, "/repo/Two.java"),
                DiffContents.localFile(project, file), "abc123", "Current",
            ),
        ).awaitResult()
        assertNotNull("the local file has a project key", first.fileKey)
        assertEquals(first.fileKey, second.fileKey)

        val firstItem = selectItem(first) { it.label == "method shared()  changed" }
        val secondItem = selectItem(second) { it.label == "method shared()  changed" }
        check(firstItem.node != null && secondItem.node != null) { "both outlines show the declaration" }
        val firstFingerprint = first.reviewed.fingerprints[firstItem.node]
        val secondFingerprint = second.reviewed.fingerprints[secondItem.node]
        assertTrue("the outlines show the declaration with different text", firstFingerprint != null && firstFingerprint != secondFingerprint)

        var events = 0
        project.messageBus.connect(testRootDisposable).subscribe(
            ReviewedMarks.CHANGED, ReviewedMarks.Listener { events++ },
        )
        select(first, "method shared()  changed")
        first.panel.markReviewedAction.actionPerformed(TestActionEvent.createTestEvent(first.panel.markReviewedAction))

        assertTrue("the first outline shows the mark: ${rows(first)}", rows(first).any { it == "  method shared()  changed, reviewed" })
        assertFalse("the second outline shows other text, so no mark: ${rows(second)}", rows(second).any { it.contains("reviewed") })
        assertEquals("the mark is still stored", 1, ReviewedMarks.getInstance(project).marksFor(first.fileKey!!).size)
        assertEquals("marking publishes once and the rebuilds publish nothing", 1, events)
    }

    fun `test outline 12 R8 a fresh comparison with changed text still drops the mark`() {
        // outline/12-reviewed-marks R8
        val localText = "class Two {\n    int shared() { return 2; }\n}\n"
        val firstOld = "class Two {\n    int shared() { return 1; }\n}\n"
        val secondOld = "class Two {\n    int shared() { return 0; }\n}\n"
        val file = projectFile("local/Two.java", localText)
        val key = ReviewedMarks.keyOf(file.path, project.basePath)!!
        val first = open(
            SimpleDiffRequest(
                "Two.java", DiffContents.vcsRevision(project, firstOld, "/repo/Two.java"),
                DiffContents.localFile(project, file), "HEAD", "Current",
            ),
        ).awaitResult()
        val second = open(
            SimpleDiffRequest(
                "Two.java", DiffContents.vcsRevision(project, secondOld, "/repo/Two.java"),
                DiffContents.localFile(project, file), "abc123", "Current",
            ),
        ).awaitResult()
        select(first, "method shared()  changed")
        first.panel.markReviewedAction.actionPerformed(TestActionEvent.createTestEvent(first.panel.markReviewedAction))
        assertTrue("the mark is stored", ReviewedMarks.getInstance(project).marksFor(key).isNotEmpty())
        assertFalse("a rebuild alone keeps the mark", rows(second).any { it.contains("reviewed") })

        second.refresh()

        PlatformTestUtil.waitWithEventsDispatching(
            "a fresh comparison drops the mark", { ReviewedMarks.getInstance(project).marksFor(key).none { it.isReviewed } }, 10,
        )
        // outline/39 R1: the dropped mark leaves the change changed since review.
        assertEquals(listOf(ReviewedMark.CHANGED), ReviewedMarks.getInstance(project).marksFor(key).map { it.state })
        awaitResult(first) { !it.summary.contains("reviewed") }
        assertFalse("the first outline loses the mark too: ${rows(first)}", rows(first).any { it.contains("reviewed") })
        assertFalse("the second outline has no mark: ${rows(second)}", rows(second).any { it.contains("reviewed") })
    }

    fun `test outline 12 R8 an edit to one declaration drops only its mark`() {
        // outline/12-reviewed-marks R8, R9
        val old = "class Edit {\n    int a() { return 1; }\n    int b() { return 2; }\n}\n"
        val new = "class Edit {\n    int a() { return 3; }\n    int b() { return 4; }\n}\n"
        val file = projectFile("local/Edit.java", new)
        val shown = open(SimpleDiffRequest("Edit.java", DiffContents.vcsRevision(project, old, "/repo/Edit.java"), DiffContents.localFile(project, file), "HEAD", "Current"))
        val outline = shown.awaitResult()
        val mark = outline.panel.markReviewedAction
        select(outline, "method a()  changed")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))
        select(outline, "method b()  changed")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))
        assertEquals("2 changed · 2/2 reviewed", outline.panel.summary.fullText)

        val document = shown.viewer.editor2.document
        WriteCommandAction.runWriteCommandAction(project) {
            val start = document.text.indexOf("int a() { return 3; }")
            document.replaceString(start, start + "int a() { return 3; }".length, "int a() { return 9; }")
        }

        awaitResult(outline) { it.summary == "2 changed · 1/2 reviewed · 1 changed since review" }
        assertFalse("the edited declaration lost its mark", rows(outline).any { it == "  method a()  changed, reviewed" })
        assertTrue("the other mark stays: ${rows(outline)}", rows(outline).any { it == "  method b()  changed, reviewed" })
    }

    fun `test outline 39 R1 R3 R4 R5 R7 an edited reviewed change is changed since review`() {
        // outline/39-changed-since-review R1, R2, R3, R4, R5, R7
        settings.reviewNavigation = true
        val old = "class Edit {\n    int a() { return 1; }\n    int b() { return 2; }\n}\n"
        val new = "class Edit {\n    int a() { return 3; }\n    int b() { return 4; }\n}\n"
        val file = projectFile("local/Since.java", new)
        val key = ReviewedMarks.keyOf(file.path, project.basePath)!!
        val shown = open(SimpleDiffRequest("Since.java", DiffContents.vcsRevision(project, old, "/repo/Since.java"), DiffContents.localFile(project, file), "HEAD", "Current"))
        val outline = shown.awaitResult()
        val mark = outline.panel.markReviewedAction
        select(outline, "method a()  changed")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))
        select(outline, "method b()  changed")
        mark.actionPerformed(TestActionEvent.createTestEvent(mark))

        val document = shown.viewer.editor2.document
        WriteCommandAction.runWriteCommandAction(project) {
            val start = document.text.indexOf("int a() { return 3; }")
            document.replaceString(start, start + "int a() { return 3; }".length, "int a() { return 9; }")
        }

        awaitResult(outline) { it.summary == "2 changed · 1/2 reviewed · 1 changed since review" }
        assertTrue("R3: ${rows(outline)}", rows(outline).contains("  method a()  changed, changed since review"))
        // outline/51 R7: the marker is drawn, and not read out.
        fitPanel(outline, 1000)
        val (_, drawn) = render(outline) { it.title.startsWith("method a()") }
        assertEquals("method a()  changed, ▲ changed since review", drawn.getCharSequence(false).toString())
        assertEquals("method a()  changed, changed since review", drawn.accessibleContext.accessibleName)
        assertTrue("R4: ${outline.panel.statusLine.text}", outline.panel.statusLine.text.startsWith("<html>1/2 reviewed · 1 changed since review · "))
        assertEquals(listOf(ReviewedMark.CHANGED, ReviewedMark.REVIEWED), ReviewedMarks.getInstance(project).marksFor(key).map { it.state }.sorted())

        // R5: only the changed-since-review change is shown, and the filter icon has its dot.
        outline.setShowOnly(ShowOnly.CHANGED_SINCE_REVIEW)
        assertEquals(listOf("class Edit", "  method a()  changed, changed since review"), rows(outline))
        assertTrue(outline.panel.filterActive())
        outline.setShowOnly(ShowOnly.ALL)

        // R7: Mark Reviewed and Next stops at it; marking it ends the state (R2).
        select(outline, "class Edit")
        perform("SmartDiff.MarkReviewedAndNext", outline)
        assertEquals("method a()  changed, changed since review", outline.panel.selectedItem()?.label)
        perform("SmartDiff.MarkReviewedAndNext", outline)
        awaitResult(outline) { it.summary == "2 changed · 2/2 reviewed" }
        assertEquals(listOf(ReviewedMark.REVIEWED, ReviewedMark.REVIEWED), ReviewedMarks.getInstance(project).marksFor(key).map { it.state })
    }

    fun `test outline 12 R9 marks survive closing and reopening the diff`() {
        // outline/12-reviewed-marks R9
        val file = projectFile("local/Persist.java", JAVA_NEW)
        fun request() = SimpleDiffRequest(
            "Persist.java",
            DiffContents.vcsRevision(project, JAVA_OLD, "/repo/Persist.java"),
            DiffContents.localFile(project, file),
            "HEAD", "Current",
        )
        val shown = open(request())
        val first = shown.awaitResult()
        select(first, "method hello()  changed")
        first.panel.markReviewedAction.actionPerformed(TestActionEvent.createTestEvent(first.panel.markReviewedAction))
        assertTrue(rows(first).any { it.contains("reviewed") })

        Disposer.dispose(shown.disposable)
        val second = open(request()).awaitResult()

        assertTrue("the mark survived closing the diff: ${rows(second)}", rows(second).any { it == "  method hello()  changed, reviewed" })
        assertEquals("1 changed · 1 added · 1/2 reviewed", second.panel.summary.fullText)
    }

    fun `test outline 13 R7 clicking a marker selects the row`() {
        // The moved-code icon itself: outline/19 replaces it while its setting is on.
        settings.groupRelationshipMarkers = false
        // outline/13 R7
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        assertEquals(2, outline.movedMarkers.shown.size)

        clickMovedMarker(outline)

        assertEquals("moved", outline.panel.selectedItem()?.title)
        assertTrue(
            "both ranges are framed: ${outline.navigator.shown.map { it.startOffset }}",
            outline.navigator.shown.any {
                it.document === shown.viewer.editor1.document && it.startOffset == MOVED_METHOD.indexOf("int moved()")
            } && outline.navigator.shown.any {
                it.document === shown.viewer.editor2.document && it.startOffset == MOVED_MARKER_NEW.indexOf("int moved()")
            },
        )
    }

    fun `test outline 42 R2 the caret entering moved code scrolls the other editor to its other end`() {
        // outline/42-follow-moved-code R2, R3
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false

        shown.viewer.editor1.caretModel.moveToOffset(MOVED_METHOD.indexOf("int moved()") + 1)
        outline.fireCaretFollow()

        assertEquals("moved", outline.panel.selectedItem()?.title)
        assertEquals(
            "the new side's end sits where the old side's does, one line further down",
            shown.viewer.editor2.lineHeight,
            outline.navigator.followedTop,
        )
        assertEquals("both ends are framed", 2, outline.navigator.shown.count { it.customRenderer != null })
    }

    fun `test outline 42 R2 the caret on the new end follows back to the old one`() {
        // outline/42-follow-moved-code R2
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false

        shown.viewer.editor2.caretModel.moveToOffset(MOVED_MARKER_NEW.indexOf("int moved()") + 1)
        outline.fireCaretFollow()

        assertEquals("moved", outline.panel.selectedItem()?.title)
        assertEquals(
            "the old side's end sits where the new side's does, one line further up, which is the top",
            0,
            outline.navigator.followedTop,
        )
        assertEquals("the old editor is at its top", 0, shown.viewer.editor1.scrollingModel.visibleArea.y)
    }

    fun `test outline 42 R3 the followed ends stay aligned while the caret's editor scrolls`() {
        // outline/42-follow-moved-code R2, R3, R6
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false
        val old = shown.viewer.editor1
        val new = shown.viewer.editor2
        show(old)
        show(new)
        val sync = requireNotNull(shown.viewer.syncScrollSupport) { "the native viewer has no synchronized scrolling" }
        old.scrollingModel.disableAnimation()
        try {
            old.scrollingModel.scrollVertically(old.document.getLineNumber(MOVED_OLD.indexOf("int moved()")) * old.lineHeight - old.lineHeight * 2)
        } finally {
            old.scrollingModel.enableAnimation()
        }
        old.caretModel.moveToOffset(MOVED_OLD.indexOf("int moved()") + 1)
        outline.fireCaretFollow()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        val item = requireNotNull(outline.panel.selectedItem())
        assertEquals("method moved()", item.title)
        val oldFrame = scrollFrame(old, requireNotNull(item.oldRange))
        val newFrame = scrollFrame(new, requireNotNull(item.newRange))
        fun aligned() = assertEquals(
            "the new end keeps the old end's place in view",
            old.scrollingModel.visibleArea.y - oldFrame.start,
            new.scrollingModel.visibleArea.y - newFrame.start,
            1.0,
        )
        assertNotNull("R2: the new editor was scrolled", outline.navigator.followedTop)
        aligned()
        assertTrue("R3: the pair is held with Synchronize scrolling on", sync.isDuringSyncScroll)

        val before = new.scrollingModel.visibleArea.y
        old.scrollingModel.disableAnimation()
        try {
            old.scrollingModel.scrollVertically(old.scrollingModel.visibleArea.y + old.lineHeight)
        } finally {
            old.scrollingModel.enableAnimation()
        }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("R3: the new editor follows the scroll", before + old.lineHeight, new.scrollingModel.visibleArea.y)
        aligned()

        outline.panel.tree.clearSelection()
        assertNull("R6: clearing the selection ends the follow", outline.navigator.followedTop)
        assertFalse("R6: and releases the pair", sync.isDuringSyncScroll)
    }

    fun `test outline 42 R4 a changed declaration that did not move does not scroll the other editor`() {
        // outline/42-follow-moved-code R4
        val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false

        shown.viewer.editor2.caretModel.moveToOffset(JAVA_NEW.indexOf("String hello()") + 2)
        outline.fireCaretFollow()

        assertEquals("method hello()  changed", outline.panel.selectedItem()?.label)
        assertNull(outline.navigator.followedTop)
    }

    fun `test outline 42 R5 with the setting off moved code is only selected`() {
        // outline/42-follow-moved-code R5; settings/01 R57
        settings.followMovedCode = false
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false

        shown.viewer.editor1.caretModel.moveToOffset(MOVED_METHOD.indexOf("int moved()") + 1)
        outline.fireCaretFollow()

        assertEquals("moved", outline.panel.selectedItem()?.title)
        assertNull(outline.navigator.followedTop)
    }

    fun `test outline 42 R6 selecting another row ends the follow`() {
        // outline/42-follow-moved-code R6
        val shown = open(history(MOVED_OLD, MOVED_NEW, "Moved.java"))
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false
        shown.viewer.editor1.caretModel.moveToOffset(MOVED_OLD.indexOf("int moved()") + 1)
        outline.fireCaretFollow()
        val followed = requireNotNull(outline.panel.selectedItem())
        assertEquals("method moved()", followed.title)
        assertNotNull(outline.navigator.followedTop)

        val other = selectItem(outline) { it !== followed && !it.isGroup }

        assertSame("another row is selected", other, outline.panel.selectedItem())
        assertNull("its selection ends the follow", outline.navigator.followedTop)
    }

    fun `test outline 42 R6 clearing the selection ends the follow`() {
        // outline/42-follow-moved-code R6
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        outline.editorFocusedOverride = true
        outline.outlineFocusedOverride = false
        shown.viewer.editor1.caretModel.moveToOffset(MOVED_METHOD.indexOf("int moved()") + 1)
        outline.fireCaretFollow()
        assertNotNull(outline.navigator.followedTop)

        outline.panel.tree.clearSelection()

        assertNull(outline.navigator.followedTop)
    }

    fun `test relationships 08 R18 clicking a code move marker selects its row`() {
        // relationships/08-moves-inside-declarations R18, outline/13 R7
        val shown = open(history(CODE_MOVE_OLD, CODE_MOVE_NEW, "OrderService.java"))
        val outline = shown.awaitResult()
        assertEquals("one marker on each side", 2, outline.movedMarkers.shown.size)

        clickMovedMarker(outline)

        assertEquals(ItemKind.CODE_MOVE, outline.panel.selectedItem()?.kind)
    }

    fun `test relationships 08 R1 R24 applying the code move setting compares open outlines again`() {
        // relationships/08-moves-inside-declarations R1, R24
        val outline = open(history(CODE_MOVE_OLD, CODE_MOVE_NEW, "OrderService.java")).awaitResult()
        assertTrue("a code move row is listed: ${rows(outline)}", rows(outline).any { "moved code lines" in it })

        settings.detectCodeMoves = false
        publishSettingsChanged()
        awaitResult(outline) { shown -> shown.result.relationships.none { RelationshipKind.CODE_MOVE in it.kinds } }
        assertTrue("no code move row with the setting off: ${rows(outline)}", rows(outline).none { "moved code" in it })

        settings.detectCodeMoves = true
        publishSettingsChanged()
        awaitResult(outline) { shown -> shown.result.relationships.any { RelationshipKind.CODE_MOVE in it.kinds } }
        assertTrue(rows(outline).any { "moved code lines" in it })
    }

    fun `test outline 13 R8 clicking a marker while minimised shows the panel`() {
        // The moved-code icon itself: outline/19 replaces it while its setting is on.
        settings.groupRelationshipMarkers = false
        // outline/13 R8
        maskEngines(MovedEngine())
        val shown = open(movedHistory())
        val outline = shown.awaitResult()
        outline.panel.minimiseAction.actionPerformed(TestActionEvent.createTestEvent(outline.panel.minimiseAction))
        assertTrue(outline.isMinimised)
        assertEquals("the markers stay while minimized", 2, outline.movedMarkers.shown.size)

        clickMovedMarker(outline)

        assertFalse(outline.isMinimised)
        assertTrue(UIUtil.isAncestor(shown.viewer.component, outline.panel))
        assertEquals("moved", outline.panel.selectedItem()?.title)
    }

    fun `test outline 13 R9 hiding the outline removes the markers`() {
        // outline/13 R9
        maskEngines(MovedEngine())
        val outline = open(movedHistory()).awaitResult()
        assertEquals(2, outline.movedMarkers.shown.size)

        outline.setOutlineVisible(false)

        assertTrue(outline.movedMarkers.shown.isEmpty())
        outline.setOutlineVisible(true)
        awaitResult(outline) { true }
        assertEquals(2, outline.movedMarkers.shown.size)
    }

    fun `test outline 13 R10 an edit replaces the markers`() {
        // outline/13 R10
        maskEngines(MovedEngine())
        val insertion = "    int before() {}\n"
        val newText = "// edited later\n" + MOVED_METHOD
        val local = myFixture.addFileToProject("local/Moved.java", newText).virtualFile
        val shown = open(
            SimpleDiffRequest(
                "Moved.java",
                DiffContents.vcsRevision(project, MOVED_METHOD, "/repo/Moved.java"),
                DiffContents.localFile(project, local),
                "HEAD",
                "Current",
            ),
        )
        val outline = shown.awaitResult()
        val newStart = newText.indexOf("int moved()")
        assertEquals(2, outline.movedMarkers.shown.size)
        assertTrue(outline.movedMarkers.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == newStart })

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, insertion)
        }

        assertTrue("the edit removes the markers at once", outline.movedMarkers.shown.isEmpty())
        val shifted = newStart + insertion.length
        PlatformTestUtil.waitWithEventsDispatching("the markers did not return", {
            outline.movedMarkers.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == shifted }
        }, 10)
    }

    fun `test outline 13 R11 fallback states show no markers`() {
        // engines/04 R1: keep the NoEngine state under test.
        settings.compareLinesWithoutEngine = false
        // outline/13 R11
        val slowRegistration = Disposer.newDisposable(testRootDisposable)
        try {
            ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(SlowEngine())), slowRegistration)
            val loading = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).outline
            assertEquals(OutlineState.Loading, loading.state)
            assertTrue(loading.movedMarkers.shown.isEmpty())
        } finally {
            Disposer.dispose(slowRegistration)
        }

        val largeRegistration = Disposer.newDisposable(testRootDisposable)
        try {
            val large = ResultEngine().apply { status = Status.TOO_LARGE; reason = "file is too large" }
            ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(large)), largeRegistration)
            val tooLarge = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
            val outline = tooLarge.awaitResult()
            assertEquals(Status.TOO_LARGE, (outline.state as OutlineState.Shown).result.status)
            assertTrue(outline.movedMarkers.shown.isEmpty())
        } finally {
            Disposer.dispose(largeRegistration)
        }

        val noEngineRegistration = Disposer.newDisposable(testRootDisposable)
        try {
            ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, listOf(factory(JavaOnlyEngine())), noEngineRegistration)
            val noEngine = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).outline
            PlatformTestUtil.waitWithEventsDispatching("no engine", { noEngine.state is OutlineState.NoEngine }, 10)
            assertTrue(noEngine.movedMarkers.shown.isEmpty())
        } finally {
            Disposer.dispose(noEngineRegistration)
        }
    }

    fun `test outline 13 R12 filter and view changes update the markers without comparing`() {
        // outline/13 R12
        val engine = CountingEngine(resultFactory = { _, _ -> movedResult() })
        maskEngines(engine)
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val calls = engine.calls
        assertEquals(2, outline.movedMarkers.shown.size)

        outline.setHidden(ChangeType.MOVED, true)
        assertTrue(outline.movedMarkers.shown.isEmpty())
        assertEquals("the filter does not compare again", calls, engine.calls)

        outline.setHidden(ChangeType.MOVED, false)
        assertEquals(2, outline.movedMarkers.shown.size)
        assertEquals(calls, engine.calls)

        outline.setOutlineView(OutlineView.REFACTORINGS)
        assertEquals("the view switch does not compare again", calls, engine.calls)
        assertEquals(2, outline.movedMarkers.shown.size)

        settings.markMovedCode = false
        publishSettingsChanged()
        assertTrue("turning the setting off updates open diffs", outline.movedMarkers.shown.isEmpty())
        assertEquals(calls, engine.calls)

        settings.markMovedCode = true
        publishSettingsChanged()
        assertEquals(2, outline.movedMarkers.shown.size)
        assertEquals(calls, engine.calls)
    }

    /** Performs the click action of a moved marker, as a gutter click does. */
    private fun clickMovedMarker(outline: OutlineController) {
        val action = outline.movedMarkers.shown.first().gutterIconRenderer!!.clickAction!!
        action.actionPerformed(TestActionEvent.createTestEvent(action))
    }

    /** A result with one moved declaration, with ranges inside the short Java fixture. */
    private fun movedResult(): ComparisonResult {
        val subject = Subject.Declaration(DeclarationKind.ITEM, "moved", null)
        val range = TextRange(6, 12)
        return ComparisonResult(
            EngineId("smartdiff.test.moved"), "1", Status.ANALYZED,
            changes = listOf(ChangeNode(subject, range, range, Presence.MATCHED, moved = true)),
            relationships = listOf(
                Relationship(
                    setOf(RelationshipKind.MOVE),
                    listOf(RelationshipEndpoint(subject, range)),
                    listOf(RelationshipEndpoint(subject, range)),
                    Confidence.HIGH,
                    emptyList(),
                ),
            ),
        )
    }

    /** A test engine whose moved ranges follow the text, so an edit moves the markers. */
    private class MovedEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.movedEngine")
        override val displayName = "Moved (test)"
        override val version = "1"
        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            val subject = Subject.Declaration(DeclarationKind.ITEM, "moved", null)
            val start = request.newText.indexOf("int moved()")
            val range = TextRange(start, (start + "int moved()".length).coerceAtMost(request.newText.length))
            val oldStart = request.oldText.indexOf("int moved()")
            val oldRange = TextRange(oldStart, (oldStart + "int moved()".length).coerceAtMost(request.oldText.length))
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(ChangeNode(subject, oldRange, range, Presence.MATCHED, moved = true)),
                relationships = listOf(
                    Relationship(
                        setOf(RelationshipKind.MOVE),
                        listOf(RelationshipEndpoint(subject, oldRange)),
                        listOf(RelationshipEndpoint(subject, range)),
                        Confidence.HIGH,
                        emptyList(),
                    ),
                ),
            )
        }
    }

    private fun method(name: String) = Subject.Declaration(DeclarationKind.METHOD, name, "")

    /** A real file under the project base, so the outline gets a file key and marks persist across diffs. */
    private fun projectFile(relative: String, text: String): com.intellij.openapi.vfs.VirtualFile {
        val base = requireNotNull(project.basePath) { "the light test project needs a base path" }
        VfsRootAccess.allowRootAccess(testRootDisposable, base)
        val target = java.io.File(base, relative)
        target.parentFile.mkdirs()
        target.writeText(text)
        return LocalFileSystem.getInstance().refreshAndFindFileByIoFile(target)!!
    }

    private fun labels(items: List<OutlineItem>): List<String> = items.flatMap { listOf(it.label) + labels(it.children) }

    private inner class Shown(val panel: DiffRequestPanel, val disposable: Disposable, val request: SimpleDiffRequest, val viewer: TwosideTextDiffViewer) {
        val outline: OutlineController = OutlineController.of(viewer) ?: error("no outline attached to ${request.title}")

        fun awaitResult(): OutlineController = outline.also { awaitResult(it) { true } }

        /** Shows [next] in the same diff panel, as a diff window does when the user moves to the next file. */
        fun show(next: SimpleDiffRequest): Shown {
            panel.setRequest(next)
            return Shown(panel, disposable, next, awaitViewer(next) as TwosideTextDiffViewer)
        }
    }

    /** A chain of two moves out of file 0 of [MovedCodeFixture], with this outline's file as file 0. */
    private fun movedCodeMatch(fixture: MovedCodeFixture): CrossFileMoveService.Matched {
        val pairs = CrossFileMoves.match(fixture.candidates)
        return CrossFileMoveService.Matched(emptyMap(), CrossFileMoves.chainLinks(fixture.files, fixture.candidates, pairs, emptyList()), own = 0)
    }

    fun `test relationships 12 R2 R16 the chain is kept for the matched result only and while the setting is on`() {
        // relationships/12 R2, R16
        val fixture = MovedCodeFixture()
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        outline.crossFileMatcher = { _, _ -> movedCodeMatch(fixture) }
        outline.refresh()
        PlatformTestUtil.waitWithEventsDispatching("the chain is matched", { outline.movedCodeChain().size == 2 }, 10)

        val release = CountDownLatch(1)
        outline.crossFileMatcher = { _, _ -> release.await(10, java.util.concurrent.TimeUnit.SECONDS); movedCodeMatch(fixture) }
        val before = (outline.state as OutlineState.Shown).result
        outline.refresh()
        awaitResult(outline) { it.result !== before }
        assertTrue("a result the chain was not matched for has none", outline.movedCodeChain().isEmpty())
        release.countDown()
        PlatformTestUtil.waitWithEventsDispatching("the new result is matched", { outline.movedCodeChain().size == 2 }, 10)

        settings.linkCrossFileMoves = false
        assertTrue("no chain with the setting off", outline.movedCodeChain().isEmpty())
        assertNull("no chain to open in the diff window", outline.openInWindowFor(fixture.links[1].values.flatten().single()))
    }

    fun `test relationships 09 R26 a diff of one file of a change says that moves are not looked up`() {
        // relationships/09-moves-across-files R26
        val body = "int sum(int a, int b) { int c = a + b; return c * 2; }"
        val without = "class Greeter {\n}\n"
        val with = "class Greeter {\n    $body\n}\n"
        val outline = open(changeHistory(with, without, "Greeter.java")).awaitResult()
        val note = outline.panel.usageNote
        PlatformTestUtil.waitWithEventsDispatching("the note shows", { note.isVisible }, 10)
        assertEquals("One file: moves to other files not shown", note.text)
        assertEquals(OutlineController.SINGLE_FILE_TOOLTIP, note.toolTipText)

        settings.linkCrossFileMoves = false
        publishSettingsChanged()
        PlatformTestUtil.waitWithEventsDispatching("the note goes with the setting", { !note.isVisible }, 10)
        assertNull(note.toolTipText)
    }

    fun `test relationships 09 R26 a diff with nothing that may have moved or of two files compared by hand has no note`() {
        // relationships/09-moves-across-files R26
        val small = open(changeHistory(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        val body = "int sum(int a, int b) { int c = a + b; return c * 2; }"
        val byHand = open(history("class Greeter {\n    $body\n}\n", "class Greeter {\n}\n", "Greeter.java")).awaitResult()
        Thread.sleep(300)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertNull("the added method is too short to be matched", small.singleFileNote())
        assertFalse(small.panel.usageNote.isVisible)
        assertNull("no change, so no other files", byHand.singleFileNote())
        assertFalse(byHand.panel.usageNote.isVisible)
    }

    fun `test relationships 12 R8 this file's ends come from the shown texts and the popup opens the chain at its link`() {
        // relationships/12 R8, and the details' texts of this file's ends
        val fixture = MovedCodeFixture()
        val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
        outline.crossFileMatcher = { _, _ -> movedCodeMatch(fixture) }
        outline.refresh()
        PlatformTestUtil.waitWithEventsDispatching("the chain is matched", { outline.movedCodeChain().size == 2 }, 10)
        val chain = outline.movedCodeChain()

        val texts = outline.movedCodeTexts()!!
        assertEquals("the removed end in this file is the shown old text", JAVA_OLD, texts.of(chain[0], true).toString())
        assertNull("another file's end comes from its change, which this fixture has none of", texts.of(chain[0], false))

        var opened: Pair<List<CrossFileLink>, Int>? = null
        outline.chainOpener = { entries, index, _ -> opened = entries to index }
        val countAdded = fixture.links[1].values.flatten().single()
        outline.openInWindowFor(countAdded)!!.invoke()
        assertEquals(1, opened!!.second)
        assertEquals(2, opened!!.first.size)

        val other = MovedCodeFixture().let { f -> CrossFileLink(true, f.service.candidates[0], 0, f.finder.candidates[0], 2, listOf(CrossFileFile("X.java", "X.java"), f.files[1], f.files[2]), "OrderFinder.java") }
        assertNull("a link the chain does not hold opens only the popup's comparison", outline.openInWindowFor(other))
    }

    private fun open(request: SimpleDiffRequest): Shown {
        val disposable = Disposer.newDisposable(testRootDisposable)
        val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        panel.setRequest(request)
        return Shown(panel, disposable, request, awaitViewer(request) as TwosideTextDiffViewer)
    }

    private fun openAny(request: SimpleDiffRequest): FrameDiffTool.DiffViewer {
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        return awaitViewer(request)
    }

    private fun awaitViewer(request: DiffRequest): FrameDiffTool.DiffViewer {
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        return created.last { it.first === request }.second
    }

    private fun awaitResult(outline: OutlineController, condition: (OutlineState.Shown) -> Boolean): OutlineState.Shown {
        PlatformTestUtil.waitWithEventsDispatching(
            { "no matching outline; state is ${outline.state}" },
            { (outline.state as? OutlineState.Shown)?.let(condition) == true },
            10,
        )
        return outline.state as OutlineState.Shown
    }

    /** The words a change highlights: a change colored by its kind keeps them apart from its fragment (outline/41 R10). */
    private fun words(change: SimpleDiffChange): List<DiffFragment>? =
        if (change is KindDiffChange) change.words else change.fragment.innerFragments

    private fun awaitChanges(viewer: FilteringDiffViewer, condition: (List<SimpleDiffChange>) -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "no matching changes; they are ${viewer.diffChanges.map { "${it.getStartLine(Side.RIGHT)} skipped=${it.isSkipped}" }}" },
            { condition(viewer.diffChanges) },
            10,
        )
    }

    private fun movedHistory() = history(MOVED_METHOD, MOVED_MARKER_NEW, "Moved.java")

    /** A [history] request built from a change between two revisions, as a commit's or a pull request's diff is (outline/47 R6). */
    private fun changeHistory(old: String, new: String, fileName: String) = history(old, new, fileName).also { request ->
        val path = LocalFilePath("/repo/$fileName", false)
        request.putUserData(CrossFileMoveService.changeKey()!!, Change(SimpleContentRevision(old, path, "abc123"), SimpleContentRevision(new, path, "def456")))
    }

    /** Opens [request] in a diff panel that names [place], or none (outline/48 R3). */
    private fun openAt(place: String?, request: SimpleDiffRequest): Shown {
        val disposable = Disposer.newDisposable(testRootDisposable)
        val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        if (place != null) panel.putContextHints(DiffUserDataKeys.PLACE, place)
        panel.setRequest(request)
        return Shown(panel, disposable, request, awaitViewer(request) as TwosideTextDiffViewer)
    }

    /** The newest viewer of [request], once it is of type [T], as after a switch from another viewer (outline/48 R2). */
    private inline fun <reified T : FrameDiffTool.DiffViewer> awaitViewerOf(request: DiffRequest): T {
        PlatformTestUtil.waitWithEventsDispatching(
            "no ${T::class.simpleName} was created",
            { created.lastOrNull { it.first === request }?.second is T },
            10,
        )
        return created.last { it.first === request }.second as T
    }

    // outline/48-smart-diff-viewer-notice R1, R2, R5, R7
    fun `test outline 48 R1 R2 R5 R7 the native viewer offers the SMART Diff viewer`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            settings.smartDiffViewerNoticeDone = emptySet()
            diffSettings.diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
            val shown = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java"))
            assertFalse("the native viewer comes first in the saved order", shown.viewer is FilteringDiffViewer)
            val outline = shown.awaitResult()
            assertNotNull("R1: the notice shows in the native viewer", outline.panel.viewerNotice)
            assertEquals(
                listOf(OutlinePanel.VIEWER_NOTICE_SWITCH, OutlinePanel.VIEWER_NOTICE_NOT_NOW),
                outline.panel.viewerNoticeLinks.map { it.text },
            )

            outline.setMinimised(true)
            assertNull("R1: not while the outline is minimised", outline.panel.viewerNotice)
            outline.setMinimised(false)
            assertNotNull(outline.panel.viewerNotice)

            outline.panel.viewerNoticeLinks.first().doClick()
            val smart = awaitViewerOf<FilteringDiffViewer>(shown.request)
            val smartOutline = OutlineController.of(smart) ?: error("no outline in the SMART Diff viewer")
            assertNull("R7: no notice in the SMART Diff viewer", smartOutline.panel.viewerNotice)
            assertEquals("R2: the IDE remembers the viewer", FilteringDiffTool::class.java.canonicalName, diffSettings.diffToolsOrder.first())
            assertEquals("R5: the place is done", setOf(ViewerSwitch.DEFAULT_PLACE), settings.smartDiffViewerNoticeDone)
        } finally {
            settings.outlineMinimised = false
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/48-smart-diff-viewer-notice R3, R4
    fun `test outline 48 R3 R4 Not now ends the notice in its place only`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            settings.smartDiffViewerNoticeDone = emptySet()
            diffSettings.diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
            val first = openAt("ChangesView", history(JAVA_OLD, JAVA_NEW, "First.java")).awaitResult()
            val second = openAt("ChangesView", history(JAVA_OLD, JAVA_NEW, "Second.java")).awaitResult()
            val other = openAt(null, history(JAVA_OLD, JAVA_NEW, "Other.java")).awaitResult()
            assertNotNull(first.panel.viewerNotice)
            assertNotNull(second.panel.viewerNotice)
            assertNotNull("R3: a diff without a place has the notice too", other.panel.viewerNotice)

            first.panel.viewerNoticeLinks.last().doClick()
            assertNull("R4: Not now takes the notice away", first.panel.viewerNotice)
            assertNull("R4: from every open outline of the place", second.panel.viewerNotice)
            assertNotNull("R3: another place keeps it", other.panel.viewerNotice)
            assertEquals(setOf("ChangesView"), settings.smartDiffViewerNoticeDone)
            val later = openAt("ChangesView", history(JAVA_OLD, JAVA_NEW, "Later.java")).awaitResult()
            assertNull("R4: a new diff of the place has none", later.panel.viewerNotice)
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/48-smart-diff-viewer-notice R8
    fun `test outline 48 R8 the notice names only what the viewer would add`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            settings.smartDiffViewerNoticeDone = emptySet()
            diffSettings.diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
            val both = "See changes colored by kind, with Before and After titles."
            val colors = "See changes colored by kind."
            fun text(outline: OutlineController) = outline.panel.viewerNotice?.accessibleContext?.accessibleName
            val files = open(history(JAVA_OLD, JAVA_NEW, "Files.java")).awaitResult()
            assertEquals("Compare Files gets no tags, so the notice does not promise them", colors, text(files))
            val commit = open(changeHistory(JAVA_OLD, JAVA_NEW, "Commit.java")).awaitResult()
            assertEquals(both, text(commit))

            fun applySettings(colorsOn: Boolean, tagsOn: Boolean) {
                settings.colorChangesByKind = colorsOn
                settings.sideTitleTags = tagsOn
                ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            }
            applySettings(colorsOn = true, tagsOn = false)
            assertEquals(colors, text(commit))
            applySettings(colorsOn = false, tagsOn = true)
            assertEquals("See Before and After titles above the code.", text(commit))
            assertNull("nothing to add without a change and without the colors", files.panel.viewerNotice)
            applySettings(colorsOn = false, tagsOn = false)
            assertNull(commit.panel.viewerNotice)
            applySettings(colorsOn = true, tagsOn = true)
            assertEquals("it comes back with the settings", both, text(commit))
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/48-smart-diff-viewer-notice R6
    fun `test outline 48 R6 a window that cannot switch shows no notice`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            settings.smartDiffViewerNoticeDone = emptySet()
            diffSettings.diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
            val disposable = Disposer.newDisposable(testRootDisposable)
            val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
            panel.putContextHints(DiffUserDataKeysEx.FORCE_DIFF_TOOL, SimpleDiffTool.INSTANCE)
            val request = history(JAVA_OLD, JAVA_NEW, "Forced.java")
            panel.setRequest(request)
            val forced = Shown(panel, disposable, request, awaitViewer(request) as TwosideTextDiffViewer).awaitResult()
            assertNull("a diff that names its viewer has no notice", forced.panel.viewerNotice)

            val outside = object : DiffContext() {
                override fun getProject(): Project = this@OutlineIntegrationTest.project
                override fun isWindowFocused(): Boolean = false
                override fun isFocusedInWindow(): Boolean = false
                override fun requestFocusInWindow() {}
            }
            assertNull("a context outside a diff window has no switch", ViewerSwitch.of(outside))
            assertEquals("R3", ViewerSwitch.DEFAULT_PLACE, ViewerSwitch.place(outside))
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    // outline/49-unified-viewer-notice R1 to R5
    fun `test outline 49 the unified viewer says the outline needs a side-by-side viewer`() {
        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(UnifiedDiffTool::class.java.canonicalName) + savedOrder
            val request = history(JAVA_OLD, JAVA_NEW, "Greeter.java")
            val viewer = openAny(request)
            assertTrue("the unified viewer shows the diff", viewer is UnifiedDiffViewer)
            assertNull("R5: no outline and no comparison", OutlineController.of(viewer))
            val notice = UIUtil.findComponentsOfType(viewer.component, UnifiedViewerNotice::class.java).single()
            assertEquals("R1", UnifiedViewerNotice.SWITCH, notice.link?.text)

            notice.link!!.doClick()
            val smart = awaitViewerOf<FilteringDiffViewer>(request)
            assertNotNull("R2: the SMART Diff viewer shows the same diff with its outline", OutlineController.of(smart))

            diffSettings.diffToolsOrder = listOf(UnifiedDiffTool::class.java.canonicalName) + savedOrder
            settings.showOutline = false
            val off = openAny(history(JAVA_OLD, JAVA_NEW, "Off.java"))
            assertTrue(off is UnifiedDiffViewer)
            assertTrue("R4: no strip while the outline is off", UIUtil.findComponentsOfType(off.component, UnifiedViewerNotice::class.java).isEmpty())

            assertNull("R3: without a switch there is no link", UnifiedViewerNotice(null).link)
        } finally {
            settings.showOutline = true
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    fun `test outline 38 R9 a narrow diff keeps the outline open until it has been used`() {
        // outline/38-minimised-outline-in-narrow-windows R8, R9
        settings.outlineUsed = false
        try {
            val outline = open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
            outline.diffShown(JBUI.scale(1200))
            assertFalse("R9: before any use the panel stays open", outline.isMinimised)
            assertFalse(settings.outlineUsed)

            val tree = outline.panel.tree
            tree.keyListeners.forEach { it.keyPressed(KeyEvent(tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_DOWN, KeyEvent.CHAR_UNDEFINED)) }
            assertTrue("R9: a key press in the tree is a use", settings.outlineUsed)

            val next = open(history(JAVA_OLD, JAVA_NEW, "Other.java")).awaitResult()
            next.diffShown(JBUI.scale(1200))
            assertTrue("R2: once used, a narrow diff minimises the outline", next.isMinimised)
        } finally {
            settings.outlineMinimised = false
        }
    }

    private fun history(old: String, new: String, fileName: String) = SimpleDiffRequest(
        fileName,
        DiffContents.vcsRevision(project, old, "/repo/$fileName"),
        DiffContents.vcsRevision(project, new, "/repo/$fileName"),
        "abc123",
        "def456",
    )

    /** The outline's rows as shown, indented by depth, with every row expanded. */
    /** The lines of the empty outline's text. */
    private fun emptyLines(outline: OutlineController): List<String> =
        outline.panel.tree.emptyText.wrappedFragmentsIterable.map { (it as SimpleColoredComponent).getCharSequence(false).toString() }

    private fun rows(outline: OutlineController): List<String> {
        val rows = mutableListOf<String>()
        fun visit(node: DefaultMutableTreeNode, depth: Int) {
            for (child in node.children()) {
                child as DefaultMutableTreeNode
                rows += "  ".repeat(depth) + (child.userObject as OutlineItem).label
                visit(child, depth + 1)
            }
        }
        visit(outline.panel.tree.model.root as DefaultMutableTreeNode, 0)
        return rows
    }

    private fun select(outline: OutlineController, label: String) {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList().map { it as DefaultMutableTreeNode }
            .single { (it.userObject as? OutlineItem)?.label == label }
        outline.panel.tree.selectionPath = TreePath(node.path)
    }

    /** Selects the first row matching [predicate] and returns it. */
    private fun selectItem(outline: OutlineController, predicate: (OutlineItem) -> Boolean): OutlineItem {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        val node = root.depthFirstEnumeration().toList().map { it as DefaultMutableTreeNode }
            .first { (it.userObject as? OutlineItem)?.let(predicate) == true }
        outline.panel.tree.selectionPath = TreePath(node.path)
        return node.userObject as OutlineItem
    }

    /** Gives [editor] a viewport small enough for a scroll to leave a frame, as a diff window does. */
    private fun show(editor: Editor) {
        EditorTestUtil.setEditorVisibleSize(editor, 100, 14)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }

    private fun assertHighlightedAt(editor: Editor, offset: Int) {
        assertTrue("offset $offset not found in the text", offset >= 0)
        val starts = editor.markupModel.allHighlighters.map { it.startOffset }
        assertTrue("no highlighter starts at $offset; highlighters start at $starts", offset in starts)
    }

    private fun factory(engine: ComparisonEngine) = object : ComparisonEngineFactory {
        override fun create(project: Project?): ComparisonEngine = engine
    }

    private fun maskEngines(vararg engines: ComparisonEngine) {
        ExtensionTestUtil.maskExtensions(ComparisonEngineFactory.EP_NAME, engines.map(::factory), testRootDisposable)
    }

    /** One change of each kind the summary colors, and two it leaves grey (outline/15 R5). */
    private fun manyChangesEngine() = ResultEngine().apply {
        status = Status.ANALYZED
        fun declaration(name: String, old: TextRange?, new: TextRange?, presence: Presence, content: Content = Content.UNCHANGED, moved: Boolean = false) =
            ChangeNode(Subject.Declaration(DeclarationKind.METHOD, name, ""), old, new, presence, content = content, moved = moved)
        val range = TextRange(0, 5)
        changes = listOf(
            declaration("a", range, range, Presence.MATCHED, Content.CHANGED),
            declaration("b", null, range, Presence.ADDED),
            declaration("c", range, null, Presence.REMOVED),
            declaration("d", range, range, Presence.MATCHED, moved = true),
            declaration("e", range, range, Presence.MATCHED, Content.FORMATTING_ONLY),
        )
    }

    private fun actionsOf(toolbar: ActionToolbar): List<AnAction> = toolbar.actionGroup.let { it as DefaultActionGroup }.childActionsOrStubs.toList()

    /** Lays out [component] and everything in it; a test component has no peer, so `validate` would not. */
    private fun layOut(component: Component) {
        if (component !is Container) return
        component.doLayout()
        component.components.forEach(::layOut)
    }

    /** A relationship with evidence, and a declaration whose row is longer than a narrow outline (outline/17). */
    private fun longRowsEngine() = CountingEngine(resultFactory = { _, _ ->
        fun method(name: String, signature: String) = Subject.Declaration(DeclarationKind.METHOD, name, signature)
        val source = method("calculateInvoiceTotal", "")
        val target = method("describe", "")
        val added = method("applyDiscount", "BigDecimal,Map<String,BigDecimal>,Customer")
        ComparisonResult(
            EngineId("smartdiff.test.rows"), "1", Status.ANALYZED,
            changes = listOf(
                ChangeNode(
                    added, null, TextRange(0, 5), Presence.ADDED,
                    extractedFrom = listOf(Origin(source, TextRange(10, 14), TextRange(11, 13))),
                ),
            ),
            relationships = listOf(
                Relationship(
                    setOf(RelationshipKind.EXTRACT),
                    listOf(RelationshipEndpoint(source, TextRange(6, 9))),
                    listOf(RelationshipEndpoint(target, TextRange(6, 9))),
                    Confidence.HIGH,
                    listOf(Evidence.Content(43, 43, TextRange(6, 9), TextRange(6, 9)), Evidence.Structure("Order", "Service")),
                ),
            ),
        )
    })

    private fun openLongRows(): OutlineController {
        maskEngines(longRowsEngine())
        settings.outlineView = OutlineView.REFACTORINGS
        return open(history(JAVA_OLD, JAVA_NEW, "Greeter.java")).awaitResult()
    }

    /** Lays the outline out at [width] and lets the resize reach the rows. */
    private fun fitPanel(outline: OutlineController, width: Int) {
        fun layOut(component: Component) {
            if (component !is Container) return
            component.doLayout()
            component.components.forEach(::layOut)
        }
        outline.panel.setSize(width, 600)
        repeat(2) {
            layOut(outline.panel)
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        }
    }

    private fun path(outline: OutlineController, condition: (OutlineItem) -> Boolean): TreePath {
        val root = outline.panel.tree.model.root as DefaultMutableTreeNode
        return TreePath(root.preorderEnumeration().toList().map { it as DefaultMutableTreeNode }.first { (it.userObject as? OutlineItem)?.let(condition) == true }.path)
    }

    /** The first row for which [condition] holds, with the component that draws it. */
    private fun render(outline: OutlineController, condition: (OutlineItem) -> Boolean): Pair<OutlineItem, ColoredTreeCellRenderer> {
        val tree = outline.panel.tree
        val path = path(outline, condition)
        val node = path.lastPathComponent as DefaultMutableTreeNode
        val component = tree.cellRenderer.getTreeCellRendererComponent(tree, node, false, false, node.isLeaf, tree.getRowForPath(path), false)
        return (node.userObject as OutlineItem) to (component as ColoredTreeCellRenderer)
    }

    /** What the focus in the outline gives an action. */
    private fun viewerContext(outline: OutlineController) = SimpleDataContext.builder()
        .add(CommonDataKeys.PROJECT, project).add(DiffDataKeys.DIFF_VIEWER, outline.viewer).build()

    private fun isOffered(id: String, context: com.intellij.openapi.actionSystem.DataContext): Boolean {
        val action = ActionManager.getInstance().getAction(id)
        // As the context menu asks (outline/54 R8).
        val event = AnActionEvent.createEvent(context, action.templatePresentation.clone(), "SmartDiffOutlineReviewed", ActionUiKind.POPUP, null)
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    private fun perform(id: String, outline: OutlineController) {
        val action = ActionManager.getInstance().getAction(id)
        action.actionPerformed(TestActionEvent.createTestEvent(action, viewerContext(outline)))
    }

    private fun perform(action: AnAction) = action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))

    /** Opens the outline's find field, when it is closed, and types [text] into it. */
    private fun find(outline: OutlineController, text: String) {
        if (!outline.panel.findPanel.isVisible) perform(outline.panel.findAction)
        outline.panel.findField.text = text
    }

    /** Whether [action] shows in its toolbar. */
    private fun isShown(action: AnAction): Boolean {
        val event = TestActionEvent.createTestEvent(action)
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    private fun publishSettingsChanged() {
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    private fun awaitCallCount(engine: CountingEngine, expected: Int, outline: OutlineController): Int {
        PlatformTestUtil.waitWithEventsDispatching("expected $expected calls, got ${engine.calls}", { engine.calls >= expected }, 10)
        awaitResult(outline) { true }
        return engine.calls
    }

    private fun toolbarActions(component: Component): List<com.intellij.openapi.actionSystem.AnAction> {
        val toolbar = findToolbar(component) ?: return emptyList()
        return toolbar.actionGroup.getChildren(null).toList()
    }

    private fun findAction(component: Component, text: String): com.intellij.openapi.actionSystem.AnAction? =
        toolbarActions(component).firstOrNull { it.templatePresentation.text == text }

    private fun findToolbar(component: Component): ActionToolbarImpl? {
        if (component is ActionToolbarImpl) return component
        if (component is Container) {
            for (child in component.components) {
                val found = findToolbar(child)
                if (found != null) return found
            }
        }
        return null
    }

    private class CountingEngine(
        override val id: EngineId = EngineId("smartdiff.test.counting"),
        name: String = "Counting (test)",
        private val resultFactory: ((ComparisonRequest, Cancellation) -> ComparisonResult)? = null,
    ) : ComparisonEngine {
        override val displayName = name
        override val version = "1"
        @Volatile var calls = 0
        override fun supports(languageId: String) = languageId == "JAVA"
        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            val result = resultFactory?.invoke(request, cancellation) ?: TestLineEngine().compare(request, cancellation)
            return result.copy(engineId = id, engineVersion = version)
        }
    }

    /** Returns the set status and reason for every file, so each outline fallback can be shown without a real engine. */
    private class ResultEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.result")
        override val displayName = "Result (test)"
        override val version = "1"

        @Volatile
        var status = Status.FAILED

        @Volatile
        var reason: String? = null

        @Volatile
        var changes: List<ChangeNode> = emptyList()

        @Volatile
        var unanalyzed: List<RangePair> = emptyList()

        @Volatile
        var relationships: List<Relationship> = emptyList()

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult =
            ComparisonResult(id, version, status, changes = changes, unanalyzed = unanalyzed, fallbackReason = reason, relationships = relationships)
    }

    /** Supports Java only, so a Kotlin diff has no engine when this factory masks the real ones. */
    private class JavaOnlyEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.javaOnly")
        override val displayName = "Java-only (test)"
        override val version = "1"

        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult =
            error("the outline must not call an engine for a language it does not support")
    }

    /** Waits until [finish] is called, then reports a failed analysis, so a fallback arrives after the user minimises. */
    private class DelayedFallbackEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.delayedFallback")
        override val displayName = "Delayed fallback (test)"
        override val version = "1"

        @Volatile
        private var finished = false

        fun finish() {
            finished = true
        }

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            while (!finished) {
                cancellation.checkCanceled()
                Thread.sleep(5)
            }
            return ComparisonResult(id, version, Status.FAILED, fallbackReason = "analysis failed after a delay")
        }
    }

    /** Never finishes; it checks for cancellation until it is canceled. */
    private class SlowEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.slow")
        override val displayName = "Slow (test)"
        override val version = "1"

        @Volatile
        var started = false

        @Volatile
        var canceled = false

        override fun supports(languageId: String) = true

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            started = true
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

    private companion object {
        /** A declaration that moves far up the new side, so the native sync would map its frames apart. */
        val MOVED_OLD: String = buildString {
            append("class Moved {\n")
            repeat(60) { append("    int before$it() { return $it; }\n") }
            append(MOVED_METHOD)
            repeat(60) { append("    int after$it() { return $it; }\n") }
            append("}\n")
        }
        val MOVED_NEW: String = buildString {
            append("class Moved {\n")
            repeat(20) { append("    int before$it() { return $it; }\n") }
            append(MOVED_METHOD)
            repeat(40) { append("    int before${it + 20}() { return ${it + 20}; }\n") }
            repeat(60) { append("    int after$it() { return $it; }\n") }
            append("}\n")
        }
        const val CODE_MOVE_REST = "        double total = 0;\n" +
            "        for (Item item : order.items()) {\n" +
            "            total += item.price() * item.count();\n" +
            "        }\n" +
            "        order.setTotal(total);\n"
        const val CODE_MOVE_BLOCK = "        if (order.customer() == null || order.items().isEmpty()) {\n" +
            "            throw new IllegalArgumentException(\"invalid order \" + order.id());\n" +
            "        }\n"
        const val CODE_MOVE_OLD = "class OrderService {\n    void process(Order order) {\n" + CODE_MOVE_REST + CODE_MOVE_BLOCK + "    }\n}\n"
        const val CODE_MOVE_NEW = "class OrderService {\n    void process(Order order) {\n" + CODE_MOVE_BLOCK + CODE_MOVE_REST + "    }\n}\n"
        const val MOVED_METHOD = "    int moved() {\n        int value = 1;\n        return value;\n    }\n"
        const val MOVED_MARKER_NEW = "// changed\n" + MOVED_METHOD

        const val FIND_OLD = "class Server {\n    void enableTLS() { int a = 1; }\n    void handshake(TlsConfig c) { int a = 1; }\n    void close() { int a = 1; }\n}\n"
        val FIND_NEW = FIND_OLD.replace("a = 1", "a = 2")
        const val JAVA_OLD = "class Greeter {\n    String hello() { return \"hi\"; }\n}\n"
        const val JAVA_NEW = "class Greeter {\n    String hello() { return \"hello\"; }\n\n    void bye() {}\n}\n"
        const val FORMATTED_OLD = "class Counter {\n    int a() { return 1; }\n\n    int b() { return 2; }\n}\n"
        const val FORMATTED_NEW = "class Counter {\n    int a() { return 3; }\n\n    int b() {\n        return 2;\n    }\n}\n"
        const val USAGE_OLD = "class Order {\n    int total() { return 2; }\n    int twice() { return total() * 2; }\n}\n"
        const val USAGE_NEW = "class Order {\n    int sum() { return 2; }\n    int twice() { return sum() * 2; }\n}\n"
        const val KOTLIN_OLD = "class Greeter {\n    fun hello() = \"hi\"\n}\n"
        const val KOTLIN_NEW = "class Greeter {\n    fun hello() = \"hello\"\n\n    fun bye() {}\n}\n"

        /** A function body rewritten as one expression, as the maintainer reported it (outline/41 R9, declarations/10 R34). */
        val IS_PREFIX_OLD = """
            |object Lines {
            |    private fun isPrefix(line: String): Boolean {
            |        val trimmed = line.trim()
            |        if (trimmed == "+") return true
            |        if (trimmed.startsWith("[[") && trimmed.endsWith("]]")) return true
            |        return trimmed.startsWith("[") && trimmed.endsWith("]")
            |    }
            |}
            |""".trimMargin()
        val IS_PREFIX_NEW = """
            |object Lines {
            |    private fun isPrefix(line: String): Boolean {
            |        val trimmed = line.trim()
            |        // A `+` continuation, or an attribute list or anchor (`[source]`, `[[id]]`).
            |        return trimmed == "+" || (trimmed.startsWith("[") && trimmed.endsWith("]"))
            |    }
            |}
            |""".trimMargin()
    }

    fun `test changes-tree 08 R16 R17 a generated file is compared and its summary line ends with generated`() {
        // changes-tree/08-generated-files R16, R17
        val header = "// Code generated by protoc-gen-java. DO NOT EDIT.\n"
        val old = header + "class Stub {\n    int a() { return 1; }\n}\n"
        val new = header + "class Stub {\n    int a() { return 2; }\n}\n"
        val outline = open(history(old, new, "Stub.java")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        assertEquals(listOf("class Stub", "  method a()  changed"), rows(outline))
        assertEquals("1 changed · generated", outline.panel.summary.fullText)

        settings.markGeneratedFiles = false
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        assertEquals("1 changed", outline.panel.summary.fullText)
        assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
    }

    fun `test changes-tree 10 R3 outline context menu and overflow copy the unfiltered kept result`() {
        // changes-tree/10-copy-summary R3, R10, R12, R16
        val outline = open(history(KOTLIN_OLD, KOTLIN_NEW, "Greeter.kt")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        var clipboard: String? = null
        var status: String? = null
        val oldClipboard = StructuralSummaryCopy.clipboardWriter
        val oldStatus = StructuralSummaryCopy.statusWriter
        try {
            StructuralSummaryCopy.clipboardWriter = { clipboard = it }
            StructuralSummaryCopy.statusWriter = { _, text -> status = text }
            val action = outline.panel.copySummaryAction
            val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
            action.update(event)
            assertTrue("enabled on a shown result", event.presentation.isEnabledAndVisible)
            assertTrue("in the outline context menu", outline.panel.reviewedActionGroup.getChildren(null).contains(action))
            assertTrue("in the toolbar overflow", outline.panel.overflowAction.getChildren(null).contains(action))

            action.actionPerformed(event)

            assertEquals(
                """
                - `Greeter.kt`: 1 changed, 1 added
                  - `class Greeter` › `function hello()`: changed
                  - `class Greeter` › `function bye()`: added
                """.trimIndent(),
                clipboard,
            )
            assertEquals("Structural summary copied (1 file)", status)
            assertSame("copying never compares again", before, (outline.state as OutlineState.Shown).result)
        } finally {
            StructuralSummaryCopy.clipboardWriter = oldClipboard
            StructuralSummaryCopy.statusWriter = oldStatus
        }
    }

    fun `test declarations 08 R2 R17 the toggle and a rule redraw without comparing and keep the selection`() {
        // declarations/08-equivalence-rules R2, R13, R14, R17
        val old = "class Constants {\n    int hex() { return 0x10; }\n    int b() { return 2; }\n}\n"
        val new = "class Constants {\n    int hex() { return 16; }\n    int b() { return 3; }\n}\n"
        val outline = open(history(old, new, "Constants.java")).awaitResult()
        val before = (outline.state as OutlineState.Shown).result
        assertEquals(listOf("class Constants", "  method hex()  changed", "  method b()  changed"), rows(outline))

        val filter = findAction(outline.panel, OutlinePanel.FILTER) as DefaultActionGroup
        val rewriteOnly = filter.getChildren(null).single { it.templatePresentation.text == ChangeType.REWRITE_ONLY.text }
        val offEvent = TestActionEvent.createTestEvent(rewriteOnly)
        rewriteOnly.update(offEvent)
        assertFalse("the filter has no rewrite-only entry while the option is off", offEvent.presentation.isVisible)

        select(outline, "method hex()  changed")
        settings.markRewriteOnly = true
        publishSettingsChanged()

        assertEquals(listOf("class Constants", "  method hex()  rewrite-only", "  method b()  changed"), rows(outline))
        assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
        assertEquals("1 changed · 1 rewrite-only", outline.panel.summary.fullText)
        assertEquals("the selection is kept", "method hex()  rewrite-only", outline.panel.selectedItem()?.label)
        val onEvent = TestActionEvent.createTestEvent(rewriteOnly)
        rewriteOnly.update(onEvent)
        assertTrue("the filter gains the entry while the option is on", onEvent.presentation.isVisible)

        // A rule turned off on the settings page redraws open outlines too (R17).
        settings.disabledEquivalenceRules = setOf(EquivalenceRule.JAVA_NUMERIC_LITERALS.name)
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertEquals(listOf("class Constants", "  method hex()  changed", "  method b()  changed"), rows(outline))
        settings.disabledEquivalenceRules = emptySet()
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

        outline.setHidden(ChangeType.REWRITE_ONLY, true)
        assertEquals(listOf("class Constants", "  method b()  changed"), rows(outline))

        settings.markRewriteOnly = false
        publishSettingsChanged()
        assertEquals("a hidden rewrite-only type hides nothing while the option is off",
            listOf("class Constants", "  method hex()  changed", "  method b()  changed"), rows(outline))
        assertSame("no new comparison", before, (outline.state as OutlineState.Shown).result)
    }
}
