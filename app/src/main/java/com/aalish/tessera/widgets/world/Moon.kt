package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---- where the moon is -------------------------------------------------------------------------------------------

/**
 * Angle between moon and sun along the ecliptic in degrees: 0 new, 90 first quarter, 180 full, 270 last quarter.
 * Low-precision series from the Astronomical Almanac, good to about a tenth of a degree, which is a few minutes
 * of phase.
 */
internal fun moonElongation(at: ZonedDateTime): Double {
    val jd = at.toInstant().toEpochMilli() / 86_400_000.0 + 2440587.5
    val d = jd - 2451545.0
    val t = d / 36525
    fun s(deg: Double) = sin(deg * PI / 180)
    val g = 357.528 + 0.9856003 * d
    val sun = 280.460 + 0.9856474 * d + 1.915 * s(g) + 0.020 * s(2 * g)
    val moon = 218.32 + 481267.881 * t + 6.29 * s(135.0 + 477198.87 * t) - 1.27 * s(259.3 - 413335.36 * t) + 0.66 * s(235.7 + 890534.22 * t) +
        0.21 * s(269.9 + 954397.74 * t) - 0.19 * s(357.5 + 35999.05 * t) - 0.11 * s(186.5 + 966404.03 * t)
    return ((moon - sun) % 360 + 360) % 360
}

internal fun moonLit(elong: Double): Double = (1 - cos(elong * PI / 180)) / 2

internal fun moonName(elong: Double): String {
    // A principal phase is a moment; give it the day around it.
    val w = 6.4
    return when {
        elong < w || elong > 360 - w -> "New moon"
        elong < 90 - w -> "Waxing crescent"
        elong < 90 + w -> "First quarter"
        elong < 180 - w -> "Waxing gibbous"
        elong < 180 + w -> "Full moon"
        elong < 270 - w -> "Waning gibbous"
        elong < 270 + w -> "Last quarter"
        else -> "Waning crescent"
    }
}

/** Days until the elongation next reaches [target] degrees. */
internal fun daysUntilPhase(from: ZonedDateTime, target: Double): Double {
    fun gap(t: ZonedDateTime) = ((moonElongation(t) - target) % 360 + 540) % 360 - 180   // -180..180, 0 at the target
    var prev = gap(from)
    if (abs(prev) < 0.05) return 0.0
    for (h in 1..(31 * 24)) {
        val g = gap(from.plusHours(h.toLong()))
        if (prev < 0 && g >= 0) return (h - 1 + (-prev) / (g - prev)) / 24.0
        prev = g
    }
    return 29.53
}

internal class MoonNow(val elong: Double, val daysToFull: Double) {
    val lit get() = moonLit(elong)
    val name get() = moonName(elong)
    val percent get() = (lit * 100).roundToInt()
    val untilFull: String get() = when {
        abs(elong - 180) < 6.4 -> "Full tonight"
        daysToFull < 1.5 -> "Full tomorrow"
        else -> "Full in ${daysToFull.roundToInt()} days"
    }
}

/** Gallery previews show a handsome gibbous moon; placed widgets show the real one. */
internal fun Scene.moonNow(): MoonNow =
    if (d.sample) MoonNow(128.0, (180 - 128) / 12.19) else MoonNow(moonElongation(d.now), daysUntilPhase(d.now, 180.0))

// ---- drawing ---------------------------------------------------------------------------------------------------

private class Mare(val x: Float, val y: Float, val r: Float, val a: Float)

