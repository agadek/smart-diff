package io.github.agadek.smartdiff.ui.changes

import com.intellij.diff.requests.DiffRequest
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.components.serviceIfCreated
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserChangeNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.SimpleTextAttributes
import com.intellij.util.FontUtil
import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.PendingOutlineReveal
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.readableOn
import io.github.agadek.smartdiff.ui.secondaryAttributes
import org.jetbrains.annotations.TestOnly
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.HierarchyEvent
import java.beans.PropertyChangeListener
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/**
 * One kind of review tree, such as the Git log's commit details or the changes of a GitHub pull request
 * (changes-tree/07, ADR 0013). Each adapter lives in its own optional descriptor, so the plugin loads without it (R21).
 */
interface ReviewTreeAdapter {

    /** A short name for logs. */
    val name: String

    /** Whether [tree], a changes tree that was just shown, is one of this adapter's trees. Called on the EDT. */
    fun accepts(tree: ChangesTree): Boolean

    /**
     * The change that [node]'s diff compares (R4), or null when [node] is not a file node of this tree. It must not read
     * revision content: the summary executor reads it later (R16).
     */
    fun changeOf(tree: ChangesTree, node: ChangesBrowserNode<*>): Change?

    /**
     * Opens the diff of [change], the file row [node] of [tree], summarized or plain, with [path] selected in the outline
     * (R10), or without a selection when that is not possible (R11). Returns whether a diff was shown.
     */
    fun open(tree: ChangesTree, node: ChangesBrowserNode<*>, change: Change, path: OutlinePath): Boolean

    /** Whether [request] is a file's diff in a pull or merge request this adapter's trees show (outline/12 R18). */
    fun isPullRequestDiff(request: DiffRequest): Boolean = false

    /** Whether this tree gets the `Refactoring only` row (changes-tree/12 R1); only the Git log's commit details do. */
    val marksRefactoringOnly: Boolean get() = false

    /** Whether this adapter's trees show pull or merge requests, whose files can be ticked "Viewed" (changes-tree/15 R1). */
    val hasViewedFiles: Boolean get() = false

    /** The "Viewed" ticks of the request [tree] shows, or null while they cannot be reached, as in a hidden tree. */
    fun viewedFiles(tree: ChangesTree): ViewedFiles? = null

    /** What the tree's files are, as the end-of-review panel names them, such as `pull request` (outline/55 R6). */
    val changeSetKind: String get() = "commit"

    companion object {
        val EP_NAME: ExtensionPointName<ReviewTreeAdapter> = ExtensionPointName.create("io.github.agadek.smartdiff.reviewTreeAdapter")
    }
}

/**
 * A file row of a review tree with its structural summary. It keeps the platform node's user object, so the tree's
 * selected changes, diff preview and actions see the same change (R14), and draws as that node does, followed by the
 * summary in grey. It starts collapsed.
 *
 * A platform change row is replaced by a [ReviewSummaryChangeNode], which is itself a change node: the Git log's diff
 * preview, opened by a double-click or Enter, only takes change nodes, so a plain node would open nothing
 * (changes-tree/07 R24). Any other row, such as a pull request file, is replaced by a [ReviewSummaryObjectNode].
 */
sealed interface ReviewSummaryNode : ReviewFileNode {
    /** The platform node this row replaces. */
    val original: ChangesBrowserNode<*>
    val change: Change
    val summary: String
    /** The summary's tooltip, such as `generated: lock file` (changes-tree/08 R13). */
    val summaryTooltip: String?
    /** The unfiltered summary used by Copy Structural Summary (changes-tree/10 R10). */
    val fileSummary: FileSummary?
    /** Whether the summary counts sections, for a Markdown file (changes-tree/01 R19). */
    val sections: Boolean

    /** This row as a tree node; both implementations are one. */
    val node: ChangesBrowserNode<*> get() = this as ChangesBrowserNode<*>

    /** Draws [original] followed by the summary. */
    fun renderRow(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) {
        original.render(renderer, selected, expanded, hasFocus)
        if (summary.isNotEmpty()) TreeSummaryText.render(renderer, FontUtil.spaceAndThinSpace(), summary, summaryTooltip, review?.progress, selected, sections)
    }
}

