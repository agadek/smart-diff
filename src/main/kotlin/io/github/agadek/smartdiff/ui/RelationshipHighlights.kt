package io.github.agadek.smartdiff.ui

import com.intellij.diff.FrameDiffTool
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.TextRange

/**
 * The usages of each shown rename in the editors, in that rename's palette colour (relationships/06 R12). The marks
 * are exact-range highlights at the selection layer, above the navigator's usage detail, so a selected usage keeps its
 * rename colour without replacing the diff's own colours or the navigator's frame.
 */
internal class RelationshipHighlights(private val viewer: FrameDiffTool.DiffViewer) {

    private val highlighters = mutableListOf<RangeHighlighter>()

    /** Replaces the highlights with those of [result]'s shown renames; a hidden kind adds none. */
    fun show(result: ComparisonResult, hiddenKinds: Set<RelationshipKind>) {
        clear()
        val two = viewer as? TwosideTextDiffViewer ?: return
        for (usage in RefactoringsModel.usageHighlights(result, hiddenKinds)) {
            val key = MarkerColors.usage(usage.colour)
            add(two.editor1, usage.oldRange, key)
            add(two.editor2, usage.newRange, key)
        }
    }

    fun clear() {
        highlighters.forEach { it.dispose() }
        highlighters.clear()
    }

    /** The highlighters in place, for tests. */
    internal val shown: List<RangeHighlighter> get() = highlighters.toList()

    private fun add(editor: Editor, range: TextRange, key: TextAttributesKey) {
        val start = range.start.coerceIn(0, editor.document.textLength)
        val end = range.end.coerceIn(start, editor.document.textLength)
        if (start == end) return
        val highlighter = editor.markupModel.addRangeHighlighter(
            key,
            start,
            end,
            HighlighterLayer.SELECTION,
            HighlighterTargetArea.EXACT_RANGE,
        )
        highlighters += highlighter
    }
}
