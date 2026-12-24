package io.github.agadek.smartdiff.ui

/** Fits the outline's status line into one line by leaving out key hints (outline/53 R4). It knows no widths; the caller says what fits. */
internal object StatusHints {

    /**
     * [parts], then as many of [hints] as [fits] lets in, joined as the line shows them. Hints go from the end; with
     * [keepLast], the last one, which opens the list of every key, goes only after the others. The parts always stay.
     */
    fun fit(parts: List<String>, hints: List<String>, keepLast: Boolean, fits: (String) -> Boolean): String {
        var kept = hints
        while (true) {
            val text = (parts + kept).joinToString(OutlinePanel.SEPARATOR)
            if (kept.isEmpty() || fits(text)) return text
            kept = if (keepLast && kept.size > 1) kept.dropLast(2) + kept.last() else kept.dropLast(1)
        }
    }
}