/** A summary row for [original]: a change node when [original] is one, as in the Git log (changes-tree/07 R24). */
internal fun ReviewSummaryNode(
    original: ChangesBrowserNode<*>,
    change: Change,
    summary: String,
    tooltip: String? = null,
    review: FileReview? = null,
    fileSummary: FileSummary? = null,
): ReviewSummaryNode =
    if (original is ChangesBrowserChangeNode) ReviewSummaryChangeNode(original, change, summary, tooltip, review, fileSummary)
    else ReviewSummaryObjectNode(original, change, summary, tooltip, review, fileSummary)

/** The summary row of a platform change row; see [ReviewSummaryNode]. */
class ReviewSummaryChangeNode internal constructor(
    override val original: ChangesBrowserChangeNode,
    override val change: Change,
    override val summary: String,
    override val summaryTooltip: String?,
    /** The file's review progress in this tree (changes-tree/09 R18). */
    override val review: FileReview?,
    override val fileSummary: FileSummary?,
) : ChangesBrowserChangeNode(null, original.userObject, null), ReviewSummaryNode {

    override val sections: Boolean = TreeSummaryText.countsSections(change)

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) =
        renderRow(renderer, selected, expanded, hasFocus)

    /** The platform's tooltip of a change row, or the summary's when it has one (changes-tree/08 R13). */
    override fun getTooltip(): String? =
        TreeSummaryText.tooltip(summary, summaryTooltip, sections)?.takeIf { summary.isNotEmpty() } ?: original.tooltip

    override fun getTextPresentation(): String = original.textPresentation

    override fun getSortWeight(): Int = original.sortWeight

    /** Counted as a file, as the node it replaces, so the directory counts stay the platform's (R14). */
    override fun isFile(): Boolean = true

    override fun getBackgroundColor(project: Project): java.awt.Color? = original.getBackgroundColor(project)

    override fun shouldExpandByDefault(): Boolean = false

    override fun toString(): String = original.toString()
}

/** The summary row of any other platform row, such as a pull request file; see [ReviewSummaryNode]. */
class ReviewSummaryObjectNode internal constructor(
    override val original: ChangesBrowserNode<*>,
    override val change: Change,
    override val summary: String,
    override val summaryTooltip: String?,
    /** The file's review progress in this tree (changes-tree/09 R18). */
    override val review: FileReview?,
    override val fileSummary: FileSummary?,
) : ChangesBrowserNode<Any>(original.userObject), ReviewSummaryNode {

    override val sections: Boolean = TreeSummaryText.countsSections(change)

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) =
        renderRow(renderer, selected, expanded, hasFocus)

    override fun getTextPresentation(): String = original.textPresentation

    override fun getSortWeight(): Int = original.sortWeight

    /** Counted as a file, as the node it replaces, so the directory counts stay the platform's (R14). */
    override fun isFile(): Boolean = true

    override fun getBackgroundColor(project: Project): java.awt.Color? = original.getBackgroundColor(project)

    override fun shouldExpandByDefault(): Boolean = false

    override fun toString(): String = original.toString()
}

/**
 * The `Refactoring only` row above the files of a refactoring-only commit (changes-tree/12 R1 to R3, R20). It is a helper
 * node, so it is not a change: the tree's selected changes, file count and actions are the same as without it (R17).
 */
class RefactoringOnlyNode internal constructor(val row: RefactoringOnlyRow) : ChangesBrowserNode<String>(row.title) {

    init {
        markAsHelperNode()
    }

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) {
        renderer.append(row.title, SimpleTextAttributes.REGULAR_ATTRIBUTES)
        renderer.append(FontUtil.spaceAndThinSpace() + row.detail, readableOn(renderer, secondaryAttributes()))
        renderer.toolTipText = RefactoringOnly.TOOLTIP
    }

    /** The row's tooltip, which `render` sets on the renderer. */
    val tooltip: String get() = RefactoringOnly.TOOLTIP

    override fun getTextPresentation(): String = row.title

    override fun isFile(): Boolean = false

    /** First under the root, whatever the tree's grouping sorts by. */
    override fun getSortWeight(): Int = Int.MIN_VALUE

    override fun toString(): String = row.title + " " + row.detail
}

