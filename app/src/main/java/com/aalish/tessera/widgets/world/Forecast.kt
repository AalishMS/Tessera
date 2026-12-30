package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What is coming: the next hours as a curve, or the week as ranges, lying down or standing up. */
val forecastSpec = WidgetSpec(
    id = "forecast", name = "Forecast", category = Category.Weather,
    blurb = "The hours ahead as a curve, or the week on one temperature scale.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("curve", "Hours"), StyleSpec("week", "Week"), StyleSpec("days", "Columns")),
    options = listOf(
        OptionSpec.Choice("icons", "Icons", listOf("color" to "Colour", "mono" to "Mono"), "color"),
        OptionSpec.Choice("span", "Hours shown", listOf("12" to "12 hours", "24" to "24 hours", "48" to "2 days"), "24"),
    ),
    needs = setOf(Need.Weather), refresh = Refresh.Hourly,
) {
    val wx = d.weather
    if (wx == null) { needs("add_location", "Choose a place", Action.Page("weather")); return@WidgetSpec }
    description = "Forecast for ${wx.place}. Today ${deg(wx.hi())} and ${deg(wx.lo())}"
    tapAll(Action.Page("weather"))
    val a = box
    when {
        w < 110 && style == "curve" -> wxSmall(wx)
        w < 110 && h < 150 -> nextDay(wx)
        style == "week" -> weekRows(wx, if (a.height() < 60) RectF(a.left, a.top - 2, a.right, a.bottom + 2) else a)
        style == "days" -> dayColumns(wx, a)
        else -> curveFace(wx)
    }
}

private fun Scene.dayLabel(i: Int, date: String, short: Boolean = false): String =
    if (i == 0 && !short) "Today" else format("EEE", runCatching { LocalDate.parse(date) }.getOrDefault(d.today.plusDays(i.toLong())).atStartOfDay(d.now.zone))

/** One cell of the week: tomorrow, which the weather widget does not show. */
private fun Scene.nextDay(wx: WeatherInfo) {
    val dp = wx.days.getOrNull(1) ?: run { wxSmall(wx); return }
    val a = box
    val named = a.height() >= 50
    if (named) text(dayLabel(1, dp.date), cx, a.top + 9, 12.5f, c.dim, Align.Center, 600)
    val top = a.top + if (named) 14f else 0f
    val size = fit(deg(dp.hi), a.width(), (a.bottom - top) * 0.32f, 600)
    val dh = digitH(size, 600)
    temp(dp.hi, cx, a.bottom - dh / 2, size, align = Align.Center, weight = 600)
    val isz = min(a.width(), a.bottom - dh - 5 - top)
    sky(dp.sky, true, cx, top + isz / 2, isz, mono = cfg.opt("icons", "color") == "mono")
}

// ---- hours: a temperature curve with rain underneath ----------------------------------------------------------------

private fun Scene.curveFace(wx: WeatherInfo) {
    val a = box
    val hours = cfg.num("span", 24).coerceIn(6, 47)
    val few = if (a.width() < 200) min(hours, 12) else hours
    if (a.height() < 126) {
        // A strip: the number, then the shape of the day.
        if (a.width() < 220) { curve(wx, a, few); return }
        val t = deg(wx.temp)
        val size = fit(t, a.width() * 0.26f, a.height() * 0.5f, 600)
        val tw = temp(wx.temp, a.left, cy, size, weight = 600)
        curve(wx, RectF(a.left + tw + 18, a.top, a.right, a.bottom), hours)
        return
    }
    val t = deg(wx.temp)
    val size = fit(t, a.width() * 0.4f, min(30f, a.height() * 0.17f), 600)
    val dh = digitH(size, 600)
    val tw = temp(wx.temp, a.left, a.top + dh / 2, size, weight = 600)
    val base = a.top + dh
    val left = a.left + tw + 12
    val change = nextRain(wx)
    if (a.width() >= 220) {
        val sw = text(wx.sky.label, left, base, 14f, c.dim, weight = 500, maxW = a.right - left)
        if (change != null && a.right - left - sw >= measure(change, 14f, 500) + 12) text(change, a.right, base, 14f, c.dim, Align.End, 500)
    } else {
        val isz = min(30f, a.right - left)
        if (isz >= 16) skyQuiet(wx.sky, wx.day, a.right - isz / 2, a.top + dh / 2, isz)
    }
    val y0 = base + 12
    if (a.height() >= 330 && a.width() >= 124) {
        val split = y0 + min((a.bottom - y0) * 0.44f, a.width() * 0.62f)
        curve(wx, RectF(a.left, y0, a.right, split), few)
        weekRows(wx, RectF(a.left, split + 16, a.right, a.bottom), quiet = true)
    } else curve(wx, RectF(a.left, y0, a.right, a.bottom), few, skies = a.height() >= 230)
}

