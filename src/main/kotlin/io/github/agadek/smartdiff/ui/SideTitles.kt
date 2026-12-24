package io.github.agadek.smartdiff.ui

import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.components.BorderLayoutPanel
import javax.swing.JComponent

/**
 * The SMART Diff viewer's side titles (outline/47): each title the platform made is shown after a bold tag, "Before"
 * above the left code and "After" above the right, so which side is the old code is clear at a glance.
 */
internal object SideTitles {

    const val BEFORE = "Before"
    const val AFTER = "After"

    /**
     * [titles], left then right, each after its tag while the setting is on (R2, R4). A missing title, as when the
     * request hides the titles, stays missing (R3); a list of another size is left as it is.
     */
    fun tag(titles: List<JComponent?>): List<JComponent?> {
        if (!SmartDiffSettings.getInstance().sideTitleTags || titles.size != 2) return titles
        return titles.mapIndexed { index, title -> title?.let { tagged(if (index == 0) BEFORE else AFTER, it) } }
    }

    private fun tagged(text: String, title: JComponent): JComponent {
        val tag = JBLabel(text).apply {
            font = JBUI.Fonts.label().asBold()
            border = JBUI.Borders.empty(0, 4, 0, 6)
            name = TAG_NAME
        }
        return BorderLayoutPanel().apply {
            isOpaque = false
            addToLeft(tag)
            addToCenter(title)
        }
    }

    /** The component name of a tag, for tests. */
    const val TAG_NAME = "smartdiff.sideTitleTag"
}
