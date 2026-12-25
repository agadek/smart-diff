package io.github.agadek.smartdiff.ui.merge

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.merge.JoinedResult
import io.github.agadek.smartdiff.merge.MergeGroup
import io.github.agadek.smartdiff.merge.MergeNode
import io.github.agadek.smartdiff.merge.MergeSide
import io.github.agadek.smartdiff.ui.ChangeType
import io.github.agadek.smartdiff.ui.ItemKind
import io.github.agadek.smartdiff.ui.Tag
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel

/** How the merge outline lists its rows (merge outline spec 02 R1-R3). */
enum class MergeOutlineLayout {
    GROUPED_BY_SIDE,
    CONTAINER_TREE,
}

/** One side's labels on a merge row. [tags] drive colors and filtering; [value] is the text after the side name. */
data class MergeSideLabel(
    val name: String,
    val value: String,
    val tags: List<Tag>,
    val fullTitle: String,
)

/** A row's conflict mark in the merge window (merge/07-conflict-marks R1, R13, R14). */
data class ConflictMark(val resolved: Boolean, val text: String) {
    companion object {
        val UNRESOLVED = ConflictMark(resolved = false, text = "conflict")
    }
}

/** One row of the merge outline. Ranges are on the base, the left pane and the right pane. */
data class MergeOutlineItem(
    val kind: Kind,
    val title: String,
    val group: MergeGroup? = null,
    val left: MergeSideLabel? = null,
    val right: MergeSideLabel? = null,
    val note: String? = null,
    val baseRange: TextRange? = null,
    val leftRange: TextRange? = null,
    val rightRange: TextRange? = null,
    val children: List<MergeOutlineItem> = emptyList(),
    val tooltip: String? = null,
    /** The row's conflict mark; null when it holds no conflict or conflicts cannot be read. */
    val conflict: ConflictMark? = null,
    /** Whether the row draws each side's name before its labels; false where the group heading names the sides (merge/08 R12, R14). */
    val sideNames: Boolean = true,
    /** Whether a row without side names draws both sides' places, `left | right` (merge/08 R12, R13). */
    val twoSided: Boolean = false,
) {
    enum class Kind { CHANGE, FILE_REGION, GROUP, CANDIDATE }

    val isGroup: Boolean get() = kind == Kind.GROUP

    /** The row text, also used as the accessible name together with the full side titles. */
    val label: String
        get() {
            val labels = buildList {
                conflict?.let { add(it.text) }
                left?.let { add("${it.name}: ${it.value}") }
                right?.let { add("${it.name}: ${it.value}") }
                note?.let(::add)
            }
            return if (labels.isEmpty()) title else "$title  ${labels.joinToString("  ")}"
        }

    /** The full side titles, which the side-name tooltip and accessibility use (spec 02 R11). */
    val accessibleName: String
        get() = tooltip?.let { "$label ($it)" } ?: label

    /** The row's tooltip: the side titles, or for a row without side names each side's full title and labels (merge/08 R15). */
    val rowTooltip: String?
        get() {
            if (sideNames || isGroup) return tooltip
            val sides = listOfNotNull(left, right).map { "${it.fullTitle}: ${it.value}" }
            return sides.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: tooltip
        }

    override fun toString(): String = accessibleName
}

/** The rows and summary line of one joined merge. */
data class MergeOutlineResult(
    val summary: String,
    val items: List<MergeOutlineItem>,
    val hiddenCount: Int = 0,
    /** The two results read the base differently; [items] holds each side's own list instead of joined rows. */
    val baseMismatch: Boolean = false,
    /** The base ranges of the declarations the rows frame, for the merge window's result-pane markers. */
    val baseRanges: List<TextRange> = emptyList(),
    /** Rows that hold a conflict that is not resolved, which the summary line counts first (merge/07-conflict-marks R7). */
    val unresolvedConflicts: Int = 0,
    /** Whether the summary line starts with a conflict count, for the panel's colour. */
    val countsConflicts: Boolean = false,
)

/**
 * Builds the merge outline from a [JoinedResult] (merge outline spec 02, three-sided diff spec 03). It only knows the
 * engine API and the join model, so the grouped and container layouts are both testable without an IDE.
 */
