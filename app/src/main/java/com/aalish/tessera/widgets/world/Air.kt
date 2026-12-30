package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.dial
import com.aalish.tessera.core.draw.meter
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

/** One reading from the air around you, as a dial or a number, or six of them side by side. */
val airSpec = WidgetSpec(
    id = "air", name = "Air", category = Category.Weather,
    blurb = "UV, air quality, humidity, wind, pressure or feels-like as one clear reading.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("gauge", "Gauge"), StyleSpec("number", "Number"), StyleSpec("grid", "All readings")),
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
        style == "grid" && (a.width() >= 140 || a.height() >= 130 && a.width() >= 62) -> airGrid(wx, m)
        h < 112 -> airRow(m)
        w < 110 -> airSmall(m)
        style == "number" -> airNumber(m)
        else -> airGauge(m)
    }
}

internal class Metric(
    val id: String, val label: String, val short: String, val value: String, val unit: String,
    /** Position on the scale, 0..1. */
    val frac: Float,
    val level: String, val tone: Int, val icon: String, val hint: String,
    /** Where the wind comes from in degrees, for the compass; null for every other reading. */
    val bearing: Float? = null,
)

private fun compass(deg: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((deg % 360 + 360) % 360 + 22) / 45) % 8]
private fun compassWords(deg: Int) = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")[(((deg % 360 + 360) % 360 + 22) / 45) % 8]

