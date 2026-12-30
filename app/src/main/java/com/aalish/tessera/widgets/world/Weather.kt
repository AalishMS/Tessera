package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.columns
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Current conditions: a large sky, a large temperature, or the next hours as columns. */
val weatherSpec = WidgetSpec(
    id = "weather", name = "Weather", category = Category.Weather,
    blurb = "Right now outside, as a big sky, a big number or the hours ahead.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("icon", "Sky"), StyleSpec("big", "Temperature"), StyleSpec("hours", "Hourly")),
    options = listOf(
        OptionSpec.Choice("icons", "Icons", listOf("color" to "Colour", "mono" to "Mono"), "color"),
        OptionSpec.Toggle("place", "Show place name", true),
    ),
    needs = setOf(Need.Weather), refresh = Refresh.Quarter,
) {
    val wx = d.weather
    if (wx == null) { needs("add_location", "Choose a place", Action.Page("weather")); return@WidgetSpec }
    description = "${wx.place}, ${deg(wx.temp)}, ${wx.sky.label.lowercase()}"
    tapAll(Action.Page("weather"))
    when {
        w < 110 && h < 150 && style == "big" -> bigSmall(wx)
        w < 110 && h < 150 && style == "hours" -> hoursSmall(wx)
        w < 110 -> wxSmall(wx)
        h < 112 -> when (style) { "big" -> bigRow(wx); "hours" -> hoursRow(wx); else -> iconRow(wx) }
        else -> when (style) { "big" -> bigCard(wx); "hours" -> hoursCard(wx); else -> iconCard(wx) }
    }
}

/** Room for a side-by-side card rather than a stacked one. */
internal fun wideCard(a: RectF) = a.width() >= 220 || (a.width() >= 170 && a.width() > a.height() * 1.3f)

/** Text colours, so one layout can be drawn on two surfaces. */
internal class Ink(val text: Int, val dim: Int, val faint: Int)

/** Temperature in the display voice. Centred text gives the degree sign half its weight. */
internal fun Scene.temp(v: Double, x: Float, mid: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500): Float {
    val hang = if (align == Align.Center) measure("°", size, weight, show(size)) / 4 else 0f
    return textMid(deg(v), x + hang, mid, size, color, align, weight, show(size))
}

internal fun WeatherInfo.hi() = days.firstOrNull()?.hi ?: temp
internal fun WeatherInfo.lo() = days.firstOrNull()?.lo ?: temp

internal fun Scene.hiLoWidth(wx: WeatherInfo, size: Float): Float =
    size * 1.9f + measure(deg(wx.hi()), size, 600) + size * 0.55f + measure(deg(wx.lo()), size, 600)

/** Today's high and low with small arrows. [base] is the text baseline. */
internal fun Scene.hiLo(wx: WeatherInfo, x: Float, base: Float, size: Float, align: Align = Align.Start, color: Int = c.dim): Float {
    val total = hiLoWidth(wx, size)
    var l = when (align) { Align.Start -> x; Align.Center -> x - total / 2; Align.End -> x - total }
    val iw = size * 0.95f
    val iy = base - size * 0.36f
    icon("arrow_upward", l + iw / 2 - size * 0.1f, iy, size * 1.08f, color); l += iw
    l += text(deg(wx.hi()), l, base, size, color, weight = 600) + size * 0.55f
    icon("arrow_downward", l + iw / 2 - size * 0.1f, iy, size * 1.08f, color); l += iw
    text(deg(wx.lo()), l, base, size, color, weight = 600)
    return total
}

/** Place name. Tapping it refreshes; [refresh] adds the glyph that says so. */
internal fun Scene.placeRow(wx: WeatherInfo, x: Float, base: Float, maxW: Float, refresh: Boolean): Float {
    val tw = text(wx.place, x, base, 13.5f, c.dim, weight = 600, maxW = maxW - if (refresh) 22f else 0f)
    if (refresh) {
        icon("refresh", x + tw + 12, base - 4.8f, 13f, c.faint)
        tap(RectF(x - pad, base - 30, x + tw + 30, base + 14), Action.Refresh("weather"), 16f)
    }
    return tw
}

private val WET = setOf(Sky.Drizzle, Sky.Rain, Sky.HeavyRain, Sky.Sleet, Sky.Snow, Sky.Thunder)

