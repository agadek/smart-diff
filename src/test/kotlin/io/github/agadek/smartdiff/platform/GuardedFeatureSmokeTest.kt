package io.github.agadek.smartdiff.platform

import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeDetails
import com.intellij.collaboration.ui.codereview.details.model.CodeReviewChangeListViewModel
import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.chains.SimpleDiffRequestChain
import com.intellij.diff.impl.CacheDiffRequestChainProcessor
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.NoneChangesGroupingFactory
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.treeStructure.treetable.TreeTable
import com.intellij.vcs.log.ui.table.column.VcsLogCustomColumn
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.Evidence
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.references.ReferenceResolvers
import io.github.agadek.smartdiff.ui.DiffContents
import io.github.agadek.smartdiff.ui.DiffWindowFiles
import io.github.agadek.smartdiff.ui.OutlineController
import io.github.agadek.smartdiff.ui.OutlineState
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.ViewerSwitch
import io.github.agadek.smartdiff.ui.changes.ChangesSummaryModifier
import io.github.agadek.smartdiff.ui.changes.ChangesSummaryService
import io.github.agadek.smartdiff.ui.changes.DeclarationCheckbox
import io.github.agadek.smartdiff.ui.changes.GitHubTreeAdapter
import io.github.agadek.smartdiff.ui.changes.GitLogTreeAdapter
import io.github.agadek.smartdiff.ui.changes.RefactoringOnlyColumn
import io.github.agadek.smartdiff.ui.changes.ReviewSummaryNode
import io.github.agadek.smartdiff.ui.changes.ReviewTreeFixtures
import io.github.agadek.smartdiff.ui.changes.ReviewTreeSummaries
import io.github.agadek.smartdiff.ui.changes.SummaryChangeNode
import io.github.agadek.smartdiff.ui.changes.TestReviewTree
import io.github.agadek.smartdiff.ui.changes.ViewedFilesTest
import io.github.agadek.smartdiff.ui.merge.ConflictSummaries
import io.github.agadek.smartdiff.ui.review.ReviewCommentsAdapter
import io.github.agadek.smartdiff.ui.review.ReviewInlay
import io.github.agadek.smartdiff.ui.review.ThreadInlayFakes
import io.github.agadek.smartdiff.ui.review.WITHOUT_WRITING_MEMBERS
import io.github.agadek.smartdiff.ui.review.fake
import io.github.agadek.smartdiff.ui.review.github.GitHubReviewThreads
import io.github.agadek.smartdiff.ui.review.gitlab.GitLabReviewThreads
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.plugins.github.api.data.GHActor
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRCompactReviewThreadViewModel.CommentItem
import org.jetbrains.plugins.github.pullrequest.ui.comment.GHPRReviewThreadCommentViewModel
import org.jetbrains.plugins.gitlab.api.GitLabRestIdData
import org.jetbrains.plugins.gitlab.api.dto.GitLabUserDTO
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel
import org.jetbrains.plugins.gitlab.ui.comment.GitLabMergeRequestDiscussionViewModel.NoteItem
import org.jetbrains.plugins.gitlab.ui.comment.GitLabNoteViewModel

/**
 * One short smoke test per [GuardedFeature] that IntelliJ IDEA contains (platform/03 R3, R4): each runs the feature's
 * adapter once on a small fixture and fails, naming the feature, when [ApiGuard] turned it off or the result is empty.
 * They run in `check` on `platformVersion` and in `testNewestIde` on the newest IntelliJ IDEA release. Each test is named
 * after its feature's constant, which the completeness test reads.
 */
class GuardedFeatureSmokeTest : BasePlatformTestCase() {

    private val warnings = mutableListOf<String>()
    private var savedReporter: (String) -> Unit = {}
    private var savedSettings: SmartDiffSettings.SettingsState? = null
    private val settings get() = SmartDiffSettings.getInstance()

    override fun setUp() {
        super.setUp()
        ApiGuard.resetForTests()
        savedReporter = ApiGuard.reporter
        ApiGuard.reporter = { warnings += it }
        savedSettings = settings.state
        settings.loadState(SmartDiffSettings.SettingsState())
        settings.labelLegendHintShown = true
        // Registered after the plugin's own extension, so the outline is attached when this one runs.
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        com.intellij.testFramework.ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
        ChangesSummaryService.getInstance(project).run {
            waitForSummaries()
            clear()
        }
    }

