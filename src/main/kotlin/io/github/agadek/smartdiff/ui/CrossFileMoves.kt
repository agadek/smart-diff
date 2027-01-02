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
    /** The index of [owner]'s row in its file's [CrossFileType] list, or -1 (relationships/15, Matching). */
    val ownerType: Int = -1,
)

/** A method or function directly inside a [CrossFileType], on one side: its subject and its range there. */
class TypeMember(val subject: Subject.Declaration, val range: TextRange)

/**
 * A class, interface, trait, object, enum or record row of one file's container tree, whatever its presence
 * (relationships/15, Types): its subject, its range and supertypes on each side (relationships/14 R1), and the methods and
 * functions directly inside it on each side. [candidate] is its index among the file's candidates when it is one, or -1.
 */
class CrossFileType(
    val subject: Subject.Declaration,
    val presence: Presence,
    val oldRange: TextRange?,
    val newRange: TextRange?,
    val path: OutlinePath,
    val oldSupertypes: List<String>?,
    val newSupertypes: List<String>?,
    val oldMethods: List<TypeMember>,
    val newMethods: List<TypeMember>,
    /** Its names on the old and new side, which differ for a renamed class (relationships/14 R14). */
    val names: List<String>,
    val candidate: Int = -1,
)

/** One file of a change set: its name, how a note names it, and the change it shows (an opaque handle for the UI). */
class CrossFileFile(val name: String, val path: String, val change: Any? = null)

/**
 * What a [CrossFileLink] links: a declaration moved to another file, code extracted into one, or a class, superclass or
 * interface extracted from classes of other files (relationships/15), whose [noun] its notes use.
 */
enum class CrossFileKind(val noun: String? = null) {
    MOVE, EXTRACT, EXTRACTED_CLASS("class"), EXTRACTED_SUPERCLASS("superclass"), EXTRACTED_INTERFACE("interface");

    val isExtractedType: Boolean get() = noun != null
}

/** One source of an extracted group: a type row of [file], named in notes by [name] (relationships/15 R6). */
class GroupSource(val file: Int, val type: CrossFileType) {
    val name: String get() = type.subject.name
}

/** The old code of one member an extracted group took from [source] in [file] (relationships/15 R11 to R13). */
class GroupMember(val file: Int, val source: CrossFileType, val range: TextRange)