private fun Scene.curve(wx: WeatherInfo, r: RectF, hours: Int, skies: Boolean = false) {
    val pts = wx.hours.take(hours + 1)
    val n = pts.size
    if (n < 2 || r.width() < 20) return
    val fs = 11.5f
    val plot = RectF(r.left, r.top + if (skies) 32f else 0f, r.right, r.bottom - 17)
    val lo = pts.minOf { it.temp }
    val span = max(pts.maxOf { it.temp } - lo, 3.0)
    val rainy = pts.any { it.rainChance >= 20 }
    fun tempAt(f: Float): Double {
        val p = (f * (n - 1)).coerceIn(0f, n - 1f)
        val i = p.toInt().coerceAtMost(n - 2)
        return pts[i].temp + (pts[i + 1].temp - pts[i].temp) * (p - i)
    }

    // Hours along the foot: as many as fit, first one is now, none cut off at the ends.
    val room = max(measure("12 pm", fs), measure("Now", fs, 700)) + 16
    val count = (plot.width() / room).toInt().coerceIn(1, 6)
    val every = ceil((n - 1) / count.toDouble()).toInt().let { raw -> listOf(1, 2, 3, 4, 6, 8, 12).firstOrNull { it >= raw } ?: raw }
    var taken = -99f
    for (i in 0 until n step every) {
        val s = if (i == 0) "Now" else hourText(at(pts[i].time, wx.zone))
        val wt = if (i == 0) 700 else 500
        val half = measure(s, fs, wt) / 2
        val x = (plot.left + plot.width() * i / (n - 1)).coerceIn(r.left + half, r.right - half)
        // The last hour is pulled in from the edge; drop it when that makes it crowd its neighbour.
        if (x - half < taken + 9) continue
        taken = x + half
        text(s, x, r.bottom, fs, if (i == 0) c.text else c.dim, Align.Center, wt)
        if (skies) skyQuiet(pts[i].sky, pts[i].day, x.coerceIn(r.left + 11, r.right - 11), r.top + 11, 22f)
    }

    // Only the warmest and the coldest hour are worth a number; the first one is in the headline.
    val peaks = listOf(pts.indices.maxBy { pts[it].temp }, pts.indices.minBy { pts[it].temp }).distinct()
    val ns = 12.5f
    val nh = digitH(ns, 600, Voice.Label)
    val headroom = nh + if (grainy) 6 + pitch * 1.4f else 8f
    // In dots and pixels the coldest hour has its number under the line, where nothing comes between the two.
    val floor = (plot.height() * (if (rainy) 0.24f else 0.08f)).let { if (grainy && plot.height() >= 64) max(it, nh + 9) else it }
    val y1 = plot.top + headroom
    val y2 = plot.bottom - floor
    fun py(t: Double) = y2 - ((t - lo) / span).toFloat() * (y2 - y1)
    fun peakBox(i: Int, y: Float): RectF {
        val tw = measure(deg(pts[i].temp), ns, 600)
        val x = (plot.left + plot.width() * i / (n - 1)).coerceIn(plot.left + tw / 2, plot.right - tw / 2)
        return RectF(x - tw / 2, y - nh, x + tw / 2, y)
    }

    if (grainy) {
        val b = board(plot, (pitch * 0.8f).coerceAtLeast(4f))
        val row = IntArray(b.cols) { i -> ((py(tempAt(i / (b.cols - 1f))) - b.y0) / b.pitch).roundToInt().coerceIn(0, b.rows - 1) }
        val wet = IntArray(b.cols) { i -> pts[(i / (b.cols - 1f) * (n - 1)).roundToInt()].rainChance.let { if (it < 15) 0 else ceil(it / 100f * floor / b.pitch).toInt().coerceAtLeast(1) } }
        val labels = peaks.mapNotNull { i ->
            val col = (i * (b.cols - 1f) / (n - 1)).roundToInt()
            if (i == peaks.last() && peaks.size == 2 && plot.height() >= 64) {
                val at = peakBox(i, 0f)
                val under = ((b.col(at.left) - 1).coerceAtLeast(0)..(b.col(at.right) + 1).coerceAtMost(b.cols - 1)).maxOf { row[it] }
                val low = peakBox(i, b.y(under) + b.mark / 2 + 4 + nh)
                return@mapNotNull if (i != 0 && low.left < b.x(3)) null else i to low
            }
            val at = peakBox(i, 0f)
            // Clear the highest part of the line under the whole number, not only its middle.
            val over = ((b.col(at.left) - 2).coerceAtLeast(0)..(b.col(at.right) + 2).coerceAtMost(b.cols - 1)).minOf { row[it] }.coerceAtMost(row[col])
            val box = peakBox(i, b.y(over) - b.mark / 2 - 4)
            if (box.top < r.top - 6 || (i != 0 && box.left < b.x(3))) null else i to box
        }
        val holes = labels.map { RectF(it.second.left - 1, it.second.top - 1, it.second.right + 1, it.second.bottom + 1) }
        val big = b.rows >= 12
        fun now(i: Int, j: Int): Boolean = if (big) { val dj = abs(j - row[1]); i <= 2 && dj <= 1 } else i == 0 && j == row[0]
        fill(b) { i, j ->
            // The line stays connected: a steep step fills the rows between two columns.
            val from = if (i > 0) row[i - 1] else row[i]
            val on = j == row[i] || (j > min(from, row[i]) && j < max(from, row[i]))
            when { now(i, j) -> c.pop; on -> c.text; b.under(i, j, holes) -> 0; j >= b.rows - wet[i] -> c.dim; else -> c.track }
        }
        for ((i, box) in labels) text(deg(pts[i].temp), box.left, box.bottom, ns, c.text, weight = 600)
        return
    }

    val inset = 5f
    fun px(i: Int) = plot.left + inset + (plot.width() - inset * 2) * i / (n - 1)
    rect(RectF(plot.left, plot.bottom - 1, plot.right, plot.bottom), c.track)
    val bw = ((plot.width() / (n - 1)) * 0.5f).coerceIn(2f, 8f)
    for (i in 0 until n) {
        val ch = pts[i].rainChance
        if (ch >= 15) rect(RectF(px(i) - bw / 2, plot.bottom - floor * ch / 100f, px(i) + bw / 2, plot.bottom), c.faint, min(bw / 2, 2f))
    }
    strokePath(Shapes.smooth(List(n) { px(it) to py(pts[it].temp) }), 3f, c.text)
    circle(px(0), py(pts[0].temp), 5.5f, c.pop)
    for (i in peaks) {
        val box = peakBox(i, 0f).let { at ->
            // Above the highest part of the line under the whole number.
            val over = pts.indices.filter { px(it) > at.left - plot.width() / (n - 1) && px(it) < at.right + plot.width() / (n - 1) }.minOf { py(pts[it].temp) }
            peakBox(i, over - 7)
        }
        if (i != 0 && box.left < px(0) + 10) continue
        text(deg(pts[i].temp), box.left, box.bottom, ns, c.text, weight = 600)
    }
}