    override fun tearDown() {
        try {
            savedSettings?.let(settings::loadState)
            ApiGuard.reporter = savedReporter
            ApiGuard.resetForTests()
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    // platform/03-newest-ide-tests R3
    fun `test every reachable feature has a smoke test`() {
        val tested = javaClass.declaredMethods.map { it.name }.filter { it.startsWith("test ") }.map { it.removePrefix("test ") }.toSet()
        val reachable = GuardedFeature.entries.map { it.name }.toSet() - OUT_OF_REACH.map { it.name }.toSet()
        assertEquals("a smoke test per reachable guarded feature (platform/03 R3)", reachable.sorted(), (tested intersect GuardedFeature.entries.map { it.name }.toSet()).sorted())
        assertTrue("the out-of-reach list names only guarded features", OUT_OF_REACH.all { it in GuardedFeature.entries })
    }

    // Declaration providers: one change each, analyzed by the provider of the optional plugin.

    fun `test SCALA_PROVIDER`() = provider(GuardedFeature.SCALA_PROVIDER, "Scala", "A.scala", "class A {\n  def a(): Int = 1\n}\n", "class A {\n  def a(): Int = 2\n}\n")

    fun `test PYTHON_PROVIDER`() = provider(GuardedFeature.PYTHON_PROVIDER, "Python", "a.py", "def a():\n    return 1\n", "def a():\n    return 2\n")

    fun `test MARKDOWN_PROVIDER`() =
        provider(GuardedFeature.MARKDOWN_PROVIDER, "Markdown", "a.md", "---\ntitle: x\n---\n\n# A\n\none\n", "---\ntitle: y\n---\n\n# A\n\ntwo\n")

    // Rename usages: a renamed function and its one call in the same file.

    fun `test KOTLIN_REFERENCES`() = references(
        GuardedFeature.KOTLIN_REFERENCES, "kotlin", "Order.kt",
        "class Order {\n    fun total(): Int = 1\n    fun twice(): Int = total() * 2\n}\n",
        "class Order {\n    fun sum(): Int = 1\n    fun twice(): Int = sum() * 2\n}\n",
    )

    fun `test SCALA_REFERENCES`() = references(
        GuardedFeature.SCALA_REFERENCES, "Scala", "Order.scala",
        "class Order {\n  def total(): Int = 1\n  def twice(): Int = total() * 2\n}\n",
        "class Order {\n  def sum(): Int = 1\n  def twice(): Int = sum() * 2\n}\n",
    )

    fun `test PYTHON_REFERENCES`() = references(
        GuardedFeature.PYTHON_REFERENCES, "Python", "calc.py",
        "def total(x):\n    return x + 1\n\ndef use(x):\n    return total(x)\n",
        "def sum(x):\n    return x + 1\n\ndef use(x):\n    return sum(x)\n",
    )

    // The Changes tree, the review trees and the Git log.

    fun `test CHANGES_TREE_HOOK`() {
        val change = ReviewTreeFixtures.modified("Cart.java")
        fun summary(): SummaryChangeNode? {
            val builder = TreeModelBuilder(project, NoneChangesGroupingFactory).setChanges(listOf(change), null)
            ChangesSummaryModifier(project).modifyTreeModelBuilder(builder)
            builder.build()
            return builder.myRoot.depthFirstEnumeration().toList().filterIsInstance<SummaryChangeNode>().firstOrNull()
        }
        summary()
        ChangesSummaryService.getInstance(project).waitForSummaries()
        val node = summary()
        assertOn(GuardedFeature.CHANGES_TREE_HOOK)
        assertFalse("CHANGES_TREE_HOOK: the Local Changes tree shows a summary", node?.summary.isNullOrEmpty())
    }

    fun `test REVIEW_TREE_HOOK`() {
        val change = ReviewTreeFixtures.modified("Cart.java")
        val tree = TestReviewTree(project)
        ReviewTreeSummaries(project, tree, GitLogTreeAdapter(), testRootDisposable)
        tree.showChanges(listOf(change))
        ChangesSummaryService.getInstance(project).waitForSummaries()
        Thread.sleep(ChangesSummaryService.REFRESH_DELAY_MILLIS + 100)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        tree.rebuildTree()
        val row = tree.root.depthFirstEnumeration().toList().filterIsInstance<ReviewSummaryNode>().firstOrNull { it.change === change }
        assertOn(GuardedFeature.REVIEW_TREE_HOOK)
        assertNotNull("REVIEW_TREE_HOOK: the Git log's changes tree shows a summary", row)
    }

    fun `test DECLARATION_CHECKBOX`() {
        DeclarationCheckbox.resetForTests()
        try {
            val node = ChangesBrowserNode.createRoot()
            DeclarationCheckbox.hide(node)
            assertOn(GuardedFeature.DECLARATION_CHECKBOX)
            // The platform's key exists from 2025.3 (changes-tree/02 R23); 2025.1 and 2025.2 keep the checkbox.
            if (ApplicationInfo.getInstance().build.baselineVersion >= 253) {
                val keys = Class.forName(DeclarationCheckbox.KEYS_CLASS, true, ChangesBrowserNode::class.java.classLoader)
                @Suppress("UNCHECKED_CAST")
                val key = keys.getField(DeclarationCheckbox.KEY_FIELD).get(null) as Key<Boolean>
                assertEquals("DECLARATION_CHECKBOX: the row carries the platform's hide-checkbox key", true, node.getUserData(key))
            }
        } finally {
            DeclarationCheckbox.resetForTests()
        }
    }

    fun `test GIT_LOG_COLUMN`() {
        val column = VcsLogCustomColumn.KEY.extensionList.filterIsInstance<RefactoringOnlyColumn>().singleOrNull()
        assertNotNull("GIT_LOG_COLUMN: the column is registered with the Git log", column)
        assertTrue("GIT_LOG_COLUMN: the Git log offers the column", column!!.isAvailable(project, emptyList()))
        assertOn(GuardedFeature.GIT_LOG_COLUMN)
    }

    fun `test VIEWED_FILES`() {
        val model = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(CodeReviewChangeListViewModel.WithDetails::class.java, ViewedFilesTest.SettableOnly::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "getDetailsByChange" -> MutableStateFlow(mapOf("a" to CodeReviewChangeDetails(true, 0)))
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                else -> null
            }
        } as CodeReviewChangeListViewModel
        (DataManager.getInstance() as HeadlessDataManager).setTestDataProvider(
            { id -> model.takeIf { CodeReviewChangeListViewModel.DATA_KEY.`is`(id) } }, testRootDisposable,
        )
        val files = GitHubTreeAdapter().viewedFiles(TestReviewTree(project))
        assertOn(GuardedFeature.VIEWED_FILES)
        assertNotNull("VIEWED_FILES: a pull request's tree gives its viewed files", files)
        assertTrue("VIEWED_FILES: the ticks can be set", files!!.canSet)
        assertEquals("VIEWED_FILES: the file's tick is read", true, files.isViewed("a"))
    }

    // Pull and merge request comments.

    fun `test REVIEW_COMMENTS`() {
        val icon = ReviewCommentsAdapter.commentIcon()
        assertOn(GuardedFeature.REVIEW_COMMENTS)
        assertNotNull("REVIEW_COMMENTS: the review plugins' comment icon", icon)
    }

    fun `test REVIEW_THREADS_GITHUB`() {
        val threads = GitHubReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitHubThread(gitHubThread(), 3), 3)))
        assertOn(GuardedFeature.REVIEW_THREADS_GITHUB)
        assertEquals("REVIEW_THREADS_GITHUB: the thread and its author", listOf("ana"), threads.orEmpty().map { it.author })
    }

    fun `test REVIEW_THREADS_GITLAB`() {
        val threads = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(gitLabDiscussion("Looks off"), 4), 4)))
        assertOn(GuardedFeature.REVIEW_THREADS_GITLAB)
        assertEquals("REVIEW_THREADS_GITLAB: the discussion and its author", listOf("ana"), threads.orEmpty().map { it.author })
    }

    fun `test REVIEW_THREAD_TEXT`() {
        val threads = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(gitLabDiscussion("Why not `parse`?\nsecond"), 4), 4)))
        assertOn(GuardedFeature.REVIEW_THREAD_TEXT)
        assertEquals("REVIEW_THREAD_TEXT: the first line of the comment", listOf("Why not `parse`?"), threads.orEmpty().map { it.firstLine })
    }

    fun `test REVIEW_THREAD_ACTIONS_GITHUB`() {
        val vm = gitHubThread(
            "getCanChangeResolvedState" to MutableStateFlow(true), "isBusy" to MutableStateFlow(false), "getCanCreateReplies" to MutableStateFlow(true),
        )
        val threads = GitHubReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitHubThread(vm, 3), 3)))
        assertOn(GuardedFeature.REVIEW_THREAD_ACTIONS_GITHUB)
        assertNotNull("REVIEW_THREAD_ACTIONS_GITHUB: the thread can be resolved and answered", threads.orEmpty().single().handle)
    }

    fun `test REVIEW_THREAD_ACTIONS_GITLAB`() {
        val vm = gitLabDiscussion(
            "Looks off",
            "getCanChangeResolvedState" to MutableStateFlow(true), "isBusy" to MutableStateFlow(false), "getReplyVm" to MutableStateFlow(null),
        )
        val threads = GitLabReviewThreads.read(listOf(ReviewInlay(ThreadInlayFakes.gitLabDiscussion(vm, 4), 4)))
        assertOn(GuardedFeature.REVIEW_THREAD_ACTIONS_GITLAB)
        assertNotNull("REVIEW_THREAD_ACTIONS_GITLAB: the discussion can be resolved", threads.orEmpty().single().handle)
    }

    fun `test CONFLICTS_DIALOG`() {
        // The dialog's file tree, which the summaries find by its class name (merge/10 R8).
        val table = Class.forName("com.intellij.openapi.vcs.merge.MergeConflictsTreeTable", false, javaClass.classLoader)
        assertTrue("CONFLICTS_DIALOG: the Conflicts dialog's file tree is a TreeTable", TreeTable::class.java.isAssignableFrom(table))
        val toolkit = java.awt.Toolkit.getDefaultToolkit()
        val before = toolkit.awtEventListeners.size
        val summaries = ConflictSummaries()
        try {
            summaries.install()
            assertOn(GuardedFeature.CONFLICTS_DIALOG)
            assertEquals("CONFLICTS_DIALOG: the summaries watch for the dialog", before + 1, toolkit.awtEventListeners.size)
        } finally {
            Disposer.dispose(summaries)
        }
    }

    // The diff window.

    fun `test VIEWER_SWITCH`() {
        val window = window(request("A"))
        val switch = ViewerSwitch.of(window.context)
        assertOn(GuardedFeature.VIEWER_SWITCH)
        assertNotNull("VIEWER_SWITCH: the diff window's viewer switch", switch)
    }

    fun `test REVIEW_ACROSS_FILES`() {
        // The production data context, from which 2026.3's global "Compare Next File" reads the window's file list.
        HeadlessDataManager.fallbackToProductionDataManager(testRootDisposable)
        val a = request("A")
        window(a, request("B"))
        val viewer = shown(a)
        val files = DiffWindowFiles.of(viewer.component)
        assertNotNull("REVIEW_ACROSS_FILES: the diff window's file list", files)
        assertTrue("REVIEW_ACROSS_FILES: the first of two files has a next one", files!!.canGo(true))
        assertOn(GuardedFeature.REVIEW_ACROSS_FILES)
    }

    fun `test EDITOR_LETTER_KEYS`() {
        val request = request("A")
        window(request)
        val viewer = shown(request)
        val outline = OutlineController.of(viewer) ?: error("EDITOR_LETTER_KEYS: no outline in the diff")
        PlatformTestUtil.waitWithEventsDispatching({ "no outline result; state is ${outline.state}" }, { outline.state is OutlineState.Shown }, 10)
        val readOnly = (viewer as TwosideTextDiffViewer).editor1
        assertOn(GuardedFeature.EDITOR_LETTER_KEYS)
        assertEquals("EDITOR_LETTER_KEYS: J and K reach the read-only editor", true, readOnly.contentComponent.getClientProperty(ActionUtil.ALLOW_PlAIN_LETTER_SHORTCUTS))
    }

    // Helpers.

    private fun assertOn(feature: GuardedFeature) {
        assertTrue("$feature was turned off: $warnings", ApiGuard.isOn(feature))
    }

    private fun provider(feature: GuardedFeature, language: String, fileName: String, old: String, new: String) {
        val result = DeclarationEngine(project).compare(ComparisonRequest(old, new, language, fileName), Cancellation.NONE)
        assertOn(feature)
        assertEquals("$feature: ${result.fallbackReason}", Status.ANALYZED, result.status)
        assertFalse("$feature: the change is found", result.changes.isEmpty())
    }

    private fun references(feature: GuardedFeature, language: String, fileName: String, old: String, new: String) {
        val request = ComparisonRequest(old, new, language, fileName)
        val result = compareSafely(DeclarationEngine(project), request, Cancellation.NONE)
        val outcome = ReferencePass.runWith(project, request, result, Cancellation.NONE, ReferenceResolvers.all, 60_000L)
        val usages = outcome.result.relationships.filter { RelationshipKind.RENAME in it.kinds }.flatMap { it.evidence.filterIsInstance<Evidence.Reference>() }
        assertOn(feature)
        assertEquals("$feature: ${outcome.status}", ReferencePass.Status.GROUPED, outcome.status)
        assertEquals("$feature: the renamed call", listOf("total"), usages.map { old.substring(it.oldRange.start, it.oldRange.end) })
    }

    /** A Java file's diff with both sides read-only, as a diff of two revisions is. */
    private fun request(name: String): SimpleDiffRequest = SimpleDiffRequest(
        "$name.java",
        DiffContents.vcsRevision(project, "class $name {\n    int a() { return 1; }\n}\n", "/repo/$name.java"),
        DiffContents.vcsRevision(project, "class $name {\n    int a() { return 2; }\n}\n", "/repo/$name.java"),
        "HEAD~1",
        "HEAD",
    )

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()

    /** The viewer [request] is shown in, once its diff window created it. */
    private fun shown(request: DiffRequest): FrameDiffTool.DiffViewer {
        PlatformTestUtil.waitWithEventsDispatching("${request.title} was not shown", { created.any { it.first === request } }, 10)
        return created.last { it.first === request }.second
    }

    /** A diff window that shows [requests] one after another, opened at the first. */
    private fun window(vararg requests: SimpleDiffRequest): CacheDiffRequestChainProcessor =
        CacheDiffRequestChainProcessor(project, SimpleDiffRequestChain(requests.toList())).also {
            Disposer.register(testRootDisposable, it)
            it.updateRequest()
        }

    private fun gitHubThread(vararg more: Pair<String, Any?>): GHPRCompactReviewThreadViewModel {
        val comment = CommentItem.Comment(
            fake(
                GHPRReviewThreadCommentViewModel::class.java,
                mapOf("getAuthor" to fake(GHActor::class.java, mapOf("getLogin" to "ana")), "isPending" to MutableStateFlow(false), "getBodyVm" to null),
            ),
        )
        return fake(
            GHPRCompactReviewThreadViewModel::class.java,
            mapOf("getId" to "thread-1", "getComments" to MutableStateFlow(listOf(comment)), "isResolved" to MutableStateFlow(false)) + WITHOUT_WRITING_MEMBERS + more,
        )
    }

    private fun gitLabDiscussion(body: String, vararg more: Pair<String, Any?>): GitLabMergeRequestDiscussionViewModel {
        val note = fake(
            GitLabNoteViewModel::class.java,
            mapOf(
                "getId" to GitLabRestIdData("note-1"),
                "getAuthor" to GitLabUserDTO("gid://gitlab/User/1", "ana", "ana", null, "https://gitlab.example/ana"),
                "getBody" to MutableStateFlow(body),
                "isDraft" to false,
            ),
        )
        return fake(
            GitLabMergeRequestDiscussionViewModel::class.java,
            mapOf("getId" to GitLabRestIdData("1"), "getNotes" to MutableStateFlow(listOf<NoteItem>(NoteItem.Note(note))), "isResolved" to MutableStateFlow(false)) + WITHOUT_WRITING_MEMBERS + more,
        )
    }

    companion object {
        /**
         * The guarded features whose plugin IntelliJ IDEA does not bundle, so no smoke test can reach them here
         * (platform/03 details, "Smoke tests"). The completeness test reads this list.
         */
        val OUT_OF_REACH: Set<GuardedFeature> = setOf(
            GuardedFeature.RUST_PROVIDER, GuardedFeature.RUST_REFERENCES,
            GuardedFeature.GO_PROVIDER, GuardedFeature.GO_REFERENCES,
            GuardedFeature.PHP_PROVIDER, GuardedFeature.PHP_REFERENCES,
            GuardedFeature.SQL_PROVIDER, GuardedFeature.SQL_REFERENCES,
            GuardedFeature.JAVASCRIPT_PROVIDER, GuardedFeature.JAVASCRIPT_REFERENCES, GuardedFeature.CSS_PROVIDER,
        )
    }
}
