package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffTool
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.contents.EmptyContent
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.HyperlinkLabel
import com.intellij.util.ui.UIUtil
import java.awt.Component

/** The notice that points Markdown diffs to Markdown Review (languages/21). */
class MarkdownReviewNoticeTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val state get() = MarkdownReviewNoticeState.getInstance()
    private var savedInstalled: (() -> Boolean)? = null
    private var savedBrowse: ((String) -> Unit)? = null
    private val browsed = mutableListOf<String>()

    override fun setUp() {
        super.setUp()
        savedInstalled = MarkdownReviewNotice.installed
        savedBrowse = MarkdownReviewNotice.browse
        MarkdownReviewNotice.installed = { false }
        MarkdownReviewNotice.browse = { browsed += it }
        state.dismissed = false
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            savedInstalled?.let { MarkdownReviewNotice.installed = it }
            savedBrowse?.let { MarkdownReviewNotice.browse = it }
            state.dismissed = false
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test languages 21 R1 R2 R3 R6 a Markdown diff shows the notice in each viewer`() {
        // languages/21-markdown-review-notice R1, R2, R3, R6
        val request = history("README.md")
        val viewer = openAny(request)
        val notice = awaitNotice(viewer)
        assertEquals("R1", MarkdownReviewNotice.TEXT, notice.text)
        assertEquals("R2", listOf(MarkdownReviewNotice.VIEW, MarkdownReviewNotice.DISMISS), links(notice).map { it.text })

        links(notice).first { it.text == MarkdownReviewNotice.VIEW }.doClick()
        assertEquals("R3: the Marketplace page opens", listOf(MarkdownReviewNotice.MARKETPLACE_URL), browsed)

        MarkdownReviewNotice.attach(request)
        assertEquals(
            "the provider is on the request once",
            1,
            request.getUserData(DiffUserDataKeys.NOTIFICATION_PROVIDERS).orEmpty().count { it === MarkdownReviewNotice },
        )

        val diffSettings = DiffSettings.getSettings()
        val savedOrder = diffSettings.diffToolsOrder
        try {
            diffSettings.diffToolsOrder = listOf(UnifiedDiffTool::class.java.canonicalName) + savedOrder
            val unified = openAny(history("Notes.md"))
            assertTrue(unified is UnifiedDiffViewer)
            assertEquals("R6: the unified viewer shows it too", MarkdownReviewNotice.TEXT, awaitNotice(unified).text)
        } finally {
            diffSettings.diffToolsOrder = savedOrder
        }
    }

    fun `test languages 21 R1 R7 only Markdown files get the notice`() {
        // languages/21-markdown-review-notice R1, R7
        assertTrue(MarkdownReviewNotice.isMarkdown(history("guide.markdown")))
        assertTrue("the extension ignores case", MarkdownReviewNotice.isMarkdown(history("CHANGELOG.MD")))
        assertFalse(MarkdownReviewNotice.isMarkdown(history("Greeter.java")))
        assertFalse("no document content", MarkdownReviewNotice.isMarkdown(SimpleDiffRequest("README.md", EmptyContent(), EmptyContent(), "a", "b")))

        val java = history("Greeter.java")
        MarkdownReviewNotice.attach(java)
        assertNull("R7", java.getUserData(DiffUserDataKeys.NOTIFICATION_PROVIDERS))
    }

    fun `test languages 21 R4 R8 don't show again hides it for good`() {
        // languages/21-markdown-review-notice R4, R8
        val viewer = openAny(history("README.md"))
        val notice = awaitNotice(viewer)
        links(notice).first { it.text == MarkdownReviewNotice.DISMISS }.doClick()
        assertTrue("R4: dismissed", state.dismissed)
        assertFalse("R4: the open notice goes away", notice.isVisible)

        val next = openAny(history("Other.md"))
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue("R4: a new diff shows none", notices(next).none { it.isVisible })

        FirstRunTips.reset()
        assertTrue("R8: resetting the tips keeps it dismissed", state.dismissed)
        assertFalse(MarkdownReviewNotice.wanted())
    }

    fun `test languages 21 R5 no notice while Markdown Review is installed`() {
        // languages/21-markdown-review-notice R5
        MarkdownReviewNotice.installed = { true }
        val viewer = openAny(history("README.md"))
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue(notices(viewer).isEmpty())
        assertNull(MarkdownReviewNotice.createNotification(viewer))
    }

    private fun history(fileName: String) = SimpleDiffRequest(
        fileName,
        DiffContents.vcsRevision(project, "# Title\n\nOld text.\n", "/repo/$fileName"),
        DiffContents.vcsRevision(project, "# Title\n\nNew text.\n", "/repo/$fileName"),
        "abc123",
        "def456",
    )

    private fun openAny(request: SimpleDiffRequest): FrameDiffTool.DiffViewer {
        val panel = DiffManager.getInstance().createRequestPanel(project, Disposer.newDisposable(testRootDisposable), null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no diff viewer was created", { created.any { it.first === request } }, 10)
        return created.last { it.first === request }.second
    }

    private fun notices(viewer: FrameDiffTool.DiffViewer): List<EditorNotificationPanel> =
        UIUtil.findComponentsOfType(viewer.component, EditorNotificationPanel::class.java).filter { it.name == MarkdownReviewNotice.NAME }

    private fun awaitNotice(viewer: FrameDiffTool.DiffViewer): EditorNotificationPanel {
        PlatformTestUtil.waitWithEventsDispatching("no Markdown Review notice", { notices(viewer).isNotEmpty() }, 10)
        return notices(viewer).single()
    }

    private fun links(notice: EditorNotificationPanel): List<HyperlinkLabel> =
        UIUtil.findComponentsOfType(notice, HyperlinkLabel::class.java).filter { (it as Component).isVisible }
}
