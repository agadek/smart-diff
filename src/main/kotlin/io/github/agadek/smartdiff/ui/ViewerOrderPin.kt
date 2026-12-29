package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffManagerEx
import com.intellij.diff.impl.DiffSettingsHolder
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.util.DiffPlaces
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * Keeps the SMART Diff viewer's rank in each kind of diff window's viewer order (outline/59). A kind of window tries the
 * viewers its saved order lists first, then the others in registration order, where plugin viewers come before the
 * IDE's own. So the SMART Diff viewer opens where the order leaves it out, and only until another plugin lists the
 * IDE's side-by-side viewer there. Writing the order out in full, as the window itself does when the reviewer picks a
 * viewer, keeps what every file opens with and the SMART Diff viewer's place in it.
 */
internal object ViewerOrderPin {

    private val LOG = logger<ViewerOrderPin>()

    /** Kinds of diff window that show file diffs, pinned even before they are first opened (outline/59 R1). */
    val KNOWN_PLACES = listOf(
        DiffPlaces.DEFAULT,
        DiffPlaces.CHANGES_VIEW,
        DiffPlaces.COMMIT_DIALOG,
        DiffPlaces.VCS_LOG_VIEW,
        DiffPlaces.VCS_FILE_HISTORY_VIEW,
        DiffPlaces.SHELVE_VIEW,
        DiffPlaces.BLANK,
        DiffPlaces.EXTERNAL,
    )

    private val TOOL = FilteringDiffTool::class.java.canonicalName

    /** Pins every known kind of diff window and every kind with a saved order; a failure changes nothing (R5). */
    fun pinAll() {
        try {
            val places = KNOWN_PLACES.toMutableSet()
            ApplicationManager.getApplication().getService(DiffSettingsHolder::class.java)?.state?.PLACES_MAP?.keys?.let(places::addAll)
            val registered = DiffManagerEx.getInstance().diffTools.map { it.javaClass.canonicalName }
            for (place in places) {
                val settings = DiffSettings.getSettings(place)
                pinned(settings.diffToolsOrder, registered)?.let { settings.diffToolsOrder = it }
            }
        } catch (e: RuntimeException) {
            LOG.warn("The SMART Diff viewer's place in the viewer order could not be kept (outline/59)", e)
        }
    }

    /**
     * The order to save for a kind of window whose saved order is [saved], with [registered] the class names of every
     * viewer in registration order; null leaves it as it is: when [saved] lists the SMART Diff viewer (R3), or the
     * viewer is not registered. The window tries the listed viewers that are registered, then the others in
     * registration order, as `DiffRequestProcessor.getToolOrderFromSettings` does, so appending the unlisted ones keeps
     * that order (R2). A listed viewer that is not registered, such as one of a disabled plugin, keeps its place.
     */
    fun pinned(saved: List<String>, registered: List<String>): List<String>? {
        if (TOOL in saved || TOOL !in registered) return null
        return saved + registered.filter { it !in saved }
    }
}

/** Pins the viewer order when a project opens; it changes nothing after the first time (outline/59 R1, R3). */
internal class ViewerOrderPinStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        ApplicationManager.getApplication().invokeLater { ViewerOrderPin.pinAll() }
    }
}
