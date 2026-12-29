package com.aalish.tessera.core.color

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Perceptual colour helpers. Lightness is expressed as a CIE L* "tone" (0-100) so contrast is predictable. */
class Oklch(val l: Double, val c: Double, val h: Double)

private fun toLinear(v: Int): Double {
    val s = v / 255.0
    return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
}

private fun fromLinear(v: Double): Int {
    val s = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
    return (s * 255.0 + 0.5).toInt().coerceIn(0, 255)
}

fun Int.toOklch(): Oklch {
    val r = toLinear(this shr 16 and 255)
    val g = toLinear(this shr 8 and 255)
    val b = toLinear(this and 255)
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val ll = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    var h = atan2(bb, a) * 180 / PI
    if (h < 0) h += 360.0
    return Oklch(ll, hypot(a, bb), h)
}

private fun linearRgb(l: Double, c: Double, h: Double, out: DoubleArray): Boolean {
    val a = c * cos(h * PI / 180)
    val b = c * sin(h * PI / 180)
    val lp = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val mp = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val sp = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    out[0] = 4.0767416621 * lp - 3.3077115913 * mp + 0.2309699292 * sp
    out[1] = -1.2684380046 * lp + 2.6097574011 * mp - 0.3413193965 * sp
    out[2] = -0.0041960863 * lp - 0.7034186147 * mp + 1.7076147010 * sp
    val e = 1e-4
    return out.all { it >= -e && it <= 1 + e }
}

/** Relative luminance (0-1). */
fun Int.luminance(): Double =
    0.2126 * toLinear(this shr 16 and 255) + 0.7152 * toLinear(this shr 8 and 255) + 0.0722 * toLinear(this and 255)

fun toneToY(t: Double): Double = if (t > 8) ((t + 16) / 116).pow(3) else t / 903.3
fun Int.tone(): Double {
    val y = luminance()
    return if (y > 0.008856) 116 * cbrt(y) - 16 else 903.3 * y
}

fun contrast(a: Int, b: Int): Double {
    val x = a.luminance() + 0.05
    val y = b.luminance() + 0.05
    return if (x > y) x / y else y / x
}

/** Colour of the given hue and tone, with chroma reduced only as far as sRGB requires. */
fun toneColor(hue: Double, chroma: Double, tone: Double): Int {
    if (tone <= 0) return 0xFF000000.toInt()
    if (tone >= 100) return 0xFFFFFFFF.toInt()
    val y = toneToY(tone)
    val rgb = DoubleArray(3)
    fun solve(c: Double): Boolean {
        var lo = 0.0
        var hi = 1.0
        repeat(22) {
            val mid = (lo + hi) / 2
            linearRgb(mid, c, hue, rgb)
            val yy = 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]
            if (yy < y) lo = mid else hi = mid
        }
        return linearRgb((lo + hi) / 2, c, hue, rgb)
    }
    if (!solve(chroma)) {
        var lo = 0.0
        var hi = chroma
        repeat(12) {
            val mid = (lo + hi) / 2
            if (solve(mid)) lo = mid else hi = mid
        }
        solve(lo)
    }
    return (0xFF shl 24) or (fromLinear(rgb[0]) shl 16) or (fromLinear(rgb[1]) shl 8) or fromLinear(rgb[2])
}

fun Int.alpha(a: Float): Int = (this and 0xFFFFFF) or (((this ushr 24) * a.coerceIn(0f, 1f) + 0.5f).toInt() shl 24)

fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * t + 0.5f).toInt().coerceIn(0, 255)
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}
