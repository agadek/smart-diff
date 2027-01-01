package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.TokenDiff

/**
 * A removed or added declaration of one file that may be part of a cross-file move (relationships/09), or a changed one
 * that may be the source of a cross-file extraction (relationships/10): its subject, its range on its own side (the old
 * side for a changed one), its row in its file's outline, and its tokens. [parent] is the index of the nearest removed
 * or added candidate that contains it in the same list, or -1.
 */
class MoveCandidate(
    val removed: Boolean,
    val subject: Subject.Declaration,
    val range: TextRange,
    val path: OutlinePath,
    /** The hash of each token, sorted, so two candidates are compared as multisets of tokens. */
    val tokens: IntArray,
    val parent: Int,
    /** A changed declaration, an extraction source only (relationships/10 R4); [removed] is true, as its range is old. */
    val changed: Boolean = false,
    /**
     * The hash of each token in order: of the body of an added method or function, an extraction target
     * (relationships/10 R3), or of the old code of a changed declaration; null when the candidate is neither.
     */
    val sequence: IntArray? = null,
    /** For a changed declaration: where each token of [sequence] starts and ends in the old text. */
    val starts: IntArray? = null,
    val ends: IntArray? = null,
    /** For a changed declaration: which tokens of [sequence] its changed runs removed. */
    val removedTokens: BooleanArray? = null,
    /** An added declaration its own file already links as an extraction (relationships/10 R7). */
    val extractedInFile: Boolean = false,
    /** For a removed or added declaration: the hash of each of its tokens in order, to count a move's edits (relationships/11). */
    val order: IntArray? = null,
    /**
     * The name of the nearest class, interface, trait, object, enum or record row above this candidate, on its own side,
     * or null when there is none or that row's supertypes are not recorded (relationships/14, Candidates).
     */
    val owner: String? = null,
    /** The supertypes of [owner]'s row: both sides' for a removed candidate, the new side's for an added one. */
    val ownerSupertypes: List<String> = emptyList(),
    /** The names, on either side, of every type row of this candidate's file, for relationships/14 R14. */
    val fileTypes: Set<String> = emptySet(),
)

/** One file of a change set: its name, how a note names it, and the change it shows (an opaque handle for the UI). */
class CrossFileFile(val name: String, val path: String, val change: Any? = null)

/** What a [CrossFileLink] links: a declaration moved to another file, or code extracted into one. */
enum class CrossFileKind { MOVE, EXTRACT }

/** The kind of a cross-file move: into an unrelated class, into a supertype of its class, or into a subclass (relationships/14). */
enum class MoveKind(val verb: String) { MOVE("moved"), PULL_UP("pulled up"), PUSH_DOWN("pushed down") }

