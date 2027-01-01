package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.components.serviceIfCreated
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vcs.VcsException
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesViewModifier
import com.intellij.openapi.vcs.changes.ChangesViewNodeAction
import com.intellij.openapi.vcs.changes.ContentRevision
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.openapi.vcs.changes.ui.ChangesViewModelBuilder
import com.intellij.openapi.vcs.changes.ui.HoverIcon
import com.intellij.openapi.vcs.changes.ui.TreeModelBuilder
import com.intellij.openapi.vcs.changes.ui.VcsTreeModelData
import com.intellij.util.FontUtil
import com.intellij.util.concurrency.AppExecutorUtil
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Limits
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.compareSafely
import io.github.agadek.smartdiff.engine.registry.EngineDefaults
import io.github.agadek.smartdiff.engine.registry.EngineLanguage
import io.github.agadek.smartdiff.engine.registry.EngineRegistry
import io.github.agadek.smartdiff.generated.GeneratedFiles
import io.github.agadek.smartdiff.references.ReferencePass
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.CrossFileType
import io.github.agadek.smartdiff.ui.MoveCandidate
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.appendItem
import org.jetbrains.annotations.TestOnly
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.tree.TreeNode

/**
 * Adds each file's structural summary, such as `2 changed · 1 added`, after the file in the Local Changes and Commit
 * tree, and its outline rows under it (technical specification §9.4; roadmap: multi-file summary, levels 1 and 2).
 *
 * The platform calls this while it builds the tree, off the event dispatch thread. A file whose summary is not known
 * yet is left as it is and analyzed in the background; the tree is rebuilt once summaries arrive. Each file node with a
 * summary is replaced by a [SummaryChangeNode] for the same change, so selection, inclusion and actions stay the
 * platform's, with a [DeclarationNode] child for each top-level outline row.
 */
class ChangesSummaryModifier internal constructor(
    private val project: Project,
    /** Replaces the tree modification in a test, to reach the guard (platform/01 R13). */
    private val modifier: ((ChangesViewModelBuilder) -> Unit)?,
) : ChangesViewModifier {

    constructor(project: Project) : this(project, null)

    /**
     * Through [ApiGuard], so a missing or changed Changes view API turns the summaries off and leaves the tree as the
     * platform builds it (platform/01 R13, R14).
     */
    override fun modifyTreeModelBuilder(builder: ChangesViewModelBuilder) {
        ApiGuard.run(GuardedFeature.CHANGES_TREE_HOOK, fallback = {}) { modifier?.invoke(builder) ?: modify(builder) }
    }

    private fun modify(builder: ChangesViewModelBuilder) {
        ChangesTreeActions.install()
        ReviewedTreeMenus.install()
        CopySummaryMenus.install()
        val settings = SmartDiffSettings.getInstance()
        val showSummary = settings.showChangesSummary
        val showDeclarations = settings.showChangesDeclarations
        if (!showSummary && !showDeclarations) {
            // outline/55 R1: with no summaries the tree has no set, so a diff opened later shows no stale place.
            ChangeSets.getInstance(project).forget(ChangesSummaryService.getInstance(project).changesScope, ChangeSets.Forgotten.SUMMARIES_OFF)
            ChangesTreeSetup.schedule(project, suppressExpansion = false)
            return
        }
        val root = (builder as? TreeModelBuilder)?.myRoot ?: return
        val found = changeNodes(root)
        val capped = found.size > MAX_FILES
        val nodes = if (capped) found.dropLast(1) else found
        val changes = nodes.map { it.userObject }
        val service = ChangesSummaryService.getInstance(project)
        // relationships/09 R13: the rows of declarations moved to another file of the tree carry their notes.
        val summaries = CrossFileMoveService.annotate(project, changes, service.summaries(changes))
        var hasDeclarationRows = false
        for ((node, summary) in nodes.zip(summaries)) {
            if (summary == null) continue
            val row = summarizedRow(service, summary, service.changesScope, settings, showSummary, showDeclarations) ?: continue
            val parent = node.parent as? ChangesBrowserNode<*> ?: continue
            val index = parent.getIndex(node)
            parent.remove(index)
            parent.insert(
                SummaryChangeNode(project, node, row.text, row.tooltip, row.review, summary).apply { row.rows.forEach { add(DeclarationNode(it)) } },
                index,
            )
            hasDeclarationRows = hasDeclarationRows || row.rows.isNotEmpty()
        }
        // outline/55 R1: a diff opened from Local Changes says where its file is among them.
        ChangeSets.getInstance(project).record(
            service.changesScope,
            ChangeSets.setOf(LOCAL_CHANGES_KIND, summaries, service.pending(changes, service.changesScope), service.changesScope, capped, changes),
        )
        ChangesTreeSetup.schedule(project, suppressExpansion = hasDeclarationRows)
    }

    /**
     * The file nodes of the tree, at most one more than [MAX_FILES] so that a list of exactly [MAX_FILES] is not taken
     * for a capped one; a node with children, such as a changed directory, is left alone.
     */
    private fun changeNodes(root: ChangesBrowserNode<*>): List<ChangesBrowserChangeNode> {
        val nodes = mutableListOf<ChangesBrowserChangeNode>()
        val all = root.depthFirstEnumeration()
        while (all.hasMoreElements() && nodes.size <= MAX_FILES) {
            val node = all.nextElement()
            if (node is ChangesBrowserChangeNode && node !is SummaryChangeNode && node.isLeaf) nodes += node
        }
        return nodes
    }

    companion object {
        /** Files summarized in one tree; the rest of a larger change list shows the platform's rows only. */
        const val MAX_FILES = 500

        /** What the files of Local Changes are, as the end-of-review panel names them (outline/55 R6). */
        const val LOCAL_CHANGES_KIND = "local changes"
    }
}

/** What a summarized file row shows: its text and tooltip, its review progress and its declaration rows. */
internal class SummarizedRow(val text: String, val tooltip: String?, val review: FileReview, val rows: List<OutlineItem>)

/**
 * The row of a file with [summary] in [scope]'s tree, or null when the platform's row stays because the summary is off
 * and no declaration row is left. changes-tree/09 R1 to R5: the rows and text with the file's reviewed marks, read and
 * never dropped (R14); a review tree shows the same marks, rows and text as the Changes tree (R18).
 */