// Rough map of the near side as seen from the northern hemisphere, in units of the radius.
private val MARIA = listOf(
    Mare(-0.56f, -0.08f, 0.34f, 0.30f),  // Procellarum
    Mare(-0.24f, -0.44f, 0.29f, 0.34f),  // Imbrium
    Mare(0.24f, -0.33f, 0.2f, 0.36f),    // Serenitatis
    Mare(0.41f, -0.07f, 0.22f, 0.36f),   // Tranquillitatis
    Mare(0.7f, -0.24f, 0.1f, 0.38f),     // Crisium
    Mare(0.64f, 0.12f, 0.14f, 0.3f),     // Fecunditatis
    Mare(0.43f, 0.25f, 0.09f, 0.3f),     // Nectaris
    Mare(-0.2f, 0.33f, 0.22f, 0.3f),     // Nubium
    Mare(-0.52f, 0.34f, 0.11f, 0.32f),   // Humorum
    Mare(0.02f, -0.74f, 0.14f, 0.2f),    // Frigoris
    Mare(-0.32f, 0.08f, 0.17f, 0.22f),   // Insularum
)
private val RAYS = listOf(Mare(-0.1f, 0.7f, 0.2f, 0.5f), Mare(-0.33f, -0.1f, 0.1f, 0.5f), Mare(-0.62f, -0.14f, 0.07f, 0.45f), Mare(-0.72f, -0.42f, 0.06f, 0.4f))
private val PITS = listOf(Mare(0.2f, 0.56f, 0.05f, 0f), Mare(0.48f, 0.5f, 0.04f, 0f), Mare(-0.02f, 0.5f, 0.035f, 0f), Mare(0.3f, 0.78f, 0.04f, 0f), Mare(-0.4f, 0.62f, 0.04f, 0f), Mare(0.06f, 0.2f, 0.035f, 0f), Mare(0.52f, -0.56f, 0.04f, 0f))

/**
 * The moon at [elong] degrees of elongation: a textured disc with the unlit part in shadow. The terminator is the
 * true half-ellipse, so crescents and gibbous moons have the right shape. [south] flips it for southern skies.
 */
internal fun Scene.moonDisc(x: Float, y: Float, r: Float, elong: Double, south: Boolean = false, halo: Boolean = true) {
    if (r <= 0.5f) return
    val white = 0xFFFFFFFF.toInt()
    if (halo && !lightBehind && r >= 12f) {
        val k = moonLit(elong).toFloat()
        circle(x, y, r * 1.34f, 0, radial(x, y, r * 1.34f, white.alpha(0.2f * k), white.alpha(0.07f * k), white.alpha(0f), stops = floatArrayOf(0.74f, 0.86f, 1f)))
    }
    val n = canvas.save()
    if (south) canvas.rotate(180f, x, y)
    val disc = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
    circle(x, y, r, 0, radial(x - r * 0.25f, y - r * 0.3f, r * 1.45f, 0xFFFCFAF2.toInt(), 0xFFE9E5D8.toInt(), 0xFFC6C1B4.toInt(), stops = floatArrayOf(0f, 0.55f, 1f)))
    clipped(disc) {
        val sea = 0xFF4E566B.toInt()
        for (m in MARIA) {
            val mx = x + m.x * r
            val my = y + m.y * r
            val mr = m.r * r * 1.5f
            circle(mx, my, mr, 0, radial(mx, my, mr, sea.alpha(m.a * 0.9f), sea.alpha(m.a * 0.55f), sea.alpha(0f), stops = floatArrayOf(0f, 0.5f, 1f)))
        }
        if (r >= 16f) {
            for (m in RAYS) {
                val mx = x + m.x * r
                val my = y + m.y * r
                val mr = m.r * r
                circle(mx, my, mr, 0, radial(mx, my, mr, white.alpha(m.a), white.alpha(m.a * 0.35f), white.alpha(0f), stops = floatArrayOf(0f, 0.35f, 1f)))
            }
        }
        if (r >= 30f) {
            for (m in PITS) {
                val mx = x + m.x * r
                val my = y + m.y * r
                val mr = m.r * r
                circle(mx, my, mr, 0x1A2A3040)
                arc(mx, my, mr, 100f, 170f, max1(r * 0.012f), white.alpha(0.4f))
            }
        }
        // The limb falls away from us, so it is a little darker.
        circle(x, y, r, 0, radial(x, y, r, 0, 0, 0x4D1A1C28, stops = floatArrayOf(0f, 0.7f, 1f)))
    }
    // Shadow side.
    val waxing = elong <= 180
    val e = if (waxing) elong else 360 - elong
    val rx = (r * cos(e * PI / 180)).toFloat()
    if (e < 179.5) {
        val rr = r + 0.6f
        val shadow = Path().apply {
            moveTo(x, y - rr)
            arcTo(RectF(x - rr, y - rr, x + rr, y + rr), -90f, -180f)
            val ax = abs(rx).coerceAtLeast(0.01f)
            arcTo(RectF(x - ax, y - rr, x + ax, y + rr), 90f, if (rx > 0) -180f else 180f)
            close()
        }
        val m = canvas.save()
        if (!waxing) canvas.scale(-1f, 1f, x, y)
        clipped(Path().apply { addCircle(x, y, r + 0.4f, Path.Direction.CW) }) { path(shadow, if (lightBehind) 0xEB232838.toInt() else 0xE60B0E19.toInt()) }
        canvas.restoreToCount(m)
    }
    canvas.restoreToCount(n)
    // A hairline keeps the dark side findable on black and the bright side on white.
    ring(x, y, r, max1(r * 0.01f), if (lightBehind) 0x1F000000 else 0x24FFFFFF)
}