internal fun Scene.metric(wx: WeatherInfo, id: String): Metric = when (id) {
    "aqi" -> {
        val v = wx.aqi
        val band = when { v == null -> 0; v <= 50 -> 0; v <= 100 -> 1; v <= 150 -> 2; v <= 200 -> 3; v <= 300 -> 4; else -> 5 }
        val level = if (v == null) "No reading" else listOf("Good", "Moderate", "Sensitive", "Unhealthy", "Very unhealthy", "Hazardous")[band]
        Metric(id, "Air quality", "AQI", v?.toString() ?: "–", "", ((v ?: 0) / 300f).coerceIn(0f, 1f), level, if (v == null) c.dim else status(listOf(c.good, c.warn, c.warn, c.bad, c.bad, c.bad)[band]),
            "eco", wx.pm25?.let { "PM2.5 at ${if (it >= 10) it.roundToInt().toString() else "%.1f".format(it)}" } ?: "")
    }
    "humidity" -> {
        val v = wx.humidity
        val dew = wx.temp - (100 - v) / 5.0
        Metric(id, "Humidity", "Humidity", "$v", "%", v / 100f, when { v < 30 -> "Dry"; v < 62 -> "Comfortable"; v < 80 -> "Humid"; else -> "Very humid" }, c.accent,
            "humidity_percentage", "Dew point ${deg(dew)}")
    }
    "wind" -> {
        val kmh = wx.wind * when (wx.windUnit.lowercase()) { "mph" -> 1.609; "m/s" -> 3.6; "kn", "kt", "knots" -> 1.852; else -> 1.0 }
        val level = when { kmh < 2 -> "Calm"; kmh < 20 -> "Light"; kmh < 39 -> "Breezy"; kmh < 62 -> "Windy"; kmh < 89 -> "Gale"; else -> "Storm" }
        Metric(id, "Wind", "Wind", "${wx.wind.roundToInt()}", wx.windUnit, (kmh / 80).toFloat().coerceIn(0f, 1f), "$level, ${compass(wx.windDir)}", c.accent, "air",
            "From the ${compassWords(wx.windDir)}", bearing = wx.windDir.toFloat())
    }
    "pressure" -> {
        val v = wx.pressure
        Metric(id, "Pressure", "Pressure", "${v.roundToInt()}", "hPa", ((v - 980) / 60).toFloat().coerceIn(0f, 1f), when { v < 1005 -> "Low"; v < 1021 -> "Normal"; else -> "High" }, c.accent,
            "speed", "")
    }
    "feels" -> {
        val lo = minOf(wx.lo(), wx.feels, wx.temp) - 2
        val hi = maxOf(wx.hi(), wx.feels, wx.temp) + 2
        val diff = (wx.feels - wx.temp).roundToInt()
        val level = when { diff >= 1 -> "$diff° warmer"; diff <= -1 -> "${-diff}° cooler"; else -> "As it is" }
        Metric(id, "Feels like", "Feels", deg(wx.feels), "", ((wx.feels - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f), level, c.accent, "thermostat", "Actual ${deg(wx.temp)}")
    }
    else -> {
        val v = wx.uv
        val n = v.roundToInt()
        val peak = wx.hours.take(24).maxByOrNull { it.uv }
        Metric("uv", "UV index", "UV", "$n", "", (v / 11).toFloat().coerceIn(0f, 1f), when { n < 3 -> "Low"; n < 6 -> "Moderate"; n < 8 -> "High"; n < 11 -> "Very high"; else -> "Extreme" },
            status(when { n < 3 -> c.good; n < 8 -> c.warn; else -> c.bad }), "wb_sunny", if (peak != null && peak.uv >= 3) "Peaks around ${hourText(at(peak.time, wx.zone))}" else "")
    }
}

/** Colour of the scale: the status in the smooth look, plain light on a grid, where only the last mark may shout. */
private fun Scene.scale(m: Metric) = if (grainy) c.text else m.tone

private const val OPEN = 225f
private const val SWEEP = 270f

/** The dial for one metric, open at the bottom. Wind gets a compass with the mark where it blows from. */
private fun Scene.airDial(m: Metric, x: Float, y: Float, r: Float) {
    val sw = if (grainy) (r * 0.13f).coerceIn(4f, 9f) else (r * 0.15f).coerceIn(4.5f, 12f)
    val rr = r - sw / 2
    if (m.bearing == null) { dial(x, y, rr, sw, m.frac.coerceAtLeast(0.01f), scale(m), tip = c.pop, start = OPEN, sweep = SWEEP); return }
    if (grainy) {
        // A fan of lit marks around the bearing, brightest where the wind comes from.
        val step = 360f / ringMarks(rr, sw)
        val mid = (m.bearing / step).roundToInt() * step
        ring(x, y, rr, sw, c.track)
        arc(x, y, rr, mid - step * 2, step * 5, sw, c.text)
        if (dotted) arc(x, y, rr, mid, step * 0.6f, sw, c.pop)
        else Math.toDegrees((sw / rr).toDouble()).toFloat().let { arc(x, y, rr, m.bearing - it / 2, it, sw, c.pop) }
    } else {
        ring(x, y, rr, sw, c.track)
        arc(x, y, rr, m.bearing - 20, 40f, sw, c.pop)
    }
    if (r >= 40) for ((i, l) in listOf("N", "E", "S", "W").withIndex()) {
        val d = rr - sw / 2 - 10
        textMid(l, x + d * sin(i * PI / 2).toFloat(), y - d * cos(i * PI / 2).toFloat(), 11.5f, if (i == 0) c.text else c.dim, Align.Center, if (i == 0) 700 else 500)
    }
}

private fun Scene.airDialText(m: Metric, x: Float, y: Float, r: Float) {
    val compass = m.bearing != null
    val unit = m.unit.isNotEmpty() && r >= 34
    val size = fit(m.value, r * (if (compass) 0.95f else 1.2f), r * (if (compass) 0.46f else if (unit) 0.52f else 0.8f), 600)
    val dh = digitH(size, 600)
    val mid = y - if (unit) 6f else 0f
    val hang = if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f
    textMid(m.value, x + hang, mid, size, c.text, Align.Center, 600, show(size))
    if (unit) text(m.unit, x, mid + dh / 2 + 15, 12f, c.dim, Align.Center, 600)
}

// ---- gauge -------------------------------------------------------------------------------------------------------

private fun Scene.airGauge(m: Metric) {
    val a = box
    if (sideCard(a)) {
        val r = min(a.height() / 2, a.width() * 0.27f)
        val y = cy + if (m.bearing == null) r * 0.1f else 0f
        airDial(m, a.left + r, y, r)
        airDialText(m, a.left + r, y, r)
        val x = a.left + r * 2 + min(26f, a.width() * 0.08f)
        val tw = a.right - x
        val hint = m.hint.isNotEmpty()
        val top = cy - (if (hint) 62f else 42f) / 2
        text(m.label, x, top + 12, 13.5f, c.dim, weight = 500, maxW = tw)
        val (ls, face) = snugShow(m.level, tw, 24f)
        text(m.level, x, top + 40, ls, weight = 600, voice = face)
        if (hint) paragraph(m.hint, x, top + 49, tw, 13f, c.dim, maxLines = 2)
        return
    }
    val label = a.height() >= 110
    val compass = m.bearing != null
    // The opening of the dial holds the level; the name of the reading goes under it all.
    val foot = if (!label) 0f else 20f
    // Small dials are too tight for a word between the ends of the arc, so there it goes just under them.
    val tight = min(a.width() / 2, (a.height() - foot) / 1.86f) < 60f
    val tall = if (compass) 2f else if (tight && label) 2.06f else 1.86f
    val r = min(a.width() / 2, (a.height() - foot) / tall)
    val top = a.top + (a.height() - foot - r * tall) / 2
    airDial(m, cx, top + r, r)
    airDialText(m, cx, top + r, r)
    if (!label) return
    if (!compass && r >= 40) text(m.level, cx, top + r * (if (tight) 2.04f else 1.83f), snug(m.level, r * if (tight) 1.8f else 1.1f, 13f, 600), align = Align.Center, weight = 600)
    text(if (compass) m.level else m.label, cx, min(top + r * tall + 21, a.bottom), 13f, c.dim, Align.Center, 500, maxW = a.width())
}

// ---- number ------------------------------------------------------------------------------------------------------

/** The dial laid flat. */
private fun Scene.airScale(m: Metric, r: RectF) = meter(r, m.frac.coerceAtLeast(0.01f), scale(m), tip = c.pop)

private fun Scene.airNumber(m: Metric) {
    val a = box
    val scale = a.height() >= 110
    val side = a.width() >= 220
    val under = if (side) 0f else 24f
    // On a grid the scale is one more row of the digits' own dots.
    fun size(th: Float) = fitValueUnit(m.value, m.unit, a.width() * if (side) 0.62f else 1f, (a.height() - 24 - under - if (scale) th + 14 else 0f).coerceIn(14f, 120f), 600, 0.3f)
    val th = if (grainy) (textCell(size(8f), 600) * MARK).coerceIn(5f, pitch * 1.85f) else 7f
    val size = size(th)
    val dh = digitH(size, 600)
    val low = a.bottom - if (scale) th + 14 else 0f
    text(m.label, a.left, a.top + 11, 13.5f, c.dim, weight = 600, maxW = a.width())
    val base = (a.top + 24 + low - under + dh) / 2
    valueUnit(m.value, m.unit, a.left - if (grainy) 0f else size * 0.04f, base, size, weight = 600, unitScale = 0.3f)
    if (side) {
        // The verdict stands on the digits' baseline at the far side.
        val (ls, face) = snugShow(m.level, a.width() * 0.45f, 24f)
        text(m.level, a.right, base, ls, align = Align.End, weight = 600, voice = face)
        if (m.hint.isNotEmpty()) text(m.hint, a.right, a.top + 11, 13f, c.dim, Align.End, maxW = a.width() - measure(m.label, 13.5f, 600) - 16)
    } else text(m.level, a.left, low, snug(m.level, a.width(), 14.5f, 600), weight = 600)
    if (scale) airScale(m, RectF(a.left, a.bottom - th, a.right, a.bottom))
}

// ---- grid: every reading, no boxes ----------------------------------------------------------------------------------

private fun Scene.airGrid(wx: WeatherInfo, chosen: Metric) {
    val a = box
    val ids = listOf(chosen.id) + METRICS.map { it.first }.filter { it != chosen.id }
    fun reading(id: String) = if (id == chosen.id) chosen else metric(wx, id)
    if (a.width() < 124) {
        // Narrow: a list, names left and numbers right.
        val n = min(ids.size, (a.height() / 24f).toInt()).coerceAtLeast(1)
        val rh = a.height() / n
        ids.take(n).forEachIndexed { i, id ->
            val m = reading(id)
            val y = a.top + rh * (i + 0.5f)
            icon(m.icon, a.left + 8, y, 17f, if (i == 0) c.pop else c.dim, true)
            textMid(m.value, a.right, y, 16f, align = Align.End, weight = 600, voice = show(16f), maxW = a.width() - 22)
        }
        return
    }
    val cols = if (a.width() >= 280) 3 else 2
    val rows = (a.height() / 46f).toInt().coerceIn(1, 6 / cols)
    val gap = 14f
    val tw = (a.width() - gap * (cols - 1)) / cols
    val th = a.height() / rows
    val shown = ids.take(cols * rows).map { reading(it) }
    fun unitOf(m: Metric) = if (m.unit.length <= 1 || tw >= 84) m.unit else ""
    val most = min(th * 0.42f, 34f)
    // One number size for the whole grid.
    val size = shown.minOf { fitValueUnit(it.value, unitOf(it), tw, most, 600, 0.45f) }.coerceAtLeast(13f)
    val dh = digitH(size, 600)
    val icons = tw >= 84
    // Cards with air to spare show where each number stands on its scale.
    val scales = th >= dh + 44
    val block = 11 + 9 + dh + if (scales) 16f else 0f
    shown.forEachIndexed { i, m ->
        val x = a.left + (i % cols) * (tw + gap)
        // First row at the top edge, last row on the bottom edge.
        val y = if (rows == 1) a.top + (th - block) / 2 else a.top + (i / cols) * (a.height() - block) / (rows - 1)
        val lead = i == 0
        if (icons) {
            icon(m.icon, x + 8, y + 5f, 17f, if (lead && !scales) c.pop else c.dim, true)
            text(m.short, x + 23, y + 10, 12.5f, c.dim, weight = 500, maxW = tw - 23)
        } else if (lead && !scales) nowLabel(m.short, x, y + 10, snug(m.short, tw - 9, 12.5f, 700), Align.Start)
        else text(m.short, x, y + 10, snug(m.short, tw, 12.5f), c.dim, weight = 500, maxW = tw)
        valueUnit(m.value, unitOf(m), x, y + 20 + dh, size, unitScale = 0.45f)
        if (scales) RectF(x, y + block - 5, x + tw, y + block).let { r ->
            if (grainy) meter(r, m.frac.coerceAtLeast(0.01f), c.text, tip = if (lead) c.pop else null) else meter(r, m.frac.coerceAtLeast(0.01f), if (lead) c.pop else c.dim)
        }
    }
}

// ---- rows and tiny sizes ----------------------------------------------------------------------------------------------

private fun Scene.airRow(m: Metric) {
    val a = box
    val two = a.height() >= 52
    val roomy = a.width() >= 240
    var x: Float
    if (style != "number" && a.width() >= 140 && two) {
        val r = a.height() / 2 + if (m.bearing == null) 2f else 0f
        val y = cy + if (m.bearing == null) r * 0.07f else 0f
        airDial(m, a.left + r, y, r)
        val size = fit(m.value, r * 1.15f, r * 0.62f, 600)
        textMid(m.value, a.left + r + if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f, y, size, c.text, Align.Center, 600, show(size))
        x = a.left + r * 2 + if (roomy) 16 else 11
    } else {
        val unit = if (m.unit.length <= 4) m.unit else ""
        val size = fitValueUnit(m.value, unit, a.width() * (if (roomy) 0.34f else 0.5f), min(a.height() * 0.7f, 48f), 600, 0.3f)
        x = a.left + valueUnit(m.value, unit, a.left, cy + digitH(size, 600) / 2, size, unitScale = 0.3f) + 14
        if (roomy && two) {
            // The scale takes the rest of the strip, with the words above it.
            text(m.label, x, cy - 4, 13f, c.dim)
            text(m.level, a.right, cy - 4, 13f, align = Align.End, weight = 600, maxW = a.right - x - measure(m.label, 13f) - 8)
            airScale(m, RectF(x, cy + 7, a.right, cy + 14))
            return
        }
    }
    if (a.right - x < 34) return
    if (!two) { textMid(m.short, x, cy, 13f, c.dim, maxW = a.right - x); return }
    val name = if (measure(m.label, 13f) <= a.right - x) m.label else m.short
    val level = if (measure(m.level, 11.5f, 600) <= a.right - x) m.level else m.level.substringBefore(',')
    text(name, x, cy - 4, 13f, c.dim, maxW = a.right - x)
    text(level, x, cy + 15, snug(level, a.right - x, 15f, 600), weight = 600, maxW = a.right - x)
    if (roomy && m.hint.isNotEmpty() && a.right - x > measure(level, 15f, 600) + measure(m.hint, 13f) + 16) text(m.hint, a.right, cy + 15, 13f, c.dim, Align.End)
}

private fun Scene.airSmall(m: Metric) {
    val a = box
    if (h >= 150) {
        val name = snug(m.short, a.width(), 12f)
        if (measure(m.short, name) <= a.width()) text(m.short, cx, a.top + 10, name, c.dim, Align.Center)
        else icon(m.icon, cx, a.top + 6, 17f, c.dim, true)
        val size = fit(m.value, a.width(), 34f, 600)
        val dh = digitH(size, 600)
        textMid(m.value, cx + if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f, a.top + 24 + dh / 2, size, align = Align.Center, weight = 600, voice = show(size))
        val top = a.top + 24 + dh + (if (m.unit.isNotEmpty()) 20f else 0f) + 10
        if (m.unit.isNotEmpty()) text(m.unit, cx, top - 12, 12f, c.dim, Align.Center, 600)
        val lv = m.level.substringBefore(',')
        // The verdict wraps between words, never inside one.
        val word = lv.split(' ').maxBy { measure(it, 12.5f, 600) }
        val ls = snug(word, a.width() - 1, 12.5f, 600)
        val fits = measure(word, ls, 600) <= a.width()
        val lh = if (fits) paragraph(lv, 0f, 0f, a.width(), ls, weight = 600, maxLines = 2, measureOnly = true) else -8f
        if (fits) paragraph(lv, a.left, a.bottom - lh, a.width(), ls, c.text, Align.Center, 600, maxLines = 2)
        if (a.bottom - lh - 8 - top > 24) airScale(m, RectF(cx - 3.5f, top, cx + 3.5f, a.bottom - lh - 8))
        return
    }
    // The dial with its number, and the name where the dial is open.
    val r = min(a.width() / 2 + 2, (a.height() + 2) / 2)
    val y = cy + if (m.bearing == null) r * 0.02f else 0f
    airDial(m, cx, y, r)
    val size = fit(m.value, r * 1.15f, r * 0.62f, 600)
    textMid(m.value, cx + if (m.value.endsWith("°")) measure("°", size, 600, show(size)) / 2 else 0f, y, size, align = Align.Center, weight = 600, voice = show(size))
    val name = listOf(m.short, m.unit).firstOrNull { it.isNotEmpty() && measure(it, 11.5f) <= r * 1.1f }
    if (s >= 64 && m.bearing == null && name != null) text(name, cx, y + r * 0.95f, 11.5f, c.dim, Align.Center)
}