/** What changes in the next twelve hours, or null when nothing does. */
internal fun Scene.nextRain(wx: WeatherInfo): String? {
    val next = wx.hours.drop(1).take(12)
    return if (wx.sky in WET) next.firstOrNull { it.sky !in WET && it.rainChance < 40 }?.let { "Dry from ${hourText(at(it.time, wx.zone))}" }
    else next.firstOrNull { it.rainChance >= 50 }?.let { "${if (it.sky == Sky.Snow) "Snow" else "Rain"} at ${hourText(at(it.time, wx.zone))}" }
}

/** Evenly spaced hours: label, icon, temperature. The skies stay quiet. */
private fun Scene.hourRow(wx: WeatherInfo, r: RectF, n: Int, step: Int) {
    val cw = r.width() / n
    val isz = min(cw * 0.62f, r.height() - 40f).coerceIn(14f, 30f)
    for (i in 0 until n) {
        val hp = wx.hours.getOrNull(i * step) ?: break
        val x = r.left + cw * (i + 0.5f)
        text(if (i == 0) "Now" else hourText(at(hp.time, wx.zone)), x, r.top + 9, 11.5f, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500)
        skyQuiet(hp.sky, hp.day, x, (r.top + 14 + r.bottom - 15) / 2, isz)
        text(deg(hp.temp), x + measure("°", 14f, 600) / 2, r.bottom, 14f, c.text, Align.Center, 600)
    }
}

// ---- sprite and digits on one grid ----------------------------------------------------------------------------------

/** Width and height of [t] in cells of the user's grid font. */
private fun Scene.cells(t: String): Pair<Float, Float> {
    val size = sizeForCell(10f)
    return measure(t, size, 500, Voice.Display) / 10f to digitH(size) / 10f
}

private val Scene.onGrid get() = grainy && textCell(40f) > 0f

/** Sky above temperature, both in cells of one size, in the middle of [r]. Returns where the digits end. */
private fun Scene.matrixStack(wx: WeatherInfo, r: RectF, large: Boolean): Float {
    val sp = skySprite(wx.sky, wx.day, large)
    val t = deg(wx.temp)
    val (tw, th) = cells(t)
    val gap = 2.4f
    // Every sky gets the same room, so the widget does not jump when the weather changes.
    val cell = cellFor(r.width(), r.height(), max(if (large) 23f else 13f, tw), (if (large) 19f else 11f) + gap + th)
    val total = (sp.h + gap + th) * cell
    val top = r.top + (r.height() - total) / 2
    spriteAt(sp, r.centerX() - sp.w * cell / 2, top, cell, skyPop(wx.sky))
    text(t, r.centerX() + if (large) 0f else measure("°", sizeForCell(cell), 500, Voice.Display) / 4, top + total, sizeForCell(cell), align = Align.Center, voice = Voice.Display)
    return top + total
}

// ---- tiny sizes, shared by every style ----------------------------------------------------------------------------

internal fun Scene.wxSmall(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val high = h >= 150
    if (onGrid) {
        matrixStack(wx, RectF(a.left, a.top, a.right, a.bottom - if (high) 42f else 0f), large = false)
    } else if (high) {
        val isz = min(a.width(), 56f)
        skyIcon(wx.sky, wx.day, cx, a.top + isz / 2, isz)
        temp(wx.temp, cx, a.top + isz + 26, fit(t, a.width() - 2, 26f, 600), align = Align.Center, weight = 600)
    } else {
        val isz = min(a.width() * 0.8f, a.height() * 0.56f)
        skyIcon(wx.sky, wx.day, cx, a.top + isz / 2, isz)
        val size = fit(t, a.width(), a.height() * 0.3f, 600)
        temp(wx.temp, cx, a.bottom - digitH(size, 600) / 2 - 1, size, align = Align.Center, weight = 600)
    }
    if (high) {
        val hs = 12.5f
        fun row(icon: String, v: String, base: Float) {
            val l = cx - (measure(v, hs, 600) + hs) / 2
            icon(icon, l + hs / 2 - 1, base - hs * 0.36f, hs * 1.08f, c.dim)
            text(v, l + hs, base, hs, c.dim, weight = 600)
        }
        row("arrow_upward", deg(wx.hi()), a.bottom - 18)
        row("arrow_downward", deg(wx.lo()), a.bottom)
    }
}

