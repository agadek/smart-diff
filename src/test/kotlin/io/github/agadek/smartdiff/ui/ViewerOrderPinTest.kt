package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffManagerEx
import com.intellij.diff.DiffTool
import com.intellij.diff.impl.DiffRequestProcessor
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.tools.fragmented.UnifiedDiffTool
import com.intellij.diff.tools.simple.SimpleDiffTool
import com.intellij.diff.util.DiffPlaces
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class ViewerOrderPinTest : BasePlatformTestCase() {

    private val smartDiff = FilteringDiffTool::class.java.canonicalName
    private val simple = SimpleDiffTool::class.java.canonicalName
    private val unified = UnifiedDiffTool::class.java.canonicalName

    /** Another plugin's viewer that shows only its own files, such as Markdown Review's rendered viewer. */
    private val rendered = "com.example.RenderedDiffTool"
    private val registered = listOf(rendered, smartDiff, simple, unified)

    private lateinit var savedOrders: Map<String, List<String>>

    override fun setUp() {
        super.setUp()
        savedOrders = ViewerOrderPin.KNOWN_PLACES.associateWith { DiffSettings.getSettings(it).diffToolsOrder }
    }

    override fun tearDown() {
        try {
            savedOrders.forEach { (place, order) -> DiffSettings.getSettings(place).diffToolsOrder = order }
        } finally {
            super.tearDown()
        }
    }

    private fun effectiveOrder(place: String): List<DiffTool> =
        DiffRequestProcessor.getToolOrderFromSettings(DiffSettings.getSettings(place), DiffManagerEx.getInstance().diffTools)

    fun `test an order that leaves the SMART Diff viewer out is written in full`() {
        // outline/59 R1, R2
        assertEquals(registered, ViewerOrderPin.pinned(emptyList(), registered))
        assertEquals(listOf(rendered, smartDiff, simple, unified), ViewerOrderPin.pinned(listOf(rendered), registered))
        assertEquals(listOf(simple, rendered, smartDiff, unified), ViewerOrderPin.pinned(listOf(simple), registered))
    }

    fun `test a listed viewer of a plugin that is not loaded keeps its place`() {
        // outline/59 R2
        assertEquals(listOf("com.example.Gone", unified, rendered, smartDiff, simple), ViewerOrderPin.pinned(listOf("com.example.Gone", unified), registered))
    }

    fun `test an order that lists the SMART Diff viewer is left alone`() {
        // outline/59 R3
        assertNull(ViewerOrderPin.pinned(listOf(simple, smartDiff), registered))
        assertNull(ViewerOrderPin.pinned(listOf(smartDiff), registered))
        assertNull(ViewerOrderPin.pinned(emptyList(), listOf(simple, unified)))
    }

    fun `test listing the IDE's viewer first after the pin keeps code diffs in the SMART Diff viewer`() {
        // outline/59 R4: what Markdown Review 1.6.0 does for "Default viewer = Text": the IDE's side-by-side viewer
        // first unless the order already lists a text viewer, its own viewers last.
        val pinned = ViewerOrderPin.pinned(listOf(rendered), registered)!!
        val rest = pinned - rendered
        val text = (if (rest.any { it == simple || it == unified }) rest else listOf(simple) + rest) + rendered
        assertEquals(smartDiff, text.first { it == smartDiff || it == simple || it == unified })
    }

    fun `test pinning keeps what every known kind of diff window opens with`() {
        // outline/59 R1, R2, R3
        DiffSettings.getSettings(DiffPlaces.COMMIT_DIALOG).diffToolsOrder = emptyList()
        DiffSettings.getSettings(DiffPlaces.VCS_LOG_VIEW).diffToolsOrder = listOf(simple, unified)
        val before = ViewerOrderPin.KNOWN_PLACES.associateWith { effectiveOrder(it) }

        ViewerOrderPin.pinAll()

        for (place in ViewerOrderPin.KNOWN_PLACES) {
            assertEquals(place, before[place], effectiveOrder(place))
            assertTrue(place, smartDiff in DiffSettings.getSettings(place).diffToolsOrder)
        }
        val pinnedOnce = ViewerOrderPin.KNOWN_PLACES.associateWith { DiffSettings.getSettings(it).diffToolsOrder }
        ViewerOrderPin.pinAll()
        assertEquals(pinnedOnce, ViewerOrderPin.KNOWN_PLACES.associateWith { DiffSettings.getSettings(it).diffToolsOrder })
    }
}
