package io.github.agadek.smartdiff.ui

import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ContentRevision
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
     * [titles], left then right, each after its tag while the setting is on and [leftIsEarlier] (R2, R4, R6). A missing
     * title, as when the request hides the titles, stays missing (R3); a list of another size is left as it is.
     */
    fun tag(titles: List<JComponent?>, leftIsEarlier: Boolean = true): List<JComponent?> {
        if (!leftIsEarlier || !SmartDiffSettings.getInstance().sideTitleTags || titles.size != 2) return titles
        return titles.mapIndexed { index, title -> title?.let { tagged(if (index == 0) BEFORE else AFTER, it) } }
    }

    /**
     * Whether the left side of a diff of [change], opened from [place], is the earlier version (R6): a version control
     * change, except one that names no place and compares with the working copy, as Compare with Branch and Compare with
     * Revision do, where the left side may be the newer one. Without a change, as in Compare Files, it is not known.
     */
    fun leftIsEarlier(change: Change?, place: String?): Boolean {
        if (change == null) return false
        val noPlace = place.isNullOrBlank() || place == ViewerSwitch.DEFAULT_PLACE
        return !(noPlace && isWorkingCopy(change.afterRevision))
    }

    /**
     * Whether [revision] is the working copy's text. Its class is found by name: 2026.3 keeps it in a module this
     * plugin's class loader does not see, so a reference to it would not link there.
     */
    private fun isWorkingCopy(revision: ContentRevision?): Boolean =
        generateSequence<Class<*>>(revision?.javaClass) { it.superclass }.any { it.name == WORKING_COPY_REVISION }

    private const val WORKING_COPY_REVISION = "com.intellij.openapi.vcs.changes.CurrentContentRevision"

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
