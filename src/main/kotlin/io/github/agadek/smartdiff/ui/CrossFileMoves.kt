package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * A removed or added declaration of one file that may be part of a cross-file move (relationships/09): its subject, its
 * range on its own side, its row in its file's outline, and its tokens. [parent] is the index of the nearest candidate
 * that contains it in the same list, or -1.
 */
class MoveCandidate(
    val removed: Boolean,
    val subject: Subject.Declaration,
    val range: TextRange,
    val path: OutlinePath,
    /** The hash of each token, sorted, so two candidates are compared as multisets of tokens. */
    val tokens: IntArray,
    val parent: Int,
)

/** One file of a change set: its name, how a note names it, and the change it shows (an opaque handle for the UI). */
class CrossFileFile(val name: String, val path: String, val change: Any? = null)

/**
 * One end of a cross-file move as the row of [own] shows it: [removed] says which end this is, and [other] is the
 * declaration at the other end, in [otherFile] of [files].
 */
class CrossFileLink(
    val removed: Boolean,
    val own: MoveCandidate,
    val ownFile: Int,
    val other: MoveCandidate,
    val otherFile: Int,
    val files: List<CrossFileFile>,
    /** How the note names the other file: its name, or its path when another file of the set has the same name (R12). */
    val otherName: String,
) {
    /** `moved to OrderRepository.java` on the removed end, `moved from OrderService.java` on the added end (R10, R11). */
    val note: String get() = if (removed) "moved to $otherName" else "moved from $otherName"
}

/**
 * Finds cross-file moves among the removed and added declarations of a change set (relationships/09 R6 to R9) and adds
 * their notes to outline rows (R10 to R13). It knows only outline rows and texts, so it runs without the IDE.
 */
object CrossFileMoves {

    /** A declaration of fewer tokens is never part of a cross-file move (R8). */
    const val MIN_TOKENS = 10

    /** The share of tokens two declarations must have in common (R6). */
    const val MIN_SHARED = 0.7

    private val TOKEN = Regex("""[\p{L}\p{N}_$]+|\S""")

    /** A matched pair: the removed declaration's file and index, and the added one's. */
    data class Pair(val removedFile: Int, val removedIndex: Int, val addedFile: Int, val addedIndex: Int)

    /**
     * The removed and added declarations among [items], in row order, with their tokens read from [oldText] and
     * [newText]. Only declaration rows of the container tree count; groups are passed through.
     */
    fun candidates(items: List<OutlineItem>, oldText: CharSequence, newText: CharSequence): List<MoveCandidate> {
        val found = mutableListOf<MoveCandidate>()
        fun visit(level: List<OutlineItem>, above: List<OutlineItem>, parent: Int) {
            for (item in level) {
                val path = above + item
                var childParent = parent
                val node = item.node
                val subject = node?.subject as? Subject.Declaration
                if (item.kind == ItemKind.CHANGE && node != null && subject != null) {
                    val removed = node.presence == Presence.REMOVED
                    val range = when (node.presence) {
                        Presence.REMOVED -> node.oldRange
                        Presence.ADDED -> node.newRange
                        else -> null
                    }
                    if (range != null && range.end > range.start) {
                        val text = if (removed) oldText else newText
                        val end = range.end.coerceAtMost(text.length)
                        val start = range.start.coerceIn(0, end)
                        found += MoveCandidate(removed, subject, range, OutlinePath.of(path), tokens(text.subSequence(start, end)), parent)
                        childParent = found.lastIndex
                    }
                }
                visit(item.children, path, childParent)
            }
        }
        visit(items, emptyList(), -1)
        return found
    }

    /** The token hashes of [text], sorted. */
    fun tokens(text: CharSequence): IntArray =
        TOKEN.findAll(text).map { it.value.hashCode() }.toList().toIntArray().also { it.sort() }

