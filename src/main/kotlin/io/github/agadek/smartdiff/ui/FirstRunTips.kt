package io.github.agadek.smartdiff.ui

/**
 * The order of the outline's first-run tips (outline/56): the first diff shows the outline alone, the second may show the
 * notice about the SMART Diff viewer, and from the third on the key hints and the label legend's dot show too. The dot
 * waits while the viewer notice shows, so the outline has one tip at a time.
 */
internal object FirstRunTips {

    /** The count of diffs from which every tip may show; a stored state from before the order loads as this. */
    const val DONE = 3

    private val settings get() = SmartDiffSettings.getInstance()

    /** Counts one more diff with an outline, once per diff, until the order is done (R1). */
    fun diffOpened() {
        val opened = settings.firstRunDiffs
        if (opened < DONE) settings.firstRunDiffs = opened + 1
    }

    /** Whether the notice about the SMART Diff viewer may show: from the second diff on (R2). */
    fun viewerNoticeAllowed(): Boolean = settings.firstRunDiffs >= 2

    /** Whether the status line may show key hints: from the third diff on (R3). */
    fun keyHintsAllowed(): Boolean = settings.firstRunDiffs >= DONE

    /** Shows every tip and offer again, from the first diff on, in every open outline (R8). */
    fun reset() {
        settings.resetTips()
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus
            .syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Whether the label legend's dot may show: from the third diff on, and not while [viewerNoticeShown] (R3, R4). */
    fun legendDotAllowed(viewerNoticeShown: Boolean): Boolean = keyHintsAllowed() && !viewerNoticeShown
}