/** One cell of the big number: the temperature as large as it goes, over today's high and low. */
private fun Scene.bigSmall(wx: WeatherInfo) {
    val a = box
    val foot = if (a.height() >= 44) 21f else 0f
    val size = fit(deg(wx.temp), a.width() * if (grainy) 1f else 0.92f, a.height() - foot, 600)
    val dh = digitH(size, 600)
    val top = cy - (dh + foot) / 2
    temp(wx.temp, cx, top + dh / 2, size, align = Align.Center, weight = 600)
    if (foot == 0f) return
    val fs = 12.5f
    if (hiLoWidth(wx, fs) <= a.width()) { hiLo(wx, cx, top + dh + foot, fs, Align.Center); return }
    val hi = deg(wx.hi())
    val lo = deg(wx.lo())
    val l = cx - (measure(hi, fs, 600) + 6 + measure(lo, fs, 600)) / 2
    text(hi, l, top + dh + foot, fs, c.text, weight = 600)
    text(lo, l + measure(hi, fs, 600) + 6, top + dh + foot, fs, c.dim, weight = 600)
}

/** One cell of the hours: the temperature now, over the next few as columns. */
private fun Scene.hoursSmall(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    if (a.height() < 50) { hourColumns(wx, a); return }
    // Columns this few say nothing about the day.
    if (a.width() < 56) { bigSmall(wx); return }
    val size = fit(t, a.width(), a.height() * 0.32f, 600)
    val dh = digitH(size, 600)
    temp(wx.temp, cx, a.top + dh / 2, size, align = Align.Center, weight = 600)
    hourColumns(wx, RectF(a.left, a.top + dh + 8, a.right, a.bottom))
}

// ---- Sky: the picture as large as the panel allows, and one temperature ----------------------------------------------

private fun Scene.iconCard(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val place = cfg.flag("place", true)
    if (wideCard(a) && a.width() > a.height() * 1.25f) {
        val words = 21f
        if (onGrid) {
            val sp = skySprite(wx.sky, wx.day, true)
            val (tw, th) = cells(t)
            val cell = cellFor(a.width(), a.height(), 23f + 2.5f + tw, 21f)
            spriteAt(sp, a.left, a.centerY() - sp.h * cell / 2, cell, skyPop(wx.sky))
            val size = sizeForCell(cell)
            val ls = snug(wx.sky.label, a.width() - sp.w * cell - 16, 14f, 600)
            val x = a.right - max(tw * cell, measure(wx.sky.label, ls, 600))
            val mid = a.centerY() - if (a.height() >= 110) words / 2 else 0f
            text(t, x, mid + th * cell / 2, size, voice = Voice.Display)
            if (a.height() >= 110) text(wx.sky.label, x, mid + th * cell / 2 + words + 4, ls, c.dim, weight = 600)
            return
        }
        val isz = min(a.height() * 1.04f, a.width() * 0.5f)
        skyIcon(wx.sky, wx.day, a.left + isz / 2, a.centerY(), isz)
        val x = a.left + isz + min(24f, a.width() * 0.07f)
        val size = fit(t, a.right - x, a.height() * 0.5f, 500)
        val dh = digitH(size)
        val base = a.centerY() + dh / 2 - words / 2
        text(t, x - size * 0.04f, base, size, voice = Voice.Display)
        text(wx.sky.label, x, base + words + 4, snug(wx.sky.label, a.right - x, 15f, 600), c.dim, weight = 600, maxW = a.right - x)
        if (place && base - dh - 14 > a.top + 11 && a.height() >= 170) placeRow(wx, x, a.top + 11, a.right - x, refresh = false)
        return
    }
    // Tall cards have room for a caption under the number.
    val foot = if (a.height() >= a.width() * 1.42f) 26f else 0f
    val r = RectF(a.left, a.top, a.right, a.bottom - foot)
    val end = if (onGrid) matrixStack(wx, r, large = true)
    else {
        val size = fit(t, a.width() * 0.7f, r.height() * 0.24f, 500)
        val dh = digitH(size)
        val isz = min(a.width(), r.height() - dh - 8)
        val top = r.top + (r.height() - isz - dh - 8) / 2
        skyIcon(wx.sky, wx.day, cx, top + isz / 2, isz)
        temp(wx.temp, cx, top + isz + 8 + dh / 2, size, align = Align.Center)
        top + isz + 8 + dh
    }
    if (foot > 0) text(wx.sky.label, cx, min(end + 25, a.bottom), snug(wx.sky.label, a.width(), 13.5f, 600), c.dim, Align.Center, 600, maxW = a.width())
}