object MergeOutlineModel {

    fun build(
        joined: JoinedResult,
        baseText: CharSequence,
        leftText: CharSequence,
        rightText: CharSequence,
        leftName: MergeSideName,
        rightName: MergeSideName,
        layout: MergeOutlineLayout,
        hidden: Set<ChangeType> = emptySet(),
        hideBothSides: Boolean = false,
        /** The merge window's conflicts; null when they cannot be read (merge window spec R14, merge/07 R19). */
        conflicts: List<MergeConflict>? = null,
    ): MergeOutlineResult {
        if (joined.baseMismatch) return mismatch(joined, baseText, leftText, rightText, leftName, rightName, hidden)

        val rows = mutableListOf<MergeNode>()
        collect(joined.nodes, rows)
        joined.fileRegion?.let(rows::add)
        val ctx = Context(
            joined, leftName, rightName, hidden, hideBothSides, layout,
            conflicts?.map { it.baseRange },
            marks(conflicts, joined, leftName, rightName),
        )
        val hiddenCount = rows.count { it.group != MergeGroup.UNCHANGED && ctx.isHidden(it) }
        val items = when (layout) {
            MergeOutlineLayout.GROUPED_BY_SIDE -> grouped(rows, ctx)
            MergeOutlineLayout.CONTAINER_TREE -> container(ctx)
        }
        // Ranges are independent of the filter and layout: hidden and candidate rows need markers too.
        val baseRanges = (rows.mapNotNull(::baseRange) + candidateBaseRanges(joined.nodes)).distinct()
        val marked = rows.filter { it in ctx.marks }
        val unresolved = marked.count { !ctx.marks.getValue(it).resolved }
        return MergeOutlineResult(
            summary(rows, ctx, hiddenCount, marked.size, unresolved),
            items,
            hiddenCount,
            baseRanges = baseRanges,
            unresolvedConflicts = unresolved,
            countsConflicts = marked.isNotEmpty(),
        )
    }

    /** What every row of one build shares. [marks] is keyed by node identity, since equal nodes can repeat. */
    private class Context(
        val joined: JoinedResult,
        val leftName: MergeSideName,
        val rightName: MergeSideName,
        val hidden: Set<ChangeType>,
        val hideBothSides: Boolean,
        val layout: MergeOutlineLayout,
        val conflictRanges: List<TextRange>?,
        val marks: Map<MergeNode, ConflictMark>,
    ) {
        /** A row is hidden when every side label is hidden, or, in the container tree, by the changed-on-both-sides filter. */
        fun isHidden(node: MergeNode): Boolean {
            if (node.group == MergeGroup.UNCHANGED) return false
            // A conflict is never hidden by a filter (merge/07-conflict-marks R17).
            if (node in marks) return false
            if (layout == MergeOutlineLayout.CONTAINER_TREE && hideBothSides && node.group == MergeGroup.CHANGED_ON_BOTH_SIDES) return true
            val sides = listOfNotNull(node.left, node.right).filter { it.isChangedItself }
            return sides.isNotEmpty() && sides.all { OutlineModel.isHidden(it, hidden) }
        }

        /** Candidates of an uncertain declaration, on the side where they live and with that side named. */
        fun candidates(node: MergeNode): List<MergeOutlineItem> =
            candidates(node.left, MergeSide.LEFT, leftName) + candidates(node.right, MergeSide.RIGHT, rightName)
    }

