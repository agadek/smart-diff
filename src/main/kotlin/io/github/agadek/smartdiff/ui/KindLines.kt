package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.TextRange
import java.util.BitSet

/**
 * The kind of a change of the SMART Diff viewer, whose color it is drawn in (outline/41 R4 to R7). [quiet] kinds are the
 * "can skim" family; among them, a higher [rank] wins (R4). [label] is the outline label that names the kind (R27).
 */
enum class ChangeKind(val label: String, val quiet: Boolean, val rank: Int) {
    ADDED("added", false, 0),
    REMOVED("removed", false, 0),
    CHANGED("changed", false, 0),
    MOVED("moved", true, 5),
    COMMENT_ONLY("comment-only", true, 2),
    REWRITE_ONLY("rewrite-only", true, 3),
    FORMATTING_ONLY("formatting-only", true, 1),
    USAGES_RENAMED("usages renamed", true, 4),
    ;

    companion object {
        /** The quiet kind of [rank], or null. */
        fun quietOf(rank: Int): ChangeKind? = entries.firstOrNull { it.quiet && it.rank == rank }
    }
}

/**
 * The change kind whose color this label has (outline/51 R1), as the lines of a row with it have (outline/41 R4, R6): a
 * rename candidate needs reading, so it counts as changed. Null for a label that says no kind is known.
 */
internal val Tag.changeKind: ChangeKind?
    get() = when (this) {
        Tag.ADDED -> ChangeKind.ADDED
        Tag.REMOVED -> ChangeKind.REMOVED
        Tag.CHANGED, Tag.SIGNATURE_CHANGED, Tag.RENAME_CANDIDATE -> ChangeKind.CHANGED
        Tag.MOVED -> ChangeKind.MOVED
        Tag.USAGES_RENAMED, Tag.RENAMED -> ChangeKind.USAGES_RENAMED
        Tag.REWRITE_ONLY -> ChangeKind.REWRITE_ONLY
        Tag.COMMENT_ONLY -> ChangeKind.COMMENT_ONLY
        Tag.FORMATTING_ONLY -> ChangeKind.FORMATTING_ONLY
        Tag.UNCERTAIN, Tag.UNANALYZED -> null
    }

/**
 * The line kind of every line of each side, from the container tree without the filter, for the SMART Diff viewer to
 * color each change by its kind (outline/41 R4 to R8). A line's byte is [MUST_READ], [UNKNOWN], [EDITED] or the [ChangeKind.rank]
 * of a quiet kind; blank lines are kept apart, because a change is judged by its other lines when it has any (R5).
 */
