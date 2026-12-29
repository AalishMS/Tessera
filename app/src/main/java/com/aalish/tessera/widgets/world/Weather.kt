package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min

/** Current conditions. Five compositions, from one written line to a painted sky. */
val weatherSpec = WidgetSpec(
    id = "weather", name = "Weather", category = Category.Weather,
    blurb = "Right now outside, from one quiet line to a painted sky.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("big", "Big"), StyleSpec("icon", "Icon"), StyleSpec("hours", "Hourly"), StyleSpec("line", "In words"), StyleSpec("scene", "Scene")),
    options = listOf(
        OptionSpec.Choice("icons", "Icons", listOf("color" to "Colour", "mono" to "Mono"), "color"),
        OptionSpec.Toggle("place", "Show place name", true),
        OptionSpec.Toggle("motion", "Animated sky", true),
    ),
    needs = setOf(Need.Weather), refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    val wx = d.weather?.let { demoSky(it) }
    if (wx == null) {
        panel()
        needs("add_location", "Choose a place", Action.Page("weather"))
        return@WidgetSpec
    }
    description = "${wx.place}, ${deg(wx.temp)}, ${wx.sky.label.lowercase()}"
    tapAll(Action.Page("weather"))
    if (style == "scene") { sceneFace(wx); return@WidgetSpec }
    panel()
    when {
        w < 110 -> wxSmall(wx, Ink(c.text, c.dim, c.faint))
        h < 112 -> when (style) { "icon" -> iconRow(wx); "hours" -> hoursRow(wx); "line" -> lineRow(wx); else -> bigRow(wx) }
        else -> when (style) { "icon" -> iconCard(wx); "hours" -> hoursCard(wx); "line" -> lineCard(wx); else -> bigCard(wx) }
    }
}

/** Room for a side-by-side card rather than a stacked one. */
internal fun wideCard(a: RectF) = a.width() >= 220 || (a.width() >= 170 && a.width() > a.height() * 1.3f)

/** Text colours, so the same layouts work on a panel and on a painted sky. */
internal class Ink(val text: Int, val dim: Int, val faint: Int)

