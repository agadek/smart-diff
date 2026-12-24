package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.ui.SimpleTextAttributes
import io.github.agadek.smartdiff.ui.CHANGED_SINCE_REVIEW_LABEL
import io.github.agadek.smartdiff.ui.SummaryPart
import io.github.agadek.smartdiff.ui.SummaryRole
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.readableOn
import io.github.agadek.smartdiff.ui.secondaryAttributes
import io.github.agadek.smartdiff.ui.summaryColor

/**
 * How a file row of the Changes tree and the review trees draws its summary (changes-tree/01 R15 to R18): the changes
 * since review first (changes-tree/09 R22), then the counts of behaviour changes in their labels' colours, then the minor
 * counts in theirs (outline/51 R1, R3), folded into one grey `+N minor` count when the summary has more than [FOLD_AFTER]
 * counts, then the rest, such as `2 hidden`, as they were. The reviewed part, such as `1/2 reviewed`, is drawn as an icon before the file name
 * instead (changes-tree/09 R1, R2). The summary text itself, which the tooltip and the tests read, stays as it is.
 */
internal object TreeSummaryText {

    /** The most counts a summary shows before its minor counts fold into one (R16). */
    const val FOLD_AFTER = 4

    private const val SEPARATOR = " · "

    /** The labels of behaviour changes, in the order they are shown (R15). */
    private val BEHAVIOUR: List<String> = listOf(
        Tag.CHANGED.text, Tag.ADDED.text, Tag.REMOVED.text, Tag.RENAME_CANDIDATE.text, Tag.UNCERTAIN.text, Tag.UNANALYZED.text,
    )

    /** The labels of minor changes, in the order they are shown (R15). */
    private val MINOR: List<String> = listOf(
        "extracted", "inlined", Tag.MOVED.text, Tag.RENAMED.text, Tag.USAGES_RENAMED.text, Tag.FORMATTING_ONLY.text, Tag.COMMENT_ONLY.text,
        Tag.REWRITE_ONLY.text,
    )

    private val COUNT = Regex("""(\d+) (.+)""")

    /** The part [ReviewProgressIcon] stands for on the row (changes-tree/09 R1, R2). */
    private val REVIEWED = Regex("""\d+/\d+ reviewed|all reviewed""")

    /**
     * The parts [summary] is drawn as, each with the label whose colour it takes, or none for grey; a summary without
     * counts, such as a reason, is one grey part. With [fold] off, every minor count is a part of its own.
     */
    fun parts(summary: String, fold: Boolean = true): List<SummaryPart> {
        val (since, all) = summary.split(SEPARATOR).filterNot(REVIEWED::matches).partition { it.endsWith(" $CHANGED_SINCE_REVIEW_LABEL") }
        val counts = all.mapNotNull { part -> COUNT.matchEntire(part)?.let { Triple(part, it.groupValues[2], it.groupValues[1].toInt()) } }
        val behaviour = counts.filter { it.second in BEHAVIOUR }.sortedBy { BEHAVIOUR.indexOf(it.second) }
        val minor = counts.filter { it.second in MINOR }.sortedBy { MINOR.indexOf(it.second) }
        if (behaviour.isEmpty() && minor.isEmpty()) return (since + all).map(::plain)
        val ordered = since.map(::plain) + behaviour.map { (text, label, _) -> SummaryPart(text, Tag.entries.firstOrNull { it.text == label }) } +
            if (fold && behaviour.size + minor.size > FOLD_AFTER && minor.isNotEmpty()) {
                listOf(SummaryPart("+${minor.sumOf { it.third }} minor"))
            } else {
                minor.map { (text, label, _) -> SummaryPart(text, Tag.entries.firstOrNull { it.text == label }, SummaryRole.of(text)) }
            }
        val labelled = (behaviour + minor).mapTo(HashSet()) { it.first }
        return ordered + all.filter { it !in labelled }.map(::plain)
    }

    /** A part with no change label, such as `1 hidden` or `1 changed since review` (outline/51 R7). */
    private fun plain(text: String): SummaryPart = SummaryPart(text, role = SummaryRole.of(text))

    /**
     * The row's tooltip: [tooltip], then the full summary when its minor counts are folded (R17) or its reviewed part is
     * drawn as an icon (changes-tree/09 R21), in the row's order with the reviewed part last; null for neither.
     */
    fun tooltip(summary: String, tooltip: String?): String? {
        val folded = parts(summary).any { it.tag == null && FOLDED.matches(it.text) }
        val reviewed = summary.split(SEPARATOR).filter(REVIEWED::matches)
        val full = (parts(summary, fold = false).map { it.text } + reviewed).joinToString(SEPARATOR)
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
     * tooltip from [tooltip] and the full summary (R15 to R17).
     */
    fun render(renderer: ChangesBrowserNodeRenderer, prefix: String, summary: String, tooltip: String?, progress: ReviewProgress? = null, selected: Boolean = false) {
        if (progress != null && progress.reviewed.isNotEmpty()) {
            renderer.icon = ReviewProgressIcon(renderer.icon, progress.reviewed.size, progress.total, selected)
        }
        val parts = parts(summary)
        val secondary = readableOn(renderer, secondaryAttributes())
        if (parts.isNotEmpty()) renderer.append(prefix, secondary)
        parts.forEachIndexed { i, part ->
            if (i > 0) renderer.append(SEPARATOR, secondary)
            renderer.append(part.text, summaryColor(part)?.let { readableOn(renderer, SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, it)) } ?: secondary)
        }
        tooltip(summary, tooltip)?.let { renderer.toolTipText = it }
    }
}
