package io.github.agadek.smartdiff.ui

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.JBUI
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import javax.swing.JTree
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel

/** The buttons an outline row shows while the pointer is over it (outline/26 R1 to R15). */
class RowButtonsTest : BasePlatformTestCase() {

    private val markable = OutlineItem(ItemKind.CHANGE, "method a()")
    private val plain = OutlineItem(ItemKind.FORMATTING_GROUP, "Formatting-only (1)")

    private val toggledReviewed = mutableListOf<OutlineItem>()
    private val toggledLater = mutableListOf<OutlineItem>()
    private var enabled = true
    private var allReviewed = false
    private var allLater = false
    private var shortcuts = mapOf<String, String>()
    private var canComment = false
    private val commented = mutableListOf<OutlineItem>()

    private val target = object : RowButtons.Target {
        override val enabled: Boolean get() = this@RowButtonsTest.enabled
        override fun isMarkable(item: OutlineItem) = item === markable
        override fun allReviewed(item: OutlineItem) = allReviewed
        override fun allLater(item: OutlineItem) = allLater
        override fun toggleReviewed(item: OutlineItem) {
            toggledReviewed += item
        }
        override fun toggleLater(item: OutlineItem) {
            toggledLater += item
        }
        override fun canComment(item: OutlineItem) = canComment
        override fun comment(item: OutlineItem) {
            commented += item
        }
    }

    private lateinit var tree: JTree
    private lateinit var buttons: RowButtons

    override fun setUp() {
        super.setUp()
        val root = DefaultMutableTreeNode()
        root.add(DefaultMutableTreeNode(markable))
        root.add(DefaultMutableTreeNode(plain))
        tree = JTree(DefaultTreeModel(root))
        tree.isRootVisible = false
        tree.setSize(400, 200)
        tree.doLayout()
        buttons = RowButtons(tree, target) { shortcuts[it].orEmpty() }
    }

    private fun event(id: Int, x: Int, y: Int) =
        MouseEvent(tree, id, 0, if (id == MouseEvent.MOUSE_PRESSED) InputEvent.BUTTON1_DOWN_MASK else 0, x, y, 1, false, MouseEvent.BUTTON1)

    private fun centreOf(row: Int, button: RowButtons.Button): Pair<Int, Int> {
        val strip = buttons.strip(row)!!
        val size = JBUI.scale(RowButtons.ICON_SIZE)
        val gap = JBUI.scale(RowButtons.GAP)
        return strip.x + gap + button.ordinal * (size + gap) + size / 2 to strip.y + strip.height / 2
    }

    // outline/26-review-buttons R2, R3
    fun `test outline 26 R2 R3 only a markable row has buttons, at the right edge`() {
        val strip = buttons.strip(0)
        assertNotNull(strip)
        assertEquals("the strip ends at the visible right edge", tree.visibleRect.x + tree.visibleRect.width, strip!!.x + strip.width)
        assertNull("a row no mark can be put on has none", buttons.strip(1))
        val (x, _) = centreOf(0, RowButtons.Button.REVIEWED)
        assertEquals(RowButtons.Button.REVIEWED, buttons.buttonAt(0, x))
        assertEquals(RowButtons.Button.LATER, buttons.buttonAt(0, centreOf(0, RowButtons.Button.LATER).first))
        assertNull("the row's text is not a button", buttons.buttonAt(0, 5))
    }

    // outline/26-review-buttons narrow outline
    fun `test outline 26 a narrow outline shows no buttons`() {
        tree.setSize(JBUI.scale(2 * (RowButtons.ICON_SIZE + RowButtons.GAP) + RowButtons.GAP + RowButtons.MIN_ROOM) - 1, 200)
        assertNull(buttons.strip(0))
    }

    // outline/26-review-buttons R5, R9
    fun `test outline 26 R5 R9 tooltips name the action and its shortcut`() {
        assertEquals("Mark as Reviewed (Space)", buttons.tooltip(RowButtons.Button.REVIEWED, markable))
        assertEquals("no shortcut, none shown", "Review Later", buttons.tooltip(RowButtons.Button.LATER, markable))
        val keyed = RowButtons(tree, target, toggleKey = { "Shift+Space" }) { shortcuts[it].orEmpty() }
        assertEquals("outline/54 R1: the key that marks now", "Mark as Reviewed (Shift+Space)", keyed.tooltip(RowButtons.Button.REVIEWED, markable))
        shortcuts = mapOf(OutlinePanel.REVIEW_LATER_ACTION to "Ctrl+L", OutlinePanel.REMOVE_REVIEW_LATER_ACTION to "Ctrl+Shift+L")
        assertEquals("Review Later (Ctrl+L)", buttons.tooltip(RowButtons.Button.LATER, markable))
        allReviewed = true
        allLater = true
        assertEquals("Unmark Reviewed (Space)", buttons.tooltip(RowButtons.Button.REVIEWED, markable))
        assertEquals("Remove Review Later (Ctrl+Shift+L)", buttons.tooltip(RowButtons.Button.LATER, markable))
        shortcuts = mapOf(OutlinePanel.REVIEW_LATER_ACTION to "Ctrl+L")
        assertEquals("outline/54 R8: Review Later's shortcut removes the flag too", "Remove Review Later (Ctrl+L)", buttons.tooltip(RowButtons.Button.LATER, markable))
    }

