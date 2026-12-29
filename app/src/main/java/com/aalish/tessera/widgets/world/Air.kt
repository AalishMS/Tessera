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
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val METRICS = listOf("uv" to "UV index", "aqi" to "Air quality", "humidity" to "Humidity", "wind" to "Wind", "pressure" to "Pressure", "feels" to "Feels like")

/** One reading from the air around you, as a gauge, a number, or several at once. */
val airSpec = WidgetSpec(
    id = "air", name = "Air", category = Category.Weather,
    blurb = "UV, air quality, humidity, wind, pressure or feels-like as one clear gauge.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("gauge", "Gauge"), StyleSpec("number", "Number"), StyleSpec("bento", "Bento")),
    options = listOf(OptionSpec.Choice("metric", "Show", METRICS, "uv")),
    needs = setOf(Need.Weather), refresh = Refresh.Hourly,
) {
    val wx = d.weather
    if (wx == null) { needs("add_location", "Choose a place", Action.Page("weather")); return@WidgetSpec }
    val m = metric(wx, cfg.opt("metric", "uv"))
    description = "${m.label} ${m.value} ${m.unit}, ${m.level}"
    tapAll(Action.Page("weather"))
    val a = box
    when {
        w < 110 && h < 150 -> airSmall(m)
        style == "bento" && (a.width() >= 150 || a.height() >= 130) -> airBento(wx, m)
        h < 112 -> airRow(m)
        w < 110 -> airSmall(m)
        style == "number" -> airNumber(m)
        else -> airGauge(m)
    }
}

internal enum class Dial { Steps, Bands, Fill, Dot, Compass }

internal class Metric(
    val id: String, val label: String, val short: String, val value: String, val unit: String,
    /** Position on the scale, 0..1. */
    val frac: Float,
    val level: String, val tone: Int, val icon: String, val hint: String,
    val kind: Dial, val steps: Int = 0, val lit: Int = 0,
    /** Degrees, for the compass. */
    val bearing: Float = 0f,
    /** Second mark on the scale, or negative. */
    val mark: Float = -1f,
)

private fun compass(deg: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((deg % 360 + 360) % 360 + 22) / 45) % 8]
private fun compassWords(deg: Int) = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")[(((deg % 360 + 360) % 360 + 22) / 45) % 8]

