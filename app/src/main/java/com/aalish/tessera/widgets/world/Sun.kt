package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Sunrise, sunset and where the sun is between them. */
val sunSpec = WidgetSpec(
    id = "sun", name = "Sun", category = Category.Weather,
    blurb = "The sun's path today, and how long until it rises or sets.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("arc", "Path")),
    needs = setOf(Need.Weather), refresh = Refresh.Quarter,
) {
    val wx = d.weather
    val sun = wx?.let { sunNow(it) }
    if (wx == null || sun == null) { needs("add_location", "Choose a place", Action.Page("weather")); return@WidgetSpec }
    description = "${sun.nextName} at ${timeText(sun.nextAt)}, in ${span(sun.minsToNext)}. ${span(sun.dayMins)} of daylight"
    tapAll(Action.Page("weather"))
    val a = box
    when {
        w < 110 && h < 150 -> sunSmall(sun)
        w < 110 -> sunTower(sun)
        h < 112 -> sunRow(sun)
        else -> sunArcCard(sun, a)
    }
}

internal class SunNow(
    val rise: ZonedDateTime, val set: ZonedDateTime, val isDay: Boolean,
    /** Progress through the day (when [isDay]) or the night, 0..1. */
    val t: Float,
    val nextIsSet: Boolean, val nextAt: ZonedDateTime, val minsToNext: Int, val dayMins: Int,
) {
    val nextName get() = if (nextIsSet) "Sunset" else "Sunrise"
}

internal fun Scene.sunNow(wx: WeatherInfo): SunNow? {
    val today = wx.days.firstOrNull() ?: return null
    val now = d.now.toInstant().toEpochMilli()
    val sr = today.sunrise
    val ss = today.sunset
    if (ss <= sr) return null
    val dayMs = 86_400_000L
    val isDay = now in sr until ss
    val nextRise = if (now < sr) sr else wx.days.getOrNull(1)?.sunrise ?: (sr + dayMs)
    val next = if (isDay) ss else nextRise
    val t = when {
        isDay -> (now - sr).toFloat() / (ss - sr)
        now >= ss -> (now - ss).toFloat() / (nextRise - ss).coerceAtLeast(1)
        else -> (now - (ss - dayMs)).toFloat() / (sr - (ss - dayMs)).coerceAtLeast(1)
    }
    return SunNow(at(sr, wx.zone), at(ss, wx.zone), isDay, t.coerceIn(0f, 1f), isDay, at(next, wx.zone), ((next - now) / 60_000L).toInt(), ((ss - sr) / 60_000L).toInt())
}

/** The sun keeps its own colour, except in dots or where the user picked one: there it is the one thing that pops. */
private val Scene.sunColor get() = if (grainy) skyPop() else if (lightBehind) 0xFFFF9F0A.toInt() else 0xFFFFC233.toInt()

/** Arrow and time, e.g. the sunrise under the left foot of the arc. */
private fun Scene.footTime(up: Boolean, t: ZonedDateTime, x: Float, base: Float, end: Boolean, color: Int = c.dim, arrow: Boolean = true) {
    val s = timeText(t)
    val size = 12.5f
    val tw = measure(s, size, 600)
    val iw = if (arrow) size else 0f
    val l = if (end) x - tw - iw else x
    if (arrow) icon(if (up) "arrow_upward" else "arrow_downward", l + size / 2 - 1.5f, base - size * 0.36f, size * 1.08f, color)
    text(s, l + iw, base, size, color, weight = 600)
}

// ---- path --------------------------------------------------------------------------------------------------------

/**
 * Today from midnight to midnight as one line: over the horizon while the sun is up, under it at night. What is left of
 * the day is dimmer than what has passed. The day gets at least [share] of the width, or it would be a spike in small
 * widgets. Returns the x of sunrise and sunset and the y of the horizon.
 */