    /** The share of tokens [a] and [b] have in common, as 2 × shared ÷ (|a| + |b|). */
    fun shared(a: IntArray, b: IntArray): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        var i = 0
        var j = 0
        var common = 0
        while (i < a.size && j < b.size) {
            when {
                a[i] == b[j] -> { common++; i++; j++ }
                a[i] < b[j] -> i++
                else -> j++
            }
        }
        return 2.0 * common / (a.size + b.size)
    }

    /**
     * The cross-file moves among the candidates of each file of a change set; a null entry is a file with no analysis.
     * Shallow declarations are paired first, so a declaration inside a paired container is never paired itself (R9).
     */
    fun match(files: List<List<MoveCandidate>?>): List<Pair> {
        class Ref(val file: Int, val index: Int, val candidate: MoveCandidate)
        val all = files.flatMapIndexed { file, list -> list.orEmpty().mapIndexed { index, it -> Ref(file, index, it) } }
        val removed = all.filter { it.candidate.removed }.groupBy { it.candidate.subject }
        val added = all.filter { !it.candidate.removed }.groupBy { it.candidate.subject }
        val paired = HashSet<Long>()
        fun key(ref: Ref) = (ref.file.toLong() shl 32) or ref.index.toLong()
        fun depth(ref: Ref): Int = generateSequence(ref.candidate.parent.takeIf { it >= 0 }) { files[ref.file]!![it].parent.takeIf { p -> p >= 0 } }.count()
        fun ancestorPaired(ref: Ref): Boolean {
            var parent = ref.candidate.parent
            while (parent >= 0) {
                if ((ref.file.toLong() shl 32 or parent.toLong()) in paired) return true
                parent = files[ref.file]!![parent].parent
            }
            return false
        }
        // R7: an identity that more than one removed or more than one added declaration of the set has is never paired.
        val options = removed.mapNotNull { (subject, olds) ->
            val news = added[subject] ?: return@mapNotNull null
            if (olds.size != 1 || news.size != 1) return@mapNotNull null
            val old = olds.single()
            val new = news.single()
            if (old.file == new.file) return@mapNotNull null
            old to new
        }.sortedWith(compareBy({ depth(it.first) + depth(it.second) }, { it.first.file }, { it.first.index }))
        val pairs = mutableListOf<Pair>()
        for ((old, new) in options) {
            if (old.candidate.tokens.size < MIN_TOKENS || new.candidate.tokens.size < MIN_TOKENS) continue
            if (ancestorPaired(old) || ancestorPaired(new)) continue
            if (shared(old.candidate.tokens, new.candidate.tokens) < MIN_SHARED) continue
            paired += key(old)
            paired += key(new)
            pairs += Pair(old.file, old.index, new.file, new.index)
        }
        return pairs.sortedWith(compareBy({ it.removedFile }, { it.removedIndex }))
    }

    /** The links of file [file], by the side and range of the declaration they belong to. */
    fun linksOf(file: Int, files: List<CrossFileFile>, candidates: List<List<MoveCandidate>?>, pairs: List<Pair>): Map<End, CrossFileLink> {
        val links = LinkedHashMap<End, CrossFileLink>()
        for (pair in pairs) {
            val old = candidates[pair.removedFile]!![pair.removedIndex]
            val new = candidates[pair.addedFile]!![pair.addedIndex]
            if (pair.removedFile == file) {
                links[End(true, old.range)] = CrossFileLink(true, old, file, new, pair.addedFile, files, nameOf(pair.addedFile, files))
            }
            if (pair.addedFile == file) {
                links[End(false, new.range)] = CrossFileLink(false, new, file, old, pair.removedFile, files, nameOf(pair.removedFile, files))
            }
        }
        return links
    }

    /** The links of every file of the set, matched once. */
    fun links(files: List<CrossFileFile>, candidates: List<List<MoveCandidate>?>): List<Map<End, CrossFileLink>> {
        val pairs = match(candidates)
        return files.indices.map { linksOf(it, files, candidates, pairs) }
    }

    /** The file's name, or its path when another file of the set has the same name (R12). */
    fun nameOf(file: Int, files: List<CrossFileFile>): String {
        val name = files[file].name
        return if (files.count { it.name == name } > 1) files[file].path else name
    }

    /** Which end of a declaration a link belongs to: the removed declaration's old range, or the added one's new range. */
    data class End(val removed: Boolean, val range: TextRange)

    /** The end of [item]'s declaration, or null when it is not a removed or added declaration row. */
    fun endOf(item: OutlineItem): End? {
        if (item.kind != ItemKind.CHANGE) return null
        val node = item.node ?: return null
        return when (node.presence) {
            Presence.REMOVED -> node.oldRange?.let { End(true, it) }
            Presence.ADDED -> node.newRange?.let { End(false, it) }
            else -> null
        }
    }

    /** [items] with each linked row's note and link added; the rows and labels are otherwise unchanged (R10, R11, R23). */
    fun annotate(items: List<OutlineItem>, links: Map<End, CrossFileLink>): List<OutlineItem> {
        if (links.isEmpty()) return items
        fun visit(level: List<OutlineItem>): List<OutlineItem> = level.map { item ->
            val children = visit(item.children)
            val link = endOf(item)?.let(links::get)
            when {
                link != null -> item.withCrossFileMove(link, children)
                children.indices.any { children[it] !== item.children[it] } -> item.withChildren(children)
                else -> item
            }
        }
        return visit(items)
    }

    /**
     * The relationship marker targets of the linked rows among [items] (R20), merged into [grouped] where a declaration
     * already has a marker of its own relationships.
     */
    internal fun targets(items: List<OutlineItem>, grouped: List<RelationshipTarget>): List<RelationshipTarget> {
        val extra = mutableListOf<RelationshipTarget>()
        fun visit(level: List<OutlineItem>, above: List<OutlineItem>) {
            for (item in level) {
                val path = above + item
                val link = item.crossFileMove
                if (link != null) {
                    val row = RelationshipRow(link.note, OutlinePath.of(path), setOf(io.github.agadek.smartdiff.engine.api.RelationshipKind.MOVE), link)
                    extra += if (link.removed) RelationshipTarget(link.own.range, null, listOf(row)) else RelationshipTarget(null, link.own.range, listOf(row))
                }
                visit(item.children, path)
            }
        }
        visit(items, emptyList())
        if (extra.isEmpty()) return grouped
        val merged = grouped.toMutableList()
        for (target in extra) {
            val index = merged.indexOfFirst {
                (target.oldRange != null && it.oldRange?.start == target.oldRange.start) ||
                    (target.newRange != null && it.newRange?.start == target.newRange.start)
            }
            if (index >= 0) {
                val existing = merged[index]
                merged[index] = RelationshipTarget(existing.oldRange, existing.newRange, existing.rows + target.rows)
            } else {
                merged += target
            }
        }
        return merged.sortedBy { (it.newRange ?: it.oldRange)!!.start }
    }

    /** The line numbers, from 1, of [range] in [text], as `lines 10–24` or `line 10`. */
    fun lines(text: CharSequence, range: TextRange): String {
        val end = range.end.coerceIn(0, text.length)
        val start = range.start.coerceIn(0, end)
        val first = 1 + (0 until start).count { text[it] == '\n' }
        val last = first + (start until (end - 1).coerceAtLeast(start)).count { text[it] == '\n' }
        return if (first == last) "line $first" else "lines $first–$last"
    }

    /** The text of [range] in [text], from the start of its first line, so the preview keeps its indentation (R15). */
    fun code(text: CharSequence, range: TextRange): String {
        val end = range.end.coerceIn(0, text.length)
        var start = range.start.coerceIn(0, end)
        while (start > 0 && text[start - 1] != '\n' && text[start - 1].isWhitespace()) start--
        return text.subSequence(start, end).toString()
    }
}