/**
 * The `Review progress` row first under the root of a review tree (changes-tree/16 R1 to R4). It is a helper node, so it
 * is not a change: the tree's selected changes, file count and actions are the same as without it.
 */
class ChangeSetProgressNode internal constructor(val totals: ChangeSetTotals) : ChangesBrowserNode<String>(TITLE) {

    init {
        markAsHelperNode()
    }

    val detail: String get() = totals.treeText

    override fun render(renderer: ChangesBrowserNodeRenderer, selected: Boolean, expanded: Boolean, hasFocus: Boolean) {
        renderer.append(TITLE, SimpleTextAttributes.REGULAR_ATTRIBUTES)
        renderer.append(FontUtil.spaceAndThinSpace() + detail, readableOn(renderer, secondaryAttributes()))
        renderer.toolTipText = totals.tooltip
    }

    override fun getTextPresentation(): String = TITLE

    override fun isFile(): Boolean = false

    /** First under the root, before the `Refactoring only` row. */
    override fun getSortWeight(): Int = Int.MIN_VALUE

    override fun toString(): String = "$TITLE $detail"

    companion object {
        const val TITLE = "Review progress"
    }
}

/**
 * The summaries of one review tree: its scope in [ChangesSummaryService] and the step that puts summaries into each new
 * model of the tree, run from the tree's `model` property before the platform restores the tree state (ADR 0013).
 */