private fun Scene.iconRow(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val roomy = a.width() >= 240
    val end: Float
    if (onGrid) {
        val large = a.height() >= 60
        val sp = skySprite(wx.sky, wx.day, large)
        val (tw, th) = cells(t)
        val cell = cellFor(a.width(), a.height(), sp.w + 3f + tw, if (large) 21f else 11f)
        spriteAt(sp, a.left, cy - sp.h * cell / 2, cell, skyPop(wx.sky))
        text(t, a.right - tw * cell, cy + th * cell / 2, sizeForCell(cell), voice = Voice.Display)
        end = sp.w * cell
        if (!roomy) return
        rowWords(wx, a.left + end + 16, a.right - tw * cell - 12)
        return
    }
    val size = fit(t, a.width() * 0.42f, a.height() * 0.5f, 500)
    val tw = temp(wx.temp, a.right, cy, size, align = Align.End)
    val isz = min(a.height() * 1.08f, a.width() - tw - 8)
    skyIcon(wx.sky, wx.day, a.left + isz / 2, cy, isz)
    if (roomy) rowWords(wx, a.left + isz + 14, a.right - tw - 12)
}

/** Condition over place, between [x] and [right]. */
private fun Scene.rowWords(wx: WeatherInfo, x: Float, right: Float) {
    val two = cfg.flag("place", true) && box.height() >= 50
    text(wx.sky.label, x, if (two) cy - 2 else cy + 6, 15.5f, weight = 600, maxW = right - x)
    if (two) text(wx.place, x, cy + 16, 12.5f, c.dim, maxW = right - x)
}

// ---- Temperature: the number is the widget ------------------------------------------------------------------------

private fun Scene.bigCard(wx: WeatherInfo) {
    val a = box
    val place = cfg.flag("place", true)
    val t = deg(wx.temp)
    val hoursH = if (a.height() >= 250) 76f else 0f
    val bottom = a.bottom - if (hoursH > 0) hoursH + 26 else 0f
    if (wideCard(a)) {
        val zone = RectF(a.left, a.top + if (place) 24f else 0f, a.right, bottom - 28)
        if (place) placeRow(wx, a.left, a.top + 11, a.width() * 0.6f, refresh = true)
        if (onGrid) {
            val sp = skySprite(wx.sky, wx.day, true)
            val (tw, th) = cells(t)
            val cell = cellFor(zone.width(), zone.height(), tw + 3f + 11.5f, th)
            val base = zone.centerY() + th * cell / 2
            text(t, a.left, base, sizeForCell(cell), voice = Voice.Display)
            // The sky in cells half as big as the digits' own, standing on the same line.
            val sc = min(crisp(cell / 2), cellFor(11.5f * cell, base - a.top, 23f, 19f))
            spriteAt(sp, a.right - sp.w * sc, base - sp.h * sc, sc, skyPop(wx.sky))
        } else {
            val size = fit(t, a.width() * 0.58f, zone.height(), 500)
            temp(wx.temp, a.left - size * 0.045f, zone.centerY(), size)
            val isz = min(zone.bottom - a.top, a.width() * 0.36f)
            skyIcon(wx.sky, wx.day, a.right - isz / 2, zone.bottom - isz / 2, isz)
        }
        text(wx.sky.label, a.left, bottom, 15f, weight = 600, maxW = a.width() - hiLoWidth(wx, 13f) - 12)
        hiLo(wx, a.right, bottom, 13f, Align.End)
    } else {
        val isz = min(a.width() * 0.42f, 84f)
        var skyBottom = a.top + isz * 0.86f
        val textTop = bottom - 44
        val size = fit(t, a.width(), min(textTop - skyBottom - 8, a.width() * 0.56f), 500)
        if (onGrid) {
            // Half the digits' pitch, so the two still belong together.
            val sp = skySprite(wx.sky, wx.day, true)
            val cell = crisp(textCell(size) / 2).coerceAtMost(cellFor(isz, isz, 23f, 21f))
            spriteAt(sp, a.right - sp.w * cell, a.top, cell, skyPop(wx.sky))
            skyBottom = a.top + sp.h * cell
        } else skyIcon(wx.sky, wx.day, a.right - isz / 2 + isz * 0.02f, a.top + isz / 2 - isz * 0.08f, isz)
        if (place) placeRow(wx, a.left, a.top + 11, a.width() - isz - 6, refresh = a.width() >= 180)
        val dh = digitH(size)
        temp(wx.temp, a.left - if (onGrid) 0f else size * 0.045f, min(textTop - dh / 2, (skyBottom + textTop + 6) / 2 + 4), size)
        text(wx.sky.label, a.left, bottom - 18, shrink(wx.sky.label, a.width(), 15f, 600), weight = 600, maxW = a.width())
        hiLo(wx, a.left, bottom, 12.5f)
    }
    if (hoursH > 0) {
        val n = (a.width() / 46f).toInt().coerceIn(2, 8)
        hourRow(wx, RectF(a.left - 4, a.bottom - hoursH, a.right + 4, a.bottom), n, if (n <= 4) 2 else 1)
    }
}

