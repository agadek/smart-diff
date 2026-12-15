package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.vcs.changes.ui.ChangesTree
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.agadek.smartdiff.ui.SmartDiffSettings
import io.github.agadek.smartdiff.ui.review.CommentOnChangeAction
import io.github.agadek.smartdiff.ui.RowButtons
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.HeadlessException
import java.awt.Rectangle
import java.awt.Point
import java.awt.RenderingHints
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JScrollPane
import javax.swing.JViewport
import javax.swing.SwingUtilities
import javax.swing.ToolTipManager
import javax.swing.tree.TreePath

/**
 * "Mark as Reviewed" and "Review Later" on the row of the Changes tree or a review tree under the pointer (outline/26
 * R30): a declaration row's buttons act on its own changes, a summarized file row's on the whole file. The trees belong
 * to the platform, so the buttons are a small child component of the tree, placed at the right edge of the visible tree
 * on the hovered row. It takes its own clicks, so the tree never selects, opens or expands the row behind it, and it is
 * not focusable, so the tree's focus order and keys stay as they are (R34).
 */
internal class TreeReviewButtons private constructor(
    private val tree: ChangesTree,
    private val shortcut: (String) -> String = KeymapUtil::getFirstKeyboardShortcutText,
) : JComponent() {

    /** The height in the tree the buttons were placed at; the row there is found again after every rebuild. */
    private var hoveredY = -1

    /** The row the buttons are on, or null while they are hidden. */
    internal val path: TreePath? get() = if (isVisible && hoveredY >= 0) rowPath(hoveredY) else null

    init {
        isOpaque = false
        isFocusable = false
        isVisible = false
        ToolTipManager.sharedInstance().registerComponent(this)
        addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                e.consume()
                if (SwingUtilities.isLeftMouseButton(e)) buttonAt(e.x)?.let(::click)
            }

            override fun mouseReleased(e: MouseEvent) = e.consume()

            override fun mouseClicked(e: MouseEvent) = e.consume()

            override fun mouseExited(e: MouseEvent) {
                // Back on the tree, its own mouse move places the buttons again; anywhere else they go.
                val point = SwingUtilities.convertPoint(this@TreeReviewButtons, e.point, tree)
                if (!tree.visibleRect.contains(point)) hideButtons()
            }
        })
    }

    /** Places the buttons on the row at [y] of the tree, or hides them when that row has none. */
    internal fun hover(y: Int) {
        val path = rowPath(y)
        val strip = path?.let(::strip)
        if (path == null || strip == null) {
            hideButtons()
            return
        }
        hoveredY = y
        bounds = strip
        isVisible = true
        repaint()
    }

    /**
     * Places the buttons again after the tree scrolled or its visible area changed (R12, R30): on the row now under
     * [pointer], in tree coordinates, or nowhere when the pointer is not over the tree.
     */
    internal fun relocate(pointer: Point?) {
        if (!isVisible) return
        if (pointer == null) hideButtons() else hover(pointer.y)
    }

    internal fun hideButtons() {
        if (!isVisible) return
        hoveredY = -1
        isVisible = false
        tree.repaint()
    }

    /** The target of the row the buttons are on, while it still is in the tree and has a change to mark. */
    internal fun target(): ReviewTarget? = path?.lastPathComponent?.let(ReviewedTreeMarks::targetOf)

    /** Runs [button] on the row the buttons are on, as the context menu's action would (outline/26 R30, R32). */
    internal fun click(button: RowButtons.Button) {
        val target = target() ?: return
        val project = tree.project
        when (button) {
            RowButtons.Button.COMMENT -> {
                val node = path?.lastPathComponent as? DeclarationNode ?: return
                val comment = CommentOnChangeAction.treeTargetFor(tree, node) ?: return
                // outline/26 R10: the action runs on the row, selected as the context menu would have it.
                tree.selectionPath = path
                CommentOnChangeAction.open(comment)
            }
            RowButtons.Button.REVIEWED ->
                if (ReviewedTreeMarks.allReviewed(target)) ReviewedTreeMarks.unmark(project, listOf(target))
                else ReviewedTreeMarks.mark(project, listOf(target))
            RowButtons.Button.LATER ->
                if (ReviewedTreeMarks.allLater(target)) ReviewedTreeMarks.unflag(project, listOf(target))
                else ReviewedTreeMarks.flag(project, listOf(target))
        }
        // The trees are rebuilt from the cached summaries; the buttons find the row under the pointer again when they
        // are painted, so they show the new state (R9).
        repaint()
    }

    /** The button under [x], in this component's coordinates. */
    internal fun buttonAt(x: Int): RowButtons.Button? =
        RowButtons.areas(Rectangle(0, 0, width, height), buttons()).firstOrNull { (_, area) -> x >= area.x && x < area.x + area.width }?.first

    override fun getToolTipText(event: MouseEvent): String? {
        val target = target() ?: return null
        return buttonAt(event.x)?.let { tooltip(it, target) }
    }

    /** The button's name and the shortcut of the tree's own action, never Space (outline/26 R30, R5, R9). */
    internal fun tooltip(button: RowButtons.Button, target: ReviewTarget): String {
        val (text, action) = when (button) {
            RowButtons.Button.REVIEWED ->
                if (ReviewedTreeMarks.allReviewed(target)) "Unmark Reviewed" to UNMARK_ACTION else "Mark as Reviewed" to MARK_ACTION
            RowButtons.Button.LATER ->
                if (ReviewedTreeMarks.allLater(target)) "Remove Review Later" to REMOVE_LATER_ACTION else "Review Later" to LATER_ACTION
            RowButtons.Button.COMMENT -> RowButtons.COMMENT_TEXT to RowButtons.COMMENT_ACTION
        }
        val key = shortcut(action)
        return if (key.isEmpty()) text else "$text ($key)"
    }

    override fun paintComponent(graphics: Graphics) {
        val target = target() ?: return
        val g = graphics.create() as Graphics2D
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val selected = path?.let { tree.isPathSelected(it) } == true
            g.color = if (selected) UIUtil.getTreeSelectionBackground(tree.hasFocus()) else tree.background
            g.fillRect(0, 0, width, height)
            for ((button, area) in RowButtons.areas(Rectangle(0, 0, width, height), buttons())) {
                val set = when (button) {
                    RowButtons.Button.REVIEWED -> ReviewedTreeMarks.allReviewed(target)
                    RowButtons.Button.LATER -> ReviewedTreeMarks.allLater(target)
                    RowButtons.Button.COMMENT -> false
                }
                if (set) {
                    g.color = JBUI.CurrentTheme.ActionButton.pressedBackground()
                    val arc = JBUI.scale(4)
                    g.fillRoundRect(area.x, area.y, area.width, area.height, arc, arc)
                }
                val icon = button.icon
                icon.paintIcon(this, g, area.x + (area.width - icon.iconWidth) / 2, area.y + (area.height - icon.iconHeight) / 2)
            }
        } finally {
            g.dispose()
        }
    }

    /** The row whose height holds [y], wherever the pointer is across the tree. */
    private fun rowPath(y: Int): TreePath? {
        val row = tree.getClosestRowForLocation(0, y)
        if (row < 0) return null
        val bounds = tree.getRowBounds(row) ?: return null
        if (y < bounds.y || y >= bounds.y + bounds.height) return null
        return tree.getPathForRow(row)
    }

    /** Where the buttons of [path] go, at the right edge of the visible tree, or null when the row has none. */
    internal fun strip(path: TreePath): Rectangle? {
        if (!SmartDiffSettings.getInstance().showReviewButtons) return null
        if (ReviewedTreeMarks.targetOf(path.lastPathComponent) == null) return null
        val bounds = tree.getPathBounds(path) ?: return null
        val visible = tree.visibleRect
        val right = visible.x + visible.width - overlay(visible)
        val width = RowButtons.width(buttons(path).size)
        if (right - visible.x < width + JBUI.scale(RowButtons.MIN_ROOM)) return null
        return Rectangle(right - width, bounds.y, width, bounds.height)
    }

    /** The buttons of the row they are on. */
    private fun buttons(): List<RowButtons.Button> = path?.let(::buttons) ?: RowButtons.buttons(false)

    /** The buttons of [path]: "Comment on This Change" only on a row of a pull or merge request tree it applies to (R4). */
    internal fun buttons(path: TreePath): List<RowButtons.Button> {
        val node = path.lastPathComponent as? DeclarationNode
        return RowButtons.buttons(node != null && CommentOnChangeAction.treeTargetFor(tree, node) != null)
    }

    /**
     * How much of the visible tree's right edge a scrollbar drawn over it covers: the new UI's vertical scrollbar is not
     * opaque and lies over the viewport, as the outline also allows for.
     */
    private fun overlay(visible: Rectangle): Int {
        val pane = SwingUtilities.getAncestorOfClass(JScrollPane::class.java, tree) as? JScrollPane ?: return 0
        val bar = pane.verticalScrollBar ?: return 0
        if (!bar.isVisible || bar.isOpaque || bar.parent == null) return 0
        val barX = SwingUtilities.convertPoint(bar.parent, bar.x, bar.y, tree).x
        return (visible.x + visible.width - barX).coerceIn(0, bar.width)
    }

    /** Hides the buttons when the pointer leaves the tree for anything but the buttons. */
    private class TreeListener(private val buttons: TreeReviewButtons) : MouseAdapter() {
        override fun mouseMoved(e: MouseEvent) = buttons.hover(e.y)

        override fun mouseDragged(e: MouseEvent) = buttons.hideButtons()

        override fun mouseExited(e: MouseEvent) {
            val point = SwingUtilities.convertPoint(e.component, e.point, buttons)
            if (!buttons.isVisible || !buttons.contains(point)) buttons.hideButtons()
        }
    }

    companion object {
        const val MARK_ACTION = "SmartDiff.ChangesTree.MarkReviewed"
        const val UNMARK_ACTION = "SmartDiff.ChangesTree.UnmarkReviewed"
        const val LATER_ACTION = "SmartDiff.ChangesTree.ReviewLater"
        const val REMOVE_LATER_ACTION = "SmartDiff.ChangesTree.RemoveReviewLater"

        /** Adds the buttons to [tree] once; a second call finds them. */
        fun install(tree: ChangesTree): TreeReviewButtons {
            of(tree)?.let { return it }
            val buttons = TreeReviewButtons(tree)
            tree.add(buttons)
            val listener = TreeListener(buttons)
            tree.addMouseListener(listener)
            tree.addMouseMotionListener(listener)
            // Scrolling moves the tree in its viewport, and a resize or a scrollbar changes its visible area (R12).
            val follow = { buttons.relocate(pointer(tree)) }
            tree.addComponentListener(object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent) = follow()
                override fun componentResized(e: ComponentEvent) = follow()
            })
            (tree.parent as? JViewport)?.addChangeListener { follow() }
            return buttons
        }

        /** Where the pointer is over [tree] or its buttons, or null; without a screen, never. */
        private fun pointer(tree: ChangesTree): Point? = try {
            tree.getMousePosition(true)
        } catch (e: HeadlessException) {
            null
        }

        /** The buttons of [tree], if installed. */
        fun of(tree: ChangesTree): TreeReviewButtons? = tree.components.firstNotNullOfOrNull { it as? TreeReviewButtons }
    }
}
