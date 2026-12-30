package com.aalish.tessera.widgets.time

import android.graphics.RectF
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
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.min

/** What is coming up. The next timed event leads; everything after it scrolls. */
val agendaSpec = WidgetSpec(
    id = "agenda", name = "Agenda", category = Category.Calendar,
    blurb = "What is coming up, day by day, with the next thing first and how long until it starts.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("list", "By day"), StyleSpec("next", "Up next")),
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
            val first = Instant.ofEpochMilli(e.begin).atZone(zone).toLocalDate()
            val last = Instant.ofEpochMilli(maxOf(e.end - 1, e.begin)).atZone(zone).toLocalDate()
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

/** The mark beside an event: its own colour, or on a grid only a level of ink, with the colour kept for what is next. */
private fun Scene.tint(v: Ev, next: Boolean): Int = when { !grainy -> v.e.color; next -> c.pop; else -> c.faint }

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
    val rest = all.filter { it !== lead }
    when {
        w < 100 || h < 60 -> cell(lead)
        h < 120 -> strip(lead)
        style == "next" && wide && w >= 250 -> {
            val lw = a.width() * 0.42f
            hero(lead, RectF(a.left, a.top, a.left + lw, a.bottom))
            rowsIn(RectF(a.left + lw + 22, a.top, a.right, bottom), rest, null)
        }
        style == "next" -> {
            // With height to spare the rest of the day follows; otherwise the next event has the widget to itself.
            val hh = if (h >= 250) (a.height() * 0.5f).coerceIn(130f, 210f) else a.height()
            hero(lead, RectF(a.left, a.top, a.right, a.top + hh))
            if (h >= 250) rowsIn(RectF(a.left, a.top + hh + 18, a.right, bottom), rest, null)
        }
        wide && w >= 250 -> {
            val lw = a.width() * 0.34f
            todayBlock(RectF(a.left, a.top, a.left + lw, a.bottom), stacked = true)
            rowsIn(RectF(a.left + lw + 14, a.top, a.right, bottom), all, lead)
        }
        else -> {
            // The date as a quiet heading; the next event is the hero.
            val hs = (s * 0.085f).coerceIn(15f, 22f)
            val cap = digitH(hs, 700)
            val p = if (clockWidth("EEEE", hs, 700) + clockWidth("d MMM", 12f, 500, Voice.Label) + 10 <= a.width()) "EEEE" else "EEE"
            clock(p, p, a.left, a.top + cap, hs, c.text, Align.Start, 700)
            val ds = min(hs * 0.72f, 15f).coerceAtLeast(12f)
            clock("d MMM", "d MMM", optical(a.right, ds, Align.End, 500, Voice.Label), a.top + cap, ds, c.dim, Align.End, 500, Voice.Label)
            rowsIn(RectF(a.left, a.top + cap + hs * 0.8f, a.right, bottom), all, lead)
        }
    }
}

/**
 * The scrolling part. A still picture cannot scroll, so there the list stops at the last row that fits whole
 * rather than slicing one through its words.
 */
