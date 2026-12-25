package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** The order of the first-run tips and the link that brings them back (outline/56). */
class FirstRunTipsTest : BasePlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private var saved: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        saved = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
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

    fun `test outline 56 R1 R2 R3 one tip more with each of the first diffs`() {
        // outline/56-first-run-tips R1, R2, R3
        settings.firstRunDiffs = 0
        FirstRunTips.diffOpened()
        assertFalse("the first diff shows the outline alone", FirstRunTips.viewerNoticeAllowed())
        assertFalse(FirstRunTips.keyHintsAllowed())
        assertFalse(FirstRunTips.legendDotAllowed(viewerNoticeShown = false))

        FirstRunTips.diffOpened()
        assertTrue("the second diff may show the viewer notice", FirstRunTips.viewerNoticeAllowed())
        assertFalse(FirstRunTips.keyHintsAllowed())

        FirstRunTips.diffOpened()
        assertTrue(FirstRunTips.keyHintsAllowed())
        assertTrue(FirstRunTips.legendDotAllowed(viewerNoticeShown = false))
        FirstRunTips.diffOpened()
        assertEquals("the count stops once the order is done", FirstRunTips.DONE, settings.firstRunDiffs)
    }

    fun `test outline 56 R4 the legend's dot waits while the viewer notice shows`() {
        assertFalse(FirstRunTips.legendDotAllowed(viewerNoticeShown = true))
        assertTrue(FirstRunTips.legendDotAllowed(viewerNoticeShown = false))
    }

    fun `test outline 56 R6 a stored state from before the order has every tip`() {
        // outline/56-first-run-tips R6
        assertEquals(FirstRunTips.SETTLED, SmartDiffSettings.SettingsState().firstRunDiffs)
        assertTrue(FirstRunTips.viewerNoticeAllowed() && FirstRunTips.keyHintsAllowed())
        FirstRunTips.diffOpened()
        assertEquals("a settled state is not counted", FirstRunTips.SETTLED, settings.firstRunDiffs)
    }

    fun `test outline 56 R1 R6 every count is saved, the finished one too`() {
        // outline/56-first-run-tips R1, R6: the platform leaves default values out of the stored state.
        fun stored(count: Int): Boolean {
            val state = SmartDiffSettings.SettingsState().apply { firstRunDiffs = count }
            val element = com.intellij.util.xmlb.XmlSerializer.serialize(state, com.intellij.util.xmlb.SkipDefaultsSerializationFilter())
            return com.intellij.openapi.util.JDOMUtil.write(element).contains("firstRunDiffs")
        }
        for (count in 0..FirstRunTips.DONE) assertTrue("count $count is saved", stored(count))
        assertFalse(stored(FirstRunTips.SETTLED))
    }

    fun `test outline 56 R8 Reset tips and notices brings every tip and offer back`() {
        // outline/56-first-run-tips R8
        settings.firstRunDiffs = 1
        settings.labelLegendHintShown = true
        settings.smartDiffViewerNoticeDone = setOf("Git log")
        settings.tickViewedFilesAnswered = true
        var told = 0
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
            .subscribe(SmartDiffSettings.CHANGED, SmartDiffSettings.Listener { told++ })
        FirstRunTips.reset()
        assertFalse(settings.labelLegendHintShown)
        assertEquals(emptySet<String>(), settings.smartDiffViewerNoticeDone)
        assertFalse(settings.tickViewedFilesAnswered)
        assertTrue("the key hints and the dot show at once", FirstRunTips.keyHintsAllowed() && FirstRunTips.legendDotAllowed(viewerNoticeShown = false))
        assertTrue("the viewer notice may show at once", FirstRunTips.viewerNoticeAllowed())
        assertTrue("open outlines are told", told > 0)
    }
}