class ReviewTreeSummaries internal constructor(
    private val project: Project,
    val tree: ChangesTree,
    val adapter: ReviewTreeAdapter,
    parent: Disposable,
) : Disposable {

    internal val scope = ChangesSummaryService.getInstance(project).createScope(this, refresh = { rebuild() })
    private val failed = AtomicBoolean()
    private var applying = false

    private val modelListener = PropertyChangeListener { event ->
        (event.newValue as? DefaultTreeModel)?.let(::apply)
    }

    init {
        Disposer.register(parent, this)
        tree.putClientProperty(KEY, this)
        tree.addPropertyChangeListener(JTree.TREE_MODEL_PROPERTY, modelListener)
        tree.putClientProperty(ChangesTreeSetup.DECLARATION_OPENER, ChangesTreeSetup.DeclarationOpener { declaration ->
            val file = declaration.reviewFileNode ?: return@DeclarationOpener false
            ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = { false }) { adapter.open(tree, file.node, file.change, declaration.path) }
        })
        (tree.model as? DefaultTreeModel)?.let(::apply)
    }

    /**
     * Replaces the file nodes of [model] with summary nodes and adds their declaration rows (R1 to R9, R13 to R15). A
     * node already summarized, or whose summary is not known yet, is left; arriving summaries rebuild the tree.
     */
    fun apply(model: DefaultTreeModel) {
        if (applying || failed.get() || scope.isDisposed) return
        // platform/01 R10, R14: a missing or changed tree API turns review tree summaries off and leaves the tree as is.
        ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = {}) { applyGuarded(model) }
    }

    private fun applyGuarded(model: DefaultTreeModel) {
        applying = true
        try {
            val changed = applyTo(model.root as? ChangesBrowserNode<*> ?: return)
            if (changed) model.nodeStructureChanged(model.root as ChangesBrowserNode<*>)
            ChangesTreeSetup.configure(tree, ChangesTreeSetup.hasDeclarationRows(tree))
            updateViewedFiles()
        } catch (e: Exception) {
            // A platform change the adapter does not expect leaves the tree as the platform draws it.
            if (failed.compareAndSet(false, true)) thisLogger().warn("Cannot add summaries to the ${adapter.name} tree", e)
        } finally {
            applying = false
        }
    }

    /** Tells [ViewedFilesSync] which files the tree now shows, once the tree is done with its new model (changes-tree/15). */
    private fun updateViewedFiles() {
        if (!adapter.hasViewedFiles) return
        ApplicationManager.getApplication().invokeLater({
            if (!scope.isDisposed && !project.isDisposed) {
                val ticks = ApiGuard.run(GuardedFeature.VIEWED_FILES, fallback = { null }) { adapter.viewedFiles(tree) }
                ViewedFilesSync.getInstance(project).show(tree, ticks, ViewedFilesSync.rowsOf(tree.root))
            }
        }, ModalityState.any())
    }

    /** Puts summaries under [root]; returns whether a node was replaced. */
    internal fun applyTo(root: ChangesBrowserNode<*>): Boolean {
        ReviewedTreeMenus.install()
        CopySummaryMenus.install()
        val settings = SmartDiffSettings.getInstance()
        val showSummary = settings.showChangesSummary
        val showDeclarations = settings.showReviewTreeDeclarations
        // As in the Changes tree: with both settings off nothing is compared and the platform's rows stay (R12).
        if (!showSummary && !showDeclarations) {
            // outline/55 R1: with no summaries the tree has no set, so a diff opened later shows no stale place.
            ChangeSets.getInstance(project).forget(tree, ChangeSets.Forgotten.SUMMARIES_OFF)
            return false
        }
        val nodes = fileNodes(root)
        val service = ChangesSummaryService.getInstance(project)
        val changes = nodes.map { it.second }
        // relationships/09 R13: the rows of declarations moved to another file of the tree carry their notes.
        val (summaries, links) = CrossFileMoveService.annotateWithLinks(project, changes, service.summaries(changes, scope))
        var changed = markRefactoringOnly(root, changes, links, service, settings)
        for ((pair, summary) in nodes.zip(summaries)) {
            if (summary == null) continue
            val (node, change) = pair
            // changes-tree/09 R18: the same marks, rows and text as the Changes tree.
            val row = summarizedRow(service, summary, scope, settings, showSummary, showDeclarations) ?: continue
            val parent = node.parent as? ChangesBrowserNode<*> ?: continue
            val index = parent.getIndex(node)
            parent.remove(index)
            parent.insert(
                ReviewSummaryNode(node, change, row.text, row.tooltip, row.review, summary).node.apply { row.rows.forEach { add(DeclarationNode(it)) } },
                index,
            )
            changed = true
        }
        val byNode = java.util.IdentityHashMap<ChangesBrowserNode<*>, FileSummary?>()
        nodes.zip(summaries).forEach { (pair, summary) -> byNode[pair.first] = summary }
        return showProgress(root, byNode) || changed
    }

    /**
     * Puts the `Refactoring only` row first under [root], or removes one left from an earlier pass, for the tree's
     * [changes] (changes-tree/12 R1, R4, R5, R13 to R18). Returns whether the root's children changed.
     */
    private fun markRefactoringOnly(
        root: ChangesBrowserNode<*>,
        changes: List<Change>,
        links: List<Map<io.github.agadek.smartdiff.ui.CrossFileMoves.End, List<io.github.agadek.smartdiff.ui.CrossFileLink>>>?,
        service: ChangesSummaryService,
        settings: SmartDiffSettings,
    ): Boolean {
        if (!adapter.marksRefactoringOnly) return false
        val all = allFileChanges(root)
        // A model whose file rows an earlier pass already replaced keeps the row that pass put there.
        if (all.size <= ChangesSummaryModifier.MAX_FILES && all != changes) return false
        val row = if (settings.markRefactoringOnlyCommits && changes.isNotEmpty() && all.size <= ChangesSummaryModifier.MAX_FILES &&
            changes.map(::pathOf).toSet().size == changes.size
        ) {
            RefactoringOnly.of(service.verdicts(changes, scope), links, settings.rewriteOnlyRules)
        } else {
            null
        }
        val existing = (0 until root.childCount).map(root::getChildAt).filterIsInstance<RefactoringOnlyNode>()
        existing.forEach { root.remove(it) }
        if (row != null) root.insert(RefactoringOnlyNode(row), 0)
        return existing.isNotEmpty() || row != null
    }

    /**
     * Records the tree's change set and puts the `Review progress` row first under [root] while a change of it is
     * reviewed, or removes one left from an earlier pass (changes-tree/16 R1 to R3, outline/55 R1). Returns whether the
     * root's children changed.
     */
    private fun showProgress(root: ChangesBrowserNode<*>, byNode: Map<ChangesBrowserNode<*>, FileSummary?>): Boolean {
        val existing = (0 until root.childCount).map(root::getChildAt).filterIsInstance<ChangeSetProgressNode>()
        // Every file row in the tree's order: a summarized one by its own summary, any other by what this pass found.
        val summaries = mutableListOf<FileSummary?>()
        // The change of each plain row, to ask whether its summary is still to come; null for a summarized row.
        val plain = mutableListOf<Change?>()
        // Every file row's change, for the overview to open it (changes-tree/17 R5).
        val changes = mutableListOf<Change>()
        val all = root.depthFirstEnumeration()
        while (all.hasMoreElements() && summaries.size <= ChangesSummaryModifier.MAX_FILES) {
            val node = all.nextElement() as? ChangesBrowserNode<*> ?: continue
            when {
                node is ReviewSummaryNode -> {
                    summaries += node.fileSummary
                    plain += null
                    changes += node.change
                }
                node is DeclarationNode || node is RefactoringOnlyNode || node is ChangeSetProgressNode || !node.isLeaf -> Unit
                else -> adapter.changeOf(tree, node)?.let { change ->
                    summaries += byNode[node]
                    plain += change
                    changes += change
                }
            }
        }
        val capped = summaries.size > ChangesSummaryModifier.MAX_FILES
        if (capped) {
            summaries.removeAt(summaries.lastIndex)
            plain.removeAt(plain.lastIndex)
            changes.removeAt(changes.lastIndex)
        }
        val service = ChangesSummaryService.getInstance(project)
        val asked = plain.filterNotNull()
        val stillPending = asked.zip(service.pending(asked, scope)).toMap()
        val pending = plain.map { change -> change != null && stillPending[change] == true }
        val sets = ChangeSets.getInstance(project)
        val set = ChangeSets.setOf(adapter.changeSetKind, summaries, pending, scope, capped, changes)
        sets.record(tree, set)
        val totals = sets.totals(set)
        existing.forEach { root.remove(it) }
        val show = SmartDiffSettings.getInstance().showChangesSummary && set.files.size >= 2 && totals.reviewed > 0
        if (show) root.insert(ChangeSetProgressNode(totals), 0)
        return existing.isNotEmpty() || show
    }

    /**
     * The changes of every file node under [root] in depth-first order, summarized or not, stopping after one more than
     * [ChangesSummaryModifier.MAX_FILES] (changes-tree/12 R13).
     */
    private fun allFileChanges(root: ChangesBrowserNode<*>): List<Change> {
        val found = mutableListOf<Change>()
        val all = root.depthFirstEnumeration()
        while (all.hasMoreElements() && found.size <= ChangesSummaryModifier.MAX_FILES) {
            val node = all.nextElement() as? ChangesBrowserNode<*> ?: continue
            if (node is DeclarationNode || node is RefactoringOnlyNode || node is ChangeSetProgressNode) continue
            val change = (node as? ReviewSummaryNode)?.change ?: if (node.isLeaf) adapter.changeOf(tree, node) else null
            if (change != null) found += change
        }
        return found
    }

    private fun pathOf(change: Change): String? = (change.afterRevision ?: change.beforeRevision)?.file?.path

    /** The file row of [change], summarized or plain, or null when the tree does not show it (changes-tree/17 R5). */
    internal fun fileNodeOf(change: Change): ChangesBrowserNode<*>? {
        val all = (tree.model.root as? ChangesBrowserNode<*> ?: return null).depthFirstEnumeration()
        while (all.hasMoreElements()) {
            val node = all.nextElement() as? ChangesBrowserNode<*> ?: continue
            if (node is DeclarationNode || node is RefactoringOnlyNode || node is ChangeSetProgressNode) continue
            val shown = (node as? ReviewSummaryNode)?.change ?: if (node.isLeaf) adapter.changeOf(tree, node) else null
            if (shown == change) return node
        }
        return null
    }

    /** The first [ChangesSummaryModifier.MAX_FILES] file nodes in depth-first order, with their changes (R15). */
    private fun fileNodes(root: ChangesBrowserNode<*>): List<Pair<ChangesBrowserNode<*>, Change>> {
        val nodes = mutableListOf<Pair<ChangesBrowserNode<*>, Change>>()
        val all = root.depthFirstEnumeration()
        while (all.hasMoreElements() && nodes.size < ChangesSummaryModifier.MAX_FILES) {
            val node = all.nextElement() as? ChangesBrowserNode<*> ?: continue
            if (node is ReviewSummaryNode || node is DeclarationNode || node is RefactoringOnlyNode || node is ChangeSetProgressNode || !node.isLeaf) continue
            val change = adapter.changeOf(tree, node) ?: continue
            nodes += node to change
        }
        return nodes
    }

    /** Asks the platform to rebuild the tree, which runs [apply] on the new model. */
    fun rebuild() {
        ApplicationManager.getApplication().invokeLater({
            if (!scope.isDisposed && !project.isDisposed) tree.rebuildTree()
        }, ModalityState.any())
    }

    override fun dispose() {
        if (!project.isDisposed) project.serviceIfCreated<ChangeSets>()?.forget(tree)
        ApplicationManager.getApplication().serviceIfCreated<ReviewTreeWatcher>()?.forget(tree, this)
        tree.removePropertyChangeListener(JTree.TREE_MODEL_PROPERTY, modelListener)
        if (tree.getClientProperty(KEY) === this) tree.putClientProperty(KEY, null)
        tree.putClientProperty(ChangesTreeSetup.DECLARATION_OPENER, null)
    }

    companion object {
        internal val KEY = Key.create<ReviewTreeSummaries>("smartdiff.review.tree.summaries")

        /** The summaries attached to [tree], if any. */
        fun of(tree: JTree): ReviewTreeSummaries? = tree.getClientProperty(KEY) as? ReviewTreeSummaries
    }
}

