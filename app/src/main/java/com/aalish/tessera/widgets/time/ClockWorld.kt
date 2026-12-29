package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_ZONES = "America/New_York,Europe/London,Asia/Tokyo"

private class City(val zone: ZoneId, val name: String, val at: ZonedDateTime, val offsetMin: Int, val dayShift: Int) {
    val day get() = at.hour in 6..17
    /** "+9 h", "−3½ h" or "Same time". */
    val offset: String get() {
        if (offsetMin == 0) return "Same time"
        val m = abs(offsetMin)
        val part = when (m % 60) { 0 -> "${m / 60}"; 30 -> if (m < 60) "½" else "${m / 60}½"; else -> "${m / 60}:${m % 60}" }
        return (if (offsetMin > 0) "+" else "\u2212") + part + " h"
    }
    val note: String get() = when (dayShift) { 1 -> "Tomorrow, $offset"; -1 -> "Yesterday, $offset"; else -> offset }
    /** The name, or its initials ("NY") when several words cannot fit in [room]. */
    fun label(room: Float, width: (String) -> Float): String =
        if (width(name) <= room || !name.contains(' ')) name else name.split(' ').mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
}

/** Other places, right now. The day and night cues and the timeline are drawn, so it redraws each quarter hour. */
val clockWorldSpec = WidgetSpec(
    id = "clock_world", name = "World clock", category = Category.Time,
    blurb = "Up to six cities, with who is awake and how far ahead they are.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("list", "List"), StyleSpec("dials", "Dials"), StyleSpec("band", "Daylight")),
    options = listOf(OptionSpec.Zones("zones", "Cities", 6, DEFAULT_ZONES)),
    refresh = Refresh.Quarter,
) {
    val cities = cfg.opt("zones", DEFAULT_ZONES).ifBlank { DEFAULT_ZONES }.split(',').mapNotNull { id ->
        val zone = runCatching { ZoneId.of(id.trim()) }.getOrNull() ?: return@mapNotNull null
        val at = d.now.withZoneSameInstant(zone)
        City(zone, id.trim().substringAfterLast('/').replace('_', ' '), at, (at.offset.totalSeconds - d.now.offset.totalSeconds) / 60,
            (at.toLocalDate().toEpochDay() - d.today.toEpochDay()).toInt())
    }.take(6)
    description = cities.joinToString { it.name }
    whole(Action.Alarms)
    when {
        cities.isEmpty() -> { icon("public", cx, cy - 8, min(30f, s * 0.36f), c.accent); if (h > 90 && w > 100) text("Pick a city", cx, cy + 26, 13f, c.dim, Align.Center); tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner) }
        w < 100 || h < 60 || (h < 112 && w < 160) -> single(cities[0])
        h < 112 -> columns(cities)
        style == "dials" -> dials(cities)
        style == "band" -> daylight(cities)
        else -> rows(cities)
    }
}

private fun Scene.cue(city: City, x: Float, y: Float, size: Float) =
    icon(if (city.day) "light_mode" else "dark_mode", x, y, size, if (city.day) c.accent else c.dim, true)

/** One city in a small cell. */
private fun Scene.single(city: City) {
    val a = area
    val p = hourPattern("HH:mm", "h:mm")
    if (wide) {
        val ts = fitClock(p, a.width() * 0.5f, a.height() * 0.44f, 600)
        clockMid("HH:mm", "h:mm", a.right, cy, ts, c.text, Align.End, 600, zone = city.zone)
        val room = a.width() - clockWidth(p, ts, 600) - 10
        textMid(city.name, a.left, cy, min(15f, fit(city.name, room, 1e6f, 600, Voice.Label)).coerceAtLeast(11f), c.dim, weight = 600, maxW = room)
    } else {
        val name = city.label(a.width()) { measure(it, 11f, 600) }
        val ns = min(13f, fit(name, a.width(), 1e6f, 600, Voice.Label)).coerceAtLeast(11f)
        val ts = fitClock(p, a.width(), a.height() * 0.3f, 600)
        val dh = digitH(ts, 600)
        val top = cy - (dh + ns * 1.5f) / 2
        text(name, cx, top + ns * 0.72f, ns, c.accent, Align.Center, 600, maxW = a.width())
        clock("HH:mm", "h:mm", cx, top + ns * 1.5f + dh, ts, c.text, Align.Center, 600, zone = city.zone)
    }
}