/**
 * A temperature range on the week's shared scale, along [r]'s longer side. [now] marks the current reading, 0..1 on the
 * same scale. In dots and pixels all ranges of a widget share their columns, because [r] always has the same length.
 */
private fun Scene.range(r: RectF, from: Float, to: Float, now: Float?) {
    val across = r.width() >= r.height()
    val th = min(r.width(), r.height())
    if (grainy) {
        val b = if (across) board(r, th / MARK) else {
            val cell = crisp(th / MARK)
            val m = markOf(cell)
            val rows = ((r.height() - m) / cell + 0.01f).toInt() + 1
            Board(cell, 1, rows, crisp(r.centerX() - m / 2) + m / 2, crisp(r.centerY() - ((rows - 1) * cell + m) / 2) + m / 2, m)
        }
        val n = if (across) b.cols else b.rows
        val i0 = (from * (n - 1)).roundToInt()
        val i1 = (to * (n - 1)).roundToInt()
        val at = now?.let { (it * (n - 1)).roundToInt().coerceIn(i0, i1) } ?: -1
        val flat = if (across) Board(b.pitch, b.cols, 1, b.x0, crisp(r.centerY() - b.mark / 2) + b.mark / 2, b.mark) else b
        fill(flat) { i, j -> val k = if (across) i else n - 1 - j; when (k) { at -> c.pop; in i0..i1 -> c.text; else -> c.track } }
        return
    }
    val len = max(r.width(), r.height()) - th
    fun part(p0: Float, p1: Float) = if (across) RectF(r.left + len * p0, r.top, r.left + len * p1 + th, r.bottom) else RectF(r.left, r.bottom - len * p1 - th, r.right, r.bottom - len * p0)
    rect(r, c.track, th / 2)
    rect(part(from, to), if (now != null) c.text else c.dim, th / 2)
    if (now != null) part(now.coerceIn(from, to), now.coerceIn(from, to)).let { circle(it.centerX(), it.centerY(), th / 2 + 2f, c.pop) }
}

