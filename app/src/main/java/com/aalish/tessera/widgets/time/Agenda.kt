package com.aalish.tessera.widgets.time

import android.graphics.Color
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.contrast
import com.aalish.tessera.core.data.CalEvent
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Row
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.min

/** What is coming up. The next timed event leads; everything after it scrolls. */
val agendaSpec = WidgetSpec(
    id = "agenda", name = "Agenda", category = Category.Calendar,
    blurb = "What is coming up, day by day, with the next thing first and how long until it starts.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("list", "By day"), StyleSpec("next", "Up next"), StyleSpec("cards", "Cards")),
    options = listOf(
        OptionSpec.Toggle("allday", "All-day events", true),
        OptionSpec.Toggle("place", "Show the place", true),
    ),
    needs = setOf(Need.Calendar),
    refresh = Refresh.Quarter,
) { agenda() }

/** An event with the day it is filed under and its start and end in the phone's zone. */
private class Ev(val e: CalEvent, val day: LocalDate, val start: ZonedDateTime, val end: ZonedDateTime)

private fun Scene.upcoming(): List<Ev>? {
    val cal = d.calendar ?: return null
    val zone = d.now.zone
    val today = d.today
    val allDay = cfg.flag("allday", true)
    return cal.mapNotNull { e ->
        if (e.allDay) {
            // All-day events are stored at midnight UTC, whatever the phone's zone.
            val first = Instant.ofEpochMilli(e.begin).atZone(ZoneOffset.UTC).toLocalDate()
            val last = Instant.ofEpochMilli(maxOf(e.end - 1, e.begin)).atZone(ZoneOffset.UTC).toLocalDate()
            if (!allDay || last < today) return@mapNotNull null
            val day = maxOf(first, today)
            Ev(e, day, day.atStartOfDay(zone), last.plusDays(1).atStartOfDay(zone))
        } else {
            if (e.end <= nowMs && e.begin < nowMs) return@mapNotNull null
            val st = Instant.ofEpochMilli(e.begin).atZone(zone)
            Ev(e, maxOf(st.toLocalDate(), today), st, Instant.ofEpochMilli(e.end).atZone(zone))
        }
    }.sortedWith(compareBy<Ev>({ it.day }, { !it.e.allDay }, { it.e.begin }))
}

private fun Scene.clockAt(t: ZonedDateTime, half: Boolean = true): String =
    if (d.use24h) format("HH:mm", t) else format(if (t.minute == 0) "h" else "h:mm", t) + if (half) " " + format("a", t) else ""

/** "11 AM – 12 PM", "1:30 – 2:30 PM", "14:00 – 15:30" or "All day". */
private fun Scene.span(v: Ev): String = when {
    v.e.allDay -> "All day"
    !v.end.isAfter(v.start) -> clockAt(v.start)
    else -> "${clockAt(v.start, v.start.hour / 12 != v.end.hour / 12 || v.start.toLocalDate() != v.end.toLocalDate())} – ${clockAt(v.end)}"
}

private fun Scene.dayName(day: LocalDate): String {
    val n = ChronoUnit.DAYS.between(d.today, day).toInt()
    return when {
        n <= 0 -> "Today"
        n == 1 -> "Tomorrow"
        n < 7 -> format("EEEE", day.atStartOfDay(d.now.zone))
        else -> format("EEE d MMM", day.atStartOfDay(d.now.zone))
    }
}

/**
 * How long until [v] starts, as a number and its unit. The widget is redrawn every quarter of an hour,
 * so minutes are rounded to five rather than pretending to be exact.
 */
private fun Scene.untilParts(v: Ev): Pair<String, String> {
    val mins = ((v.e.begin - nowMs) / 60_000).toInt()
    return when {
        v.e.allDay && v.day == d.today -> "Today" to ""
        !v.e.allDay && mins < 3 -> "Now" to ""
        !v.e.allDay && mins < 58 -> "${maxOf(5, (mins + 2) / 5 * 5)}" to "min"
        !v.e.allDay && mins < 18 * 60 -> ((mins + 30) / 60).let { "$it" to plural(it, "hour") }
        else -> format("d", v.start) to format("EEE", v.start)
    }
}

private fun Scene.until(v: Ev): String {
    val mins = ((v.e.begin - nowMs) / 60_000).toInt()
    return when {
        v.e.allDay || mins >= 18 * 60 -> dayName(v.day)
        mins < 3 -> "Now"
        mins < 58 -> "In ${maxOf(5, (mins + 2) / 5 * 5)} min"
        mins < 180 -> ((mins + 7) / 15 * 15).let { if (it % 60 == 0) "In ${it / 60} h" else "In ${it / 60} h ${it % 60} min" }
        else -> "In ${(mins + 30) / 60} h"
    }
}

