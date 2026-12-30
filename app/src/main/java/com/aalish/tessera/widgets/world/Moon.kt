package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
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
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
    if (d.posed) MoonNow(128.0, (180 - 128) / 12.19) else MoonNow(moonElongation(d.now), daysUntilPhase(d.now, 180.0))

// ---- drawing ---------------------------------------------------------------------------------------------------

private class Mare(val x: Float, val y: Float, val r: Float)

// Rough map of the dark plains on the near side as seen from the northern hemisphere, in units of the radius.
private val MARIA = listOf(
    Mare(-0.56f, -0.1f, 0.27f),   // Procellarum
    Mare(-0.66f, 0.1f, 0.15f),
    Mare(-0.26f, -0.45f, 0.27f),  // Imbrium
    Mare(-0.46f, -0.3f, 0.2f),
    Mare(0.22f, -0.36f, 0.19f),   // Serenitatis
    Mare(0.38f, -0.09f, 0.21f),   // Tranquillitatis
    Mare(0.7f, -0.27f, 0.1f),     // Crisium
    Mare(0.62f, 0.12f, 0.14f),    // Fecunditatis
    Mare(0.41f, 0.24f, 0.1f),     // Nectaris
    Mare(-0.18f, 0.32f, 0.19f),   // Nubium
    Mare(-0.5f, 0.35f, 0.11f),    // Humorum
    Mare(-0.28f, 0.06f, 0.14f),   // Insularum
)

/** How much of a dark plain covers the point, 0..1, with [soft] of falloff at the shore. */
private fun mare(x: Float, y: Float, soft: Float): Float = MARIA.maxOf { ((it.r + soft / 2 - hypot(x - it.x, y - it.y)) / soft).coerceIn(0f, 1f) }

/**
 * The moon at [elong] degrees of elongation. The terminator is the true half-ellipse, so crescents and gibbous moons have
 * the right shape. [south] flips it for southern skies. Dots and pixels compute every mark, so all phases are there and not
 * just the eight principal ones.
 */
internal fun Scene.moonDisc(x: Float, y: Float, r: Float, elong: Double, south: Boolean = false) {
    if (r <= 0.5f) return
    if (grainy) moonMarks(x, y, r, elong, south) else moonFlat(x, y, r, elong, south)
}

/**
 * A halftone moon. In dots the light is in the size of the dots: full on the highlands, smaller on the plains and towards
 * the shadow, a pinprick on the night side. In pixels it is three flat tones, dithered where they meet. On a light panel
 * the marks are ink instead of light, so everything turns round and the night side is the heavy one.
 */
private fun Scene.moonMarks(x: Float, y: Float, r: Float, elong: Double, south: Boolean) {
    val want = when { r >= 50 -> pitch; r >= 26 -> 3.5f; else -> 3f }
    val cell = max(crisp(want), 2 / u)
    val n = floor(2 * r / cell + 0.01f).toInt().coerceAtLeast(5).let { if (it % 2 == 0) it - 1 else it }
    val half = n / 2
    val limb = n / 2f
    // The middle of a cell, with the cell itself on whole pixels.
    val x0 = crisp(x - cell / 2) + cell / 2
    val y0 = crisp(y - cell / 2) + cell / 2
    val shore = max(0.1f, 1.4f / limb)
    // Small moons are about the phase; too much geography only makes them noisy.
    val plains = if (r >= 32) 0.6f else 0.3f
    val waxing = elong <= 180
    val k = cos((if (waxing) elong else 360 - elong) * PI / 180).toFloat()
    val paper = lightBehind
    val sizes = when { !dotted -> floatArrayOf(1f, 1f, 1f); paper -> floatArrayOf(0.9f, 0.68f, 0.56f, 0.44f, 0.32f); else -> floatArrayOf(0.3f, 0.42f, 0.58f, 0.74f, 0.9f) }
    val inks = when {
        dotted -> IntArray(5) { if (it == 0 && !paper) c.faint else c.text }
        paper -> intArrayOf(c.text, if (c.clear) c.faint else c.track, if (c.clear) 0xFFFFFFFF.toInt() else c.tile)
        else -> intArrayOf(c.track, c.dim, c.text)
    }
    val xy = Array(sizes.size) { FloatArray(n * n * 2) }
    val count = IntArray(sizes.size)
    for (j in -half..half) for (i in -half..half) {
        if (hypot(i.toFloat(), j.toFloat()) > limb - 0.05f) continue
        // Position on the disc with north up and the sun to the right.
        val px = i / limb * if (south) -1 else 1
        val py = j / limb * if (south) -1 else 1
        val sunward = if (waxing) px else -px
        val edge = k * sqrt((1 - py * py).coerceAtLeast(0f))
        val depth = sunward - edge
        val level = if (depth <= 0f) 0 else {
            // Light comes in at a slant near the shadow and squarely further in.
            val light = (0.35f + depth * 1.9f).coerceAtMost(1f) * (1 - plains * mare(px, py, shore))
            if (dotted) 1 + (light * 3.99f - 0.6f).roundToInt().coerceIn(0, 3)
            else if (light + (BAYER[(j and 1) * 2 + (i and 1)] - 0.375f) * 0.36f > 0.66f) 2 else 1
        }
        xy[level][count[level]++] = x0 + i * cell
        xy[level][count[level]++] = y0 + j * cell
    }
    for (l in sizes.indices) marks(xy[l], count[l], cell * sizes[l], inks[l])
}