private fun max1(v: Float) = if (v < 0.6f) 0.6f else v

// ---- widget ----------------------------------------------------------------------------------------------------

val moonSpec = WidgetSpec(
    id = "moon", name = "Moon", category = Category.Weather,
    blurb = "Tonight's moon, drawn to the real phase.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("disc", "Moon"), StyleSpec("lit", "Lit"), StyleSpec("week", "Week ahead")),
    options = listOf(OptionSpec.Toggle("south", "Southern hemisphere view", false)),
    refresh = Refresh.Hourly,
) {
    val m = moonNow()
    val south = cfg.flag("south", false)
    description = "${m.name}, ${m.percent} percent lit. ${m.untilFull}"
    tapAll(Action.Edit)
    val a = box
    when {
        // Too small for words: the moon alone says it.
        s < 64 || (w < 110 && h < 150) -> moonDisc(cx, cy, min(a.width(), a.height()) / 2, m.elong, south)
        style == "week" && a.width() >= 96 && a.height() >= 70 -> moonWeek(m, south)
        a.height() < 100 || (wide && a.height() < 150) -> moonRow(m, south, lit = style == "lit")
        style == "lit" -> moonLitFace(m, south)
        else -> moonHero(m, south)
    }
}

private fun Scene.moonHero(m: MoonNow, south: Boolean) {
    val a = box
    if (wide) {
        val r = min(a.height() / 2, a.width() * 0.26f)
        moonDisc(a.left + r, cy, r, m.elong, south)
        val x = a.left + r * 2 + min(24f, a.width() * 0.07f)
        val tw = a.right - x
        val size = fitParagraph(m.name, tw, a.height() * 0.5f, 16f, 34f, 600, Voice.Display, 1.02f)
        val ph = paragraph(m.name, x, 0f, tw, size, weight = 600, voice = show(size), lineHeight = 1.02f, maxLines = 2, measureOnly = true)
        val top = cy - (ph + 8 + 34) / 2
        paragraph(m.name, x, top, tw, size, weight = 600, voice = show(size), lineHeight = 1.02f, maxLines = 2)
        text("${m.percent}% lit", x, top + ph + 8 + 13, 14f, c.dim, maxW = tw)
        text(m.untilFull, x, top + ph + 8 + 31, 14f, c.dim, maxW = tw)
        return
    }
    val two = a.height() >= 150
    val ph = paragraph(m.name, 0f, 0f, a.width(), 15f, align = Align.Center, weight = 600, maxLines = 2, lineHeight = 1.15f, measureOnly = true)
    val textH = ph + if (two) 20f else 0f
    val r = min(a.width(), a.height() - textH - 10) / 2
    val top = a.top + (a.height() - textH - 10 - r * 2) / 2
    moonDisc(cx, top + r, r, m.elong, south)
    paragraph(m.name, a.left, a.bottom - textH - 2, a.width(), 15f, align = Align.Center, weight = 600, maxLines = 2, lineHeight = 1.15f)
    if (two) text("${m.percent}% lit", cx, a.bottom, 12.5f, c.dim, Align.Center, maxW = a.width())
}