private fun open(v: Ev) = Action.CalendarEvent(v.e.id, v.e.begin, v.e.end)

/** White or near-black, whichever reads on [bg]. */
private fun onColor(bg: Int): Int = if (contrast(bg, Color.WHITE) >= 3.2) Color.WHITE else 0xFF14161A.toInt()

private fun Scene.agenda() {
    val all = upcoming()
    if (all == null) {
        needs("event", "Allow calendar access", Action.Page("permissions/Calendar"))
        return
    }
    whole(Action.CalendarAt(nowMs))
    if (all.isEmpty()) {
        allClear()
        return
    }
    val lead = all.firstOrNull { !it.e.allDay } ?: all.first()
    description = "${lead.e.title}, ${until(lead)}"
    val a = area
    val bottom = a.bottom + pad * 0.3f
    when {
        w < 100 || h < 60 -> cell(lead)
        h < 120 -> strip(lead)
        style == "next" -> {
            val rest = all.filter { it !== lead }
            if (wide && w >= 300) {
                val lw = a.width() * 0.46f
                hero(lead, RectF(a.left, a.top, a.left + lw, a.bottom), centre = true)
                rowsIn(RectF(a.left + lw + 16, a.top, a.right, bottom), rest, null, "next", 4f)
            } else {
                val end = hero(lead, RectF(a.left, a.top + 2, a.right, a.bottom), centre = false)
                if (bottom - end >= 40) rowsIn(RectF(a.left, end + 12, a.right, bottom), rest, null, "next", 4f)
            }
        }
        wide && w >= 300 -> {
            val lw = a.width() * 0.32f
            todayBlock(RectF(a.left, a.top, a.left + lw, a.bottom), stacked = true)
            rowsIn(RectF(a.left + lw + 14, a.top, a.right, bottom), all, lead, style, 6f)
        }
        else -> {
            // The date as a quiet heading; the next event is the hero.
            val hs = (s * 0.085f).coerceIn(15f, 21f)
            val cap = digitH(hs, 700)
            val p = if (fitClock("EEEE", a.width() - 70, 1e6f, 700) >= hs) "EEEE" else "EEE"
            clock(p, p, a.left + 2, a.top + cap, hs, c.text, Align.Start, 700)
            clock("d MMM", "d MMM", a.right - 2, a.top + cap, min(hs * 0.72f, 15f).coerceAtLeast(12f), c.dim, Align.End, 500, Voice.Label)
            rowsIn(RectF(a.left, a.top + cap + hs * 0.7f, a.right, bottom), all, lead, style, 6f)
        }
    }
}

/**
 * The scrolling part. A still picture cannot scroll, so there the list stops at the last row that fits whole
 * rather than slicing one through its words.
 */
private fun Scene.rowsIn(r: RectF, events: List<Ev>, lead: Ev?, kind: String, gap: Float) {
    var rows = rows(events, lead, kind, r.width())
    if (sink == null || d.sample) {
        val fits = ArrayList<Row>()
        var y = 0f
        for (row in rows) {
            if (y + row.height > r.height() + 0.5f) break
            fits += row
            y += row.height + gap
        }
        // A heading with nothing under it says nothing.
        while (fits.isNotEmpty() && fits.last().action == Action.None) fits.removeAt(fits.lastIndex)
        if (fits.isNotEmpty()) rows = fits
    }
    list(r, rows, gap, launches = true)
}

/** Today's heading is left out: the widget already says what day it is. */
private fun Scene.rows(events: List<Ev>, lead: Ev?, kind: String, lw: Float): List<Row> {
    val out = ArrayList<Row>()
    var day: LocalDate? = d.today
    for (v in events) {
        if (v.day != day) {
            day = v.day
            out += dayRow(v.day)
        }
        out += when {
            kind == "next" -> slimRow(v)
            v === lead -> leadRow(v, solid = kind == "cards", lw)
            kind == "cards" -> cardRow(v)
            else -> plainRow(v)
        }
    }
    return out
}

private fun Scene.dayRow(day: LocalDate): Row {
    val name = dayName(day)
    val date = if (name.any { it.isDigit() }) "" else format(if (name == "Tomorrow") "EEE d" else "d MMM", day.atStartOfDay(d.now.zone))
    return Row(21f) {
        val nw = text(name, 1f, 15.5f, 12.5f, c.text, weight = 600, maxW = w - 2)
        if (date.isNotEmpty() && w - nw - 12 >= 40) text(date, w - 1, 15.5f, 12f, c.faint, Align.End, 500)
    }
}