// ---- week: one row per day on a shared scale -------------------------------------------------------------------------

/** [quiet] keeps the pop colour out of it, for faces that spend it elsewhere. */
internal fun Scene.weekRows(wx: WeatherInfo, r: RectF, quiet: Boolean = false) {
    val n = min(wx.days.size, (r.height() / 21f).toInt())
    if (n <= 0) return
    val rh = min(r.height() / n, 44f)
    val top = r.top + (r.height() - rh * n) / 2
    val days = wx.days.take(n)
    val lo = days.minOf { it.lo }
    val span = max(days.maxOf { it.hi } - lo, 1.0)
    fun f(t: Double) = ((t - lo) / span).toFloat().coerceIn(0f, 1f)
    val fs = if (rh >= 26) 14f else 13f
    val numW = days.maxOf { max(measure(deg(it.hi), fs, 600), measure(deg(it.lo), fs, 600)) }
    val icons = r.width() >= 200
    // A strip one icon wide has room for a letter per day.
    val slim = r.width() < numW + measure("Wed", fs, 700) + 18
    fun name(i: Int) = dayLabel(i, days[i].date, short = !icons).let { if (slim) it.take(1) else it }
    val dayW = days.indices.maxOf { measure(name(it), fs, 700) } + 8
    val isz = min(rh * 0.94f, 26f)
    val rain = r.width() >= 270 && days.any { it.rainChance >= 30 }
    val b0 = r.left + dayW + (if (icons) isz + 12 else 0f) + (if (rain) measure("100%", 11.5f, 600) + 4 else 0f) + numW + 10
    val b1 = r.right - numW - 10
    val bars = b1 - b0 >= 24
    for ((i, dp) in days.withIndex()) {
        val y = top + rh * (i + 0.5f)
        val today = i == 0
        val day = name(i)
        if (today && !bars && !quiet && slim) textMid(day, r.left, y, fs, c.pop, weight = 700)
        else if (today && !bars && !quiet) nowLabel(day, r.left, y + digitH(fs, 700, Voice.Label) / 2, fs, Align.Start)
        else textMid(day, r.left, y, fs, if (today) c.text else c.dim, weight = if (today) 700 else 500, maxW = r.width() * 0.4f)
        if (icons) skyQuiet(dp.sky, true, r.left + dayW + isz / 2, y, isz)
        if (rain && dp.rainChance >= 30) textMid("${dp.rainChance}%", r.left + dayW + isz + 8, y, 11.5f, c.dim, weight = 600)
        textMid(deg(dp.hi), r.right, y, fs, c.text, Align.End, 600)
        if (bars) {
            textMid(deg(dp.lo), b0 - 10, y, fs, c.dim, Align.End, 500)
            // In dots and pixels a degree is worth at least one mark, or different days would draw the same bar.
            val th = (if (rh >= 30) 6f else 5f).let { if (grainy) min(it, (b1 - b0) / (span.toFloat() + 1) * MARK).coerceAtLeast(2.2f) else it }
            range(RectF(b0, y - th / 2, b1, y + th / 2), f(dp.lo), f(dp.hi), if (today && !quiet) f(wx.temp) else null)
        } else if (r.width() >= dayW + numW * 2 + 6) textMid(deg(dp.lo), r.right - numW - 6, y, fs, c.dim, Align.End, 500)
    }
}