    // outline/26-review-buttons R6, R7, R8, R11
    fun `test outline 26 R6 R7 R8 a press selects the row and toggles without reaching the tree`() {
        val (x, y) = centreOf(0, RowButtons.Button.REVIEWED)
        buttons.handle(event(MouseEvent.MOUSE_MOVED, x, y))
        assertEquals(0, buttons.hoveredRow)

        val press = event(MouseEvent.MOUSE_PRESSED, x, y)
        assertTrue(buttons.handle(press))
        assertTrue(press.isConsumed)
        assertEquals(listOf(markable), toggledReviewed)
        assertEquals("the row is selected", 0, tree.minSelectionRow)
        assertTrue("the release is the button's", buttons.handle(event(MouseEvent.MOUSE_RELEASED, x, y)))
        assertTrue("the click is the button's", buttons.handle(event(MouseEvent.MOUSE_CLICKED, x, y)))

        val (lx, ly) = centreOf(0, RowButtons.Button.LATER)
        assertTrue(buttons.handle(event(MouseEvent.MOUSE_PRESSED, lx, ly)))
        assertEquals(listOf(markable), toggledLater)

        assertFalse("a press on the text is the tree's", buttons.handle(event(MouseEvent.MOUSE_PRESSED, 5, ly)))
        assertFalse(buttons.handle(event(MouseEvent.MOUSE_CLICKED, 5, ly)))
    }

    // outline/26-review-buttons R3, R4
    fun `test outline 26 R3 R4 the comment button shows only where the action is enabled, last`() {
        val two = buttons.strip(0)!!
        assertNull("without the action, no comment button", buttons.buttonAt(0, centreOf(0, RowButtons.Button.LATER).first + JBUI.scale(RowButtons.ICON_SIZE + RowButtons.GAP)))
        canComment = true
        val three = buttons.strip(0)!!
        assertEquals("one more icon", RowButtons.width(3), three.width)
        assertEquals(RowButtons.width(2), two.width)
        assertEquals("still at the visible right edge", tree.visibleRect.x + tree.visibleRect.width, three.x + three.width)
        assertEquals(RowButtons.Button.REVIEWED, buttons.buttonAt(0, centreOf(0, RowButtons.Button.REVIEWED).first))
        assertEquals(RowButtons.Button.COMMENT, buttons.buttonAt(0, centreOf(0, RowButtons.Button.COMMENT).first))
    }

    // outline/31-outline-review-keys R8
    fun `test outline 31 R8 the tooltips name the single keys while they are on`() {
        val keyed = RowButtons(tree, target, singleKeys = { true }) { shortcuts[it].orEmpty() }
        shortcuts = mapOf(RowButtons.COMMENT_ACTION to "Ctrl+Alt+Shift+;")
        canComment = true
        assertEquals("Review Later (L)", keyed.tooltip(RowButtons.Button.LATER, markable))
        assertEquals("Comment on This Change (C)", keyed.tooltip(RowButtons.Button.COMMENT, markable))
        allLater = true
        assertEquals("Remove Review Later (L)", keyed.tooltip(RowButtons.Button.LATER, markable))
        assertEquals("off, the Keymap shortcut as before", "Comment on This Change (Ctrl+Alt+Shift+;)", buttons.tooltip(RowButtons.Button.COMMENT, markable))
    }

    // outline/26-review-buttons R5, R6, R10
    fun `test outline 26 R5 R6 R10 the comment button selects the row and runs the action`() {
        canComment = true
        assertEquals("Comment on This Change", buttons.tooltip(RowButtons.Button.COMMENT, markable))
        shortcuts = mapOf(RowButtons.COMMENT_ACTION to "Ctrl+Alt+Shift+;")
        assertEquals("Comment on This Change (Ctrl+Alt+Shift+;)", buttons.tooltip(RowButtons.Button.COMMENT, markable))

        val (x, y) = centreOf(0, RowButtons.Button.COMMENT)
        buttons.handle(event(MouseEvent.MOUSE_MOVED, x, y))
        assertTrue(buttons.handle(event(MouseEvent.MOUSE_PRESSED, x, y)))
        assertEquals(listOf(markable), commented)
        assertEquals("the row is selected", 0, tree.minSelectionRow)
        assertTrue("nothing else is toggled", toggledReviewed.isEmpty() && toggledLater.isEmpty())
    }

    // outline/26-review-buttons R12
    fun `test outline 26 R12 over the row the tooltip is the row's full text`() {
        val (x, y) = centreOf(0, RowButtons.Button.REVIEWED)
        buttons.handle(event(MouseEvent.MOUSE_MOVED, 5, y))
        assertEquals(rowTooltip(markable), buttons.tooltip(event(MouseEvent.MOUSE_MOVED, 5, y)))
        assertEquals("Mark as Reviewed (Space)", buttons.tooltip(event(MouseEvent.MOUSE_MOVED, x, y)))
        buttons.handle(event(MouseEvent.MOUSE_EXITED, x, y))
        assertEquals(-1, buttons.hoveredRow)
        assertNull(buttons.tooltip(event(MouseEvent.MOUSE_MOVED, x, y)))
    }

    // outline/26-review-buttons R14, R15
    fun `test outline 26 R14 with the setting off nothing is shown or claimed`() {
        enabled = false
        val (x, y) = 300 to tree.getRowBounds(0).let { it.y + it.height / 2 }
        buttons.handle(event(MouseEvent.MOUSE_MOVED, x, y))
        assertNull(buttons.strip(0))
        assertNull(buttons.tooltip(event(MouseEvent.MOUSE_MOVED, x, y)))
        assertFalse(buttons.handle(event(MouseEvent.MOUSE_PRESSED, x, y)))
        assertTrue(toggledReviewed.isEmpty())
        enabled = true
        assertNotNull("turning it on shows them without a new comparison", buttons.strip(0))
    }
}