/** A strip: cities side by side, name over time. */
private fun Scene.columns(cities: List<City>) {
    val a = area
    val p = hourPattern("HH:mm", "h:mm")
    val n = min(cities.size, max(1, (a.width() / 84f).toInt()))
    val cw = a.width() / n
    val ts = fitClock(p, cw - 16, a.height() * 0.36f, 600)
    val dh = digitH(ts, 600)
    val ns = 12.5f
    val top = cy - (ns * 0.72f + ns * 0.95f + dh) / 2
    for (i in 0 until n) {
        val city = cities[i]
        val x = a.left + cw * i
        if (i > 0) line(x - 1, a.top + 6, x - 1, a.bottom - 6, 1f, c.track)
        val tx = x + if (i == 0) 0f else 12f
        cue(city, tx + 6, top + ns * 0.36f, 13f)
        text(city.name, tx + 17, top + ns * 0.72f, ns, c.dim, weight = 600, maxW = cw - 30)
        clock("HH:mm", "h:mm", tx, top + ns * 1.67f + dh, ts, c.text, Align.Start, 600, zone = city.zone)
    }
}

/** A row per city: who is awake, the name, how far ahead, and the time set large. */
private fun Scene.rows(cities: List<City>) {
    val a = area
    val p = hourPattern("HH:mm", "h:mm")
    val twoCol = a.width() >= 300 && cities.size > (a.height() / 44f).toInt()
    val cols = if (twoCol) 2 else 1
    val colGap = 22f
    val cw = (a.width() - colGap * (cols - 1)) / cols
    val narrow = cw < 150
    val perCol = min(ceil(cities.size / cols.toFloat()).toInt(), max(1, (a.height() / (if (narrow) 46f else 38f)).toInt()))
    // A large widget gets taller rows and larger type rather than the same list adrift in the middle.
    val kw = (cw / 250f).coerceIn(1f, 1.4f)
    val rowH = min(a.height() / perCol, if (narrow) 62f else 66f * kw)
    val k = min(rowH / 60f, kw).coerceAtLeast(1f)
    val top = a.top + (a.height() - rowH * perCol) / 2
    val shown = cities.take(perCol * cols)
    shown.forEachIndexed { i, city ->
        val x = a.left + (i / perCol) * (cw + colGap)
        val y = top + (i % perCol) * rowH
        val mid = y + rowH / 2
        if (i % perCol > 0) line(x, y, x + cw, y, 1f, c.track)
        if (narrow) {
            // Name over time, with the sun or moon at the far end.
            val ts = min(fitClock(p, cw - 26, rowH * 0.3f, 600), 26f)
            val dh = digitH(ts, 600)
            val ns = 12.5f
            val t0 = mid - (ns * 0.72f + ns * 0.8f + dh) / 2
            text(city.label(cw - 24) { measure(it, ns, 600) }, x, t0 + ns * 0.72f, ns, c.dim, weight = 600, maxW = cw - 24)
            clock("HH:mm", "h:mm", x - ts * 0.03f, t0 + ns * 1.52f + dh, ts, c.text, Align.Start, 600, zone = city.zone)
            cue(city, x + cw - 9, mid, 17f)
            return@forEachIndexed
        }
        val two = rowH >= 44
        val icon = cw >= 190
        var tx = x
        if (icon) {
            val ir = min(15f * k, rowH * 0.3f)
            circle(x + ir, mid, ir, if (city.day) c.soft else c.tile)
            icon(if (city.day) "light_mode" else "dark_mode", x + ir, mid, ir * 1.15f, if (city.day) c.onSoft else c.dim, true)
            tx = x + ir * 2 + 11
        }
        // The name is never cut to make room for the time: the time gives way first.
        val ns = 15f * k
        val qs = 12f * min(k, 1.2f)
        val nameW = min(max(measure(city.name, ns, 600), if (two) measure(city.note, qs) else 0f), (x + cw - tx) * 0.62f)
        val ts = min(fitClock(p, x + cw - tx - nameW - 10, rowH * 0.36f, 600), 30f * k)
        val room = x + cw - tx - clockWidth(p, ts, 600) - 8
        if (two) {
            text(city.name, tx, mid - 2.5f * k, ns, c.text, weight = 600, maxW = room)
            text(city.note, tx, mid + 13f * k, qs, c.dim, maxW = room)
        } else textMid(city.name, tx, mid, 14.5f, c.text, weight = 600, maxW = room)
        clockMid("HH:mm", "h:mm", x + cw, mid, ts, c.text, Align.End, 600, zone = city.zone)
    }
}

