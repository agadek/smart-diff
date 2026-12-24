package io.github.agadek.smartdiff.ui

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.util.ui.UIUtil
import java.awt.Color

/**
 * The color keys of the labels and markers that are not a change kind (outline/51 R8). Each is read from the editor's
 * scheme, so a light scheme in a dark IDE gets its light colors.
 */
internal object MarkerColors {

    /** The group of these keys on the color settings page. */
    const val GROUP = "Labels and markers"

    /** How many renames have a color of their own before the first is used again (relationships/06 R12). */
    const val USAGES = 6

    /** Code extracted or inlined: the background, as a kind's line color (outline/51 R5). */
    val RELATED: TextAttributesKey = key("RELATED_CODE")

    /** The count on a relationship marker in the gutter: its background and foreground. */
    val BADGE: TextAttributesKey = key("RELATIONSHIP_BADGE")

    /** The frame around the selected declaration: its effect color. */
    val FRAME: TextAttributesKey = key("SELECTION_FRAME")

    /** The text of reviewed code (outline/37 R6): its foreground. */
    val REVIEWED: TextAttributesKey = key("REVIEWED_CODE")

    /** The `changed since review` label (outline/51 R7): its foreground. */
    val CHANGED_SINCE_REVIEW: TextAttributesKey = key("CHANGED_SINCE_REVIEW")

    private val usages: List<TextAttributesKey> = (1..USAGES).map { key("RENAME_USAGE_$it") }

    /** The background of the usages of the rename with [index], wrapping around after [USAGES] (relationships/06 R12). */
    fun usage(index: Int): TextAttributesKey = usages[Math.floorMod(index, USAGES)]

    /** The keys with their names on the page, in its order. */
    val PAGE_KEYS: List<Pair<String, TextAttributesKey>> =
        listOf(
            "Extracted or inlined code" to RELATED,
            "Relationship count" to BADGE,
            "Selection frame" to FRAME,
            "Reviewed code" to REVIEWED,
            "Changed since review" to CHANGED_SINCE_REVIEW,
        ) + usages.mapIndexed { i, key -> "Usages of rename ${i + 1}" to key }

    fun related(scheme: EditorColorsScheme = globalScheme()): Color =
        scheme.getAttributes(RELATED)?.backgroundColor ?: KindColors.fill(ChangeKind.MOVED, scheme)

    fun badgeBackground(scheme: EditorColorsScheme = globalScheme()): Color =
        scheme.getAttributes(BADGE)?.backgroundColor ?: scheme.defaultForeground

    fun badgeForeground(scheme: EditorColorsScheme = globalScheme()): Color =
        scheme.getAttributes(BADGE)?.foregroundColor ?: scheme.defaultBackground

    fun frame(scheme: EditorColorsScheme): Color = scheme.getAttributes(FRAME)?.effectColor ?: scheme.defaultForeground

    /** The scrollbar mark of moved code: the moved kind's hue, visible on the editor's background (outline/13 R6). */
    fun movedMark(scheme: EditorColorsScheme): Color =
        ReadableColor.of(KindColors.fill(ChangeKind.MOVED, scheme), scheme.defaultBackground, MARK_CONTRAST)

    private fun key(name: String): TextAttributesKey = TextAttributesKey.createTextAttributesKey("SMARTDIFF_$name")

    private fun globalScheme(): EditorColorsScheme = EditorColorsManager.getInstance().globalScheme

    /** The least contrast of a mark that carries no text. */
    const val MARK_CONTRAST = 3.0
}

/**
 * The text colors of the labels in the outline, its summary line, the trees and the legend (outline/51 R1 to R4). Each
 * takes the hue of its color key and is made readable on the tree's background.
 */
internal object LabelColors {

    /** The contrast ratio of a label with the tree's background, above [READABLE], so a hovered row's label is readable too. */
    const val CONTRAST = 6.0

    /** The least contrast ratio of text with its background, a selected row's included (outline/51 R2). */
    const val READABLE = 4.5

    fun kind(kind: ChangeKind): Color = onTree(KindColors.fill(kind))

    /** `extracted from …`, `inlined into …` and their counts. */
    fun related(): Color = onTree(MarkerColors.related())

    /** The key's own color where it can be read, since it is a text color already. */
    fun changedSinceReview(): Color =
        EditorColorsManager.getInstance().globalScheme.getAttributes(MarkerColors.CHANGED_SINCE_REVIEW)?.foregroundColor
            ?.let { readable(it, UIUtil.getTreeBackground()) }
            ?: kind(ChangeKind.CHANGED)

    /** Everything beside the labels: confidence, other notes, hidden counts and separators. */
    fun secondary(): Color = onTree(UIUtil.getContextHelpForeground())

    /** [color]'s hue, readable on the tree's background. */
    fun onTree(color: Color): Color = ReadableColor.of(color, UIUtil.getTreeBackground(), CONTRAST)

    /** [color], or the nearest color of its hue that can be read on [background] when it can't. */
    fun readable(color: Color, background: Color): Color =
        if (ReadableColor.contrast(color, background) >= READABLE) color else ReadableColor.of(color, background, READABLE)
}
