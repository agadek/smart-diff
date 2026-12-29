package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffManagerEx
import com.intellij.diff.impl.DiffSettingsHolder
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.util.DiffPlaces
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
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

    /**
     * Pins every known kind of diff window and every kind with a saved order. A failure, also a platform build in which
     * the `impl` settings API changed (a [LinkageError]), changes nothing (R5).
     */
    fun pinAll() {
        try {
            val places = KNOWN_PLACES.toMutableSet()
            places += service<DiffSettingsHolder>().state.PLACES_MAP.keys
            val registered = DiffManagerEx.getInstance().diffTools.map { it.javaClass.canonicalName }
            for (place in places) {
                val settings = DiffSettings.getSettings(place)
                pinned(settings.diffToolsOrder, registered)?.let { settings.diffToolsOrder = it }
            }
        } catch (e: RuntimeException) {
            LOG.warn("The SMART Diff viewer's place in the viewer order could not be kept (outline/59)", e)
        } catch (e: LinkageError) {
            LOG.warn("The SMART Diff viewer's place in the viewer order could not be kept (outline/59)", e)
        }
    }

    /**
     * The order to save for a kind of window whose saved order is [saved], with [registered] the class names of every
     * viewer in registration order; null leaves it as it is. The window tries the listed viewers that are registered,
     * then the others in registration order, as `DiffRequestProcessor.getToolOrderFromSettings` does.
     *
     * - The SMART Diff viewer unlisted: the unlisted viewers are appended in registration order, which keeps the order
     *   the window tries them in (R1, R2).
     * - The SMART Diff viewer listed: a viewer the order leaves out was registered after it was saved, such as one of a
     *   plugin installed since. It goes just before the first listed viewer registered after it, or last if there is
     *   none, where it would be tried had the order never been saved; listed viewers do not move (R3, R6).
     *
     * A listed viewer that is not registered, such as one of a disabled plugin, keeps its place.
     */
    fun pinned(saved: List<String>, registered: List<String>): List<String>? {
        if (TOOL !in registered) return null
        val missing = registered.filter { it !in saved }
        if (missing.isEmpty()) return null
        if (TOOL !in saved) return saved + missing
        val order = saved.toMutableList()
        for (tool in missing) {
            val later = registered.subList(registered.indexOf(tool) + 1, registered.size).toSet()
            val at = order.indexOfFirst { it in later }
            if (at == -1) order += tool else order.add(at, tool)
        }
        return order
    }
}

/** Pins the viewer order when a project opens (outline/59 R1, R6). */
internal class ViewerOrderPinStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        ApplicationManager.getApplication().invokeLater { ViewerOrderPin.pinAll() }
    }
}
