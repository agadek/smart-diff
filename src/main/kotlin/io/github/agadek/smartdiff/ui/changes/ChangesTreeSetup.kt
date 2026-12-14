package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ApiGuard
import io.github.agadek.smartdiff.engine.api.GuardedFeature
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNode
import com.intellij.openapi.vcs.changes.ui.ChangesListView
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.util.Processor
import java.awt.Component
import java.awt.Container
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.KeyListener
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities
import javax.swing.tree.TreePath

/**
 * Makes a summarized file row behave like the platform's file rows.
 *
 * A row with children is not a leaf, so the Changes tree would expand it on a double-click and skip Enter for it.
 * While the tree has declaration rows, the press listener stops the second press of a double-click on a
 * [SummaryChangeNode] or [DeclarationNode] before the platform's tree UI sees it. The handlers open the row through the
 * platform's own double-click and Enter handlers, so the preview, diff or source is the same as for a file without a
 * summary, and open a declaration through [DeclarationNodeAction]. Other rows keep their normal double-click expansion.
 * The declaration action cannot be reached through `ChangesViewNodeAction` alone: the platform looks the selected node up
 * with `VcsTreeModelData.selected(...).iterateNodes()`, which filters out helper nodes, so the handlers use the selected
 * path instead.
 */
internal object ChangesTreeSetup {

    /**
     * Opens a declaration row of one tree. A review tree sets its own (changes-tree/07 R10); the Changes tree has none
     * and opens through [DeclarationNodeAction].
     */
    fun interface DeclarationOpener {
        fun open(node: DeclarationNode): Boolean
    }

    /** The tree's [DeclarationOpener], as a client property. */
    val DECLARATION_OPENER = Key.create<DeclarationOpener>("smartdiff.changes.tree.declarationOpener")

    /** Whether [node] is a summarized file row of the Changes tree or of a review tree. */
    private fun isSummaryRow(node: Any?): Boolean = node is SummaryChangeNode || node is ReviewSummaryNode

    /** Whether [ChangesPressListener] must suppress the second press of a SMART row's double-click. */
    private val EXPANSION_SUPPRESSED = Key.create<Boolean>("smartdiff.changes.tree.expansionSuppressed")

    /** The tree's toggle click count before the setup changed it. */
    private val SAVED_TOGGLE_CLICK_COUNT = Key.create<Int>("smartdiff.changes.tree.savedToggleClickCount")

    /**
     * Applies the setup to every Changes tree in the project after the trees have been built, on the EDT.
     *
     * [suppressExpansion] comes from the tree model being built, not from the tree's current model: the platform may
     * still show the previous model when this runs, and the first rebuild that adds declaration rows must already get
     * the setup.
     */
    fun schedule(project: Project, suppressExpansion: Boolean) {
        ApplicationManager.getApplication().invokeLater({
            if (!project.isDisposed) installIn(project, suppressExpansion)
        }, ModalityState.nonModal(), project.disposed)
    }

    /**
     * Finds every Local Changes and Commit tree and applies the setup to each of them. [suppressExpansion] comes from
     * one rebuilt tree, so it is combined with each tree's own declaration rows: an empty tree must not clear the
     * handlers of another tree that still shows rows.
     */
    fun installIn(project: Project, suppressExpansion: Boolean) {
        // platform/01 R13: a missing Changes view API leaves the trees as the platform builds them.
        ApiGuard.run(GuardedFeature.CHANGES_TREE_HOOK, fallback = {}) { install(project, suppressExpansion) }
    }

    private fun install(project: Project, suppressExpansion: Boolean) {
        val manager = ToolWindowManager.getInstance(project)
        for (id in listOf(ToolWindowId.VCS, ToolWindowId.COMMIT)) {
            val toolWindow = manager.getToolWindow(id) ?: continue
            for (content in toolWindow.contentManager.contents) {
                findChangesTrees(content.component).forEach { configure(it, suppressExpansion || hasDeclarationRows(it)) }
            }
        }
    }

    /** Applies or removes the setup on [tree]; safe to call more than once. */
    fun configure(tree: ChangesTree, suppressExpansion: Boolean) {
        // outline/26 R30: the review buttons, on every tree with summarized rows, whatever its declaration rows.
        TreeReviewButtons.install(tree)
        if (suppressExpansion) {
            if (tree.getClientProperty(SAVED_TOGGLE_CLICK_COUNT) == null) {
                tree.putClientProperty(SAVED_TOGGLE_CLICK_COUNT, tree.toggleClickCount)
            }
            // ChangesListView overrides getToggleClickCount() to 2, so this alone is not enough; the press listener
            // below stops the second press before BasicTreeUI's toggle decision.
            tree.setToggleClickCount(0)
            tree.putClientProperty(EXPANSION_SUPPRESSED, true)
            installPressHandler(tree)
            installEnterHandler(tree)
            installDoubleClickHandler(tree)
        } else {
            (tree.getClientProperty(SAVED_TOGGLE_CLICK_COUNT) as? Int)?.let(tree::setToggleClickCount)
            tree.putClientProperty(SAVED_TOGGLE_CLICK_COUNT, null)
            tree.putClientProperty(EXPANSION_SUPPRESSED, null)
        }
    }