    /**
     * The conflict mark of each innermost row a conflict touches (merge/07-conflict-marks R2, R12-R14). A row is resolved
     * when all its conflicts are; its label names the side they took when they agree.
     */
    private fun marks(
        conflicts: List<MergeConflict>?,
        joined: JoinedResult,
        leftName: MergeSideName,
        rightName: MergeSideName,
    ): Map<MergeNode, ConflictMark> {
        if (conflicts.isNullOrEmpty()) return emptyMap()
        val byNode = java.util.IdentityHashMap<MergeNode, MutableList<MergeConflict>>()
        val roots = joined.nodes + listOfNotNull(joined.fileRegion)
        for (conflict in conflicts) {
            innermost(roots, conflict).forEach { byNode.getOrPut(it) { mutableListOf() } += conflict }
        }
        val marks = java.util.IdentityHashMap<MergeNode, ConflictMark>()
        byNode.forEach { (node, held) ->
            val resolutions = held.map { it.resolution }
            marks[node] = if (resolutions.any { it == null }) {
                ConflictMark.UNRESOLVED
            } else {
                when (resolutions.distinct().singleOrNull()) {
                    ConflictResolution.LEFT -> ConflictMark(true, "resolved, took ${leftName.display}")
                    ConflictResolution.RIGHT -> ConflictMark(true, "resolved, took ${rightName.display}")
                    ConflictResolution.BOTH -> ConflictMark(true, "resolved, took both")
                    null -> ConflictMark(true, "resolved")
                }
            }
        }
        return marks
    }

    /**
     * How many of [conflicts] touch no declaration row (merge/10-conflicts-dialog-summaries R4). The file region's row
     * spans the whole file, so a conflict in the imports or between declarations marks only that row, and counts here.
     */
    fun conflictsOutsideRows(joined: JoinedResult, conflicts: List<MergeConflict>): Int =
        conflicts.count { innermost(joined.nodes, it).isEmpty() }

    /** The innermost rows [conflict] touches. */
    private fun innermost(nodes: List<MergeNode>, conflict: MergeConflict): List<MergeNode> = nodes.flatMap { node ->
        val inner = innermost(node.children, conflict)
        when {
            inner.isNotEmpty() -> inner
            baseRange(node)?.intersects(conflict.baseRange) == true -> listOf(node)
            else -> emptyList()
        }
    }

    /** Every row, including containers whose own group is unchanged. */
    private fun collect(nodes: List<MergeNode>, out: MutableList<MergeNode>) {
        for (node in nodes) {
            out += node
            collect(node.children, out)
        }
    }

    private fun grouped(rows: List<MergeNode>, ctx: Context): List<MergeOutlineItem> {
        val shown = rows.filter { it.group != MergeGroup.UNCHANGED && !ctx.isHidden(it) }
        // Rows that hold a conflict come first in their own group, unresolved before resolved (merge/07 R3, R4).
        val conflicting = rows.filter { it in ctx.marks }
            .sortedBy { ctx.marks.getValue(it).resolved }
            .map { row(it, ctx.candidates(it), ctx, hidden = false).copy(sideNames = false, twoSided = true) }
        val byGroup = shown.filter { it !in ctx.marks }.groupBy { it.group }
        val groups = listOf(MergeGroup.CHANGED_ON_BOTH_SIDES, MergeGroup.LEFT_ONLY, MergeGroup.RIGHT_ONLY, MergeGroup.UNCERTAIN)
        val sideGroups = groups.mapNotNull { group ->
            val children = byGroup[group].orEmpty()
                // Merged-without-conflict rows come after rows with conflicts (merge window spec R13).
                // The sort is stable, so rows of the same rank keep their order.
                .sortedWith(compareBy<MergeNode> { mergedWithoutConflict(it, ctx.conflictRanges) }.thenBy { it.sameChange })
                .map {
                    row(it, ctx.candidates(it), ctx, hidden = false)
                        .copy(sideNames = false, twoSided = group == MergeGroup.CHANGED_ON_BOTH_SIDES)
                }
            if (children.isEmpty()) null else MergeOutlineItem(
                MergeOutlineItem.Kind.GROUP,
                groupTitle(group, ctx.leftName, ctx.rightName, ctx.joined.isAnalyzed(MergeSide.LEFT), ctx.joined.isAnalyzed(MergeSide.RIGHT)),
                group = group,
                children = children,
            )
        }
        val conflictGroup = conflicting.takeIf { it.isNotEmpty() }?.let {
            MergeOutlineItem(MergeOutlineItem.Kind.GROUP, "$CONFLICTS_GROUP${sidesHeading(ctx.leftName, ctx.rightName)}", children = it)
        }
        return listOfNotNull(conflictGroup) + sideGroups
    }

