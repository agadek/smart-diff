package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.tools.simple.SimpleDiffTool
import com.intellij.diff.tools.simple.SimpleDiffViewer
import com.intellij.diff.tools.util.base.HighlightPolicy
import com.intellij.diff.util.Side
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The SMART Diff viewer's joined word highlights (outline/62). */
class JoinedWordsViewerTest : BasePlatformTestCase() {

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
        // Plain text without an engine then gets no outline: the native highlights are joined (R4).
        settings.compareLinesWithoutEngine = false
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

    // outline/62-joined-word-highlights R4, R6, R8
    fun `test the native highlights are joined in the SMART Diff viewer only`() {
        val native = openNative(TEXT_OLD, TEXT_NEW)
        val nativeChange = native.diffChanges.single()
        val nativeWords = nativeChange.fragment.innerFragments!!

        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        assertNull(OutlineController.of(viewer))
        awaitChanges(viewer) { it.size == 1 && words(it.single()) != null }
        val change = viewer.diffChanges.single()
        // R4: exactly the native highlights, joined.
        val expected = JoinedWords.join(nativeChange.fragment, TEXT_OLD, TEXT_NEW)!!
        assertTrue("the native diff splits the edit into more highlights", expected.size < nativeWords.size)
        assertEquals(expected.map(::spans), words(change)!!.map(::spans))
        // R6: the same lines and order.
        assertEquals(nativeChange.getStartLine(Side.LEFT) to nativeChange.getStartLine(Side.RIGHT), change.getStartLine(Side.LEFT) to change.getStartLine(Side.RIGHT))
        // R8: the native viewer keeps its own.
        assertEquals(nativeWords.map(::spans), native.diffChanges.single().fragment.innerFragments!!.map(::spans))
    }

    // outline/62-joined-word-highlights R4
    fun `test changed runs are joined with the outline`() {
        val viewer = openSmartDiff(JAVA_OLD, JAVA_NEW, "C.java")
        val outline = OutlineController.of(viewer)!!
        PlatformTestUtil.waitWithEventsDispatching({ "no outline result: ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        awaitChanges(viewer) { changes -> changes.any { it is KindDiffChange } && !viewer.changedRuns.isEmpty }
        // `key`, `value` and `key` to `k`, `v` and `k`: one highlight over the commas on each side.
        val change = viewer.diffChanges.single { it.getStartLine(Side.RIGHT) == 2 }
        val start1 = change.fragment.startOffset1
        val start2 = change.fragment.startOffset2
        val run = words(change)!!.first()
        assertEquals("key, value, key", JAVA_OLD.substring(start1 + run.startOffset1, start1 + run.endOffset1))
        assertEquals("k, v, k", JAVA_NEW.substring(start2 + run.startOffset2, start2 + run.endOffset2))
    }

    // outline/62-joined-word-highlights R5
    fun `test a change is mostly different by its highlights before joining`() {
        // Each line: 10 of 18 characters changed (56%); joined over ` b `, 11 of 18 (61%).
        val old = "Title\n" + "aaaaa b ccccc ddddddd\n".repeat(3) + "End\n"
        val new = "Title\n" + "xxxxx b yyyyy ddddddd\n".repeat(3) + "End\n"
        val viewer = openSmartDiff(old, new, "letters.txt")
        awaitChanges(viewer) { it.size == 1 }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertFalse(words(viewer.diffChanges.single()).isNullOrEmpty())
        assertEquals(emptyList<Any>(), viewer.mostlyDifferentChipsShown)
    }

    // outline/62-joined-word-highlights R7
    fun `test highlighting by lines joins nothing`() {
        val viewer = openSmartDiff(TEXT_OLD, TEXT_NEW, "notes.txt")
        awaitChanges(viewer) { it.isNotEmpty() }
        val policy = viewer.textSettings.highlightPolicy
        try {
            viewer.textSettings.highlightPolicy = HighlightPolicy.BY_LINE
            viewer.rediff()
            awaitChanges(viewer) { changes -> changes.size == 1 && words(changes.single()) == null }
        } finally {
            viewer.textSettings.highlightPolicy = policy
        }
    }

    private fun spans(f: com.intellij.diff.fragments.DiffFragment) = listOf(f.startOffset1, f.endOffset1, f.startOffset2, f.endOffset2)

    private fun openNative(old: String, new: String): SimpleDiffViewer {
        DiffSettings.getSettings().diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
        val viewer = open(request(old, new, "native.txt"))
        assertFalse(viewer is FilteringDiffViewer)
        viewer as SimpleDiffViewer
        PlatformTestUtil.waitWithEventsDispatching("no changes", { viewer.diffChanges.isNotEmpty() }, 10)
        return viewer
    }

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
        // The native word diff already spans unchanged punctuation between changed words, but stops at an unchanged
        // word: `item` and `items` are two highlights that ` in ` separates.
        val TEXT_OLD = "Title\nfor item in items\nEnd\n"
        val TEXT_NEW = "Title\nfor entry in entries\nEnd\n"

        val JAVA_OLD = """
            class C {
                void a() {
                    use(key, value, key.strip());
                }
            }
        """.trimIndent() + "\n"

        val JAVA_NEW = """
            class C {
                void a() {
                    use(k, v, k.strip());
                }
            }
        """.trimIndent() + "\n"
    }
}