private val BAYER = floatArrayOf(0f, 0.5f, 0.75f, 0.25f)

/** Flat moon: a pale disc, darker plains, and a plain dark night side. */
private fun Scene.moonFlat(x: Float, y: Float, r: Float, elong: Double, south: Boolean) {
    val light = lightBehind
    val n = canvas.save()
    if (south) canvas.rotate(180f, x, y)
    val disc = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
    circle(x, y, r, if (light) 0xFF3B4050.toInt() else 0xFF2E313B.toInt())
    val waxing = elong <= 180
    val e = if (waxing) elong else 360 - elong
    val ax = abs(r * cos(e * PI / 180)).toFloat().coerceAtLeast(0.01f)
    val lit = Path().apply {
        // Down the bright limb and back up along the terminator.
        moveTo(x, y - r)
        arcTo(RectF(x - r, y - r, x + r, y + r), -90f, 180f)
        arcTo(RectF(x - ax, y - r, x + ax, y + r), 90f, if (e <= 90) -180f else 180f)
        close()
    }
    if (!waxing) canvas.scale(-1f, 1f, x, y)
    if (e > 0.5) {
        val seas = Path()
        for (m in MARIA) seas.op(Path().apply { addCircle(x + (if (waxing) m.x else -m.x) * r, y + m.y * r, m.r * r, Path.Direction.CW) }, Path.Op.UNION)
        seas.op(disc, Path.Op.INTERSECT)
        seas.op(lit, Path.Op.INTERSECT)
        path(lit, if (light) 0xFFF1E3BE.toInt() else 0xFFF3EDDD.toInt())
        path(seas, if (light) 0xFFDCCA9D.toInt() else 0xFFD3CCBB.toInt())
    }
    canvas.restoreToCount(n)
}

// ---- widget ----------------------------------------------------------------------------------------------------

val moonSpec = WidgetSpec(
    id = "moon", name = "Moon", category = Category.Weather,
    blurb = "Tonight's moon, drawn to the real phase.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("disc", "Moon"), StyleSpec("week", "Week ahead")),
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
        s < 64 || (w < 110 && h < 150) -> moonDisc(cx, cy, min(w, h) / 2 - min(pad, 7f), m.elong, south)
        style == "week" && a.width() >= 90 -> moonWeek(m, south)
        a.height() < 100 || (wide && a.height() < 150) -> moonRow(m, south)
        else -> moonHero(m, south)
    }
}

/** "Full in 4 days" with the 4 standing out. */
private fun Scene.countdown(m: MoonNow, x: Float, base: Float, size: Float, color: Int, align: Align = Align.Start, maxW: Float = Float.MAX_VALUE) {
    val from = m.untilFull.indexOf("to")
    text(m.untilFull, x, base, snug(m.untilFull, maxW, size, 600), color, align, 600, maxW = maxW) { s, i -> s[i].isDigit() || (from >= 0 && i >= from) }
}

