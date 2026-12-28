package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.DiffFragment
import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.util.DiffDrawUtil
import com.intellij.diff.util.DiffGutterOperation
import com.intellij.diff.util.DiffGutterRenderer
import com.intellij.diff.util.DiffUtil
import com.intellij.diff.util.Side
import com.intellij.diff.util.TextDiffType
import com.intellij.openapi.diff.DiffBundle
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.ex.RangeHighlighterEx
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.util.text.StringUtil
import java.awt.Color
import java.util.concurrent.ConcurrentHashMap

/**
 * The diff type of a change kind (outline/41 R9 to R13): its line color fills the lines, plain or ignored, and the divider;
 * its word color at [contrast] marks the scrollbar. With [word], the fill is the word color, for word highlights (R10).
 */
class KindDiffType private constructor(val kind: ChangeKind, val word: Boolean, val contrast: Int) : TextDiffType {

    override fun getName(): String = KindColors.key(kind).externalName

    override fun getColor(editor: Editor?): Color = if (word) wordColor(editor) else lineColor(editor)

    override fun getIgnoredColor(editor: Editor?): Color = getColor(editor)

    override fun getMarkerColor(editor: Editor?): Color = wordColor(editor)

    override fun toString(): String = "${kind.label}${if (word) " word" else ""}"

    /** The kind's line color in [editor]'s scheme, or the diff's own color when the scheme has none (R9, R17). */
    fun lineColor(editor: Editor?): Color {
        val scheme = editor?.colorsScheme ?: EditorColorsManager.getInstance().globalScheme
        return KindColors.line(kind, scheme) ?: base(kind).getColor(editor)
    }

    /** The kind's word color on [editor]'s background (R10). */
    fun wordColor(editor: Editor?): Color {
        val scheme = editor?.colorsScheme ?: EditorColorsManager.getInstance().globalScheme
        return WordColor.of(lineColor(editor), scheme.defaultBackground, contrast)
    }

    companion object {
        private data class Key(val kind: ChangeKind, val word: Boolean, val contrast: Int)

        private val types = ConcurrentHashMap<Key, KindDiffType>()

        /** One instance per kind, use and contrast. */
        fun of(kind: ChangeKind, contrast: Int, word: Boolean = false): KindDiffType =
            types.computeIfAbsent(Key(kind, word, contrast.coerceIn(0, WordColor.MAX_CONTRAST))) { KindDiffType(it.kind, it.word, it.contrast) }

        /** The diff's own type whose colors a kind falls back to. */
        fun base(kind: ChangeKind): TextDiffType = when (kind) {
            ChangeKind.ADDED -> TextDiffType.INSERTED
            ChangeKind.REMOVED -> TextDiffType.DELETED
            else -> TextDiffType.MODIFIED
        }
    }
}

/**
 * A change of the SMART Diff viewer drawn in the colors of its [kind] (outline/41 R9 to R11). The platform gets [fragment]
 * with an empty list of inner fragments, so it draws the lines in their ignored style and no word highlights of its
 * own; [words] are the word highlights the change's [KindDiffChangeUi] draws instead.
 */
class KindDiffChange(
    index: Int,
    fragment: LineFragment,
    isExcluded: Boolean,
    isSkipped: Boolean,
    val kind: ChangeKind,
    val contrast: Int,
    val words: List<DiffFragment>?,
) : SimpleDiffChange(index, fragment, isExcluded, isSkipped) {

    override val diffType: TextDiffType
        get() = KindDiffType.of(kind, contrast)

    /**
     * Whether only [words] are colored in the editors' text, without the line fill: the change is not faded, not
     * formatting-only, has lines on both sides and a word with text on a side (R9).
     */
    val wordsOnly: Boolean
        get() = wordsOnly(isSkipped, kind, words, getStartLine(Side.LEFT) != getEndLine(Side.LEFT) && getStartLine(Side.RIGHT) != getEndLine(Side.RIGHT))

    companion object {
        /** [wordsOnly] for a change of these parts, pure for tests (R9). */
        internal fun wordsOnly(isSkipped: Boolean, kind: ChangeKind, words: List<DiffFragment>?, bothSides: Boolean): Boolean =
            !isSkipped && kind != ChangeKind.FORMATTING_ONLY && bothSides &&
                words.orEmpty().any { it.startOffset1 < it.endOffset1 || it.startOffset2 < it.endOffset2 }
    }
}

/**
 * Draws a [KindDiffChange]: the platform's line highlighters in the kind's type, without their fill in the text when
 * [KindDiffChange.wordsOnly] holds except on lines with no colored word (R9), then the words in its word color, none for formatting-only (R10, R11). Its own accept operations keep Ctrl+click append on a change with lines on both sides,
 * which the platform offers only to its own modified type (R22).
 */