private fun Scene.bigRow(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val roomy = a.width() >= 240
    val size = fit(t, a.width() * (if (roomy) 0.4f else 0.6f), a.height() * 0.76f, 500)
    val tw = temp(wx.temp, a.left - if (onGrid) 0f else size * 0.04f, cy, size)
    var right = a.right
    if (onGrid) {
        val large = textCell(size) * u >= 5f
        val sp = skySprite(wx.sky, wx.day, large)
        val cell = min(if (large) crisp(textCell(size) / 2) else textCell(size), cellFor(a.width() - tw - 10, a.height(), sp.w.toFloat(), sp.h.toFloat()))
        spriteAt(sp, a.right - sp.w * cell, cy - sp.h * cell / 2, cell, skyPop(wx.sky))
        right -= sp.w * cell
    } else {
        val isz = minOf(a.height(), 68f, a.width() - tw - 8)
        skyIcon(wx.sky, wx.day, a.right - isz / 2, cy, isz)
        right -= isz
    }
    if (roomy) {
        val x = a.left + tw + 14
        text(wx.sky.label, x, cy - 3, snug(wx.sky.label, right - 10 - x, 15.5f, 600), weight = 600, maxW = right - 10 - x)
        if (x + hiLoWidth(wx, 12.5f) <= right - 10) hiLo(wx, x, cy + 15, 12.5f)
    }
}

// ---- Hourly: the next hours as columns, this one lit -----------------------------------------------------------------

/**
 * One column per hour, as tall as the hour is warm, with its temperature on top. Coldest hours keep a stub, so the
 * shape reads as the day's temperature and not as a quantity.
 */