/**
 * One end of a cross-file move or extraction as the row of [own] shows it: [removed] says which end this is (the old
 * side: a removed declaration or an extraction source), and [other] is the declaration at the other end, in [otherFile]
 * of [files].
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
    val kind: CrossFileKind = CrossFileKind.MOVE,
    /** For an extraction: the old-side range of the extracted code in the source (relationships/10 R13). */
    val origin: TextRange? = null,
    /** For a move: how many places of its code changed on the way, or null when they were not counted (relationships/11). */
    val edits: Int? = null,
    /** For a move: whether it is a pull up or a push down (relationships/14 R2, R3). */
    val moveKind: MoveKind = MoveKind.MOVE,
) {
    /**
     * `moved unchanged to OrderRepository.java` and `moved with 2 edits from OrderService.java` (relationships/09 R10,
     * R11, relationships/11 R1 to R3), with `pulled up` or `pushed down` for those kinds (relationships/14 R7);
     * `code extracted to costFor in PriceCalculator.java` and `extracted from summary in OrderService.java`
     * (relationships/10 R8, R9).
     */
    val note: String get() = when (kind) {
        CrossFileKind.MOVE -> moveKind.verb + " " + CrossFileMoves.editsText(edits) + (if (removed) "to " else "from ") + otherName
        CrossFileKind.EXTRACT ->
            if (removed) "code extracted to ${other.subject.name} in $otherName" else "extracted from ${other.subject.name} in $otherName"
    }

    /** The code of this end that Compare with Original shows: the extracted lines on an extraction's source. */
    val ownRange: TextRange get() = if (kind == CrossFileKind.EXTRACT && removed) origin ?: own.range else own.range

    /** The code of the other end that Compare with Original shows. */
    val otherRange: TextRange get() = if (kind == CrossFileKind.EXTRACT && !removed) origin ?: other.range else other.range

    /** The declaration that was added, which names the comparison. */
    val addedName: String get() = addedEnd.subject.name

    /** The file of the removed declaration or extraction source, and the file of the added declaration. */
    val removedFile: Int get() = if (removed) ownFile else otherFile
    val addedFile: Int get() = if (removed) otherFile else ownFile

    /** The removed declaration or extraction source, and the added declaration. */
    val removedEnd: MoveCandidate get() = if (removed) own else other
    val addedEnd: MoveCandidate get() = if (removed) other else own

    /** The file of this link's own end when [own] is true, else of its other end. */
    fun fileOf(own: Boolean): Int = if (own) ownFile else otherFile

    /** Whether this link's own end, when [own] is true, or else its other end, is the removed one: its code is on the old side. */
    fun isRemovedEnd(own: Boolean): Boolean = if (own) removed else !removed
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

    /** A matched pair: the removed declaration's file and index, the added one's, and whether it is a pull up or a push down. */
    data class Pair(val removedFile: Int, val removedIndex: Int, val addedFile: Int, val addedIndex: Int, val kind: MoveKind = MoveKind.MOVE)

    /**
     * The removed and added declarations among [items], in row order, with their tokens read from [oldText] and
     * [newText]. Only declaration rows of the container tree count; groups are passed through.
     */
    fun candidates(items: List<OutlineItem>, oldText: CharSequence, newText: CharSequence): List<MoveCandidate> {
        val found = mutableListOf<MoveCandidate>()
        val fileTypes = typeNames(items)
        fun visit(level: List<OutlineItem>, above: List<OutlineItem>, parent: Int) {
            for (item in level) {
                val path = above + item
                var childParent = parent
                val node = item.node
                val subject = node?.subject as? Subject.Declaration
                if (item.kind == ItemKind.CHANGE && node != null && subject != null && node.presence == Presence.MATCHED) {
                    source(node, subject, oldText, OutlinePath.of(path), parent, ownerOf(true, above), fileTypes)?.let { found += it }
                } else if (item.kind == ItemKind.CHANGE && node != null && subject != null) {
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
                        val body = node.body?.takeIf { !removed && subject.kind in TARGET_KINDS && it.end <= text.length && it.start in 0..it.end }
                        val order = orderedTokens(text.subSequence(start, end))
                        @Suppress("DEPRECATION")
                        val owner = ownerOf(removed, above)
                        found += MoveCandidate(
                            removed, subject, range, OutlinePath.of(path), order.copyOf().also { it.sort() }, parent,
                            sequence = body?.let { ordered(text, it).keys },
                            extractedInFile = node.extractedFrom.isNotEmpty(),
                            order = order,
                            owner = owner?.name,
                            ownerSupertypes = owner?.supertypes.orEmpty(),
                            fileTypes = fileTypes,
                        )
                        childParent = found.lastIndex
                    }
                }
                visit(item.children, path, childParent)
            }
        }
        visit(items, emptyList(), -1)
        return found
    }

    /** The kinds of a type row whose supertypes a pull up or a push down compares (relationships/14, Candidates). */
    private val TYPE_KINDS = setOf(
        DeclarationKind.CLASS, DeclarationKind.INTERFACE, DeclarationKind.TRAIT,
        DeclarationKind.OBJECT, DeclarationKind.ENUM, DeclarationKind.RECORD,
    )

    /** The declaration subject of a type row, or null when [item] is not one. */
    private fun typeSubject(item: OutlineItem): Subject.Declaration? =
        (item.node?.subject as? Subject.Declaration)?.takeIf { item.kind == ItemKind.CHANGE && it.kind in TYPE_KINDS }

    /** The names of a type row on its old and new side: a renamed class has both. */
    @Suppress("DEPRECATION")
    private fun namesOf(item: OutlineItem, subject: Subject.Declaration): List<String> =
        listOfNotNull(subject.name, (item.node?.renamedFrom as? Subject.Declaration)?.name)

    /** The names of every type row among [items], on either side (relationships/14 R14). */
    private fun typeNames(items: List<OutlineItem>): Set<String> {
        val names = HashSet<String>()
        fun visit(level: List<OutlineItem>) {
            for (item in level) {
                typeSubject(item)?.let { names += namesOf(item, it) }
                visit(item.children)
            }
        }
        visit(items)
        return names
    }

    /** A candidate's owner: its type row's name on the candidate's side, and that row's supertypes. */
    private class Owner(val name: String, val supertypes: List<String>)

    /**
     * The owner of a removed or added candidate below the rows [above]: the nearest type row, named on the candidate's
     * side, with its supertypes, both sides' for a removed candidate and the new side's for an added one. Null when
     * there is no such row or its supertypes are not recorded, so the candidate only ever moves (relationships/14 R10).
     */
    @Suppress("DEPRECATION")
    private fun ownerOf(removed: Boolean, above: List<OutlineItem>): Owner? {
        val row = above.lastOrNull { typeSubject(it) != null } ?: return null
        val node = row.node!!
        val subject = node.subject as Subject.Declaration
        val supertypes = if (removed) {
            if (node.oldSupertypes == null && node.newSupertypes == null) null
            else (node.oldSupertypes.orEmpty() + node.newSupertypes.orEmpty()).distinct()
        } else {
            node.newSupertypes
        } ?: return null
        val name = if (removed) (node.renamedFrom as? Subject.Declaration)?.name ?: subject.name else subject.name
        return Owner(name, supertypes)
    }

    /** The kinds an extraction target across files can have (relationships/10 R3). */
    private val TARGET_KINDS = setOf(DeclarationKind.METHOD, DeclarationKind.FUNCTION)

    /** The kinds an extraction source across files can have (relationships/10 R4). */
    private val SOURCE_KINDS = setOf(
        DeclarationKind.METHOD, DeclarationKind.FUNCTION, DeclarationKind.CONSTRUCTOR,
        DeclarationKind.INITIALIZER, DeclarationKind.FIELD, DeclarationKind.PROPERTY,
    )

    /** Tokens in order, with where each starts and ends in the text. */
    private class Ordered(val keys: IntArray, val starts: IntArray, val ends: IntArray)

    private fun ordered(text: CharSequence, range: TextRange): Ordered {
        val matches = TOKEN.findAll(text.subSequence(range.start, range.end)).toList()
        return Ordered(
            IntArray(matches.size) { matches[it].value.hashCode() },
            IntArray(matches.size) { range.start + matches[it].range.first },
            IntArray(matches.size) { range.start + matches[it].range.last + 1 },
        )
    }

    /** Whether [candidates] hold a removed or added declaration long enough to be part of a move (relationships/09 R8, R26). */
    fun mayHaveMoved(candidates: List<MoveCandidate>): Boolean = candidates.any { !it.changed && it.tokens.size >= MIN_TOKENS }

    /**
     * A changed declaration as an extraction source (relationships/10 R4): its old tokens in order, and which of them
     * its changed runs removed; null when it is of another kind or was not compared by tokens.
     */
    private fun source(
        node: ChangeNode,
        subject: Subject.Declaration,
        oldText: CharSequence,
        path: OutlinePath,
        parent: Int,
        owner: Owner?,
        fileTypes: Set<String>,
    ): MoveCandidate? {
        if (subject.kind !in SOURCE_KINDS || node.content != Content.CHANGED) return null
        val range = node.oldRange ?: return null
        if (range.end > oldText.length || range.start !in 0..range.end) return null
        val runs = node.changedRuns.mapNotNull { it.old }
        if (runs.isEmpty()) return null
        val tokens = ordered(oldText, range)
        val removed = BooleanArray(tokens.keys.size) { i -> runs.any { tokens.starts[i] >= it.start && tokens.ends[i] <= it.end } }
        if (removed.none { it }) return null
        keepOnlyLongRuns(removed)
        return MoveCandidate(
            true, subject, range, path, IntArray(0), parent,
            changed = true, sequence = tokens.keys, starts = tokens.starts, ends = tokens.ends, removedTokens = removed,
            owner = owner?.name, ownerSupertypes = owner?.supertypes.orEmpty(), fileTypes = fileTypes,
        )
    }

    /**
     * As extraction detection counts a source's removed code (EXTRACTION-DETECTION.md §4.3, declarations/05 R17): a run
     * of kept tokens shorter than [CrossFileTiling.MIN_TILE] counts as removed too, since the call that replaced the
     * extracted code often repeats a few of its tokens (relationships/10 R5).
     */
    internal fun keepOnlyLongRuns(removed: BooleanArray) {
        var i = 0
        while (i < removed.size) {
            if (removed[i]) { i++; continue }
            var j = i
            while (j < removed.size && !removed[j]) j++
            if (j - i < CrossFileTiling.MIN_TILE) for (k in i until j) removed[k] = true
            i = j
        }
    }

    /** The token hashes of [text], sorted. */
    fun tokens(text: CharSequence): IntArray = orderedTokens(text).also { it.sort() }

    /** The token hashes of [text], in order. */
    private fun orderedTokens(text: CharSequence): IntArray = TOKEN.findAll(text).map { it.value.hashCode() }.toList().toIntArray()

    /** The most tokens removed plus added for which a move's edits are counted (relationships/11 R5). */
    const val MAX_EDIT_TOKENS = 2_000

    /**
     * How many places of a moved declaration changed between its removed tokens [old] and its added tokens [new], in
     * order (relationships/11 R2, R4): each run of tokens removed, added or replaced between two unchanged tokens is
     * one edit. Null when either is unknown or the two differ by more than [MAX_EDIT_TOKENS] tokens (R5).
     */
    fun edits(old: IntArray?, new: IntArray?, cancellation: Cancellation = Cancellation.NONE): Int? {
        if (old == null || new == null) return null
        val matches = TokenDiff(old.asList(), new.asList(), { a, b -> a == b }, cancellation).matches(MAX_EDIT_TOKENS) ?: return null
        var edits = 0
        var oldNext = 0
        var newNext = 0
        for ((oldIndex, newIndex) in matches) {
            if (oldIndex > oldNext || newIndex > newNext) edits++
            oldNext = oldIndex + 1
            newNext = newIndex + 1
        }
        if (oldNext < old.size || newNext < new.size) edits++
        return edits
    }

    /** `unchanged `, `with 1 edit `, `with 3 edits `, or nothing when the edits were not counted (relationships/11 R1 to R3, R5). */
    internal fun editsText(edits: Int?): String = when (edits) {
        null -> ""
        0 -> "unchanged "
        1 -> "with 1 edit "
        else -> "with $edits edits "
    }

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
     * A pair into a supertype of its class is a pull up and one into a subclass a push down (relationships/14 R2, R3),
     * and a subject removed from several subclasses of the class it is added to, or added to several subclasses of the
     * class it is removed from, gives one pair per copy (R4 to R6).
     */
    fun match(files: List<List<MoveCandidate>?>): List<Pair> {
        class Ref(val file: Int, val index: Int, val candidate: MoveCandidate)
        val all = files.flatMapIndexed { file, list -> list.orEmpty().mapIndexed { index, it -> Ref(file, index, it) } }
        val removed = all.filter { it.candidate.removed && !it.candidate.changed }.groupBy { it.candidate.subject }
        val added = all.filter { !it.candidate.removed }.groupBy { it.candidate.subject }
        // relationships/14 R14: a type name that rows of two or more files have does not say which class it is.
        val typeFiles = HashMap<String, Int>()
        files.forEach { list -> list?.firstOrNull()?.fileTypes?.forEach { typeFiles.merge(it, 1, Int::plus) } }
        fun sure(name: String) = (typeFiles[name] ?: 0) < 2
        fun pullsUp(old: MoveCandidate, new: MoveCandidate): Boolean {
            val target = new.owner ?: return false
            return old.owner != null && target in old.ownerSupertypes && sure(target)
        }
        fun pushesDown(old: MoveCandidate, new: MoveCandidate): Boolean {
            val source = old.owner ?: return false
            return new.owner != null && source in new.ownerSupertypes && sure(source)
        }
        fun kind(old: MoveCandidate, new: MoveCandidate): MoveKind = when {
            pullsUp(old, new) -> MoveKind.PULL_UP
            pushesDown(old, new) -> MoveKind.PUSH_DOWN
            else -> MoveKind.MOVE
        }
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
        fun fits(old: Ref, new: Ref): Boolean =
            old.file != new.file && old.candidate.tokens.size >= MIN_TOKENS && new.candidate.tokens.size >= MIN_TOKENS &&
                shared(old.candidate.tokens, new.candidate.tokens) >= MIN_SHARED
        // R7: an identity that more than one removed or more than one added declaration of the set has is never paired,
        // unless it is one method pulled up from several subclasses or pushed down into several (relationships/14 R4, R5).
        class Option(val olds: List<Ref>, val news: List<Ref>, val depth: Int)
        val options = removed.mapNotNull { (subject, olds) ->
            val news = added[subject] ?: return@mapNotNull null
            if (olds.size != 1 && news.size != 1) return@mapNotNull null
            if (olds.size == 1 && news.size == 1 && olds.single().file == news.single().file) return@mapNotNull null
            Option(olds, news, olds.minOf(::depth) + news.minOf(::depth))
        }.sortedWith(compareBy({ it.depth }, { it.olds.first().file }, { it.olds.first().index }))
        val pairs = mutableListOf<Pair>()
        for (option in options) {
            if (option.olds.any(::ancestorPaired) || option.news.any(::ancestorPaired)) continue
            val found = if (option.olds.size == 1 && option.news.size == 1) {
                val old = option.olds.single()
                val new = option.news.single()
                if (!fits(old, new)) continue
                listOf(Pair(old.file, old.index, new.file, new.index, kind(old.candidate, new.candidate)))
            } else if (option.news.size == 1) {
                // relationships/14 R4, R6: every copy must be pulled up into the same class, or none is linked.
                val new = option.news.single()
                if (!option.olds.all { fits(it, new) && pullsUp(it.candidate, new.candidate) }) continue
                option.olds.map { Pair(it.file, it.index, new.file, new.index, MoveKind.PULL_UP) }
            } else {
                // relationships/14 R5, R6: every copy must be pushed down from the same class, or none is linked.
                val old = option.olds.single()
                if (!option.news.all { fits(old, it) && pushesDown(old.candidate, it.candidate) }) continue
                option.news.map { Pair(old.file, old.index, it.file, it.index, MoveKind.PUSH_DOWN) }
            }
            for (pair in found) {
                paired += (pair.removedFile.toLong() shl 32) or pair.removedIndex.toLong()
                paired += (pair.addedFile.toLong() shl 32) or pair.addedIndex.toLong()
            }
            pairs += found
        }
        return pairs.sortedWith(compareBy({ it.removedFile }, { it.removedIndex }, { it.addedFile }, { it.addedIndex }))
    }

    /** A cross-file extraction: the source's file and index, the target's, and the old-side range of the extracted code. */
    data class Extraction(val sourceFile: Int, val sourceIndex: Int, val targetFile: Int, val targetIndex: Int, val origin: TextRange)

    /** The work one change set's extraction matching may do. */
    const val MAX_EXTRACTION_WORK = CrossFileTiling.MAX_WORK

    /**
     * The cross-file extractions among the candidates of each file of a change set (relationships/10 R3 to R7), given
     * its cross-file moves [pairs]. A target links to the one source in another file that holds the largest share of its
     * body; a tie links none. Over the work limit, none is found.
     */
    fun matchExtractions(
        files: List<List<MoveCandidate>?>,
        pairs: List<Pair> = match(files),
        cancellation: Cancellation = Cancellation.NONE,
        maxWork: Long = MAX_EXTRACTION_WORK,
    ): List<Extraction> {
        val moved = HashSet<Long>()
        fun key(file: Int, index: Int) = (file.toLong() shl 32) or index.toLong()
        for (pair in pairs) {
            moved += key(pair.removedFile, pair.removedIndex)
            moved += key(pair.addedFile, pair.addedIndex)
        }
        // R7: an end of a cross-file move, or a declaration inside one, is not a target.
        fun inMove(file: Int, index: Int): Boolean {
            var at = index
            while (at >= 0) {
                if (key(file, at) in moved) return true
                at = files[file]!![at].parent
            }
            return false
        }
        class Source(val file: Int, val index: Int, val candidate: MoveCandidate, val removedKeys: Set<Int>)
        val sources = files.flatMapIndexed { file, list ->
            list.orEmpty().mapIndexedNotNull { index, it ->
                if (!it.changed) return@mapIndexedNotNull null
                val keys = it.sequence!!
                val removed = it.removedTokens!!
                Source(file, index, it, keys.indices.filter { k -> removed[k] }.mapTo(HashSet()) { k -> keys[k] })
            }
        }
        if (sources.isEmpty()) return emptyList()
        val budget = CrossFileTiling.Budget(maxWork) { cancellation.checkCanceled() }
        val found = mutableListOf<Extraction>()
        try {
            files.forEachIndexed { file, list ->
                list.orEmpty().forEachIndexed { index, target ->
                    val body = target.sequence
                    if (target.removed || body == null || body.size < CrossFileTiling.MIN_TOKENS) return@forEachIndexed
                    if (target.extractedInFile || inMove(file, index)) return@forEachIndexed
                    var best: kotlin.Pair<Source, CrossFileTiling.Tiling>? = null
                    var tie = false
                    for (source in sources) {
                        if (source.file == file) continue
                        // Cheap check first: enough of the body's tokens must be among the source's removed ones.
                        budget.spend(body.size.toLong())
                        if (body.count { it in source.removedKeys } < CrossFileTiling.MIN_SHARE * body.size) continue
                        val tiling = CrossFileTiling.tile(body, source.candidate.sequence!!, source.candidate.removedTokens!!, budget) ?: continue
                        val current = best?.second?.covered
                        when {
                            current == null || tiling.covered > current -> { best = source to tiling; tie = false }
                            tiling.covered == current -> tie = true
                        }
                    }
                    // R6: two sources with the same largest share leave the target unlinked.
                    val (source, tiling) = best ?: return@forEachIndexed
                    if (tie) return@forEachIndexed
                    val origin = TextRange(source.candidate.starts!![tiling.first], source.candidate.ends!![tiling.last - 1])
                    found += Extraction(source.file, source.index, file, index, origin)
                }
            }
        } catch (e: CrossFileTiling.OverBudget) {
            return emptyList()
        }
        return found
    }

    /** The links of file [file], by the side and range of the declaration they belong to, in the order they were found. */
    fun linksOf(
        file: Int,
        files: List<CrossFileFile>,
        candidates: List<List<MoveCandidate>?>,
        pairs: List<Pair>,
        extractions: List<Extraction> = emptyList(),
        cancellation: Cancellation = Cancellation.NONE,
    ): Map<End, List<CrossFileLink>> {
        val links = LinkedHashMap<End, MutableList<CrossFileLink>>()
        fun add(link: CrossFileLink) {
            links.getOrPut(End(link.removed, link.own.range), ::mutableListOf) += link
        }
        for (pair in pairs) {
            if (pair.removedFile != file && pair.addedFile != file) continue
            val old = candidates[pair.removedFile]!![pair.removedIndex]
            val new = candidates[pair.addedFile]!![pair.addedIndex]
            val edits = edits(old.order, new.order, cancellation)
            if (pair.removedFile == file) {
                add(CrossFileLink(true, old, file, new, pair.addedFile, files, nameOf(pair.addedFile, files), edits = edits, moveKind = pair.kind))
            }
            if (pair.addedFile == file) {
                add(CrossFileLink(false, new, file, old, pair.removedFile, files, nameOf(pair.removedFile, files), edits = edits, moveKind = pair.kind))
            }
        }
        for (extraction in extractions) {
            val source = candidates[extraction.sourceFile]!![extraction.sourceIndex]
            val target = candidates[extraction.targetFile]!![extraction.targetIndex]
            if (extraction.sourceFile == file) {
                add(
                    CrossFileLink(
                        true, source, file, target, extraction.targetFile, files, nameOf(extraction.targetFile, files),
                        CrossFileKind.EXTRACT, extraction.origin,
                    ),
                )
            }
            if (extraction.targetFile == file) {
                add(
                    CrossFileLink(
                        false, target, file, source, extraction.sourceFile, files, nameOf(extraction.sourceFile, files),
                        CrossFileKind.EXTRACT, extraction.origin,
                    ),
                )
            }
        }
        return links
    }

    /**
     * One link for each pair and extraction, from its removed end, without edits counted: the comparisons of
     * "Compare Moved Code" (relationships/12 R1, R9), in the chain's order (R10).
     */
    fun chainLinks(
        files: List<CrossFileFile>,
        candidates: List<List<MoveCandidate>?>,
        pairs: List<Pair>,
        extractions: List<Extraction>,
    ): List<CrossFileLink> {
        val links = mutableListOf<CrossFileLink>()
        for (pair in pairs) {
            val old = candidates[pair.removedFile]!![pair.removedIndex]
            val new = candidates[pair.addedFile]!![pair.addedIndex]
            // The chain shows no notes, so a move's edits are not counted here.
            links += CrossFileLink(true, old, pair.removedFile, new, pair.addedFile, files, nameOf(pair.addedFile, files), moveKind = pair.kind)
        }
        for (extraction in extractions) {
            val source = candidates[extraction.sourceFile]!![extraction.sourceIndex]
            val target = candidates[extraction.targetFile]!![extraction.targetIndex]
            links += CrossFileLink(
                true, source, extraction.sourceFile, target, extraction.targetFile, files, nameOf(extraction.targetFile, files),
                CrossFileKind.EXTRACT, extraction.origin,
            )
        }
        return links.sortedWith(MovedCodeChain.ORDER)
    }

    /** The links of every file of the set, matched once. */
    fun links(
        files: List<CrossFileFile>,
        candidates: List<List<MoveCandidate>?>,
        cancellation: Cancellation = Cancellation.NONE,
    ): List<Map<End, List<CrossFileLink>>> {
        val pairs = match(candidates)
        val extractions = matchExtractions(candidates, pairs, cancellation)
        return files.indices.map { linksOf(it, files, candidates, pairs, extractions, cancellation) }
    }

    /** The file's name, or its path when another file of the set has the same name (R12). */
    fun nameOf(file: Int, files: List<CrossFileFile>): String {
        val name = files[file].name
        return if (files.count { it.name == name } > 1) files[file].path else name
    }

    /**
     * Which end of a declaration a link belongs to: the old range of a removed declaration or an extraction source, or the
     * new range of an added one.
     */
    data class End(val removed: Boolean, val range: TextRange)

    /** The end of [item]'s declaration, or null when it is not a removed or added declaration row. */
    fun endOf(item: OutlineItem): End? {
        if (item.kind != ItemKind.CHANGE) return null
        val node = item.node ?: return null
        return when (node.presence) {
            Presence.REMOVED, Presence.MATCHED -> node.oldRange?.let { End(true, it) }
            Presence.ADDED -> node.newRange?.let { End(false, it) }
            else -> null
        }
    }

    /** [items] with each linked row's note and link added; the rows and labels are otherwise unchanged (R10, R11, R23). */
    fun annotate(items: List<OutlineItem>, links: Map<End, List<CrossFileLink>>): List<OutlineItem> {
        if (links.isEmpty()) return items
        fun visit(level: List<OutlineItem>): List<OutlineItem> = level.map { item ->
            val children = visit(item.children)
            val link = endOf(item)?.let(links::get)?.takeIf { it.isNotEmpty() }
            when {
                link != null -> item.withCrossFileLinks(link, children)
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
                val links = item.crossFileLinks
                if (links.isNotEmpty()) {
                    val first = links.first()
                    val rows = links.map { link ->
                        val kind = if (link.kind == CrossFileKind.EXTRACT) RelationshipKind.EXTRACT else RelationshipKind.MOVE
                        RelationshipRow(link.note, OutlinePath.of(path), setOf(kind), link)
                    }
                    extra += if (first.removed) RelationshipTarget(first.own.range, null, rows) else RelationshipTarget(null, first.own.range, rows)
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
