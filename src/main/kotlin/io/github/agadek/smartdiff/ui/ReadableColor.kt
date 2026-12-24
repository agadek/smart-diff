package io.github.agadek.smartdiff.ui

import java.awt.Color
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * A color of the same hue as another one, dark or light enough to be read on a background (outline/51 R2). The kinds'
 * line colors are made to sit behind code, so as text they are far too faint; this gives the text that goes with them.
 */
internal object ReadableColor {

    /** Text keeps up to this much OKLCH chroma, so labels are clearly colored without glowing. */
    private const val MAX_CHROMA = 0.16

    /** A line color is pale, so its text gets this many times its chroma. */
    private const val CHROMA_FACTOR = 2.0

    private const val STEPS = 24

    private data class Key(val color: Int, val background: Int, val contrast: Double)

    private val cache = ConcurrentHashMap<Key, Color>()

    /**
     * [color]'s hue at the lightness nearest to [background] that has a contrast ratio of at least [contrast] with it, or
     * the furthest lightness when none has.
     */
    fun of(color: Color, background: Color, contrast: Double): Color =
        cache.computeIfAbsent(Key(color.rgb, background.rgb, contrast)) { compute(color, background, contrast) }

    /** The WCAG contrast ratio of [a] and [b], from 1 to 21. */
    fun contrast(a: Color, b: Color): Double {
        val first = WordColor.luminance(a) + 0.05
        val second = WordColor.luminance(b) + 0.05
        return maxOf(first, second) / minOf(first, second)
    }

    private fun compute(color: Color, background: Color, contrast: Double): Color {
        val (_, a, b) = WordColor.toOklab(color)
        val chroma = (hypot(a, b) * CHROMA_FACTOR).coerceAtMost(MAX_CHROMA)
        val hue = atan2(b, a)
        // The end of the scale with more room: black on a light background, white on a dark one.
        var far = if (contrast(background, Color.BLACK) >= contrast(background, Color.WHITE)) 0.0 else 1.0
        var near = WordColor.toOklab(background)[0]
        fun at(lightness: Double) = WordColor.inGamut(lightness, chroma, hue)
        if (contrast(at(far), background) < contrast) return at(far)
        repeat(STEPS) {
            val middle = (near + far) / 2
            if (contrast(at(middle), background) >= contrast) far = middle else near = middle
        }
        return at(far)
    }
}
