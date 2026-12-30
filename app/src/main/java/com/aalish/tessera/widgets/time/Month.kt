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
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** The month at a glance. Events are a bonus: without calendar access the grid simply shows none. */
val monthSpec = WidgetSpec(
    id = "month", name = "Month", category = Category.Calendar,
    blurb = "The month on one tile: the days behind you, today, and the days that have plans.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("dots", "Dots"), StyleSpec("grid", "Classic"), StyleSpec("hero", "Today first")),
    options = listOf(
        OptionSpec.Toggle("events", "Mark days with plans", true),
        OptionSpec.Toggle("weeks", "Week numbers", false),
    ),
    needs = setOf(Need.Calendar),
    refresh = Refresh.Daily,
) {
    description = format("MMMM yyyy")
    whole(Action.CalendarAt(nowMs))
    val a = area
    when {
        style == "dots" -> dotMonth()
        w < 76 || h < 60 || (s < 84 && w < h * 1.3f) -> dateMini()
        h < 150 && w >= 180 -> weekStrip()
        w < 150 || h < 150 -> miniMonth()
        style == "hero" -> {
            if (w > h * 1.3f && w >= 300) {
                // Today at the left, the month beside it.
                val lw = a.width() * 0.38f
                todayBlock(RectF(a.left, a.top, a.left + lw, a.bottom), stacked = true)
                monthGrid(RectF(a.left + lw + 14, a.top, a.right, a.bottom))
            } else {
                val hb = (h * 0.24f).coerceIn(44f, 92f)
                todayBlock(RectF(a.left, a.top, a.right, a.top + hb), stacked = false)
                monthGrid(RectF(a.left, a.top + hb + 10, a.right, a.bottom + pad * 0.3f))
            }
        }
        wide && w >= 300 -> {
            // A month stretched to this width falls apart, so the words stand beside it.
            val gw = min(a.width() * 0.62f, a.height() * 1.3f)
            val size = fitClockInk("MMMM", a.width() - gw - 18, h * 0.2f)
            clock("MMMM", "MMMM", a.left, a.top + digitH(size, 700), size, c.text, Align.Start, 700)
            clock("yyyy", "yyyy", a.left, a.bottom, (h * 0.09f).coerceIn(13f, 20f), c.dim, Align.Start, 500, Voice.Label)
            monthGrid(RectF(a.right - gw, a.top, a.right, a.bottom + pad * 0.3f))
        }
        else -> {
            val hs = (s * 0.085f).coerceIn(16f, 24f)
            val cap = digitH(hs, 700)
            clock("MMMM", "MMMM", a.left + 2, a.top + cap, hs, c.text, Align.Start, 700)
            clock("yyyy", "yyyy", a.right - 2, a.top + cap, min(hs * 0.72f, 15f).coerceAtLeast(12f), c.dim, Align.End, 500, Voice.Label)
            monthGrid(RectF(a.left, a.top + cap + hs * 0.75f, a.right, a.bottom + pad * 0.3f))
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

/**
 * The month as marks alone. A day gone is solid, a day to come is empty, a day with plans is empty with a core, and
 * today has the colour.
 */
private fun Scene.dotMonth() {
    val a = area
    val today = d.today
    val first = today.withDayOfMonth(1)
    val lead = (first.dayOfWeek.value - d.weekStart + 7) % 7
    val len = today.lengthOfMonth()
    val rows = ceil((lead + len) / 7f).toInt()
    if (w >= 230 && h < 120) { ribbon(first, len); return }
    val ls = (s * 0.1f).coerceIn(12f, 20f)
    val cap = digitH(ls, 600, Voice.Label)
    if (w > h * 1.25f) {
        // The field keeps square spacing at the right; the words take what is left.
        val initials = h >= 150
        val head = if (initials) 18f else 0f
        val step = min((a.height() - head) / (rows - 0.25f), a.width() * 0.62f / 6.75f)
        val fw = step * 6.75f
        val fh = step * (rows - 0.25f)
        val top = a.top + (a.height() - head - fh) / 2
        val f = dayField(RectF(a.right - fw, top + head, a.right, top + head + fh), rows)
        if (initials) initials(f.x0, f.dx, f.y0 - f.size / 2 - 13f)
        dayMarks(f, first, lead, len)
        val room = a.width() - fw - 16
        val p = if (fitClock("MMMM", room, 1e6f, 700) >= 17f) "MMMM" else "MMM"
        val size = fitClockInk(p, room, h * if (p == "MMM") 0.15f else 0.2f)
        clock(p, p, a.left, a.top + digitH(size, 700), size, c.text, Align.Start, 700)
        val sub = listOf("EEEE d", "EEE d", "d").first { it == "d" || clockWidth(it, ls, 500, Voice.Label) <= room }
        clock(sub, sub, a.left, a.bottom, ls, c.dim, Align.Start, 500, Voice.Label)
        return
    }
    var top = a.top
    if (a.height() >= 60) {
        val hs = if (s >= 130) (s * 0.085f).coerceIn(16f, 26f) else 12f
        val v = if (s >= 130) Voice.Display else Voice.Label
        val hc = digitH(hs, 700, v)
        val p = if (clockWidth("MMMM", hs, 700, v) <= a.width() - (if (s >= 130) 44 else 0)) "MMMM" else "MMM"
        clock(p, p, a.left + if (s < 100) 3f else 0f, top + hc, clockSize(p, a.width() + 2, hs, 700, v), c.text, Align.Start, 700, v)
        if (s >= 130) clock("EEE d", "EEE d", optical(a.right, ls * 0.9f, Align.End, 500, Voice.Label), top + hc, (ls * 0.9f).coerceAtLeast(12f), c.dim, Align.End, 500, Voice.Label)
        top += hc + if (s >= 130) hs * 0.95f else 7f
    }
    // The field stands on the floor of the widget with the initials right above it.
    val f = dayField(RectF(a.left, top + if (s >= 100) 18f else 0f, a.right, a.bottom), rows)
    if (s >= 100) initials(f.x0, f.dx, f.y0 - f.size / 2 - 13f)
    dayMarks(f, first, lead, len)
}

private fun Scene.initials(x0: Float, step: Float, mid: Float) {
    for (i in 0 until 7) textMid(initial(i).first, optical(x0 + step * i, 11.5f, Align.Center, 600, Voice.Label), mid, 11.5f, if (initial(i).second) c.text else c.dim, Align.Center, 600)
}

/** Seven columns as large as [r] allows, resting on its lower edge. */
private fun Scene.dayField(r: RectF, rows: Int): Field {
    val f = fieldIn(rows * 7, r, 7..7, fill = 0.75f)
    val y = r.bottom - f.size / 2 - f.dy * (rows - 1)
    return Field(f.n, f.cols, f.x0, if (blocky) crisp(y - f.size / 2) + f.size / 2 else y, f.dx, f.dy, f.size)
}

/** Seven marks to a row, the first of the month under its weekday. */
private fun Scene.dayMarks(f: Field, first: LocalDate, lead: Int, len: Int) {
    val now = d.today.dayOfMonth - 1
    val events = eventDays()
    paint(f, lead + now) { k -> if (k - lead in 0 until len) spent(k - lead, now) else 0 }
    for (i in now + 1 until len) events[first.plusDays(i.toLong())]?.let { spot(f.x(lead + i), f.y(lead + i), core(f.size), if (grainy) c.text else it) }
    if (min(f.dx, f.dy) >= 26) for (i in 0 until len) {
        val x = f.x(lead + i); val y = f.y(lead + i)
        tap(RectF(x - f.dx / 2, y - f.dy / 2, x + f.dx / 2, y + f.dy / 2), Action.CalendarAt(dayMs(first.plusDays(i.toLong()))), 10f)
    }
}

/** The lit middle of a day with plans. In pixels it keeps the parity of its cell, so it sits dead centre. */
private fun Scene.core(size: Float): Float {
    if (!blocky) return (size * 0.42f).coerceAtLeast(2f)
    val px = (size * u).roundToInt()
    var k = (px * 0.42f).roundToInt().coerceAtLeast(1)
    if ((px - k) % 2 != 0) k++
    return k / u
}

/** One row high: every day of the month in a line, with a gap between weeks. */
private fun Scene.ribbon(first: LocalDate, len: Int) {
    val a = area
    val now = d.today.dayOfMonth - 1
    val events = eventDays()
    val breaks = (1 until len).count { first.plusDays(it.toLong()).dayOfWeek.value == d.weekStart }
    val room = 0.55f
    var step = a.width() / (len - 1 + 0.8f + breaks * room)
    var m = step * 0.8f
    var gap = step * room
    if (blocky) { step = floor(step * u) / u; m = floor(m * u) / u; gap = floor(gap * u) / u }
    val hs = (h * 0.23f).coerceIn(16f, 26f)
    val cap = digitH(hs, 700)
    val block = cap + hs * 0.95f + m
    val top = cy - block / 2
    clock("MMMM", "MMMM", a.left, top + cap, hs, c.text, Align.Start, 700)
    val sub = if (w >= 260) "EEEE d" else "EEE d"
    clock(sub, sub, optical(a.right, hs * 0.75f, Align.End, 500, Voice.Label), top + cap, hs * 0.75f, c.dim, Align.End, 500, Voice.Label)
    var x = a.left + (a.width() - ((len - 1) * step + breaks * gap + m)) / 2 + m / 2
    val y = top + block - m / 2
    for (i in 0 until len) {
        val day = first.plusDays(i.toLong())
        if (i > 0) x += step + if (day.dayOfWeek.value == d.weekStart) gap else 0f
        spot(x, y, m, spent(i, now))
        if (i > now) events[day]?.let { spot(x, y, core(m), if (grainy) c.text else it) }
    }
}

/** Weekday initials over the days of the month as numbers. */
private fun Scene.monthGrid(r: RectF) {
    val today = d.today
    val first = today.withDayOfMonth(1)
    val lead = (first.dayOfWeek.value - d.weekStart + 7) % 7
    val len = today.lengthOfMonth()
    val rows = ceil((lead + len) / 7f).toInt()
    val events = eventDays()
    val weekNums = cfg.flag("weeks", false) && r.width() >= 190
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
    fun mid(x: Float, size: Float) = optical(x, size, Align.Center, 500, Voice.Label)
    for (i in 0 until 7) {
        val (ch0, now) = initial(i)
        textMid(ch0, mid(r.left + wn + cw * (i + 0.5f), 11f), top - head / 2 - 1, 11f, if (now) c.text else c.dim, Align.Center, 600)
    }
    val fields = WeekFields.of(DayOfWeek.of(d.weekStart), 4)
    val zones = cw >= 26 && ch >= 26
    for (k in 0 until rows * 7) {
        val day = first.plusDays((k - lead).toLong())
        val x = r.left + wn + cw * (k % 7 + 0.5f)
        val y = top + ch * (k / 7 + 0.5f)
        if (weekNums && k % 7 == 0) textMid("${day.plusDays(3).get(fields.weekOfWeekBasedYear())}", r.left + 2, y, 11f, c.dim, weight = 500)
        if (k - lead !in 0 until len) continue
        val isToday = day == today
        val disc = (min(cw, ch) * 0.48f).coerceAtLeast(8.5f)
        if (isToday) circle(x, y, disc, c.pop)
        val ink = when { isToday -> c.onPop; day < today -> c.dim; else -> c.text }
        textMid("${day.dayOfMonth}", mid(x, fs), y, fs, ink, Align.Center, if (isToday) 700 else 500)
        // A mark under today's disc would touch it, and today's plans are a tap away.
        if (!isToday && ch >= fs * 1.75f) events[day]?.let { spot(x, y + min(ch * 0.46f - 2.2f, fs * 0.86f), if (grainy) 3f else 3.6f, if (grainy) c.text else it) }
        if (zones) tap(RectF(x - cw / 2, y - ch / 2, x + cw / 2, y + ch / 2), Action.CalendarAt(dayMs(day)), 10f)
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
        spot(r.left + 5, y, 5f, if (grainy) c.dim else e.color)
        val at = Instant.ofEpochMilli(e.begin).atZone(zone)
        val time = when { e.allDay -> ""; d.use24h -> format("HH:mm", at); else -> format(if (at.minute == 0) "h a" else "h:mm", at) }
        val tw = if (time.isNotEmpty() && r.width() >= 120) textMid(time, r.right - 2, y, 11.5f, c.dim, Align.End) + 8 else 0f
        textMid(e.title, r.left + 14, y, 12.5f, c.text, weight = 500, maxW = r.width() - 16 - tw)
        tap(RectF(r.left, y - rowH / 2, r.right, y + rowH / 2), Action.CalendarEvent(e.id, e.begin, e.end), 8f)
    }
}

/** Today's number with the weekday and month: beside it, or stacked beneath it. */
internal fun Scene.todayBlock(r: RectF, stacked: Boolean) {
    val nudge = if (grainy) 0f else 0.04f
    if (stacked) {
        // The number stands at the top and the words on the floor, so the block is as tall as what is beside it.
        val ws = clockSize("EEEE", r.width(), 18f, 600, Voice.Label)
        val ms = clockSize("MMMM", r.width(), ws, 500, Voice.Label)
        val c2 = digitH(ms, 500, Voice.Label)
        val size = fitClockInk("d", r.width(), r.height() - c2 - ws * 2.4f)
        clock("d", "d", r.left - size * nudge, r.top + digitH(size, 700), size, c.text, Align.Start, 700)
        clock("EEEE", "EEEE", r.left, r.bottom - c2 - ws * 0.7f, ws, c.text, Align.Start, 600, Voice.Label)
        clock("MMMM", "MMMM", r.left, r.bottom, ms, c.dim, Align.Start, 500, Voice.Label)
        return
    }
    val size = fitClockInk("d", r.width() * 0.5f, r.height())
    val dh = digitH(size, 700)
    clock("d", "d", r.left - size * nudge, r.top + dh, size, c.text, Align.Start, 700)
    val room = r.right - r.left - clockWidth("d", size, 700) - 8
    val p1 = if (fitClock("EEEE", room, 1e6f, 600, Voice.Label) >= 14f) "EEEE" else "EEE"
    val p2 = if (fitClock("MMMM", room, 1e6f, 500, Voice.Label) >= 12.5f) "MMMM" else "MMM"
    val ws = clockSize(p1, room, (r.height() * 0.26f).coerceIn(14f, 22f), 600, Voice.Label)
    val ms = clockSize(p2, room, ws, 500, Voice.Label)
    // Cap line of the first word on the top of the number, second word on its floor.
    clock(p1, p1, optical(r.right, ws, Align.End, 600, Voice.Label), r.top + digitH(ws, 600, Voice.Label), ws, c.text, Align.End, 600, Voice.Label)
    clock(p2, p2, optical(r.right, ms, Align.End, 500, Voice.Label), r.top + dh, ms, c.dim, Align.End, 500, Voice.Label)
}

/** Too narrow for a grid of numbers: today on top and the month as marks. */
private fun Scene.miniMonth() {
    val a = area
    if (h < 120) { dateMini(); return }
    val hb = (h * 0.24f).coerceIn(40f, 60f)
    todayBlock(RectF(a.left, a.top, a.right, a.top + hb), stacked = false)
    val first = d.today.withDayOfMonth(1)
    val lead = (first.dayOfWeek.value - d.weekStart + 7) % 7
    val len = d.today.lengthOfMonth()
    dayMarks(dayField(RectF(a.left, a.top + hb + 14, a.right, a.bottom), ceil((lead + len) / 7f).toInt()), first, lead, len)
}

/** One row: this week. Today stands in a capsule, or in dots simply takes the colour. */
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
    val fs = fit("28", cw * if (grainy) 0.82f else 0.6f, bh * 0.34f, 700)
    for (i in 0 until 7) {
        val day = start.plusDays(i.toLong())
        val x = a.left + cw * (i + 0.5f)
        val now = day == today
        val pw = min(cw - 4, bh * 0.66f)
        val pill = now && !dotted
        if (pill) rect(RectF(x - pw / 2, y0, x + pw / 2, y0 + bh), c.pop, if (blocky) 12f else pw / 2)
        textMid(initial(i).first, optical(x, 12f, Align.Center, 600, Voice.Label), y0 + bh * 0.2f, 12f, if (pill) c.onPop else if (now) c.text else c.dim, Align.Center, 600)
        textMid("${day.dayOfMonth}", optical(x, fs, Align.Center), y0 + bh * 0.55f, fs, when { pill -> c.onPop; now -> c.pop; day < today -> c.dim; else -> c.text }, Align.Center, 700, Voice.Display)
        events[day]?.let { if (bh >= 58 && !now) spot(x, y0 + bh * 0.87f, 4f, if (grainy) c.text else it) }
        tap(RectF(x - cw / 2, y0, x + cw / 2, y0 + bh), Action.CalendarAt(dayMs(day)), 12f)
    }
}
