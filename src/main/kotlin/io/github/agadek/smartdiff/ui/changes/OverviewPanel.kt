package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.Disposable
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.TreeSpeedSearch
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.content.Content
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.tree.TreeUtil
import io.github.agadek.smartdiff.ui.appendItem
import java.awt.BorderLayout
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.JPanel
import javax.swing.JTree
import javax.swing.event.TreeExpansionEvent
import javax.swing.event.TreeExpansionListener
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

/**
 * The overview's view (changes-tree/17): the set's review progress above a tree of groups and rows. Groups keep their
 * expanded state and the selected row is kept by file and path when the overview is built again (R7).
 */
class OverviewPanel(private val service: OverviewService) : JPanel(BorderLayout()), Disposable {

    /** A group row: an [OverviewGroup] or the `Not summarized` group, with its count (R2, R4, R8). */
    internal class GroupEntry(val title: String, val count: String)

    /** The grey `No structural changes` row (R13). */
    internal class MessageEntry(val text: String)

    internal val progress = JBLabel().apply { border = JBUI.Borders.empty(4, 8) }
    internal val tree = Tree(DefaultTreeModel(DefaultMutableTreeNode())).apply {
        isRootVisible = false
        showsRootHandles = true
        cellRenderer = Renderer()
    }

    /** The tool window's content, whose display name names the set's kind (R14). */
    internal var content: Content? = null

    /** The groups the user collapsed, by title; `Other minor changes` starts collapsed (R4). */
    private val collapsed = mutableSetOf(OverviewGroup.MINOR.title)
    private var rebuilding = false

    init {
        add(progress, BorderLayout.NORTH)
        add(JBScrollPane(tree), BorderLayout.CENTER)
        // R16: typing searches the rows by name.
        TreeSpeedSearch.installOn(tree, false) { path -> textOf((path.lastPathComponent as? DefaultMutableTreeNode)?.userObject) }
        tree.addTreeExpansionListener(object : TreeExpansionListener {
            override fun treeExpanded(event: TreeExpansionEvent) = track(event, expanded = true)
            override fun treeCollapsed(event: TreeExpansionEvent) = track(event, expanded = false)
        })
        // R5: double-click or Enter opens the row's file at the declaration.
        object : DoubleClickListener() {
            override fun onDoubleClick(event: MouseEvent): Boolean = openSelected()
        }.installOn(tree)
        tree.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_ENTER && openSelected()) e.consume()
            }
        })
        service.view = ::refresh
        refresh()
    }

    private fun track(event: TreeExpansionEvent, expanded: Boolean) {
        if (rebuilding) return
        val group = (event.path.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? GroupEntry ?: return
        if (expanded) collapsed -= group.title else collapsed += group.title
    }

    internal fun openSelected(): Boolean {
        val row = (tree.selectionPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? OverviewRow ?: return false
        return service.open(row)
    }

    /** The tab's text, such as `Pull request` (R14). */
    internal fun tabName(): String = service.kind.replaceFirstChar { it.uppercase() }

    /** Shows the service's overview or message, keeping expanded groups and the selected row (R7). */
    internal fun refresh() {
        val overview = service.overview
        val selected = (tree.selectionPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject
        val root = DefaultMutableTreeNode()
        progress.text = overview?.progress.orEmpty()
        progress.toolTipText = overview?.progressTooltip
        progress.isVisible = overview != null
        tree.emptyText.text = service.message.orEmpty()
        if (overview != null) {
            if (overview.noChanges) root.add(DefaultMutableTreeNode(MessageEntry(OverviewModel.NO_CHANGES)))
            for ((group, rows) in overview.groups) {
                val node = DefaultMutableTreeNode(GroupEntry(group.title, overview.countText(group, rows)))
                rows.forEach { node.add(DefaultMutableTreeNode(it)) }
                root.add(node)
            }
            if (overview.notSummarized.isNotEmpty()) {
                val node = DefaultMutableTreeNode(GroupEntry(OverviewModel.NOT_SUMMARIZED, overview.notSummarized.size.toString()))
                overview.notSummarized.forEach { node.add(DefaultMutableTreeNode(it)) }
                root.add(node)
            }
        }
        rebuilding = true
        try {
            (tree.model as DefaultTreeModel).setRoot(root)
            for (group in root.children().toList().map { it as DefaultMutableTreeNode }) {
                val entry = group.userObject as? GroupEntry ?: continue
                if (entry.title !in collapsed) tree.expandPath(TreePath(group.path))
            }
        } finally {
            rebuilding = false
        }
        keyOf(selected)?.let { key ->
            TreeUtil.treeNodeTraverser(root).filter(DefaultMutableTreeNode::class.java)
                .find { keyOf(it.userObject) == key }?.let { tree.selectionPath = TreePath(it.path) }
        }
        content?.displayName = tabName()
    }

    override fun dispose() {
        if (service.view == ::refresh) service.view = null
    }

    /** The key a row keeps across builds: its file's path and its own, or a group's title. */
    private fun keyOf(entry: Any?): String? = when (entry) {
        is OverviewRow -> "${entry.filePath}\u0000${entry.name}\u0000${entry.path}"
        is OverviewFile -> "${entry.path}\u0000"
        is GroupEntry -> entry.title
        else -> null
    }

    private fun textOf(entry: Any?): String = when (entry) {
        is OverviewRow -> entry.name
        is OverviewFile -> entry.name
        is GroupEntry -> entry.title
        is MessageEntry -> entry.text
        else -> ""
    }

    private class Renderer : ColoredTreeCellRenderer() {
        override fun customizeCellRenderer(tree: JTree, value: Any?, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean) {
            when (val entry = (value as? DefaultMutableTreeNode)?.userObject) {
                is GroupEntry -> {
                    append(entry.title, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
                    append("  " + entry.count, SimpleTextAttributes.GRAYED_ATTRIBUTES)
                }
                is OverviewRow -> {
                    // R3: the row as the outline draws it, named with its containers, then its file in grey.
                    appendItem(this, entry.item, title = entry.name)
                    append("  " + entry.fileName, SimpleTextAttributes.GRAYED_ATTRIBUTES)
                }
                is OverviewFile -> {
                    append(entry.name)
                    append("  " + entry.reason, SimpleTextAttributes.GRAYED_ATTRIBUTES)
                }
                is MessageEntry -> append(entry.text, SimpleTextAttributes.GRAYED_ATTRIBUTES)
            }
        }
    }
}