/** What a group's link knows of the whole group: its sources in file order and its members in the popup's order. */
class GroupLinks(val sources: List<GroupSource>, val members: List<GroupMember>)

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
    /** For an extracted group: its sources and members (relationships/15). */
    val group: GroupLinks? = null,
    /** A copy of a group target's link for one of its sources, listed to choose from before Go to (relationships/15 R10). */
    val choice: Boolean = false,
) {
    /**
     * `moved unchanged to OrderRepository.java` and `moved with 2 edits from OrderService.java` (relationships/09 R10,
     * R11, relationships/11 R1 to R3), with `pulled up` or `pushed down` for those kinds (relationships/14 R7);
     * `code extracted to costFor in PriceCalculator.java` and `extracted from summary in OrderService.java`
     * (relationships/10 R8, R9).
     */
    val note: String get() = when {
        kind == CrossFileKind.MOVE -> moveKind.verb + " " + CrossFileMoves.editsText(edits) + (if (removed) "to " else "from ") + otherName
        kind == CrossFileKind.EXTRACT ->
            if (removed) "code extracted to ${other.subject.name} in $otherName" else "extracted from ${other.subject.name} in $otherName"
        // relationships/15 R5 to R8: `extracted superclass from UserService, UserAudit` and
        // `superclass extracted to UserBase in UserBase.java`.
        removed -> "${kind.noun} extracted to ${other.subject.name} in $otherName"
        else -> "extracted ${kind.noun} from " + CrossFileMoves.sourceNames(group?.sources.orEmpty().map { it.name })
    }

    /** What a list to choose a link from shows: the note, or for a group's source `UserService in UserService.java`. */
    val label: String get() = if (choice) "${other.subject.name} in $otherName" else note

    /**
     * The links Go to chooses from: one per source of a group's target, each leading to that source (relationships/15
     * R10), or this link alone.
     */
    fun choices(): List<CrossFileLink> {
        val sources = group?.sources.orEmpty()
        if (removed || !kind.isExtractedType || sources.size < 2) return listOf(this)
        return sources.map { source ->
            CrossFileLink(
                false, own, ownFile, CrossFileMoves.typeCandidate(source.type), source.file, files,
                CrossFileMoves.nameOf(source.file, files), kind, group = group, choice = true,
            )
        }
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

    /** A file's removed and added declarations, and the names of its type rows for relationships/14 R14. */
    class FileCandidates(val candidates: List<MoveCandidate>, val types: List<CrossFileType>)

    /** The names of [types] on either side, for relationships/14 R14. */
    fun namesOf(types: List<CrossFileType>): Set<String> = types.flatMapTo(HashSet()) { it.names }

    /**
     * The removed and added declarations among [items], in row order, with their tokens read from [oldText] and
     * [newText]. Only declaration rows of the container tree count; groups are passed through.
     */
    fun candidates(items: List<OutlineItem>, oldText: CharSequence, newText: CharSequence): List<MoveCandidate> =
        scan(items, oldText, newText).candidates

    /**
     * [candidates], and in the same walk every class, interface, trait, object, enum and record row: what a file gives
     * relationships/14 R14 and relationships/15, whether or not it has candidates.
     */
    fun scan(items: List<OutlineItem>, oldText: CharSequence, newText: CharSequence): FileCandidates {
        val found = mutableListOf<MoveCandidate>()
        val types = mutableListOf<CrossFileType>()
        fun visit(level: List<OutlineItem>, above: List<OutlineItem>, parent: Int, ownerType: Int) {
            for (item in level) {
                val path = above + item
                var childParent = parent
                val node = item.node
                val subject = node?.subject as? Subject.Declaration
                val type = typeOf(item)
                val before = found.size
                if (item.kind == ItemKind.CHANGE && node != null && subject != null && node.presence == Presence.MATCHED) {
                    source(node, subject, oldText, OutlinePath.of(path), parent, above)?.let { found += it }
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
                        val owner = ownerOf(removed, above)
                        @Suppress("DEPRECATION")
                        found += MoveCandidate(
                            removed, subject, range, OutlinePath.of(path), order.copyOf().also { it.sort() }, parent,
                            sequence = body?.let { ordered(text, it).keys },
                            extractedInFile = node.extractedFrom.isNotEmpty(),
                            order = order,
                            owner = owner?.name,
                            ownerSupertypes = owner?.supertypes.orEmpty(),
                            ownerType = if (owner != null) ownerType else -1,
                        )
                        childParent = found.lastIndex
                    }
                }
                var childOwner = ownerType
                if (type != null) {
                    // An added type that is a candidate keeps its index, for relationships/15 R4.
                    val candidate = if (found.size > before && !found.last().changed) found.lastIndex else -1
                    types += type.toCrossFileType(OutlinePath.of(path), candidate)
                    childOwner = types.lastIndex
                }
                visit(item.children, path, childParent, childOwner)
            }
        }
        visit(items, emptyList(), -1, -1)
        return FileCandidates(found, types)
    }

    /** The kinds of a type row whose supertypes a pull up or a push down compares (relationships/14, Candidates). */
    private val TYPE_KINDS = setOf(
        DeclarationKind.CLASS, DeclarationKind.INTERFACE, DeclarationKind.TRAIT,
        DeclarationKind.OBJECT, DeclarationKind.ENUM, DeclarationKind.RECORD,
    )

    /** A type row: its node, and its names on the old and new side, which differ for a renamed class. */
    private class TypeRow(val node: ChangeNode, val subject: Subject.Declaration, val oldName: String) {
        val name: String get() = subject.name
        val names: List<String> get() = listOf(name, oldName).distinct()

        fun toCrossFileType(path: OutlinePath, candidate: Int = -1): CrossFileType {
            fun members(old: Boolean) = node.children.mapNotNull { child ->
                val member = (child.subject as? Subject.Declaration)?.takeIf { it.kind in TARGET_KINDS } ?: return@mapNotNull null
                (if (old) child.oldRange else child.newRange)?.let { TypeMember(member, it) }
            }
            return CrossFileType(
                subject, node.presence, node.oldRange, node.newRange, path, node.oldSupertypes, node.newSupertypes,
                members(old = true), members(old = false), names, candidate,
            )
        }
    }

    /** [item] as a type row, or null when it is not one. */
    @Suppress("DEPRECATION")
    private fun typeOf(item: OutlineItem): TypeRow? {
        val node = item.node ?: return null
        val subject = (node.subject as? Subject.Declaration)?.takeIf { item.kind == ItemKind.CHANGE && it.kind in TYPE_KINDS } ?: return null
        return TypeRow(node, subject, (node.renamedFrom as? Subject.Declaration)?.name ?: subject.name)
    }

    /** A candidate's owner: its type row's name on the candidate's side, and that row's supertypes. */
    private class Owner(val name: String, val supertypes: List<String>)

    /**
     * The owner of a removed or added candidate below the rows [above]: the nearest type row, named on the candidate's
     * side, with its supertypes, both sides' for a removed candidate and the new side's for an added one. Null when
     * there is no such row or its supertypes are not recorded, so the candidate only ever moves (relationships/14 R10).
     */
    private fun ownerOf(removed: Boolean, above: List<OutlineItem>): Owner? {
        val row = above.asReversed().firstNotNullOfOrNull(::typeOf) ?: return null
        val old = row.node.oldSupertypes
        val new = row.node.newSupertypes
        if (!removed) return new?.let { Owner(row.name, it) }
        if (old == null && new == null) return null
        return Owner(row.oldName, (old.orEmpty() + new.orEmpty()).distinct())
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
        above: List<OutlineItem>,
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
        val owner = ownerOf(true, above)
        return MoveCandidate(
            true, subject, range, path, IntArray(0), parent,
            changed = true, sequence = tokens.keys, starts = tokens.starts, ends = tokens.ends, removedTokens = removed,
            owner = owner?.name, ownerSupertypes = owner?.supertypes.orEmpty(),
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

    /**
     * Whether a row's [links] hold a move and every move among them is unchanged, so an end with several links, such as
     * a method pulled up from two subclasses, reads as moved only when no copy was edited (relationships/11 R1,
     * relationships/14 R8).
     */
    fun unchangedMove(links: List<CrossFileLink>): Boolean {
        val moves = links.filter { it.kind == CrossFileKind.MOVE }
        return moves.isNotEmpty() && moves.all { it.edits == 0 }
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
     * class it is removed from, gives one pair per copy (R4 to R6). [types] holds each file's [FileCandidates.types], in the order of
     * [files], for R14; without them a pair is never a pull up or a push down.
     */
    fun match(files: List<List<MoveCandidate>?>, types: List<List<CrossFileType>> = emptyList()): List<Pair> {
        class Ref(val file: Int, val index: Int, val candidate: MoveCandidate)
        val all = files.flatMapIndexed { file, list -> list.orEmpty().mapIndexed { index, it -> Ref(file, index, it) } }
        val removed = all.filter { it.candidate.removed && !it.candidate.changed }.groupBy { it.candidate.subject }
        val added = all.filter { !it.candidate.removed }.groupBy { it.candidate.subject }
        // relationships/14 R14: a type name that rows of two or more files have does not say which class it is, and a
        // name no file has a row of is not known at all.
        val typeFiles = HashMap<String, Int>()
        types.forEach { file -> namesOf(file).forEach { typeFiles.merge(it, 1, Int::plus) } }
        fun sure(name: String) = typeFiles[name] == 1
        // R2 with (removed, added), R3 with (added, removed): the first's class names the second's class as a supertype.
        fun extends(sub: MoveCandidate, sup: MoveCandidate): Boolean {
            val name = sup.owner ?: return false
            return sub.owner != null && name in sub.ownerSupertypes && sure(name)
        }
        fun kind(old: MoveCandidate, new: MoveCandidate): MoveKind = when {
            extends(old, new) -> MoveKind.PULL_UP
            extends(new, old) -> MoveKind.PUSH_DOWN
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
            Option(olds, news, olds.minOf(::depth) + news.minOf(::depth))
        }.sortedWith(compareBy({ it.depth }, { it.olds.first().file }, { it.olds.first().index }))
        val pairs = mutableListOf<Pair>()
        for (option in options) {
            if (option.olds.any(::ancestorPaired) || option.news.any(::ancestorPaired)) continue
            // relationships/14 R4 to R6: several copies must all be pulled up into one class, or all pushed down from
            // one, or none is linked; a single pair may be of any kind.
            val required = when {
                option.olds.size > 1 -> MoveKind.PULL_UP
                option.news.size > 1 -> MoveKind.PUSH_DOWN
                else -> null
            }
            val found = option.olds.flatMap { old -> option.news.map { new -> old to new } }
            if (!found.all { (old, new) -> fits(old, new) && (required == null || kind(old.candidate, new.candidate) == required) }) continue
            for ((old, new) in found) {
                paired += key(old)
                paired += key(new)
                pairs += Pair(old.file, old.index, new.file, new.index, required ?: kind(old.candidate, new.candidate))
            }
        }
        return pairs.sortedWith(compareBy({ it.removedFile }, { it.removedIndex }, { it.addedFile }, { it.addedIndex }))
    }

    /** The ends of [pairs], to tell an end of a pair or a declaration inside one (relationships/10 R7, relationships/15 R4). */
    private class PairEnds(private val files: List<List<MoveCandidate>?>, pairs: List<Pair>) {
        private val ends = pairs.flatMapTo(HashSet()) { listOf(it.removedFile to it.removedIndex, it.addedFile to it.addedIndex) }

        fun inPair(file: Int, index: Int): Boolean =
            generateSequence(index.takeIf { it >= 0 }) { files[file]!![it].parent.takeIf { p -> p >= 0 } }.any { (file to it) in ends }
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
        // R7: an end of a cross-file move, or a declaration inside one, is not a target.
        val moved = PairEnds(files, pairs)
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
                    if (target.extractedInFile || moved.inPair(file, index)) return@forEachIndexed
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
        groups: List<Group> = emptyList(),
        types: List<List<CrossFileType>> = emptyList(),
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
        // relationships/15 R5, R7: one link on the target's row and one on each source's, after the members' links.
        for (group in groups) {
            if (group.targetFile != file && group.sources.none { it.file == file }) continue
            val target = candidates[group.targetFile]!![group.targetIndex]
            val sources = group.sources.map { GroupSource(it.file, types[it.file][it.index]) }
            val targetType = types[group.targetFile].first { it.candidate == group.targetIndex }
            val view = GroupLinks(sources, groupMembers(group, candidates, sources, targetType, types))
            val first = sources.first()
            if (group.targetFile == file) {
                add(CrossFileLink(false, target, file, typeCandidate(first.type), first.file, files, nameOf(first.file, files), group.kind, group = view))
            }
            for (source in sources) {
                if (source.file != file) continue
                val own = typeCandidate(source.type)
                add(CrossFileLink(true, own, file, target, group.targetFile, files, nameOf(group.targetFile, files), group.kind, group = view))
            }
        }
        return links
    }

    // --- relationships/15: extracted groups ----------------------------------------------------------------------

    /** A type row of a change set: its file and its index in that file's [CrossFileType] list. */
    data class TypeRef(val file: Int, val index: Int)

    /**
     * An extracted class, superclass or interface: the added type at [targetIndex] of [targetFile]'s candidates, its
     * sources in file order, and the pairs that gave it members, in the order of their added ends in the new type and,
     * for copies of one member, in file order (relationships/15, Matching).
     */
    data class Group(val kind: CrossFileKind, val targetFile: Int, val targetIndex: Int, val sources: List<TypeRef>, val members: List<Pair>)

    /** The source names of a group's note: at most 3, then `+N more` (relationships/15 R6). */
    internal fun sourceNames(names: List<String>): String =
        names.take(3).joinToString(", ") + if (names.size > 3) " +${names.size - 3} more" else ""

    /** [type] as the end of a link: its subject, its old range when it is still there, else its new one, and its row. */
    internal fun typeCandidate(type: CrossFileType): MoveCandidate {
        val removed = type.oldRange != null
        return MoveCandidate(removed, type.subject, (type.oldRange ?: type.newRange)!!, type.path, IntArray(0), -1)
    }

    /** The kinds a group's source can have (relationships/15 R1 to R3). */
    private val CLASS_KINDS = setOf(DeclarationKind.CLASS, DeclarationKind.OBJECT)
    private val IMPLEMENTER_KINDS = setOf(DeclarationKind.CLASS, DeclarationKind.OBJECT, DeclarationKind.ENUM, DeclarationKind.RECORD)
    private val INTERFACE_KINDS = setOf(DeclarationKind.INTERFACE, DeclarationKind.TRAIT)

    /**
     * The extracted groups of a change set, after its [pairs] (relationships/15 R1 to R4, R16): an added class that
     * receives pull ups, an added class or object that receives two or more moves from types still there, and an added
     * interface or trait that classes of other files now name as a supertype and already had the methods of.
     */
    fun matchGroups(
        files: List<CrossFileFile>,
        candidates: List<List<MoveCandidate>?>,
        types: List<List<CrossFileType>>,
        pairs: List<Pair>,
    ): List<Group> {
        if (types.isEmpty()) return emptyList()
        // R4: an end of a pair, or a declaration inside one, is never a group.
        val paired = PairEnds(candidates, pairs)
        val order = compareBy<TypeRef> { files[it.file].path }
        fun ownerOf(file: Int, index: Int): TypeRef? = candidates[file]!![index].ownerType.takeIf { it >= 0 }?.let { TypeRef(file, it) }
        fun type(ref: TypeRef) = types[ref.file][ref.index]
        // R16: a pair counts only when its removed end's owner records supertypes and may be a source, so every member
        // of a group has its source.
        fun eligible(pair: Pair, kinds: Set<DeclarationKind>, stillThere: Boolean): Boolean {
            val source = ownerOf(pair.removedFile, pair.removedIndex)?.let(::type) ?: return false
            return source.oldSupertypes != null && source.subject.kind in kinds && (!stillThere || source.presence == Presence.MATCHED)
        }
        fun membersOf(found: List<Pair>) = found.sortedWith(
            compareBy<Pair>({ candidates[it.addedFile]!![it.addedIndex].range.start }, { files[it.removedFile].path }),
        )
        fun sourcesOf(found: List<Pair>) = found.mapNotNull { ownerOf(it.removedFile, it.removedIndex) }.distinct().sortedWith(order)
        val received = pairs.groupBy { ownerOf(it.addedFile, it.addedIndex) }
        val groups = mutableListOf<Group>()
        types.forEachIndexed { file, list ->
            list.forEachIndexed { index, target ->
                if (target.presence != Presence.ADDED || target.candidate < 0 || target.newSupertypes == null) return@forEachIndexed
                if (paired.inPair(file, target.candidate)) return@forEachIndexed
                val into = received[TypeRef(file, index)].orEmpty()
                val pullUps = into.filter { it.kind == MoveKind.PULL_UP && eligible(it, CLASS_KINDS, stillThere = false) }
                val moves = into.filter { it.kind == MoveKind.MOVE && eligible(it, TYPE_KINDS, stillThere = true) }
                when {
                    // R1: an added interface or trait that receives pull ups makes no group.
                    target.subject.kind == DeclarationKind.CLASS && pullUps.isNotEmpty() ->
                        groups += Group(CrossFileKind.EXTRACTED_SUPERCLASS, file, target.candidate, sourcesOf(pullUps), membersOf(pullUps))
                    // R2: two members, not two pairs; one moved member into a new class stays a plain move.
                    target.subject.kind in CLASS_KINDS && moves.map { it.addedIndex }.distinct().size >= 2 ->
                        groups += Group(CrossFileKind.EXTRACTED_CLASS, file, target.candidate, sourcesOf(moves), membersOf(moves))
                    target.subject.kind in INTERFACE_KINDS && target.newMethods.isNotEmpty() -> {
                        val sources = interfaceSources(file, target, types).sortedWith(order)
                        if (sources.isNotEmpty()) groups += Group(CrossFileKind.EXTRACTED_INTERFACE, file, target.candidate, sources, emptyList())
                    }
                }
            }
        }
        return groups
    }

    /** Whether [a] and [b] are the same method: of the same name and signature (relationships/15 R3). */
    private fun sameMethod(a: TypeMember, b: TypeMember) = a.subject.name == b.subject.name && a.subject.signature == b.subject.signature

    /**
     * R3: the matched classes, objects, enums and records of other files that name [target] as a supertype on the new
     * side only and have each method it declares, by name and signature, on both sides. As relationships/14 R14, a name
     * that type rows of two or more files declare does not say which type it is, so it has no sources.
     */
    private fun interfaceSources(file: Int, target: CrossFileType, types: List<List<CrossFileType>>): List<TypeRef> {
        if (types.count { target.subject.name in namesOf(it) } > 1) return emptyList()
        return types.flatMapIndexed { other, list ->
            if (other == file) return@flatMapIndexed emptyList()
            list.mapIndexedNotNull { index, type ->
                val old = type.oldSupertypes ?: return@mapIndexedNotNull null
                val new = type.newSupertypes ?: return@mapIndexedNotNull null
                if (type.presence != Presence.MATCHED || type.subject.kind !in IMPLEMENTER_KINDS) return@mapIndexedNotNull null
                if (target.subject.name !in new || target.subject.name in old) return@mapIndexedNotNull null
                val has = target.newMethods.all { declared -> type.oldMethods.any { sameMethod(it, declared) } && type.newMethods.any { sameMethod(it, declared) } }
                if (has) TypeRef(other, index) else null
            }
        }
    }

    /**
     * The old code a group's popup stacks, from the sources' files (relationships/15 R11, R12): each member pair's removed
     * end in the group's member order, or for an interface, the methods of each source that it declares, in its order.
     */
    private fun groupMembers(group: Group, candidates: List<List<MoveCandidate>?>, sources: List<GroupSource>, target: CrossFileType, types: List<List<CrossFileType>>): List<GroupMember> {
        if (group.kind != CrossFileKind.EXTRACTED_INTERFACE) {
            return group.members.map { pair ->
                val removed = candidates[pair.removedFile]!![pair.removedIndex]
                GroupMember(pair.removedFile, types[pair.removedFile][removed.ownerType], removed.range)
            }
        }
        // The interface's methods, in its order, as each source had them on the old side.
        return sources.flatMap { source ->
            target.newMethods.mapNotNull { declared ->
                source.type.oldMethods.firstOrNull { sameMethod(it, declared) }?.let { GroupMember(source.file, source.type, it.range) }
            }
        }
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
        types: List<List<CrossFileType>> = emptyList(),
        cancellation: Cancellation = Cancellation.NONE,
    ): List<Map<End, List<CrossFileLink>>> {
        val matches = matchAll(files, candidates, types, cancellation)
        return files.indices.map { matches.linksOf(it, cancellation) }
    }

    /** Everything one change set's matching finds: its pairs, extractions and groups (relationships/09, 10, 14, 15). */
    class Matches(
        val files: List<CrossFileFile>,
        val candidates: List<List<MoveCandidate>?>,
        val types: List<List<CrossFileType>>,
        val pairs: List<Pair>,
        val extractions: List<Extraction>,
        val groups: List<Group>,
    ) {
        /** The links of [file], as [CrossFileMoves.linksOf] gives them. */
        fun linksOf(file: Int, cancellation: Cancellation = Cancellation.NONE): Map<End, List<CrossFileLink>> =
            linksOf(file, files, candidates, pairs, extractions, cancellation, groups, types)

        /** The "Compare Moved Code" chain of the set (relationships/12 R1). */
        fun chainLinks(): List<CrossFileLink> = chainLinks(files, candidates, pairs, extractions)
    }

    /** Matches the pairs, then the extractions and groups that follow from them, of one change set. */
    fun matchAll(
        files: List<CrossFileFile>,
        candidates: List<List<MoveCandidate>?>,
        types: List<List<CrossFileType>>,
        cancellation: Cancellation = Cancellation.NONE,
    ): Matches {
        val pairs = match(candidates, types)
        val extractions = matchExtractions(candidates, pairs, cancellation)
        return Matches(files, candidates, types, pairs, extractions, matchGroups(files, candidates, types, pairs))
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
