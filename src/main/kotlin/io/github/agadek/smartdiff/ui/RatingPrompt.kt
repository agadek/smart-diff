package io.github.agadek.smartdiff.ui

import com.intellij.ide.BrowserUtil
import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import java.security.MessageDigest
import java.time.LocalDate

/**
 * The one notification that asks for a rating on JetBrains Marketplace once SMART Diff is in use (settings/06), and the
 * settings link to the same page (R8). Everything it counts stays in the IDE's settings (R9). It shares one "last asked"
 * day with Markdown Review, so the two plugins together ask at most once in [SHARED_GAP_DAYS] days (R11).
 */
internal object RatingPrompt {

    const val GROUP = "SMART Diff Rating"
    const val TITLE = "Rate SMART Diff"
    const val TEXT = "If SMART Diff helps your reviews, a rating or a review on JetBrains Marketplace helps other developers find it."
    const val RATE = "Rate"
    const val LATER = "Later"
    const val NEVER = "Don't ask again"
    const val SETTINGS_LINK = "Rate SMART Diff on JetBrains Marketplace"
    const val SETTINGS_LINK_HELP = "Opens the plugin's reviews page in your browser."

    /** SMART Diff's reviews page on JetBrains Marketplace (R4). */
    const val REVIEWS_URL = "https://plugins.jetbrains.com/plugin/36327-smart-diff/reviews"

    /** Starts the file part of a change key for a mark kept only in an outline or a review tree, not in [ReviewedMarks] (R1). */
    const val LOCAL_KEY_PREFIX = "local:"

    /** Reviewed changes before the first ask (R2). */
    const val CHANGES = 20

    /** Different days with a reviewed change before the first ask (R2). */
    const val DAYS = 3

    /** Days after a showing before the next one (R6). */
    const val LATER_DAYS = 30

    /** Days after a rating request from SMART Diff or Markdown Review before either asks again (R11). */
    const val SHARED_GAP_DAYS = 30

    /**
     * The application property, read and written by SMART Diff and Markdown Review alike, that holds the local epoch day
     * of the last rating request from either (R11). Neither plugin depends on the other: each finds it by this name.
     */
    const val SHARED_LAST_ASKED_KEY = "agadek.plugins.lastRatingRequestDay"

    /** Showings in all (R7). */
    const val MAX_ASKS = 3

    /** Today as an epoch day in the local time zone; replaced by the tests. */
    internal var today: () -> Long = { LocalDate.now().toEpochDay() }

    /** Opens a link in the browser; replaced by the tests. */
    internal var browse: (String) -> Unit = { BrowserUtil.browse(it) }

    /** Shows the notification; replaced by the tests. */
    internal var show: (Project?, Notification) -> Unit = { project, notification -> notification.notify(project) }

    /** Whether unit-test mode counts; only the rating tests turn it on, so no other test shows the notification. */
    internal var countInTests = false

    /** Whether the notification has shown in this IDE session (R7). */
    @Volatile
    internal var shownThisSession = false

    private val state get() = RatingPromptState.getInstance()

    /**
     * Counts the changes of [keys], each a [changeKey] of a change newly marked reviewed today, and asks when it is time
     * (R1, R2, R6, R7). A change counts once, however often it is unmarked and marked again.
     */
    fun reviewed(project: Project?, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val application = ApplicationManager.getApplication() ?: return
        if (application.isUnitTestMode && !countInTests) return
        val stored = state
        if (stored.done) return
        val today = today()
        stored.record(keys, today, CHANGES, DAYS)
        if (!due(today)) return
        application.invokeLater {
            if (project != null && project.isDisposed) return@invokeLater
            // Checked again here, so two queued calls cannot both show it, and a closed project uses up no ask (R7).
            val day = today()
            if (!due(day)) return@invokeLater
            shownThisSession = true
            state.asked(day + LATER_DAYS)
            recordSharedRequest(day)
            show(project, notification())
        }
    }