internal fun summarizedRow(
    service: ChangesSummaryService,
    summary: FileSummary,
    scope: ChangesSummaryService.SummaryScope,
    settings: SmartDiffSettings,
    showSummary: Boolean,
    showDeclarations: Boolean,
): SummarizedRow? {
    val review = service.review(summary, scope)
    val filtered = ChangesTreeFilter.filter(review.progress.items, settings)
    val rows = if (showDeclarations) filtered.items else emptyList()
    if (!showSummary && rows.isEmpty()) return null
    val text = if (showSummary) ChangesTreeFilter.summary(summary.text, filtered) + review.progress.suffix else ""
    return SummarizedRow(text, summary.tooltip?.takeIf { showSummary }, review, rows)
}

/**
 * A file row with its structural summary. It renders as the platform's own node for the change, which keeps that node's
 * decorations such as partial-commit marks, followed by the summary. It starts collapsed, so the tree shows
 * files until the user opens one. A row can carry a reason with no declaration rows, such as `not analyzed: too large`.
 */
class SummaryChangeNode internal constructor(
    project: Project,
    private val original: ChangesBrowserChangeNode,
    val summary: String,
    /** The summary's tooltip, such as `generated: lock file` (changes-tree/08 R13). */
    val summaryTooltip: String? = null,
    /** The file's review progress and where its marks are kept (changes-tree/09). */
    override val review: FileReview? = null,
    /** The unfiltered summary used by Copy Structural Summary (changes-tree/10 R10). */
    val fileSummary: FileSummary? = null,
) : ChangesBrowserChangeNode(project, original.userObject, null), ReviewFileNode {

    /** Whether the summary counts sections, for a Markdown file (changes-tree/01 R19). */
    private val sections: Boolean = TreeSummaryText.countsSections(original.userObject)

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) {
        original.render(renderer, selected, expanded, hasFocus)
        if (summary.isNotEmpty()) TreeSummaryText.render(renderer, FontUtil.spaceAndThinSpace(), summary, summaryTooltip, review?.progress, selected, sections)
    }

    /** The platform's tooltip of a change row, or the summary's when it has one (changes-tree/08 R13). */
    override fun getTooltip(): String? = TreeSummaryText.tooltip(summary, summaryTooltip, sections)?.takeIf { summary.isNotEmpty() } ?: super.getTooltip()

    override fun shouldExpandByDefault(): Boolean = false
}

/**
 * A row of a file's outline under the file in the Changes tree, with its own rows as children, drawn as the outline
 * draws it.
 *
 * It is a helper node: the platform leaves it out of the selected and included changes, so selecting it selects no
 * change and the file's checkbox counts only the file. From 2025.3 it draws no commit checkbox of its own ([DeclarationCheckbox]). Opening it shows the file's diff with this row selected in the
 * outline ([DeclarationNodeAction]).
 */
class DeclarationNode internal constructor(val item: OutlineItem) : ChangesBrowserNode<OutlineItem>(item) {

    init {
        markAsHelperNode()
        DeclarationCheckbox.hide(this)
        item.children.forEach { add(DeclarationNode(it)) }
    }

    private val treeAncestors: Sequence<TreeNode> get() = generateSequence<TreeNode>(parent) { it.parent }

    /** The file row this row is under, or null once it is out of the tree. */
    val fileNode: SummaryChangeNode? get() = treeAncestors.firstNotNullOfOrNull { it as? SummaryChangeNode }

    /** The file row this row is under in any tree, the Changes tree or a review tree (changes-tree/09 R18). */
    val reviewRow: ReviewFileNode? get() = treeAncestors.firstNotNullOfOrNull { it as? ReviewFileNode }

    /** This row's place in the outline, to find it in the outline of the file's diff. */
    val path: OutlinePath get() = OutlinePath.of(generateSequence(this) { it.parent as? DeclarationNode }.map { it.item }.toList().asReversed())

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) {
        // changes-tree/02 R23: the platform reads the hide key after the row's text is drawn.
        DeclarationCheckbox.hide(this)
        appendItem(renderer, item)
    }

    override fun getTextPresentation(): String = item.label
}

/**
 * Opens a [DeclarationNode] on double-click or Enter: the file's diff, with the other changes of the tree next to it as
 * the platform's own diff action does, and the declaration selected in the outline once it is shown.
 *
 * [openDiff] is the platform action. When the action cannot be loaded, it opens the file's own diff without the
 * declaration context, so the click still shows a diff; it returns false only when no diff could be shown.
 */
class DeclarationNodeAction @JvmOverloads constructor(
    private val project: Project,
    private val openDiff: (Project, List<Change>, Int, Key<*>, Any) -> Boolean = ChangesDiff::show,
) : ChangesViewNodeAction {

    override fun createNodeHoverIcon(node: ChangesBrowserNode<*>): HoverIcon? = null

    override fun handleDoubleClick(node: ChangesBrowserNode<*>): Boolean =
        ApiGuard.run(GuardedFeature.CHANGES_TREE_HOOK, fallback = { false }) { open(node) }

    private fun open(node: ChangesBrowserNode<*>): Boolean {
        val declaration = node as? DeclarationNode ?: return false
        val change = declaration.fileNode?.userObject ?: return false
        val root = declaration.root as? ChangesBrowserNode<*> ?: return false
        val changes = VcsTreeModelData.allUnder(root).userObjects(Change::class.java).distinct()
        return openDiff(project, changes, changes.indexOf(change).coerceAtLeast(0), OutlinePath.KEY, declaration.path)
    }
}

/**
 * The structural summaries and outline rows of a project's changed files, computed one file at a time on a background
 * thread and cached by file, revisions, engine and analysis stamp. A file edited since its summary gets a new one.
 */
@Service(Service.Level.PROJECT)
class ChangesSummaryService(private val project: Project) : com.intellij.openapi.Disposable {

    /**
     * How many times indexing has ended. A summary whose pass was skipped while indexing, and that is stored only after
     * indexing ended, was not there for [dropUngroupedSummaries] to drop, so [compute] drops it itself (relationships/04 R19).
     */
    private val indexingEnds = AtomicLong()

    init {
        // changes-tree/09 R12: a mark set in an outline or a tree rebuilds every tree of the project without comparing.
        project.messageBus.connect(this).subscribe(ReviewedMarks.CHANGED, ReviewedMarks.Listener { rebuildTrees() })
        // relationships/04 R19: a summary whose usages could not be grouped while indexing is computed again after it.
        project.messageBus.connect(this).subscribe(DumbService.DUMB_MODE, object : DumbService.DumbModeListener {
            override fun exitDumbMode() = indexingEnded()
        })
    }

