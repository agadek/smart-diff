package io.github.agadek.smartdiff.ui

import java.awt.Color
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The word color of a change kind: its line color moved in OKLCH away from the editor background by the word highlight
 * contrast, with more chroma, kept inside sRGB (outline/41 R10, details § Word colors).
 */
internal object WordColor {

    /** The highest word highlight contrast, in lightness points (outline/41 R2). */
    const val MAX_CONTRAST = 40

    private const val GAMUT_STEPS = 24

    private data class Key(val line: Int, val background: Int, val contrast: Int)

    private val cache = ConcurrentHashMap<Key, Color>()

    /** The word color of [line] on [background] at [contrast] lightness points; [line] itself at 0. */
    fun of(line: Color, background: Color, contrast: Int): Color {
        val points = contrast.coerceIn(0, MAX_CONTRAST)
        if (points == 0) return line
        return cache.computeIfAbsent(Key(line.rgb, background.rgb, points)) { compute(line, background, points) }
    }

    private fun compute(line: Color, background: Color, contrast: Int): Color {
        val (l, a, b) = toOklab(line)
        val chroma = hypot(a, b)
        val hue = atan2(b, a)
        val lighter = toOklab(background)[0] < 0.5
        val lightness = (if (lighter) l + contrast / 100.0 else l - contrast / 100.0).coerceIn(0.0, 1.0)
        val color = inGamut(lightness, chroma * (1 + contrast / MAX_CONTRAST.toDouble()), hue)
        return Color(color.red, color.green, color.blue, line.alpha)
    }

    /** The OKLCH color of [lightness], [wanted] chroma and [hue], with less chroma when sRGB has no such color. */
    internal fun inGamut(lightness: Double, wanted: Double, hue: Double): Color {
        var rgb = fromOklab(lightness, wanted * cos(hue), wanted * sin(hue))
        if (!inGamut(rgb)) {
            var low = 0.0
            var high = wanted
            repeat(GAMUT_STEPS) {
                val mid = (low + high) / 2
                if (inGamut(fromOklab(lightness, mid * cos(hue), mid * sin(hue)))) low = mid else high = mid
            }
            rgb = fromOklab(lightness, low * cos(hue), low * sin(hue))
        }
        return Color(channel(rgb[0]), channel(rgb[1]), channel(rgb[2]))
    }

    private fun inGamut(rgb: DoubleArray): Boolean = rgb.all { it >= -EPSILON && it <= 1 + EPSILON }

    private fun channel(linear: Double): Int = (encode(linear.coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0) * 255).roundToInt()

    /** The relative luminance of [color], from 0 to 1 (WCAG). */
    internal fun luminance(color: Color): Double =
        0.2126 * decode(color.red / 255.0) + 0.7152 * decode(color.green / 255.0) + 0.0722 * decode(color.blue / 255.0)

    /** [color] in OKLab: lightness, a and b (Ottosson's matrices). */
    internal fun toOklab(color: Color): DoubleArray {
        val r = decode(color.red / 255.0)
        val g = decode(color.green / 255.0)
        val b = decode(color.blue / 255.0)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    /** Linear sRGB of an OKLab color, possibly outside 0..1. */
    private fun fromOklab(lightness: Double, a: Double, b: Double): DoubleArray {
        val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s,
        )
    }

    private fun decode(c: Double): Double = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun encode(c: Double): Double = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055

    private const val EPSILON = 1e-7
}
