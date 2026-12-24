package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.tree.DefaultMutableTreeNode

/**
 * The buttons a row of the outline shows while the pointer is over it (outline/26 R1 to R15): "Mark as Reviewed" and
 * "Review Later" at the right edge of the visible outline. They are painted by the tree, not components, so the tree's
 * focus order and keys are unchanged. [OutlinePanel]'s tree passes its mouse events, painting and tooltips through here.
 */
internal class RowButtons(
    private val tree: JTree,
    private val target: Target,
    /** Whether the outline's single keys are on, so the tooltips name them instead of Keymap shortcuts (outline/31 R8). */
    private val singleKeys: () -> Boolean = { false },
    /** The key that marks or unmarks the selected row now (outline/54 R1, R4). */
    private val toggleKey: () -> String = { "Space" },
    private val shortcut: (String) -> String = KeymapUtil::getFirstKeyboardShortcutText,
) {

    /** What the buttons read and change, so they can be tried without a diff (outline/26 details). */
    internal interface Target {
        /** Whether the buttons are on (R1, R14). */
        val enabled: Boolean
        /** Whether [item] has a change a reviewed mark can be put on (R2). */
        fun isMarkable(item: OutlineItem): Boolean
        /** Whether every change of [item] is reviewed (R9). */
        fun allReviewed(item: OutlineItem): Boolean
        /** Whether every change of [item] is flagged for later (R9). */
        fun allLater(item: OutlineItem): Boolean
        fun toggleReviewed(item: OutlineItem)
        fun toggleLater(item: OutlineItem)
        /** Whether "Comment on This Change" (outline/27) is enabled for [item], so its button shows (R4). */
        fun canComment(item: OutlineItem): Boolean = false
        /** Runs "Comment on This Change" on [item], already selected (R10). */
        fun comment(item: OutlineItem) = Unit
    }

    internal enum class Button(val icon: Icon) {
        REVIEWED(AllIcons.Actions.Checked),
        LATER(AllIcons.Vcs.History),
        COMMENT(AllIcons.General.Balloon),
    }

    /** The row under the pointer, or -1. */
    internal var hoveredRow: Int = -1
        private set

    /** Set by a press on a button: the release and the click that follow it are not the row's (R6, R11). */
    private var swallowing = false

    /** Forgets the row under the pointer, after the rows are built again; the next mouse move sets it again. */
    fun clear() {
        if (hoveredRow == -1) return
        hoveredRow = -1
        tree.repaint()
    }

    /**
     * Takes the tree's mouse event before the tree does. Returns true when the event was a button's, so the tree must
     * not see it.
     */
    fun handle(event: MouseEvent): Boolean {
        when (event.id) {
            MouseEvent.MOUSE_MOVED, MouseEvent.MOUSE_DRAGGED -> hover(rowAt(event))
            MouseEvent.MOUSE_EXITED -> clear()
            MouseEvent.MOUSE_PRESSED -> {
                val button = if (SwingUtilities.isLeftMouseButton(event)) buttonAt(event) else null
                if (button != null) {
                    press(button.first, button.second)
                    swallowing = true
                    event.consume()
                    return true
                }
                swallowing = false
            }
            MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED -> if (swallowing) {
                if (event.id == MouseEvent.MOUSE_CLICKED) swallowing = false
                event.consume()
                return true
            }
        }
        return false
    }

    /** The tooltip over the buttons' row: the button's name and shortcut, or the row's full text (R5, R12). */
    fun tooltip(event: MouseEvent): String? {
        val row = buttonRow() ?: return null
        val bounds = tree.getRowBounds(row) ?: return null
        if (event.y !in bounds.y until bounds.y + bounds.height) return null
        val item = item(row) ?: return null
        val button = buttonAt(row, event.x)
        return if (button == null) rowTooltip(item) else tooltip(button, item)
    }

    /** "Mark as Reviewed (Shift+Space)", or the action that undoes the state when every change of the row has it (R5, R9). */
    internal fun tooltip(button: Button, item: OutlineItem): String {
        val (text, key) = when (button) {
            Button.REVIEWED -> (if (target.allReviewed(item)) "Unmark Reviewed" else "Mark as Reviewed") to toggleKey()
            Button.LATER -> when {
                singleKeys() -> (if (target.allLater(item)) "Remove Review Later" else "Review Later") to OutlineKeys.Key.LATER.text
                target.allLater(item) -> "Remove Review Later" to removeLaterShortcut(shortcut)
                else -> "Review Later" to shortcut(OutlinePanel.REVIEW_LATER_ACTION)
            }
            Button.COMMENT -> COMMENT_TEXT to if (singleKeys()) OutlineKeys.Key.COMMENT.text else shortcut(COMMENT_ACTION)
        }
        return if (key.isEmpty()) text else "$text ($key)"
    }

    /** Paints the buttons of the row under the pointer over the drawn rows (R3, R9, R12, R13). */
    fun paint(graphics: Graphics) {
        val row = buttonRow() ?: return
        val item = item(row) ?: return
        val strip = strip(row) ?: return
        val g = graphics.create() as Graphics2D
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = if (tree.isRowSelected(row)) UIUtil.getTreeSelectionBackground(tree.hasFocus()) else tree.background
            g.fillRect(strip.x, strip.y, strip.width, strip.height)
            for ((button, area) in areas(strip, buttons(item))) {
                val set = when (button) {
                    Button.REVIEWED -> target.allReviewed(item)
                    Button.LATER -> target.allLater(item)
                    Button.COMMENT -> false
                }
                if (set) {
                    g.color = JBUI.CurrentTheme.ActionButton.pressedBackground()
                    val arc = JBUI.scale(4)
                    g.fillRoundRect(area.x, area.y, area.width, area.height, arc, arc)
                }
                val icon = button.icon
                icon.paintIcon(tree, g, area.x + (area.width - icon.iconWidth) / 2, area.y + (area.height - icon.iconHeight) / 2)
            }
        } finally {
            g.dispose()
        }
    }

    /** The button under [x] on [row], if the row shows buttons. */
    internal fun buttonAt(row: Int, x: Int): Button? {
        val strip = strip(row) ?: return null
        val item = item(row) ?: return null
        return areas(strip, buttons(item)).firstOrNull { (_, area) -> x >= area.x && x < area.x + area.width }?.first
    }

    /** The strip the buttons of [row] take at the right edge of the visible outline, or null when it shows none (R3, narrow outline). */
    internal fun strip(row: Int): Rectangle? {
        if (!target.enabled) return null
        val item = item(row) ?: return null
        if (!target.isMarkable(item)) return null
        val bounds = tree.getRowBounds(row) ?: return null
        val visible = tree.visibleRect
        val width = width(buttons(item).size)
        if (visible.width < width + JBUI.scale(MIN_ROOM)) return null
        return Rectangle(visible.x + visible.width - width, bounds.y, width, bounds.height)
    }

    /** The row's buttons: "Comment on This Change" only where that action is enabled for it (R3, R4). */
    private fun buttons(item: OutlineItem): List<Button> = buttons(target.canComment(item))

    private fun press(row: Int, button: Button) {
        val item = item(row) ?: return
        // R6: selected as a click on the row selects it, which shows it in the editors.
        tree.selectionPath = tree.getPathForRow(row)
        when (button) {
            Button.REVIEWED -> target.toggleReviewed(item)
            Button.LATER -> target.toggleLater(item)
            Button.COMMENT -> target.comment(item)
        }
        tree.repaint()
    }

    private fun hover(row: Int) {
        if (row == hoveredRow) return
        hoveredRow = row
        tree.repaint()
    }

    /** The hovered row while it shows buttons. */
    private fun buttonRow(): Int? = hoveredRow.takeIf { it >= 0 && strip(it) != null }

    private fun buttonAt(event: MouseEvent): Pair<Int, Button>? {
        val row = rowAt(event)
        if (row < 0) return null
        return buttonAt(row, event.x)?.let { row to it }
    }

    /** The row whose height holds the pointer, wherever it is across the outline. */
    private fun rowAt(event: MouseEvent): Int {
        val row = tree.getClosestRowForLocation(event.x, event.y)
        val bounds = tree.getRowBounds(row) ?: return -1
        return if (event.y >= bounds.y && event.y < bounds.y + bounds.height) row else -1
    }

    private fun item(row: Int): OutlineItem? =
        (tree.getPathForRow(row)?.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? OutlineItem

    companion object {
        const val ICON_SIZE = 16
        const val GAP = 4

        /** Below this much room beside the strip, no buttons are painted (narrow outline). */
        const val MIN_ROOM = 40

        /**
         * The shortcut that takes the review-later flag off: the action's own, or that of Review Later, which removes the
         * flag of a flagged row (outline/54 R8).
         */
        fun removeLaterShortcut(shortcut: (String) -> String): String =
            shortcut(OutlinePanel.REMOVE_REVIEW_LATER_ACTION).ifEmpty { shortcut(OutlinePanel.REVIEW_LATER_ACTION) }

        const val COMMENT_TEXT = "Comment on This Change"

        /** "Comment on This Change" (outline/27), whose shortcut the comment button's tooltip shows (R5). */
        const val COMMENT_ACTION = "SmartDiff.CommentOnChange"

        /** The buttons in their order, with "Comment on This Change" only when [comment] (R3, R4). */
        fun buttons(comment: Boolean): List<Button> = if (comment) Button.entries else listOf(Button.REVIEWED, Button.LATER)

        /** The width of a strip of [count] buttons with their gaps, and a gap before them. */
        fun width(count: Int): Int = count * (JBUI.scale(ICON_SIZE) + JBUI.scale(GAP)) + JBUI.scale(GAP)

        /** Where each of [buttons] is drawn in [bounds]. */
        fun areas(bounds: Rectangle, buttons: List<Button>): List<Pair<Button, Rectangle>> {
            val size = JBUI.scale(ICON_SIZE)
            val gap = JBUI.scale(GAP)
            val top = bounds.y + (bounds.height - size) / 2
            return buttons.mapIndexed { index, button ->
                button to Rectangle(bounds.x + gap + index * (size + gap), top, size, size)
            }
        }
    }
}
