package io.github.agadek.smartdiff.ui

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.messages.Topic
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import java.security.MessageDigest
import java.util.Collections
import java.util.IdentityHashMap

/**
 * One stored mark: the file, the declaration path, the text it was marked on, when, and whether it is a reviewed mark or
 * a review-later flag (outline/12, outline/26 R16, R17), or a note that a reviewed change has changed since (outline/39).
 * A mark stored before the flag existed has no state and loads as reviewed. [context] is the [MarkContext.key] of the
 * review the mark was made in (outline/12 R18); a mark stored before it existed has none and belongs to Local Changes
 * (R19).
 */
class ReviewedMark(
    var fileKey: String = "",
    var path: String = "",
    var fingerprint: String = "",
    var markedAt: Long = 0,
    var state: String = REVIEWED,
    var context: String = "",
) {
    val isLater: Boolean get() = state == LATER
    val isReviewed: Boolean get() = state == REVIEWED
    val isChanged: Boolean get() = state == CHANGED

    companion object {
        const val REVIEWED = "REVIEWED"
        const val LATER = "LATER"

        /** A change that was reviewed and whose text has changed since; it is not reviewed (outline/39 R1, R2). */
        const val CHANGED = "CHANGED"
    }
}

/**
 * The review a diff belongs to (outline/12 R18). [LOCAL], the file's change in Local Changes, is one review whatever
 * commit it is based on, so a commit or a pull keeps it. [PULL_REQUEST] is the review of every pull and merge request,
 * whose earlier side moves when the request is rebased and whose number no public API gives. Any other diff is identified
 * by the revision of its earlier side and whether its later side is the working copy. Only a diff of the review a mark was made in may drop the mark or make
 * it changed since review; any other diff only reads it. [key] is stored in [ReviewedMark.context].
 */
data class MarkContext(val key: String) {

    constructor(base: String, working: Boolean) : this(base + if (working) "|working" else "|revision")

    /**
     * Whether a newly compared result of this review may drop [mark] or make it changed since review: the mark was made
     * in this review, or it has no review and this is Local Changes (outline/12 R18, R19).
     */
    fun owns(mark: ReviewedMark): Boolean = mark.context == key || (this == LOCAL && isLocal(mark))

    companion object {
        /** The review of Local Changes. */
        val LOCAL = MarkContext("local")

        /** The review of the file in pull and merge requests. */
        val PULL_REQUEST = MarkContext("pull request")

        /** The base of a diff whose earlier side has no known revision, such as two files compared. */
        const val UNKNOWN_BASE = "?"

        /** The base of a diff with no earlier side, such as an added file. */
        const val NO_BASE = "-"

        /** Whether [mark] belongs to Local Changes, as one stored without a review does (outline/12 R19). */
        fun isLocal(mark: ReviewedMark): Boolean = mark.context.isEmpty() || mark.context == LOCAL.key
    }
}

/** The workspace-file state of [ReviewedMarks]. */
class ReviewedMarksState {
    var marks: MutableList<ReviewedMark> = ArrayList()
}

/**
 * A set that compares change nodes by identity, not by their data-class equality: two distinct nodes can have the same
 * subject, text and ranges, but a mark is on one shown node.
 */
internal fun <T : Any> identitySetOf(elements: Iterable<T>): MutableSet<T> =
    Collections.newSetFromMap(IdentityHashMap<T, Boolean>()).apply { addAll(elements) }

internal fun <T : Any> identitySetOf(vararg elements: T): MutableSet<T> = identitySetOf(elements.asIterable())

/** Every markable node named by [item] and the rows under it (outline/12 details, "A row's nodes"). */
internal fun nodesOf(item: OutlineItem, markable: Set<ChangeNode>): Set<ChangeNode> {
    val nodes = identitySetOf<ChangeNode>()
    fun visit(row: OutlineItem) {
        row.node?.takeIf { it in markable }?.let(nodes::add)
        row.endpoints.forEach { if (it in markable) nodes += it }
        row.children.forEach(::visit)
    }
    visit(item)
    return nodes
}

/**
 * The marks that apply to one shown result, and the identity of every node a mark can be put on. [stale] holds marks
 * whose path matches a shown node with different text; they are removed before the result is shown (outline/12 R8), and
 * [changedMarks] take the place of the reviewed ones among them (outline/39 R1).
 */