/** The file row a declaration row of a review tree is under. */
val DeclarationNode.reviewFileNode: ReviewSummaryNode?
    get() = generateSequence(parent) { it.parent }.firstNotNullOfOrNull { it as? ReviewSummaryNode }

/**
 * Finds review trees as they are shown and attaches [ReviewTreeSummaries] to the ones an adapter accepts. One AWT
 * hierarchy listener sees every changes tree when it is first shown and when it is removed (ADR 0013).
 */
@Service(Service.Level.APP)
class ReviewTreeWatcher : Disposable {

    private val installed = AtomicBoolean()
    private val trees = java.util.concurrent.ConcurrentHashMap<ChangesTree, ReviewTreeSummaries>()

    private val listener = AWTEventListener { event ->
        val e = event as? HierarchyEvent ?: return@AWTEventListener
        val tree = e.component as? ChangesTree ?: return@AWTEventListener
        when {
            e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && tree.isShowing -> attach(tree)
            e.changeFlags and HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() != 0L && !tree.isDisplayable -> detach(tree)
        }
    }

    /** Starts watching, once per application, when any review tree adapter is installed. */
    fun install() {
        if (ReviewTreeAdapter.EP_NAME.extensionList.isEmpty()) return
        if (!installed.compareAndSet(false, true)) return
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.HIERARCHY_EVENT_MASK)
    }

    /** Attaches summaries to [tree] if an adapter accepts it and it has none yet. */
    fun attach(tree: ChangesTree): ReviewTreeSummaries? =
        ApiGuard.run(GuardedFeature.REVIEW_TREE_HOOK, fallback = { null }) { attachGuarded(tree) }

    private fun attachGuarded(tree: ChangesTree): ReviewTreeSummaries? {
        trees[tree]?.let { return it }
        val project = tree.project
        if (project.isDisposed || ReviewTreeSummaries.of(tree) != null) return null
        val adapter = ReviewTreeAdapter.EP_NAME.extensionList.firstOrNull { accepts(it, tree) } ?: return null
        val summaries = ReviewTreeSummaries(project, tree, adapter, project)
        trees[tree] = summaries
        return summaries
    }

    private fun accepts(adapter: ReviewTreeAdapter, tree: ChangesTree): Boolean = try {
        adapter.accepts(tree)
    } catch (e: Exception) {
        thisLogger().warn("Cannot check the ${adapter.name} tree", e)
        false
    }

    /** Disposes the summaries of a removed [tree] and its scope. */
    fun detach(tree: ChangesTree) {
        trees.remove(tree)?.let(Disposer::dispose)
    }

    /** Drops [tree] once its [summaries] are disposed, for example with its project. */
    internal fun forget(tree: ChangesTree, summaries: ReviewTreeSummaries) {
        trees.remove(tree, summaries)
    }

    /** Every attached review tree of [project]. */
    fun trees(project: Project): List<ReviewTreeSummaries> = trees.values.filter { it.tree.project === project }

    /** Rebuilds every review tree of [project], after a settings change (R12, R13). */
    fun rebuildAll(project: Project) = trees(project).forEach { it.rebuild() }

    @TestOnly
    internal fun detachAll() = trees.keys.toList().forEach(::detach)

    override fun dispose() {
        if (installed.get()) Toolkit.getDefaultToolkit().removeAWTEventListener(listener)
        trees.values.toList().forEach(Disposer::dispose)
        trees.clear()
    }

    companion object {
        fun getInstance(): ReviewTreeWatcher = service()

        /** Whether [component] is inside the tool window [id] of [project]. */
        fun isInToolWindow(project: Project, component: Component, id: String): Boolean {
            val window = ToolWindowManager.getInstance(project).getToolWindow(id) ?: return false
            return SwingUtilities.isDescendingFrom(component, window.component)
        }

        /** Whether one of [component]'s ancestors is of a class in a package starting with [prefix]. */
        fun hasAncestorInPackage(component: Component, prefix: String): Boolean =
            generateSequence(component.parent) { it.parent }.any { it.javaClass.name.startsWith(prefix) }

        /** Whether one of [component]'s ancestors is, or extends, the class named [className]. */
        fun hasAncestorOfClass(component: Component, className: String): Boolean =
            generateSequence(component.parent) { it.parent }.any { ancestor ->
                generateSequence<Class<*>>(ancestor.javaClass) { it.superclass }.any { it.name == className }
            }
    }
}