    /** Counts the end of indexing and drops the summaries computed without the reference pass (relationships/04 R19). */
    internal fun indexingEnded() {
        indexingEnds.incrementAndGet()
        dropUngroupedSummaries()
    }

    /** Test seam: runs on the summary thread just before a computed summary is stored. Production never sets it. */
    internal var beforeStore: (() -> Unit)? = null

    /**
     * Test seam: the reference pass the trees run; null uses [ReferencePass.run]. Production never sets it.
     */
    internal var passRunner: ((VirtualFile, ComparisonRequest, ComparisonResult) -> ReferencePass.Outcome)? = null

    /**
     * Forgets the summaries whose reference pass was skipped because the project was indexing, and rebuilds the trees,
     * which compute them again with the pass (relationships/04 R19).
     */
    internal fun dropUngroupedSummaries() {
        var dropped = false
        for (scope in scopes) {
            for ((key, entry) in scope.cache) {
                if (entry is Entry.Done && entry.summary?.usagesDeferred == true && scope.cache.remove(key, entry)) dropped = true
            }
        }
        if (dropped) rebuildTrees()
    }

    override fun dispose() = Unit

    /** Rebuilds the Changes tree and every review tree of the project from the cached summaries. */
    internal fun rebuildTrees() {
        if (project.isDisposed) return
        refreshChangesView(project)
        serviceIfCreatedApp()?.rebuildAll(project)
    }

    /**
     * The review progress of [summary] in [scope]'s tree: its marks from the project's store, or from the scope for a
     * file outside the project (changes-tree/09 R13, R19). The tree only reads them (R14).
     */
    fun review(summary: FileSummary, scope: SummaryScope): FileReview {
        val index = summary.review ?: return FileReview(null, scope, ReviewProgress.of(null, summary.items, emptyList()))
        return FileReview(index, scope, ReviewProgress.of(index, summary.items, marksOf(index, scope)))
    }

    /** The stored marks of the file of [index]. */
    internal fun marksOf(index: ReviewIndex, scope: SummaryScope): List<ReviewedMark> =
        index.fileKey?.let { ReviewedMarks.getInstance(project).marksFor(it) } ?: scope.localMarks[index.localKey].orEmpty()

    internal sealed interface Entry {
        data object Pending : Entry

        /**
         * A computed summary. [retryAt] is when a timed-out summary may be retried; [retried] records that the one retry
         * has run, and [retrying] keeps a queued retry from being queued again while the row still shows the old reason.
         */
        data class Done(
            val summary: FileSummary?,
            val retryAt: Long = Long.MAX_VALUE,
            val retried: Boolean = false,
            val retrying: Boolean = false,
            /** Whether the file is refactoring-only, kept beside the summary so the summary stays as it was (changes-tree/12). */
            val verdict: RefactoringVerdict? = null,
        ) : Entry
    }

    /** Which revision is absent in an added or deleted file. */
    internal enum class MissingSide { NONE, OLD, NEW }

    /**
     * What a summary was computed from: the file's paths, a version of each side, the engine, the confidence policy and
     * the analysis stamp. The stamp makes a result computed under older limits or an older engine layout land under an
     * older key instead of the current cache.
     */
    internal data class Key(
        val oldPath: String,
        val newPath: String,
        val oldVersion: String,
        val newVersion: String,
        val missingSide: MissingSide,
        val engineId: String,
        val confidence: String,
        val analysis: AnalysisStamp,
    )

    private val executor = AppExecutorUtil.createBoundedApplicationPoolExecutor("SMART Diff Changes summary", 1)
    private val scopes: MutableSet<SummaryScope> = ConcurrentHashMap.newKeySet()
    private val stampLock = Any()
    private var cacheStamp: AnalysisStamp? = null

    /** The Local Changes and Commit tree's scope: it keeps only the files of the last tree it was asked for. */
    internal val changesScope = SummaryScope(maxExtraEntries = 0) { refreshChangesView(project) }