class Reviewed(
    val reviewed: Set<ChangeNode>,
    val markable: Set<ChangeNode>,
    val paths: Map<ChangeNode, String>,
    val fingerprints: Map<ChangeNode, String>,
    val stale: List<ReviewedMark> = emptyList(),
    /** The nodes flagged for later; never one of [reviewed] (outline/26 R17). */
    val later: Set<ChangeNode> = emptySet(),
    /** The nodes reviewed before their text changed; never one of [reviewed] or [later] (outline/39 R1, R2). */
    val changed: Set<ChangeNode> = emptySet(),
    /** The changed-since-review marks to store for [changed] nodes that have none yet (outline/39 R1). */
    val changedMarks: List<ReviewedMark> = emptyList(),
) {
    /** Whether the row's own change, or one its relationship links, changed since it was reviewed (outline/39 R3). */
    fun isChanged(item: OutlineItem): Boolean =
        item.node?.let { it in changed } == true || item.endpoints.any { it in changed }

    /** The markable nodes of a row, used for the mark actions and the reviewed label. */
    fun nodesOf(item: OutlineItem): Set<ChangeNode> = nodesOf(item, markable)

    /** Whether every node of a row is reviewed; a row with no markable nodes is never reviewed. */
    fun isReviewed(item: OutlineItem): Boolean {
        val nodes = nodesOf(item)
        return nodes.isNotEmpty() && nodes.all { it in reviewed }
    }

    /** Sets a row's reviewed and review-later flags from its own and its children's markable nodes (outline/12 R4, R5; outline/26 R18, R19). */
    fun mark(item: OutlineItem) {
        item.reviewed = isReviewed(item)
        item.later = isLater(item)
    }

    /** Whether every node of a row is flagged for later; a row with no markable nodes never is (outline/26 R19). */
    fun isLater(item: OutlineItem): Boolean {
        val nodes = nodesOf(item)
        return nodes.isNotEmpty() && nodes.all { it in later }
    }

    companion object {
        val EMPTY = Reviewed(emptySet(), emptySet(), emptyMap(), emptyMap())
    }
}

/**
 * Which changes the review filters hide: with [hideReviewed] the [reviewed] ones, with [onlyLater] every one that is not
 * in [later] (outline/12 R12, outline/26 R24), and while [unresolved] is given every one that is not in it (Show Only
 * Unresolved Comments, outline/29 R16, R25). Each rule hides on its own, so a change is shown only when it passes all.
 */
class ReviewFilter(
    val hideReviewed: Boolean,
    val reviewed: Set<ChangeNode>,
    val onlyLater: Boolean = false,
    val later: Set<ChangeNode> = emptySet(),
    val unresolved: Set<ChangeNode>? = null,
) {
    fun hides(node: ChangeNode): Boolean =
        (hideReviewed && node in reviewed) || (onlyLater && node !in later) || (unresolved != null && node !in unresolved)
}

/**
 * Reviewed marks of one project, kept in the workspace file so they stay in this IDE installation and out of version
 * control (outline/12 R9, R15). A mark is keyed by file, declaration path and a SHA-256 fingerprint of the node's text
 * on both sides, so a change to that text drops the mark (R8), and carries the review it was made in, so only a diff of
 * that review drops it (R18).
 */