/** Illumination as the headline number, the moon as a small companion. */
private fun Scene.moonLitFace(m: MoonNow, south: Boolean) {
    val a = box
    val r = min(a.width() * 0.2f, a.height() * 0.17f).coerceIn(13f, 44f)
    moonDisc(a.right - r, a.top + r, r, m.elong, south)
    val num = "${m.percent}"
    val nh = min(a.height() * 0.34f, a.width() * 0.4f)
    val size = fitValueUnit(num, "%", a.width(), nh, 600, 0.4f)
    val lines = if (a.height() >= 130) 2 else 1
    val base = a.bottom - (if (lines == 2) 40f else 21f)
    valueUnit(num, "%", a.left - size * 0.03f, base, size, weight = 600, unitScale = 0.4f)
    text(m.name, a.left, a.bottom - (if (lines == 2) 18f else 0f), shrink(m.name, a.width(), 14.5f, 600), weight = 600, maxW = a.width())
    if (lines == 2) text(m.untilFull, a.left, a.bottom, 12.5f, c.dim, maxW = a.width())
    text("Lit", a.left, base - digitH(size, 600) - 9, 12.5f, c.dim)
}

private fun Scene.moonRow(m: MoonNow, south: Boolean, lit: Boolean) {
    val a = box
    val r = min(a.height() / 2, 34f)
    moonDisc(a.left + r, cy, r, m.elong, south)
    val x = a.left + r * 2 + 12
    val tw = a.right - x
    if (a.height() < 56) { textMid(if (lit) "${m.percent}% lit" else m.name, x, cy, 14.5f, weight = 600, maxW = tw); return }
    val fits = measure(m.name, 12.5f, 600) <= tw
    if (lit) {
        text("${m.percent}%", x, cy + 1, 22f, weight = 600, voice = Voice.Display, maxW = tw)
        text(if (fits) m.name else "lit", x, cy + 18, 12.5f, c.dim, maxW = tw)
    } else if (measure(m.name, 13f, 600) > tw) {
        val hh = paragraph(m.name, x, 0f, tw, 14f, weight = 600, maxLines = 2, lineHeight = 1.1f, measureOnly = true)
        paragraph(m.name, x, cy - hh / 2, tw, 14f, weight = 600, maxLines = 2, lineHeight = 1.1f)
    } else {
        text(m.name, x, cy - 2, shrink(m.name, tw, 15.5f, 600, floor = 13f), weight = 600, maxW = tw)
        val right = if (tw > 190) m.untilFull else ""
        text("${m.percent}% lit", x, cy + 16, 12.5f, c.dim, maxW = tw)
        if (right.isNotEmpty()) text(right, a.right, cy + 16, 12.5f, c.dim, Align.End)
    }
}

/** The coming days side by side, today first. */
private fun Scene.moonWeek(m: MoonNow, south: Boolean) {
    val a = box
    val n = (a.width() / 33f).toInt().coerceIn(3, 7)
    val cw = a.width() / n
    val head = a.height() >= 130
    var top = a.top
    if (head) {
        val (size, face) = shrinkShow(m.name, a.width(), 19f, 600, 13f)
        text(m.name, a.left, a.top + 15, size, weight = 600, voice = face, maxW = a.width())
        val sub = "${m.percent}% lit, ${m.untilFull.replaceFirstChar { it.lowercase() }}"
        text(if (measure(sub, 12.5f) <= a.width()) sub else m.untilFull, a.left, a.top + 34, 12.5f, c.dim, maxW = a.width())
        top = a.top + 44
    }
    val moonsH = a.bottom - 20 - top
    val r = min(cw * 0.42f, moonsH / 2).coerceAtLeast(6f)
    for (i in 0 until n) {
        val t = d.now.plusDays(i.toLong())
        val e = if (d.sample) (m.elong + i * 12.19) % 360 else moonElongation(t)
        val x = a.left + cw * (i + 0.5f)
        moonDisc(x, top + moonsH / 2, r, e, south, halo = false)
        text(if (i == 0) "Now" else format("EEE", t), x, a.bottom, 11.5f, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500)
    }
}
