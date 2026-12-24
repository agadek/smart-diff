package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.vcs.changes.ui.ChangesBrowserNodeRenderer
import com.intellij.ui.SimpleTextAttributes
import io.github.agadek.smartdiff.ui.SummaryPart
import io.github.agadek.smartdiff.ui.SummaryRole
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.readableOn
import io.github.agadek.smartdiff.ui.secondaryAttributes
import io.github.agadek.smartdiff.ui.summaryColor

/**
 * How a file row of the Changes tree and the review trees draws its summary (changes-tree/01 R15 to R18): the counts of
 * behaviour changes first, in their labels' colours, then the quieter counts in theirs (outline/51 R1, R3), folded into one grey `+N quiet` count
 * when the summary has more than [FOLD_AFTER] counts, then the rest, such as `2 hidden` or `1/2 reviewed`, as they were.
 * The summary text itself, which Copy Structural Summary and the tests read, stays as it is.
 */
internal object TreeSummaryText {

    /** The most counts a summary shows before its quieter counts fold into one (R16). */
    const val FOLD_AFTER = 4

    private const val SEPARATOR = " · "

    /** The labels of behaviour changes, in the order they are shown (R15). */
    private val BEHAVIOUR: List<String> = listOf(
        Tag.CHANGED.text, Tag.ADDED.text, Tag.REMOVED.text, Tag.RENAME_CANDIDATE.text, Tag.UNCERTAIN.text, Tag.UNANALYZED.text,
    )

    /** The labels of quieter changes, in the order they are shown (R15). */
    private val QUIET: List<String> = listOf(
        "extracted", "inlined", Tag.MOVED.text, Tag.RENAMED.text, Tag.USAGES_RENAMED.text, Tag.FORMATTING_ONLY.text, Tag.COMMENT_ONLY.text,
        Tag.REWRITE_ONLY.text,
    )

    private val COUNT = Regex("""(\d+) (.+)""")

    /**
     * The parts [summary] is drawn as, each with the label whose colour it takes, or none for grey; a summary without
     * counts, such as a reason, is one grey part.
     */
    fun parts(summary: String): List<SummaryPart> {
        val all = summary.split(SEPARATOR)
        val counts = all.mapNotNull { part -> COUNT.matchEntire(part)?.let { Triple(part, it.groupValues[2], it.groupValues[1].toInt()) } }
        val behaviour = counts.filter { it.second in BEHAVIOUR }.sortedBy { BEHAVIOUR.indexOf(it.second) }
        val quiet = counts.filter { it.second in QUIET }.sortedBy { QUIET.indexOf(it.second) }
        if (behaviour.isEmpty() && quiet.isEmpty()) return listOf(SummaryPart(summary))
        val ordered = behaviour.map { (text, label, _) -> SummaryPart(text, Tag.entries.firstOrNull { it.text == label }) } +
            if (behaviour.size + quiet.size > FOLD_AFTER && quiet.isNotEmpty()) {
                listOf(SummaryPart("+${quiet.sumOf { it.third }} quiet"))
            } else {
                quiet.map { (text, label, _) -> SummaryPart(text, Tag.entries.firstOrNull { it.text == label }, SummaryRole.of(text)) }
            }
        val labelled = (behaviour + quiet).mapTo(HashSet()) { it.first }
        return ordered + all.filter { it !in labelled }.map { SummaryPart(it, role = SummaryRole.of(it)) }
    }

    /** The row's tooltip: [tooltip], then the full summary when its quieter counts are folded (R17); null for neither. */
    fun tooltip(summary: String, tooltip: String?): String? {
        val folded = parts(summary).any { it.tag == null && FOLDED.matches(it.text) }
        val lines = listOfNotNull(tooltip, summary.takeIf { folded })
        return when (lines.size) {
            0 -> null
            1 -> lines.single()
            else -> lines.joinToString("<br>", "<html>", "</html>") { it.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") }
        }
    }

    private val FOLDED = Regex("""\+\d+ quiet""")

    /** Draws [summary] after a file row's name, and sets the row's tooltip from [tooltip] and the full summary (R15 to R17). */
    fun render(renderer: ChangesBrowserNodeRenderer, prefix: String, summary: String, tooltip: String?) {
        val parts = parts(summary)
        val secondary = readableOn(renderer, secondaryAttributes())
        renderer.append(prefix, secondary)
        parts.forEachIndexed { i, part ->
            if (i > 0) renderer.append(SEPARATOR, secondary)
            renderer.append(part.text, summaryColor(part)?.let { readableOn(renderer, SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, it)) } ?: secondary)
        }
        tooltip(summary, tooltip)?.let { renderer.toolTipText = it }
    }
}
