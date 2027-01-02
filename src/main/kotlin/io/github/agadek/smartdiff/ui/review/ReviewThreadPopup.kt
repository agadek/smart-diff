package io.github.agadek.smartdiff.ui.review

import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.ui.popup.JBPopupListener
import com.intellij.openapi.ui.popup.LightweightWindowEvent
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import javax.swing.AbstractAction
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

/**
 * The thread popup of one outline row (outline/64 R4 to R7, R11, R14 to R16, R19, R25; details §4). It only draws a
 * [ReviewThreadPopupModel] and reports the buttons; the controller does the rest.
 */
internal class ReviewThreadPopup(
    model: ReviewThreadPopupModel,
    private val onStateChange: (ReviewThreadPopupModel.Entry) -> Unit,
    private val onReply: (ReviewThreadPopupModel.Entry) -> Unit,
    private val onNext: () -> Unit,
    private val closed: (ReviewThreadPopup) -> Unit,
) {
    var model: ReviewThreadPopupModel = model
        private set

    private val title = JBLabel().apply { font = JBUI.Fonts.label().asBold() }
    private val next = ActionLink(NEXT_UNRESOLVED) { onNext() }
    private val list = JPanel().apply { layout = BoxLayout(this, BoxLayout.Y_AXIS) }
    private val scroll = JBScrollPane(list).apply { border = JBUI.Borders.empty() }
    private val message = JBLabel().apply { foreground = UIUtil.getContextHelpForeground(); border = JBUI.Borders.empty(4, 10, 6, 10) }

    /** The thread panels in the order shown, for the keyboard and the tests. */
    internal val entryPanels = mutableListOf<JPanel>()

    /** Each entry's buttons, in the order shown: the state button, then Reply, either absent without a handle. */
    internal val buttons = mutableListOf<List<JButton>>()

    val component: JComponent = JPanel(BorderLayout()).apply {
        val header = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(6, 10, 4, 10)
            add(title, BorderLayout.CENTER)
            add(next, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)
        add(scroll, BorderLayout.CENTER)
        add(message, BorderLayout.SOUTH)
    }

    var popup: JBPopup? = null
        private set

    init {
        fill()
        // R15: Escape closes the popup; the popup gives the focus back to where it was.
        bind(component, KeyEvent.VK_ESCAPE) { close() }
    }

    /** Shows the popup at [point] with the focus on the first thread (R15). */
    fun show(point: RelativePoint) {
        val created = JBPopupFactory.getInstance().createComponentPopupBuilder(component, entryPanels.firstOrNull())
            .setRequestFocus(true)
            .setFocusable(true)
            .setMovable(true)
            .setResizable(false)
            .setCancelOnClickOutside(true)
            .setCancelKeyEnabled(true)
            .createPopup()
        popup = created
        created.addListener(object : JBPopupListener {
            override fun onClosed(event: LightweightWindowEvent) = closed(this@ReviewThreadPopup)
        })
        created.show(point)
    }

    /** Closes the popup, as Escape does (R15, R17); the popup's listener, or this call when it was never shown, tells the owner. */
    fun close() {
        val shown = popup
        popup = null
        if (shown != null) shown.cancel() else closed(this)
    }

    /** Draws [newModel], keeping the focus on the same button or thread (R9, R25). */
    fun update(newModel: ReviewThreadPopupModel) {
        if (newModel == model) return
        val focus = focused()
        model = newModel
        fill()
        focus?.let { (key, button) ->
            val index = model.entries.indexOfFirst { it.key == key }.takeIf { it >= 0 } ?: return@let
            (buttons[index].getOrNull(button) ?: entryPanels[index]).requestFocusInWindow()
        }
        popup?.pack(true, true)
    }

    /** The focused entry's key and the index of its focused button, -1 for the panel itself. */
    private fun focused(): Pair<Any, Int>? {
        val owner = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return null
        entryPanels.forEachIndexed { index, panel ->
            if (owner === panel || SwingUtilities.isDescendingFrom(owner, panel)) {
                return model.entries[index].key to buttons[index].indexOf(owner as? JButton)
            }
        }
        return null
    }

    private fun fill() {
        title.text = model.title
        next.isEnabled = model.hasNext
        message.text = model.message.orEmpty()
        message.isVisible = model.message != null
        list.removeAll()
        entryPanels.clear()
        buttons.clear()
        model.entries.forEachIndexed { index, entry -> list.add(entryPanel(index, entry)) }
        list.revalidate()
        list.repaint()
        // R6: at most 6 threads at once; the scroll pane shows the others.
        val shown = entryPanels.take(MAX_SHOWN).sumOf { it.preferredSize.height }
        scroll.preferredSize = Dimension(maxOf(list.preferredSize.width, JBUI.scale(320)), shown + JBUI.scale(2))
    }

    private fun entryPanel(index: Int, entry: ReviewThreadPopupModel.Entry): JPanel {
        val panel = JPanel(BorderLayout()).apply {
            isFocusable = true
            border = JBUI.Borders.empty(4, 10)
            accessibleContext.accessibleName = listOfNotNull(entry.header, entry.text).joinToString(": ")
        }
        val texts = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            add(JBLabel(entry.header).apply { font = JBUI.Fonts.label().asBold(); alignmentX = Component.LEFT_ALIGNMENT })
            entry.text?.let { add(JBLabel(it).apply { alignmentX = Component.LEFT_ALIGNMENT }) }
            if (entry.notes.isNotEmpty()) {
                add(JBLabel(entry.notes.joinToString(" · ")).apply {
                    foreground = UIUtil.getContextHelpForeground()
                    alignmentX = Component.LEFT_ALIGNMENT
                })
            }
        }
        panel.add(texts, BorderLayout.CENTER)
        val row = mutableListOf<JButton>()
        val actions = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(4), 0)).apply { isOpaque = false }
        entry.state?.let { row += button(it) { onStateChange(model.entries[index]) } }
        entry.reply?.let { row += button(it) { onReply(model.entries[index]) } }
        row.forEach(actions::add)
        if (row.isNotEmpty()) panel.add(actions, BorderLayout.SOUTH)
        // R15: Up and Down move between the threads; Tab moves between the buttons.
        bind(panel, KeyEvent.VK_UP) { entryPanels.getOrNull(index - 1)?.requestFocusInWindow() }
        bind(panel, KeyEvent.VK_DOWN) { entryPanels.getOrNull(index + 1)?.requestFocusInWindow() }
        entryPanels += panel
        buttons += row
        return panel
    }

    private fun button(button: ReviewThreadPopupModel.Button, action: () -> Unit): JButton = JButton(button.label).apply {
        isEnabled = button.enabled
        toolTipText = button.tooltip
        accessibleContext.accessibleName = button.accessibleName
        putClientProperty("ActionToolbar.smallVariant", true)
        addActionListener { action() }
    }

    private fun bind(component: JComponent, key: Int, action: () -> Unit) {
        val name = "smartdiff.thread.$key"
        component.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(key, 0), name)
        component.actionMap.put(name, object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    companion object {
        const val NEXT_UNRESOLVED = "Next Unresolved"
        const val MAX_SHOWN = 6
    }
}
