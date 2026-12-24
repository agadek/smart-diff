package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.EquivalenceRule
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.CrossFileLink
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.Tag

/** A label a refactoring-only file may have, in the order the row lists them (changes-tree/12 R2). */
enum class RefactoringLabel(val text: String) {
    MOVED("moved"),
    RENAMED("renamed"),
    RENAME_CANDIDATE("rename candidate"),
    USAGES_RENAMED("usages renamed"),
    FORMATTING_ONLY("formatting-only"),
    COMMENT_ONLY("comment-only"),
    REWRITE_ONLY("rewrite-only"),
    IMPORTS("imports"),
}

/**
 * What one file adds to a refactoring-only commit (changes-tree/12 details, "Per-file verdict"): the labels found, the
 * removed and added declarations that count only as ends of an unchanged cross-file move (R8), and the equivalence rules
 * its rewrite-only changes need turned on (R7). A file that is not refactoring-only has no verdict.
 */
class RefactoringVerdict(
    val labels: Set<RefactoringLabel>,
    val crossFileEnds: List<CrossFileMoves.End> = emptyList(),
    val rewriteRules: Set<EquivalenceRule> = emptySet(),
)

/** The `Refactoring only` row of a tree: how many files and which labels (changes-tree/12 R1, R2). */
class RefactoringOnlyRow(val files: Int, val labels: List<RefactoringLabel>) {
    /** What the row claims: changed comments are named, since they still need reading (R20). */
    val title: String
        get() = when {
            RefactoringLabel.COMMENT_ONLY !in labels -> RefactoringOnly.TEXT
            labels.size == 1 -> RefactoringOnly.COMMENTS_TEXT
            else -> RefactoringOnly.WITH_COMMENTS_TEXT
        }

    /** The grey part, such as `4 files · moved, rename candidate` (R2). */
    val detail: String
        get() = (if (files == 1) "1 file" else "$files files") +
            if (labels.isEmpty()) "" else " · " + labels.joinToString(", ") { it.text }
}

/** The refactoring-only check (changes-tree/12), pure Kotlin over comparison results. */
object RefactoringOnly {

    const val TEXT = "Refactoring only"

    /** The row's text when every change is comment-only, and when some are (R20). */
    const val COMMENTS_TEXT = "Comments only"
    const val WITH_COMMENTS_TEXT = "Refactoring and comments only"

    /** The row's tooltip (R3). */
    const val TOOLTIP = "Every change in these files is a move, a rename, a renamed usage, or a formatting-only, " +
        "comment-only, rewrite-only or import change. A rename candidate counts only when the evidence for it is strong."

    private val QUIET = mapOf(
        Tag.MOVED to RefactoringLabel.MOVED,
        Tag.RENAMED to RefactoringLabel.RENAMED,
        Tag.RENAME_CANDIDATE to RefactoringLabel.RENAME_CANDIDATE,
        Tag.USAGES_RENAMED to RefactoringLabel.USAGES_RENAMED,
        Tag.FORMATTING_ONLY to RefactoringLabel.FORMATTING_ONLY,
        Tag.COMMENT_ONLY to RefactoringLabel.COMMENT_ONLY,
        Tag.REWRITE_ONLY to RefactoringLabel.REWRITE_ONLY,
    )

    /**
     * The verdict of one file compared as [result], or null when the file is not refactoring-only (R6 to R12). A file
     * whose result reports no change, such as a file only moved, gets an empty verdict when [sameFile] says both sides
     * exist (R11). Rewrite-only changes are labelled for every rule here; the tree checks the rules the user turned on.
     */
    fun verdict(result: ComparisonResult, oldText: CharSequence, newText: CharSequence, sameFile: Boolean = true): RefactoringVerdict? {
        if (result.status != Status.ANALYZED) return null
        val rows = OutlineModel.build(
            result, oldText, newText,
            formattingInline = true,
            markCommentOnly = true,
            rewriteOnly = EquivalenceRule.entries.toSet(),
        )
        if (rows.isEmpty() && !sameFile) return null
        val labels = LinkedHashSet<RefactoringLabel>()
        val ends = mutableListOf<CrossFileMoves.End>()
        val rules = LinkedHashSet<EquivalenceRule>()

        fun quiet(level: List<OutlineItem>): Boolean {
            for (item in level) {
                // R10: a file region change counts only when outline/25 says it is import-only; any other keeps the commit unmarked.
                if (item.kind == ItemKind.FILE_REGION && item.node?.importOnlyBlocks?.isNotEmpty() == true) {
                    labels += RefactoringLabel.IMPORTS
                    continue
                }
                if (item.kind != ItemKind.CHANGE) return false
                val tags = item.tags
                if (tags.size == 1 && (tags[0] == Tag.ADDED || tags[0] == Tag.REMOVED)) {
                    // R8: counts only as an end of an unchanged cross-file move, which the tree checks.
                    ends += CrossFileMoves.endOf(item) ?: return false
                    continue
                }
                if (Tag.RENAME_CANDIDATE in tags && item.node?.let { uncertainRename(result, it) } == true) return false
                for (tag in tags) {
                    labels += QUIET[tag] ?: return false
                    if (tag == Tag.REWRITE_ONLY) item.node?.rewriteRules?.let(rules::addAll)
                }
                if (!quiet(item.children)) return false
            }
            return true
        }
        if (!quiet(rows)) return null
        return RefactoringVerdict(labels, ends, rules)
    }

    /**
     * Whether the engine paired [node] with its old name on weaker than strong evidence (R21). A constructor renamed
     * with its class has no relationship of its own: the class's row decides.
     */
    private fun uncertainRename(result: ComparisonResult, node: ChangeNode): Boolean = result.relationships.any { relationship ->
        RelationshipKind.RENAME in relationship.kinds && relationship.confidence != Confidence.HIGH &&
            relationship.new.any { it.range == node.newRange }
    }

    /**
     * The row for a tree whose files have [verdicts], in tree order, or null when the tree is not refactoring-only
     * (R4, R5, R7 to R9). [links] are each file's cross-file links in the same order, or null when they are not
     * matched; [rewriteOnly] are the rules the user turned on.
     */
    fun of(
        verdicts: List<RefactoringVerdict?>,
        links: List<Map<CrossFileMoves.End, List<CrossFileLink>>>?,
        rewriteOnly: Set<EquivalenceRule>,
    ): RefactoringOnlyRow? {
        if (verdicts.isEmpty()) return null
        val labels = LinkedHashSet<RefactoringLabel>()
        for ((index, verdict) in verdicts.withIndex()) {
            if (verdict == null) return null
            if (!rewriteOnly.containsAll(verdict.rewriteRules)) return null
            labels += verdict.labels
            for (end in verdict.crossFileEnds) {
                val found = links?.getOrNull(index)?.get(end).orEmpty()
                if (found.none { it.kind == CrossFileKind.MOVE && it.edits == 0 }) return null
                labels += RefactoringLabel.MOVED
            }
        }
        return RefactoringOnlyRow(verdicts.size, RefactoringLabel.entries.filter { it in labels })
    }
}
