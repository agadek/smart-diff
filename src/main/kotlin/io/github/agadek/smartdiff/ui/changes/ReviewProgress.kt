package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.project.Project
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.ui.MarkContext
import io.github.agadek.smartdiff.ui.OutlineItem
import io.github.agadek.smartdiff.ui.OutlineModel
import io.github.agadek.smartdiff.ui.ReviewedMark
import io.github.agadek.smartdiff.ui.ReviewedMarks
import io.github.agadek.smartdiff.ui.identitySetOf
import io.github.agadek.smartdiff.ui.nodesOf
import java.util.IdentityHashMap

/**
 * What a tree summary keeps to match reviewed marks after the file texts are let go (changes-tree/09 details, "What a
 * summary keeps"): the markable nodes of the compared result, with each one's declaration path and fingerprint.
 * [fileKey] is the file's key in the project, or null for a file outside it, whose marks live in the tree's scope under
 * [localKey] (R19). [context] is the review the tree's comparison belongs to; null treats every mark as its own
 * (outline/12 R18).
 */
class ReviewIndex internal constructor(
    val fileKey: String?,
    val localKey: String,
    val markable: Set<ChangeNode>,
    val paths: Map<ChangeNode, String>,
    val fingerprints: Map<ChangeNode, String>,
    val context: MarkContext? = null,
) {
    /** The nodes of [marks] that match a markable node by path and fingerprint (R13); review-later flags are not reviewed (outline/26 R17). */
    fun reviewed(marks: List<ReviewedMark>): Set<ChangeNode> {
        if (marks.isEmpty()) return emptySet()
        val keys = marks.filter { it.isReviewed }.mapTo(HashSet()) { it.path to it.fingerprint }
        return markable.filterTo(identitySetOf()) { node -> paths[node] to fingerprints[node] in keys }
    }

    /** The nodes of [marks] flagged for later that match a markable node by path and fingerprint (outline/26 R31). */
    fun later(marks: List<ReviewedMark>): Set<ChangeNode> {
        if (marks.none { it.isLater }) return emptySet()
        val keys = marks.filter { it.isLater }.mapTo(HashSet()) { it.path to it.fingerprint }
        return markable.filterTo(identitySetOf()) { node -> paths[node] to fingerprints[node] in keys }
    }

    /**
     * The nodes reviewed before their text changed: those with a changed-since-review mark, and the unmarked nodes of a
     * path whose reviewed mark has other text, as the outline finds them (outline/39 R1, R6).
     */
    fun changed(marks: List<ReviewedMark>): Set<ChangeNode> {
        if (marks.none { !it.isLater }) return emptySet()
        val keys = marks.mapTo(HashSet()) { it.path to it.fingerprint }
        val changedKeys = marks.filter { it.isChanged }.mapTo(HashSet()) { it.path to it.fingerprint }
        val shown = markable.mapTo(HashSet()) { paths[it] to fingerprints[it] }
        // A reviewed or changed-since-review mark is stale when no node of its path has its text (outline/12 R8), and only
        // in a comparison of the review it was made in (outline/12 R18).
        val stalePaths = marks.filter { mark ->
            !mark.isLater && mark.path to mark.fingerprint !in shown && (context == null || context.owns(mark))
        }.mapTo(HashSet()) { it.path }
        return markable.filterTo(identitySetOf()) { node ->
            val key = paths[node] to fingerprints[node]
            key in changedKeys || (key !in keys && paths[node] in stalePaths)
        }
    }

    /** A mark for each of [nodes] in [state], as the outline makes them. */
    fun marksOf(nodes: Collection<ChangeNode>, state: String = ReviewedMark.REVIEWED): List<ReviewedMark> = nodes.mapNotNull { node ->
        val path = paths[node] ?: return@mapNotNull null
        val fingerprint = fingerprints[node] ?: return@mapNotNull null
        ReviewedMark(fileKey ?: localKey, path, fingerprint, state = state, context = context?.key.orEmpty())
    }

    companion object {
        /** The index of one compared file; [path] is the path the tree shows it under. */
        fun of(
            project: Project,
            path: String,
            result: ComparisonResult,
            request: ComparisonRequest,
            whitespacePolicy: WhitespacePolicy,
            context: MarkContext? = null,
        ): ReviewIndex {
            val markable = ReviewedMarks.markable(result, request.oldText, request.newText, whitespacePolicy)
            val allPaths = ReviewedMarks.paths(result)
            val paths = IdentityHashMap<ChangeNode, String>()
            val fingerprints = IdentityHashMap<ChangeNode, String>()
            for (node in markable) {
                paths[node] = allPaths[node] ?: continue
                fingerprints[node] = ReviewedMarks.fingerprint(node, request)
            }
            return ReviewIndex(ReviewedMarks.keyOf(path, project.basePath), "local:$path", identitySetOf(markable), paths, fingerprints, context)
        }
    }
}

