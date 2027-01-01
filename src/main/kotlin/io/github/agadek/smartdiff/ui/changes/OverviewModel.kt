package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.CrossFileMoves
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.MarkdownFiles
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.OutlinePath
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.SummaryOrder
import io.github.agadek.smartdiff.ui.SummaryPart
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.rowLabelTexts

/** A group of the overview, in the order it is shown (changes-tree/17 R2). */
enum class OverviewGroup(val title: String) {
    BEHAVIOUR("Behaviour changes"),
    MOVES("Moves and renames"),
    MINOR("Other minor changes"),
    DOCS("Docs and imports"),
}

/**
 * One change row of the overview: the change at [path] in the outline of the file at [file] in the set, whose path is
 * [filePath], named [name] (R20), with its outline [item], reviewed flag included.
 */
class OverviewRow(val file: Int, val filePath: String, val name: String, val item: OutlineItem, val path: OutlinePath) {
    /** What the view draws and opens for this row, every label `appendItem` draws included, to tell whether a new build changed it (R7). */
    internal val key: String get() = (listOf(file, filePath, name, path, item.reviewed) + rowLabelTexts(item, quiet = false)).joinToString("\u0000")
}

/**
 * A file row of a group (R19): the file at [file] in the set, whose path is [path], by [name], with its [folder] when
 * another file of the group has the same name, its [counts] in that group, such as `2 changed · 1 added`, and its [rows].
 * It is [reviewed] when every change of it in the group that can be marked is (R6).
 */
class OverviewFile(
    val file: Int,
    val path: String,
    val name: String,
    val folder: String?,
    val counts: String,
    val rows: List<OverviewRow>,
    val reviewed: Boolean,
) {
    internal val key: String get() = (listOf(file, path, name, folder, counts, reviewed) + rows.map { it.key }).joinToString("\u0001")
}

/** A group with its file rows, and its [count] of changes and files, such as `12 in 5 files` (R2). */
class OverviewGroupRows(val group: OverviewGroup, val files: List<OverviewFile>) {
    val count: String = files.sumOf { it.rows.size }.let { n -> "$n in ${files.size} ${if (files.size == 1) "file" else "files"}" }
}

/** A file of the set without a summary, at [path], by [name] with its [reason] (R8). */
class NotSummarizedFile(val file: Int, val path: String, val name: String, val reason: String)

/**
 * What the overview shows for a set: its review progress (R6), its groups in order with their files, each left out when
 * empty (R13), the files without a summary (R8), and whether every summarized file has no change (R13).
 */
class Overview(
    val progress: String,
    val progressTooltip: String?,
    val groups: List<OverviewGroupRows>,
    val notSummarized: List<NotSummarizedFile>,
    val noChanges: Boolean,
) {
    /** Everything the view draws, so a build that changes none of it is not drawn again (R7). */
    internal val key: String by lazy {
        (listOf(progress, progressTooltip, noChanges) +
            groups.flatMap { group -> listOf(group.group) + group.files.map { it.key } } +
            notSummarized.map { "${it.file}\u0000${it.path}\u0000${it.reason}" }).joinToString("\n")
    }
}

/** Builds the overview of a change set from the summaries the tree recorded; it compares nothing (changes-tree/17 R17). */
object OverviewModel {

    const val NOT_SUMMARIZED = "Not summarized"
    const val NO_CHANGES = "No structural changes"
    const val COMPUTING = "computing…"
    const val NO_SUMMARY = "no structural summary"

    /** What an imports row adds to its file's counts, with no number (R19). */
    const val IMPORTS = "imports"

    private val MOVES = SummaryOrder.MOVES.toSet()
    private val COSMETIC = SummaryOrder.COSMETIC.toSet()
    private const val TEST_PREFIX = "test "

    /** The outline's groups that only gather rows, whose children the overview lists as its own (R11). */
    private val WRAPPERS = setOf(ItemKind.FORMATTING_GROUP, ItemKind.UNCERTAIN_GROUP, ItemKind.UNANALYZED_GROUP)

    /** The overview of [set], with each summarized file's rows marked reviewed against [marksOf] (R6). */
    fun build(set: ChangeSet, totals: ChangeSetTotals, marksOf: (ChangeSetFile) -> List<ReviewedMark>): Overview {
        val found = OverviewGroup.entries.associateWith { mutableListOf<Found>() }
        val notSummarized = mutableListOf<NotSummarizedFile>()
        var summarized = 0
        set.files.forEachIndexed { at, file ->
            val summary = file.summary
            val review = summary?.review
            when {
                file.pending -> notSummarized += NotSummarizedFile(at, file.path, file.name, COMPUTING)
                summary == null -> notSummarized += NotSummarizedFile(at, file.path, file.name, NO_SUMMARY)
                file.generated || review == null -> notSummarized += NotSummarizedFile(at, file.path, file.name, summary.text)
                else -> {
                    summarized++
                    val items = ReviewProgress.of(review, summary.items, marksOf(file)).items
                    val markdown = MarkdownFiles.isMarkdown(file.name)
                    val dropped = if (markdown) null else namedAsFile(file.name, items)
                    val rows = OverviewGroup.entries.associateWith { mutableListOf<OverviewRow>() }
                    walk(items, emptyList(), emptyList()) { item, path, containers ->
                        val labels = labelsOf(item) ?: return@walk
                        val group = if (markdown || OutlineModel.isImportsRow(item)) OverviewGroup.DOCS else groupOf(labels)
                        rows.getValue(group) += OverviewRow(at, file.path, nameOf(item, containers, dropped), item, OutlinePath.of(path))
                    }
                    for ((group, list) in rows) if (list.isNotEmpty()) found.getValue(group) += Found(at, file, list, markdown, review)
                }
            }
        }
        val groups = OverviewGroup.entries.mapNotNull { group ->
            val files = found.getValue(group).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val folders = folders(files.map { it.file })
            OverviewGroupRows(group, files.map { it.toFile(folders[it.file.path]) })
        }
        return Overview(totals.treeText, totals.tooltip, groups, notSummarized, noChanges = summarized > 0 && groups.isEmpty())
    }

