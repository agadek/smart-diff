package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.SummaryOrder
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.rowLabelTexts

/** A group of the overview, in the order it is shown (changes-tree/17 R2). */
enum class OverviewGroup(val title: String) {
    BEHAVIOUR("Behaviour changes"),
    MOVES("Moves and renames"),
    MINOR("Other minor changes"),
}

/**
 * One row of the overview: the change at [path] in the outline of the file at [file] in the set, whose path is [filePath],
 * named [name] (R3), with its outline [item], reviewed flag included.
 */
class OverviewRow(val file: Int, val filePath: String, val fileName: String, val name: String, val item: OutlineItem, val path: OutlinePath) {
    /** What the view draws and opens for this row, every label `appendItem` draws included, to tell whether a new build changed it (R7). */
    internal val key: String get() = (listOf(file, filePath, name, path, item.reviewed) + rowLabelTexts(item, quiet = false)).joinToString("\u0000")
}

/** A file of the set without a summary, at [path], by [name] with its [reason] (R8). */
class OverviewFile(val file: Int, val path: String, val name: String, val reason: String)

/**
 * What the overview shows for a set: its review progress (R6), its groups in order with their rows, each left out when
 * empty (R13), the files without a summary (R8), and whether every summarized file has no change (R13).
 */
class Overview(
    val progress: String,
    val progressTooltip: String?,
    val groups: List<Pair<OverviewGroup, List<OverviewRow>>>,
    val notSummarized: List<OverviewFile>,
    val noChanges: Boolean,
) {
    /** Everything the view draws, so a build that changes none of it is not drawn again (R7). */
    internal val key: String by lazy {
        (listOf(progress, progressTooltip, noChanges) +
            groups.flatMap { (group, rows) -> listOf(group) + rows.map { it.key } } +
            notSummarized.map { "${it.file}\u0000${it.path}\u0000${it.reason}" }).joinToString("\n")
    }

    /** A group's count: its rows, and for `Other minor changes` also its files, as `31 in 11 files` (R2, R4). */
    fun countText(group: OverviewGroup, rows: List<OverviewRow>): String {
        if (group != OverviewGroup.MINOR) return rows.size.toString()
        val files = rows.map { it.file }.distinct().size
        return "${rows.size} in $files ${if (files == 1) "file" else "files"}"
    }
}

/** Builds the overview of a change set from the summaries the tree recorded; it compares nothing (changes-tree/17 R17). */
object OverviewModel {

    const val NOT_SUMMARIZED = "Not summarized"
    const val NO_CHANGES = "No structural changes"
    const val COMPUTING = "computing…"
    const val NO_SUMMARY = "no structural summary"

    private val MOVES = SummaryOrder.MOVES.toSet()
    private val COSMETIC = SummaryOrder.COSMETIC.toSet()

    /** The overview of [set], with each summarized file's rows marked reviewed against [marksOf] (R6). */
    fun build(set: ChangeSet, totals: ChangeSetTotals, marksOf: (ChangeSetFile) -> List<ReviewedMark>): Overview {
        val rows = OverviewGroup.entries.associateWith { mutableListOf<OverviewRow>() }
        val notSummarized = mutableListOf<OverviewFile>()
        var summarized = 0
        set.files.forEachIndexed { at, file ->
            val summary = file.summary
            when {
                file.pending -> notSummarized += OverviewFile(at, file.path, file.name, COMPUTING)
                summary == null -> notSummarized += OverviewFile(at, file.path, file.name, NO_SUMMARY)
                file.generated || summary.review == null -> notSummarized += OverviewFile(at, file.path, file.name, summary.text)
                else -> {
                    summarized++
                    val items = ReviewProgress.of(summary.review, summary.items, marksOf(file)).items
                    walk(items, emptyList(), emptyList()) { item, path, containers ->
                        val group = groupOf(item) ?: return@walk
                        rows.getValue(group) += OverviewRow(at, file.path, file.name, nameOf(item, containers), item, OutlinePath.of(path))
                    }
                }
            }
        }
        val groups = OverviewGroup.entries.map { it to rows.getValue(it).toList() }.filter { it.second.isNotEmpty() }
        return Overview(totals.treeText, totals.tooltip, groups, notSummarized, noChanges = summarized > 0 && groups.isEmpty())
    }

    /**
     * Visits each row the overview lists, with its path from the top level and its declaration containers (R11): rows with
     * a label of their own and unanalyzed ranges, inside groups and containers, but not code moves, relationships or
     * container-only rows.
     */
    private fun walk(
        items: List<OutlineItem>,
        path: List<OutlineItem>,
        containers: List<OutlineItem>,
        visit: (OutlineItem, List<OutlineItem>, List<OutlineItem>) -> Unit,
    ) {
        for (item in items) {
            val here = path + item
            when (item.kind) {
                ItemKind.FORMATTING_GROUP, ItemKind.UNCERTAIN_GROUP, ItemKind.UNANALYZED_GROUP -> walk(item.children, here, containers, visit)
                ItemKind.UNANALYZED_RANGE -> visit(item, here, containers)
                ItemKind.CHANGE, ItemKind.FILE_REGION -> {
                    if (item.tags.isNotEmpty() && !item.isContainerOnly) visit(item, here, containers)
                    walk(item.children, here, if (item.kind == ItemKind.CHANGE) containers + item else containers, visit)
                }
                else -> Unit
            }
        }
    }

    /** The row's labels as the summary line counts them (R9), or null for a row the overview does not list (R10). */
    internal fun labelsOf(item: OutlineItem): List<String>? {
        if (item.kind == ItemKind.UNANALYZED_RANGE) return listOf(Tag.UNANALYZED.text)
        val labels = item.tags.map { OutlineModel.countedLabel(it, item.node) }
        val move = item.crossFileLinks.firstOrNull { it.kind == CrossFileKind.MOVE } ?: return labels
        // R10: a cross-file move is one row at its new place; R9: one with edits, or uncounted ones, is a behaviour change.
        if (move.removed) return null
        val moved = if (move.edits == 0) Tag.MOVED.text else Tag.CHANGED.text
        return labels.filter { it != Tag.ADDED.text } + moved
    }

    /**
     * The earliest group of [item]'s labels (R9); a label no group names, such as `signature changed`, is read as a
     * behaviour change.
     */
    internal fun groupOf(item: OutlineItem): OverviewGroup? {
        val labels = labelsOf(item) ?: return null
        return when {
            labels.any { it !in MOVES && it !in COSMETIC } -> OverviewGroup.BEHAVIOUR
            labels.any { it in MOVES } -> OverviewGroup.MOVES
            else -> OverviewGroup.MINOR
        }
    }

    /**
     * The row's name (R3): each containing declaration and the row's own, by name and signature without the kind, such
     * as `OrderService.total(Order)`; a renamed row shows its old name, `OrderService.total → sum(Order)`. A row that is
     * not a declaration keeps its outline title.
     */
    internal fun nameOf(item: OutlineItem, containers: List<OutlineItem>): String {
        val own = item.node?.let { declarationName(it, renamed = true) } ?: return item.title
        return (containers.mapNotNull { it.node?.let { node -> declarationName(node, renamed = false) } } + own).joinToString(".")
    }

    private fun declarationName(node: ChangeNode, renamed: Boolean): String? {
        val subject = node.subject as? Subject.Declaration ?: return null
        val from = node.renamedFrom as? Subject.Declaration
        val name = if (renamed && from != null) "${OutlineModel.name(from)} → ${subject.name}" else OutlineModel.name(subject)
        return name + (subject.signature?.let { "($it)" } ?: "")
    }
}