    private fun installPressHandler(tree: ChangesTree) {
        val ours = tree.mouseListeners.filterIsInstance<ChangesPressListener>().singleOrNull()
        if (ours != null && tree.mouseListeners.firstOrNull() === ours) return

        val others = tree.mouseListeners.filterNot { it is ChangesPressListener }
        others.forEach(tree::removeMouseListener)
        ours?.let(tree::removeMouseListener)
        tree.addMouseListener(ours ?: ChangesPressListener(tree))
        others.forEach(tree::addMouseListener)
    }

    private fun installDoubleClickHandler(tree: ChangesTree) {
        if (tree.doubleClickHandler is ChangesDoubleClickHandler) return
        tree.doubleClickHandler = ChangesDoubleClickHandler(tree, tree.doubleClickHandler)
    }

    /**
     * Replaces the platform's Enter listener with one that keeps its leaf-only guard for ordinary rows and bypasses it
     * for a summarized file or a declaration. The platform's listener is private, so it is recognised by its class.
     */
    private fun installEnterHandler(tree: ChangesTree) {
        val listeners = tree.keyListeners
        val ours = listeners.filterIsInstance<ChangesEnterListener>().singleOrNull()
        val platform = listeners.firstOrNull(::isPlatformEnterListener)

        if (ours != null && (ours.wrapped || platform == null)) {
            platform?.let(tree::removeKeyListener)
            if (tree.keyListeners.firstOrNull() !== ours) moveToFront(tree, ours)
            return
        }

        val others = listeners.filterNot { it is ChangesEnterListener || isPlatformEnterListener(it) }
        others.forEach(tree::removeKeyListener)
        ours?.let(tree::removeKeyListener)
        platform?.let(tree::removeKeyListener)
        tree.addKeyListener(ChangesEnterListener(tree, wrapped = ours?.wrapped == true || platform != null))
        others.forEach(tree::addKeyListener)
    }

    private fun moveToFront(tree: ChangesTree, listener: KeyListener) {
        val others = tree.keyListeners.filterNot { it === listener }
        others.forEach(tree::removeKeyListener)
        tree.removeKeyListener(listener)
        tree.addKeyListener(listener)
        others.forEach(tree::addKeyListener)
    }

    private fun isPlatformEnterListener(listener: KeyListener): Boolean =
        listener.javaClass.name.endsWith("ChangesTreeHandlers\$MyEnterListener")

    private fun openDeclaration(tree: ChangesTree, node: DeclarationNode): Boolean =
        (tree.getClientProperty(DECLARATION_OPENER) as? DeclarationOpener)?.open(node)
            ?: DeclarationNodeAction(tree.project).handleDoubleClick(node)

    /**
     * Opens a summarized file row through the platform's double-click handler. The platform rejects a non-leaf row as a
     * toggle event before it chooses the preview or the source, so the handler is called with the same click at a count
     * of one: it carries the row's location and selection but is not a toggle. If the handler declines or is absent,
     * the platform's Enter handler makes the same choice without a double-click guard.
     */
    private fun openSummaryFromDoubleClick(
        tree: ChangesTree,
        node: ChangesBrowserNode<*>,
        e: MouseEvent,
        platform: Processor<in MouseEvent>?,
    ): Boolean {
        tree.selectionPath = TreePath(node.path)
        if (platform != null && platform.process(singleClick(tree, e))) return true
        return openSummaryFromEnter(tree, node, syntheticEnter(tree), requestFocus = true)
    }

    /** Opens a summarized file row through the platform's Enter handler, then the source as the platform would. */
    private fun openSummaryFromEnter(
        tree: ChangesTree,
        node: ChangesBrowserNode<*>,
        e: KeyEvent,
        requestFocus: Boolean,
    ): Boolean {
        tree.selectionPath = TreePath(node.path)
        if (tree.enterKeyHandler?.process(e) == true) return true
        return openSource(tree, node, requestFocus)
    }

    private fun singleClick(tree: ChangesTree, e: MouseEvent): MouseEvent =
        MouseEvent(tree, e.id, e.`when`, e.modifiersEx, e.x, e.y, 1, false, e.button)

    private fun syntheticEnter(tree: ChangesTree): KeyEvent =
        KeyEvent(tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, KeyEvent.CHAR_UNDEFINED)

    private fun openSource(tree: ChangesTree, node: ChangesBrowserNode<*>, requestFocus: Boolean): Boolean {
        val change = (node as? ReviewSummaryNode)?.change ?: node.userObject as? Change ?: return false
        val file = (change.afterRevision ?: change.beforeRevision)?.file?.virtualFile ?: return false
        // The platform's public navigation API; FileEditorManager.openFile is deprecated from 2026.3.
        OpenFileDescriptor(tree.project, file).navigate(requestFocus)
        return true
    }

