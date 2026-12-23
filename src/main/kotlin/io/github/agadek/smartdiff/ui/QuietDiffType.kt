package io.github.agadek.smartdiff.ui

import com.intellij.diff.fragments.LineFragment
import com.intellij.diff.tools.simple.SimpleDiffChange
import com.intellij.diff.util.TextDiffType
import com.intellij.openapi.editor.Editor
import java.awt.Color
import java.util.concurrent.ConcurrentHashMap

/**
 * A diff type drawn in grey: the platform's [base] colours turned grey with the same luminance, so a quiet change stays
 * as light or dark as the theme's diff colours (outline/36 R3, R4).
 */
class QuietDiffType private constructor(val base: TextDiffType) : TextDiffType {

    override fun getName(): String = base.name

    override fun getColor(editor: Editor?): Color = grey(base.getColor(editor))

    override fun getIgnoredColor(editor: Editor?): Color = grey(base.getIgnoredColor(editor))

    override fun getMarkerColor(editor: Editor?): Color? = base.getMarkerColor(editor)?.let(::grey)

    override fun toString(): String = "Quiet ${base.name}"

    companion object {
        private val types = ConcurrentHashMap<TextDiffType, QuietDiffType>()

        /** The grey type of [base], one instance per base type; a grey type is its own. */
        fun of(base: TextDiffType): QuietDiffType = base as? QuietDiffType ?: types.computeIfAbsent(base, ::QuietDiffType)

        /** [color] as a grey of the same luminance, keeping its alpha. */
        fun grey(color: Color): Color {
            val y = (0.299 * color.red + 0.587 * color.green + 0.114 * color.blue).toInt().coerceIn(0, 255)
            return Color(y, y, y, color.alpha)
        }
    }
}

/** A change of the SMART Diff viewer that lies only on quiet lines, drawn with a [QuietDiffType] (outline/36 R3 to R5). */
class QuietDiffChange(index: Int, fragment: LineFragment, isExcluded: Boolean, isSkipped: Boolean) :
    SimpleDiffChange(index, fragment, isExcluded, isSkipped) {

    override val diffType: TextDiffType
        get() = QuietDiffType.of(super.diffType)
}