private fun Scene.rowsIn(r: RectF, events: List<Ev>, lead: Ev?) {
    val gap = if (lead == null) 4f else 6f
    var rows = rows(events, lead, r.width())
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

/** Today's heading is left out: the widget already says what day it is. Without a [lead] the rows are single lines. */
private fun Scene.rows(events: List<Ev>, lead: Ev?, lw: Float): List<Row> {
    val out = ArrayList<Row>()
    var day: LocalDate? = d.today
    // One size for every title, small enough for all that can be shown whole.
    val room = lw - if (lead == null || grainy) GUTTER else 12f
    val ts = events.filter { it !== lead }.map { v -> whole(v.e.title, 14f, room - if (lead == null) measure(startOf(v), 12.5f) + 9 else 0f, 500) }.filter { it > 12f }.minOrNull() ?: 13f
    for (v in events) {
        if (v.day != day) {
            day = v.day
            out += dayRow(v.day)
        }
        out += when { lead == null -> slimRow(v, ts); v === lead -> leadRow(v, lw); else -> plainRow(v, ts) }
    }
    return out
}

private fun Scene.dayRow(day: LocalDate): Row {
    val name = dayName(day)
    val date = if (name.any { it.isDigit() }) "" else format(if (name == "Tomorrow") "EEE d" else "d MMM", day.atStartOfDay(d.now.zone))
    return Row(23f) {
        val nw = text(name, 0f, 17f, 12.5f, c.dim, weight = 600, maxW = w - 2)
        if (date.isNotEmpty() && w - nw - 12 >= 40) text(date, optical(w, 12.5f, Align.End, 500, Voice.Label), 17f, 12.5f, c.dim, Align.End, 500)
    }
}

/** Time and place on one line; the place is the first thing to go, and it goes whole. */
private fun Scene.meta(v: Ev, x: Float, y: Float, size: Float, right: Float) {
    val full = span(v)
    val tw = text(if (v.e.allDay || measure(full, size) <= right - x) full else clockAt(v.start), x, y, size, c.dim, maxW = right - x)
    val loc = v.e.location
    if (cfg.flag("place", true) && loc.isNotBlank() && right - x - tw - 10 >= measure(loc, size)) text(loc, x + tw + 10, y, size, c.dim)
}

/** Where the words of a row start: marks stand in a gutter of their own. */
private const val GUTTER = 15f

/** The next event, headed by how long until it starts. The title shrinks, then wraps, before it is cut. */
private fun Scene.leadRow(v: Ev, lw: Float): Row {
    val rel = until(v)
    // On a grid it needs no tile: size and the one coloured mark say enough.
    val x = if (grainy) GUTTER else 24f
    val room = lw - x - if (grainy) 0f else 9f
    val ts = if (measure(v.e.title, 17f, 600) <= room) 17f else 15f
    val two = measure(v.e.title, ts, 600) > room && v.e.title.contains(' ')
    fun tall(lines: Int) = paragraph(v.e.title, 0f, 0f, room, ts, weight = 600, maxLines = lines, lineHeight = 0.95f, measureOnly = true)
    val extra = if (two) tall(2) - tall(1) else 0f
    val dy = if (grainy) -9f else 0f
    return Row(68f + extra + if (grainy) -12f else 0f, open(v)) {
        if (grainy) spot(4f, 21.5f + dy - digitH(12.5f, 700, Voice.Label) / 2, 7f, c.pop)
        else { tile(RectF(0f, 0f, w, h), c.tile, 17f); rect(RectF(11f, 13f, 15f, h - 13f), v.e.color, 2f) }
        text(rel, x, 21.5f + dy, 12.5f, if (grainy) c.text else c.accent, weight = 700, maxW = room)
        if (two) paragraph(v.e.title, x, 41f + dy - ts * 0.93f, room, ts, weight = 600, maxLines = 2, lineHeight = 0.95f)
        else text(v.e.title, x, 41f + dy, ts, c.text, weight = 600, maxW = room)
        meta(v, x, 57.5f + dy + extra, 12.5f, x + room)
    }
}

private fun Scene.plainRow(v: Ev, ts: Float): Row = Row(38f, open(v)) {
    // A thin bar needs less of a gutter than a mark, and narrow widgets need the room.
    val x = if (grainy) GUTTER else 11f
    if (grainy) spot(4f, 15.5f - digitH(14f, 500, Voice.Label) / 2, 5f, tint(v, false)) else rect(RectF(1f, 3.5f, 4.5f, h - 3.5f), v.e.color, 2f)
    text(v.e.title, x, 15.5f, ts, c.text, weight = 500, maxW = w - x)
    meta(v, x, 32.5f, 12.5f, w)
}

private fun Scene.startOf(v: Ev) = if (v.e.allDay) "All day" else clockAt(v.start)

/** One line: mark, title, start time. */
private fun Scene.slimRow(v: Ev, ts: Float): Row {
    val at = startOf(v)
    return Row(24f, open(v)) {
        spot(4f, h / 2, if (grainy) 5f else 7f, tint(v, false))
        val room = w - GUTTER
        val beside = room - measure(at, 12.5f) - 8
        // A title that would be cut takes the place of the time.
        val both = measure(v.e.title, ts, 500) <= beside
        val tw = if (both) textMid(at, optical(w, 12.5f, Align.End, 500, Voice.Label), h / 2, 12.5f, c.dim, Align.End, 500) + 8 else 0f
        textMid(v.e.title, GUTTER, h / 2, ts, c.text, weight = 500, maxW = room - tw)
    }
}

/** The wait as a departure board shows it: one enormous number at the bottom, what it is for at the top. */
private fun Scene.hero(v: Ev, r: RectF) {
    val (big, small) = untilParts(v)
    val ts = (r.width() * 0.115f).coerceIn(14f, 21f)
    val ms = (ts * 0.8f).coerceIn(12.5f, 15f)
    val k = if (grainy) 7f else 8f
    val x = r.left + k + 8
    val cap = digitH(ts, 600, Voice.Label)
    spot(r.left + k / 2, r.top + cap / 2, k, tint(v, true))
    val two = measure(v.e.title, ts, 600) > r.right - x && v.e.title.contains(' ')
    val th = if (two) paragraph(v.e.title, x, r.top - ts * 0.2f, r.right - x, ts, weight = 600, maxLines = 2, lineHeight = 1f) - ts * 0.4f
    else { text(v.e.title, x, r.top + cap, ts, c.text, weight = 600, maxW = r.right - x); cap }
    val y = r.top + th + ms * 1.45f
    meta(v, x, y, ms, r.right)
    val us = (r.width() * 0.13f).coerceIn(14f, 24f)
    val uw = if (small.isEmpty()) 0f else measure(small, us, 600) + us * 0.4f
    val size = fitInk(big, r.width() - uw, (r.bottom - y - ms * 1.1f).coerceIn(16f, 150f))
    val nw = text(big, r.left - if (grainy) 0f else size * 0.04f, r.bottom, size, c.text, Align.Start, 700, Voice.Display)
    if (small.isNotEmpty()) text(small, r.left + nw + us * 0.3f, r.bottom, us, c.dim, weight = 600)
    tap(r, open(v), 12f)
}

/** A short strip: what is next, and at the far end how soon. */
private fun Scene.strip(v: Ev) {
    val a = area
    val (big, small) = untilParts(v)
    val us = 12.5f
    val size = fitInk(big, a.width() * if (w >= 230) 0.34f else 0.3f, a.height() - (if (w >= 230) 0f else 20f))
        .coerceAtMost(h * 0.7f)
    val dh = digitH(size, 700)
    val k = if (grainy) 6f else 7f
    val x = a.left + k + 7
    whole(open(v))
    if (w >= 230) {
        val uw = if (small.isEmpty()) 0f else measure(small, us + 3, 600) + 6
        val left = a.right - uw - ink(big, size)
        val base = cy + dh / 2
        text(big, left, base, size, c.text, Align.Start, 700, Voice.Display)
        if (small.isNotEmpty()) text(small, optical(a.right, us + 3, Align.End, 600, Voice.Label), base, us + 3, c.dim, Align.End, 600)
        val room = left - 16 - x
        spot(a.left + k / 2, cy - 11f, k, tint(v, true))
        textMid(v.e.title, x, cy - 11f, 17f, c.text, weight = 600, maxW = room)
        meta(v, x, cy + 11f + digitH(13f, 500, Voice.Label) / 2, 13f, x + room)
        return
    }
    // Narrow: the title has the first line to itself.
    val cap = digitH(14.5f, 600, Voice.Label)
    val block = cap + 14 + dh
    val top = cy - block / 2
    spot(a.left + k / 2, top + cap / 2, k, tint(v, true))
    text(v.e.title, x, top + cap, whole(v.e.title, 14.5f, a.right - x, 600), c.text, weight = 600, maxW = a.right - x)
    val nw = text(big, a.left, top + block, size, c.text, Align.Start, 700, Voice.Display)
    if (small.isNotEmpty()) text(small, a.left + nw + 4, top + block, us, c.dim, weight = 600)
    val at = if (v.e.allDay) "" else clockAt(v.start)
    val used = nw + 4 + if (small.isEmpty()) 0f else measure(small, us, 600)
    if (at.isNotEmpty() && small != format("EEE", v.start) && a.width() - used - 12 >= measure(at, us)) text(at, optical(a.right, us, Align.End, 500, Voice.Label), top + block, us, c.dim, Align.End)
}

/** A single cell: only how soon, with the mark of what is next. */
private fun Scene.cell(v: Ev) {
    val a = area
    val (big, small) = untilParts(v)
    val us = 12.5f
    val cap = digitH(us, 500, Voice.Label)
    val label = small.isNotEmpty() && a.height() >= 50
    val size = fitInk(big, a.width(), a.height() - if (label) cap + 9 else 9f)
    val dh = digitH(size, 700)
    val k = spotSize(size).coerceAtMost(8f)
    if (!label) {
        text(big, a.left, a.bottom, size, c.text, Align.Start, 700, Voice.Display)
        spot(a.right - k / 2, a.top + k / 2, k, tint(v, true))
    } else {
        // The number over its unit, then the hour it starts if there is height for it, all in the middle as one block.
        val at = clockAt(v.start).takeIf { !v.e.allDay && a.height() >= dh + cap * 2 + 18 && measure(it, us) <= a.width() }
        val tw = measure(small, us, 500)
        val top = cy - (dh + cap + 9 + if (at != null) cap + 9 else 0f) / 2
        text(big, optical(cx, size, Align.Center), top + dh, size, c.text, Align.Center, 700, Voice.Display)
        val l = cx - (k + 5 + tw) / 2
        spot(l + k / 2, top + dh + 9 + cap / 2, k, tint(v, true))
        text(small, l + k + 5, top + dh + 9 + cap, us, if (at != null) c.text else c.dim, weight = 500)
        if (at != null) text(at, cx, top + dh + 18 + cap * 2, us, c.dim, Align.Center)
    }
    whole(open(v))
}

/** Nothing ahead: say so in a few words, and keep the date where words do not fit. */
private fun Scene.allClear() {
    description = "Nothing coming up"
    if (w < 100 || h < 60) { dateMini(); return }
    val a = area
    val t = "Nothing planned"
    val size = fitParagraph(t, a.width(), a.height() * 0.6f, 14f, (s * 0.2f).coerceIn(18f, 40f), 700, Voice.Display, 1.05f)
    val ls = (s * 0.09f).coerceIn(12.5f, 17f)
    val cap = digitH(ls, 500, Voice.Label)
    if (h < 120) { paragraph(t, a.left, cy - paragraph(t, 0f, 0f, a.width(), size, weight = 700, voice = Voice.Display, lineHeight = 1.05f, measureOnly = true) / 2, a.width(), size, weight = 700, voice = Voice.Display, lineHeight = 1.05f); return }
    clock("EEE d MMM", "EEE d MMM", a.left, a.top + cap, ls, c.dim, Align.Start, 500, Voice.Label)
    val hh = paragraph(t, 0f, 0f, a.width(), size, weight = 700, voice = Voice.Display, lineHeight = 1.05f, measureOnly = true)
    paragraph(t, a.left, a.bottom - hh, a.width(), size, weight = 700, voice = Voice.Display, lineHeight = 1.05f)
}
