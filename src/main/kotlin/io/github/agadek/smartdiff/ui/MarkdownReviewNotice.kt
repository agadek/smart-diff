package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.util.DiffNotificationProvider
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.util.DiffUtil
import com.intellij.ide.BrowserUtil
import com.intellij.ide.plugins.PluginManagerConfigurableService
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.PluginId
import com.intellij.ui.EditorNotificationPanel
import java.util.Collections
import java.util.WeakHashMap
import javax.swing.JComponent

/**
 * The notice above a Markdown file's diff that names Markdown Review, a plugin by the same author that shows the change
 * rendered, or says that it is installed but turned off (languages/21). It is a notification provider on the request,
 * which every text viewer reads when it is initialised, so it shows in each viewer of the diff window whether the
 * outline is on or not (R6).
 */
internal object MarkdownReviewNotice : DiffNotificationProvider {

    const val NAME = "smartdiff.markdownReview.notice"
    const val TEXT = "Reviewing Markdown? Markdown Review, a plugin by the author of SMART Diff, shows this change rendered."
    const val VIEW = "View plugin"
    const val DISMISS = "Don't show again"

    const val OFF_NAME = "smartdiff.markdownReview.offNotice"
    const val OFF_TEXT = "Markdown Review is installed but turned off, so this change shows as text."
    const val TURN_ON = "Turn it on"

    /** The two notices: pointing to the plugin (R1) and saying it is turned off (R10). */
    enum class Kind(val panelName: String) { GET(NAME), OFF(OFF_NAME) }

    /** Markdown Review's id in its plugin.xml (R5). */
    const val PLUGIN_ID = "pl.mdreview.markdown-review"

    /** Markdown Review's JetBrains Marketplace page (R3). */
    const val MARKETPLACE_URL = "https://plugins.jetbrains.com/plugin/35246-markdown-review"


    /** Whether Markdown Review is installed, enabled or not; replaced by the tests (R5). */
    internal var installed: () -> Boolean = { PluginManagerCore.isPluginInstalled(PluginId.getId(PLUGIN_ID)) }

    /** Whether Markdown Review is turned off; asked only once it is installed; replaced by the tests (R10, R13). */
    internal var disabled: () -> Boolean = { PluginManagerCore.isDisabled(PluginId.getId(PLUGIN_ID)) }

    /** Opens the Plugins settings with Markdown Review selected and ticked on; replaced by the tests (R11). */
    internal var turnOn: () -> Unit = {
        PluginManagerConfigurableService.getInstance().showPluginConfigurableAndEnable(null, PLUGIN_ID)
    }

    /** Opens a link in the browser; replaced by the tests (R3). */
    internal var browse: (String) -> Unit = { BrowserUtil.browse(it) }

    /** The notices shown now, so "Don't show again" can take them away (R4, R12); read and written on the UI thread only. */
    private val shown: MutableSet<EditorNotificationPanel> = Collections.newSetFromMap(WeakHashMap())

    /** Adds the notice to a request of a Markdown file, once, before its viewer builds its notifications (R1, R7). */
    fun attach(request: DiffRequest) {
        if (wanted() == null || !isMarkdown(request)) return
        if (this in request.getUserData(DiffUserDataKeys.NOTIFICATION_PROVIDERS).orEmpty()) return
        DiffUtil.addNotification(this, request)
    }

    /** The notice to show now, if any, from the plugin's state and the stored choices (R4, R5, R10, R12, R13). */
    fun wanted(): Kind? {
        val state = MarkdownReviewNoticeState.getInstance()
        return when {
            !installed() -> Kind.GET.takeUnless { state.dismissed }
            disabled() -> Kind.OFF.takeUnless { state.offDismissed }
            else -> null
        }
    }

    override fun createNotification(viewer: FrameDiffTool.DiffViewer?): JComponent? {
        val kind = wanted() ?: return null
        val panel = EditorNotificationPanel(EditorNotificationPanel.Status.Info)
        panel.name = kind.panelName
        when (kind) {
            Kind.GET -> {
                panel.text = TEXT
                panel.createActionLabel(VIEW) { browse(MARKETPLACE_URL) }
            }
            Kind.OFF -> {
                panel.text = OFF_TEXT
                panel.createActionLabel(TURN_ON) { turnOn() }
            }
        }
        panel.createActionLabel(DISMISS) { dismiss(kind) }
        shown += panel
        return panel
    }

    /** Stores the choice for [kind] and hides every shown notice of that kind (R4, R12). */
    fun dismiss(kind: Kind) {
        val state = MarkdownReviewNoticeState.getInstance()
        when (kind) {
            Kind.GET -> state.dismissed = true
            Kind.OFF -> state.offDismissed = true
        }
        val panels = shown.filter { it.name == kind.panelName }
        shown.removeAll(panels.toSet())
        for (panel in panels) {
            panel.isVisible = false
            panel.parent?.let { parent ->
                parent.revalidate()
                parent.repaint()
            }
        }
    }

    /**
     * Whether [request] shows a Markdown file: one of its document contents has the Markdown language, or its file, or
     * the file the request's title names, ends in `.md` or `.markdown` (R1).
     */
    fun isMarkdown(request: DiffRequest): Boolean {
        val contents = (request as? ContentDiffRequest)?.contents?.filterIsInstance<DocumentContent>().orEmpty()
        if (contents.isEmpty()) return false
        if (contents.any { content -> MarkdownFiles.hasMarkdownExtension(content.highlightFile?.name) || content.languageId(request) == MarkdownFiles.MARKDOWN }) {
            return true
        }
        return contents.all { it.highlightFile == null } && MarkdownFiles.hasMarkdownExtension(request.fileName())
    }
}

/** The choices the Markdown Review notices store, apart from the settings so "Reset tips" keeps them (languages/21 R8, R9). */
@Service(Service.Level.APP)
@State(name = "SmartDiffMarkdownReviewNotice", storages = [Storage("smartdiff.xml")])
class MarkdownReviewNoticeState : PersistentStateComponent<MarkdownReviewNoticeState.Stored> {

    class Stored {
        /** Whether "Don't show again" was clicked on the notice that points to the plugin (R4). */
        var dismissed: Boolean = false

        /** Whether "Don't show again" was clicked on the notice that says the plugin is turned off (R12). */
        var offDismissed: Boolean = false
    }

    private var current = Stored()

    var dismissed: Boolean
        get() = current.dismissed
        set(value) {
            current.dismissed = value
        }

    var offDismissed: Boolean
        get() = current.offDismissed
        set(value) {
            current.offDismissed = value
        }

    override fun getState(): Stored = current

    override fun loadState(state: Stored) {
        current = state
    }

    companion object {
        fun getInstance(): MarkdownReviewNoticeState = service()
    }
}
