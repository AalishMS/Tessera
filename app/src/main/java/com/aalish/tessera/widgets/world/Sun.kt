package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Sunrise, sunset and where the sun is between them. */
val sunSpec = WidgetSpec(
    id = "sun", name = "Sun", category = Category.Weather,
    blurb = "The sun's path today, and how long until it rises or sets.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("arc", "Arc"), StyleSpec("dial", "Day dial"), StyleSpec("times", "Times")),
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
        style == "dial" -> sunDial(sun)
        style == "times" -> sunTimes(sun)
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

private fun Scene.gold() = if (lightBehind) 0xFFFF9D0A.toInt() else 0xFFFFC13D.toInt()
private fun Scene.goldLight() = if (lightBehind) 0xFFFFC83A.toInt() else 0xFFFFE68A.toInt()

/** The sun as a glowing disc; [dim] when it is below the horizon. */
private fun Scene.sunDot(x: Float, y: Float, r: Float, dim: Boolean = false) {
    val g = gold()
    if (!dim) circle(x, y, r * 2.6f, 0, radial(x, y, r * 2.6f, g.alpha(0.36f), g.alpha(0.12f), g.alpha(0f), stops = floatArrayOf(0.3f, 0.62f, 1f)))
    circle(x, y, r, 0, linear(x - r, y - r, x + r, y + r, goldLight().alpha(if (dim) 0.55f else 1f), g.alpha(if (dim) 0.55f else 1f)))
}

/** "6:12" with a small "am" after it when the clock is 12-hour. Returns the width. [x] is the start, or the end when [end]. */
private fun Scene.bigTime(t: ZonedDateTime, x: Float, base: Float, size: Float, color: Int, end: Boolean = false, weight: Int = 600): Float {
    val main = if (d.use24h) format("HH:mm", t) else format("h:mm", t)
    val suffix = if (d.use24h) "" else format("a", t).lowercase()
    val ss = (size * 0.42f).coerceAtLeast(11f)
    val mw = measure(main, size, weight, show(size))
    val sw = if (suffix.isEmpty()) 0f else measure(suffix, ss, 600) + size * 0.08f
    val l = if (end) x - mw - sw else x
    text(main, l, base, size, color, weight = weight, voice = show(size))
    if (suffix.isNotEmpty()) text(suffix, l + mw + size * 0.08f, base, ss, color.alpha(0.8f), weight = 600)
    return mw + sw
}

private fun Scene.fitBigTime(maxW: Float, maxH: Float, weight: Int = 600): Float {
    var size = fit(if (d.use24h) "20:08" else "10:08", maxW, maxH, weight)
    if (!d.use24h) repeat(3) {
        val total = measure("10:08", size, weight, show(size)) + measure("pm", (size * 0.42f).coerceAtLeast(11f), 600) + size * 0.08f
        if (total > maxW) size *= maxW / total
    }
    return size
}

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

// ---- arc ---------------------------------------------------------------------------------------------------------

/** The day's path over a horizon. [r] spans the arc; its bottom edge is the horizon. */
private fun Scene.sunPath(sun: SunNow, r: RectF, stroke: Float = 3f) {
    val hy = r.bottom
    val mx = r.centerX()
    val rx = r.width() / 2 - 5
    val ry = min(r.height() - 8, rx * 1.1f).coerceAtLeast(6f)
    val oval = RectF(mx - rx, hy - ry, mx + rx, hy + ry)
    line(r.left, hy, r.right, hy, 1.3f, c.track)
    strokePath(Path().apply { arcTo(oval, 180f, 180f, true) }, stroke, c.track)
    val sr = (ry * 0.13f).coerceIn(5.5f, 11f)
    if (sun.isDay) {
        val a = PI * sun.t
        val sx = mx - rx * cos(a).toFloat()
        val sy = hy - ry * sin(a).toFloat()
        val wedge = Path().apply { moveTo(mx - rx, hy); arcTo(oval, 180f, 180f * sun.t, false); lineTo(sx, hy); close() }
        path(wedge, 0, linear(0f, hy - ry, 0f, hy, c.accent.alpha(0.26f), c.accent.alpha(0.03f)))
        strokePath(Path().apply { arcTo(oval, 180f, 180f * sun.t, true) }, stroke, c.accent)
        sunDot(sx, sy, sr)
    } else {
        // Night: the sun rests half sunk at the foot it will rise from, or has just set behind.
        val sx = if (sun.nextIsSet || sun.t > 0.5f) mx - rx else mx + rx
        clipped(Path().apply { addRect(r.left - 20, hy - ry - 20, r.right + 20, hy - 0.6f, Path.Direction.CW) }) { sunDot(sx, hy + sr * 0.25f, sr, dim = true) }
    }
}

private fun Scene.sunArcCard(sun: SunNow, a: RectF) {
    val head = "${sun.nextName} in"
    val count = span(sun.minsToNext)
    val roomy = a.width() >= 220
    val size = fit(count, a.width() * (if (roomy) 0.5f else 1f), min(22f, a.height() * 0.15f), 600)
    text(head, a.left, a.top + 11, 13.5f, c.dim, weight = 500)
    text(count, a.left - size * 0.03f, a.top + 20 + digitH(size, 600), size, weight = 600, voice = show(size))
    if (roomy) {
        text("Daylight", a.right, a.top + 11, 13.5f, c.dim, Align.End)
        text(span(sun.dayMins), a.right, a.top + 20 + digitH(size, 600), min(size, 18f), c.text, Align.End, 600, Voice.Display)
    }
    val headH = 24 + digitH(size, 600)
    var arcTop = a.top + headH + 6
    val hy = a.bottom - 22
    if (!roomy && hy - arcTop - a.width() / 2 >= 58) {
        // Tall and narrow: daylight takes the gap under the countdown instead of the corner it has no room for.
        text("Daylight", a.left, arcTop + 20, 13.5f, c.dim, weight = 500)
        text(span(sun.dayMins), a.left, arcTop + 41, 18f, weight = 600, voice = Voice.Display)
        arcTop += 48
    }
    val inset = if (roomy) a.width() * 0.06f else 0f
    sunPath(sun, RectF(a.left + inset, arcTop, a.right - inset, hy))
    val arrows = a.width() >= 124
    footTime(true, sun.rise, a.left, a.bottom, end = false, color = if (!sun.nextIsSet) c.text else c.dim, arrow = arrows)
    footTime(false, sun.set, a.right, a.bottom, end = true, color = if (sun.nextIsSet) c.text else c.dim, arrow = arrows)
}

// ---- day dial ---------------------------------------------------------------------------------------------------

private fun hourAngle(t: ZonedDateTime) = ((t.hour + t.minute / 60f) / 24f * 360f + 180f) % 360f

/** 24 hours as a ring: noon at the top, midnight at the bottom, the lit stretch in the accent. */
private fun Scene.dayRing(sun: SunNow, x: Float, y: Float, r: Float) {
    val sw = (r * 0.13f).coerceIn(4f, 11f)
    val rr = r - sw / 2 - 2
    ring(x, y, rr, sw, c.track)
    val a0 = hourAngle(sun.rise)
    val sweep = sun.dayMins / 1440f * 360f
    arc(x, y, rr, a0, sweep, sw, c.accent)
    if (r >= 60) for (i in 0 until 8) {
        val deg = i * 45f
        rotated(deg, x, y) { line(x, y - rr + sw / 2 + 4, x, y - rr + sw / 2 + (if (i % 2 == 0) 9f else 6.5f), 1.3f, c.faint) }
    }
    val na = hourAngle(d.now) * PI / 180
    sunDot(x + rr * sin(na).toFloat(), y - rr * cos(na).toFloat(), (sw * 0.95f).coerceAtLeast(5f), dim = !sun.isDay)
}

private fun Scene.sunDial(sun: SunNow) {
    val a = box
    val side = sideCard(a)
    val footH = if (!side && a.height() >= 170) 26f else 0f
    val r = if (side) min(a.height() / 2, a.width() * 0.26f) else min(a.width() / 2, (a.height() - footH) / 2)
    val x = if (side) a.left + r else cx
    val y = if (side) cy else a.top + (a.height() - footH) / 2
    dayRing(sun, x, y, r)
    val inner = r * 1.18f
    val size = fitBigTime(inner, r * 0.3f)
    val dh = digitH(size, 600)
    val mainW = measure(if (d.use24h) format("HH:mm", sun.nextAt) else format("h:mm", sun.nextAt), size, 600, Voice.Display) +
        if (d.use24h) 0f else measure(format("a", sun.nextAt).lowercase(), (size * 0.42f).coerceAtLeast(11f), 600) + size * 0.08f
    if (r >= 44) text(sun.nextName, x, y - dh / 2 - 7, 12.5f, c.dim, Align.Center)
    bigTime(sun.nextAt, x - mainW / 2, y + dh / 2, size, c.text)
    if (r >= 44) text("in ${span(sun.minsToNext)}", x, y + dh / 2 + 17, 12.5f, c.dim, Align.Center)
    if (side) {
        val tx = a.left + r * 2 + min(26f, a.width() * 0.08f)
        val rows = listOf("Sunrise" to timeText(sun.rise), "Sunset" to timeText(sun.set), "Daylight" to span(sun.dayMins))
        val rh = min(a.height() / 3, 44f)
        val top = cy - rh * 1.5f
        rows.forEachIndexed { i, (k, v) ->
            val my = top + rh * (i + 0.5f)
            text(k, tx, my - 4, 12.5f, c.dim, maxW = a.right - tx)
            text(v, tx, my + 14, 16.5f, c.text, weight = 600, voice = show(16.5f), maxW = a.right - tx)
        }
    } else if (a.height() >= 170) {
        footTime(true, sun.rise, a.left, a.bottom, end = false, arrow = a.width() >= 124)
        footTime(false, sun.set, a.right, a.bottom, end = true, arrow = a.width() >= 124)
    }
}

// ---- times -------------------------------------------------------------------------------------------------------

/** Daylight as a bar with the sun riding along it. */
private fun Scene.dayBar(sun: SunNow, l: Float, r: Float, y: Float) {
    val th = 5f
    rect(RectF(l, y - th / 2, r, y + th / 2), c.track, th / 2)
    if (sun.isDay) {
        val sx = lerp(l, r, sun.t).coerceIn(l + 5, r - 5)
        rect(RectF(l, y - th / 2, sx, y + th / 2), c.accent, th / 2)
        sunDot(sx, y, 6.5f)
    } else sunDot(if (sun.nextIsSet || sun.t > 0.5f) l + 5 else r - 5, y, 5.5f, dim = true)
}

private fun Scene.sunTimes(sun: SunNow) {
    val a = box
    val riseC = if (!sun.nextIsSet) c.text else c.dim
    val setC = if (sun.nextIsSet) c.text else c.dim
    val foot = a.height() >= 110
    val footH = if (foot) 40f else 0f
    if (wideCard(a)) {
        val colW = a.width() / 2 - 10
        val size = fitBigTime(colW, min(a.height() * 0.24f, 40f))
        val dh = digitH(size, 600)
        val mid = a.top + (a.height() - footH) / 2
        val base = mid + dh / 2 + 9
        for ((i, k) in listOf("Sunrise", "Sunset").withIndex()) {
            val x = if (i == 0) a.left else a.left + a.width() / 2 + 10
            val col = if (i == 0) riseC else setC
            icon("wb_twilight", x + 9, base - dh - 21, 19f, if (col == c.text) c.accent else c.faint, true)
            text(k, x + 24, base - dh - 16, 13.5f, c.dim, weight = 500)
            bigTime(if (i == 0) sun.rise else sun.set, x - size * 0.03f, base, size, col)
        }
        if (foot) {
            dayBar(sun, a.left, a.right, a.bottom - 26)
            text("${span(sun.dayMins)} of daylight", a.left, a.bottom, 12.5f, c.dim, maxW = a.width() * 0.5f)
            text("${sun.nextName} in ${span(sun.minsToNext)}", a.right, a.bottom, 12.5f, c.dim, Align.End, maxW = a.width() * 0.5f - 8)
        }
    } else {
        val rows = (a.height() - footH) / 2
        val size = fitBigTime(a.width(), min(rows * 0.4f, 34f))
        val dh = digitH(size, 600)
        for ((i, k) in listOf("Sunrise", "Sunset").withIndex()) {
            val top = a.top + rows * i
            val col = if (i == 0) riseC else setC
            text(k, a.left, top + 11, 13f, c.dim, weight = 500)
            bigTime(if (i == 0) sun.rise else sun.set, a.left - size * 0.03f, top + 19 + dh, size, col)
        }
        if (foot) {
            dayBar(sun, a.left, a.right, a.bottom - 24)
            val t = "${sun.nextName} in ${span(sun.minsToNext)}"
            text(if (measure(t, 12.5f) <= a.width()) t else "In ${span(sun.minsToNext)}", a.left, a.bottom, 12.5f, c.dim, maxW = a.width())
        }
    }
}

// ---- small sizes ---------------------------------------------------------------------------------------------------

private fun Scene.sunRow(sun: SunNow) {
    val a = box
    val count = span(sun.minsToNext)
    val two = a.height() >= 52
    val roomy = a.width() >= 240
    val tw = if (roomy) a.width() * 0.42f else a.width()
    if (style == "times" && roomy) {
        val size = fitBigTime(a.width() / 2 - 16, min(a.height() * 0.34f, 26f))
        val dh = digitH(size, 600)
        for (i in 0..1) {
            val x = if (i == 0) a.left else a.left + a.width() / 2 + 6
            val col = if ((i == 1) == sun.nextIsSet) c.text else c.dim
            if (two) text(if (i == 0) "Sunrise" else "Sunset", x, cy - dh / 2 - 1, 12.5f, c.dim)
            bigTime(if (i == 0) sun.rise else sun.set, x, if (two) cy + dh / 2 + 9 else cy + dh / 2, size, col)
        }
        return
    }
    val size = fit(count, tw, min(a.height() * 0.36f, 26f), 600)
    val dh = digitH(size, 600)
    if (two) {
        text("${sun.nextName} in", a.left, cy - dh / 2 - 1, 12.5f, c.dim, maxW = tw)
        text(count, a.left - size * 0.03f, cy + dh / 2 + 9, size, weight = 600, voice = show(size))
    } else textMid(count, a.left, cy, size, weight = 600, voice = show(size))
    if (!roomy) return
    val x0 = a.left + tw + 12
    if (style == "dial") dayRing(sun, a.right - a.height() / 2, cy, a.height() / 2)
    else sunPath(sun, RectF(x0, a.top + 2, a.right, a.bottom - 4), 2.5f)
}

private fun Scene.sunSmall(sun: SunNow) {
    val a = box
    val t = if (d.use24h) format("HH:mm", sun.nextAt) else format("h:mm", sun.nextAt)
    if (s < 64) {
        icon("wb_twilight", cx, cy - s * 0.16f, s * 0.4f, c.accent, true)
        fit(t, w - 12, s * 0.19f, 600).let { textMid(t, cx, cy + s * 0.26f, it, align = Align.Center, weight = 600, voice = show(it), maxW = w - 8) }
        return
    }
    val isz = min(a.width() * 0.5f, a.height() * 0.36f)
    icon("wb_twilight", cx, a.top + isz / 2 + 2, isz, c.accent, true)
    val size = fit(t, a.width(), min(18f, a.height() * 0.22f), 600)
    textMid(t, cx, a.bottom - 17 - digitH(size, 600) / 2, size, align = Align.Center, weight = 600, voice = show(size))
    text(sun.nextName, cx, a.bottom, 11.5f, c.dim, Align.Center, maxW = a.width())
}

private fun Scene.sunTower(sun: SunNow) {
    val a = box
    val size = fitBigTime(a.width(), 16f)
    val dh = digitH(size, 600)
    for (i in 0..1) {
        val top = if (i == 0) a.top else a.bottom - dh - 20
        val col = if ((i == 1) == sun.nextIsSet) c.text else c.dim
        val t = if (i == 0) sun.rise else sun.set
        val main = if (d.use24h) format("HH:mm", t) else format("h:mm", t)
        text(if (i == 0) "Rise" else "Set", cx, top + 10, 11.5f, c.dim, Align.Center)
        text(main, cx, top + 18 + dh, size, col, Align.Center, 600, show(size))
    }
    val y0 = a.top + dh + 34
    val y1 = a.bottom - dh - 36
    if (y1 - y0 > 24) {
        rect(RectF(cx - 2.5f, y0, cx + 2.5f, y1), c.track, 2.5f)
        if (sun.isDay) { val sy = lerp(y0, y1, sun.t); rect(RectF(cx - 2.5f, y0, cx + 2.5f, sy), c.accent, 2.5f); sunDot(cx, sy, 6f) }
        else sunDot(cx, if (sun.nextIsSet || sun.t > 0.5f) y0 + 4 else y1 - 4, 5f, dim = true)
    }
}
