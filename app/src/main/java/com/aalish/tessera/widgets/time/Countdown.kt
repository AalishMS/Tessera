package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Days until a date, or since it once it has passed. */
val countdownSpec = WidgetSpec(
    id = "countdown", name = "Countdown", category = Category.Calendar,
    blurb = "Days until the thing you are waiting for, or since the day that mattered.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("number", "Big number"), StyleSpec("ticket", "Ticket", bare = true)),
    options = listOf(
        OptionSpec.Text("title", "Title", "Holiday", "What are you counting to?"),
        // Six weeks from the day the app starts, so a new countdown is never already over.
        OptionSpec.Date("date", "Date", LocalDate.now().plusDays(42).toString()),
    ),
    refresh = Refresh.Daily,
) {
    val k = count()
    description = if (k.n == 0) "${k.title}, today" else "${k.title}, ${abs(k.n)} ${k.unit}"
    whole(Action.CalendarAt(dayMs(k.day)))
    if (style == "ticket") ticket(k) else number(k)
}

/** [n] is days from today: positive ahead, negative behind. [big] is what the hero shows. */
private class Count(val title: String, val day: LocalDate, val n: Int, val big: String, val unit: String, val short: String, val date: String, val brief: String)

private fun Scene.count(): Count {
    // A preview has no saved date; it counts to six weeks from its own "today".
    val day = cfg.options["date"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: d.today.plusDays(42)
    val n = ChronoUnit.DAYS.between(d.today, day).toInt()
    val a = abs(n)
    val at = day.atStartOfDay(d.now.zone)
    val soon = day.year == d.today.year
    return Count(
        cfg.opt("title", "Holiday").trim().ifEmpty { "Countdown" }, day, n,
        if (n == 0) "Today" else "$a",
        when { n == 0 -> ""; n > 0 -> "${plural(a, "day")} to go"; else -> "${plural(a, "day")} since" },
        if (n == 0) "" else plural(a, "day"),
        format(if (soon) "EEE d MMMM" else "d MMM yyyy", at),
        format(if (soon) "d MMM" else "MMM yyyy", at),
    )
}

/** The date written out, or its short form where the long one would be cut off. */
private fun Scene.dateFor(k: Count, size: Float, room: Float) = if (measure(k.date, size) <= room) k.date else k.brief

/** Only the digit that will change tomorrow takes the colour. */
private fun last(k: Count): (String, Int) -> Boolean = { str, i -> k.n != 0 && i == str.length - 1 }

/** The number fills the widget. In dots and pixels it is lit on a board of dark cells that runs from edge to edge. */
private fun Scene.number(k: Count) {
    val a = area
    val ts = (s * 0.1f).coerceIn(12f, 20f)
    val cap = digitH(ts, 600, Voice.Label)
    val gap = ts * if (h < 120) 0.7f else 0.95f
    val top = a.height() >= 60
    // Below the number only where that costs it nothing: on a wide widget it goes beside the title instead.
    val foot = a.height() >= 100 && !wide
    val band = RectF(a.left, a.top + if (top) cap + gap else 0f, a.right, a.bottom - if (foot) cap + gap else 0f)
    val size = fitInk(k.big, a.width(), band.height())
    val dh = digitH(size, 700)
    val cell = cellAt(size)
    // On tall widgets the number stays on the floor of its band, and on a board it stands in the middle.
    val lit = cell >= 3f
    val floor = if (lit || foot) crisp(band.bottom) else crisp(band.centerY() + dh / 2)
    val cols = if (cell > 0f) ((a.width() + cell * 0.14f) / cell).toInt() else 0
    val slack = (a.width() - cols * cell) / 2
    val rows = if (lit) maxOf((dh / cell).roundToInt(), ((band.height() + 0.5f) / cell).toInt()) else 0
    val base = if (lit) floor - (rows - (dh / cell).roundToInt()) / 2 * cell else floor
    val x = when { lit -> crisp(a.left + slack) + (cols - (ink(k.big, size) / cell).roundToInt()) / 2 * cell; cell > 0f -> crisp(a.left + slack); else -> a.left - size * 0.04f }
    if (lit) board(RectF(a.left - 0.5f, floor - rows * cell, a.right + 0.5f, floor), size, x, base)
    text(k.big, x, base, size, c.text, Align.Start, 700, Voice.Display, pop = last(k))
    val tail = when { !top -> ""; foot -> k.brief; w < 100 -> ""; k.short.isEmpty() -> k.brief; w >= 250 -> "${k.unit}, ${k.brief}"; else -> k.short }
    if (top) {
        val tw = if (tail.isEmpty()) 0f else measure(tail, ts)
        val both = tail.isNotEmpty() && measure(k.title, ts, 600) + tw + ts * 0.7f <= a.width()
        val inset = if (s < 100 && s >= 70) 3f else 0f
        text(k.title, a.left + inset, a.top + cap, whole(k.title, ts, a.width() - inset + 3, 600, 11f), c.text, weight = 600, maxW = a.width() - inset + 3)
        if (both) text(tail, optical(a.right - inset, ts, Align.End, 500, Voice.Label), a.top + cap, ts, c.dim, Align.End)
    }
    if (foot && k.unit.isNotEmpty()) text(k.unit, a.left, a.bottom, ts, c.dim, maxW = a.width())
}

/**
 * A ticket: what it is for on the main part, the days on a stub in the accent colour, a perforation between. Its edge,
 * notches and holes follow the look, so in pixels it is cut in steps.
 */
private fun Scene.ticket(k: Count) {
    val r = RectF(0f, 0f, w, h)
    val across = w > h * 1.25f
    val notch = (s * 0.06f).coerceIn(5f, 13f).let { if (blocky) max(2f, Math.round(it / block).toFloat()) * block else it }
    val cut = if (across) crisp(r.right - min(r.height() * 1.05f, r.width() * 0.46f)) else crisp(r.bottom - r.height() * if (h < 120) 0.64f else 0.56f)
    val shape = panelOutline()
    val bites = Path()
    fun bite(x: Float, y: Float) { if (blocky) bites.addPath(Shapes.disc(crisp(x), crisp(y), notch, block)) else bites.addCircle(x, y, notch, Path.Direction.CW) }
    if (across) { bite(cut, r.top); bite(cut, r.bottom) } else { bite(r.left, cut); bite(r.right, cut) }
    shape.op(bites, Path.Op.DIFFERENCE)
    val stub = Path().apply { addRect(if (across) RectF(cut, 0f, w, h) else RectF(0f, cut, w, h), Path.Direction.CW); op(shape, Path.Op.INTERSECT) }
    // Over bare wallpaper the main part is still paper, only thinner.
    path(shape, if (c.bg ushr 24 > 40) c.bg else c.tile)
    c.border?.let { strokePath(shape, 1.5f, it) }
    path(stub, c.accent)
    val m = (s * 0.105f).coerceIn(9f, 20f)
    // The perforation sits on the main part, just off the tear.
    val hole = (s * 0.018f).coerceIn(2f, 3.2f).let { if (blocky) crisp(it) else it }
    val off = hole * 1.6f
    val from = notch + hole * 1.5f
    val length = (if (across) h else w) - from * 2
    val n = max(3, (length / (hole * 2.4f)).toInt())
    for (i in 0..n) { val t = from + length * i / n; if (across) spot(cut - off, t, hole, c.faint) else spot(t, cut - off, hole, c.faint) }

    val on = c.onAccent
    // The contrast colour is picked against the panel, not against the accent.
    val pop = if (c.pop == c.accent || blocky && cfg.pop == WidgetConfig.POP_CONTRAST) on else c.pop
    val main = if (across) RectF(m, m, cut - notch - 4, h - m) else RectF(m, m, w - m, cut - off - hole)
    val tab = if (across) RectF(cut + notch * 0.9f, m, w - m * 0.8f, h - m) else RectF(m, cut + notch * 0.6f, w - m, h - m)
    // Stub: the number, and its unit where there is a line for it.
    val us = (s * 0.075f).coerceIn(11.5f, 16f)
    val uc = digitH(us, 600, Voice.Label)
    val unit = k.short.isNotEmpty() && tab.height() >= 52
    val word = if (measure(k.unit, us, 600) <= tab.width()) k.unit else k.short
    val size = fitInk(k.big, tab.width(), tab.height() - if (unit) uc + us * 0.8f else 0f)
    val dh = digitH(size, 700)
    val block = dh + if (unit) uc + us * 0.8f else 0f
    val t0 = tab.centerY() - block / 2
    val centred = across
    val x = if (centred) optical(tab.centerX(), size, Align.Center) else tab.left - if (grainy) 0f else size * 0.04f
    text(k.big, x, t0 + dh, size, on, if (centred) Align.Center else Align.Start, 700, Voice.Display, popColor = pop, pop = last(k))
    if (unit) text(word, if (centred) optical(tab.centerX(), us, Align.Center, 600, Voice.Label) else tab.left, t0 + block, us, on, if (centred) Align.Center else Align.Start, 600)
    // Main part: the title from the top, the date on the floor.
    if (main.height() < 11 || main.width() < 24) return
    val longest = k.title.split(' ').maxBy { measure(it, 20f, 700) }
    val ts = whole(longest, (s * 0.17f).coerceIn(12.5f, 34f), main.width() * 0.98f, 700, 11f)
    val ds = (s * 0.08f).coerceIn(12f, 17f)
    val dc = digitH(ds, 500, Voice.Label)
    val dated = main.height() >= digitH(ts, 700, Voice.Label) + dc + notch + ds * 0.7f
    if (!dated) { textMid(k.title, main.left + if (s < 100 && s >= 70) 3f else 0f, main.centerY(), ts, c.text, weight = 700, maxW = main.width() + 3); return }
    val room = main.height() - dc - ds * 0.7f - if (across) 0f else notch * 0.8f
    // One line if it stays large, else as many as there is height for, shrinking before anything is cut.
    val one = whole(k.title, ts, main.width() * 0.98f, 700, 11f)
    val ps = fitParagraph(k.title, main.width(), room + ts * 0.2f, 12f, ts, 700, lineHeight = 1f)
    // A word too long for the column would be broken in the middle; one cut line reads better.
    val single = ' ' !in k.title || measure(longest, ps, 700) > main.width() || measure(k.title, one, 700) <= main.width() && one >= ps * 0.95f
    if (single) text(k.title, main.left, main.top + digitH(one, 700, Voice.Label), one, c.text, weight = 700, maxW = main.width() + 3)
    else {
        val line = paragraph("0", 0f, 0f, main.width(), ps, weight = 700, lineHeight = 1f, measureOnly = true)
        paragraph(k.title, main.left, main.top - ps * 0.2f, main.width(), ps, weight = 700, maxLines = max(1, ((room + ps * 0.2f) / line + 0.05f).toInt()), lineHeight = 1f)
    }
    text(dateFor(k, ds, main.width()), main.left, main.bottom - if (across) 0f else notch * 0.8f, ds, c.dim, maxW = main.width())
}
