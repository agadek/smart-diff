package io.github.agadek.smartdiff.ui

/**
 * Shortens an outline row that is too wide for the panel (outline/17 R7): its parameter lists first, then the end of its
 * labels, and last the end of its title. It knows no widths; the caller says what fits.
 */
internal object RowShortener {

    const val ELLIPSIS = "…"
    private const val LABEL_SEPARATOR = ", "

    /** A row's text: its title, and its labels in order. A cut label ends with [ELLIPSIS]. */
    data class Row(val title: String, val labels: List<String>)

    /** The longest form of the row that [fits]; when none does, the shortest one. */
    fun shorten(title: String, labels: List<String>, fits: (Row) -> Boolean): Row {
        val full = Row(title, labels)
        if (fits(full)) return full
        var row = full
        for (shorter in shorterParameters(title)) {
            row = Row(shorter, labels)
            if (fits(row)) return row
        }
        if (labels.size > 1) {
            val joined = labels.joinToString(LABEL_SEPARATOR)
            val title = row.title
            val length = longest(labels.first().length, joined.length - 1) { fits(Row(title, cutLabels(labels, it))) }
            row = Row(title, cutLabels(labels, length))
            if (fits(row)) return row
        }
        val uncut = row
        val length = longest(1, uncut.title.length - 1) { fits(uncut.copy(title = cut(uncut.title, it))) }
        return uncut.copy(title = cut(uncut.title, length))
    }

    /**
     * [title] with one more parameter dropped at a time: from the end of the last parameter list, then of the list before
     * it. A name, generic arguments and an empty list stay.
     */
    fun shorterParameters(title: String): List<String> {
        val result = mutableListOf<String>()
        var current = title
        for (list in parameterLists(title).asReversed()) {
            // The lists after this one were shortened, so its offsets still hold in the current text.
            val parameters = parameters(title.substring(list.first + 1, list.last))
            val before = current.substring(0, list.first + 1)
            val after = current.substring(list.last)
            for (kept in parameters.size - 1 downTo 0) {
                current = before + parameters.take(kept).joinToString("") { "$it," } + ELLIPSIS + after
                result += current
            }
        }
        return result
    }

    /** The first [length] characters of the joined [labels], as labels, the last one ending with [ELLIPSIS]. */
    private fun cutLabels(labels: List<String>, length: Int): List<String> {
        val kept = mutableListOf<String>()
        var left = length
        for (label in labels) {
            if (left <= 0) break
            kept += label.take(left)
            left -= label.length + LABEL_SEPARATOR.length
        }
        kept[kept.lastIndex] = cut(kept.last(), kept.last().length)
        return kept
    }

    private fun cut(text: String, length: Int): String {
        // Never half of a surrogate pair.
        val end = if (length in 1 until text.length && text[length - 1].isHighSurrogate()) length - 1 else length
        return text.take(end).trimEnd() + ELLIPSIS
    }

    /** The largest number from [from] to [to] for which [fits] holds, or [from] when it holds for none. */
    private fun longest(from: Int, to: Int, fits: (Int) -> Boolean): Int {
        var low = from
        var high = to
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (fits(middle)) low = middle else high = middle - 1
        }
        return low
    }

    /** The non-empty parameter lists of [title]: parentheses right after a name or its generic arguments, outermost only. */
    private fun parameterLists(title: String): List<IntRange> {
        val lists = mutableListOf<IntRange>()
        var i = 0
        while (i < title.length) {
            val close = if (title[i] == '(' && i > 0 && isNameEnd(title[i - 1])) closing(title, i) else -1
            if (close < 0) {
                i++
            } else {
                if (title.substring(i + 1, close).isNotBlank()) lists += i..close
                i = close + 1
            }
        }
        return lists
    }

    private fun isNameEnd(char: Char) = char.isLetterOrDigit() || char == '_' || char == '$' || char == '>' || char == ']' || char == '`'

    private fun closing(text: String, open: Int): Int {
        var depth = 0
        for (i in open until text.length) {
            if (text[i] == '(') depth++
            if (text[i] == ')' && --depth == 0) return i
        }
        return -1
    }

    /** The parameters of a list's text, separated at commas outside any brackets. */
    private fun parameters(list: String): List<String> {
        val parameters = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in list.indices) {
            when (list[i]) {
                '(', '[', '{', '<' -> depth++
                ')', ']', '}' -> depth--
                // The arrow of a function type closes nothing.
                '>' -> if (i == 0 || (list[i - 1] != '-' && list[i - 1] != '=')) depth--
                ',' -> if (depth == 0) {
                    parameters += list.substring(start, i)
                    start = i + 1
                }
            }
        }
        return parameters + list.substring(start)
    }
}
