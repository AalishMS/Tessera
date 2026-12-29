package com.aalish.tessera.widgets.time

import android.graphics.RectF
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The month at a glance. Events are a bonus: without calendar access the grid simply has no dots. */
val monthSpec = WidgetSpec(
    id = "month", name = "Month", category = Category.Calendar,
    blurb = "The month on one tile, with today marked and a dot on every day that has plans.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("grid", "Classic"), StyleSpec("hero", "Today first"), StyleSpec("dots", "Dots")),
    options = listOf(
        OptionSpec.Toggle("events", "Event dots", true),
        OptionSpec.Toggle("weeks", "Week numbers", false),
    ),
    needs = setOf(Need.Calendar),
    refresh = Refresh.Daily,
) {
    description = format("MMMM yyyy")
    whole(Action.CalendarAt(nowMs))
    val a = area
    when {
        w < 76 || h < 60 || (s < 84 && w < h * 1.3f) -> dateMini()
        h < 150 && w >= 180 -> weekStrip()
        w < 150 || h < 150 -> miniMonth()
        style == "hero" -> {
            if (w > h * 1.3f && w >= 300) {
                // Today at the left, the month beside it.
                val lw = a.width() * 0.34f
                todayBlock(RectF(a.left, a.top, a.left + lw, a.bottom), stacked = true)
                monthGrid(RectF(a.left + lw + 14, a.top, a.right, a.bottom), numbers = true)
            } else {
                val hb = (h * 0.24f).coerceIn(52f, 92f)
                todayBlock(RectF(a.left, a.top, a.right, a.top + hb), stacked = false)
                monthGrid(RectF(a.left, a.top + hb + 10, a.right, a.bottom + pad * 0.3f), numbers = true)
            }
        }
        else -> {
            val hs = (s * 0.085f).coerceIn(16f, 24f)
            val cap = digitH(hs, 700)
            clock("MMMM", "MMMM", a.left + 2, a.top + cap, hs, c.text, Align.Start, 700)
            clock("yyyy", "yyyy", a.right - 2, a.top + cap, min(hs * 0.72f, 15f).coerceAtLeast(12f), c.dim, Align.End, 500, Voice.Label)
            monthGrid(RectF(a.left, a.top + cap + hs * 0.75f, a.right, a.bottom + pad * 0.3f), numbers = style != "dots")
        }
    }
}

/** The colour of the first event on each day, when the calendar may be read and the option is on. */
private fun Scene.eventDays(): Map<LocalDate, Int> {
    if (!cfg.flag("events", true)) return emptyMap()
    val out = HashMap<LocalDate, Int>()
    for (e in d.calendar ?: return emptyMap()) {
        // All-day events are stored at midnight UTC, whatever the phone's zone.
        val day = Instant.ofEpochMilli(e.begin).atZone(if (e.allDay) ZoneOffset.UTC else d.now.zone).toLocalDate()
        if (day !in out) out[day] = e.color
    }
    return out
}

private fun Scene.initial(i: Int): Pair<String, Boolean> {
    val dow = DayOfWeek.of((d.weekStart - 1 + i) % 7 + 1)
    return dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()) to (dow == d.today.dayOfWeek)
}