/** Plate and hand colours for a dial: daylight is the lighter plate in either theme. */
private fun Scene.dialColors(city: City): Pair<Int, Int> {
    val bright = c.text.tone() > 50
    return if (city.day == bright) c.text to c.onAccent else c.tile to c.text
}

private fun Scene.dial(city: City, x: Float, y: Float, r: Float) {
    val (plate, hands) = dialColors(city)
    circle(x, y, r, plate)
    for (q in 0 until 4) { val (px, py) = polar(x, y, r * 0.84f, q * 90f); circle(px, py, max(r * 0.035f, 1.1f), hands) }
    analog(x, y, r, zone = city.zone,
        minute = { line(0f, 0f, 0f, -r * 0.68f, max(r * 0.07f, 1.8f), hands); circle(0f, 0f, max(r * 0.07f, 1.8f), c.accent) },
        hour = { line(0f, 0f, 0f, -r * 0.42f, max(r * 0.1f, 2.4f), hands) })
}

/** A small dial per city. Bright dials are in daylight, dark ones asleep. */
private fun Scene.dials(cities: List<City>) {
    val a = area
    val n = cities.size
    if (n <= 4 && a.height() > a.width() * 0.8f && a.width() >= 130) {
        // Taller than wide: a dial per row with its name beside it.
        val rowH = min(a.height() / n, 84f)
        val top = a.top + (a.height() - rowH * n) / 2
        val r = (rowH - 10) / 2
        cities.forEachIndexed { i, city ->
            val mid = top + rowH * (i + 0.5f)
            dial(city, a.left + r, mid, r)
            val tx = a.left + r * 2 + 13
            if (rowH >= 44) {
                text(city.name, tx, mid - 2.5f, 15f, c.text, weight = 600, maxW = a.right - tx)
                text(city.note, tx, mid + 13f, 12f, c.dim, maxW = a.right - tx)
            } else textMid(city.name, tx, mid, 14f, c.text, weight = 600, maxW = a.right - tx)
        }
        return
    }
    var cols = n
    var best = 0f
    var labelH = 36f
    for (lh in listOf(36f, 20f)) for (k in 1..n) {
        val rws = ceil(n / k.toFloat()).toInt()
        val dsz = min(a.width() / k - 10, a.height() / rws - lh - 4)
        // Dropping the offset line has to buy a clearly bigger dial.
        if (dsz > best * (if (lh < 30) 1.25f else 1f)) { best = dsz; cols = k; labelH = lh }
    }
    val rws = ceil(n / cols.toFloat()).toInt()
    val cw = a.width() / cols
    val chh = a.height() / rws
    val dia = min(best, 150f)
    cities.forEachIndexed { i, city ->
        // A short last row is centred under the others.
        val inRow = if (i / cols == rws - 1) n - cols * (rws - 1) else cols
        val x = a.left + (a.width() - inRow * cw) / 2 + cw * (i % cols + 0.5f)
        val top = a.top + chh * (i / cols) + (chh - dia - labelH) / 2
        dial(city, x, top + dia / 2, dia / 2)
        val name = city.label(cw - 4) { measure(it, 11.5f, 600) }
        text(name, x, top + dia + 16f, min(13f, fit(name, cw - 4, 1e6f, 600, Voice.Label)).coerceAtLeast(11f), c.text, Align.Center, 600, maxW = cw - 4)
        val off = if (city.offsetMin == 0 && measure(city.offset, 11.5f) > cw - 4) "Same" else city.offset
        if (labelH > 30) text(off, x, top + dia + 31f, 11.5f, c.dim, Align.Center, maxW = cw - 4)
    }
}