    /**
     * The summaries of one tree (changes-tree/07): its own cache, the files it currently shows, and the tree rebuild
     * that arriving summaries ask for. The Changes tree has one, and each review tree instance gets one, so a tree never
     * evicts the summaries of another (R19). Besides the current files, a scope keeps up to [maxExtraEntries] summaries
     * of files it showed before, least recently shown first out, so a commit selected again is still cached (R18). Its
     * [generation] moves on whenever the set of current files changes; a queued computation for a file that left the
     * tree since is dropped before it reads any content (R17).
     */
    inner class SummaryScope internal constructor(
        private val maxExtraEntries: Int,
        /** Whether this scope is a tree's, whose changes are a change set (relationships/09 R3); an outline's is not. */
        internal val isTree: Boolean = true,
        private val refresh: () -> Unit,
    ) : com.intellij.openapi.Disposable {
        internal val cache = ConcurrentHashMap<Key, Entry>()

        /** Marks of files outside the project, kept only while this tree is open (changes-tree/09 R19). */
        internal val localMarks = ConcurrentHashMap<String, List<ReviewedMark>>()

        /** Rebuilds this scope's tree now, after a local mark changed. */
        internal fun rebuild() = refresh()
        private val extra = LinkedHashMap<Key, Unit>(16, 0.75f, true)
        /** Keys a clipboard action needs while a tree rebuild may change [current] (changes-tree/10 R14). */
        private val pinned = ConcurrentHashMap<Key, Int>()
        private val refreshScheduled = AtomicBoolean()

        @Volatile
        internal var current: Set<Key> = emptySet()
            private set

        /** The changes this scope's tree last asked for, in order: its change set (relationships/09 R3). */
        @Volatile
        internal var changes: List<Change> = emptyList()

        @Volatile
        internal var generation = 0L
            private set

        @Volatile
        var isDisposed = false
            private set

        init {
            scopes += this
        }

        /** Makes [keys] the current files; a file that left the tree is kept as an extra entry if it has a summary. */
        internal fun retain(keys: Set<Key>): Unit = synchronized(this) {
            if (keys == current) return
            generation++
            for (key in current) {
                if (key in keys) continue
                if (pinned.containsKey(key)) continue
                if (maxExtraEntries > 0 && cache[key] is Entry.Done) extra[key] = Unit else cache.remove(key)
            }
            keys.forEach { extra.remove(it) }
            current = keys
            val iterator = extra.keys.iterator()
            while (extra.size > maxExtraEntries && iterator.hasNext()) {
                cache.remove(iterator.next())
                iterator.remove()
            }
            // Entries of neither set, such as a computation that finished after its file left, are dropped.
            cache.keys.retainAll { it in keys || it in extra || pinned.containsKey(it) }
        }

        /** Pins [keys] without narrowing [current], so copying never evicts or cancels another file's summary. */
        internal fun pin(keys: Set<Key>): Long = synchronized(this) {
            keys.forEach { key -> pinned[key] = (pinned[key] ?: 0) + 1; extra.remove(key) }
            generation
        }

        /** Releases [keys] after copying, removing a pinned-only entry that no tree wants. */
        internal fun unpin(keys: Set<Key>): Unit = synchronized(this) {
            for (key in keys) {
                val count = (pinned[key] ?: 1) - 1
                if (count > 0) pinned[key] = count else {
                    pinned.remove(key)
                    if (key !in current && key !in extra) cache.remove(key)
                }
            }
        }

        /** Whether a queued computation of [key] that was queued at [queuedAt] must still run. */
        internal fun wants(key: Key, queuedAt: Long): Boolean =
            !isDisposed && cache.containsKey(key) && (queuedAt == generation || key in current || pinned.containsKey(key))

        internal fun clear(): Unit = synchronized(this) {
            cache.clear()
            extra.clear()
            pinned.clear()
            current = emptySet()
            generation++
        }

        /** Rebuilds this scope's tree once for the summaries that arrived within [REFRESH_DELAY_MILLIS]. */
        internal fun scheduleRefresh() {
            if (isDisposed || !refreshScheduled.compareAndSet(false, true)) return
            AppExecutorUtil.getAppScheduledExecutorService().schedule({
                refreshScheduled.set(false)
                if (!project.isDisposed && !isDisposed) refresh()
            }, REFRESH_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        }

        override fun dispose() {
            isDisposed = true
            scopes -= this
            synchronized(this) {
                cache.clear()
                extra.clear()
                pinned.clear()
                current = emptySet()
            }
            localMarks.clear()
        }

        /** The number of summaries this scope holds, for tests. */
        @TestOnly
        internal fun size(): Int = cache.size
    }

    /**
     * A new scope for one review tree, disposed with [parent]. [refresh] rebuilds that tree, at most once per
     * [REFRESH_DELAY_MILLIS], when summaries arrive.
     */
    fun createScope(
        parent: com.intellij.openapi.Disposable,
        refresh: () -> Unit,
        maxExtraEntries: Int = MAX_EXTRA_ENTRIES,
        isTree: Boolean = true,
    ): SummaryScope = SummaryScope(maxExtraEntries, isTree, refresh).also { com.intellij.openapi.util.Disposer.register(parent, it) }

    /**
     * The summary of each of [changes], or null where it is not known yet or there is none: a file without an engine, a
     * binary or unsupported file, or an added or deleted file with no reported changes. A file the engine could not analyze
     * (`FAILED` or `TOO_LARGE`) gets a summary that says why, with no declaration rows. Unknown summaries are computed in
     * the background, and the tree is refreshed when they are ready. A timed-out summary stays visible while one retry is
     * queued; a second timeout is kept. Files that are no longer in [changes] are forgotten.
     */
    fun summaries(changes: List<Change>): List<FileSummary?> = summaries(changes, changesScope)

    /** [summaries] for the tree of [scope]; only that scope's files are kept or forgotten. */
    fun summaries(changes: List<Change>, scope: SummaryScope): List<FileSummary?> {
        if (scope.isDisposed) return changes.map { null }
        val stamp = currentAnalysisStamp()
        useStamp(stamp)
        val requests = changes.map { request(it, stamp) }
        scope.changes = changes
        scope.retain(requests.mapNotNullTo(LinkedHashSet()) { it?.key })
        val generation = scope.generation
        return requests.map { request -> request?.let { enqueue(it, scope, generation) }?.summary }
    }

    /**
     * Whether the summary of each of [changes] in [scope] is still to come: queued, being computed, or not asked for
     * yet; read from the cache without queuing anything. A computed entry is final even when it has no summary, as for a
     * file without an engine, an unreadable side or an added file with no changes, and so is a change that needs no
     * summary at all (changes-tree/16 R4, R6).
     */
    fun pending(changes: List<Change>, scope: SummaryScope): List<Boolean> {
        if (scope.isDisposed) return changes.map { false }
        val stamp = currentAnalysisStamp()
        return changes.map { change -> request(change, stamp)?.let { scope.cache[it.key] !is Entry.Done } ?: false }
    }

    /**
     * The refactoring-only verdict of each of [changes] in [scope], in the same order as [summaries] and read from the
     * same cache without queuing anything; null where the file is not refactoring-only or not computed yet
     * (changes-tree/12 R12, R14).
     */
    fun verdicts(changes: List<Change>, scope: SummaryScope): List<RefactoringVerdict?> {
        if (scope.isDisposed) return changes.map { null }
        val stamp = currentAnalysisStamp()
        return changes.map { change -> request(change, stamp)?.let { (scope.cache[it.key] as? Entry.Done)?.verdict } }
    }

    /**
     * Queues [request] in [scope] unless it is computed or pending, and queues the one retry of a timed-out summary that
     * is due. Returns the computed entry, or null while it is pending.
     */
    private fun enqueue(request: Request, scope: SummaryScope, generation: Long): Entry.Done? {
        return when (val entry = scope.cache.putIfAbsent(request.key, Entry.Pending)) {
            null -> {
                executor.execute { compute(request, scope, generation) }
                null
            }
            Entry.Pending -> null
            is Entry.Done -> {
                val due = !entry.retrying && !entry.retried && entry.retryAt <= System.currentTimeMillis()
                // Only the caller that claims the retry queues it, so two threads that see the same entry retry once.
                if (due && scope.cache.replace(request.key, entry, entry.copy(retrying = true))) {
                    executor.execute { compute(request, scope, generation, retry = true) }
                }
                entry
            }
        }
    }

    /**
     * What the tree can show for [change] right now, without starting a comparison, evicting another entry or reading
     * revision content. [Fresh] carries the current summary; [Stale] means an older summary is still in the cache after
     * an edit; [Pending] means the current summary is being computed; [None] means there is no summary for the file.
     */
    internal fun snapshot(change: Change): SummarySnapshot {
        val request = request(change, currentAnalysisStamp()) ?: return SummarySnapshot.None
        return when (val entry = changesScope.cache[request.key]) {
            is Entry.Done -> entry.summary?.let(SummarySnapshot::Fresh) ?: SummarySnapshot.None
            Entry.Pending -> if (hasOtherEntry(request.key)) SummarySnapshot.Stale else SummarySnapshot.Pending
            null -> if (hasOtherEntry(request.key)) SummarySnapshot.Stale else SummarySnapshot.None
        }
    }

    /** Whether the cache has an entry for the same paths under another key, such as the previous document version. */
    private fun hasOtherEntry(key: Key): Boolean =
        changesScope.cache.keys.any { it != key && it.oldPath == key.oldPath && it.newPath == key.newPath }

    /** Applies the current analysis stamp; the cache is dropped when it differs from the stamp it was computed under. */
    fun settingsChanged() = useStamp(currentAnalysisStamp())

    /** Forgets every summary, for example after the analysis limits changed. */
    fun clear() {
        synchronized(stampLock) {
            scopes.forEach { it.clear() }
            cacheStamp = null
        }
    }

    private fun useStamp(stamp: AnalysisStamp) {
        synchronized(stampLock) {
            if (cacheStamp != stamp) {
                scopes.forEach { it.clear() }
                cacheStamp = stamp
            }
        }
    }

    /** What the current summaries depend on, as opposed to how the tree displays them. */
    internal fun currentAnalysisStamp(): AnalysisStamp {
        val settings = SmartDiffSettings.getInstance()
        return AnalysisStamp(
            settings.analysisRevision,
            EngineDefaults.getInstance().revision,
            settings.confidence.format(),
            GeneratedFiles.getInstance(project).revision,
        )
    }

    /**
     * The values that change what a summary contains. A display toggle or filter does not move them. [generated] is the
     * attribute files' revision, so an edited `.gitattributes` computes the summaries again (changes-tree/08 R18).
     */
    internal data class AnalysisStamp(
        val settingsRevision: Long,
        val engineRevision: Long,
        val confidence: String,
        val generated: Long = 0,
    )

    /** Waits until every summary requested so far is computed. */
    @TestOnly
    fun waitForSummaries() {
        executor.submit {}.get(30, TimeUnit.SECONDS)
    }

    /**
     * Computes and waits for [changes] in the Changes tree's scope, on a background thread (changes-tree/10 R14).
     * [cancellation] is checked while the one-file-at-a-time executor works; cancellation copies nothing.
     */
    fun awaitSummaries(changes: List<Change>, cancellation: Cancellation): List<FileSummary?> =
        awaitSummaries(changes, changesScope, cancellation)

    /**
     * [awaitSummaries] in one review tree's [scope]. It pins and queues only [changes], without replacing the files the
     * tree retains, so copying cannot evict ready summaries or cancel another pending file (changes-tree/10 R14).
     */
    fun awaitSummaries(changes: List<Change>, scope: SummaryScope, cancellation: Cancellation): List<FileSummary?> {
        if (scope.isDisposed) return changes.map { null }
        val stamp = currentAnalysisStamp()
        useStamp(stamp)
        val requests = changes.map { request(it, stamp) }
        val keys = requests.mapNotNullTo(LinkedHashSet()) { it?.key }
        val generation = scope.pin(keys)
        try {
            for (request in requests) {
                if (request != null) enqueue(request, scope, generation)
            }
            while (requests.any { request -> request != null && scope.cache[request.key] == Entry.Pending }) {
                cancellation.checkCanceled()
                Thread.sleep(AWAIT_POLL_MILLIS)
            }
            cancellation.checkCanceled()
            return requests.map { request -> (request?.let { scope.cache[it.key] } as? Entry.Done)?.summary }
        } finally {
            scope.unpin(keys)
        }
    }

    /** The answer of [refactoringOnly]: the commit details' row for the changes, or none. */
    internal class CommitVerdict(val row: RefactoringOnlyRow?)

    /**
     * The `Refactoring only` row that the commit details would show for the [changes] of one commit, computed on the
     * calling background thread without a tree (changes-tree/14 R2). It stops at the first file that keeps the commit
     * unmarked, takes the summaries a tree already has, and stores none. Null when the answer may differ later: a file
     * cannot be read now, its comparison or the grouping of its renamed usages ran out of time, or the project is
     * indexing.
     */
    internal fun refactoringOnly(changes: List<Change>): CommitVerdict? {
        val stamp = currentAnalysisStamp()
        val summaries = mutableListOf<FileSummary?>()
        val verdicts = mutableListOf<RefactoringVerdict>()
        for (change in changes) {
            val request = request(change, stamp) ?: return CommitVerdict(null)
            val known = computedElsewhere(request.key, null)?.takeUnless { it.summary?.retryable == true }
            val (summary, verdict, unreadable) = known?.let { Summarized(it.summary, it.verdict) } ?: summarize(request)
            if (unreadable || summary?.usagesDeferred == true || summary?.retryable == true) return null
            summaries += summary
            verdicts += verdict ?: return CommitVerdict(null)
        }
        val links = CrossFileMoveService.annotateWithLinks(project, changes, summaries).second
        return CommitVerdict(RefactoringOnly.of(verdicts, links, SmartDiffSettings.getInstance().rewriteOnlyRules))
    }

    /** One file to summarize; [languageId] is null for a file with no engine, which is only checked for being generated. */
    private class Request(
        val key: Key,
        val change: Change,
        val languageId: String?,
        val fileName: String,
        val missingSide: MissingSide,
    )

    private fun request(change: Change, stamp: AnalysisStamp): Request? {
        val old = change.beforeRevision
        val new = change.afterRevision
        val (missingSide, existing) = when {
            old != null && new != null -> MissingSide.NONE to new
            old == null && new != null -> MissingSide.OLD to new
            old != null && new == null -> MissingSide.NEW to old
            else -> return null
        }
        val fileName = existing.file.name
        val fileType = FileTypeRegistry.getInstance().getFileTypeByFileName(fileName)
        // ADR 0015: a file without language support takes its Tree-sitter language from its name (engines/05 R6).
        val engineLanguage = EngineLanguage.of((fileType as? LanguageFileType)?.language?.id, fileName)
        val engine = engineLanguage?.let { EngineRegistry.getInstance(project).select(it).selected }
        // changes-tree/08 R12, R17: a file with no engine is only checked for being generated, and only while that is on.
        // A binary or unknown file type has no header to read; its name or its attributes can still mark it.
        if (engine == null) {
            if (!SmartDiffSettings.getInstance().markGeneratedFiles) return null
            if (fileType.isBinary && GeneratedFiles.getInstance(project).source(existing.file.path, fileName, null) == null) return null
        }
        val languageId = if (engine == null) null else engineLanguage
        val engineId = engine?.id?.value ?: NO_ENGINE
        val key = Key(
            (old ?: existing).file.path,
            (new ?: existing).file.path,
            old?.let { version(it) } ?: MISSING_VERSION,
            new?.let { version(it) } ?: MISSING_VERSION,
            missingSide,
            engineId,
            stamp.confidence,
            stamp,
        )
        return Request(key, change, languageId, fileName, missingSide)
    }

    private fun compute(request: Request, scope: SummaryScope, queuedAt: Long, retry: Boolean = false) {
        if (project.isDisposed) return
        val cache = scope.cache
        // A file that left its tree since this was queued is not compared, and is asked for again if it comes back.
        if (!scope.wants(request.key, queuedAt)) {
            cache.remove(request.key, Entry.Pending)
            return
        }
        val indexingEndsBefore = indexingEnds.get()
        // relationships/09: a summary another tree already computed for the same key is taken instead of comparing again.
        val shared = computedElsewhere(request.key, scope)
        if (shared != null) {
            val current = cache[request.key] ?: return
            store(scope, request.key, current, shared, indexingEndsBefore)
            return
        }
        val (summary, verdict) = try {
            summarize(request)
        } catch (e: ProcessCanceledException) {
            cache.remove(request.key)
            return
        } catch (e: CancellationException) {
            cache.remove(request.key)
            return
        } catch (e: Exception) {
            thisLogger().warn("Cannot summarize ${request.key.newPath}", e)
            Summarized(null)
        }
        // Only an entry still requested is stored, so a file that left the tree meanwhile is not kept.
        val current = cache[request.key] ?: return
        val retryable = summary?.retryable == true && !retry
        val next = Entry.Done(
            summary,
            retryAt = if (retryable) System.currentTimeMillis() + RETRY_DELAY_MILLIS else Long.MAX_VALUE,
            retried = retry || !retryable,
            verdict = verdict,
        )
        store(scope, request.key, current, next, indexingEndsBefore)
    }

    /**
     * Stores [next] in place of [current] and asks the tree to refresh. A summary whose reference pass was skipped while
     * indexing is dropped again when indexing ended since [indexingEndsBefore], so the tree asks for it and the pass runs
     * (relationships/04 R19). The count is read after storing: an end of indexing either counts before that read, or
     * drops the stored entry itself.
     */
    private fun store(scope: SummaryScope, key: Key, current: Entry, next: Entry.Done, indexingEndsBefore: Long) {
        beforeStore?.invoke()
        if (!scope.cache.replace(key, current, next)) return
        if (next.summary?.usagesDeferred == true && indexingEnds.get() != indexingEndsBefore) scope.cache.remove(key, next)
        scope.scheduleRefresh()
    }

    /**
     * The summary of [request], or null when a side cannot be read. A comparison over the time limit becomes a failed
     * result; a file over a limit or not analyzed gets a reason and no declaration rows. An added or deleted file
     * compares the existing side with an empty missing side (changes-tree/06).
     */
    private fun summarize(request: Request): Summarized {
        val settings = SmartDiffSettings.getInstance()
        val engine = request.languageId?.let { EngineRegistry.getInstance(project).findEngine(EngineId(request.key.engineId)) }
        // changes-tree/08 R11, R14: a generated file is decided before any comparison; its header is read only when the
        // path and the name do not decide it.
        // Each side is read at most once: the header check and the comparison share the text.
        val oldContent by lazy(LazyThreadSafetyMode.NONE) { content(request.change.beforeRevision) }
        val newContent by lazy(LazyThreadSafetyMode.NONE) { content(request.change.afterRevision) }
        val generated = if (settings.markGeneratedFiles) {
            val existing = request.change.afterRevision ?: request.change.beforeRevision
            val text = { if (request.change.afterRevision != null) newContent else oldContent }
            GeneratedFiles.getInstance(project).source(existing?.file?.path, request.fileName, text)
        } else {
            null
        }
        if (generated != null && (!settings.summarizeGeneratedFiles || engine == null)) {
            return Summarized(FileSummary(GENERATED, emptyList(), tooltip = generated.label))
        }
        if (engine == null) return Summarized(null)
        val languageId = request.languageId ?: return Summarized(null)
        val (oldText, newText) = when (request.missingSide) {
            MissingSide.NONE -> {
                val old = oldContent ?: return Summarized(null, unreadable = true)
                val new = newContent ?: return Summarized(null, unreadable = true)
                old to new
            }
            MissingSide.OLD -> {
                val new = newContent ?: return Summarized(null, unreadable = true)
                "" to new
            }
            MissingSide.NEW -> {
                val old = oldContent ?: return Summarized(null, unreadable = true)
                old to ""
            }
        }
        val limits = settings.limits
        val comparison = ComparisonRequest(
            oldText, newText, languageId, request.fileName, limits,
            confidence = settings.confidence, useStructureViewFallback = settings.useStructureViewFallback,
            // relationships/08 out of scope: the Changes tree does not list code moves.
            detectCodeMoves = false,
        )
        val deadline = Deadline(limits.timeoutMillis)
        val engineResult = try {
            compareSafely(engine, comparison, deadline)
        } catch (e: ProcessCanceledException) {
            timedOut(engine, deadline, limits) ?: throw e
        } catch (e: CancellationException) {
            timedOut(engine, deadline, limits) ?: throw e
        }
        // changes-tree/12 R12: a generated file is never refactoring-only, whatever "Mark generated files" is set to; with
        // the setting off it is decided here from the texts already read, and the summary stays as the setting says.
        val generatedAnyway = generated ?: if (settings.markGeneratedFiles) null else {
            val existing = request.change.afterRevision ?: request.change.beforeRevision
            GeneratedFiles.getInstance(project).source(existing?.file?.path, request.fileName) {
                if (request.change.afterRevision != null) newText else oldText
            }
        }
        // relationships/04 R19: a file whose result has a high-confidence rename gets the reference pass, as its diff does,
        // so renamed usages read `usages renamed` here too; any other file keeps the engine's result at no extra cost.
        // A pass that ran out of time is retried once, as a timed-out comparison is; one skipped while the project was
        // indexing is computed again when indexing ends.
        val outcome = groupUsages(request, comparison, engineResult, languageId)
        val pass = outcome?.takeIf { it.status == ReferencePass.Status.GROUPED }
        val passTimedOut = outcome?.status == ReferencePass.Status.TIMED_OUT
        val usagesDeferred = outcome?.dumb == true
        val result = pass?.result ?: engineResult
        val policy = pass?.whitespacePolicy ?: WhitespacePolicy.INSIGNIFICANT
        val verdict = if (generatedAnyway != null) null else refactoringVerdict(result, oldText, newText, request.missingSide == MissingSide.NONE)
        val text = summary(result, oldText, newText, policy)?.let { if (generated != null) "$GENERATED · $it" else it } ?: return Summarized(null, verdict)
        // An added or deleted file whose analyzed result reports no changes keeps the platform row (changes-tree/06 R10).
        // Decide on the result, not the summary's wording; a failed or too-large file keeps its reason instead.
        val analyzed = result.status == Status.ANALYZED || result.status == Status.PARTIAL
        if (request.missingSide != MissingSide.NONE && analyzed && !OutlineModel.hasChanges(result)) return Summarized(null)
        val items = if (analyzed) {
            OutlineModel.build(result, oldText, newText, SmartDiffSettings.getInstance().formattingOnlyInline, whitespacePolicy = policy)
        } else {
            emptyList()
        }
        // changes-tree/09 details: keep the paths and fingerprints of the markable nodes, not the texts.
        val review = if (analyzed) {
            val path = (request.change.afterRevision ?: request.change.beforeRevision)?.file?.path
            path?.let { ReviewIndex.of(project, it, result, comparison, WhitespacePolicy.INSIGNIFICANT, ReviewContexts.of(project, request.change)) }
        } else {
            null
        }
        // relationships/09 R2: the removed and added declarations another file's moves are matched against.
        val scanned = if (analyzed) CrossFileMoves.scan(items, oldText, newText) else null
        val summary = FileSummary(
            text, items,
            retryable = (result.status == Status.FAILED && isTimedOut(result)) || passTimedOut,
            tooltip = generated?.label,
            review = review,
            candidates = scanned?.candidates.orEmpty(),
            types = scanned?.types.orEmpty(),
            analyzed = analyzed && generated == null,
            relationships = if (analyzed) result.relationships else emptyList(),
            usagesDeferred = usagesDeferred,
        )
        return Summarized(summary, verdict)
    }

    /**
     * The reference pass's outcome for a file whose [result] has a rename it can group, or null for every other file
     * (relationships/04 R3, R19). It stops after the pass's own budget; a file outside the project or an indexing
     * project gives an outcome that keeps the engine's result.
     */
    private fun groupUsages(request: Request, comparison: ComparisonRequest, result: ComparisonResult, languageId: String): ReferencePass.Outcome? {
        if (!ReferencePass.supports(languageId) || !ReferencePass.hasGroupableRename(result)) return null
        val file = (request.change.afterRevision ?: request.change.beforeRevision)?.file?.virtualFile ?: return null
        return try {
            passRunner?.invoke(file, comparison, result) ?: ReferencePass.run(project, file, comparison, result, Cancellation.NONE)
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            thisLogger().warn("Cannot group renamed usages for the Changes tree", e)
            null
        }
    }

    /** A file's summary, as the trees show it, its refactoring-only verdict (changes-tree/12), and whether a side could not be read. */
    private data class Summarized(val summary: FileSummary?, val verdict: RefactoringVerdict? = null, val unreadable: Boolean = false)

    /**
     * The refactoring-only verdict of one compared file (changes-tree/12 R6 to R12); a failure to decide gives no
     * verdict, so it never adds a row.
     */
    private fun refactoringVerdict(result: ComparisonResult, oldText: CharSequence, newText: CharSequence, bothSides: Boolean): RefactoringVerdict? =
        try {
            RefactoringOnly.verdict(result, oldText, newText, sameFile = bothSides)
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            thisLogger().warn("Cannot decide whether a file is refactoring-only", e)
            null
        }

    /** A summary of [key] that another scope holds, computed and not waiting for a retry. */
    private fun computedElsewhere(key: Key, scope: SummaryScope?): Entry.Done? =
        scopes.firstNotNullOfOrNull { other ->
            if (other === scope || other.isDisposed) null else (other.cache[key] as? Entry.Done)?.takeIf { it.retried || it.retryAt == Long.MAX_VALUE }
        }

    /** The change sets the trees last asked for (relationships/09 R3); an outline's own scope is not a tree's. */
    internal fun changeSets(): List<List<Change>> =
        scopes.filter { it.isTree && !it.isDisposed && it.changes.isNotEmpty() }.map { it.changes }

    /** A failed result for the time limit, or null when the cancellation came from somewhere else, such as project disposal. */
    private fun timedOut(engine: ComparisonEngine, deadline: Deadline, limits: Limits): ComparisonResult? =
        if (deadline.timedOut) ComparisonResult.timedOut(engine, limits.timeoutMillis) else null

    private fun content(revision: ContentRevision?): String? = try {
        revision?.content
    } catch (e: VcsException) {
        null
    }

    /** Cancels a comparison that takes longer than the analysis time limit. */
    private class Deadline(timeoutMillis: Long) : Cancellation {
        private val deadline = System.nanoTime() + timeoutMillis * 1_000_000

        /** Whether this deadline canceled the comparison, as opposed to a cancellation from somewhere else. */
        @Volatile
        var timedOut = false
            private set

        override fun checkCanceled() {
            if (System.nanoTime() - deadline > 0) {
                timedOut = true
                throw ProcessCanceledException()
            }
        }
    }

    companion object {
        const val REFRESH_DELAY_MILLIS = 300L

        /** Summaries a review tree's scope keeps for files it no longer shows: four full trees of [ChangesSummaryModifier.MAX_FILES]. */
        const val MAX_EXTRA_ENTRIES = 2000

        /** How often a clipboard action checks its cancellable pending summaries (changes-tree/10 R14). */
        internal const val AWAIT_POLL_MILLIS = 25L

        /** How long a timed-out summary stays visible before its one retry is queued. */
        internal const val RETRY_DELAY_MILLIS = 1_000L

        /** The trees' text for a generated file (changes-tree/08 R11). */
        const val GENERATED = "generated"

        /** The engine id of a key for a file with no engine, which is only checked for being generated (R12). */
        private const val NO_ENGINE = ""

        /** Version placeholder for the side that does not exist in an added or deleted file. */
        private const val MISSING_VERSION = "missing"

        fun getInstance(project: Project): ChangesSummaryService = project.service()

        /**
         * The version key of [revision]: its revision number, or for the current content of a local file its modification
         * stamp, so a summary is recomputed after every edit. A local file that is gone has no state to compare, so it
         * is just `local`.
         */
        internal fun version(revision: ContentRevision): String {
            // The current content of a local file has the null revision number; other revisions name their commit.
            if (revision.revisionNumber !== VcsRevisionNumber.NULL) return revision.revisionNumber.asString()
            // CurrentContentRevision hid an invalid file behind a null VirtualFile; a ContentRevision's path does not.
            val file = revision.file.virtualFile?.takeIf { it.isValid } ?: return "local"
            val stamp = FileDocumentManager.getInstance().getCachedDocument(file)?.modificationStamp ?: file.modificationStamp
            return "local:$stamp"
        }

        /**
         * The text shown after a file: the outline's summary line, such as `2 changed · 1 added`, or why the engine did
         * not analyze it. Null only for [Status.UNSUPPORTED], where the file gets no summary.
         */
        fun summary(
            result: ComparisonResult,
            oldText: CharSequence = "",
            newText: CharSequence = "",
            whitespacePolicy: WhitespacePolicy = WhitespacePolicy.INSIGNIFICANT,
        ): String? = when (result.status) {
            Status.ANALYZED, Status.PARTIAL ->
                OutlineModel.summary(result, oldText = oldText, newText = newText, whitespacePolicy = whitespacePolicy)
                    .replaceFirstChar { it.lowercase() }
            Status.TOO_LARGE -> "not analyzed: too large"
            Status.FAILED -> when {
                isTimedOut(result) -> "not analyzed: timed out"
                result.fallbackReason?.contains("could not be parsed") == true -> "not analyzed: parse errors"
                else -> "not analyzed: analysis failed"
            }
            Status.UNSUPPORTED -> null
        }

        /** Whether [result] is the failed result for a comparison over its time limit. */
        fun isTimedOut(result: ComparisonResult): Boolean =
            result.status == Status.FAILED && result.fallbackReason?.startsWith(ComparisonResult.TIMEOUT_REASON) == true
    }
}

/**
 * What the Changes tree shows for a file: its summary line, such as `2 changed · 1 added`, or the reason it was not
 * analyzed, and its outline's top-level rows. The rows are the outline's own (§10) without either change type filter,
 * so the tree can apply its own filter and the summary can count every change. A row that carries a reason has no
 * declaration rows. A [retryable] summary stays visible while one retry is pending.
 */
class FileSummary(
    val text: String,
    val items: List<OutlineItem>,
    val retryable: Boolean = false,
    /** The tooltip of [text], such as `generated: lock file` (changes-tree/08 R13); null for no tooltip. */
    val tooltip: String? = null,
    /** What the tree needs to match reviewed marks; null for a file with a reason or `generated` (changes-tree/09 R10). */
    val review: ReviewIndex? = null,
    /** The file's removed and added declarations, for cross-file moves (relationships/09 R2); empty when not analyzed. */
    val candidates: List<MoveCandidate> = emptyList(),
    /**
     * The file's class, interface, trait, object, enum and record rows, for pull up and push down (relationships/14 R14)
     * and extracted groups (relationships/15); empty when not analyzed.
     */
    val types: List<CrossFileType> = emptyList(),
    /** Whether the engine analyzed the file, fully or in part; false for a reason, a failure or `generated` (changes-tree/11 R18). */
    val analyzed: Boolean = false,
    /** The analyzed result's relationships, unfiltered, for Copy and Insert Refactorings (changes-tree/11 R6, R16). */
    val relationships: List<Relationship> = emptyList(),
    /** Whether renamed usages were not grouped because the project was indexing, so it is computed again after (relationships/04 R19). */
    val usagesDeferred: Boolean = false,
) {
    /** A copy with [items] in place of the rows, such as the rows with cross-file move notes (relationships/09 R13). */
    fun withItems(items: List<OutlineItem>): FileSummary =
        FileSummary(text, items, retryable, tooltip, review, candidates, types, analyzed, relationships, usagesDeferred)
}

/**
 * What [ChangesSummaryService.snapshot] finds for one change without computing anything: a summary for the current
 * document version, an older summary that an edit made stale, a summary still being computed, or no summary at all.
 */
internal sealed interface SummarySnapshot {
    data class Fresh(val summary: FileSummary) : SummarySnapshot