private fun Scene.sunPath(sun: SunNow, r: RectF, stroke: Float = 3f, share: Float = if (r.width() > r.height() * 2.6f) 0.56f else 0.72f): Triple<Float, Float, Float> {
    fun hour(t: ZonedDateTime) = t.hour + t.minute / 60f
    val rise = hour(sun.rise)
    val day = (sun.dayMins / 60f).coerceIn(0.5f, 23.5f)
    val now = hour(d.now.withZoneSameInstant(sun.rise.zone))
    // The night dips less than the day climbs; it only has to say "below".
    val down = 0.26f
    fun lift(h: Float): Float {
        val since = ((h - rise) % 24 + 24) % 24
        return if (since <= day) sin(PI * since / day).coerceAtLeast(0.0).pow(0.8).toFloat() else -down / (1 - down) * sin(PI * (since - day) / (24 - day)).toFloat()
    }
    val dusk = min(rise + day, 24f)
    val up = { h: Float -> h in rise..dusk }
    // Share of the width at an hour, and back.
    val wide = max(share, day / 24)
    val before = (1 - wide) * rise / (24 - day).coerceAtLeast(0.1f)
    fun along(h: Float) = when { h <= rise -> before * h / rise.coerceAtLeast(0.01f); h <= dusk -> before + wide * (h - rise) / day; else -> before + wide + (1 - before - wide) * (h - dusk) / (24 - dusk).coerceAtLeast(0.01f) }.coerceIn(0f, 1f)
    fun hourAt(f: Float) = when { f <= before -> rise * f / before.coerceAtLeast(0.001f); f <= before + wide -> rise + day * (f - before) / wide; else -> dusk + (24 - dusk) * (f - before - wide) / (1 - before - wide).coerceAtLeast(0.001f) }.coerceIn(0f, 24f)

    if (grainy) {
        val small = r.height() < 62
        val b = board(r, if (small) 4f else pitch)
        val rad = when { b.rows >= 11 -> 2; b.rows >= 7 -> 1; else -> 0 }
        val sky = ((b.rows - 1 - rad) * (1 - down)).toInt()
        val line = sky + rad
        fun hourOf(i: Int) = hourAt(i / (b.cols - 1f))
        val row = IntArray(b.cols) { (line - lift(hourOf(it)) * sky).roundToInt().coerceIn(0, b.rows - 1) }
        val sx = (along(now) * (b.cols - 1)).roundToInt().coerceIn(rad, b.cols - 1 - rad)
        val sy = row[sx].coerceIn(rad, b.rows - 1 - rad)
        fill(b) { i, j ->
            val dx = abs(i - sx)
            val dy = abs(j - sy)
            // A round sun with a ring of darkness around it, so the line never touches it.
            val inside = dx <= rad && dy <= rad && (rad < 2 || dx + dy < rad * 2)
            val near = dx <= rad + 1 && dy <= rad + 1 && dx + dy < rad * 2 + 2
            val from = if (i > 0) row[i - 1] else row[i]
            val on = j == row[i] || (j > min(from, row[i]) && j < max(from, row[i]))
            when {
                inside -> sunColor
                near -> 0
                on && !up(hourOf(i)) -> c.faint
                on -> if (hourOf(i) <= now) c.text else c.dim
                j == line -> c.track
                else -> 0
            }
        }
        return Triple(b.x0 + along(rise) * (b.cols - 1) * b.pitch, b.x0 + along(dusk) * (b.cols - 1) * b.pitch, b.y(line))
    }

    val sr = (r.height() * 0.1f).coerceIn(5f, 10f)
    val sky = (r.height() - sr * 1.4f) * (1 - down)
    val hy = r.top + sr + sky
    fun x(h: Float) = r.left + stroke / 2 + (r.width() - stroke) * along(h)
    fun y(h: Float) = hy - lift(h) * sky
    fun part(from: Float, to: Float, color: Int) {
        if (to <= from) return
        val n = max(2, ((to - from) * 6).toInt())
        strokePath(Path().apply { for (i in 0..n) { val h = from + (to - from) * i / n; if (i == 0) moveTo(x(h), y(h)) else lineTo(x(h), y(h)) } }, stroke, color)
    }
    val set = dusk
    rect(RectF(r.left, hy - 0.6f, r.right, hy + 0.6f), c.track)
    part(0f, rise, c.track); part(set, 24f, c.track)
    part(rise, set, c.faint)
    if (now > rise) part(rise, min(now, set), c.text)
    val nx = x(now).coerceIn(r.left + sr, r.right - sr)
    circle(nx, y(now), sr + 3.5f, if (c.clear || c.bg ushr 24 < 250) 0 else c.bg)
    circle(nx, y(now), sr, if (sun.isDay) sunColor else c.dim)
    return Triple(x(rise), x(set), hy)
}

private fun Scene.sunArcCard(sun: SunNow, a: RectF) {
    val count = span(sun.minsToNext)
    val roomy = a.width() >= 220
    val size = fit(count, a.width() * (if (roomy) 0.56f else 1f), min(32f, a.height() * 0.17f), 600)
    val dh = digitH(size, 600)
    text("${sun.nextName} in", a.left, a.top + 10, 13.5f, c.dim, weight = 500)
    text(count, a.left - if (grainy) 0f else size * 0.03f, a.top + 20 + dh, size, weight = 600, voice = show(size))
    if (roomy) {
        text("Daylight", a.right, a.top + 10, 13.5f, c.dim, Align.End, 500)
        text(span(sun.dayMins), a.right, a.top + 29, 13.5f, c.text, Align.End, 600)
    }
    val head = a.top + 20 + dh + 12
    // Tall cards keep the path in proportion and let the space gather above it.
    val foot = a.bottom - if (roomy) 0f else 20f
    val ph = min(foot - head, a.width() * 0.72f)
    val low = foot - (foot - head - ph) / 2
    val (rx, sx, hy) = sunPath(sun, RectF(a.left, low - ph, a.right, low))
    if (roomy) {
        val base = hy + 10 + digitH(12.5f, 600, Voice.Label)
        footTime(true, sun.rise, rx + 14, base, end = false, arrow = false)
        footTime(false, sun.set, sx - 14, base, end = true, arrow = false)
    } else {
        val arrows = a.width() >= 124
        footTime(true, sun.rise, a.left, a.bottom, end = false, color = if (!sun.nextIsSet) c.text else c.dim, arrow = arrows)
        footTime(false, sun.set, a.right, a.bottom, end = true, color = if (sun.nextIsSet) c.text else c.dim, arrow = arrows)
    }
}