/** Time and place on one line; the place is the first thing to go. */
private fun Scene.meta(v: Ev, x: Float, y: Float, size: Float, color: Int, placeColor: Int, right: Float) {
    val full = span(v)
    val tw = text(if (v.e.allDay || measure(full, size) <= right - x) full else clockAt(v.start), x, y, size, color, maxW = right - x)
    val loc = v.e.location
    val room = right - x - tw - 10
    if (cfg.flag("place", true) && loc.isNotBlank() && room >= 44) text(loc, x + tw + 10, y, size, placeColor, maxW = room)
}

/** The next event: a tile of its own, headed by how long until it starts. The title shrinks, then wraps, before it is cut. */
private fun Scene.leadRow(v: Ev, solid: Boolean, lw: Float): Row {
    val rel = until(v)
    val x = if (solid) 14f else 23f
    val room = lw - x - 9
    val ts = if (measure(v.e.title, 16f, 600) <= room) 16f else 15f
    val two = measure(v.e.title, ts, 600) > room && v.e.title.contains(' ')
    fun tall(lines: Int) = paragraph(v.e.title, 0f, 0f, room, ts, weight = 600, maxLines = lines, lineHeight = 0.95f, measureOnly = true)
    val extra = if (two) tall(2) - tall(1) else 0f
    return Row(68f + extra, open(v)) {
        val on = if (solid) onColor(v.e.color) else c.text
        rect(RectF(0f, 0f, w, h), if (solid) v.e.color else c.tile, 17f)
        if (!solid) rect(RectF(10f, 13f, 14f, h - 13f), v.e.color, 2f)
        text(rel, x, 21.5f, 12.5f, if (solid) on.alpha(0.82f) else c.accent, weight = 700, maxW = room)
        if (two) paragraph(v.e.title, x, 40.5f - ts * 0.93f, room, ts, on, weight = 600, maxLines = 2, lineHeight = 0.95f)
        else text(v.e.title, x, 40.5f, ts, on, weight = 600, maxW = room)
        meta(v, x, 57f + extra, 12.5f, if (solid) on.alpha(0.82f) else c.dim, if (solid) on.alpha(0.6f) else c.faint, x + room)
    }
}

private fun Scene.plainRow(v: Ev): Row = Row(38f, open(v)) {
    rect(RectF(1f, 3.5f, 4.5f, h - 3.5f), v.e.color, 2f)
    text(v.e.title, 14f, 15.5f, 14f, c.text, weight = 500, maxW = w - 14)
    meta(v, 14f, 32.5f, 12f, c.dim, c.faint, w)
}

private fun Scene.cardRow(v: Ev): Row = Row(48f, open(v)) {
    rect(RectF(0f, 0f, w, h), v.e.color.alpha(if (c.dark) 0.27f else 0.17f), 15f)
    text(v.e.title, 14f, 20.5f, 14f, c.text, weight = 600, maxW = w - 24)
    meta(v, 14f, 37.5f, 12f, c.dim, c.faint, w - 10)
}

/** One line: colour, title, start time. */
private fun Scene.slimRow(v: Ev): Row {
    val at = if (v.e.allDay) "All day" else clockAt(v.start)
    return Row(27f, open(v)) {
        circle(4.5f, h / 2, 3.5f, v.e.color)
        val tw = if (w >= 120) textMid(at, w - 1, h / 2, 12f, c.dim, Align.End, 500) else 0f
        textMid(v.e.title, 16f, h / 2, 13.5f, c.text, weight = 500, maxW = w - 16 - tw - (if (tw > 0) 10 else 0))
    }
}

/** The next event set large. Returns where it ends. */
private fun Scene.hero(v: Ev, r: RectF, centre: Boolean): Float {
    val x = r.left + 15
    val room = r.right - x
    val rel = until(v)
    val rs = min(fit(rel, room, 1e6f, 700), (s * 0.13f).coerceIn(20f, 34f))
    val relH = digitH(rs, 700)
    val ts = if (room >= 190) 18f else if (room >= 130) 16.5f else 15f
    val lines = if (r.height() >= 150) 2 else 1
    val th = paragraph(v.e.title, x, 0f, room, ts, weight = 600, maxLines = lines, lineHeight = 1f, measureOnly = true)
    val block = relH + ts * 0.62f + th + 17f
    val top = if (centre) r.centerY() - block / 2 else r.top
    rect(RectF(r.left, top, r.left + 4.5f, top + block), v.e.color, 2.25f)
    text(rel, x - rs * 0.02f, top + relH, rs, c.accent, Align.Start, 700, Voice.Display)
    paragraph(v.e.title, x, top + relH + ts * 0.62f - ts * 0.1f, room, ts, weight = 600, maxLines = lines, lineHeight = 1f)
    meta(v, x, top + block - 1.5f, 12.5f, c.dim, c.faint, r.right)
    tap(RectF(r.left, top, r.right, top + block), open(v), 12f)
    return top + block
}

