package io.github.agadek.smartdiff.ui

import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * Splits a highlight that crosses line breaks into one piece per line, so it colors code and not whole lines
 * (declarations/10 R34, outline/41 R10): a piece leaves out the line break and, at each line break inside the range,
 * the whitespace next to it, that is the indentation of the next line and the space at the end of the line before.
 * The range's own start and end are kept, so a run whose edit is indentation still shows it (declarations/10 R30).
 */
internal object LinePieces {

    /** The pieces of `[start, end)` in [text]; a range inside one line is its own single piece, empty or not. */
    fun of(start: Int, end: Int, text: CharSequence): List<TextRange> {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        if ((from until to).none { text[it] == '\n' }) return listOf(TextRange(from, to))
        val pieces = mutableListOf<TextRange>()
        var pieceStart = from
        var first = true
        while (pieceStart <= to) {
            val lineBreak = (pieceStart until to).firstOrNull { text[it] == '\n' }
            val last = lineBreak == null
            var s = pieceStart
            var e = lineBreak ?: to
            if (!first) while (s < e && text[s].isWhitespace()) s++
            if (!last) while (e > s && text[e - 1].isWhitespace()) e--
            if (s < e) pieces += TextRange(s, e)
            if (last) break
            pieceStart = lineBreak!! + 1
            first = false
        }
        return pieces
    }
}