/** Weekday initials over the days of the month, as numbers or as dots. */
private fun Scene.monthGrid(r: RectF, numbers: Boolean) {
    val today = d.today
    val first = today.withDayOfMonth(1)
    val lead = (first.dayOfWeek.value - d.weekStart + 7) % 7
    val rows = ceil((lead + today.lengthOfMonth()) / 7f).toInt()
    val events = eventDays()
    val weekNums = cfg.flag("weeks", false) && numbers && r.width() >= 190
    val wn = if (weekNums) 22f else 0f
    val cw = (r.width() - wn) / 7
    val head = if (r.height() / (rows + 1) >= 19) 20f else 15f
    val ch = min((r.height() - head) / rows, cw * 1.5f)
    // A tall, narrow widget has room left under the grid: the grid moves up and today's plans go beneath it.
    val spare = r.height() - head - ch * rows
    val notes = spare >= 46
    val top = r.top + head + if (notes) 2f else spare / 2
    if (notes) todayNotes(RectF(r.left, top + ch * rows + 12, r.right, r.bottom - 4))
    val fs = min(cw * 0.5f, ch * 0.56f).coerceIn(11f, 17f)
    for (i in 0 until 7) {
        val (ch0, now) = initial(i)
        textMid(ch0, r.left + wn + cw * (i + 0.5f), top - head / 2 - 1, 11f, if (now) c.accent else c.dim, Align.Center, 600)
    }
    val fields = WeekFields.of(DayOfWeek.of(d.weekStart), 4)
    val zones = cw >= 26 && ch >= 26
    for (k in 0 until rows * 7) {
        val day = first.plusDays((k - lead).toLong())
        val inMonth = day.month == today.month
        val x = r.left + wn + cw * (k % 7 + 0.5f)
        val y = top + ch * (k / 7 + 0.5f)
        if (weekNums && k % 7 == 0) textMid("${day.plusDays(3).get(fields.weekOfWeekBasedYear())}", r.left + 2, y, 11f, c.faint, weight = 500)
        val isToday = day == today
        val ev = events[day]
        if (numbers) {
            val weekend = day.dayOfWeek.value >= 6
            val disc = min(cw, ch) * 0.46f
            if (isToday) circle(x, y, disc, c.accent)
            textMid("${day.dayOfMonth}", x, y, fs, when { isToday -> c.onAccent; !inMonth -> c.faint; weekend -> c.dim; else -> c.text }, Align.Center, if (isToday) 700 else 500)
            // Today's dot sits under its disc, or is left out: a dot inside the disc reads as a flaw.
            if (ev != null && inMonth && ch >= fs * 1.75f) {
                if (!isToday) circle(x, y + min(ch * 0.46f - 2.2f, fs * 0.86f), 1.8f, ev)
                else if (ch / 2 >= disc + 5.5f) circle(x, y + disc + 3.6f, 1.8f, ev)
            }
            if (zones && inMonth) tap(RectF(x - cw / 2, y - ch / 2, x + cw / 2, y + ch / 2), Action.CalendarAt(dayMs(day)), 10f)
        } else if (!inMonth) {
            // A speck keeps the grid's shape where the month does not reach.
            circle(x, y, max(1.1f, min(cw, ch) * 0.05f), c.track)
        } else {
            // Days gone are solid, days to come are faint, and a day with plans takes the plan's colour.
            val rad = min(cw, ch) * 0.23f
            when {
                isToday -> { circle(x, y, rad * 1.55f, c.accent) }
                day < today -> circle(x, y, rad, c.dim)
                ev != null -> circle(x, y, rad, ev)
                else -> circle(x, y, rad, c.track)
            }
        }
    }
}

/** What is still to come today, one line each, under a hairline. Says nothing when the calendar cannot be read. */
private fun Scene.todayNotes(r: RectF) {
    val events = d.calendar ?: return
    val zone = d.now.zone
    val today = events.filter {
        val day = Instant.ofEpochMilli(it.begin).atZone(if (it.allDay) ZoneOffset.UTC else zone).toLocalDate()
        day == d.today && (it.allDay || it.end > nowMs)
    }.sortedBy { if (it.allDay) Long.MIN_VALUE else it.begin }
    rect(RectF(r.left + 2, r.top, r.right - 2, r.top + 1), c.track, 0.5f)
    val rowH = 21f
    val n = min(today.size, ((r.height() - 8) / rowH).toInt())
    if (n <= 0) {
        if (r.height() >= 28) text(if (today.isEmpty()) "Nothing else today" else plural(today.size, "event") + " today", r.left + 2, r.top + 23, 12.5f, c.dim, maxW = r.width() - 4)
        return
    }
    for (i in 0 until n) {
        val e = today[i]
        val y = r.top + 8 + rowH * (i + 0.5f)
        circle(r.left + 5, y, 3f, e.color)
        val at = Instant.ofEpochMilli(e.begin).atZone(zone)
        val time = when { e.allDay -> ""; d.use24h -> format("HH:mm", at); else -> format(if (at.minute == 0) "h a" else "h:mm", at) }
        val tw = if (time.isNotEmpty() && r.width() >= 120) textMid(time, r.right - 2, y, 11.5f, c.dim, Align.End) + 8 else 0f
        textMid(e.title, r.left + 14, y, 12.5f, c.text, weight = 500, maxW = r.width() - 16 - tw)
        tap(RectF(r.left, y - rowH / 2, r.right, y + rowH / 2), Action.CalendarEvent(e.id, e.begin, e.end), 8f)
    }
}

