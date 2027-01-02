package io.github.agadek.smartdiff.ui

import com.intellij.icons.AllIcons
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Cursor
import java.awt.Dimension
import java.awt.event.ActionEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.KeyEvent
import javax.swing.AbstractAction
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.SwingConstants
import javax.swing.border.Border

/**
 * The minimised outline (outline/02 R8 to R11): a thin strip at the edge of the diff the outline sits at, with the
 * outline's icon, running along the bottom edge below the code (outline/65 R8, R9). Clicking
 * it, or pressing Enter or Space while it has focus, restores the panel at the splitter's remembered width without
 * comparing again. The summary line or fallback reason, when there is one, is the strip's tooltip and accessible name.
 */
internal class OutlineStrip(
    position: OutlinePosition = OutlinePosition.RIGHT,
    private val restore: () -> Unit,
) : JPanel(BorderLayout()) {

    internal val restoreButton = JButton(AllIcons.Toolwindows.ToolWindowStructure)

    private val idleBorder: Border = JBUI.Borders.empty(1)
    private val focusBorder: Border = JBUI.Borders.customLine(JBUI.CurrentTheme.Focus.focusColor(), 1)

    init {
        name = "smartdiff.outline.strip"
        isOpaque = false
        val alongBottom = position.vertical
        preferredSize = if (alongBottom) Dimension(0, JBUI.scale(WIDTH)) else Dimension(JBUI.scale(WIDTH), 0)
        minimumSize = preferredSize
        maximumSize = if (alongBottom) Dimension(Int.MAX_VALUE, JBUI.scale(WIDTH)) else Dimension(JBUI.scale(WIDTH), Int.MAX_VALUE)

        restoreButton.apply {
            isContentAreaFilled = false
            isBorderPainted = true
            isFocusPainted = false
            border = idleBorder
            if (alongBottom) {
                // outline/65 R9: along the bottom edge the count sits beside the icon, at the strip's start.
                horizontalAlignment = SwingConstants.LEFT
                verticalTextPosition = SwingConstants.CENTER
                horizontalTextPosition = SwingConstants.RIGHT
            } else {
                verticalAlignment = SwingConstants.TOP
                // outline/38 R6: the count sits under the icon, in the small font, so it fits the strip's width.
                verticalTextPosition = SwingConstants.BOTTOM
                horizontalTextPosition = SwingConstants.CENTER
            }
            font = JBUI.Fonts.smallFont()
            iconTextGap = JBUI.scale(2)
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            margin = JBUI.insets(2)
            addActionListener { restore() }
            // JButton binds Space but not Enter; Enter is the usual confirm key for a focused button.
            inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), RESTORE)
            actionMap.put(RESTORE, object : AbstractAction() {
                override fun actionPerformed(event: ActionEvent) = restoreButton.doClick()
            })
            addFocusListener(object : FocusAdapter() {
                override fun focusGained(event: FocusEvent) {
                    border = focusBorder
                }

                override fun focusLost(event: FocusEvent) {
                    border = idleBorder
                }
            })
        }
        // The button fills the strip, so a click anywhere on it restores the panel, not only on the icon.
        add(restoreButton, BorderLayout.CENTER)
        show(null)
    }

    /** The number under the icon: the changes left to review, or null for none (outline/38 R6). */
    internal var count: Int? = null
        private set

    /** Shows [detail] in the tooltip and accessible name, null before any result or fallback message, and [count] under the icon. */
    internal fun show(detail: String?, count: Int? = null) {
        this.count = count
        restoreButton.text = count?.let { if (it > MAX_COUNT) "$MAX_COUNT+" else "$it" }
        val text = if (detail.isNullOrBlank()) "Structural outline, minimized" else "Structural outline, minimized: $detail"
        toolTipText = text
        accessibleContext?.accessibleName = text
        restoreButton.toolTipText = text
        restoreButton.accessibleContext.accessibleName = "$text. Click or press Enter to restore."
    }

    private companion object {
        /** Thin enough to leave nearly all of the diff to the editors, wide enough for the icon (outline/02 R8); the height below the code. */
        const val WIDTH = 24

        const val RESTORE = "smartdiff.outline.restore"

        /** Larger counts show as `99+`, which still fits the strip (outline/38 R6). */
        const val MAX_COUNT = 99
    }
}