/**
 * A file's review progress in a tree: its reviewed nodes, its nodes flagged for later (outline/26 R31), its rows with the
 * reviewed and review-later labels, and the summary's ending.
 */
class ReviewProgress(
    val reviewed: Set<ChangeNode>,
    val items: List<OutlineItem>,
    val suffix: String,
    val later: Set<ChangeNode> = emptySet(),
    /** The nodes reviewed before their text changed (outline/39 R6). */
    val changed: Set<ChangeNode> = emptySet(),
    /** How many changes of the file can be marked, the M of `N/M reviewed` (changes-tree/09 R1). */
    val total: Int = 0,
) {
    companion object {
        /**
         * The progress of a summary with [index] against [marks]. With no reviewed node the rows are [items] themselves
         * and the suffix is empty, so the tree is as without this feature (R3).
         */
        fun of(index: ReviewIndex?, items: List<OutlineItem>, marks: List<ReviewedMark>): ReviewProgress {
            if (index == null) return ReviewProgress(emptySet(), items, "")
            val reviewed = index.reviewed(marks)
            val later = index.later(marks)
            val changed = index.changed(marks)
            // outline/26 R29: with nothing flagged, the tree is as without the flag.
            if (reviewed.isEmpty() && later.isEmpty() && changed.isEmpty()) return ReviewProgress(reviewed, items, "")
            val total = index.markable.size
            // R1, R2: `all reviewed` replaces the counts once every markable change is reviewed. outline/26 R31:
            // `K to review later` follows the reviewed part, or takes its place.
            // outline/39 R6: `C changed since review` follows them.
            val parts = if (reviewed.size == total) listOf("all reviewed") else OutlineModel.reviewParts(reviewed.size, total, later.size, changed.size)
            val suffix = parts.joinToString("") { " · $it" }
            return ReviewProgress(reviewed, items.map { copy(it, index.markable, reviewed, later, changed) }, suffix, later, changed, total)
        }

        /**
         * A copy of [item] and its rows, each reviewed when its markable nodes are all reviewed (R4, R5) and flagged for
         * later when they are all flagged (outline/26 R31).
         */
        private fun copy(
            item: OutlineItem,
            markable: Set<ChangeNode>,
            reviewed: Set<ChangeNode>,
            later: Set<ChangeNode>,
            changed: Set<ChangeNode>,
        ): OutlineItem {
            val children = item.children.map { copy(it, markable, reviewed, later, changed) }
            val nodes = nodesOf(item, markable)
            return item.withChildren(children).also {
                it.reviewed = nodes.isNotEmpty() && nodes.all { node -> node in reviewed }
                it.later = nodes.isNotEmpty() && nodes.all { node -> node in later }
                it.changedSinceReview = item.node?.let { node -> node in changed } == true || item.endpoints.any { node -> node in changed }
            }
        }
    }
}

/** One file's review state in one tree: its index, the scope that keeps local marks, and its progress (changes-tree/09). */
class FileReview(val index: ReviewIndex?, val scope: ChangesSummaryService.SummaryScope, val progress: ReviewProgress)

/** A file row that carries review progress, in the Changes tree or a review tree (changes-tree/09 R18). */
interface ReviewFileNode {
    val review: FileReview?
}