    /**
     * A change's key as stored for R1: a short hash of its file, path and fingerprint, so the stored state names no file
     * or declaration (R9).
     */
    fun changeKey(fileKey: String, path: String, fingerprint: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$fileKey\n$path\n$fingerprint".toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * The keys of the [marks] in [state] that newly mark a change reviewed in the file [fileKey], against the marks it has
     * now, [existing]; none for another state (R1). Every place that stores a reviewed mark, in [ReviewedMarks] or only in
     * an outline or a review tree, passes them to [reviewed].
     */
    fun newlyReviewed(fileKey: String, existing: List<ReviewedMark>, marks: List<ReviewedMark>, state: String): List<String> {
        if (state != ReviewedMark.REVIEWED) return emptyList()
        return marks.filter { mark -> existing.none { it.path == mark.path && it.fingerprint == mark.fingerprint && it.isReviewed } }
            .map { changeKey(fileKey, it.path, it.fingerprint) }
            .distinct()
    }

    /** Whether the notification may show on [day] (R2, R6, R7, R11). */
    internal fun due(day: Long): Boolean {
        val stored = state
        return !stored.done && !shownThisSession && stored.askedTimes < MAX_ASKS &&
            stored.reviewedChanges >= CHANGES && stored.days >= DAYS && day >= stored.askAfterDay && sharedGapPassed(day)
    }

    /**
     * Whether [SHARED_GAP_DAYS] have passed since the last rating request from either plugin, or there was none (R11). A day
     * after [day], left by a clock that was set back, counts as none.
     */
    private fun sharedGapPassed(day: Long): Boolean {
        val last = PropertiesComponent.getInstance().getValue(SHARED_LAST_ASKED_KEY)?.toLongOrNull() ?: return true
        return last > day || day - last >= SHARED_GAP_DAYS
    }

    /** Records a rating request on [day] for both plugins (R11). */
    private fun recordSharedRequest(day: Long) {
        PropertiesComponent.getInstance().setValue(SHARED_LAST_ASKED_KEY, day.toString())
    }

    /** The notification with its three actions (R2 to R6). */
    internal fun notification(): Notification =
        NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification(TITLE, TEXT, NotificationType.INFORMATION)
            .addAction(NotificationAction.createSimpleExpiring(RATE) { rate() })
            .addAction(NotificationAction.createSimpleExpiring(LATER) {})
            .addAction(NotificationAction.createSimpleExpiring(NEVER) { state.done = true })

    /** Opens the reviews page and asks no more (R4, R8). */
    fun rate() {
        state.done = true
        browse(REVIEWS_URL)
    }
}

/** What the rating notification counts and remembers, apart from the settings so "Reset tips" keeps it (settings/06 R9, R10). */
@Service(Service.Level.APP)
@State(name = "SmartDiffRatingPrompt", storages = [Storage("smartdiff.xml")])
class RatingPromptState : PersistentStateComponent<RatingPromptState.Stored> {

    class Stored {
        /** The changes counted for R1, as [RatingPrompt.changeKey] hashes, at most as many as the threshold (R1, R9). */
        var changeKeys: MutableSet<String> = LinkedHashSet()

        /** The epoch days with a reviewed change, at most as many as the threshold (R1). */
        var reviewDays: MutableSet<String> = LinkedHashSet()

        /** The first epoch day the notification may show again (R6). */
        var askAfterDay: Long = 0

        /** How many times the notification has shown (R7). */
        var asked: Int = 0

        /** Whether "Rate", the settings link or "Don't ask again" ended it (R4, R5, R8). */
        var done: Boolean = false

        /** The days [askAfterDay] was set after a showing with; 0 in a state saved before this field, when it was 14 (R6). */
        var laterDays: Int = 0
    }

    /** Read and changed only under this object's lock. */
    private var current = Stored()

    /** How many different changes were marked reviewed, up to the threshold (R1). */
    val reviewedChanges: Int get() = synchronized(this) { current.changeKeys.size }

    val days: Int get() = synchronized(this) { current.reviewDays.size }
    val askAfterDay: Long get() = synchronized(this) { current.askAfterDay }
    val askedTimes: Int get() = synchronized(this) { current.asked }

    var done: Boolean
        get() = synchronized(this) { current.done }
        set(value) = synchronized(this) { current.done = value }

    /** Adds the changes of [keys], marked reviewed on [day], keeping at most [maxChanges] changes and [maxDays] days (R1). */
    fun record(keys: Collection<String>, day: Long, maxChanges: Int, maxDays: Int) = synchronized(this) {
        for (key in keys) if (current.changeKeys.size < maxChanges) current.changeKeys += key
        if (current.reviewDays.size < maxDays) current.reviewDays += day.toString()
    }

    /** Records one showing, after which the next waits until [nextDay] (R6, R7). */
    fun asked(nextDay: Long) = synchronized(this) {
        current.asked += 1
        current.askAfterDay = nextDay
        current.laterDays = RatingPrompt.LATER_DAYS
    }

    override fun getState(): Stored = synchronized(this) { current }

    override fun loadState(state: Stored) = synchronized(this) {
        // A showing saved before "Later" waited 30 days still waits 30 days from that showing (R6).
        if (state.asked > 0 && state.laterDays == 0) state.askAfterDay += RatingPrompt.LATER_DAYS - LEGACY_LATER_DAYS
        state.laterDays = RatingPrompt.LATER_DAYS
        current = state
    }

    companion object {
        /** The days "Later" waited in a state saved before [Stored.laterDays] (R6). */
        private const val LEGACY_LATER_DAYS = 14

        fun getInstance(): RatingPromptState = service()
    }
}