/** Today's number with the weekday and month: beside it, or stacked beneath it. */
internal fun Scene.todayBlock(r: RectF, stacked: Boolean) {
    if (stacked) {
        val ws = clockSize("EEEE", r.width(), 17f, 600, Voice.Label)
        val ms = clockSize("MMMM yyyy", r.width(), 13.5f, 500, Voice.Label)
        val size = fitClock("d", r.width(), r.height() * 0.42f, 700)
        val dh = digitH(size, 700)
        val block = dh + 14 + ws * 0.72f + ms * 1.45f
        val top = r.centerY() - block / 2
        clock("d", "d", r.left - size * 0.04f, top + dh, size, c.accent, Align.Start, 700)
        clock("EEEE", "EEEE", r.left + 1, top + dh + 14 + ws * 0.72f, ws, c.text, Align.Start, 600, Voice.Label)
        clock("MMMM yyyy", "MMMM yyyy", r.left + 1, top + block, ms, c.dim, Align.Start, 500, Voice.Label)
        return
    }
    val size = fitClock("d", r.width() * 0.44f, r.height() * 0.76f, 700)
    clockMid("d", "d", r.left - size * 0.04f, r.centerY(), size, c.accent, Align.Start, 700)
    val x = r.left + clockWidth("d", size, 700) + 10
    val room = r.right - x
    val p1 = if (fitClock("EEEE", room, 1e6f, 600, Voice.Label) >= 14f) "EEEE" else "EEE"
    val p2 = listOf("MMMM yyyy", "MMMM", "MMM").first { it == "MMM" || fitClock(it, room, 1e6f, 500, Voice.Label) >= 12.5f }
    val ws = clockSize(p1, room, (r.height() * 0.26f).coerceIn(15f, 22f), 600, Voice.Label)
    val ms = clockSize(p2, room, (r.height() * 0.2f).coerceIn(12.5f, 16f), 500, Voice.Label)
    val c1 = digitH(ws, 600, Voice.Label)
    val c2 = digitH(ms, 500, Voice.Label)
    val top = r.centerY() - (c1 + ms * 0.75f + c2) / 2
    clock(p1, p1, x, top + c1, ws, c.text, Align.Start, 600, Voice.Label)
    clock(p2, p2, x, top + c1 + ms * 0.75f + c2, ms, c.dim, Align.Start, 500, Voice.Label)
}

/** Too narrow for numbers: today on top and the month as a field of dots. */
private fun Scene.miniMonth() {
    val a = area
    if (h < 120) {
        // Short as well: just the date, set wide.
        val size = fitClock("d", a.width() * 0.46f, a.height() * 0.7f, 700)
        clockMid("d", "d", a.left - size * 0.04f, cy, size, c.accent, Align.Start, 700)
        val x = a.left + clockWidth("d", size, 700) + 9
        clock("EEE", "EEE", x, cy - 3, 14f, c.text, Align.Start, 600, Voice.Label)
        clock("MMM", "MMM", x, cy + 13, 13f, c.dim, Align.Start, 500, Voice.Label)
        return
    }
    val hb = (h * 0.24f).coerceIn(40f, 60f)
    todayBlock(RectF(a.left, a.top, a.right, a.top + hb), stacked = false)
    monthGrid(RectF(a.left, a.top + hb + 8, a.right, a.bottom + pad * 0.3f), numbers = false)
}

/** One row: this week, with today in a capsule. */
private fun Scene.weekStrip() {
    val a = area
    val today = d.today
    val start = today.minusDays(((today.dayOfWeek.value - d.weekStart + 7) % 7).toLong())
    val events = eventDays()
    val title = h >= 118
    val hs = 16f
    val cap = digitH(hs, 700)
    if (title) {
        clock("MMMM", "MMMM", a.left + 2, a.top + cap, hs, c.text, Align.Start, 700)
        clock("yyyy", "yyyy", a.right - 2, a.top + cap, 12.5f, c.dim, Align.End, 500, Voice.Label)
    }
    val top = if (title) a.top + cap + 12 else a.top
    val cw = a.width() / 7
    val bh = min(a.bottom - top, 76f)
    val y0 = top + (a.bottom - top - bh) / 2
    val fs = min(cw * 0.46f, bh * 0.3f).coerceIn(13f, 20f)
    for (i in 0 until 7) {
        val day = start.plusDays(i.toLong())
        val x = a.left + cw * (i + 0.5f)
        val now = day == today
        val pw = min(cw - 4, bh * 0.62f)
        if (now) rect(RectF(x - pw / 2, y0, x + pw / 2, y0 + bh), c.accent, pw / 2)
        textMid(initial(i).first, x, y0 + bh * 0.27f, 11.5f, if (now) c.onAccent else c.dim, Align.Center, 600)
        textMid("${day.dayOfMonth}", x, y0 + bh * 0.6f, fs, if (now) c.onAccent else c.text, Align.Center, if (now) 700 else 500)
        events[day]?.let { if (bh >= 58) circle(x, y0 + bh * 0.86f, 1.9f, if (now) c.onAccent else it) }
        tap(RectF(x - cw / 2, y0, x + cw / 2, y0 + bh), Action.CalendarAt(dayMs(day)), 12f)
    }
}
