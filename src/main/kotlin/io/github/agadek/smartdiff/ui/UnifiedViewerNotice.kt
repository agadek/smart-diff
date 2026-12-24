package io.github.agadek.smartdiff.ui

import com.intellij.ui.HyperlinkLabel
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.JPanel

/**
 * The strip at the unified viewer's right edge (outline/49 R1 to R3): the outline needs a side-by-side viewer, and the
 * link shows the same diff in the SMART Diff viewer. Without a [switch], it asks to pick a side-by-side viewer instead.
 */
internal class UnifiedViewerNotice(private val switch: ViewerSwitch.Switch?) : JPanel(BorderLayout()) {

    /** The link, or null when the window cannot switch (R3); for the tests. */
    internal val link: HyperlinkLabel?

    init {
        name = NAME
        border = JBUI.Borders.compound(JBUI.Borders.customLineLeft(JBUI.CurrentTheme.ToolWindow.borderColor()), JBUI.Borders.empty(8))
        val width = JBUI.scale(WIDTH)
        preferredSize = Dimension(width, 0)
        minimumSize = Dimension(width, 0)
        val text = JBLabel("<html>$TEXT</html>")
        val content = JPanel(BorderLayout(0, JBUI.scale(6))).apply {
            isOpaque = false
            add(text, BorderLayout.NORTH)
        }
        link = if (switch != null) {
            HyperlinkLabel(SWITCH).also { label ->
                label.addHyperlinkListener { ViewerSwitch.tool(FilteringDiffTool::class.java)?.let(switch::switchTo) }
                content.add(label, BorderLayout.CENTER)
            }
        } else {
            content.add(JBLabel("<html>$PICK</html>").apply { foreground = UIUtil.getContextHelpForeground() }, BorderLayout.CENTER)
            null
        }
        // The getter creates the context; the inherited field of the same name is still null here.
        getAccessibleContext().accessibleName = if (switch != null) TEXT else "$TEXT $PICK"
        add(content, BorderLayout.NORTH)
    }

    companion object {
        const val NAME = "smartdiff.unified.notice"
        const val TEXT = "The outline needs a side-by-side viewer."
        const val SWITCH = "Switch to side-by-side"
        const val PICK = "Pick a side-by-side viewer in the viewer list."

        /** Narrow, so the unified viewer keeps nearly all of the width, wide enough for a few words a line. */
        private const val WIDTH = 150
    }
}
