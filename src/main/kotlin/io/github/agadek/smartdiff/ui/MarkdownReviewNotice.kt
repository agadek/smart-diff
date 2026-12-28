package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.util.DiffNotificationProvider
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.util.DiffUtil
import com.intellij.ide.BrowserUtil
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
 * rendered (languages/21). It is a notification provider on the request, which every text viewer reads when it is
 * initialised, so it shows in each viewer of the diff window whether the outline is on or not (R6).
 */
internal object MarkdownReviewNotice : DiffNotificationProvider {

    const val NAME = "smartdiff.markdownReview.notice"
    const val TEXT = "Reviewing Markdown? Markdown Review, a plugin by the author of SMART Diff, shows this change rendered."
    const val VIEW = "View plugin"
    const val DISMISS = "Don't show again"

    /** Markdown Review's id in its plugin.xml (R5). */
    const val PLUGIN_ID = "pl.mdreview.markdown-review"

    /** Markdown Review's JetBrains Marketplace page (R3). */
    const val MARKETPLACE_URL = "https://plugins.jetbrains.com/plugin/35246-markdown-review"

    private const val MARKDOWN_LANGUAGE = "Markdown"
    private val EXTENSIONS = listOf(".md", ".markdown")

    /** Whether Markdown Review is installed, enabled or not; replaced by the tests (R5). */
    internal var installed: () -> Boolean = { PluginManagerCore.isPluginInstalled(PluginId.getId(PLUGIN_ID)) }

    /** Opens a link in the browser; replaced by the tests (R3). */
    internal var browse: (String) -> Unit = { BrowserUtil.browse(it) }

    /** The notices shown now, so "Don't show again" can take them all away (R4). */
    private val shown: MutableSet<EditorNotificationPanel> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    /** Adds the notice to a request of a Markdown file, once, before its viewer builds its notifications (R1, R7). */
    fun attach(request: DiffRequest) {
        if (!wanted() || !isMarkdown(request)) return
        if (this in request.getUserData(DiffUserDataKeys.NOTIFICATION_PROVIDERS).orEmpty()) return
        DiffUtil.addNotification(this, request)
    }

    /** Whether a notice may show: not dismissed, and Markdown Review not installed (R4, R5). */
    fun wanted(): Boolean = !MarkdownReviewNoticeState.getInstance().dismissed && !installed()

    override fun createNotification(viewer: FrameDiffTool.DiffViewer?): JComponent? {
        if (!wanted()) return null
        val panel = EditorNotificationPanel(EditorNotificationPanel.Status.Info)
        panel.name = NAME
        panel.text = TEXT
        panel.createActionLabel(VIEW) { browse(MARKETPLACE_URL) }
        panel.createActionLabel(DISMISS) { dismiss() }
        shown += panel
        return panel
    }

    /** Stores the choice and hides every shown notice (R4). */
    fun dismiss() {
        MarkdownReviewNoticeState.getInstance().dismissed = true
        val panels = synchronized(shown) { shown.toList().also { shown.clear() } }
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
        if (contents.any { content -> isMarkdownName(content.highlightFile?.name) || content.languageId(request) == MARKDOWN_LANGUAGE }) {
            return true
        }
        return contents.all { it.highlightFile == null } && isMarkdownName(request.fileName())
    }

    private fun isMarkdownName(name: String?): Boolean =
        name != null && EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }
}

/** The one choice the Markdown Review notice stores, apart from the settings so "Reset tips" keeps it (languages/21 R8, R9). */
@Service(Service.Level.APP)
@State(name = "SmartDiffMarkdownReviewNotice", storages = [Storage("smartdiff.xml")])
class MarkdownReviewNoticeState : PersistentStateComponent<MarkdownReviewNoticeState.Stored> {

    class Stored {
        /** Whether "Don't show again" was clicked (R4). */
        var dismissed: Boolean = false
    }

    private var current = Stored()

    var dismissed: Boolean
        get() = current.dismissed
        set(value) {
            current = Stored().also { it.dismissed = value }
        }

    override fun getState(): Stored = current

    override fun loadState(state: Stored) {
        current = state
    }

    companion object {
        fun getInstance(): MarkdownReviewNoticeState = service()
    }
}