/**
 * A day each: every city's daylight drawn on the same time axis, twelve hours either side of now, so it is
 * plain when everyone is awake at once.
 */
private fun Scene.daylight(cities: List<City>) {
    val a = area
    val p = hourPattern("HH:mm", "h:mm")
    val stacked = a.width() < 230
    val head = if (a.height() / cities.size.coerceAtMost(4) > 40 && !stacked) 16f else 0f
    val rowMin = if (stacked) 40f else 30f
    val n = min(cities.size, max(1, ((a.height() - head) / rowMin).toInt()))
    val rowH = min((a.height() - head) / n, if (stacked) 64f else 50f)
    val top = a.top + head + (a.height() - head - rowH * n) / 2
    val ts = if (stacked) 13f else min(17f, rowH * 0.4f)
    val labelW = if (stacked) 0f else max(cities.take(n).maxOf { measure(it.name, 13.5f, 600) }.coerceAtMost(a.width() * 0.3f), clockWidth(p, ts, 600)) + 14
    val x0 = a.left + labelW
    val bw = a.right - x0
    val nowX = x0 + bw / 2
    val bh = if (stacked) 10f else min(14f, rowH * 0.34f)
    cities.take(n).forEachIndexed { i, city ->
        val y = top + rowH * i
        val mid = if (stacked) y + rowH - bh / 2 - 6 else y + rowH / 2
        if (stacked) {
            val room = a.width() - clockWidth(p, ts, 500, Voice.Label) - 8
            val name = city.label(room) { measure(it, 11.5f, 600) }
            text(name, a.left, mid - bh / 2 - 7, min(13f, fit(name, room, 1e6f, 600, Voice.Label)).coerceAtLeast(11f), c.text, weight = 600, maxW = room)
            clock("HH:mm", "h:mm", a.right, mid - bh / 2 - 7, ts, c.dim, Align.End, 500, Voice.Label, city.zone)
        } else if (rowH >= 38) {
            text(city.name, a.left, mid - 3f, 13.5f, c.text, weight = 600, maxW = labelW - 10)
            clock("HH:mm", "h:mm", a.left, mid + 12f, 12.5f, c.dim, Align.Start, 500, Voice.Label, city.zone)
        } else textMid(city.name, a.left, mid, 13.5f, c.text, weight = 600, maxW = labelW - 10)
        val bar = RectF(x0, mid - bh / 2, a.right, mid + bh / 2)
        rect(bar, c.track, bh / 2)
        // Where this city's 06:00 to 18:00 falls on the shared axis.
        val f = (city.at.hour * 60 + city.at.minute) / 1440f
        clipped(Path().apply { addRoundRect(bar, bh / 2, bh / 2, Path.Direction.CW) }) {
            for (k in -1..1) {
                val l = x0 + bw * (0.75f - f + k)
                // A sliver of the next day at the very end would only read as a stray dot.
                if (min(l + bw * 0.5f, bar.right) - max(l, bar.left) > bh * 1.6f) rect(RectF(l, bar.top, l + bw * 0.5f, bar.bottom), c.accent, bh / 2)
            }
        }
        if (stacked) line(nowX, bar.top - 3, nowX, bar.bottom + 3, 1.8f, c.text)
    }
    // Now, through every row.
    if (!stacked) line(nowX, top + 2f, nowX, top + rowH * n - 2, 1.6f, c.text)
    if (head > 0) {
        text("Now", nowX, a.top + 10, 11f, c.text, Align.Center, 600)
        text("\u221212 h", x0, a.top + 10, 11f, c.dim)
        text("+12 h", a.right, a.top + 10, 11f, c.dim, Align.End)
    }
}