private fun Scene.hourColumns(wx: WeatherInfo, r: RectF) {
    val numbers = r.height() >= 58
    val fs = 11.5f
    val each = if (numbers) max(wx.hours.take(16).maxOf { measure(deg(it.temp), fs, 600) } + 5, 22f) else 13f
    val most = (r.width() / each).toInt().coerceIn(3, 16).coerceAtMost(wx.hours.size)
    // On a grid the number of hours gives way until whole marks fill the width.
    val want = ((pitch * 0.9f).coerceAtLeast(4f) * u).roundToInt()
    val fits = if (!grainy) emptyList() else (want - 1..want + 2).flatMap { px ->
        val cell = px / u
        val free = ((r.width() - markOf(cell)) / cell + 1.01f).toInt()
        (max(3, most - 1)..most).map { n -> Triple(cell, (free + 1) / n - 1, n) }.filter { it.second >= 1 }
    }
    val (cell, lanes, n) = fits.minByOrNull { (p, l, n) -> r.width() - ((n * (l + 1) - 2) * p + markOf(p)) + (most - n) * 5f } ?: Triple(r.width() / (2 * most), 1, most)
    val hours = wx.hours.take(n)
    if (n < 2) return
    val lo = hours.minOf { it.temp }
    val span = max(hours.maxOf { it.temp } - lo, 3.0)
    val plot = RectF(r.left, r.top + if (numbers) 15f else 0f, r.right, r.bottom - 17)
    val shape = hours.map { (0.22 + 0.78 * (it.temp - lo) / span).toFloat() }
    fun label(i: Int, x: Float) {
        val s = if (i == 0) "Now" else hourText(at(hours[i].time, wx.zone))
        val half = measure(s, fs, if (i == 0) 700 else 500) / 2
        text(s, x.coerceIn(r.left + half, r.right - half), r.bottom, fs, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500)
    }
    val every = if (each * 2 >= measure("12 pm", fs) + 8) 2 else 3
    if (grainy) {
        val m = markOf(cell)
        val rows = ((plot.height() - m) / cell + 0.01f).toInt() + 1
        val b = Board(cell, n * (lanes + 1) - 1, rows, crisp(plot.left) + m / 2, crisp(plot.bottom - m - (rows - 1) * cell) + m / 2, m)
        val tall = shape.map { (it * b.rows).roundToInt().coerceIn(1, b.rows) }
        fill(b) { i, j ->
            val k = i / (lanes + 1)
            when { i % (lanes + 1) == lanes || b.rows - j > tall[k] -> 0; k == 0 -> c.pop; else -> c.text }
        }
        for (k in 0 until n) {
            val x = b.x(k * (lanes + 1)) + (lanes - 1) * b.pitch / 2
            if (numbers) text(deg(hours[k].temp), x + measure("°", fs, 600) / 2, b.y(b.rows - tall[k]) - b.pitch / 2 - 4, fs, if (k == 0) c.text else c.dim, Align.Center, 600)
            if (k % every == 0) label(k, x)
        }
        return
    }
    val gap = if (numbers) 5f else 4f
    columns(plot, shape, gap) { if (it == 0) c.pop else c.track }
    val bw = (plot.width() - gap * (n - 1)) / n
    for (k in 0 until n) {
        val x = plot.left + k * (bw + gap) + bw / 2
        if (numbers) text(deg(hours[k].temp), x + measure("°", fs, 600) / 2, plot.bottom - plot.height() * shape[k] - 5, fs, if (k == 0) c.text else c.dim, Align.Center, 600)
        if (k % every == 0) label(k, x)
    }
}

private fun Scene.hoursCard(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val week = a.height() >= 300
    val headH = min(40f, a.height() * 0.24f)
    val size = fit(t, a.width() * 0.44f, headH, 500)
    val mid = a.top + digitH(size) / 2
    val tw = temp(wx.temp, a.left - if (onGrid) 0f else size * 0.04f, mid, size)
    val change = nextRain(wx)
    if (a.width() >= 220) {
        val x = a.left + tw + 14
        text(wx.sky.label, x, mid - 3, 15f, weight = 600, maxW = a.right - x)
        text(change ?: "High ${deg(wx.hi())}, low ${deg(wx.lo())}", x, mid + 15, 12.5f, c.dim, maxW = a.right - x)
        if (cfg.flag("place", true) && a.right - x > measure(wx.sky.label, 15f, 600) + measure(wx.place, 12.5f) + 16) text(wx.place, a.right, mid - 3, 12.5f, c.dim, Align.End)
    } else {
        val isz = minOf(headH, 42f, a.width() - tw - 10)
        if (grainy) skySprite(wx.sky, wx.day, false).let { sp ->
            val cell = cellFor(isz, digitH(size), 13f, 10f)
            spriteAt(sp, a.right - sp.w * cell, a.top + digitH(size) - sp.h * cell, cell, quietPop(wx.sky))
        } else skyQuiet(wx.sky, wx.day, a.right - isz / 2, mid, isz)
    }
    val top = a.top + digitH(size) + min(18f, a.height() * 0.09f)
    val bottom = if (week) top + (a.bottom - top) * 0.42f else a.bottom
    hourColumns(wx, RectF(a.left, top, a.right, bottom))
    if (week) weekRows(wx, RectF(a.left, bottom + 20, a.right, a.bottom), quiet = true)
}

private fun Scene.hoursRow(wx: WeatherInfo) = hourColumns(wx, box)