private fun Scene.moonHero(m: MoonNow, south: Boolean) {
    val a = box
    if (w > h * 1.25f && a.width() >= 170) {
        val r = min(h / 2 - pad * 0.8f, a.width() * 0.29f)
        moonDisc(a.left + r, cy, r, m.elong, south)
        val x = a.left + r * 2 + min(26f, a.width() * 0.08f)
        val tw = a.right - x
        // Sized by its longest word, so a name breaks between words or not at all.
        val size = min(fitParagraph(m.name, tw, a.height() * 0.5f, 13f, 26f, 600, Voice.Display, 1.06f), m.name.split(' ').minOf { fit(it, tw, 99f, 600) })
        val ph = paragraph(m.name, x, 0f, tw, size, weight = 600, voice = show(size), lineHeight = 1.06f, maxLines = 2, measureOnly = true)
        val top = cy - (ph + 8 + 34) / 2
        paragraph(m.name, x, top, tw, size, weight = 600, voice = show(size), lineHeight = 1.06f, maxLines = 2)
        countdown(m, x, top + ph + 8 + 13, 14f, c.dim, maxW = tw)
        text("${m.percent}% lit", x, top + ph + 8 + 32, 14f, c.dim, maxW = tw)
        return
    }
    // The moon takes the whole width; the words get what is left, and nothing if that is too little.
    val round = round
    val side = if (round) a.width() else w - pad * 1.3f
    val two = a.height() >= side + 44
    val textH = if (two) 44f else 27f
    val r = min(side, (if (round) a.height() else h - pad * 1.4f) - textH) / 2
    val top = if (round) a.top else pad * 0.65f
    val free = (a.bottom - textH - top - r * 2).coerceAtLeast(0f)
    moonDisc(cx, top + free / 2 + r, r, m.elong, south)
    if (two) text(m.name, cx, a.bottom - 20, snug(m.name, a.width(), 15f, 600), weight = 600, align = Align.Center)
    countdown(m, cx, a.bottom, if (two) 13f else 15.5f, if (two) c.dim else c.text, Align.Center, a.width())
}

private fun Scene.moonRow(m: MoonNow, south: Boolean) {
    val a = box
    val r = min(h / 2 - min(pad, 7f), 44f)
    if (a.width() - r * 2 - 14 < m.name.split(' ').maxOf { measure(it, 13f, 600) }) { moonDisc(cx, cy, r, m.elong, south); return }
    moonDisc(a.left + r, cy, r, m.elong, south)
    val x = a.left + r * 2 + 14
    val tw = a.right - x
    if (a.height() < 52) { textMid(m.name, x, cy, 14.5f, weight = 600, maxW = tw); return }
    if (measure(m.name, 13f, 600) > tw) {
        // Two words, two lines, and the countdown gives way.
        val hh = paragraph(m.name, x, 0f, tw, 14f, weight = 600, maxLines = 2, lineHeight = 1.12f, measureOnly = true)
        paragraph(m.name, x, cy - hh / 2, tw, 14f, weight = 600, maxLines = 2, lineHeight = 1.12f)
        return
    }
    val size = shrink(m.name, tw, 18f, 600, floor = 13f)
    text(m.name, x, cy - 2, size, weight = 600, maxW = tw)
    countdown(m, x, cy + 17, 13f, c.dim, maxW = tw)
    if (tw > 210) text("${m.percent}% lit", a.right, cy + 17, 13f, c.dim, Align.End)
}

/** The coming days side by side, today first. */
private fun Scene.moonWeek(m: MoonNow, south: Boolean) {
    val a = box
    val head = a.height() >= 130
    var top = a.top
    if (head) {
        val roomy = a.width() >= 220
        val (size, face) = snugShow(m.name, if (roomy) a.width() * 0.55f else a.width(), 19f)
        text(m.name, a.left, a.top + 14, size, weight = 600, voice = face)
        if (roomy) text(m.untilFull, a.right, a.top + 14, 13f, c.dim, Align.End, 500)
        top = a.top + 30
    }
    // A full week per row where it fits; otherwise the arrangement that shows the most moon.
    val space = a.bottom - top
    fun radius(n: Int) = min(a.width() / n * 0.45f, 34f)
    fun rowsFor(n: Int) = ((space + 6) / (radius(n) * 2 + 25)).toInt().coerceIn(1, 3)
    val n = if (a.width() >= 280) 7 else (2..(a.width() / 38).toInt().coerceIn(2, 6)).maxBy { n -> min(radius(n), (space / rowsFor(n) - 21) / 2).let { it * it * n * rowsFor(n) } }
    val cw = a.width() / n
    val r0 = radius(n)
    val rows = rowsFor(n)
    val rh = (a.bottom - top) / rows
    // Stacked rows keep each name clearly nearer its own moon than the one below.
    val under = if (rows == 1) 19f else 16f
    val r = min(r0, (rh - if (rows == 1) 24 else 28) / 2).coerceAtLeast(6f)
    for (i in 0 until n * rows) {
        val t = d.now.plusDays(i.toLong())
        val e = if (d.posed) (m.elong + i * 12.19) % 360 else moonElongation(t)
        val x = a.left + cw * (i % n + 0.5f)
        // Rows stand on the bottom edge, so the last labels line up with the padding.
        val base = a.bottom - rh * (rows - 1 - i / n)
        val lift = if (rows == 1) (rh - 21 - r * 2) * 0.35f else 0f
        moonDisc(x, base - under - lift - r, r, e, south)
        if (i == 0) nowLabel(format("EEE", t), x, base - lift * 0.6f, 11.5f)
        else text(format("EEE", t), x, base - lift * 0.6f, 11.5f, c.dim, Align.Center, 500)
    }
}