/** Starts the [ReviewTreeWatcher] once a project opens. */
class ReviewTreeStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        ApplicationManager.getApplication().invokeLater({ ReviewTreeWatcher.getInstance().install() }, ModalityState.any())
    }
}

/**
 * Opens a review tree's file row through the tree's own Enter handler, as a click on the row would, after recording
 * [path] for the outline of the diff it opens. Without a handler, the file's own diff opens without a selection (R11).
 */
internal fun openThroughTree(
    tree: ChangesTree,
    node: ChangesBrowserNode<*>,
    change: Change,
    path: OutlinePath,
    fallback: (Project, Change) -> Boolean = { project, change -> ChangesDiff.show(project, listOf(change), 0) },
): Boolean {
    val project = tree.project
    val file = (change.afterRevision ?: change.beforeRevision)?.file
    val fileName = file?.name
    tree.selectionPath = TreePath(node.path)
    val handler = tree.enterKeyHandler
    if (handler != null && file != null && fileName != null) {
        PendingOutlineReveal.getInstance(project).put(file.path, fileName, path)
        val enter = java.awt.event.KeyEvent(
            tree, java.awt.event.KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
            java.awt.event.KeyEvent.VK_ENTER, java.awt.event.KeyEvent.CHAR_UNDEFINED,
        )
        if (handler.process(enter)) return true
        PendingOutlineReveal.getInstance(project).take(file.path, fileName)
    }
    return fallback(project, change)
}
