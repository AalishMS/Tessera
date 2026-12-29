package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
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
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** What is coming: the next hours as a curve, or the week as range bars or columns. */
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
        w < 110 && (style == "curve" || h < 150) -> wxSmall(wx, Ink(c.text, c.dim, c.faint))
        style == "week" -> weekRows(wx, if (a.height() < 60) RectF(a.left, a.top - 2, a.right, a.bottom + 2) else a)
        style == "days" -> dayColumns(wx, a)
        else -> curveFace(wx)
    }
}

private fun Scene.dayLabel(i: Int, date: String, short: Boolean = false): String =
    if (i == 0) (if (short) "Now" else "Today") else format("EEE", runCatching { LocalDate.parse(date) }.getOrDefault(d.today.plusDays(i.toLong())).atStartOfDay(d.now.zone))

// ---- hours: a temperature curve with rain underneath ----------------------------------------------------------------

private fun Scene.curveFace(wx: WeatherInfo) {
    val a = box
    val hours = cfg.num("span", 24).coerceIn(6, 47)
    if (a.height() < 62) {
        // A strip: the number, then the shape of the day.
        val t = deg(wx.temp)
        val size = fit(t, a.width() * 0.3f, a.height() * 0.5f, 600)
        val tw = temp(wx.temp, a.left, cy, size, weight = 600)
        curve(wx, RectF(a.left + tw + 12, a.top + 4, a.right, a.bottom - 4), hours, labels = false, icons = false)
        return
    }
    val head = a.height() >= 126
    if (head) {
        val t = deg(wx.temp)
        val tw = text(t, a.left, a.top + 17, 24f, weight = 600, voice = Voice.Display)
        val hw = if (a.width() >= 220) hiLo(wx, a.right, a.top + 16, 13f, Align.End) else 0f
        val room = a.width() - tw - hw - 22
        if (measure(wx.sky.label, 14f) <= room) text(wx.sky.label, a.left + tw + 9, a.top + 16, 14f, c.dim, weight = 500)
        else if (hw == 0f) skyIcon(wx.sky, wx.day, a.right - 13, a.top + 9, 28f)
    }
    val few = if (a.width() < 200) min(hours, 12) else hours
    if (a.height() >= 330 && a.width() >= 124) {
        val split = a.top + 32 + min((a.height() - 32) * 0.46f, a.width() * 0.62f)
        curve(wx, RectF(a.left, a.top + 32, a.right, split), few, labels = true, icons = false)
        weekRows(wx, RectF(a.left, split + 14, a.right, a.bottom))
        return
    }
    curve(wx, RectF(a.left, a.top + if (head) 32f else 0f, a.right, a.bottom), few, labels = true, icons = a.height() >= 210)
}

private fun Scene.curve(wx: WeatherInfo, r: RectF, hours: Int, labels: Boolean, icons: Boolean) {
    val pts = wx.hours.take(hours + 1)
    val n = pts.size
    if (n < 2 || r.width() < 20) return
    val inset = if (labels) 19f else 3f
    val plot = RectF(r.left + inset, r.top + (if (labels) 20f else 2f) + (if (icons) 30f else 0f), r.right - inset, r.bottom - if (labels) 19f else 2f)
    val lo = pts.minOf { it.temp }
    val hi = pts.maxOf { it.temp }
    val span = max(hi - lo, 2.0)
    val floor = plot.height() * (if (labels) 0.3f else 0.12f)
    fun px(i: Int) = plot.left + plot.width() * i / (n - 1)
    fun py(t: Double) = plot.bottom - floor - ((t - lo) / span).toFloat() * (plot.height() - floor)

    // Chance of rain as quiet bars on the floor of the chart.
    val step = plot.width() / (n - 1)
    val bw = (step * 0.46f).coerceIn(2f, 7f)
    for (i in 0 until n) {
        val ch = pts[i].rainChance
        if (ch < 15) continue
        val bh = max(plot.height() * 0.5f * ch / 100f, bw)
        rect(RectF(px(i) - bw / 2, plot.bottom - bh, px(i) + bw / 2, plot.bottom), c.accent3.alpha(0.3f + 0.5f * ch / 100f), bw / 2)
    }

    val line = Shapes.smooth(List(n) { px(it) to py(pts[it].temp) })
    val area = Path(line).apply { lineTo(plot.right, plot.bottom); lineTo(plot.left, plot.bottom); close() }
    path(area, 0, linear(0f, plot.top, 0f, plot.bottom, c.accent.alpha(0.3f), c.accent.alpha(0.02f)))
    strokePath(line, if (labels) 2.4f else 2f, c.accent)

    if (!labels) { circle(px(0), py(pts[0].temp), 3.2f, c.accent); return }
    val count = (plot.width() / 48f).toInt().coerceAtLeast(1)
    val raw = ceil((n - 1) / count.toDouble()).toInt().coerceAtLeast(1)
    val every = listOf(1, 2, 3, 4, 6, 8, 12).firstOrNull { it >= raw } ?: raw
    var i = 0
    while (i < n) {
        val p = pts[i]
        val x = px(i)
        val y = py(p.temp)
        if (i == 0) { circle(x, y, 5.2f, c.accent); circle(x, y, 2.1f, c.onAccent) } else circle(x, y, 2.6f, c.accent)
        text(deg(p.temp), x + measure("°", 12.5f, 600) / 2, y - 9, 12.5f, c.text, Align.Center, 600)
        if (icons) skyIcon(p.sky, p.day, x, r.top + 11, 22f)
        text(if (i == 0) "Now" else hourText(at(p.time, wx.zone)), x, r.bottom, 11.5f, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500)
        i += every
    }
}