    private fun container(ctx: Context): List<MergeOutlineItem> {
        val joined = ctx.joined
        val rows = mutableListOf<MergeOutlineItem>()
        joined.fileRegion?.let { row ->
            if (!ctx.isHidden(row)) {
                rows += row(row, ctx.candidates(row), ctx, hidden = false)
            }
        }
        fun visit(nodes: List<MergeNode>): List<MergeOutlineItem> = nodes.mapNotNull { node ->
            val children = visit(node.children)
            val candidates = ctx.candidates(node)
            val hiddenNode = ctx.isHidden(node)
            if (node.group == MergeGroup.UNCHANGED && children.isEmpty() && node !in ctx.marks) return@mapNotNull null
            if (hiddenNode && candidates.isEmpty() && children.isEmpty()) return@mapNotNull null
            row(node, emptyList(), ctx, hiddenNode).copy(children = candidates + children)
        }
        rows += visit(joined.nodes)
        return rows
    }

    private fun row(
        node: MergeNode,
        candidates: List<MergeOutlineItem>,
        ctx: Context,
        hidden: Boolean,
    ): MergeOutlineItem {
        val changed = node.group != MergeGroup.UNCHANGED
        val left = node.left?.takeIf { changed && !hidden }?.let { sideLabel(it, ctx.leftName, ctx.joined.left, ctx.hidden) }
        val right = node.right?.takeIf { changed && !hidden }?.let { sideLabel(it, ctx.rightName, ctx.joined.right, ctx.hidden) }
        val baseRange = baseRange(node)
        val notes = buildList {
            if (!hidden && node.sameChange && changed) add("same change on both sides")
            if (!hidden && mergedWithoutConflict(node, ctx.conflictRanges)) add("merged without conflict")
        }
        return MergeOutlineItem(
            kind = if (node.subject is Subject.Region) {
                MergeOutlineItem.Kind.FILE_REGION
            } else {
                MergeOutlineItem.Kind.CHANGE
            },
            title = OutlineModel.title(node.subject),
            group = node.group,
            left = left,
            right = right,
            note = notes.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            baseRange = baseRange,
            leftRange = node.left?.newRange,
            rightRange = node.right?.newRange,
            children = candidates,
            tooltip = "${ctx.leftName.fullTitle} | ${ctx.rightName.fullTitle}",
            conflict = ctx.marks[node],
        )
    }

    /** Candidate ranges on the base, even when the change-type filter hides the uncertain row. */
    private fun candidateBaseRanges(nodes: List<MergeNode>): List<TextRange> = nodes.flatMap { node ->
        val here = listOfNotNull(node.left, node.right).flatMap { side ->
            if (side.presence == Presence.UNCERTAIN && side.oldRange == null) side.candidates.map { it.range } else emptyList()
        }
        here + candidateBaseRanges(node.children)
    }

    /** Where the row's declaration is in the base, from the node or an extraction source. */
    private fun baseRange(node: MergeNode): TextRange? =
        node.baseRange ?: node.left?.extractedFrom?.firstOrNull()?.declarationRange
            ?: node.right?.extractedFrom?.firstOrNull()?.declarationRange
            ?: node.left?.oldRange ?: node.right?.oldRange

    /**
     * Whether a changed-on-both-sides row has no merge conflict inside it (merge window spec R12). When the conflicts
     * cannot be read, or a row has no base declaration to check, the note is left out (R14).
     */
    private fun mergedWithoutConflict(node: MergeNode, conflictRanges: List<TextRange>?): Boolean {
        if (conflictRanges == null || node.group != MergeGroup.CHANGED_ON_BOTH_SIDES) return false
        val range = baseRange(node) ?: return false
        return conflictRanges.none { it.intersects(range) }
    }

    private fun TextRange.intersects(other: TextRange): Boolean = when {
        start == end -> start >= other.start && start <= other.end
        other.start == other.end -> other.start >= start && other.start <= end
        else -> start < other.end && end > other.start
    }