    /** A file's rows in one group, before its folder is known. */
    private class Found(val at: Int, val file: ChangeSetFile, val rows: List<OverviewRow>, val markdown: Boolean, val review: ReviewIndex) {
        fun toFile(folder: String?): OverviewFile {
            // R6: a row that cannot be marked, such as an unanalyzed range, does not keep its file from being reviewed.
            val markable = rows.filter { row -> row.item.node?.let { it in review.markable } == true }
            val reviewed = markable.isNotEmpty() && markable.all { it.item.reviewed }
            return OverviewFile(at, file.path, file.name, folder, countsOf(rows, markdown), rows, reviewed)
        }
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
                in WRAPPERS -> walk(item.children, here, containers, visit)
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
        // R10: a cross-file move is one row at its new place; R9: one with edits, or uncounted ones, is a behaviour
        // change, and so is a row with several moves when any of them was edited.
        if (move.removed) return null
        val moved = if (CrossFileMoves.unchangedMove(item.crossFileLinks)) Tag.MOVED.text else Tag.CHANGED.text
        return labels.filter { it != Tag.ADDED.text } + moved
    }

    /**
     * The earliest group of [labels] (R9); a label no group names, such as `signature changed`, is read as a behaviour
     * change. Imports rows and Markdown files are in `Docs and imports` whatever their labels (R18).
     */
    internal fun groupOf(labels: List<String>): OverviewGroup = when {
        labels.any { it !in MOVES && it !in COSMETIC } -> OverviewGroup.BEHAVIOUR
        labels.any { it in MOVES } -> OverviewGroup.MOVES
        else -> OverviewGroup.MINOR
    }

    /**
     * A file's counts in one group, as the tree's file row counts them, such as `2 changed · 1 added` or `2 sections
     * changed` in a Markdown file, with `imports` after them for an imports row (R19).
     */
    private fun countsOf(rows: List<OverviewRow>, markdown: Boolean): String {
        val (imports, counted) = rows.partition { OutlineModel.isImportsRow(it.item) }
        val parts = counted.flatMap { labelsOf(it.item).orEmpty() }.groupingBy { it }.eachCount().map { (label, n) ->
            SummaryPart(SummaryOrder.countText(n, label), Tag.entries.firstOrNull { it.text == label })
        }
        val ordered = SummaryOrder.order(parts, fold = false).let { it.behaviour + it.minor + it.rest }
        val shown = if (markdown) TreeSummaryText.withSections(ordered) else ordered
        return (shown.map { it.text } + listOfNotNull(IMPORTS.takeIf { imports.isNotEmpty() })).joinToString(OutlineModel.SUMMARY_SEPARATOR)
    }

    /**
     * The folder shown for each of [files] whose name another of them has, by path: the fewest of its last folders that no
     * other file of that name has, such as `legacy` for `src/legacy/Cart.java` beside `src/Cart.java` (R19).
     */
    private fun folders(files: List<ChangeSetFile>): Map<String, String> =
        files.groupBy { it.name }.values.filter { it.size > 1 }.flatMap { same ->
            val parents = same.map { file -> file.path.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() } }
            same.zip(parents) { file, parent ->
                val others = parents.filter { it !== parent }
                val depth = (1..parent.size).firstOrNull { k -> others.none { it.takeLast(k) == parent.takeLast(k) } } ?: 1
                file.path to parent.takeLast(depth).joinToString("/")
            }
        }.toMap()

    /**
     * The top-level declaration named as the file without its extension, which the file's change rows leave out of their
     * names (R20). The summary's groups, such as Uncertain, wrap top-level rows without being declarations themselves.
     */
    private fun namedAsFile(fileName: String, items: List<OutlineItem>): Subject.Declaration? {
        val base = fileName.substringBeforeLast('.')
        return items.flatMap { if (it.kind in WRAPPERS) it.children else listOf(it) }
            .filter { it.kind == ItemKind.CHANGE }
            .mapNotNull { it.node?.subject as? Subject.Declaration }
            .firstOrNull { it.receiver == null && it.name == base }
    }

    /**
     * The row's short name (R20): each containing declaration and the row's own, by name without kind or parameters,
     * such as `SettingsState.treeSignature`, leaving out [dropped] when it contains the row, and `test ` at the start of a
     * declaration's name; a renamed row shows its old name, `total → sum`. A row that is not a declaration keeps its
     * outline title.
     */
    internal fun nameOf(item: OutlineItem, containers: List<OutlineItem>, dropped: Subject.Declaration? = null): String {
        val own = item.node?.let { declarationName(it, renamed = true) } ?: return item.title
        val shown = if (dropped != null && containers.firstOrNull()?.node?.subject == dropped) containers.drop(1) else containers
        return (shown.mapNotNull { it.node?.let { node -> declarationName(node, renamed = false) } } + own).joinToString(".")
    }

    private fun declarationName(node: ChangeNode, renamed: Boolean): String? {
        val subject = node.subject as? Subject.Declaration ?: return null
        val from = (node.renamedFrom as? Subject.Declaration)?.takeIf { renamed }
        return if (from != null) "${shortName(from)} → ${shortName(subject.copy(receiver = null))}" else shortName(subject)
    }

    private fun shortName(subject: Subject.Declaration): String = OutlineModel.name(subject.copy(name = subject.name.removePrefix(TEST_PREFIX)))
}