    data object Stale : SummarySnapshot

    data object Pending : SummarySnapshot

    data object None : SummarySnapshot
}

/** The review tree watcher, if it was started. */
private fun serviceIfCreatedApp(): ReviewTreeWatcher? =
    com.intellij.openapi.application.ApplicationManager.getApplication().serviceIfCreated<ReviewTreeWatcher>()

/** Rebuilds the Local Changes and Commit tree, which asks [ChangesSummaryModifier] again. */
internal fun refreshChangesView(project: Project) {
    project.messageBus.syncPublisher(ChangesViewModifier.TOPIC).updated()
}

/**
 * Shows or hides the summaries in every open project when the SMART Diff settings change. A change that only turns
 * following on or off applies the analysis stamp but does not rebuild the tree (settings/01 R14, R15).
 */
class ChangesSummarySettingsListener : SmartDiffSettings.Listener {
    private var lastTreeRevision = SmartDiffSettings.getInstance().treeRevision
    private var lastAnalysisRevision = SmartDiffSettings.getInstance().analysisRevision
    private var lastEngineRevision = EngineDefaults.getInstance().revision
    private var lastConfidence = SmartDiffSettings.getInstance().confidence.format()

    override fun settingsChanged() {
        val settings = SmartDiffSettings.getInstance()
        val engineRevision = EngineDefaults.getInstance().revision
        val confidence = settings.confidence.format()
        val projects = ProjectManager.getInstance().openProjects.filterNot { it.isDisposed }
        for (project in projects) project.serviceIfCreated<ChangesSummaryService>()?.settingsChanged()
        // The analysis stamp above still notices engine, limit and layout changes made before this listener existed.
        val treeChanged = settings.treeRevision != lastTreeRevision
        val analysisChanged = settings.analysisRevision != lastAnalysisRevision ||
            engineRevision != lastEngineRevision || confidence != lastConfidence
        lastTreeRevision = settings.treeRevision
        lastAnalysisRevision = settings.analysisRevision
        lastEngineRevision = engineRevision
        lastConfidence = confidence
        if (!treeChanged && !analysisChanged) return
        for (project in projects) refreshChangesView(project)
        // The review trees follow the same settings and filter (changes-tree/07 R12, R13).
        serviceIfCreatedApp()?.let { watcher -> projects.forEach(watcher::rebuildAll) }
    }
}