    /**
     * The second press of a double-click on a SMART row is consumed before `BasicTreeUI` can toggle the row. The first
     * press still selects the row and the release still reaches the platform's double-click handler.
     */
    private class ChangesPressListener(private val tree: ChangesTree) : MouseAdapter() {

        override fun mousePressed(e: MouseEvent) {
            if (tree.getClientProperty(EXPANSION_SUPPRESSED) != true) return
            if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount < 2) return

            val path = rowPathAt(tree, e.x, e.y) ?: return
            val node = path.lastPathComponent
            if (!isSummaryRow(node) && node !is DeclarationNode) return
            if (isExpandControlClick(tree, path, e)) return

            tree.selectionPath = path
            e.consume()
        }
    }

    /**
     * The row at a point anywhere across the tree's width, as the platform's double-click listener finds it. The tree
     * draws and selects a row across its full width, but `JTree.getPathForLocation` finds it only on its label, so a
     * double-click right of a short declaration label would miss the row (changes-tree/02 R22).
     */
    internal fun rowPathAt(tree: ChangesTree, x: Int, y: Int): TreePath? {
        val row = tree.getClosestRowForLocation(x, y)
        if (row < 0) return null
        val bounds = tree.getRowBounds(row) ?: return null
        if (y < bounds.y || y >= bounds.y + bounds.height) return null
        return tree.getPathForRow(row)
    }

    /** A public hit test for the tree's expand control, left of the row bounds in a left-to-right tree. */
    private fun isExpandControlClick(tree: ChangesTree, path: TreePath, e: MouseEvent): Boolean {
        val bounds = tree.getPathBounds(path) ?: return false
        if (e.y < bounds.y || e.y >= bounds.y + bounds.height) return false
        return if (tree.componentOrientation.isLeftToRight) e.x < bounds.x else e.x >= bounds.x + bounds.width
    }

    private class ChangesDoubleClickHandler(
        private val tree: ChangesTree,
        private val platform: Processor<in MouseEvent>?,
    ) : Processor<MouseEvent> {

        override fun process(e: MouseEvent): Boolean {
            val path = rowPathAt(tree, e.x, e.y) ?: return platform?.process(e) ?: false
            val node = path.lastPathComponent
            // Any other row is the platform's, wherever it is clicked (changes-tree/02 R22 changes only SMART rows).
            if (node !is DeclarationNode && !isSummaryRow(node)) return platform?.process(e) ?: false
            if (isExpandControlClick(tree, path, e)) return false

            if (node is DeclarationNode) return openDeclaration(tree, node)
            return openSummaryFromDoubleClick(tree, node as ChangesBrowserNode<*>, e, platform)
        }
    }

    private class ChangesEnterListener(
        private val tree: ChangesTree,
        val wrapped: Boolean,
    ) : KeyAdapter() {

        override fun keyPressed(e: KeyEvent) {
            if (e.keyCode != KeyEvent.VK_ENTER || e.modifiersEx != 0 || e.isConsumed) return

            if (tree.selectionCount == 1) {
                when (val node = tree.selectionPath?.lastPathComponent) {
                    is DeclarationNode -> {
                        // Without the platform listener, a non-leaf declaration would be skipped by its leaf-only
                        // guard; a leaf one must still be left to that listener to avoid opening it twice.
                        if ((wrapped || !tree.model.isLeaf(node)) && openDeclaration(tree, node)) e.consume()
                        return
                    }
                    // A summarized row can have children, which the platform's Enter listener would skip; its handler
                    // still applies the same preview, diff or source choice as for a leaf.
                    is SummaryChangeNode, is ReviewSummaryNode -> {
                        if (openSummaryFromEnter(tree, node as ChangesBrowserNode<*>, e, requestFocus = false)) e.consume()
                        return
                    }
                }
            }

            if (!wrapped) return
            val handler = tree.enterKeyHandler ?: return
            if (tree.selectionCount <= 1 && tree.lastSelectedPathComponent?.let { tree.model.isLeaf(it) } != true) return
            if (handler.process(e)) e.consume()
        }
    }

    /** Whether [tree] has declaration rows, so its summary file rows are non-leaf and need the setup. */
    fun hasDeclarationRows(tree: ChangesTree): Boolean =
        tree.root.depthFirstEnumeration().asSequence().any { it is DeclarationNode }

    /** Every Changes tree under [component], so a content with more than one is not left half configured. */
    internal fun findChangesTrees(component: Component?, trees: MutableList<ChangesListView> = mutableListOf()): List<ChangesListView> {
        when (component) {
            is ChangesListView -> if (component !in trees) trees += component
            is Container -> component.components.forEach { findChangesTrees(it, trees) }
        }
        return trees
    }
}