// ---- week: one row per day on a shared scale -------------------------------------------------------------------------

internal fun Scene.weekRows(wx: WeatherInfo, r: RectF) {
    val n = min(wx.days.size, (r.height() / 21f).toInt())
    if (n <= 0) return
    val rh = min(r.height() / n, 40f)
    val top = r.top + (r.height() - rh * n) / 2
    val days = wx.days.take(n)
    val lo = days.minOf { it.lo }
    val hi = days.maxOf { it.hi }
    val span = max(hi - lo, 1.0)
    val fs = if (rh >= 26) 14f else 13f
    val bars = r.width() >= 200
    val rain = r.width() >= 270 && days.any { it.rainChance >= 30 }
    val dayW = days.indices.maxOf { measure(dayLabel(it, days[it].date), fs, 700) } + 8
    val isz = min(rh * 0.92f, 24f)
    val numW = max(measure(deg(hi), fs, 600), measure(deg(lo), fs, 600)) + 2
    for ((i, dp) in days.withIndex()) {
        val y = top + rh * (i + 0.5f)
        textMid(dayLabel(i, dp.date), r.left, y, fs, if (i == 0) c.text else c.dim, weight = if (i == 0) 700 else 500, maxW = r.width() * 0.4f)
        var x = r.left + dayW
        if (r.width() >= 92) { skyIcon(dp.sky, true, x + isz / 2, y, isz); x += isz + 6 }
        if (rain) {
            if (dp.rainChance >= 30) textMid("${dp.rainChance}%", x, y, 11.5f, c.accent3, weight = 600)
            x += measure("100%", 11.5f, 600) + 4
        }
        textMid(deg(dp.hi), r.right, y, fs, c.text, Align.End, 600)
        if (bars) {
            val b0 = x + numW + 10
            val b1 = r.right - numW - 10
            textMid(deg(dp.lo), b0 - 9, y, fs, c.dim, Align.End, 500)
            val th = 5f
            rect(RectF(b0, y - th / 2, b1, y + th / 2), c.track, th / 2)
            val s0 = b0 + ((dp.lo - lo) / span).toFloat() * (b1 - b0)
            val s1 = (b0 + ((dp.hi - lo) / span).toFloat() * (b1 - b0)).coerceAtLeast(s0 + th)
            rect(RectF(s0, y - th / 2, s1, y + th / 2), c.accent, th / 2, shader = linear(b0, 0f, b1, 0f, c.accent2, c.accent))
            if (i == 0) {
                val nx = (b0 + ((wx.temp - lo) / span).toFloat() * (b1 - b0)).coerceIn(s0 + th / 2, s1 - th / 2)
                circle(nx, y, th / 2 + 2.4f, c.text); circle(nx, y, th / 2 + 0.2f, c.accent)
            }
        } else if (r.width() >= 124) {
            textMid(deg(dp.lo), r.right - numW - 6, y, fs, c.dim, Align.End, 500)
        }
    }
}

// ---- columns: the week standing up -------------------------------------------------------------------------------------

private fun Scene.dayColumns(wx: WeatherInfo, a: RectF) {
    val n = min(wx.days.size, (a.width() / 33f).toInt().coerceAtLeast(1))
    if (n <= 0) return
    val days = wx.days.take(n)
    val cw = a.width() / n
    val lo = days.minOf { it.lo }
    val hi = days.maxOf { it.hi }
    val span = max(hi - lo, 1.0)
    val label = a.height() >= 64
    val low = a.height() >= 84
    val bar = a.height() >= 150
    val isz = min(cw * 0.66f, if (bar) 32f else min(30f, a.height() * 0.36f))
    for ((i, dp) in days.withIndex()) {
        val x = a.left + cw * (i + 0.5f)
        var y = a.top
        if (label) { text(dayLabel(i, dp.date, short = true), x, y + 10, 12f, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500); y += 16 }
        val hang = measure("°", 14.5f, 600) / 2
        if (bar) {
            skyIcon(dp.sky, true, x, y + isz / 2 + 2, isz)
            y += isz + 8
            text(deg(dp.hi), x + hang, y + 11, 14.5f, c.text, Align.Center, 600)
            val t0 = y + 19
            val t1 = a.bottom - 20
            val tw = 6f
            rect(RectF(x - tw / 2, t0, x + tw / 2, t1), c.track, tw / 2)
            val s0 = t1 - ((dp.hi - lo) / span).toFloat() * (t1 - t0)
            val s1 = (t1 - ((dp.lo - lo) / span).toFloat() * (t1 - t0)).coerceAtLeast(s0 + tw)
            rect(RectF(x - tw / 2, s0, x + tw / 2, s1), c.accent, tw / 2, shader = linear(0f, t0, 0f, t1, c.accent, c.accent2))
            text(deg(dp.lo), x + hang, a.bottom, 13f, c.dim, Align.Center, 500)
        } else {
            val bottomH = if (low) 34f else 16f
            skyIcon(dp.sky, true, x, (y + a.bottom - bottomH) / 2, min(isz, a.bottom - bottomH - y - 2).coerceAtLeast(12f))
            text(deg(dp.hi), x + hang, a.bottom - (if (low) 17f else 0f), 14.5f, c.text, Align.Center, 600)
            if (low) text(deg(dp.lo), x + hang, a.bottom, 12.5f, c.dim, Align.Center, 500)
        }
    }
}
