package io.github.agadek.smartdiff.ui

import com.intellij.openapi.util.Key
import com.intellij.openapi.util.UserDataHolder

/** Which review navigation action a press at the end of a file belongs to (outline/21). */
internal enum class ReviewStep(val forward: Boolean) {
    MARK_AND_NEXT(true),
    NEXT(true),
    PREVIOUS(false),
}

/**
 * The review navigation's step into another file of the diff window (outline/21): it is put in the window's
 * `DiffContext`, which the window keeps for every file it shows, and the next file's outline takes it once.
 */
internal object ReviewAcrossFiles {

    /** A step that waits for the next file to show; [passed] counts the reviewed files passed on the way (R4, R6). */
    class Pending(val step: ReviewStep, val passed: Int, val startedAt: Long)

    private val PENDING = Key.create<Pending>("smartdiff.review.across.files")

    /** A step older than this is dropped, so a file opened much later by hand is never passed (details, 60 s). */
    const val PENDING_MILLIS = 60_000L

    /** Test seam: the clock that dates pending steps. */
    internal var clock: () -> Long = System::currentTimeMillis

    /** Whether the setting is on, under "Review navigation in the outline" (R1, R14). */
    fun enabled(): Boolean = SmartDiffSettings.getInstance().let { it.reviewNavigation && it.reviewAcrossFiles }

    /** Puts [step] in [context] and shows the next or previous file of [files] (R3, R4, R9, R10). */
    fun go(context: UserDataHolder, files: DiffWindowFiles.Steps, step: ReviewStep, passed: Int) {
        context.putUserData(PENDING, Pending(step, passed, clock()))
        files.go(step.forward)
    }

    /** Takes the pending step out of [context], or null when there is none or it is too old. */
    fun take(context: UserDataHolder): Pending? {
        val pending = context.getUserData(PENDING) ?: return null
        context.putUserData(PENDING, null)
        return pending.takeIf { clock() - it.startedAt <= PENDING_MILLIS }
    }

    /** "Passed N reviewed files" (R6). */
    fun passedText(passed: Int): String = "Passed $passed reviewed ${if (passed == 1) "file" else "files"}"

    /** The second press's hint (R2, R8). */
    fun hint(forward: Boolean): String = if (forward) NEXT_FILE_HINT else PREVIOUS_FILE_HINT

    const val NEXT_FILE_HINT = "Press again to go to the next file"
    const val PREVIOUS_FILE_HINT = "Press again to go to the previous file"
}
