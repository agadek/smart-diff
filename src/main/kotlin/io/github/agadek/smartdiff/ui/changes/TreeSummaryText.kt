package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.Change
import com.intellij.openapi.vcs.changes.ChangesUtil
import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.ui.SimpleTextAttributes
import io.github.agadek.smartdiff.ui.CHANGED_SINCE_REVIEW_LABEL
import io.github.agadek.smartdiff.ui.MarkdownFiles
import io.github.agadek.smartdiff.ui.SummaryOrder
import io.github.agadek.smartdiff.ui.SummaryPart
import io.github.agadek.smartdiff.ui.SummaryRole
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.readableOn
import io.github.agadek.smartdiff.ui.secondaryAttributes
import io.github.agadek.smartdiff.ui.summaryColor

/**
 * How a file row of the Changes tree and the review trees draws its summary (changes-tree/01 R15 to R18): the changes
 * since review first (changes-tree/09 R22), then the counts of behaviour changes in their labels' colours, then the minor
 * counts in theirs (outline/51 R1, R3), folded into one grey `+N minor` count when the summary has more than
 * [SummaryOrder.FOLD_AFTER] counts, then the rest, such as `2 hidden`, as they were. The reviewed part, such as `1/2 reviewed`, is drawn as an icon before the file name
 * instead (changes-tree/09 R1, R2). The summary text itself, which the tooltip and the tests read, stays as it is.
 */
internal object TreeSummaryText {

    private const val SEPARATOR = " · "

    /** The part [ReviewProgressIcon] stands for on the row (changes-tree/09 R1, R2). */
    private val REVIEWED = Regex("""\d+/\d+ reviewed|all reviewed""")

    /**
     * The parts [summary] is drawn as, each with the label whose colour it takes, or none for grey; a summary without
     * counts, such as a reason, is one grey part. With [fold] off, every minor count is a part of its own. With
     * [sections], the summary of a Markdown file, the first labelled count says it counts sections when its label is
     * one of [SECTION_LABELS] (R19).
     */
    fun parts(summary: String, fold: Boolean = true, sections: Boolean = false): List<SummaryPart> {
        val (since, all) = summary.split(SEPARATOR).filterNot(REVIEWED::matches).partition { it.endsWith(" $CHANGED_SINCE_REVIEW_LABEL") }
        val ordered = SummaryOrder.order(all.map(::part), fold)
        val parts = since.map(::part) + ordered.behaviour + ordered.minor + ordered.rest
        return if (sections) withSections(parts) else parts
    }

    /** [parts] of a Markdown file's summary, whose first labelled count says it counts sections, such as `2 sections changed` (R19). */
    fun withSections(parts: List<SummaryPart>): List<SummaryPart> {
        val first = parts.indexOfFirst { it.tag != null }.takeIf { it >= 0 && parts[it].tag in SECTION_LABELS } ?: return parts
        return parts.toMutableList().apply { this[first] = this[first].copy(text = withSections(this[first].text)) }
    }

    /** `2 changed` as `2 sections changed`, `1 moved` as `1 section moved` (R19). */
    private fun withSections(count: String): String {
        val (n, label) = count.split(' ', limit = 2)
        return "$n ${if (n == "1") "section" else "sections"} $label"
    }

    /** The labels that read as a verb after `N sections`, such as `2 sections changed` (R19). */
    private val SECTION_LABELS = setOf(Tag.CHANGED, Tag.ADDED, Tag.REMOVED, Tag.MOVED, Tag.RENAMED)

    /** Whether [change]'s row counts sections: its file is Markdown (R19, languages/14 R2). Worked out once per node. */
    fun countsSections(change: Change): Boolean = MarkdownFiles.isMarkdown(ChangesUtil.getFilePath(change).name)

    /** [text] with the change label it counts, if any, or the role of a count such as `1 changed since review` (outline/51 R7). */
    private fun part(text: String): SummaryPart =
        SummaryPart(text, SummaryOrder.countedLabel(text)?.let { label -> Tag.entries.firstOrNull { it.text == label } }, SummaryRole.of(text))

    /**
     * The row's tooltip: [tooltip], then the full summary when its minor counts are folded (R17) or its reviewed part is
     * drawn as an icon (changes-tree/09 R21), in the row's order with the reviewed part last; null for neither.
     */
    fun tooltip(summary: String, tooltip: String?, sections: Boolean = false): String? {
        val folded = parts(summary).any { it.tag == null && FOLDED.matches(it.text) }
        val reviewed = summary.split(SEPARATOR).filter(REVIEWED::matches)
        val full = (parts(summary, fold = false, sections = sections).map { it.text } + reviewed).joinToString(SEPARATOR)
        val lines = listOfNotNull(tooltip, full.takeIf { folded || reviewed.isNotEmpty() })
        return when (lines.size) {
            0 -> null
            1 -> lines.single()
            else -> lines.joinToString("<br>", "<html>", "</html>") { it.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") }
        }
    }

    private val FOLDED = Regex("""\+\d+ minor""")

    /**
     * Draws [summary] after a file row's name and [progress] before it (changes-tree/09 R1, R2), and sets the row's
     * tooltip from [tooltip] and the full summary (R15 to R17); [sections] for a Markdown file's row (R19).
     */
    fun render(renderer: ChangesBrowserNodeRenderer, prefix: String, summary: String, tooltip: String?, progress: ReviewProgress? = null, selected: Boolean = false, sections: Boolean = false) {
        if (progress != null && progress.reviewed.isNotEmpty()) {
            renderer.icon = ReviewProgressIcon(renderer.icon, progress.reviewed.size, progress.total, selected)
        }
        val parts = parts(summary, sections = sections)
        val secondary = readableOn(renderer, secondaryAttributes())
        if (parts.isNotEmpty()) renderer.append(prefix, secondary)
        parts.forEachIndexed { i, part ->
            if (i > 0) renderer.append(SEPARATOR, secondary)
            renderer.append(part.text, summaryColor(part)?.let { readableOn(renderer, SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, it)) } ?: secondary)
        }
        tooltip(summary, tooltip, sections)?.let { renderer.toolTipText = it }
    }
}