// ---- columns: the week standing up -------------------------------------------------------------------------------------

private fun Scene.dayColumns(wx: WeatherInfo, a: RectF) {
    val n = min(wx.days.size, ((a.width() + 2) / 33f).toInt().coerceAtLeast(1))
    if (n <= 0) return
    val days = wx.days.take(n)
    val cw = a.width() / n
    val lo = days.minOf { it.lo }
    val span = max(days.maxOf { it.hi } - lo, 1.0)
    fun f(t: Double) = ((t - lo) / span).toFloat().coerceIn(0f, 1f)
    val label = a.height() >= 64
    val low = a.height() >= 84
    val bar = a.height() >= 140
    val isz = min(cw * 0.76f, if (bar) 36f else min(32f, a.height() * 0.4f))
    for ((i, dp) in days.withIndex()) {
        val x = a.left + cw * (i + 0.5f)
        var y = a.top
        val today = i == 0
        if (label) { val day = dayLabel(i, dp.date, short = true)
            if (today && !bar) nowLabel(day, x, y + 10, 12f) else text(day, x, y + 10, 12f, if (today) c.text else c.dim, Align.Center, if (today) 700 else 500)
            y += 16 }
        val hang = measure("°", 14.5f, 600) / 2
        if (bar) {
            skyQuiet(dp.sky, true, x, y + isz / 2 + 2, isz)
            y += isz + 8
            text(deg(dp.hi), x + hang, y + 11, 14.5f, c.text, Align.Center, 600)
            val th = 6f
            range(RectF(x - th / 2, y + 19, x + th / 2, a.bottom - 18), f(dp.lo), f(dp.hi), if (today) f(wx.temp) else null)
            text(deg(dp.lo), x + hang, a.bottom, 13f, c.dim, Align.Center, 500)
        } else {
            val bottomH = if (low) 34f else 16f
            skyQuiet(dp.sky, true, x, (y + a.bottom - bottomH) / 2, min(isz, a.bottom - bottomH - y - 2).coerceAtLeast(12f))
            text(deg(dp.hi), x + hang, a.bottom - (if (low) 17f else 0f), 14.5f, if (today && !label) c.pop else c.text, Align.Center, 600)
            if (low) text(deg(dp.lo), x + hang, a.bottom, 12.5f, c.dim, Align.Center, 500)
        }
    }
}
