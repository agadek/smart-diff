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
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.InlayModel
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory

/** The code labels of outline/24 in the editors of an open diff. */
class CodeLabelsEditorTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
        ExtensionTestUtil.maskExtensions(
            ComparisonEngineFactory.EP_NAME,
            listOf(object : ComparisonEngineFactory {
                override fun create(p: com.intellij.openapi.project.Project?) = LabelEngine()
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

    fun `test outline 24 R5 R6 the label ends the header line on each side`() {
        // outline/24-labels-in-the-code R5, R6: the line with the name, not the doc comment or the annotations above it
        val shown = open(history()).awaitResult()
        assertEquals("moved ALPHA and formatted GAMMA on each side; changed BETA has none", 4, shown.outline.codeLabels.shown.size)
        for ((editor, text) in listOf(shown.viewer.editor1 to OLD, shown.viewer.editor2 to NEW)) {
            assertEquals(
                "each label sits at the end of its declaration's header line",
                listOf("int alpha()" to "moved", "int gamma()" to "formatting-only").map { (header, label) -> lineEnd(editor, text, header) to label }.sortedBy { it.first },
                labels(editor),
            )
        }
    }

    fun `test outline 43 R5 clicking a chip selects its row and goes to it`() {
        // outline/43-code-label-chips R5
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val chip = inlays(editor).first { (it.renderer as? CodeLabelRenderer)?.text == "moved" }
        assertNotNull("a chip has a target", shown.outline.codeLabels.targetOf(chip))

        assertTrue(shown.outline.codeLabels.click(chip))

        assertEquals("alpha", (shown.outline.panel.selectedItem()?.node?.subject as? Subject.Declaration)?.name)
        assertEquals(
            "as a row click, the caret goes to the declaration, not to the chip",
            editor.document.getLineNumber(shown.outline.panel.selectedItem()!!.newRange!!.start),
            editor.caretModel.logicalPosition.line,
        )
        assertFalse("another inlay is not a chip", shown.outline.codeLabels.click(null))
    }

    fun `test outline 43 R5 a press in the gap before a chip is not a chip click`() {
        // outline/43-code-label-chips R4, R5: only the chip's own rectangle reacts
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val labels = shown.outline.codeLabels
        val chip = inlays(editor).first { (it.renderer as? CodeLabelRenderer)?.text == "moved" }
        val bounds = chip.bounds!!
        val chipStart = bounds.x + CodeLabelRenderer.gap(editor)
        val y = bounds.y + bounds.height / 2
        val before = shown.outline.panel.selectedItem()

        assertFalse("the gap is not on the chip", CodeLabels.onChip(chip, java.awt.Point(chipStart - 1, y)))
        assertFalse("a press in the gap leaves the selection", labels.click(chip, java.awt.Point(bounds.x + 1, y)))
        assertSame(before, shown.outline.panel.selectedItem())
        assertTrue("the chip itself is", CodeLabels.onChip(chip, java.awt.Point(chipStart, y)))
        assertTrue(labels.click(chip, java.awt.Point(chipStart + 2, y)))
    }

    fun `test outline 43 R1 R2 a chip is wider than its text by its padding and has its kind`() {
        // outline/43-code-label-chips R1, R2
        val shown = open(history()).awaitResult()
        val editor = shown.viewer.editor2
        val chip = inlays(editor).first { (it.renderer as? CodeLabelRenderer)?.text == "moved" }
        val renderer = chip.renderer as CodeLabelRenderer
        val textWidth = editor.contentComponent.getFontMetrics(editor.colorsScheme.getFont(EditorFontType.PLAIN)).stringWidth("moved")
        assertTrue("the chip pads its text", CodeLabelRenderer.chipWidth(editor, "moved") > textWidth)
        assertEquals(CodeLabelKind.MOVE, renderer.target?.kind)
        val formatted = inlays(editor).first { (it.renderer as? CodeLabelRenderer)?.text == "formatting-only" }
        assertEquals(CodeLabelKind.QUIET, (formatted.renderer as CodeLabelRenderer).target?.kind)
    }

    fun `test outline 24 R6 R15 placing the labels again while they are removed shows each label once`() {
        // outline/24-labels-in-the-code R6, R15: disposing a label can change the visible area, whose listener places
        // the labels again while the old ones are still being removed
        val shown = open(history()).awaitResult()
        val labels = shown.outline.codeLabels
        val targets = labels.shownTargets
        val before = listOf(shown.viewer.editor1, shown.viewer.editor2).map(::labels)
        var reentered = 0
        val listener = object : InlayModel.Listener {
            override fun onRemoved(inlay: Inlay<*>) {
                if (reentered++ == 0) labels.show(targets)
            }
        }
        val disposable = Disposer.newDisposable()
        try {
            shown.viewer.editor1.inlayModel.addListener(listener, disposable)
            labels.show(targets)
        } finally {
            Disposer.dispose(disposable)
        }

        assertTrue("a label was removed", reentered > 0)
        assertEquals("each label once", before, listOf(shown.viewer.editor1, shown.viewer.editor2).map(::labels))
        assertEquals(4, labels.shown.size)
    }

    fun `test outline 24 R8 R12 the label is an inlay and leaves the text and markers alone`() {
        // outline/24-labels-in-the-code R8, R12
        val shown = open(history()).awaitResult()
        val editors = listOf(shown.viewer.editor1, shown.viewer.editor2)
        val markersOn = editors.map { editor -> editor.markupModel.allHighlighters.map { "${it.startOffset} ${it.gutterIconRenderer?.javaClass?.simpleName}" }.sorted() }
        assertEquals("the documents are unchanged", listOf(OLD, NEW), editors.map { it.document.text })
        assertTrue("labels are after-line-end inlays", editors.all { labels(it).isNotEmpty() })

        settings.labelsInCode = false
        changed()
        assertTrue(shown.outline.codeLabels.shown.isEmpty())
        assertEquals(
            "the markers are the same with the labels off",
            markersOn,
            editors.map { editor -> editor.markupModel.allHighlighters.map { "${it.startOffset} ${it.gutterIconRenderer?.javaClass?.simpleName}" }.sorted() },
        )
    }

    fun `test outline 24 R10 the refactorings view shows the same labels`() {
        // outline/24-labels-in-the-code R10
        val shown = open(history()).awaitResult()
        val before = listOf(shown.viewer.editor1, shown.viewer.editor2).map(::labels)

        shown.outline.setOutlineView(OutlineView.REFACTORINGS)
        assertEquals(before, listOf(shown.viewer.editor1, shown.viewer.editor2).map(::labels))

        shown.outline.setHidden(ChangeType.FORMATTING_ONLY, true)
        assertEquals("the change type filter applies", 2, shown.outline.codeLabels.shown.size)
        assertTrue(labels(shown.viewer.editor2).all { it.second == "moved" })
    }

    fun `test outline 24 R11 an edit removes the labels`() {
        // outline/24-labels-in-the-code R11
        val local = myFixture.addFileToProject("local/Fixture.java", NEW).virtualFile
        val shown = open(
            SimpleDiffRequest("local", DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"), DiffContents.localFile(project, local), "HEAD", "Current"),
        ).awaitResult()
        assertEquals(4, shown.outline.codeLabels.shown.size)

        WriteCommandAction.runWriteCommandAction(project) {
            shown.viewer.editor2.document.insertString(0, "// edited\n")
        }

        assertTrue("no labels until the next result", shown.outline.codeLabels.shown.isEmpty())
        assertTrue(labels(shown.viewer.editor1).isEmpty())
        assertTrue(labels(shown.viewer.editor2).isEmpty())
    }

    fun `test outline 24 R13 R14 the setting off removes the labels without comparing again`() {
        // outline/24-labels-in-the-code R13, R14
        val shown = open(history()).awaitResult()
        val result = (shown.outline.state as OutlineState.Shown).result
        val calls = LabelEngine.calls
        for (on in listOf(false, true, false)) {
            settings.labelsInCode = on
            changed()
            assertEquals(on, shown.outline.codeLabels.shown.isNotEmpty())
            assertEquals(on, labels(shown.viewer.editor2).isNotEmpty())
        }
        assertTrue("no inlay left in either editor", listOf(shown.viewer.editor1, shown.viewer.editor2).all { inlays(it).isEmpty() })
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, LabelEngine.calls)
        assertSame("the result stays", result, (shown.outline.state as OutlineState.Shown).result)
    }

    fun `test outline 58 R1 R2 the framed declaration's label names its kind until the frame leaves it`() {
        // outline/58-kind-and-reviewed-in-code-labels R1, R2
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        fun beta() = outline.codeLabels.shownTargets.single { it.newName == "beta" }
        assertTrue("changed BETA has a target with nothing to show", beta().text.isEmpty())

        outline.navigator.select(beta().path!!.find((outline.state as OutlineState.Shown).items).last())

        for ((editor, text) in listOf(shown.viewer.editor1 to OLD, shown.viewer.editor2 to NEW)) {
            assertEquals(
                "framed, BETA's header line ends with its kind",
                listOf("int alpha()" to "moved", "int beta()" to "changed", "int gamma()" to "formatting-only")
                    .map { (header, label) -> lineEnd(editor, text, header) to label }.sortedBy { it.first },
                labels(editor),
            )
        }

        outline.navigator.select(outline.codeLabels.shownTargets.single { it.newName == "alpha" }.let { it.path!!.find((outline.state as OutlineState.Shown).items).last() })
        assertFalse("the frame left BETA", labels(shown.viewer.editor2).any { it.second == "changed" })
        outline.navigator.clear()
        assertEquals(4, outline.codeLabels.shown.size)
    }

    fun `test outline 58 R3 a reviewed declaration gets a reviewed chip`() {
        // outline/58-kind-and-reviewed-in-code-labels R3
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val items = (outline.state as OutlineState.Shown).items
        val beta = outline.codeLabels.shownTargets.single { it.newName == "beta" }.path!!.find(items).last()
        outline.toggleReviewed(beta)
        PlatformTestUtil.waitWithEventsDispatching("no reviewed chip", { outline.codeLabels.shownTargets.any { it.newName == "beta" && it.reviewed } }, 10)
        val editor = shown.viewer.editor2
        val chip = inlays(editor).single { it.offset == lineEnd(editor, NEW, "int beta()") }.renderer as CodeLabelRenderer
        assertTrue(chip.target!!.reviewed)
        assertEquals("no label, only the reviewed chip", "", chip.text)
        assertEquals(CodeLabelRenderer.chipWidth(editor, CodeLabelRenderer.REVIEWED), CodeLabelRenderer.chipsWidth(editor, "", true))
        assertTrue(
            "a label and the reviewed chip are wider than both chips",
            CodeLabelRenderer.chipsWidth(editor, "moved", true) > CodeLabelRenderer.chipWidth(editor, "moved") + CodeLabelRenderer.chipWidth(editor, CodeLabelRenderer.REVIEWED),
        )
    }

    private fun changed() =
        ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()

    private fun inlays(editor: Editor) = editor.inlayModel.getAfterLineEndElementsInRange(0, editor.document.textLength)

    /** The after-line-end labels of [editor], by offset. */
    private fun labels(editor: Editor): List<Pair<Int, String>> =
        inlays(editor).mapNotNull { inlay -> (inlay.renderer as? CodeLabelRenderer)?.let { inlay.offset to it.text } }.sortedBy { it.first }

    private fun lineEnd(editor: Editor, text: String, marker: String): Int =
        editor.document.getLineEndOffset(editor.document.getLineNumber(text.indexOf(marker)))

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

    /** A moved method, a changed one and a formatting-only one, found in the documents' text. */
    private class LabelEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.codeLabels")
        override val displayName = "Code labels (test)"
        override val version = "1"
        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            fun node(marker: String, moved: Boolean = false, content: Content = Content.UNCHANGED) = ChangeNode(
                Subject.Declaration(DeclarationKind.METHOD, marker.substringAfterLast("int ").substringBefore("()"), ""),
                rangeOf(request.oldText, marker), rangeOf(request.newText, marker), Presence.MATCHED,
                moved = moved, content = content,
            )
            val alpha = node(ALPHA, moved = true)
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = listOf(alpha, node(BETA, content = Content.CHANGED), node(GAMMA, content = Content.FORMATTING_ONLY)),
                relationships = listOf(
                    Relationship(
                        setOf(RelationshipKind.MOVE),
                        listOf(RelationshipEndpoint(alpha.subject, alpha.oldRange!!)),
                        listOf(RelationshipEndpoint(alpha.subject, alpha.newRange!!)),
                        Confidence.HIGH,
                        emptyList(),
                    ),
                ),
            )
        }

        companion object {
            @Volatile var calls = 0
        }
    }

    companion object {
        /** A moved method with an annotation above its header. */
        const val ALPHA = "@Deprecated\n    int alpha()"
        const val BETA = "int beta()"

        /** A formatting-only method with a doc comment that names it and an annotation above its header. */
        const val GAMMA = "/** Formats gamma for gamma(). */\n    @Override\n    int gamma()"

        private fun java(declarations: List<Pair<Int, String>>, lastLine: Int): String = buildString {
            append("class Fixture {\n")
            for (line in 2..lastLine) {
                val declaration = declarations.firstOrNull { it.first == line }?.second
                append("    ${declaration ?: "int filler$line() { return $line; }"}\n")
            }
            append("}\n")
        }

        val OLD = java(listOf(4 to ALPHA, 10 to BETA, 16 to GAMMA), 20)
        val NEW = java(listOf(18 to ALPHA, 10 to BETA, 16 to GAMMA), 22)

        fun rangeOf(text: CharSequence, declaration: String): TextRange? {
            val start = text.indexOf(declaration).takeIf { it >= 0 } ?: return null
            return TextRange(start, start + declaration.length)
        }
    }
}