internal fun Scene.metric(wx: WeatherInfo, id: String): Metric = when (id) {
    "aqi" -> {
        val v = wx.aqi
        val band = when { v == null -> 0; v <= 50 -> 0; v <= 100 -> 1; v <= 150 -> 2; v <= 200 -> 3; v <= 300 -> 4; else -> 5 }
        val level = if (v == null) "No reading" else listOf("Good", "Moderate", "Sensitive", "Unhealthy", "Very unhealthy", "Hazardous")[band]
        Metric(id, "Air quality", "AQI", v?.toString() ?: "–", "", ((v ?: 0) / 300f).coerceIn(0f, 1f), level, if (v == null) c.dim else status(listOf(c.good, c.warn, c.warn, c.bad, c.bad, c.bad)[band]),
            "eco", wx.pm25?.let { "PM2.5 at ${if (it >= 10) it.roundToInt().toString() else "%.1f".format(it)}" } ?: "", Dial.Bands, 6, if (v == null) 0 else band + 1)
    }
    "humidity" -> {
        val v = wx.humidity
        val dew = wx.temp - (100 - v) / 5.0
        Metric(id, "Humidity", "Humidity", "$v", "%", v / 100f, when { v < 30 -> "Dry"; v < 62 -> "Comfortable"; v < 80 -> "Humid"; else -> "Very humid" }, c.accent,
            "humidity_percentage", "Dew point ${deg(dew)}", Dial.Fill)
    }
    "wind" -> {
        val kmh = wx.wind * when (wx.windUnit.lowercase()) { "mph" -> 1.609; "m/s" -> 3.6; "kn", "kt", "knots" -> 1.852; else -> 1.0 }
        val level = when { kmh < 2 -> "Calm"; kmh < 20 -> "Light"; kmh < 39 -> "Breezy"; kmh < 62 -> "Windy"; kmh < 89 -> "Gale"; else -> "Storm" }
        Metric(id, "Wind", "Wind", "${wx.wind.roundToInt()}", wx.windUnit, (kmh / 80).toFloat().coerceIn(0f, 1f), "$level, ${compass(wx.windDir)}", c.accent, "air",
            "From the ${compassWords(wx.windDir)}", Dial.Compass, bearing = wx.windDir.toFloat())
    }
    "pressure" -> {
        val v = wx.pressure
        Metric(id, "Pressure", "Pressure", "${v.roundToInt()}", "hPa", ((v - 980) / 60).toFloat().coerceIn(0f, 1f), when { v < 1005 -> "Low"; v < 1021 -> "Normal"; else -> "High" }, c.accent,
            "speed", "", Dial.Dot, mark = ((1013.25 - 980) / 60).toFloat())
    }
    "feels" -> {
        val lo = minOf(wx.lo(), wx.feels, wx.temp) - 2
        val hi = maxOf(wx.hi(), wx.feels, wx.temp) + 2
        val diff = (wx.feels - wx.temp).roundToInt()
        val level = when { diff >= 1 -> "$diff° warmer"; diff <= -1 -> "${-diff}° cooler"; else -> "As it is" }
        Metric(id, "Feels like", "Feels", deg(wx.feels), "", ((wx.feels - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f), level, c.accent, "thermostat", "Actual ${deg(wx.temp)}",
            Dial.Dot, mark = ((wx.temp - lo) / (hi - lo)).toFloat())
    }
    else -> {
        val v = wx.uv
        val n = v.roundToInt()
        val peak = wx.hours.take(24).maxByOrNull { it.uv }
        Metric("uv", "UV index", "UV", "$n", "", (v / 11).toFloat().coerceIn(0f, 1f), when { n < 3 -> "Low"; n < 6 -> "Moderate"; n < 8 -> "High"; n < 11 -> "Very high"; else -> "Extreme" },
            status(when { n < 3 -> c.good; n < 8 -> c.warn; else -> c.bad }), "wb_sunny", if (peak != null && peak.uv >= 3) "Peaks around ${hourText(at(peak.time, wx.zone))}" else "",
            Dial.Steps, 11, n.coerceIn(0, 11))
    }
}

private fun pt(x: Float, y: Float, r: Float, deg: Float): Pair<Float, Float> {
    val a = deg * PI / 180
    return x + r * sin(a).toFloat() to y - r * cos(a).toFloat()
}

/** The dial for one metric. The arc opens at the bottom; [airDialText] fills the middle. */
private fun Scene.airDial(m: Metric, x: Float, y: Float, r: Float) {
    val sw = (r * 0.16f).coerceIn(4.5f, 13f)
    val rr = r - sw / 2
    val a0 = 225f
    val all = 270f
    when (m.kind) {
        Dial.Steps, Dial.Bands -> {
            val n = m.steps
            val gap = if (n > 8) 4f else 5.5f
            val each = (all - gap * (n - 1)) / n
            for (i in 0 until n) {
                val on = i < m.lit
                val col = when { !on -> c.track; m.kind == Dial.Bands && i < m.lit - 1 -> m.tone.alpha(0.42f); else -> m.tone }
                arc(x, y, rr, a0 + i * (each + gap), each, sw, col, round = false)
            }
        }
        Dial.Fill -> {
            arc(x, y, rr, a0, all, sw, c.track)
            if (m.frac > 0.01f) arc(x, y, rr, a0, all * m.frac, sw, m.tone)
        }
        Dial.Dot -> {
            arc(x, y, rr, a0, all, sw * 0.62f, c.track)
            if (m.mark >= 0) rotated(a0 + all * m.mark.coerceIn(0f, 1f), x, y) { line(x, y - rr - sw * 0.62f, x, y - rr + sw * 0.62f, 2f, c.dim) }
            val (dx, dy) = pt(x, y, rr, a0 + all * m.frac)
            circle(dx, dy, sw * 0.78f, m.tone)
            circle(dx, dy, sw * 0.3f, c.onAccent)
        }
        Dial.Compass -> {
            ring(x, y, rr, sw * 0.5f, c.track)
            for (i in 0 until 8) rotated(i * 45f, x, y) {
                if (i == 0) return@rotated
                line(x, y - rr + sw * 0.7f, x, y - rr + sw * 0.7f + (if (i % 2 == 0) 6f else 3.5f), 1.4f, c.faint)
            }
            if (r >= 36) text("N", x, y - rr + sw * 0.5f + 13.5f, 11.5f, c.dim, Align.Center, 700)
            // The arrow sits where the wind comes from and points the way it blows.
            rotated(m.bearing, x, y) {
                val t = y - rr
                val k = (sw * 1.25f).coerceAtLeast(7f)
                path(Path().apply { moveTo(x, t + k * 1.05f); lineTo(x - k * 0.78f, t - k * 0.62f); lineTo(x, t - k * 0.2f); lineTo(x + k * 0.78f, t - k * 0.62f); close() }, m.tone)
            }
        }
    }
}

private fun Scene.airDialText(m: Metric, x: Float, y: Float, r: Float, level: Boolean = true) {
    val unit = m.unit.isNotEmpty() && r >= 34
    val size = fit(m.value, r * 1.12f, r * (if (unit) 0.42f else 0.5f), 600)
    val dh = digitH(size, 600)
    val mid = y - if (unit) 5f else 0f
    val hang = if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f
    textMid(m.value, x + hang, mid, size, c.text, Align.Center, 600, show(size))
    if (unit) text(m.unit, x, mid + dh / 2 + 15, 12f, c.dim, Align.Center, 600)
    if (level && r >= 34 && m.kind != Dial.Compass) {
        val t = m.level
        text(t, x, y + r * 0.96f, shrink(t, r * 1.5f, 12.5f, 600), if (m.tone == c.accent) c.dim else m.tone, Align.Center, 600, maxW = r * 1.5f)
    }
}

// ---- gauge -------------------------------------------------------------------------------------------------------

private fun Scene.airGauge(m: Metric) {
    val a = box
    if (sideCard(a)) {
        val r = min(a.height() / 2, a.width() * 0.25f)
        airDial(m, a.left + r, cy + r * 0.04f, r)
        airDialText(m, a.left + r, cy + r * 0.04f, r, level = false)
        val x = a.left + r * 2 + min(26f, a.width() * 0.08f)
        val tw = a.right - x
        val hint = m.hint.isNotEmpty()
        val top = cy - (if (hint) 62f else 42f) / 2
        text(m.label, x, top + 12, 13.5f, c.dim, weight = 500, maxW = tw)
        val (ls, face) = shrinkShow(m.level, tw, 24f, 600, 15f)
        text(m.level, x, top + 40, ls, if (m.tone == c.accent) c.text else m.tone, weight = 600, voice = face, maxW = tw)
        if (hint) paragraph(m.hint, x, top + 49, tw, 13f, c.dim, maxLines = 2)
        return
    }
    val head = a.height() >= 120
    val headH = if (head) 22f else 0f
    val compass = m.kind == Dial.Compass
    val foot = if (compass && a.height() >= 150) 20f else 0f
    val r = min(a.width() / 2, (a.height() - headH - foot) / (if (compass) 2f else 1.9f))
    val top = a.top + headH + (a.height() - headH - foot - r * (if (compass) 2f else 1.9f)) / 2
    if (head) {
        icon(m.icon, a.left + 8, a.top + 8, 17f, c.accent, true)
        text(m.label, a.left + 22, a.top + 12.5f, 13.5f, c.dim, weight = 600, maxW = a.width() - 22)
    }
    airDial(m, cx, top + r, r)
    airDialText(m, cx, top + r, r)
    if (foot > 0) text(m.level, cx, a.bottom, 12.5f, c.dim, Align.Center, 600, maxW = a.width())
}

// ---- number ------------------------------------------------------------------------------------------------------

/** A straight scale with a marker, the linear cousin of the dial. */
private fun Scene.airScale(m: Metric, l: Float, r: Float, y: Float) {
    val th = 5f
    val kind = m.kind
    if (kind == Dial.Steps || kind == Dial.Bands) {
        val n = m.steps
        val gap = 3f
        val each = (r - l - gap * (n - 1)) / n
        for (i in 0 until n) {
            val on = i < m.lit
            val col = when { !on -> c.track; kind == Dial.Bands && i < m.lit - 1 -> m.tone.alpha(0.42f); else -> m.tone }
            rect(RectF(l + i * (each + gap), y - th / 2, l + i * (each + gap) + each, y + th / 2), col, th / 2)
        }
        return
    }
    rect(RectF(l, y - th / 2, r, y + th / 2), c.track, th / 2)
    val mx = lerp(l, r, m.frac).coerceIn(l + th, r - th)
    if (kind == Dial.Fill || kind == Dial.Compass) rect(RectF(l, y - th / 2, mx, y + th / 2), m.tone, th / 2)
    else {
        if (m.mark >= 0) lerp(l, r, m.mark.coerceIn(0f, 1f)).let { line(it, y - 6, it, y + 6, 2f, c.dim) }
        circle(mx, y, 6.5f, m.tone); circle(mx, y, 2.4f, c.onAccent)
    }
}

private fun Scene.airNumber(m: Metric) {
    val a = box
    icon(m.icon, a.left + 9, a.top + 9, 19f, c.accent, true)
    text(m.label, a.left + 25, a.top + 14, 13.5f, c.dim, weight = 600, maxW = a.width() - 25)
    val scale = a.height() >= 120
    val bottom = a.bottom - if (scale) 16f else 0f
    val levelBase = bottom - if (scale) 6f else 0f
    val lw = text(m.level, a.left, levelBase, shrink(m.level, a.width(), 14.5f, 600), if (m.tone == c.accent) c.text else m.tone, weight = 600, maxW = a.width())
    if (m.hint.isNotEmpty() && a.width() - lw > measure(m.hint, 12.5f) + 14) text(m.hint, a.right, levelBase, 12.5f, c.dim, Align.End)
    val zoneTop = a.top + 30
    val zoneBot = levelBase - 22
    val size = fitValueUnit(m.value, m.unit, a.width(), min(zoneBot - zoneTop, a.width() * 0.42f).coerceAtLeast(14f), 600, 0.3f)
    valueUnit(m.value, m.unit, a.left - size * 0.04f, zoneBot, size, weight = 600, unitScale = 0.3f)
    if (scale) airScale(m, a.left, a.right, a.bottom - 3)
}

// ---- bento -------------------------------------------------------------------------------------------------------

private fun Scene.airBento(wx: WeatherInfo, chosen: Metric) {
    val a = box
    val ids = listOf(chosen.id) + METRICS.map { it.first }.filter { it != chosen.id }
    if (a.width() < 124) {
        // Narrow: a list reads better than cramped tiles.
        val n = min(ids.size, (a.height() / 26f).toInt()).coerceAtLeast(1)
        val rh = min(a.height() / n, 38f)
        val top = a.top + (a.height() - rh * n) / 2
        ids.take(n).forEachIndexed { i, id ->
            val m = if (id == chosen.id) chosen else metric(wx, id)
            val y = top + rh * (i + 0.5f)
            icon(m.icon, a.left + 8, y, 17f, c.accent, true)
            val vw = text(m.value, a.left + 25, y + digitH(16f, 600, show(16f)) / 2, 16f, weight = 600, voice = show(16f))
            val tag = when (m.id) { "uv" -> "UV"; "aqi" -> "AQI"; "feels" -> "feels"; else -> m.unit }
            text(tag, a.left + 25 + vw + 5, y + digitH(16f, 600) / 2, 12f, c.dim, maxW = a.right - a.left - 30 - vw)
        }
        return
    }
    val cols = when { a.width() >= 280 -> 3; else -> 2 }
    val rows = when { a.height() >= 250 && cols == 2 -> 3; a.height() >= 104 -> 2; else -> 1 }
    val gap = 6f
    val tw = (a.width() - gap * (cols - 1)) / cols
    val th = (a.height() - gap * (rows - 1)) / rows
    val rad = innerRadius()
    val shown = ids.take(cols * rows).map { if (it == chosen.id) chosen else metric(wx, it) }
    val p = min(11f, th * 0.16f)
    val label = th >= 50
    // Narrow tiles keep only one-letter units; the icon already says what the number is.
    fun unitOf(m: Metric) = if (m.unit.length <= (if (tw >= 84) 4 else 1)) m.unit else ""
    fun own(m: Metric) = fitValueUnit(m.value, unitOf(m), tw - p * 2, min(if (label) th - p * 2 - 22 else th - p * 2, 19f).coerceAtLeast(10f), 600, 0.5f)
    // One number size for the whole grid, unless a single long value would drag it under 13.
    val common = shown.minOf { own(it) }.coerceAtLeast(13f)
    shown.forEachIndexed { i, m ->
        val l = a.left + (i % cols) * (tw + gap)
        val t = a.top + (i / cols) * (th + gap)
        val r = RectF(l, t, l + tw, t + th)
        tile(r, c.tile, rad)
        if (label) {
            val ix = if (tw >= 84) r.right - p - 7 else r.left + p + 7
            if (tw >= 84) text(m.short, r.left + p, r.top + p + 10, shrink(m.short, tw - p * 2 - 20, 12f, 500, floor = 11f), c.dim, weight = 500, maxW = tw - p * 2 - 20)
            if (m.kind == Dial.Compass) rotated(m.bearing + 180f, ix, r.top + p + 6) { icon("navigation", ix, r.top + p + 6, 15f, c.accent, true) }
            else icon(m.icon, ix, r.top + p + 6, if (tw >= 84) 15f else 16f, if (m.tone != c.accent) m.tone else if (tw >= 84) c.faint else c.accent, true)
        }
        val unit = unitOf(m)
        val size = min(own(m), common)
        valueUnit(m.value, unit, r.left + p, if (label) r.bottom - p - 1 else r.centerY() + digitH(size, 600) / 2, size, unitScale = 0.5f)
    }
}

// ---- rows and tiny sizes ----------------------------------------------------------------------------------------------

private fun Scene.airRow(m: Metric) {
    val a = box
    val two = a.height() >= 52
    val r = a.height() / 2
    if (style != "number" && a.width() >= 150 && two) {
        airDial(m, a.left + r, cy, r)
        val size = fit(m.value, r * 1.05f, r * 0.46f, 600)
        textMid(m.value, a.left + r + if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f, cy + if (m.kind == Dial.Compass) 3f else 0f, size, c.text, Align.Center, 600, show(size))
        val x = a.left + r * 2 + 14
        text(m.label, x, cy - 3, 13f, c.dim, maxW = a.right - x)
        val lv = m.level
        text(lv, x, cy + 16, shrink(lv, a.right - x, 15f, 600, floor = 12f), if (m.tone == c.accent) c.text else m.tone, weight = 600, maxW = a.right - x)
        return
    }
    val unit = if (m.unit.length <= 4) m.unit else ""
    val size = fitValueUnit(m.value, unit, a.width() * 0.5f, min(a.height() * 0.5f, 34f), 600, 0.4f)
    val vw = valueUnit(m.value, unit, a.left, cy + digitH(size, 600) / 2, size, unitScale = 0.4f)
    val x = a.left + vw + 12
    if (a.right - x < 40) return
    if (two) {
        text(m.short, x, cy - 3, 12.5f, c.dim, maxW = a.right - x)
        text(m.level, x, cy + 15, shrink(m.level, a.right - x, 14.5f, 600), if (m.tone == c.accent) c.text else m.tone, weight = 600, maxW = a.right - x)
    } else textMid(m.short, x, cy, 13f, c.dim, maxW = a.right - x)
}

private fun Scene.airSmall(m: Metric) {
    val a = box
    if (h >= 150) {
        icon(m.icon, cx, a.top + 12, 22f, c.accent, true)
        text(m.short, cx, a.top + 40, 12f, c.dim, Align.Center, maxW = a.width())
        val size = fit(m.value, a.width(), 26f, 600)
        textMid(m.value, cx + if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f, cy + 6, size, align = Align.Center, weight = 600, voice = show(size))
        if (m.unit.isNotEmpty()) text(m.unit, cx, cy + 6 + digitH(size, 600) / 2 + 16, 12f, c.dim, Align.Center, 600)
        val lv = m.level.substringBefore(',')
        paragraph(lv, a.left, a.bottom - 30, a.width(), 12.5f, if (m.tone == c.accent) c.dim else m.tone, Align.Center, 600, maxLines = 2)
        return
    }
    val tiny = s < 64
    val size = fit(m.value, w - (if (tiny) 14f else pad * 2), if (tiny) s * 0.24f else min(22f, a.height() * 0.28f), 600)
    val hang = if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f
    if (tiny) {
        icon(m.icon, cx, cy - s * 0.19f, s * 0.34f, c.accent, true)
        textMid(m.value, cx + hang, cy + s * 0.22f, size, align = Align.Center, weight = 600, voice = show(size))
        return
    }
    icon(m.icon, cx, a.top + 12, 22f, c.accent, true)
    textMid(m.value, cx + hang, cy + 4, size, align = Align.Center, weight = 600, voice = show(size))
    text(m.short, cx, a.bottom, 11.5f, c.dim, Align.Center, maxW = a.width())
}