    /** A side's labels; a rename candidate shows its new name after the label, as the merge plan's example does. */
    private fun sideLabel(
        node: ChangeNode,
        name: MergeSideName,
        result: ComparisonResult,
        hidden: Set<ChangeType>,
    ): MergeSideLabel? {
        val hiddenTags = hidden.flatMapTo(HashSet()) { it.tags }
        val tags = OutlineModel.tags(node).filter { it !in hiddenTags }
        val note = OutlineModel.note(result, node)
        val value = when {
            node.renamedFrom != null -> "rename candidate → ${OutlineModel.title(node.subject)}"
            tags.isEmpty() && note == null -> return null
            else -> (tags.map { it.text } + listOfNotNull(note)).joinToString(", ")
        }
        return MergeSideLabel(name.display, value, tags, name.fullTitle)
    }

    private fun candidates(node: ChangeNode?, side: MergeSide, name: MergeSideName): List<MergeOutlineItem> {
        if (node?.presence != Presence.UNCERTAIN) return emptyList()
        val onBase = node.oldRange == null
        return node.candidates.map { candidate ->
            MergeOutlineItem(
                MergeOutlineItem.Kind.CANDIDATE,
                "candidate: ${OutlineModel.title(candidate.subject)}",
                baseRange = candidate.range.takeIf { onBase },
                leftRange = candidate.range.takeIf { !onBase && side == MergeSide.LEFT },
                rightRange = candidate.range.takeIf { !onBase && side == MergeSide.RIGHT },
                note = "from ${name.display}",
            )
        }
    }

    private fun groupTitle(
        group: MergeGroup,
        leftName: MergeSideName,
        rightName: MergeSideName,
        leftAnalyzed: Boolean,
        rightAnalyzed: Boolean,
    ): String = when (group) {
        MergeGroup.CHANGED_ON_BOTH_SIDES -> "Changed on both sides${sidesHeading(leftName, rightName)}"
        MergeGroup.LEFT_ONLY -> "Changed in ${leftName.display}" + if (rightAnalyzed) " only" else ""
        MergeGroup.RIGHT_ONLY -> "Changed in ${rightName.display}" + if (leftAnalyzed) " only" else ""
        MergeGroup.UNCERTAIN -> "Uncertain"
        MergeGroup.UNCHANGED -> "Unchanged"
    }

    private fun summary(rows: List<MergeNode>, ctx: Context, hiddenCount: Int, marked: Int, unresolved: Int): String {
        val leftAnalyzed = ctx.joined.isAnalyzed(MergeSide.LEFT)
        val rightAnalyzed = ctx.joined.isAnalyzed(MergeSide.RIGHT)
        val resolved = marked - unresolved
        // The other counts leave out rows that hold a conflict (merge/07-conflict-marks R9).
        val counts = rows.filter { it.group != MergeGroup.UNCHANGED && it !in ctx.marks }.groupingBy { it.group }.eachCount()
        val parts = listOfNotNull(
            conflictCount(unresolved).takeIf { marked > 0 },
            resolved.takeIf { it > 0 }?.let { "$it resolved" },
            counts[MergeGroup.CHANGED_ON_BOTH_SIDES]?.let { "$it changed on both sides" },
            counts[MergeGroup.LEFT_ONLY]?.let { "$it in ${ctx.leftName.display}" + if (rightAnalyzed) " only" else "" },
            counts[MergeGroup.RIGHT_ONLY]?.let { "$it in ${ctx.rightName.display}" + if (leftAnalyzed) " only" else "" },
            counts[MergeGroup.UNCERTAIN]?.let { "$it uncertain" },
            hiddenCount.takeIf { it > 0 }?.let { "$it hidden" },
        )
        return if (parts.isEmpty()) "No structural changes" else parts.joinToString(" · ")
    }

    /** What a heading of a group with both sides' labels adds: ` · main | feature/tax` (merge/08 R11). */
    fun sidesHeading(leftName: MergeSideName, rightName: MergeSideName): String = " · ${leftName.display} | ${rightName.display}"

    /** The summary line's first part when any row holds a conflict (merge/07-conflict-marks R7). */
    fun conflictCount(unresolved: Int): String = if (unresolved == 1) "1 conflict" else "$unresolved conflicts"

