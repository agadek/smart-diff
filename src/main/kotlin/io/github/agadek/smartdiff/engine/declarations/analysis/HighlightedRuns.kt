package io.github.agadek.smartdiff.engine.declarations.analysis

import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.RangePair
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.api.TokenDiff
import io.github.agadek.smartdiff.engine.api.WhitespacePolicy
import io.github.agadek.smartdiff.engine.declarations.model.Token
import io.github.agadek.smartdiff.engine.declarations.model.TokenKind
import io.github.agadek.smartdiff.engine.declarations.model.WordComparison

/**
 * The changed runs of a declaration or file region in both forms (declarations/10 R26 to R31): [changed], which
 * classification, code moves and cross-file moves read, and [highlighted], which only the SMART Diff viewer and the
 * outline's selection read.
 */
class TokenRuns(val changed: List<RangePair>, val highlighted: List<RangePair>)

/**
 * Narrows changed runs to what the viewer highlights (declarations/10 details, Word-level highlights): a run that pairs
 * one word-compared token with one of the same type is compared word by word (R26 to R29), and every run loses the
 * whitespace at its edges (R30).
 */
internal object HighlightedRuns {

    /** A word-compared token longer than this on either side is highlighted whole (R29). */
    const val MAX_WORD_TOKEN_LENGTH = 10_000

    /** A word comparison whose edit distance, removed plus added words, passes this is highlighted whole (R29). */
    const val MAX_WORD_EDITS = 500

    /**
     * Whether runs are compared word by word at all. Only the validation's timing measurement turns it off, to measure
     * the analysis time without it (declarations/10 details, Limits).
     */
    @Volatile
    internal var wordComparisonEnabled: Boolean = true

    private const val WORD = "word"
    private const val OTHER = "other"
    private const val SPACE = "space"

