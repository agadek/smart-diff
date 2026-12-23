package io.github.agadek.smartdiff.ui

import com.intellij.diff.tools.util.PrevNextDifferenceIterable
import com.intellij.ui.ColorUtil
import com.intellij.util.ui.UIUtil

/**
 * What the SMART Diff viewer's toolbar counts while the outline lists changes (outline/46 R2): the outline's [changes],
 * the [reviewed] ones among them, counted as the outline's summary counts them.
 */
data class ToolbarCount(val changes: Int, val reviewed: Int) {

    /** `13 changes · 2/13 reviewed`; the reviewed part only while one is reviewed, as in the summary (outline/46 R2). */
    val text: String
        get() = listOfNotNull(
            plural(changes, "change"),
            "$reviewed/$changes reviewed".takeIf { reviewed > 0 },
        ).joinToString(OutlineModel.SUMMARY_SEPARATOR)

    /** The toolbar's label: [text], then [lineBlocks] in grey, or [text] alone without a line block (outline/46 R2). */
    fun label(lineBlocks: Int): String {
        if (lineBlocks <= 0) return text
        val grey = ColorUtil.toHtmlColor(UIUtil.getContextHelpForeground())
        return "<html>$text&nbsp;&nbsp;<font color=\"$grey\">${plural(lineBlocks, "line block")}</font></html>"
    }

    companion object {
        fun plural(n: Int, noun: String): String = if (n == 1) "1 $noun" else "$n ${noun}s"
    }
}

/**
 * The toolbar's up and down arrows (outline/46 R3): while [outline] counts the outline's changes, they select the next
 * or previous change row as "Next Change" and "Previous Change" do; otherwise they step through [native]'s line blocks.
 */
internal class OutlineStepping(
    private val outline: () -> OutlineController?,
    private val native: PrevNextDifferenceIterable,
) : PrevNextDifferenceIterable {

    private fun controller(): OutlineController? = outline()?.takeIf { it.toolbarCount() != null }

    override fun canGoNext(): Boolean = controller()?.canGoToChange(forward = true) ?: native.canGoNext()

    override fun canGoPrev(): Boolean = controller()?.canGoToChange(forward = false) ?: native.canGoPrev()

    override fun goNext() {
        val controller = controller()
        if (controller != null) controller.goToChange(forward = true) else native.goNext()
    }

    override fun goPrev() {
        val controller = controller()
        if (controller != null) controller.goToChange(forward = false) else native.goPrev()
    }
}
