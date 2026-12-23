package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ToggleAction
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.FoldRegion
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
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

/** The folds of outline/25 in the editors of an open diff. */
class QuietFoldsEditorTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        settings.loadState(SmartDiffSettings.SettingsState().apply { foldQuietDeclarations = true })
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
        ExtensionTestUtil.maskExtensions(
            ComparisonEngineFactory.EP_NAME,
            listOf(object : ComparisonEngineFactory {
                override fun create(p: com.intellij.openapi.project.Project?) = FoldEngine()
            }),
            testRootDisposable,
        )
    }

    override fun tearDown() {
        try {
            savedSettings?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 25 R6 R8 R10 quiet declarations fold below their header lines`() {
        // outline/25-fold-quiet-declarations R5, R6, R8, R9, R10
        val shown = open(history()).awaitResult()
        assertEquals("moved ALPHA and formatted GAMMA on each side; changed BETA and short DELTA have none", 4, shown.outline.quietFolds.shown.size)
        for ((editor, text) in listOf(shown.viewer.editor1 to OLD, shown.viewer.editor2 to NEW)) {
            assertEquals(
                listOf(
                    Triple(text.indexOf("int a = 1;"), lastLineEnd(text, "int alpha()"), "… moved, 3 lines"),
                    Triple(text.indexOf(if (text === OLD) "int c=3;" else "int c = 3;"), lastLineEnd(text, "int gamma()"), "… formatting-only, 3 lines"),
                ).sortedBy { it.first },
                folds(editor).map { Triple(it.startOffset, it.endOffset, it.placeholderText) },
            )
            assertTrue("the folds start closed", folds(editor).none { it.isExpanded })
        }
    }

    fun `test outline 25 R2 R3 the menu entry switches this window only`() {
        // outline/25-fold-quiet-declarations R2, R3, R15
        val shown = open(history()).awaitResult()
        val filter = shown.outline.panel.classicToolbar.actionGroup.getChildren(null)
            .single { it.templatePresentation.text == OutlinePanel.FILTER } as DefaultActionGroup
        val entries = filter.getChildren(null)
        val entry = entries.last() as ToggleAction
        assertEquals(OutlinePanel.FOLD_QUIET_DECLARATIONS, entry.templatePresentation.text)
        assertTrue("after a separator", entries[entries.size - 2] is Separator)
        // outline/36 R5: "Show Only Changed Since Review" follows "Show Only Unresolved Comments".
        assertEquals(OutlinePanel.ONLY_CHANGED_SINCE_REVIEW, entries[entries.size - 3].templatePresentation.text)
        // outline/29 R15: "Show Only Unresolved Comments" follows "Show Only Review Later".
        assertEquals(OutlinePanel.ONLY_UNRESOLVED_COMMENTS, entries[entries.size - 4].templatePresentation.text)
        assertEquals(OutlinePanel.ONLY_REVIEW_LATER, entries[entries.size - 5].templatePresentation.text)
        assertEquals(OutlinePanel.HIDE_REVIEWED, entries[entries.size - 6].templatePresentation.text)
        assertTrue(entry.isSelected(TestActionEvent.createTestEvent(entry)))

        entry.setSelected(TestActionEvent.createTestEvent(entry), false)

        assertFalse(entry.isSelected(TestActionEvent.createTestEvent(entry)))
        assertTrue("no fold of this feature is left", listOf(shown.viewer.editor1, shown.viewer.editor2).all { folds(it).isEmpty() })
        assertTrue("the setting stays", settings.foldQuietDeclarations)

        val other = open(history()).awaitResult()
        assertEquals("another window starts from the setting", 4, other.outline.quietFolds.shown.size)
    }

    fun `test outline 25 R4 the setting updates windows that were not switched, without comparing again`() {
        // outline/25-fold-quiet-declarations R4
        val plain = open(history()).awaitResult()
        val switched = open(history()).awaitResult()
        switched.outline.setFoldQuietDeclarations(true)
        val result = (plain.outline.state as OutlineState.Shown).result
        val calls = FoldEngine.calls

        settings.foldQuietDeclarations = false
        changed()

        assertTrue(plain.outline.quietFolds.shown.isEmpty())
        assertEquals("the switched window keeps its choice", 4, switched.outline.quietFolds.shown.size)
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, FoldEngine.calls)
        assertSame(result, (plain.outline.state as OutlineState.Shown).result)
    }

    fun `test outline 25 R7 R12 the filter changes nothing and an opened fold stays open`() {
        // outline/25-fold-quiet-declarations R7, R12
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val alpha = folds(editor).first { it.placeholderText.contains("moved") }
        editor.foldingModel.runBatchFoldingOperation { alpha.isExpanded = true }

        shown.outline.setHidden(ChangeType.MOVED, true)
        settings.hideReviewed = true
        changed()

        assertEquals("hidden rows still fold", 4, shown.outline.quietFolds.shown.size)
        assertTrue("the opened fold stays open", folds(editor).first { it.placeholderText.contains("moved") }.isExpanded)
        assertFalse(folds(editor).first { it.placeholderText.contains("formatting-only") }.isExpanded)
    }

    fun `test outline 25 R13 R15 another fold that overlaps is left alone`() {
        // outline/25-fold-quiet-declarations R13, R15
        settings.foldQuietDeclarations = false
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val start = NEW.indexOf("int alpha()")
        val own = editor.document.getLineEndOffset(editor.document.getLineNumber(NEW.indexOf("int a = 1;")))
        var reviewers: FoldRegion? = null
        editor.foldingModel.runBatchFoldingOperation { reviewers = editor.foldingModel.addFoldRegion(start, own, "{...}") }
        assertNotNull(reviewers)

        shown.outline.setFoldQuietDeclarations(true)
        assertEquals("the overlapped declaration is not folded on that side", 3, shown.outline.quietFolds.shown.size)
        assertTrue(reviewers!!.isValid)

        shown.outline.setFoldQuietDeclarations(false)
        assertTrue("the reviewer's fold stays", reviewers!!.isValid)
        assertEquals(listOf(reviewers), editor.foldingModel.allFoldRegions.filter { it.placeholderText == "{...}" })
    }

    fun `test outline 25 R14 an edit keeps the folds`() {
        // outline/25-fold-quiet-declarations R14
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        val shown = open(
            SimpleDiffRequest("local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
        ).awaitResult()
        assertEquals(4, shown.outline.quietFolds.shown.size)
        val calls = FoldEngine.calls

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, "// edited\n")
        }

        assertEquals("the folds stay until the next result", 4, shown.outline.quietFolds.shown.size)
        PlatformTestUtil.waitWithEventsDispatching("no new result", { FoldEngine.calls > calls && shown.outline.state is OutlineState.Shown }, 10)
        assertEquals(2, folds(shown.viewer.editor2).size)
    }

    fun `test outline 25 R16 the documents and markers are the same with folding on and off`() {
        // outline/25-fold-quiet-declarations R16
        val shown = open(history()).awaitResult()
        val editors = listOf(shown.viewer.editor1, shown.viewer.editor2)
        fun markers() = editors.map { editor -> editor.markupModel.allHighlighters.map { "${it.startOffset} ${it.endOffset} ${it.gutterIconRenderer?.javaClass?.simpleName}" }.sorted() }
        fun labels() = editors.map { editor -> editor.inlayModel.getAfterLineEndElementsInRange(0, editor.document.textLength).map { it.offset } }
        val markersOn = markers()
        val labelsOn = labels()

        shown.outline.setFoldQuietDeclarations(false)

        assertEquals(listOf(OLD, NEW), editors.map { it.document.text })
        assertEquals(markersOn, markers())
        assertEquals(labelsOn, labels())
        assertTrue(labelsOn.all { it.isNotEmpty() })
    }

    private fun changed() =
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

    /** The folds this feature added to [editor], by offset. */
    private fun folds(editor: Editor): List<FoldRegion> =
        editor.foldingModel.allFoldRegions.filter { it.placeholderText.startsWith("… ") }.sortedBy { it.startOffset }

    private fun lastLineEnd(text: String, header: String): Int = text.indexOf("\n    }", text.indexOf(header)) + "\n    }".length

    private inner class Shown(val viewer: TwosideTextDiffViewer) {
        val outline: OutlineController = OutlineController.of(viewer) ?: error("no outline attached")
        fun awaitResult(): Shown = apply { PlatformTestUtil.waitWithEventsDispatching("no result", { outline.state is OutlineState.Shown }, 10) }
    }

    private fun open(request: SimpleDiffRequest): Shown {
        val disposable: Disposable = Disposer.newDisposable(testRootDisposable)
        val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no viewer", { created.any { it.first === request } }, 10)
        return Shown(created.last { it.first === request }.second as TwosideTextDiffViewer)
    }

    private fun history(): SimpleDiffRequest = SimpleDiffRequest(
        "Fixture.java",
        DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"),
        DiffContents.vcsRevision(project, NEW, "/repo/Fixture.java"),
        "old",
        "new",
    )

    /** A moved method, a changed one, a formatting-only one and a short moved one, found in the documents' text. */
    private class FoldEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.quietFolds")
        override val displayName = "Quiet folds (test)"
        override val version = "1"
        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            fun node(name: String, moved: Boolean = false, content: Content = Content.UNCHANGED) = ChangeNode(
                Subject.Declaration(DeclarationKind.METHOD, name, ""),
                rangeOf(request.oldText, name), rangeOf(request.newText, name), Presence.MATCHED,
                moved = moved, content = content,
            )
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(
                    node("alpha", moved = true),
                    node("beta", content = Content.CHANGED),
                    node("gamma", content = Content.FORMATTING_ONLY),
                    node("delta", moved = true),
                ),
            )
        }

        companion object {
            @Volatile var calls = 0
        }
    }

    companion object {
        private fun method(name: String, body: String) = "    /** The $name value. */\n    @Deprecated\n    int $name() {\n$body    }\n"

        private val ALPHA = method("alpha", "        int a = 1;\n        return a;\n")
        private val BETA_OLD = method("beta", "        int b = 2;\n        return b;\n")
        private val BETA_NEW = method("beta", "        int b = 20;\n        return b;\n")
        private val GAMMA_OLD = method("gamma", "        int c=3;\n        return c;\n")
        private val GAMMA_NEW = method("gamma", "        int c = 3;\n        return c;\n")
        private const val DELTA = "    int delta() {\n        return 4; }\n"
        private fun filler(from: Int) = (from until from + 6).joinToString("") { "    int filler$it() { return $it; }\n" }

        val OLD = "class Fixture {\n" + ALPHA + filler(0) + BETA_OLD + DELTA + filler(10) + GAMMA_OLD + "}\n"
        val NEW = "class Fixture {\n" + filler(0) + BETA_NEW + filler(10) + ALPHA + GAMMA_NEW + DELTA + "}\n"

        /** The method named [name], from its doc comment to its closing brace. */
        fun rangeOf(text: CharSequence, name: String): TextRange? {
            val header = Regex("int $name\\(\\)").find(text)?.range?.first ?: return null
            val docStart = text.lastIndexOf("/**", header).takeIf { it >= 0 && text.substring(it, header).count { c -> c == '\n' } <= 2 && name != "delta" }
            val start = docStart ?: header
            val end = text.indexOf("\n    }", header).let { if (it >= 0 && name != "delta") it + "\n    }".length else text.indexOf("}\n", header) + 1 }
            return TextRange(start, end)
        }
    }
}
