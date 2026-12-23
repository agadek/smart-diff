package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange
import java.util.BitSet

/**
 * The 0-based lines on each side that lie on foldable declarations or on an import-only change's import blocks, for the
 * SMART Diff viewer to draw the changes there in grey (outline/36 R2). Blank lines are kept apart: a native change often
 * takes the empty line before or after a moved method with it, so they neither make a change quiet nor stop it being quiet.
 */
class QuietLines private constructor(
    private val old: BitSet,
    private val new: BitSet,
    private val oldBlank: BitSet,
    private val newBlank: BitSet,
) {

    val isEmpty: Boolean get() = old.isEmpty && new.isEmpty

    /**
     * Whether a native change spanning lines `[oldStart, oldEnd)` and `[newStart, newEnd)` is quiet: every line that is
     * not blank lies on a quiet range, and at least one line does (R2).
     */
    fun covers(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int): Boolean {
        if (isEmpty) return false
        if (!all(old, oldBlank, oldStart, oldEnd) || !all(new, newBlank, newStart, newEnd)) return false
        return any(old, oldStart, oldEnd) || any(new, newStart, newEnd)
    }

    override fun equals(other: Any?): Boolean =
        other is QuietLines && old == other.old && new == other.new && oldBlank == other.oldBlank && newBlank == other.newBlank

    override fun hashCode(): Int = 31 * old.hashCode() + new.hashCode()

    private fun all(lines: BitSet, blank: BitSet, start: Int, end: Int): Boolean {
        for (line in start until end) if (!lines[line] && !blank[line]) return false
        return true
    }

    private fun any(lines: BitSet, start: Int, end: Int): Boolean = start < end && lines.nextSetBit(start).let { it in start until end }

    companion object {
        val NONE = QuietLines(BitSet(), BitSet(), BitSet(), BitSet())

        /** The lines of [oldRanges] in [oldText] and of [newRanges] in [newText]; [NONE] when both are empty. */
        fun of(oldRanges: List<TextRange>, newRanges: List<TextRange>, oldText: CharSequence, newText: CharSequence): QuietLines {
            if (oldRanges.isEmpty() && newRanges.isEmpty()) return NONE
            val old = BitSet().also { lines -> LineIndex(oldText).let { index -> oldRanges.forEach { index.mark(it, lines) } } }
            val new = BitSet().also { lines -> LineIndex(newText).let { index -> newRanges.forEach { index.mark(it, lines) } } }
            if (old.isEmpty && new.isEmpty) return NONE
            return QuietLines(old, new, blankLines(oldText), blankLines(newText))
        }

        /** The quiet lines of fold [targets], foldable declarations and import blocks alike (R2). */
        fun of(targets: List<FoldTarget>, oldText: CharSequence, newText: CharSequence): QuietLines =
            of(targets.mapNotNull { it.oldRange }, targets.mapNotNull { it.newRange }, oldText, newText)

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