/** Temperature in the display voice. Centred text centres the digits and lets the degree sign hang. */
internal fun Scene.temp(v: Double, x: Float, mid: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500): Float {
    val hang = if (align == Align.Center) measure("°", size, weight, Voice.Display) / 2 else 0f
    return textMid(deg(v), x + hang, mid, size, color, align, weight, Voice.Display)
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

/** Place name, with a quiet refresh glyph after it when [refresh] is set. Tapping the row refreshes. */
internal fun Scene.placeRow(wx: WeatherInfo, x: Float, base: Float, maxW: Float, refresh: Boolean, ink: Ink = Ink(c.text, c.dim, c.faint)): Float {
    val tw = text(wx.place, x, base, 13.5f, ink.dim, weight = 600, maxW = maxW - if (refresh) 22f else 0f)
    if (refresh) {
        icon("refresh", x + tw + 11, base - 4.6f, 14f, ink.faint)
        tap(RectF(x - pad, base - 30, x + tw + 30, base + 14), Action.Refresh("weather"), 16f)
    }
    return tw
}

/** Evenly spaced hours: label, icon, temperature. */
internal fun Scene.hourRow(wx: WeatherInfo, r: RectF, n: Int, step: Int) {
    val cw = r.width() / n
    val labels = r.height() >= 58
    val isz = min(cw * 0.62f, r.height() - (if (labels) 40f else 20f)).coerceIn(14f, 30f)
    for (i in 0 until n) {
        val hp = wx.hours.getOrNull(i * step) ?: break
        val x = r.left + cw * (i + 0.5f)
        val now = i == 0
        if (labels) text(if (now) "Now" else hourText(at(hp.time, wx.zone)), x, r.top + 9, 11.5f, if (now) c.text else c.dim, Align.Center, if (now) 700 else 500)
        val top = r.top + if (labels) 14f else 0f
        skyIcon(hp.sky, hp.day, x, (top + r.bottom - 15) / 2, isz)
        val t = deg(hp.temp)
        text(t, x + measure("°", 14f, 600) / 2, r.bottom, 14f, c.text, Align.Center, 600)
    }
}

// ---- tiny sizes, shared by every style ----------------------------------------------------------------------------

internal fun Scene.wxSmall(wx: WeatherInfo, ink: Ink, icon: Boolean = true) {
    val a = box
    val t = deg(wx.temp)
    when {
        h >= 150 -> {
            val isz = min(a.width(), 48f)
            if (icon) skyIcon(wx.sky, wx.day, cx, a.top + isz / 2, isz)
            val size = fit(t, a.width() - 2, 26f, 600)
            temp(wx.temp, cx, (if (icon) a.top + isz + 26 else cy - 20), size, ink.text, Align.Center, 600)
            val hs = 12.5f
            val up = deg(wx.hi())
            val dn = deg(wx.lo())
            fun row(icon: String, v: String, base: Float) {
                val tw = measure(v, hs, 600)
                val l = cx - (tw + hs) / 2
                icon(icon, l + hs / 2 - 1, base - hs * 0.36f, hs * 1.08f, ink.dim)
                text(v, l + hs, base, hs, ink.dim, weight = 600)
            }
            row("arrow_upward", up, a.bottom - 18)
            row("arrow_downward", dn, a.bottom)
        }
        s < 64 -> {
            if (icon) {
                skyIcon(wx.sky, wx.day, cx, cy - s * 0.17f, s * 0.42f)
                temp(wx.temp, cx, cy + s * 0.25f, fit(t, w - 14, s * 0.21f, 600), ink.text, Align.Center, 600)
            } else temp(wx.temp, cx, cy, fit(t, w - 16, s * 0.3f, 600), ink.text, Align.Center, 600)
        }
        else -> {
            val isz = min(a.width() * 0.66f, a.height() * 0.48f)
            if (icon) skyIcon(wx.sky, wx.day, cx, a.top + isz / 2 + 1, isz)
            val size = fit(t, a.width(), min(22f, a.height() * 0.28f), 600)
            temp(wx.temp, cx, if (icon) a.bottom - digitH(size, 600) / 2 - 2 else cy, size, ink.text, Align.Center, 600)
        }
    }
}

// ---- Big: the temperature is the widget ---------------------------------------------------------------------------

private fun Scene.bigCard(wx: WeatherInfo) {
    val a = box
    val place = cfg.flag("place", true)
    val t = deg(wx.temp)
    val hoursH = if (a.height() >= 250) 76f else 0f
    val bottom = a.bottom - if (hoursH > 0) hoursH + 26 else 0f
    if (wideCard(a)) {
        if (place) placeRow(wx, a.left, a.top + 11, a.width() * 0.6f, refresh = true)
        val feels = a.height() >= 130
        val zoneTop = a.top + if (place) 26f else 2f
        val zoneBot = bottom - if (feels) 48f else 30f
        val zh = zoneBot - zoneTop
        val size = fit(t, a.width() * 0.56f, min(zh, a.width() * 0.3f), 500)
        val mid = (zoneTop + zoneBot) / 2
        temp(wx.temp, a.left - size * 0.045f, mid, size)
        val isz = min(zh * 1.2f, a.width() * 0.34f)
        skyIcon(wx.sky, wx.day, a.right - isz / 2 + isz * 0.03f, mid - if (place) 7f else 0f, isz)
        val hw = hiLoWidth(wx, 13f)
        if (feels) {
            text(wx.sky.label, a.left, bottom - 19, 16f, weight = 600, maxW = a.width() * 0.6f)
            text("Feels like ${deg(wx.feels)}", a.left, bottom, 13f, c.dim, maxW = a.width() - hw - 12)
        } else text(wx.sky.label, a.left, bottom, 15f, weight = 600, maxW = a.width() - hw - 12)
        hiLo(wx, a.right, bottom, 13f, Align.End)
    } else {
        val isz = min(a.width() * 0.36f, 84f)
        skyIcon(wx.sky, wx.day, a.right - isz / 2 + isz * 0.04f, a.top + isz / 2 - isz * 0.06f, isz)
        if (place) placeRow(wx, a.left, a.top + 11, a.width() - isz - 6, refresh = a.width() >= 180)
        val zoneTop = a.top + maxOf(isz * 0.86f, 26f)
        val zoneBot = bottom - 44
        val size = fit(t, a.width(), min(zoneBot - zoneTop, a.width() * 0.5f), 500)
        temp(wx.temp, a.left - size * 0.045f, zoneBot - digitH(size, 500) / 2, size)
        text(wx.sky.label, a.left, bottom - 18, 15f, weight = 600, maxW = a.width())
        hiLo(wx, a.left, bottom, 12.5f)
    }
    if (hoursH > 0) {
        val n = (a.width() / 46f).toInt().coerceIn(3, 8)
        hourRow(wx, RectF(a.left - 4, a.bottom - hoursH, a.right + 4, a.bottom), n, 1)
    }
}

private fun Scene.bigRow(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val roomy = a.width() >= 240
    val size = fit(t, a.width() * (if (roomy) 0.34f else 0.52f), min(a.height() * 0.58f, 44f), 500)
    val tw = measure(t, size, 500, Voice.Display)
    val isz = min(a.height() * 0.92f, 64f)
    if (roomy) {
        temp(wx.temp, a.left - size * 0.04f, cy, size)
        val x = a.left + tw + 14
        val mw = a.right - isz - 10 - x
        text(wx.sky.label, x, cy - 3, 15.5f, weight = 600, maxW = mw)
        var lx = x
        if (cfg.flag("place", true)) lx += text(wx.place, x, cy + 15, 12.5f, c.dim, maxW = mw * 0.5f) + 10
        if (lx + hiLoWidth(wx, 12.5f) <= x + mw) hiLo(wx, lx, cy + 15, 12.5f)
        skyIcon(wx.sky, wx.day, a.right - isz / 2, cy, isz)
    } else {
        val two = a.height() >= 70 && hiLoWidth(wx, 12f) <= a.width() * 0.6f
        temp(wx.temp, a.left - size * 0.04f, if (two) cy - 9 else cy, size)
        if (two) hiLo(wx, a.left, a.bottom - 1, 12f)
        val fitI = min(isz, a.width() - tw - 8)
        skyIcon(wx.sky, wx.day, a.right - fitI / 2, cy, fitI)
    }
}

// ---- Icon: the drawing leads, the numbers follow -------------------------------------------------------------------

private fun Scene.iconCard(wx: WeatherInfo) {
    val a = box
    val place = cfg.flag("place", true)
    val t = deg(wx.temp)
    if (wideCard(a) && a.width() > a.height() * 1.25f) {
        val isz = min(a.height() * 0.96f, a.width() * 0.44f)
        skyIcon(wx.sky, wx.day, a.left + isz / 2 - isz * 0.03f, a.centerY(), isz)
        val x = a.left + isz + min(22f, a.width() * 0.07f)
        val tw = a.right - x
        val cond = wx.sky.label
        val csz = fitParagraph(cond, tw, 70f, 17f, 32f, 600, Voice.Display, 1.04f)
        val ph = paragraph(cond, 0f, 0f, tw, csz, weight = 600, voice = Voice.Display, lineHeight = 1.04f, maxLines = 2, measureOnly = true)
        val tsz = fit(t, tw * 0.5f, 22f, 500)
        var y = a.centerY() - ((if (place) 22f else 0f) + ph + 14 + 22) / 2
        if (place) { placeRow(wx, x, y + 11, tw, refresh = true); y += 22 }
        paragraph(cond, x, y, tw, csz, weight = 600, voice = Voice.Display, lineHeight = 1.04f, maxLines = 2)
        y += ph + 14
        val w1 = temp(wx.temp, x, y + 11, tsz)
        if (x + w1 + 14 + hiLoWidth(wx, 13f) <= a.right) hiLo(wx, x + w1 + 14, y + 22, 13f)
    } else {
        val lines = if (a.height() >= 200 && place) 3 else 2
        val textH = if (lines == 3) 64f else 46f
        val isz = min(a.width() * 0.84f, a.height() - textH - 4)
        skyIcon(wx.sky, wx.day, cx, a.top + (a.height() - textH - isz) / 2 + isz / 2, isz)
        val size = fit(t, a.width() * 0.6f, 22f, 500)
        val tb = a.bottom - (if (lines == 3) 40f else 21f)
        temp(wx.temp, cx, tb - 11, size, align = Align.Center)
        text(wx.sky.label, cx, a.bottom - (if (lines == 3) 18f else 0f), 13.5f, c.dim, Align.Center, 600, maxW = a.width())
        if (lines == 3) text(wx.place, cx, a.bottom, 12.5f, c.dim, Align.Center, maxW = a.width())
    }
}

private fun Scene.iconRow(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val size = fit(t, a.width() * 0.4f, min(a.height() * 0.44f, 30f), 500)
    val tw = measure(t, size, 500, Voice.Display)
    val isz = minOf(a.height() * 0.98f, 70f, a.width() - tw - 8)
    skyIcon(wx.sky, wx.day, a.left + isz / 2, cy, isz)
    if (a.width() >= 240) {
        val x = a.left + isz + 14
        val mw = a.right - tw - 12 - x
        val two = cfg.flag("place", true) && a.height() >= 50
        text(wx.sky.label, x, if (two) cy - 2 else cy + 6, 17f, weight = 600, voice = Voice.Display, maxW = mw)
        if (two) text(wx.place, x, cy + 16, 12.5f, c.dim, maxW = mw)
        temp(wx.temp, a.right, cy, size, align = Align.End)
    } else temp(wx.temp, a.right, cy, size, align = Align.End)
}

// ---- Hourly: now, then the next few hours ---------------------------------------------------------------------------

private fun Scene.hoursCard(wx: WeatherInfo) {
    val a = box
    val place = cfg.flag("place", true)
    val t = deg(wx.temp)
    val week = a.height() >= 300
    val headH = min(46f, a.height() * 0.26f)
    val size = fit(t, a.width() * 0.42f, headH * 0.74f, 500)
    val tw = measure(t, size, 500, Voice.Display)
    val mid = a.top + headH / 2
    temp(wx.temp, a.left - size * 0.04f, mid, size)
    if (a.width() >= 220) {
        val x = a.left + tw + 14
        val isz = min(headH * 1.05f, 50f)
        val mw = a.right - isz - 10 - x
        text(wx.sky.label, x, mid - 3, 15.5f, weight = 600, maxW = mw)
        var lx = x
        if (place) lx += placeRow(wx, x, mid + 15, mw * 0.55f, refresh = false) + 10
        if (lx + hiLoWidth(wx, 12.5f) <= x + mw) hiLo(wx, lx, mid + 15, 12.5f)
        skyIcon(wx.sky, wx.day, a.right - isz / 2, mid, isz)
    } else {
        val isz = min(headH, a.width() - tw - 10)
        skyIcon(wx.sky, wx.day, a.right - isz / 2, mid, isz)
    }
    val n = (a.width() / 44f).toInt().coerceIn(3, 8)
    val rowTop = a.top + headH + min(20f, a.height() * 0.1f)
    val rowBot = if (week) rowTop + 76 else a.bottom
    val rowH = min(rowBot - rowTop, 80f)
    val top = if (week) rowTop else rowBot - rowH
    hourRow(wx, RectF(a.left - 4, top, a.right + 4, top + rowH), n, if (n <= 4) 2 else 1)
    if (week) weekRows(wx, RectF(a.left, rowBot + 22, a.right, a.bottom))
}

private fun Scene.hoursRow(wx: WeatherInfo) {
    val a = box
    val n = (a.width() / 46f).toInt().coerceIn(2, 8)
    hourRow(wx, RectF(a.left - 2, a.top + if (a.height() >= 66) 2f else 0f, a.right + 2, a.bottom - 1), n, if (n <= 4) 2 else 1)
}

// ---- In words: one written line ------------------------------------------------------------------------------------

private val WET = setOf(Sky.Drizzle, Sky.Rain, Sky.HeavyRain, Sky.Sleet, Sky.Snow, Sky.Thunder)

/** A headline and a follow-up about what changes next. */
internal fun Scene.wxWords(wx: WeatherInfo): Pair<String, String> {
    val first = "${deg(wx.temp)} and ${wx.sky.label.lowercase()}."
    val next = wx.hours.drop(1).take(12)
    val second = if (wx.sky in WET) {
        next.firstOrNull { it.sky !in WET && it.rainChance < 40 }?.let { "Easing off around ${hourText(at(it.time, wx.zone))}." } ?: "Feels like ${deg(wx.feels)}."
    } else {
        next.firstOrNull { it.rainChance >= 50 }?.let { "${if (it.sky == Sky.Snow) "Snow" else "Rain"} likely around ${hourText(at(it.time, wx.zone))}." }
            ?: "High of ${deg(wx.hi())}, low of ${deg(wx.lo())}."
    }
    return first to second
}

private fun Scene.lineCard(wx: WeatherInfo) {
    val a = box
    val (first, second) = wxWords(wx)
    val isz = min(34f, a.height() * 0.2f)
    skyIcon(wx.sky, wx.day, a.left + isz / 2 - 1, a.top + isz / 2 - 1, isz)
    if (cfg.flag("place", true)) {
        val fresh = a.width() >= 180
        val tw = textMid(wx.place, a.left + isz + 9, a.top + isz / 2 - 1, 13.5f, c.dim, weight = 600, maxW = a.width() - isz - 9 - if (fresh) 26f else 0f)
        if (fresh) {
            icon("refresh", a.left + isz + 9 + tw + 11, a.top + isz / 2 - 1, 14f, c.faint)
            tap(RectF(0f, 0f, a.left + isz + tw + 44, a.top + isz + 10), Action.Refresh("weather"), 16f)
        }
    }
    val boxH = a.height() - isz - 12
    var lo = 14f
    var hi = min(40f, a.width() * 0.2f)
    fun tall(sz: Float) = paragraph(first, 0f, 0f, a.width(), sz, weight = 600, voice = Voice.Display, lineHeight = 1.08f, measureOnly = true) + sz * 0.16f +
        paragraph(second, 0f, 0f, a.width(), sz, weight = 500, voice = Voice.Display, lineHeight = 1.08f, measureOnly = true)
    repeat(8) { val m = (lo + hi) / 2; if (tall(m) <= boxH) lo = m else hi = m }
    val sz = lo
    val total = tall(sz)
    if (total > boxH + 2) {
        // Not even the smallest size fits two thoughts: keep the headline.
        val one = fitParagraph(first, a.width(), boxH, 13f, 30f, 600, Voice.Display, 1.08f)
        val ph = paragraph(first, 0f, 0f, a.width(), one, weight = 600, voice = Voice.Display, lineHeight = 1.08f, measureOnly = true)
        paragraph(first, a.left, a.bottom - ph, a.width(), one, weight = 600, voice = Voice.Display, lineHeight = 1.08f, maxLines = (boxH / (one * 1.08f)).toInt().coerceAtLeast(1))
        return
    }
    val y = a.bottom - total + sz * 0.1f
    val h1 = paragraph(first, a.left, y, a.width(), sz, weight = 600, voice = Voice.Display, lineHeight = 1.08f)
    paragraph(second, a.left, y + h1 + sz * 0.16f, a.width(), sz, c.dim, weight = 500, voice = Voice.Display, lineHeight = 1.08f)
}

private fun Scene.lineRow(wx: WeatherInfo) {
    val a = box
    val t = deg(wx.temp)
    val isz = min(a.height() * 0.7f, 36f)
    val two = a.width() < 240 && a.height() >= 70
    val y = if (two) cy - 10 else cy
    skyIcon(wx.sky, wx.day, a.left + isz / 2, y, isz)
    val size = fit(t, a.width() * 0.34f, min(a.height() * 0.34f, 22f), 600)
    var x = a.left + isz + 10
    x += temp(wx.temp, x, y, size, weight = 600) + 10
    if (two) { text(wx.sky.label, a.left, a.bottom - 2, 13.5f, c.dim, weight = 600, maxW = a.width()); return }
    val hw = hiLoWidth(wx, 13f)
    val showHiLo = a.width() >= 300
    val mw = a.right - x - if (showHiLo) hw + 12 else 0f
    if (mw > 60) textMid(wx.sky.label, x, y, 16f, c.dim, weight = 600, maxW = mw)
    if (showHiLo) hiLo(wx, a.right, y + digitH(13f, 600, Voice.Label) / 2, 13f, Align.End)
}

// TEMP: lets the render harness try other skies. Remove before shipping.
internal fun Scene.demoSky(w: WeatherInfo): WeatherInfo {
    val k = cfg.opt("sky").ifEmpty { return w }
    val sky = Sky.valueOf(k)
    return WeatherInfo(w.place, w.unit, w.temp, w.feels, w.humidity, w.wind, w.windUnit, w.windDir, w.pressure, sky, cfg.opt("night") != "1", w.uv, w.aqi, w.pm25, w.rainNow, w.hours,
        w.days.map { com.aalish.tessera.core.data.DayPoint(it.date, it.hi, it.lo, it.sky, it.rainChance, it.sunrise + cfg.num("shift", 0) * 3_600_000L, it.sunset + cfg.num("shift", 0) * 3_600_000L, it.uv) }, w.lat, w.lon, w.updated, w.zone)
}