    /**
     * [runs], found over the compared sequences [a] and [b], as the viewer highlights them. [oldComparison] and
     * [newComparison] say how a token of each side, with its start, is compared by words. [oldSource] and [newSource] are the own tokens with
     * their starts, which give an edge whitespace token's source text under an indentation policy.
     */
    fun of(
        runs: List<RangePair>,
        a: List<Pair<Token, TextRange>>,
        b: List<Pair<Token, TextRange>>,
        policy: WhitespacePolicy,
        oldComparison: (Token, Int) -> WordComparison,
        newComparison: (Token, Int) -> WordComparison,
        oldSource: Source,
        newSource: Source,
        cancellation: Cancellation,
    ): List<RangePair> = runs.flatMap { run ->
        val refined = if (wordComparisonEnabled) {
            try {
                refine(run, a, b, oldComparison, newComparison, cancellation)
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.javaClass.name == PROCESS_CANCELED) throw e
                // declarations/10 details, Failure: a run the refinement fails on stays whole.
                null
            }
        } else null
        refined ?: trim(run, a, b, policy.countsIndentation, oldSource, newSource)
    }

    /** The own tokens of one side with their starts, for the source text of a whitespace range. */
    class Source(private val tokens: List<Token>, private val starts: List<Int>) {
        /** The source text of [range] when own whitespace tokens cover it exactly, otherwise null. */
        fun whitespaceText(range: TextRange): String? {
            if (tokens.size != starts.size) return null
            var index = HighlightedRuns.lowerBound(starts, range.start)
            val text = StringBuilder()
            var at = range.start
            while (index < tokens.size && starts[index] < range.end) {
                val token = tokens[index]
                // Separators and empty tokens, such as Python's STATEMENT_BREAK and INDENT, add no text.
                if (token.kind == TokenKind.SEPARATOR || token.text.isEmpty()) { index++; continue }
                if (token.kind != TokenKind.WHITESPACE || starts[index] != at) return null
                text.append(token.text)
                at += token.text.length
                index++
            }
            return if (at == range.end) text.toString() else null
        }
    }

    /**
     * The word runs of [run] when each side covers exactly one token, both word-compared and of the same type (R26),
     * already trimmed (R30); null to keep the run whole. An empty list means the words are the same, such as a comment
     * that was only re-wrapped (R28).
     */
    private fun refine(
        run: RangePair,
        a: List<Pair<Token, TextRange>>,
        b: List<Pair<Token, TextRange>>,
        oldComparison: (Token, Int) -> WordComparison,
        newComparison: (Token, Int) -> WordComparison,
        cancellation: Cancellation,
    ): List<RangePair>? {
        val oldRange = run.old ?: return null
        val newRange = run.new ?: return null
        // Empty tokens, such as Python's DEDENT or statement breaks, carry no text and do not split a token's words.
        val old = covered(a, oldRange).filter { a[it].second.length > 0 }.singleOrNull()?.let { a[it] } ?: return null
        val new = covered(b, newRange).filter { b[it].second.length > 0 }.singleOrNull()?.let { b[it] } ?: return null
        if (old.second != oldRange || new.second != newRange) return null
        if (old.first.type != new.first.type) return null
        // A renamed old token's text is not its source; only a token whose text is its source maps words back.
        if (old.first.text.length != old.second.length || new.first.text.length != new.second.length) return null
        if (old.first.text.length > MAX_WORD_TOKEN_LENGTH || new.first.text.length > MAX_WORD_TOKEN_LENGTH) return null
        val oldWay = oldComparison(old.first, old.second.start)
        val newWay = newComparison(new.first, new.second.start)
        if (oldWay == WordComparison.NONE || newWay == WordComparison.NONE) return null
        val prose = oldWay == WordComparison.PROSE && newWay == WordComparison.PROSE
        val comment = old.first.kind == TokenKind.COMMENT
        val oldWords = words(old.first.text, old.second.start, comment && prose)
        val newWords = words(new.first.text, new.second.start, comment && prose)
        val equal = { x: Pair<Token, TextRange>, y: Pair<Token, TextRange> ->
            if (prose && x.first.kind == TokenKind.WHITESPACE && y.first.kind == TokenKind.WHITESPACE) true
            else x.first.kind == y.first.kind && x.first.text == y.first.text
        }
        val matches = TokenDiff(oldWords, newWords, equal, cancellation).matches(MAX_WORD_EDITS) ?: return null
        val wordRuns = ContentClassifier.joinRuns(oldWords, newWords, matches)
            // In prose, whitespace added or removed next to punctuation changes no word (R28).
            .filterNot { prose && looseSpace(it.old, oldWords) && looseSpace(it.new, newWords) }
        return wordRuns.flatMap { trim(it, oldWords, newWords, indentation = false, null, null) }
    }

    /**
     * Whether [range] of [words] is absent or holds only whitespace words that do not stand between two words of
     * letters and digits, such as the space after a comma (R28).
     */
    private fun looseSpace(range: TextRange?, words: List<Pair<Token, TextRange>>): Boolean {
        if (range == null) return true
        return covered(words, range).all { index ->
            words[index].first.kind == TokenKind.WHITESPACE &&
                !(words.getOrNull(index - 1)?.first?.type == WORD && words.getOrNull(index + 1)?.first?.type == WORD)
        }
    }

    /**
     * [text], starting at [offset], split into words (R27): maximal stretches of Unicode letters, digits, marks and
     * `_`, maximal stretches of whitespace, and single other code points. With [leaders], a `*` that is the first
     * non-whitespace character after a line break joins the whitespace before it, as a comment line's leader (R28).
     */
    internal fun words(text: String, offset: Int, leaders: Boolean): List<Pair<Token, TextRange>> {
        val words = ArrayList<Pair<Token, TextRange>>()
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            var j = i + Character.charCount(codePoint)
            val kind: TokenKind
            val type: String
            when {
                isWordCharacter(codePoint) -> {
                    while (j < text.length && isWordCharacter(text.codePointAt(j))) j += Character.charCount(text.codePointAt(j))
                    kind = TokenKind.OTHER
                    type = WORD
                }
                isSpace(codePoint) -> {
                    while (true) {
                        while (j < text.length && isSpace(text.codePointAt(j))) j += Character.charCount(text.codePointAt(j))
                        // A comment line's leader is the one `*` after a line break and its indentation; a second `*`,
                        // such as KDoc emphasis at the start of the line, and the `*` of a closing `*/` are words (R28).
                        val stretch = text.substring(i, j)
                        val lineBreak = maxOf(stretch.lastIndexOf('\n'), stretch.lastIndexOf('\r'))
                        val closing = j + 1 < text.length && text[j + 1] == '/'
                        if (leaders && j < text.length && text[j] == '*' && !closing && lineBreak >= 0 && '*' !in stretch.substring(lineBreak)) {
                            j++
                            continue
                        }
                        break
                    }
                    kind = TokenKind.WHITESPACE
                    type = SPACE
                }
                else -> {
                    kind = TokenKind.OTHER
                    type = OTHER
                }
            }
            words += Token(type, text.substring(i, j), kind) to TextRange(offset + i, offset + j)
            i = j
        }
        return words
    }

    /** Unicode whitespace, no-break spaces included (R27). */
    private fun isSpace(codePoint: Int): Boolean = Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)

    private fun isWordCharacter(codePoint: Int): Boolean = codePoint == '_'.code || Character.isLetterOrDigit(codePoint) ||
        Character.getType(codePoint).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }

    /**
     * [run] without whitespace at the edges of each side (R30). A side of only whitespace stays. With [indentation], an
     * edge whitespace token is cut to the indentation after its last line break instead of dropped; a piece that is
     * not next to the rest becomes a run of its own on that side.
     */
    private fun trim(
        run: RangePair,
        a: List<Pair<Token, TextRange>>,
        b: List<Pair<Token, TextRange>>,
        indentation: Boolean,
        oldSource: Source?,
        newSource: Source?,
    ): List<RangePair> {
        val old = run.old?.let { trimSide(it, a, indentation, oldSource) }.orEmpty()
        val new = run.new?.let { trimSide(it, b, indentation, newSource) }.orEmpty()
        return (0 until maxOf(old.size, new.size)).map { RangePair(old.getOrNull(it), new.getOrNull(it)) }
    }

    private fun trimSide(range: TextRange, tokens: List<Pair<Token, TextRange>>, indentation: Boolean, source: Source?): List<TextRange> {
        val covered = covered(tokens, range)
        // An empty token, such as Python's STATEMENT_BREAK, is no edge of the run's text.
        val isEdgeSpace = { index: Int -> tokens[index].first.kind == TokenKind.WHITESPACE || tokens[index].second.length == 0 }
        val first = covered.indexOfFirst { !isEdgeSpace(it) }
        if (first < 0) return listOf(range)
        val last = covered.indexOfLast { !isEdgeSpace(it) }
        val core = TextRange(tokens[covered[first]].second.start, tokens[covered[last]].second.end)
        if (!indentation) return listOf(core)
        val pieces = mutableListOf<TextRange>()
        val nonEmpty = { index: Int -> tokens[index].second.length > 0 }
        val leading = covered.subList(0, first).lastOrNull(nonEmpty)?.let { indentationOf(tokens[it].second, source) }
        val trailing = covered.subList(last + 1, covered.size).firstOrNull(nonEmpty)?.let { indentationOf(tokens[it].second, source) }
        if (leading != null && leading.end == core.start) pieces += TextRange(leading.start, core.end) else {
            leading?.let { pieces += it }
            pieces += core
        }
        trailing?.let { pieces += it }
        return pieces
    }

    /**
     * The indentation after the last line break of whitespace [range], null when there is none; the whole range when
     * its source text is not known, which keeps it (R30, conservative).
     */
    private fun indentationOf(range: TextRange, source: Source?): TextRange? {
        val text = source?.whitespaceText(range) ?: return range
        val lastBreak = maxOf(text.lastIndexOf('\n'), text.lastIndexOf('\r'))
        val start = if (lastBreak < 0) range.end else range.start + lastBreak + 1
        return if (start < range.end) TextRange(start, range.end) else null
    }

    /** The indices of [tokens], in order by start, that lie inside [range]. */
    private fun covered(tokens: List<Pair<Token, TextRange>>, range: TextRange): List<Int> {
        var low = 0
        var high = tokens.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (tokens[mid].second.start < range.start) low = mid + 1 else high = mid
        }
        val result = ArrayList<Int>(2)
        var index = low
        while (index < tokens.size && tokens[index].second.start < range.end) {
            if (tokens[index].second.end <= range.end) result += index
            index++
        }
        // An empty token at the range's end, such as Python's DEDENT, lies inside it too.
        while (index < tokens.size && tokens[index].second.start == range.end && tokens[index].second.length == 0) {
            result += index
            index++
        }
        return result
    }

    private fun lowerBound(values: List<Int>, value: Int): Int {
        var low = 0
        var high = values.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (values[mid] < value) low = mid + 1 else high = mid
        }
        return low
    }

    /** The platform's cancellation, which the engine module does not depend on, rethrown by name. */
    private const val PROCESS_CANCELED = "com.intellij.openapi.progress.ProcessCanceledException"
}