    /** The title of the grouped layout's first group (merge/07-conflict-marks R3). */
    const val CONFLICTS_GROUP = "Conflicts"

    /** When the two results read the base differently, show each side's two-sided rows under its own heading. */
    private fun mismatch(
        joined: JoinedResult,
        baseText: CharSequence,
        leftText: CharSequence,
        rightText: CharSequence,
        leftName: MergeSideName,
        rightName: MergeSideName,
        hidden: Set<ChangeType>,
    ): MergeOutlineResult {
        val left = OutlineModel.build(joined.left, baseText, leftText, formattingInline = false, hidden = hidden)
            .map { sideItem(it, leftName, MergeSide.LEFT) }
        val right = OutlineModel.build(joined.right, baseText, rightText, formattingInline = false, hidden = hidden)
            .map { sideItem(it, rightName, MergeSide.RIGHT) }
        val hiddenCount = OutlineModel.hiddenCount(joined.left, hidden) + OutlineModel.hiddenCount(joined.right, hidden)
        val groups = listOfNotNull(
            left.takeIf { it.isNotEmpty() }?.let {
                MergeOutlineItem(MergeOutlineItem.Kind.GROUP, "Left: ${leftName.display}", children = it)
            },
            right.takeIf { it.isNotEmpty() }?.let {
                MergeOutlineItem(MergeOutlineItem.Kind.GROUP, "Right: ${rightName.display}", children = it)
            },
        )
        // The banner says that the base was read differently (spec 02 R31); the summary line only counts.
        val summary = listOfNotNull(
            changedCount(joined.left).takeIf { it > 0 }?.let { "$it in ${leftName.display}" },
            changedCount(joined.right).takeIf { it > 0 }?.let { "$it in ${rightName.display}" },
            hiddenCount.takeIf { it > 0 }?.let { "$it hidden" },
        ).joinToString(" · ").ifEmpty { "No structural changes" }
        return MergeOutlineResult(
            summary,
            groups,
            hiddenCount,
            baseMismatch = true,
            baseRanges = (resultBaseRanges(joined.left) + resultBaseRanges(joined.right)).distinct(),
        )
    }

    /** Every declaration's base range in one result, independent of the outline filter. */
    private fun resultBaseRanges(result: ComparisonResult): List<TextRange> {
        val ranges = mutableListOf<TextRange>()
        fun visit(node: ChangeNode) {
            node.oldRange?.let(ranges::add)
            node.children.forEach(::visit)
        }
        result.fileRegion?.let(::visit)
        result.changes.forEach(::visit)
        return ranges
    }

    /** The declarations a side changed itself, including those inside changed containers. */
    private fun changedCount(result: ComparisonResult): Int {
        fun count(node: ChangeNode): Int = (if (node.isChangedItself) 1 else 0) + node.children.sumOf(::count)
        return (result.fileRegion?.let(::count) ?: 0) + result.changes.sumOf(::count)
    }

    private fun sideItem(item: OutlineItem, name: MergeSideName, side: MergeSide): MergeOutlineItem {
        val label = item.tags.takeIf { it.isNotEmpty() }?.let { tags ->
            MergeSideLabel(name.display, tags.joinToString(", ") { it.text }, tags, name.fullTitle)
        }
        return MergeOutlineItem(
            kind = when {
                item.kind == ItemKind.FILE_REGION -> MergeOutlineItem.Kind.FILE_REGION
                item.isGroup -> MergeOutlineItem.Kind.GROUP
                else -> MergeOutlineItem.Kind.CHANGE
            },
            title = item.title,
            left = label.takeIf { side == MergeSide.LEFT },
            right = label.takeIf { side == MergeSide.RIGHT },
            baseRange = item.oldRange,
            leftRange = item.newRange.takeIf { side == MergeSide.LEFT },
            rightRange = item.newRange.takeIf { side == MergeSide.RIGHT },
            note = item.note,
            children = item.children.map { sideItem(it, name, side) },
            tooltip = name.fullTitle,
            // The list's heading names the side (merge/08 R14).
            sideNames = false,
        )
    }
}
