package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.FoldRegion
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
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
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory

/** The folds of import-only file region changes (outline/25 R17 to R28) in the editors of an open diff. */
class ImportFoldsEditorTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        settings.loadState(SmartDiffSettings.SettingsState().apply { foldQuietDeclarations = true })
        FoldEngine.importOnly = true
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

    fun `test outline 25 R21 R22 R24 R25 R26 import blocks fold below their first line beside a declaration fold`() {
        // outline/25-fold-quiet-declarations R21, R22, R24, R25, R26
        val shown = open(history()).awaitResult()

        assertEquals("the moved method and the import block on each side", 4, shown.outline.quietFolds.shown.size)
        assertEquals(
            "the old block keeps its first line and hides the 5 lines after it, a comment and a blank line included",
            listOf(Triple(OLD.indexOf("import a.C;"), OLD.indexOf("import a.E;\n") + "import a.E;".length, "… imports only, 5 lines")),
            folds(shown.viewer.editor1).filter { "imports" in it.placeholderText }.map { Triple(it.startOffset, it.endOffset, it.placeholderText) },
        )
        assertEquals(
            "the new block hides the 4 lines after its first, whether or not the code uses them",
            listOf(Triple(NEW.indexOf("import a.G;"), NEW.indexOf("import a.J;\n") + "import a.J;".length, "… imports only, 4 lines")),
            folds(shown.viewer.editor2).filter { "imports" in it.placeholderText }.map { Triple(it.startOffset, it.endOffset, it.placeholderText) },
        )
        for (editor in listOf(shown.viewer.editor1, shown.viewer.editor2)) {
            assertEquals("a moved declaration folds as before", 1, folds(editor).count { "moved" in it.placeholderText })
            assertTrue("the folds start closed", folds(editor).none { it.isExpanded })
        }
        assertTrue("the new code uses a.G", NEW.contains("    G used;"))
        assertFalse("and nothing uses a.H", Regex("\\bH\\b").containsMatchIn(NEW.substringAfter("class Fixture")))
    }

    fun `test outline 25 R21 R6 the refactorings view folds the same imports and declarations`() {
        // outline/25-fold-quiet-declarations R21, R6
        val shown = open(history()).awaitResult()
        val before = listOf(shown.viewer.editor1, shown.viewer.editor2).map { editor -> folds(editor).map { Triple(it.startOffset, it.endOffset, it.placeholderText) } }

        shown.outline.setOutlineView(OutlineView.REFACTORINGS)

        assertEquals(before, listOf(shown.viewer.editor1, shown.viewer.editor2).map { editor -> folds(editor).map { Triple(it.startOffset, it.endOffset, it.placeholderText) } })
        assertEquals(4, shown.outline.quietFolds.shown.size)
        assertTrue(before.all { folds -> folds.any { "imports" in it.third } && folds.any { "moved" in it.third } })
    }

    fun `test outline 25 R20 a change that is not import-only adds no import fold`() {
        // outline/25-fold-quiet-declarations R20
        FoldEngine.importOnly = false
        val shown = open(history()).awaitResult()

        assertEquals("only the moved method folds", 2, shown.outline.quietFolds.shown.size)
        assertTrue(listOf(shown.viewer.editor1, shown.viewer.editor2).all { editor -> folds(editor).none { "imports" in it.placeholderText } })
    }

    fun `test outline 25 R7 R12 the filter changes nothing and an opened import fold stays open`() {
        // outline/25-fold-quiet-declarations R7, R12, R21
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val imports = folds(editor).first { "imports" in it.placeholderText }
        editor.foldingModel.runBatchFoldingOperation { imports.isExpanded = true }

        shown.outline.setHidden(ChangeType.MOVED, true)
        shown.outline.setHidden(ChangeType.CHANGED, true)
        settings.hideReviewed = true
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

        assertEquals(4, shown.outline.quietFolds.shown.size)
        assertTrue("the opened import fold stays open", folds(editor).first { "imports" in it.placeholderText }.isExpanded)
        assertFalse(folds(editor).first { "moved" in it.placeholderText }.isExpanded)
    }

    fun `test outline 25 R13 R15 an overlapping fold keeps the import fold away and switching off removes only ours`() {
        // outline/25-fold-quiet-declarations R13, R15
        settings.foldQuietDeclarations = false
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        var reviewers: FoldRegion? = null
        val start = NEW.indexOf("import a.F;")
        val end = NEW.indexOf("import a.I;")
        editor.foldingModel.runBatchFoldingOperation { reviewers = editor.foldingModel.addFoldRegion(start, end, "{...}") }
        assertNotNull(reviewers)

        shown.outline.setFoldQuietDeclarations(true)
        assertTrue("the import fold overlaps the reviewer's fold and is not added", folds(editor).none { "imports" in it.placeholderText })
        assertEquals("the old side still folds", 1, folds(shown.viewer.editor1).count { "imports" in it.placeholderText })
        assertTrue(reviewers!!.isValid)

        shown.outline.setFoldQuietDeclarations(false)
        assertTrue(listOf(shown.viewer.editor1, shown.viewer.editor2).all { folds(it).isEmpty() })
        assertEquals(listOf(reviewers), editor.foldingModel.allFoldRegions.filter { it.placeholderText == "{...}" })
    }

    fun `test outline 25 R14 an edit keeps the import folds`() {
        // outline/25-fold-quiet-declarations R14
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        val shown = open(
            SimpleDiffRequest("local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
        ).awaitResult()
        assertEquals(4, shown.outline.quietFolds.shown.size)

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(NEW.length, "// edited\n")
        }

        assertEquals("the folds stay until the next result", 4, shown.outline.quietFolds.shown.size)
    }

    fun `test outline 25 R16 the documents and markers are the same with import folds on and off`() {
        // outline/25-fold-quiet-declarations R16
        val shown = open(history()).awaitResult()
        val editors = listOf(shown.viewer.editor1, shown.viewer.editor2)
        fun markers() = editors.map { editor -> editor.markupModel.allHighlighters.map { "${it.startOffset} ${it.endOffset}" }.sorted() }
        val markersOn = markers()

        shown.outline.setFoldQuietDeclarations(false)

        assertEquals(listOf(OLD, NEW), editors.map { it.document.text })
        assertEquals(markersOn, markers())
    }

    private fun folds(editor: Editor): List<FoldRegion> =
        editor.foldingModel.allFoldRegions.filter { it.placeholderText.startsWith("… ") }.sortedBy { it.startOffset }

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

    /** A moved method, and a file region change that [importOnly] says is import-only. */
    private class FoldEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.importFolds")
        override val displayName = "Import folds (test)"
        override val version = "1"
        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            val oldBlock = block(request.oldText)
            val newBlock = block(request.newText)
            val region = ChangeNode(
                Subject.Region("file region"), oldBlock, newBlock, Presence.MATCHED, content = Content.CHANGED,
                importOnlyBlocks = if (importOnly) listOf(RangePair(oldBlock, null), RangePair(null, newBlock)) else emptyList(),
            )
            val alpha = ChangeNode(
                Subject.Declaration(DeclarationKind.METHOD, "alpha", ""),
                rangeOf(request.oldText), rangeOf(request.newText), Presence.MATCHED, moved = true,
            )
            return ComparisonResult(id, version, Status.ANALYZED, fileRegion = region, changes = listOf(alpha))
        }

        companion object {
            @Volatile var importOnly = true
        }
    }

    companion object {
        private val ALPHA = "    int alpha() {\n        int a = 1;\n        return a;\n    }\n"
        private fun filler() = (0 until 6).joinToString("") { "    int filler$it() { return $it; }\n" }

        val OLD = "import a.B;\nimport a.C;\nimport a.D;\n\n// kept\nimport a.E;\n\nclass Fixture {\n" + ALPHA + filler() + "}\n"
        val NEW = "import a.F;\nimport a.G;\nimport a.H;\nimport a.I;\nimport a.J;\n\nclass Fixture {\n    G used;\n" + filler() + ALPHA + "}\n"

        /** The first import to the line end of the last one. */
        private fun block(text: CharSequence): TextRange {
            val end = text.indexOf("\n\nclass").let { it + 1 }
            return TextRange(0, end)
        }

        private fun rangeOf(text: CharSequence): TextRange {
            val start = text.indexOf("    int alpha()")
            return TextRange(start, text.indexOf("\n    }", start) + "\n    }".length)
        }
    }
}
