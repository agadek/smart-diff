package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.RefactoringsModel

/**
 * Pure Markdown formatter for the structural summaries of selected files (changes-tree/10 R4 to R13). It uses the
 * [OutlineItem] rows the trees draw, so copied titles, labels and nesting cannot disagree with the tree.
 */
object SummaryMarkdown {
    const val MAX_FILES = 500
    const val MAX_DECLARATION_LINES = 2_000

    /** One selected file, in tree order. [items] are the unfiltered rows of its structural summary (R10). */
    data class FileEntry(
        val path: String,
        val summary: String,
        val items: List<OutlineItem> = emptyList(),
        /** The outline's default quiet rows omit `high` confidence (outline/17 R6). */
        val quietRows: Boolean = true,
    )

    /** The formatted text and the counts the clipboard action reports and tests. */
    data class Output(
        val text: String,
        val files: Int,
        val declarationLines: Int,
        val omittedFiles: Int,
        val omittedDeclarationLines: Int,
    )

    /** Formats [files] in their order, within the file and declaration-line limits (R4, R13). */
    fun format(files: List<FileEntry>): Output {
        if (files.isEmpty()) return Output("", 0, 0, 0, 0)
        val included = files.take(MAX_FILES)
        val omittedFiles = files.size - included.size
        val totalDeclarationLines = included.sumOf { count(it.items) }
        val lines = mutableListOf<String>()
        var declarations = 0
        for (file in included) {
            lines += "- ${code(file.path)}: ${plain(file.summary.replace(" · ", ", "))}"
            fun visit(items: List<OutlineItem>, titles: List<String>, emittedDepth: Int) {
                for (item in items) {
                    val nextTitles = titles + io.github.agadek.smartdiff.ui.SignatureTitles.shown(item)
                    // Container-only rows repeat a path without adding a change. Omit them; their changed children stay
                    // at this level and carry the full title path (R7, R8 and the spec's exact example).
                    val emit = emits(item)
                    if (emit && declarations < MAX_DECLARATION_LINES) {
                        val title = nextTitles.joinToString(" › ") { code(it) }
                        val label = labels(item, file.quietRows)
                        lines += "  ".repeat(emittedDepth + 1) + "- $title" + if (label.isEmpty()) "" else ": $label"
                        declarations++
                    }
                    visit(item.children, nextTitles, emittedDepth + if (emit) 1 else 0)
                }
            }
            visit(file.items, emptyList(), 0)
        }
        val omittedDeclarationLines = totalDeclarationLines - declarations
        omittedLine(omittedFiles, omittedDeclarationLines)?.let(lines::add)
        return Output(lines.joinToString("\n"), included.size, declarations, omittedFiles, omittedDeclarationLines)
    }

    /** The labels the tree shows, except the current reviewer's `reviewed` state (R7, R9, R10). */
    private fun labels(item: OutlineItem, quietRows: Boolean): String =
        (item.tags.map { it.text } + listOfNotNull(item.note, item.confidence?.takeUnless { quietRows && it == Confidence.HIGH }?.name?.lowercase()))
            .joinToString(", ") { plain(it) }

    /**
     * Whether [item] gets its own line, decided by what the row is, never by whether a label is shown (R7, R9, R10).
     * Group and section rows, and a declaration row with no change of its own, only hold other rows. The refactorings
     * view's `No refactorings found` placeholder is a message, not a change. Every other row is emitted, including a
     * high-confidence relationship row whose only label is hidden by quieter rows.
     */
    private fun emits(item: OutlineItem): Boolean = when (item.kind) {
        ItemKind.SECTION, ItemKind.FORMATTING_GROUP, ItemKind.UNCERTAIN_GROUP, ItemKind.UNANALYZED_GROUP -> false
        ItemKind.CHANGE -> item.tags.isNotEmpty() || item.note != null || item.confidence != null
        ItemKind.EVIDENCE -> item.title != RefactoringsModel.NO_REFACTORINGS
        else -> true
    }

    /** Declaration lines the formatter would emit, by the same rule as [emits]. */
    private fun count(items: List<OutlineItem>): Int = items.sumOf { (if (emits(it)) 1 else 0) + count(it.children) }

    private fun omittedLine(files: Int, declarations: Int): String? {
        if (files == 0 && declarations == 0) return null
        val words = when {
            files > 0 && declarations > 0 -> "$files ${word(files, "file")} and $declarations declaration ${word(declarations, "line")}"
            files > 0 -> "$files ${word(files, "file")}"
            else -> "$declarations declaration ${word(declarations, "line")}"
        }
        return "- _$words left out._"
    }

    private fun word(count: Int, one: String): String = if (count == 1) one else one + "s"

    /** A CommonMark code span whose delimiter is longer than any backtick run in [text] (R11). */
    fun code(text: String): String {
        val longest = Regex("`+").findAll(text).maxOfOrNull { it.value.length } ?: 0
        val delimiter = "`".repeat(longest + 1)
        val pad = text.startsWith('`') || text.endsWith('`') || text.startsWith(' ') || text.endsWith(' ')
        return if (pad) "$delimiter $text $delimiter" else "$delimiter$text$delimiter"
    }

    /** Escapes non-code Markdown text and prevents raw HTML (R11). */
    internal fun plain(text: String): String = buildString {
        for (char in text) append(
            when (char) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '\\', '*', '_', '[', ']', '#', '`' -> "\\$char"
                else -> char
            },
        )
    }
}