@Service(Service.Level.PROJECT)
@State(name = "SmartDiffReviewedMarks", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class ReviewedMarks(private val project: Project) : PersistentStateComponent<ReviewedMarksState> {

    @Volatile
    private var current = ReviewedMarksState()

    @Volatile
    private var warned = false

    override fun getState(): ReviewedMarksState = try {
        current
    } catch (e: Throwable) {
        warn("Could not read reviewed marks", e)
        ReviewedMarksState()
    }

    override fun loadState(state: ReviewedMarksState) {
        current = state
    }

    /** The file key of [file], or null when it has no path in the project (outline/12 R10). */
    fun fileKey(file: VirtualFile?): String? = keyOf(file?.path, project.basePath)

    /** The stored marks of one file, in no particular order. */
    fun marksFor(fileKey: String): List<ReviewedMark> = current.marks.filter { it.fileKey == fileKey }

    fun hasMarks(fileKey: String): Boolean = current.marks.any { it.fileKey == fileKey }

    /**
     * Reads the marks of [fileKey] against the shown [result]. A mark whose path matches a node with different text is
     * dropped only for a newly compared result ([dropStale] true); a rebuild from the kept result passes false and only
     * reads the marks, so another open outline of the same file with different text cannot drop it (outline/12 R8). A
     * mark whose path is absent is kept, since another diff of the file may show it again (outline/12 R8). With a
     * [context], only the marks that review owns are dropped (outline/12 R18).
     */
    fun apply(
        fileKey: String,
        result: ComparisonResult,
        request: ComparisonRequest,
        whitespacePolicy: WhitespacePolicy,
        dropStale: Boolean = true,
        context: MarkContext? = null,
    ): Reviewed {
        val marks = marksFor(fileKey)
        val reviewed = applyMarks(marks, result, request, whitespacePolicy, context)
        if (dropStale && reviewed.stale.isNotEmpty()) {
            removeExact(fileKey, reviewed.stale)
            // outline/39 R1: a reviewed change whose text changed is kept as changed since review.
            if (reviewed.changedMarks.isNotEmpty()) {
                replace(current.marks + reviewed.changedMarks.map { ReviewedMark(fileKey, it.path, it.fingerprint, it.markedAt, it.state, it.context) })
            }
        }
        return reviewed
    }

    /**
     * Adds [marks] to one file in [state], keeping at most [LIMIT] marks and dropping the oldest first (outline/12 R9). A
     * mark of the same path and fingerprint in the other state is replaced, so a change is never both reviewed and
     * flagged for later (outline/26 R17). The added mark belongs to the review of [ReviewedMark.context], and one of the
     * same path and fingerprint from another review moves to it, except that a mark of Local Changes stays one
     * (outline/12 R18).
     */
    fun add(fileKey: String, marks: List<ReviewedMark>, state: String = ReviewedMark.REVIEWED) {
        if (marks.isEmpty()) return
        val now = System.currentTimeMillis()
        val all = current.marks.toMutableList()
        // settings/06 R1: only a change not reviewed yet counts towards the rating notification.
        val newlyReviewed = if (state != ReviewedMark.REVIEWED) emptyList() else marks.filter { mark ->
            all.none { it.fileKey == fileKey && it.path == mark.path && it.fingerprint == mark.fingerprint && it.isReviewed }
        }.map { RatingPrompt.changeKey(fileKey, it.path, it.fingerprint) }.distinct()
        for (mark in marks) {
            val existing = all.firstOrNull { it.fileKey == fileKey && it.path == mark.path && it.fingerprint == mark.fingerprint }
            val context = existing?.context?.takeIf { MarkContext.isLocal(existing) } ?: mark.context
            val candidate = ReviewedMark(fileKey, mark.path, mark.fingerprint, mark.markedAt.takeIf { it > 0 } ?: now, state, context)
            all.removeAll {
                it.fileKey == candidate.fileKey && it.path == candidate.path && it.fingerprint == candidate.fingerprint &&
                    (it.state != state || it.context != candidate.context)
            }
            if (all.none { it.fileKey == candidate.fileKey && it.path == candidate.path && it.fingerprint == candidate.fingerprint }) {
                all += candidate
            }
        }
        replace(all)
        publish(fileKey)
        RatingPrompt.reviewed(project, newlyReviewed)
    }

    /**
     * Removes every mark of [paths] in [state] from one file, whatever its fingerprint (outline/12 R2, R3; outline/26 R8).
     * With a [context], a mark of another review is removed only when it has the shown text, one of [shown]'s path and
     * fingerprint pairs, so unmarking in an older commit does not unmark the working copy (outline/12 R18).
     */
    fun removePaths(
        fileKey: String,
        paths: Collection<String>,
        state: String = ReviewedMark.REVIEWED,
        context: MarkContext? = null,
        shown: Set<Pair<String, String>> = emptySet(),
    ) {
        if (paths.isEmpty()) return
        replace(current.marks.filterNot {
            it.fileKey == fileKey && it.path in paths && it.state == state &&
                (context == null || context.owns(it) || it.path to it.fingerprint in shown)
        })
        publish(fileKey)
    }

    /** Removes the exact marks [marks], used when a shown node's text no longer matches (outline/12 R8). */
    fun removeMarks(fileKey: String, marks: Collection<ReviewedMark>) {
        if (marks.isEmpty()) return
        removeExact(fileKey, marks)
        publish(fileKey)
    }

    /** Drops the stored marks of one file with the path and fingerprint of one of [marks], without telling anyone. */
    private fun removeExact(fileKey: String, marks: Collection<ReviewedMark>) {
        val keys = marks.mapTo(HashSet()) { it.path to it.fingerprint }
        replace(current.marks.filterNot { mark -> mark.fileKey == fileKey && mark.path to mark.fingerprint in keys })
    }

    /** Removes every mark and review-later flag of one file and returns them (outline/12 R11, outline/26 R22). */
    fun clear(fileKey: String): List<ReviewedMark> {
        val removed = marksFor(fileKey)
        if (removed.isEmpty()) return removed
        replace(current.marks.filterNot { it.fileKey == fileKey })
        publish(fileKey)
        return removed
    }

    /** Puts back the marks [clear] returned, except where the same text got a new mark since (outline/54 R16). */
    fun restore(fileKey: String, removed: List<ReviewedMark>) {
        val back = missing(marksFor(fileKey), removed)
        if (back.isEmpty()) return
        replace(current.marks + back)
        publish(fileKey)
    }

    /**
     * Removes every mark and review-later flag that the review [context] owns, in every file, and returns them by file key
     * (outline/57 R2).
     */
    fun clearReview(context: MarkContext): Map<String, List<ReviewedMark>> = clearWhere { context.owns(it) }

    /** Removes the marks of Local Changes in the files of [fileKeys] and returns them by file key (outline/57 R6). */
    fun clearLocal(fileKeys: Set<String>): Map<String, List<ReviewedMark>> =
        clearWhere { it.fileKey in fileKeys && MarkContext.isLocal(it) }

    private fun clearWhere(owned: (ReviewedMark) -> Boolean): Map<String, List<ReviewedMark>> {
        val removed = current.marks.filter(owned).groupBy { it.fileKey }
        if (removed.isEmpty()) return removed
        replace(current.marks.filterNot(owned))
        removed.keys.forEach(::publish)
        return removed
    }

    /** Puts back what [clearReview] or [clearLocal] returned, except where the same text got a new mark since. */
    fun restoreAll(removed: Map<String, List<ReviewedMark>>) = removed.forEach { (fileKey, marks) -> restore(fileKey, marks) }

    /** How many files have a mark or flag that [context] owns (outline/57 R1, R2). */
    fun filesOf(context: MarkContext): Int = current.marks.filter { context.owns(it) }.mapTo(HashSet()) { it.fileKey }.size

    /** Tells every outline of [fileKey] to rebuild from its kept result (outline/12 R14). */
    fun publish(fileKey: String) {
        project.messageBus.syncPublisher(CHANGED).changed(fileKey)
    }

    private fun replace(marks: List<ReviewedMark>) {
        val kept = if (marks.size > LIMIT) marks.sortedBy { it.markedAt }.takeLast(LIMIT) else marks
        current = ReviewedMarksState().also { it.marks = kept.toMutableList() }
    }

    private fun warn(message: String, e: Throwable) {
        if (!warned) {
            warned = true
            thisLogger().warn(message, e)
        }
    }

    /** Listens for marks added or removed, with the file key whose outlines must rebuild. */
    fun interface Listener {
        fun changed(fileKey: String)
    }

    companion object {
        /** The marks of [removed] whose path and text have no mark in [now] (outline/54 R16). */
        internal fun missing(now: List<ReviewedMark>, removed: List<ReviewedMark>): List<ReviewedMark> {
            val taken = now.mapTo(HashSet()) { it.path to it.fingerprint }
            return removed.filter { it.path to it.fingerprint !in taken }
        }

        /** At most this many marks per project; 10 000 are about 1.5 MB in the workspace file (outline/12 R9). */
        const val LIMIT = 10_000

        /** The path of the file region row, which has no declaration subject (outline/12 details). */
        const val FILE_REGION_PATH = "File region"

        @Topic.ProjectLevel
        val CHANGED: Topic<Listener> = Topic(Listener::class.java, Topic.BroadcastDirection.NONE)

        fun getInstance(project: Project): ReviewedMarks = project.service()

        /** A path relative to the project base with `/` separators; null for a file outside it or no base path. */
        fun keyOf(path: String?, basePath: String?): String? {
            if (path == null || basePath == null) return null
            val base = basePath.replace('\\', '/').trimEnd('/')
            val file = path.replace('\\', '/')
            val relative = when {
                file == base -> null
                file.startsWith("$base/") -> file.removePrefix("$base/")
                base.isEmpty() -> file.trimStart('/')
                else -> null
            } ?: return null
            return relative.takeIf { it.isNotEmpty() && it != "." && !it.startsWith("../") }
        }

        /** SHA-256, hex, of the node's old text, a NUL separator and its new text; a missing side contributes `-`. */
        fun fingerprint(node: ChangeNode, request: ComparisonRequest): String {
            val old = node.oldRange?.let { request.oldText.substring(it.start, it.end).toString() } ?: "-"
            val new = node.newRange?.let { request.newText.substring(it.start, it.end).toString() } ?: "-"
            val digest = MessageDigest.getInstance("SHA-256").digest((old + '\u0000' + new).toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        /** The path of every node in a result: the titles of its ancestors and itself, top down, joined by `/`. */
        fun paths(result: ComparisonResult): Map<ChangeNode, String> {
            val paths = IdentityHashMap<ChangeNode, String>()
            result.fileRegion?.let { paths[it] = FILE_REGION_PATH }
            fun visit(node: ChangeNode, parent: String?) {
                val title = OutlineModel.title(node)
                val path = if (parent == null) title else "$parent/$title"
                paths[node] = path
                node.children.forEach { visit(it, path) }
            }
            result.changes.forEach { visit(it, null) }
            return paths
        }

        /** The markable nodes: every reported change, a node with grouped usages and the reported file region. */
        fun markable(
            result: ComparisonResult,
            oldText: CharSequence,
            newText: CharSequence,
            whitespacePolicy: WhitespacePolicy,
        ): Set<ChangeNode> = OutlineModel.markableNodes(result, oldText, newText, whitespacePolicy)

        /** The change nodes a relationship row frames, found by each endpoint's range on its own side. */
        fun endpointsOf(relationship: Relationship, result: ComparisonResult): List<ChangeNode> {
            val byOld = HashMap<TextRange, ChangeNode>()
            val byNew = HashMap<TextRange, ChangeNode>()
            fun visit(node: ChangeNode) {
                node.oldRange?.let { byOld.putIfAbsent(it, node) }
                node.newRange?.let { byNew.putIfAbsent(it, node) }
                node.children.forEach(::visit)
            }
            result.changes.forEach(::visit)
            val nodes = identitySetOf<ChangeNode>()
            relationship.old.forEach { byOld[it.range]?.let(nodes::add) }
            relationship.new.forEach { byNew[it.range]?.let(nodes::add) }
            return nodes.toList()
        }

        /**
         * Applies [marks] to a result. Pure, so a controller with no file key can keep its marks locally. A mark is read
         * by any diff whose text matches it; with a [context], only a mark that review owns can be stale (outline/12 R18).
         */
        fun applyMarks(
            marks: List<ReviewedMark>,
            result: ComparisonResult,
            request: ComparisonRequest,
            whitespacePolicy: WhitespacePolicy,
            context: MarkContext? = null,
        ): Reviewed {
            val markable = markable(result, request.oldText, request.newText, whitespacePolicy)
            val paths = paths(result)
            val fingerprints = IdentityHashMap<ChangeNode, String>()
            val byPath = HashMap<String, MutableSet<String>>()
            val unmarked = HashMap<String, MutableList<ChangeNode>>()
            val reviewed = identitySetOf<ChangeNode>()
            val later = identitySetOf<ChangeNode>()
            val changed = identitySetOf<ChangeNode>()
            for (node in markable) {
                val path = paths[node] ?: continue
                val fingerprint = fingerprint(node, request)
                fingerprints[node] = fingerprint
                byPath.getOrPut(path, ::HashSet) += fingerprint
                val mark = marks.firstOrNull { it.path == path && it.fingerprint == fingerprint }
                when {
                    mark == null -> unmarked.getOrPut(path, ::ArrayList) += node
                    mark.isLater -> later += node
                    mark.isChanged -> changed += node
                    else -> reviewed += node
                }
            }
            // outline/12 R18: a mark of another review is only read, never stale here.
            val stale = marks.filter { mark ->
                (context == null || context.owns(mark)) && byPath[mark.path]?.let { mark.fingerprint !in it } == true
            }
            // outline/39 R1: a stale reviewed or changed-since-review mark makes the unmarked nodes of its path changed
            // since review; a stale review-later flag is only dropped (outline/12 R8).
            val now = System.currentTimeMillis()
            val changedMarks = stale.filterNot { it.isLater }.mapTo(LinkedHashSet()) { it.path }.flatMap { path ->
                unmarked[path].orEmpty().map { node ->
                    changed += node
                    ReviewedMark(
                        path = path, fingerprint = fingerprints.getValue(node), markedAt = now, state = ReviewedMark.CHANGED,
                        context = context?.key.orEmpty(),
                    )
                }
            }.distinctBy { it.path to it.fingerprint }
            return Reviewed(reviewed, markable, paths, fingerprints, stale, later, changed, changedMarks)
        }
    }
}
