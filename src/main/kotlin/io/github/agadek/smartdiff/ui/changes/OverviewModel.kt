package io.github.agadek.smartdiff.ui.changes

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.ui.CrossFileKind
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.MarkdownFiles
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
    DOCS("Docs and imports"),
}

/**
 * One change row of the overview: the change at [path] in the outline of the file at [file] in the set, whose path is
 * [filePath], named [name] (R20), with its outline [item], reviewed flag included.
 */
class OverviewRow(val file: Int, val filePath: String, val fileName: String, val name: String, val item: OutlineItem, val path: OutlinePath) {
    /** What the view draws and opens for this row, every label `appendItem` draws included, to tell whether a new build changed it (R7). */
    internal val key: String get() = (listOf(file, filePath, name, path, item.reviewed) + rowLabelTexts(item, quiet = false)).joinToString("\u0000")
}

/**
 * A file row of a group (R19): the file at [file] in the set, whose path is [path], by [name], with its [folder] when
 * another file of the group has the same name, its [counts] in that group, such as `2 changed · 1 added`, and its [rows].
 */
class OverviewFile(val file: Int, val path: String, val name: String, val folder: String?, val counts: String, val rows: List<OverviewRow>) {
    /** Whether every change of the file in the group is reviewed, so the file row is drawn reviewed (R6). */
    val reviewed: Boolean get() = rows.all { it.item.reviewed }

    internal val key: String get() = (listOf(file, path, name, folder, counts) + rows.map { it.key }).joinToString("\u0001")
}

/** A group with its file rows, and its count of changes and files, such as `12 in 5 files` (R2). */
class OverviewGroupRows(val group: OverviewGroup, val files: List<OverviewFile>) {
    val rows: List<OverviewRow> get() = files.flatMap { it.rows }

    val count: String get() {
        val n = files.sumOf { it.rows.size }
        return "$n in ${files.size} ${if (files.size == 1) "file" else "files"}"
    }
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

    /** The overview of [set], with each summarized file's rows marked reviewed against [marksOf] (R6). */
    fun build(set: ChangeSet, totals: ChangeSetTotals, marksOf: (ChangeSetFile) -> List<ReviewedMark>): Overview {
        val files = OverviewGroup.entries.associateWith { mutableListOf<OverviewFile>() }
        val notSummarized = mutableListOf<NotSummarizedFile>()
        var summarized = 0
        set.files.forEachIndexed { at, file ->
            val summary = file.summary
            when {
                file.pending -> notSummarized += NotSummarizedFile(at, file.path, file.name, COMPUTING)
                summary == null -> notSummarized += NotSummarizedFile(at, file.path, file.name, NO_SUMMARY)
                file.generated || summary.review == null -> notSummarized += NotSummarizedFile(at, file.path, file.name, summary.text)
                else -> {
                    summarized++
                    val items = ReviewProgress.of(summary.review, summary.items, marksOf(file)).items
                    val markdown = MarkdownFiles.isMarkdown(file.name)
                    val dropped = droppedContainer(file.name, items, markdown)
                    val rows = OverviewGroup.entries.associateWith { mutableListOf<Pair<OverviewRow, List<String>>>() }
                    walk(items, emptyList(), emptyList()) { item, path, containers ->
                        val labels = labelsOf(item) ?: return@walk
                        val group = if (markdown || isImports(item)) OverviewGroup.DOCS else groupOf(labels)
                        val row = OverviewRow(at, file.path, file.name, nameOf(item, containers, dropped), item, OutlinePath.of(path))
                        rows.getValue(group) += row to labels
                    }
                    for ((group, found) in rows) {
                        if (found.isEmpty()) continue
                        files.getValue(group) += OverviewFile(at, file.path, file.name, null, countsOf(found, markdown), found.map { it.first })
                    }
                }
            }
        }
        val groups = OverviewGroup.entries.mapNotNull { group ->
            files.getValue(group).takeIf { it.isNotEmpty() }?.let { OverviewGroupRows(group, withFolders(it)) }
        }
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

    private fun isImports(item: OutlineItem): Boolean = item.kind == ItemKind.FILE_REGION && item.title == OutlineModel.IMPORTS_TITLE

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
    private fun countsOf(rows: List<Pair<OverviewRow, List<String>>>, markdown: Boolean): String {
        val (imports, counted) = rows.partition { isImports(it.first.item) }
        val counts = counted.flatMap { it.second }.groupingBy { it }.eachCount()
            .map { (label, n) -> SummaryOrder.countText(n, label) }
        val parts = if (counts.isEmpty()) emptyList() else TreeSummaryText.parts(counts.joinToString(SEPARATOR), fold = false, sections = markdown).map { it.text }
        return (parts + listOfNotNull(IMPORTS.takeIf { imports.isNotEmpty() })).joinToString(SEPARATOR)
    }

    /** [files] with the folder of each whose name another file of the group has, from where their folders part (R19). */
    private fun withFolders(files: List<OverviewFile>): List<OverviewFile> {
        val folders = files.groupBy { it.name }.values.filter { it.size > 1 }.flatMap { same ->
            val parents = same.map { it.path.substringBeforeLast('/', "").split('/') }
            val shared = parents.first().indices.takeWhile { i -> parents.all { it.getOrNull(i) == parents.first()[i] } }.size
            same.zip(parents) { file, parent -> file.path to parent.drop(shared).joinToString("/").ifEmpty { parent.joinToString("/") } }
        }.toMap()
        if (folders.isEmpty()) return files
        return files.map { file -> folders[file.path]?.let { OverviewFile(file.file, file.path, file.name, it, file.counts, file.rows) } ?: file }
    }

    /**
     * The top-level declaration the file's change rows leave out of their names (R20): the one named as the file without
     * its extension, or in a Markdown file its only top-level heading, as far as the file's summary shows its top level.
     */
    private fun droppedContainer(fileName: String, items: List<OutlineItem>, markdown: Boolean): Subject.Declaration? {
        val top = items.filter { it.kind == ItemKind.CHANGE }.mapNotNull { it.node?.subject as? Subject.Declaration }
        if (markdown) return top.singleOrNull()
        val base = fileName.substringBeforeLast('.')
        return top.firstOrNull { it.receiver == null && it.name == base }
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
        return if (from != null) "${shortName(from)} → ${subject.name.removePrefix(TEST_PREFIX)}" else shortName(subject)
    }

    private fun shortName(subject: Subject.Declaration): String =
        (subject.receiver?.let { "$it." } ?: "") + subject.name.removePrefix(TEST_PREFIX)

    private const val SEPARATOR = " · "
}