class KindLines private constructor(
    private val old: ByteArray,
    private val new: ByteArray,
    private val oldBlank: BitSet,
    private val newBlank: BitSet,
    private val enabled: Boolean,
) {

    val isEmpty: Boolean get() = !enabled

    /**
     * The kind of a change spanning lines `[oldStart, oldEnd)` and `[newStart, newEnd)`, or null for the diff's own
     * colors: with [NONE], when a judged line was edited since the last result (R24), or when a judged line is unknown
     * and none is must-read (R5 to R7).
     */
    fun kindOf(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int): ChangeKind? {
        if (!enabled) return null
        val judgeBlank = !hasOther(oldBlank, oldStart, oldEnd) && !hasOther(newBlank, newStart, newEnd)
        var mustRead = false
        var unknown = false
        var edited = false
        var best = 0
        fun judge(lines: ByteArray, blank: BitSet, start: Int, end: Int) {
            for (line in start until end) {
                if (blank[line] != judgeBlank) continue
                when (val kind = lines.getOrElse(line) { MUST_READ }) {
                    MUST_READ -> mustRead = true
                    UNKNOWN -> unknown = true
                    EDITED -> edited = true
                    else -> if (kind > best) best = kind.toInt()
                }
            }
        }
        judge(old, oldBlank, oldStart, oldEnd)
        judge(new, newBlank, newStart, newEnd)
        return when {
            edited -> null
            mustRead -> when {
                newEnd <= newStart -> ChangeKind.REMOVED
                oldEnd <= oldStart -> ChangeKind.ADDED
                else -> ChangeKind.CHANGED
            }
            unknown -> null
            else -> ChangeKind.quietOf(best)
        }
    }

    /**
     * These kinds after an edit of one side that replaced lines `[startLine, oldEndLine)` with `[startLine, newEndLine)`:
     * the edited lines are [EDITED], so the changes on them show the diff's own colors until the next result, and the
     * lines after them move with the edit, keeping their kinds (R24).
     */
    fun edited(newSide: Boolean, startLine: Int, oldEndLine: Int, newEndLine: Int): KindLines {
        if (!enabled) return this
        val lines = if (newSide) new else old
        val blank = if (newSide) newBlank else oldBlank
        val start = startLine.coerceAtLeast(0)
        val oldEnd = oldEndLine.coerceAtLeast(start)
        val newEnd = newEndLine.coerceAtLeast(start)
        val shift = newEnd - oldEnd
        val size = maxOf(lines.size + shift, newEnd, 0)
        val moved = ByteArray(size)
        val movedBlank = BitSet()
        for (line in 0 until size) {
            val from = when {
                line < start -> line
                line < newEnd -> -1
                else -> line - shift
            }
            if (from < 0) {
                moved[line] = EDITED
            } else {
                moved[line] = lines.getOrElse(from) { MUST_READ }
                if (blank[from]) movedBlank.set(line)
            }
        }
        return if (newSide) KindLines(old, moved, oldBlank, movedBlank, true) else KindLines(moved, new, movedBlank, newBlank, true)
    }

    override fun equals(other: Any?): Boolean =
        other is KindLines && enabled == other.enabled && old.contentEquals(other.old) && new.contentEquals(other.new) &&
            oldBlank == other.oldBlank && newBlank == other.newBlank

    override fun hashCode(): Int = 31 * old.contentHashCode() + new.contentHashCode()

    private fun hasOther(blank: BitSet, start: Int, end: Int): Boolean = (start until end).any { !blank[it] }

    companion object {
        const val MUST_READ: Byte = 0
        const val UNKNOWN: Byte = -1

        /** A line edited since the last result: a change that holds one shows the diff's own colors, must-read or not (R24). */
        const val EDITED: Byte = -2

        /** No kinds: every change keeps the diff's own colors (R24, R25). */
        val NONE = KindLines(ByteArray(0), ByteArray(0), BitSet(), BitSet(), false)

        /** The labels a quiet row may have, all of them (R4). */
        private val QUIET_TAGS: Map<Tag, ChangeKind> = mapOf(
            Tag.MOVED to ChangeKind.MOVED,
            Tag.USAGES_RENAMED to ChangeKind.USAGES_RENAMED,
            Tag.RENAMED to ChangeKind.USAGES_RENAMED,
            Tag.REWRITE_ONLY to ChangeKind.REWRITE_ONLY,
            Tag.COMMENT_ONLY to ChangeKind.COMMENT_ONLY,
            Tag.FORMATTING_ONLY to ChangeKind.FORMATTING_ONLY,
        )

        /**
         * The kinds of the lines of [oldText] and [newText] from [items], the container tree without the filter, and the
         * import-only blocks of [fileRegion] (R4).
         */
        fun of(items: List<OutlineItem>, fileRegion: ChangeNode?, oldText: CharSequence, newText: CharSequence): KindLines {
            val oldIndex = LineIndex(oldText)
            val newIndex = LineIndex(newText)
            val old = ByteArray(oldIndex.lineCount)
            val new = ByteArray(newIndex.lineCount)
            val oldCovered = BitSet()
            val newCovered = BitSet()
            fun write(range: TextRange?, index: LineIndex, lines: ByteArray, covered: BitSet, kind: Byte) {
                val span = range?.let(index::lines) ?: return
                for (line in span) if (line in lines.indices) lines[line] = kind
                covered.set(span.first, span.last + 1)
            }
            fun visit(level: List<OutlineItem>) {
                for (item in level) {
                    val kind = rowKind(item)
                    if (kind != null) {
                        write(item.oldRange, oldIndex, old, oldCovered, kind)
                        write(item.newRange, newIndex, new, newCovered, kind)
                    }
                    visit(item.children)
                }
            }
            visit(items)
            val formatting = ChangeKind.FORMATTING_ONLY.rank.toByte()
            for (target in QuietFolds.importTargets(fileRegion)) {
                write(target.oldRange, oldIndex, old, oldCovered, formatting)
                write(target.newRange, newIndex, new, newCovered, formatting)
            }
            val oldBlank = blankLines(oldText)
            val newBlank = blankLines(newText)
            // A blank line that no row covers carries no behaviour (R4).
            for (line in old.indices) if (oldBlank[line] && !oldCovered[line]) old[line] = formatting
            for (line in new.indices) if (newBlank[line] && !newCovered[line]) new[line] = formatting
            return KindLines(old, new, oldBlank, newBlank, true)
        }

        /** The line kind a row writes on its lines, or null for a row that writes none (R4). */
        internal fun rowKind(item: OutlineItem): Byte? {
            if (item.kind == ItemKind.UNANALYZED_RANGE) return UNKNOWN
            if (item.kind != ItemKind.CHANGE && item.kind != ItemKind.FILE_REGION) return null
            if (item.oldRange == null && item.newRange == null) return null
            val tags = item.tags
            if (Tag.UNANALYZED in tags) return UNKNOWN
            val move = item.crossFileMove
            if (tags.isNotEmpty() && tags.all { it == Tag.ADDED || it == Tag.REMOVED } &&
                move != null && move.kind == CrossFileKind.MOVE && move.edits == 0
            ) {
                return ChangeKind.MOVED.rank.toByte()
            }
            if (tags.isNotEmpty() && tags.all { it in QUIET_TAGS }) {
                return tags.maxOf { QUIET_TAGS.getValue(it).rank }.toByte()
            }
            return MUST_READ
        }

        private fun blankLines(text: CharSequence): BitSet {
            val blank = BitSet()
            var line = 0
            var onlySpace = true
            for (c in text) {
                when {
                    c == '\n' -> {
                        if (onlySpace) blank.set(line)
                        line++
                        onlySpace = true
                    }
                    !c.isWhitespace() -> onlySpace = false
                }
            }
            if (onlySpace) blank.set(line)
            return blank
        }
    }
}