internal class KindDiffChangeUi(private val viewer: FilteringDiffViewer, private val change: KindDiffChange) :
    ArrowsChangeUi(viewer, change) {

    override fun installHighlighter(previousChange: SimpleDiffChange?) {
        super.installHighlighter(previousChange)
        if (change.wordsOnly) clearLineFill()
        if (change.isSkipped || change.kind == ChangeKind.FORMATTING_ONLY) return
        val type = KindDiffType.of(change.kind, change.contrast, word = true)
        // The lines of each side that show a colored word piece or an insertion marker (R9).
        val colored = Side.entries.associateWith { mutableSetOf<Int>() }
        for (word in change.words.orEmpty()) {
            for (side in Side.entries) {
                val start = side.getStartOffset(change.fragment) + side.getStartOffset(word)
                val end = side.getStartOffset(change.fragment) + side.getEndOffset(word)
                val editor = viewer.getEditor(side)
                if (start >= end) {
                    // An empty word is an insertion or deletion point: the platform's marker, as for its own words, which
                    // shows the line's change without a fill (R9).
                    if (start == end) {
                        myHighlighters.addAll(DiffDrawUtil.createInlineHighlighter(editor, start, start, type))
                        colored.getValue(side) += editor.document.getLineNumber(start)
                    }
                    continue
                }
                // R10: a word across lines is colored line by line, without indentation or line ends.
                for (piece in LinePieces.of(start, end, editor.document.immutableCharSequence)) {
                    if (piece.start >= piece.end) continue
                    myHighlighters.addAll(DiffDrawUtil.createInlineHighlighter(editor, piece.start, piece.end, type))
                    colored.getValue(side) += editor.document.getLineNumber(piece.start)
                }
            }
        }
        if (change.wordsOnly) Side.entries.forEach { fillUncolored(it, colored.getValue(it)) }
    }

    /**
     * Takes the background off the platform's line highlighters, the ones with a gutter renderer, so only the words are
     * colored in the text; the gutter, the divider and the scrollbar keep the line color (R9).
     */
    private fun clearLineFill() {
        for (highlighter in myHighlighters) {
            if (highlighter.lineMarkerRenderer == null || highlighter.getTextAttributes(null)?.backgroundColor == null) continue
            (highlighter as? RangeHighlighterEx)?.setTextAttributes(null)
        }
    }

    /**
     * Fills the lines of the change on [side] that show neither a colored word nor an insertion marker, such as a line
     * whose only edit is a line break or indentation, with the kind's line color, so no changed line looks unchanged (R9).
     */
    private fun fillUncolored(side: Side, colored: Set<Int>) {
        val editor = viewer.getEditor(side)
        val attributes = TextAttributes().apply { backgroundColor = (change.diffType as KindDiffType).lineColor(editor) }
        var line = change.getStartLine(side)
        val end = change.getEndLine(side)
        while (line < end) {
            if (line in colored) {
                line++
                continue
            }
            var last = line + 1
            while (last < end && last !in colored) last++
            val range = DiffUtil.getLinesRange(editor.document, line, last)
            myHighlighters += editor.markupModel.addRangeHighlighter(
                range.startOffset, range.endOffset, DiffDrawUtil.DEFAULT_LAYER, attributes, HighlighterTargetArea.LINES_IN_RANGE,
            )
            line = last
        }
    }

    /** The accept operations, shown only where the pointer or the caret is, as every change's (outline/44 R2). */
    override fun installArrows() {
        if (change.isSkipped) return
        myOperations.add(acceptOperation(Side.LEFT))
        myOperations.add(acceptOperation(Side.RIGHT))
    }

    private fun acceptOperation(side: Side): DiffGutterOperation =
        createOperation(side) { ctrlPressed, _, _ -> acceptRenderer(side, ctrlPressed) }

    /**
     * The renderer of the operation that takes [side] into the other editor: append on Ctrl+click when the change has
     * lines on both sides, apply otherwise, and none while the other editor is read-only (outline/41 R22).
     */
    internal fun acceptRenderer(side: Side, ctrlPressed: Boolean): AcceptRenderer? {
        if (!viewer.editable(side.other())) return null
        val appendable = change.getStartLine(Side.LEFT) != change.getEndLine(Side.LEFT) &&
            change.getStartLine(Side.RIGHT) != change.getEndLine(Side.RIGHT)
        return if (ctrlPressed && appendable) appendRenderer(side) else applyRenderer(side)
    }

    private fun applyRenderer(side: Side): AcceptRenderer {
        val text = DiffBundle.message(
            if (side == Side.LEFT && viewer.forLocalChanges()) "action.presentation.diff.revert.text" else "action.presentation.diff.accept.text",
        )
        val shortcuts = KeymapManager.getInstance().activeKeymap.getShortcuts(side.select("Diff.ApplyLeftSide", "Diff.ApplyRightSide"))
        val tooltip = DiffUtil.createTooltipText(text, StringUtil.nullize(KeymapUtil.getShortcutsText(shortcuts)))
        return AcceptRenderer(side, tooltip, DiffUtil.getArrowIcon(side)) { viewer.replaceChange(change, side) }
    }

    private fun appendRenderer(side: Side): AcceptRenderer =
        AcceptRenderer(side, DiffBundle.message("action.presentation.diff.append.text"), DiffUtil.getArrowDownIcon(side)) {
            viewer.appendChange(change, side)
        }

    /** An accept operation's gutter icon; a click runs [perform] as one undoable command in the other editor. */
    internal inner class AcceptRenderer(private val side: Side, tooltip: String, icon: javax.swing.Icon, private val perform: Runnable) :
        DiffGutterRenderer(icon, tooltip) {
        public override fun handleMouseClick() {
            if (!change.isValid) return
            val document = viewer.getEditor(side.other()).document
            DiffUtil.executeWriteCommand(document, viewer.project, DiffBundle.message("message.replace.change.command"), perform)
        }
    }
}
