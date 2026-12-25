package io.github.agadek.smartdiff.ui

/**
 * The order of the outline's first-run tips (outline/56): the first diff shows the outline alone, the second may show the
 * notice about the SMART Diff viewer, and from the third on the key hints and the label legend's dot show too. The dot
 * waits while the viewer notice shows, so the outline has one tip at a time.
 */
internal object FirstRunTips {

    /** The count of diffs from which every tip may show. */
    const val DONE = 3

    /**
     * The stored count's default, which a state from before the order loads as (R6): every tip shows. It differs from
     * every count, so a count is saved even when nothing else is.
     */
    const val SETTLED = -1

    private val settings get() = SmartDiffSettings.getInstance()

    /** The diffs counted so far, with a settled state as done. */
    private val opened: Int get() = settings.firstRunDiffs.let { if (it < 0) DONE else it }

    /** Counts one more diff with an outline, once per diff, until the order is done (R1). */
    fun diffOpened() {
        val count = settings.firstRunDiffs
        if (count in 0 until DONE) settings.firstRunDiffs = count + 1
    }

    /** Whether the notice about the SMART Diff viewer may show: from the second diff on (R2). */
    fun viewerNoticeAllowed(): Boolean = opened >= 2

    /** Whether the status line may show key hints: from the third diff on (R3). */
    fun keyHintsAllowed(): Boolean = opened >= DONE

    /** Shows every tip and offer again, all at once, in every open outline (R8). */
    fun reset() {
        settings.resetTips()
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus
            .syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
    }

    /** Whether the label legend's dot may show: from the third diff on, and not while [viewerNoticeShown] (R3, R4). */
    fun legendDotAllowed(viewerNoticeShown: Boolean): Boolean = keyHintsAllowed() && !viewerNoticeShown
}