/** A short strip: the next event on two lines, and how soon. */
private fun Scene.strip(v: Ev) {
    val a = area
    val rel = until(v)
    val bh = min(a.height(), 46f)
    rect(RectF(a.left, cy - bh / 2, a.left + 4.5f, cy + bh / 2), v.e.color, 2.25f)
    val x = a.left + 15
    if (w >= 230) {
        val rs = 20f
        val rw = measure(rel, rs, 700, Voice.Display)
        textMid(v.e.title, x, cy - 10.5f, 16f, c.text, weight = 600, maxW = a.right - rw - 14 - x)
        val n = canvas.save()
        canvas.clipRect(x, 0f, a.right - rw - 14, h)
        meta(v, x, cy + 10.5f + digitH(12.5f, 500, Voice.Label) / 2, 12.5f, c.dim, c.faint, a.right - rw - 14)
        canvas.restoreToCount(n)
        textMid(rel, a.right, cy, rs, c.accent, Align.End, 700, Voice.Display)
    } else {
        textMid(v.e.title, x, cy - 10.5f, 14.5f, c.text, weight = 600, maxW = a.right - x)
        val rw = textMid(rel, x, cy + 10.5f, 12.5f, c.accent, weight = 700, maxW = a.right - x)
        val at = if (v.e.allDay) "" else clockAt(v.start)
        if (at.isNotEmpty() && rel.startsWith("In") && a.right - x - rw - 8 >= measure(at, 12.5f)) textMid(at, x + rw + 8, cy + 10.5f, 12.5f, c.dim)
    }
    whole(open(v))
}

/** A single cell: only how soon, under a spot of the event's colour. */
private fun Scene.cell(v: Ev) {
    val a = area
    val (big, small) = untilParts(v)
    val label = small.isNotEmpty() && h >= 70
    val bs = min(fit(big, a.width(), 1e6f, 700), h * 0.34f)
    val dh = digitH(bs, 700)
    val block = 8 + 9 + dh + if (label) 16f else 0f
    val top = cy - block / 2
    circle(cx, top + 4, 4f, v.e.color)
    text(big, cx, top + 17 + dh, bs, c.text, Align.Center, 700, Voice.Display)
    if (label) text(small, cx, top + block, 12f, c.dim, Align.Center, 500)
    whole(open(v))
}

/** Nothing ahead: say so kindly, and keep the date. */
private fun Scene.allClear() {
    description = "Nothing coming up"
    val a = area
    when {
        w < 100 || h < 60 -> icon("spa", cx, cy, min(26f, s * 0.42f), c.accent, true)
        h < 120 && w < 150 -> {
            val top = cy - (34 + 9 + 10) / 2f
            circle(cx, top + 17, 17f, c.soft)
            icon("spa", cx, top + 17, 18f, c.onSoft, true)
            text("All clear", cx, top + 34 + 9 + 10, 13.5f, c.text, Align.Center, 600, maxW = a.width())
        }
        h < 120 -> {
            val r = min(21f, a.height() / 2)
            circle(a.left + r, cy, r, c.soft)
            icon("spa", a.left + r, cy, r * 1.05f, c.onSoft, true)
            val x = a.left + r * 2 + 12
            textMid("All clear", x, cy - 10f, 15f, c.text, weight = 600, maxW = a.right - x)
            textMid("Nothing planned", x, cy + 10f, 12.5f, c.dim, maxW = a.right - x)
        }
        else -> {
            val sub = "Nothing on the calendar"
            val sh = paragraph(sub, a.left, 0f, a.width(), 12.5f, align = Align.Center, maxLines = 2, measureOnly = true)
            val top = cy - (48 + 14 + 12 + 8 + sh) / 2
            circle(cx, top + 24, 24f, c.soft)
            icon("spa", cx, top + 24, 25f, c.onSoft, true)
            text("All clear", cx, top + 48 + 14 + 12, 16f, c.text, Align.Center, 600, maxW = a.width())
            paragraph(sub, a.left, top + 48 + 14 + 12 + 8, a.width(), 12.5f, c.dim, Align.Center, maxLines = 2)
        }
    }
}
