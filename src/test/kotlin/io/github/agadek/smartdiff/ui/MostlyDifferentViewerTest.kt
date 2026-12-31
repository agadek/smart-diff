package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffTool
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffTool
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.diff.util.Side
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Point

/** The SMART Diff viewer's mostly different changes (outline/61). */
class MostlyDifferentViewerTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private var savedOrder: List<String> = emptyList()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        val settings = SmartDiffSettings.getInstance()
        savedSettings = settings.state
        // The one-time notices and first-use rules are under test in their own tests only.
        settings.labelLegendHintShown = true
        settings.endOfReviewPanel = false
        settings.smartDiffViewerNoticeDone = setOf(ViewerSwitch.DEFAULT_PLACE)
        settings.outlineUsed = true
        savedOrder = DiffSettings.getSettings().diffToolsOrder
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            DiffSettings.getSettings().diffToolsOrder = savedOrder
            savedSettings?.let(SmartDiffSettings.getInstance()::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    // outline/61-mostly-different-changes R2, R3, R4, R5, R6, R7, R9
    fun `test a rewritten method has no word highlights and a chip that shows them`() {
        val viewer = openSmartDiff(JAVA_OLD, JAVA_NEW, "C.java")
        OutlineController.of(viewer)?.let { outline ->
            PlatformTestUtil.waitWithEventsDispatching({ "no outline result: ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        }
        // R2, R3: with the outline's kinds, the rewritten method's change is filled and has no words.
        awaitChanges(viewer) { changes -> changes.any { it is KindDiffChange && it.getStartLine(Side.RIGHT) == 2 } }
        val rewritten = change(viewer, 2)
        assertNull(words(rewritten))
        assertFalse((rewritten as KindDiffChange).wordsOnly)
        // R7: the native change's lines and order.
        assertEquals(listOf(2, 9), viewer.diffChanges.map { it.getStartLine(Side.RIGHT) })
        assertEquals(listOf(0, 1), viewer.diffChanges.map { it.index })
        // The one-name edit in b() is not mostly different and keeps its words.
        assertFalse(words(change(viewer, 9)).isNullOrEmpty())

        // R4: one chip on each side, at the end of the change's first line.
        val chips = viewer.mostlyDifferentChipsShown
        assertEquals(2, chips.size)
        assertEquals(setOf(viewer.editor1, viewer.editor2), chips.map { it.editor }.toSet())
        assertTrue(chips.all { chipText(viewer, it) == MostlyDifferentChips.SHOW })
        assertEquals(viewer.editor2.document.getLineEndOffset(2), chips.single { it.editor === viewer.editor2 }.offset)

        // R5: a click shows the words and changes both chips' text.
        assertTrue(viewer.mostlyDifferentChipsForTest!!.click(chips.first()))
        awaitChanges(viewer) { !words(change(viewer, 2)).isNullOrEmpty() }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue(viewer.mostlyDifferentChipsShown.size == 2 && viewer.mostlyDifferentChipsShown.all { chipText(viewer, it) == MostlyDifferentChips.HIDE })
        val key = viewer.shownWordsForTest.single()

        // R6: comparing again with the same lines keeps the words shown.
        val before = change(viewer, 2)
        viewer.rediff()
        awaitChanges(viewer) { change(viewer, 2) !== before }
        assertFalse(words(change(viewer, 2)).isNullOrEmpty())

        // R5: a second click hides them again.
        viewer.toggleWords(key)
        awaitChanges(viewer) { words(change(viewer, 2)) == null }
    }

    // outline/61-mostly-different-changes R1, R3, R9
    fun `test a rewritten text without an outline has no word highlights`() {
        SmartDiffSettings.getInstance().compareLinesWithoutEngine = false
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        assertNull("plain text without an engine gets no outline", OutlineController.of(viewer))
        awaitChanges(viewer) { changes -> changes.isNotEmpty() && words(changes.single()) == null }
        assertEquals(2, viewer.mostlyDifferentChipsShown.size)
    }

    // outline/61-mostly-different-changes R12
    fun `test a chip that does not fit goes above the line`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        awaitChanges(viewer) { it.isNotEmpty() }
        PlatformTestUtil.waitWithEventsDispatching("no chips", { viewer.mostlyDifferentChipsShown.size == 2 }, 10)
        assertTrue(viewer.mostlyDifferentChipsShown.all { it.renderer is CodeLabelRenderer })
        viewer.mostlyDifferentChipsForTest!!.visibleWidth = { 1 }
        val before = viewer.mostlyDifferentChipsShown.toSet()
        viewer.rediff()
        PlatformTestUtil.waitWithEventsDispatching("the chips were not placed again", { viewer.mostlyDifferentChipsShown.size == 2 && viewer.mostlyDifferentChipsShown.none { it in before } }, 10)
        val chips = viewer.mostlyDifferentChipsShown
        assertTrue(chips.all { it.renderer is CodeLabelBlockRenderer })
        assertEquals(viewer.editor2.document.getLineStartOffset(1), chips.single { it.editor === viewer.editor2 }.offset)
        // A click on a chip above the line works as on one after it.
        assertTrue(viewer.mostlyDifferentChipsForTest!!.click(chips.first()))
        awaitChanges(viewer) { changes -> !words(changes.single()).isNullOrEmpty() }
    }

    // outline/61-mostly-different-changes R5
    fun `test a press in the gap before the chip does nothing`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        PlatformTestUtil.waitWithEventsDispatching("no chips", { viewer.mostlyDifferentChipsShown.size == 2 }, 10)
        val chip = viewer.mostlyDifferentChipsShown.single { it.editor === viewer.editor2 }
        val bounds = chip.bounds!!
        val chipStart = bounds.x + CodeLabelRenderer.gap(viewer.editor2)
        val chips = viewer.mostlyDifferentChipsForTest!!
        assertFalse("the gap is not on the chip", chips.click(chip, Point(chipStart - 1, bounds.y)))
        assertTrue(viewer.shownWordsForTest.isEmpty())
        assertTrue("the chip itself is", chips.click(chip, Point(chipStart, bounds.y)))
        awaitChanges(viewer) { changes -> !words(changes.single()).isNullOrEmpty() }
    }

    // outline/61-mostly-different-changes R6
    fun `test shown words are forgotten once the change is gone`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        PlatformTestUtil.waitWithEventsDispatching("no chips", { viewer.mostlyDifferentChipsShown.size == 2 }, 10)
        val gone = MostlyDifferentKey(40, 43, 40, 43)
        viewer.toggleWords(gone)
        PlatformTestUtil.waitWithEventsDispatching("the key of a change that is not there was kept", { gone !in viewer.shownWordsForTest }, 10)
    }

    // outline/61-mostly-different-changes R13
    fun `test the chip comes after a code label on its line and counts it`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        PlatformTestUtil.waitWithEventsDispatching("no chips", { viewer.mostlyDifferentChipsShown.size == 2 }, 10)
        val editor = viewer.editor2
        val lineEnd = editor.document.getLineEndOffset(1)
        // A code label added after the chip still comes first, closer to the text.
        val label = editor.inlayModel.addAfterLineEndElement(lineEnd, true, CodeLabelRenderer("changed"))!!
        try {
            val order = editor.inlayModel.getAfterLineEndElementsForLogicalLine(1)
            assertSame(label, order.first())
            assertTrue(order.last() in viewer.mostlyDifferentChipsShown)
            // The fit check counts the label: wide enough for the chip alone, but not for both, the chip goes above.
            val chip = viewer.mostlyDifferentChipsShown.single { it.editor === editor }
            val alone = editor.offsetToXY(lineEnd).x + chip.widthInPixels
            viewer.mostlyDifferentChipsForTest!!.visibleWidth = { alone + 1 }
            val before = viewer.mostlyDifferentChipsShown.toSet()
            viewer.rediff()
            PlatformTestUtil.waitWithEventsDispatching("the chips were not placed again", { viewer.mostlyDifferentChipsShown.size == 2 && viewer.mostlyDifferentChipsShown.none { it in before } }, 10)
            assertTrue(viewer.mostlyDifferentChipsShown.single { it.editor === editor }.renderer is CodeLabelBlockRenderer)
            // A code label's own fit check counts the chip the same way.
            assertEquals(editor.offsetToXY(lineEnd).x + label.widthInPixels, CodeLabels.lineEndX(editor, 1) { false })
        } finally {
            label.dispose()
        }
    }

    // outline/61-mostly-different-changes R8
    fun `test a faded change is never mostly different`() {
        val viewer = openSmartDiff(JAVA_OLD, JAVA_NEW, "C.java")
        val outline = OutlineController.of(viewer)!!
        PlatformTestUtil.waitWithEventsDispatching({ "no outline result: ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        awaitChanges(viewer) { changes -> changes.any { it is KindDiffChange } }
        outline.setHidden(ChangeType.CHANGED, true)
        awaitChanges(viewer) { changes -> changes.all { it.isSkipped } }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(emptyList<Any>(), viewer.mostlyDifferentChipsShown)
    }

    // outline/61-mostly-different-changes R10
    fun `test highlighting by lines has no mostly different changes`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        awaitChanges(viewer) { it.isNotEmpty() }
        val policy = viewer.textSettings.highlightPolicy
        try {
            viewer.textSettings.highlightPolicy = HighlightPolicy.BY_LINE
            viewer.rediff()
            PlatformTestUtil.waitWithEventsDispatching("the chips stayed", { viewer.mostlyDifferentChipsShown.isEmpty() }, 10)
        } finally {
            viewer.textSettings.highlightPolicy = policy
        }
    }

    // outline/61-mostly-different-changes R11
    fun `test the native viewer keeps its word highlights`() {
        DiffSettings.getSettings().diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
        val viewer = open(request(TEXT_OLD, TEXT_NEW, "notes.txt"))
        assertFalse(viewer is FilteringDiffViewer)
        viewer as SimpleDiffViewer
        PlatformTestUtil.waitWithEventsDispatching("no changes", { viewer.diffChanges.isNotEmpty() }, 10)
        assertFalse(viewer.diffChanges.single().fragment.innerFragments.isNullOrEmpty())
    }

    // outline/61-mostly-different-changes R11
    fun `test the unified viewer keeps its word highlights`() {
        DiffSettings.getSettings().diffToolsOrder = listOf(UnifiedDiffTool::class.java.canonicalName) + savedOrder
        val viewer = open(request(TEXT_OLD, TEXT_NEW, "notes.txt"))
        viewer as UnifiedDiffViewer
        PlatformTestUtil.waitWithEventsDispatching("no changes", { !viewer.diffChanges.isNullOrEmpty() }, 10)
        assertFalse(viewer.diffChanges!!.single().lineFragment.innerFragments.isNullOrEmpty())
    }

    private fun chipText(viewer: FilteringDiffViewer, chip: Inlay<*>) = viewer.mostlyDifferentChipsForTest!!.textOf(chip)

    private fun openSmartDiff(old: String, new: String, fileName: String): FilteringDiffViewer {
        DiffSettings.getSettings().diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
        return open(request(old, new, fileName)) as FilteringDiffViewer
    }

    private fun request(old: String, new: String, fileName: String) = SimpleDiffRequest(
        fileName,
        DiffContents.vcsRevision(project, old, "/repo/$fileName"),
        DiffContents.vcsRevision(project, new, "/repo/$fileName"),
        "abc123",
        "def456",
    )

    private fun open(request: SimpleDiffRequest): FrameDiffTool.DiffViewer {
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        return created.last { it.first === request }.second
    }

    private fun change(viewer: FilteringDiffViewer, newLine: Int): SimpleDiffChange =
        viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == newLine }

    /** The words a change highlights: a change colored by its kind keeps them apart from its fragment (outline/41 R10). */
    private fun words(change: SimpleDiffChange) = if (change is KindDiffChange) change.words else change.fragment.innerFragments

    private fun awaitChanges(viewer: FilteringDiffViewer, condition: (List<SimpleDiffChange>) -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "no matching changes; they are ${viewer.diffChanges.map { "${it.getStartLine(Side.RIGHT)} words=${words(it)?.size}" }}" },
            { condition(viewer.diffChanges) },
            10,
        )
    }

    private companion object {
        val JAVA_OLD = """
            class C {
                void a() {
                    alphaBravoCharlie();
                    deltaEchoFoxtrot();
                    golfHotelIndia();
                }

                void b() {
                    first();
                    secondCallHere();
                    third();
                }
            }
        """.trimIndent() + "\n"

        val JAVA_NEW = """
            class C {
                void a() {
                    julietKiloLima();
                    mikeNovemberOscar();
                    papaQuebecRomeo();
                }

                void b() {
                    first();
                    otherCallThere();
                    third();
                }
            }
        """.trimIndent() + "\n"

        val TEXT_OLD = "Title\nalpha bravo charlie\ndelta echo foxtrot\ngolf hotel india\nEnd\n"
        val TEXT_NEW = "Title\njuliet kilo lima\nmike november oscar\npapa quebec romeo\nEnd\n"
    }
}
