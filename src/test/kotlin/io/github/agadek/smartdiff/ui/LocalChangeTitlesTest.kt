package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.impl.DiffSettingsHolder.DiffSettings
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.diff.util.DiffUserDataKeysEx
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vcs.AbstractVcs
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.LocalFilePath
import com.intellij.openapi.vcs.ProjectLevelVcsManager
import com.intellij.openapi.vcs.VcsDirectoryMapping
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangeListManagerGate
import com.intellij.openapi.vcs.changes.ChangeListManagerImpl
import com.intellij.openapi.vcs.changes.ChangeProvider
import com.intellij.openapi.vcs.changes.ChangelistBuilder
import com.intellij.openapi.vcs.changes.CurrentContentRevision
import com.intellij.openapi.vcs.changes.SimpleContentRevision
import com.intellij.openapi.vcs.changes.VcsDirtyScope
import com.intellij.openapi.vcs.changes.VcsDirtyScopeManager
import com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProducer
import com.intellij.openapi.vcs.impl.ProjectLevelVcsManagerImpl
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.UIUtil
import java.io.File
import java.util.concurrent.Callable

/**
 * The side title tags of a working copy diff (outline/47-side-titles R6), with a version control root, a local change
 * and the requests the IDE itself builds, in the place its editor-tab previews and Compare with Branch both use.
 * The project is on disk, because the IDE shows the path in the title relative to the project directory.
 */
class LocalChangeTitlesTest : HeavyPlatformTestCase() {

    private val settings get() = SmartDiffSettings.getInstance()
    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private var savedSettings: SmartDiffSettings.SettingsState? = null
    private var savedOrder: List<String> = emptyList()
    private lateinit var windows: Disposable
    private lateinit var vcs: OneChangeVcs
    private lateinit var root: File
    private lateinit var file: FilePath

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        savedOrder = DiffSettings.getSettings().diffToolsOrder
        windows = Disposer.newDisposable(testRootDisposable)
        root = FileUtil.createTempDirectory("localChangeTitles", null).canonicalFile
        VfsRootAccess.allowRootAccess(testRootDisposable, root.path)
        val order = File(root, "Order.java").apply { writeText("class Order {\n    int total() { return 2; }\n}\n") }
        assertNotNull(LocalFileSystem.getInstance().refreshAndFindFileByIoFile(order))
        file = LocalFilePath(order.path, false)

        vcs = OneChangeVcs(project, workingCopyAgainst(HEAD))
        vcsManager().registerVcs(vcs)
        vcsManager().directoryMappings = listOf(VcsDirectoryMapping(root.path, vcs.name))
        vcsManager().waitForInitialized()
        refreshLocalChanges()

        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
    }

    override fun tearDown() {
        try {
            Disposer.dispose(windows)
            DiffSettings.getSettings().diffToolsOrder = savedOrder
            savedSettings?.let(settings::loadState)
            vcs.change = null
            refreshLocalChanges()
            vcsManager().directoryMappings = emptyList()
            vcsManager().unregisterVcs(vcs)
            FileUtil.delete(root)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    // outline/47-side-titles R6; outline/04-smart-diff-viewer R2
    fun `test outline 47 R6 the Commit tool window's preview is tagged and Compare with Branch is not`() {
        // No saved order, as in a fresh installation.
        DiffSettings.getSettings().diffToolsOrder = emptyList()
        val local = ChangeListManagerImpl.getInstanceImpl(project).getChange(file)
        assertNotNull("the file has a local change", local)

        // As ChangesViewDiffPreviewProcessor in an editor tab: the Default place, and the last revision with the local text.
        assertEquals(listOf(SideTitles.BEFORE, SideTitles.AFTER), tags(local!!, emptyMap(), lastRevisionWithLocal = true))

        // As DvcsCompareWithAction: the same place and right side, and another revision on the left.
        val titles = mapOf<Key<*>, Any>(
            DiffUserDataKeysEx.VCS_DIFF_LEFT_CONTENT_TITLE to "feature/rates",
            DiffUserDataKeysEx.VCS_DIFF_RIGHT_CONTENT_TITLE to "Your version",
        )
        assertEquals(emptyList<String>(), tags(workingCopyAgainst("fed987"), titles, lastRevisionWithLocal = false))
        // Compare with Branch on a directory shows its files without those titles.
        assertEquals(emptyList<String>(), tags(workingCopyAgainst("fed987"), emptyMap(), lastRevisionWithLocal = false))
    }

    private fun vcsManager() = ProjectLevelVcsManager.getInstance(project) as ProjectLevelVcsManagerImpl

    private fun refreshLocalChanges() {
        VcsDirtyScopeManager.getInstance(project).markEverythingDirty()
        ChangeListManagerImpl.getInstanceImpl(project).waitUntilRefreshed()
        UIUtil.dispatchAllInvocationEvents()
    }

    private fun workingCopyAgainst(revision: String) = Change(
        SimpleContentRevision("class Order {\n    int total() { return 1; }\n}\n", file, revision),
        CurrentContentRevision.create(file),
    )

    /** The tags above the code when the IDE shows [change] in a window at the Default place. */
    private fun tags(change: Change, changeContext: Map<Key<*>, Any>, lastRevisionWithLocal: Boolean): List<String> {
        val producer = ChangeDiffRequestProducer.create(project, change, changeContext) ?: error("no diff for the change")
        val request = PlatformTestUtil.waitForFuture(
            ApplicationManager.getApplication().executeOnPooledThread(
                Callable { producer.process(UserDataHolderBase(), EmptyProgressIndicator()) },
            ),
            10_000,
        )
        val panel = DiffManager.getInstance().createRequestPanel(project, windows, null)
        panel.putContextHints(DiffUserDataKeys.PLACE, ViewerSwitch.DEFAULT_PLACE)
        if (lastRevisionWithLocal) panel.putContextHints(DiffUserDataKeysEx.LAST_REVISION_WITH_LOCAL, true)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no viewer was created", { created.any { it.first === request } }, 10)
        val viewer = created.last { it.first === request }.second
        assertTrue("the SMART Diff viewer opens where the IDE has no order, not ${viewer.javaClass.name}", viewer is FilteringDiffViewer)
        return UIUtil.findComponentsOfType(viewer.component, JBLabel::class.java).filter { it.name == SideTitles.TAG_NAME }.map { it.text }
    }

    /** A version control system whose working copy holds one [change]. */
    private class OneChangeVcs(project: Project, @Volatile var change: Change?) : AbstractVcs(project, "smartdiff-test") {
        override fun getDisplayName(): String = name

        override fun getChangeProvider(): ChangeProvider = object : ChangeProvider {
            override fun getChanges(
                dirtyScope: VcsDirtyScope,
                builder: ChangelistBuilder,
                progress: ProgressIndicator,
                addGate: ChangeListManagerGate,
            ) {
                change?.let { builder.processChange(it, keyInstanceMethod) }
            }

            override fun isModifiedDocumentTrackingRequired(): Boolean = false
        }
    }

    private companion object {
        const val HEAD = "abc123"
    }
}
