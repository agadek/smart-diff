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
import com.intellij.diff.util.Side
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Opens real diffs in the SMART Diff viewer or the native one, with the one-time notices and first-use rules out of the
 * way, and restores the viewer order and the settings after each test.
 */
abstract class SmartDiffViewerTestCase : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    protected var savedOrder: List<String> = emptyList()
        private set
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

    protected fun openSmartDiff(old: String, new: String, fileName: String): FilteringDiffViewer {
        DiffSettings.getSettings().diffToolsOrder = listOf(FilteringDiffTool::class.java.canonicalName) + savedOrder
        return open(request(old, new, fileName)) as FilteringDiffViewer
    }

    /** The native side-by-side viewer of the two texts, once it has its changes. */
    protected fun openNative(old: String, new: String, fileName: String = "native.txt"): SimpleDiffViewer {
        DiffSettings.getSettings().diffToolsOrder = listOf(SimpleDiffTool::class.java.canonicalName) + savedOrder
        val viewer = open(request(old, new, fileName))
        assertFalse(viewer is FilteringDiffViewer)
        viewer as SimpleDiffViewer
        PlatformTestUtil.waitWithEventsDispatching("no changes", { viewer.diffChanges.isNotEmpty() }, 10)
        return viewer
    }

    protected fun request(old: String, new: String, fileName: String) = SimpleDiffRequest(
        fileName,
        DiffContents.vcsRevision(project, old, "/repo/$fileName"),
        DiffContents.vcsRevision(project, new, "/repo/$fileName"),
        "abc123",
        "def456",
    )

    protected fun open(request: SimpleDiffRequest): FrameDiffTool.DiffViewer {
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        return created.last { it.first === request }.second
    }

    /** The words a change highlights: a change colored by its kind keeps them apart from its fragment (outline/41 R10). */
    protected fun words(change: SimpleDiffChange) = if (change is KindDiffChange) change.words else change.fragment.innerFragments

    protected fun awaitChanges(viewer: FilteringDiffViewer, condition: (List<SimpleDiffChange>) -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching(
            { "no matching changes; they are ${viewer.diffChanges.map { "${it.getStartLine(Side.RIGHT)} words=${words(it)?.size}" }}" },
            { condition(viewer.diffChanges) },
            10,
        )
    }
}