/** How far through the daylight we are. At night the sun waits at the end it set at, or the end it will rise from. */
private fun Scene.dayShare(sun: SunNow) = if (sun.isDay) sun.t.coerceAtLeast(0.01f) else if (d.now.isAfter(sun.set)) 1f else 0.01f

// ---- small sizes ---------------------------------------------------------------------------------------------------

private fun Scene.clockText(t: ZonedDateTime) = if (d.use24h) format("HH:mm", t) else format("h:mm", t)

private fun Scene.sunRow(sun: SunNow) {
    val a = box
    if (a.width() < 240) {
        // The path, and under it the one time that matters.
        val fs = 13f
        sunPath(sun, RectF(a.left, a.top, a.right, a.bottom - 20), 2.5f)
        text(sun.nextName, a.left, a.bottom, fs, c.dim)
        text(timeText(sun.nextAt), a.right, a.bottom, fs, align = Align.End, weight = 600)
        return
    }
    val count = span(sun.minsToNext)
    val tw = a.width() * 0.38f
    val size = fit(count, tw, a.height() * 0.4f, 600)
    val dh = digitH(size, 600)
    if (a.height() >= 52) {
        text("${sun.nextName} in", a.left, cy - dh / 2 - 1, 12.5f, c.dim, maxW = tw)
        text(count, a.left, cy + dh / 2 + 9, size, weight = 600, voice = show(size))
    } else textMid(count, a.left, cy, size, weight = 600, voice = show(size))
    sunPath(sun, RectF(a.left + tw + 18, a.top, a.right, a.bottom), 2.5f)
}

private fun Scene.sunSmall(sun: SunNow) {
    val a = box
    val t = clockText(sun.nextAt)
    if (min(a.width(), a.height()) < 70) {
        // Too small for a path: the sun, and an arrow that says whether it comes or goes.
        val fs = snug("10:08", a.width() - 11, 15f, 600)
        val k = min(a.width(), a.height() - 21).coerceAtLeast(12f)
        val top = cy - (k + 19) / 2
        sky(Sky.Clear, true, cx, top + k / 2, k)
        val tw = measure(t, fs, 600)
        val l = cx - (tw + 11) / 2
        icon(if (sun.nextIsSet) "arrow_downward" else "arrow_upward", l + 4, top + k + 19 - digitH(fs, 600, Voice.Label) / 2, 12f, c.dim)
        text(t, l + 11, top + k + 19, fs, weight = 600)
        return
    }
    val size = fit(t, a.width(), a.height() * 0.28f, 600)
    val dh = digitH(size, 600)
    val ph = min(a.height() - dh - 9, a.width() * 0.8f)
    val top = a.top + (a.height() - ph - dh - 9) / 2
    sunPath(sun, RectF(a.left, top, a.right, top + ph), 2.5f)
    text(t, cx, top + ph + 9 + dh, size, align = Align.Center, weight = 600, voice = show(size))
}

/** Sunset at the top, sunrise at the bottom, and the day rising between them. */
private fun Scene.sunTower(sun: SunNow) {
    val a = box
    val size = fit("10:08", a.width(), 20f, 600)
    val dh = digitH(size, 600)
    for (i in 0..1) {
        val col = if ((i == 1) == sun.nextIsSet) c.text else c.dim
        text(clockText(if (i == 0) sun.rise else sun.set), cx, if (i == 1) a.top + dh else a.bottom, size, col, Align.Center, 600, show(size))
    }
    val r = RectF(cx - 3.5f, a.top + dh + 12, cx + 3.5f, a.bottom - dh - 12)
    if (r.height() < 24) return
    val f = dayShare(sun)
    meter(r, f, if (sun.isDay) c.text else c.track, tip = c.pop)
    if (!grainy) circle(cx, lerp(r.bottom, r.top, f).coerceIn(r.top + 7, r.bottom - 7), 7f, if (sun.isDay) sunColor else c.dim)
}
