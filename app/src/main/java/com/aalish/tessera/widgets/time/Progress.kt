package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

/** How much of the day, week, month and year has gone. */
val progressSpec = WidgetSpec(
    id = "progress", name = "Time gone", category = Category.Calendar,
    blurb = "How much of today, this week, this month and this year is already behind you.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("segments", "Segments"), StyleSpec("grid", "A hundred cells")),
    options = listOf(
        OptionSpec.Choice("period", "Cells count", listOf("day" to "Today", "week" to "This week", "month" to "This month", "year" to "This year"), "day"),
        OptionSpec.Toggle("day", "Segments for today", true),
        OptionSpec.Toggle("week", "Segments for this week", true),
        OptionSpec.Toggle("month", "Segments for this month", true),
        OptionSpec.Toggle("year", "Segments for this year", true),
    ),
    refresh = Refresh.Quarter,
) {
    whole(Action.CalendarAt(nowMs))
    if (style == "grid") {
        val p = period(cfg.opt("period", "day"))
        description = "${p.label} ${p.percent}%, ${p.left}"
        hundred(p)
        return@WidgetSpec
    }
    val ps = listOf("day", "week", "month", "year").filter { cfg.flag(it, true) }.ifEmpty { listOf("day") }.map { period(it) }
    description = ps.joinToString(", ") { "${it.label} ${it.percent}%" }
    when {
        h < 120 || ps.size == 1 && w < 150 -> strip(ps)
        ps.size == 1 -> solo(ps.first())
        else -> segments(ps)
    }
}

/**
 * One span of time. [segs] is how many natural pieces it has (hours, days, months) and [done] how many of
 * those have passed, with a fraction for the one under way.
 */
private class Period(val label: String, val short: String, val frac: Float, val left: String, val segs: Int, val done: Float) {
    val percent get() = (frac * 100).toInt()
}

private fun Scene.period(id: String): Period {
    val now = d.now
    val today = d.today
    val dayF = now.toLocalTime().toSecondOfDay() / 86400f
    val len = today.lengthOfMonth()
    fun days(n: Int) = if (n == 0) "Last day" else "$n ${plural(n, "day")} left"
    return when (id) {
        "week" -> ((today.dayOfWeek.value - d.weekStart + 7) % 7).let { Period("This week", "Week", (it + dayF) / 7, days(6 - it), 7, it + dayF) }
        "month" -> Period(format("MMMM"), format("MMM"), (today.dayOfMonth - 1 + dayF) / len, days(len - today.dayOfMonth), len, today.dayOfMonth - 1 + dayF)
        "year" -> Period(format("yyyy"), format("yyyy"), (today.dayOfYear - 1 + dayF) / today.lengthOfYear(), days(today.lengthOfYear() - today.dayOfYear), 12, today.monthValue - 1 + (today.dayOfMonth - 1 + dayF) / len)
        else -> {
            val mins = 1440 - now.hour * 60 - now.minute
            Period("Today", "Today", dayF, if (mins >= 90) "${(mins + 30) / 60} hours left" else "$mins min left", 24, dayF * 24)
        }
    }
}

/** Decorative display fonts only carry a number once it is large; small figures use the label face. */
private fun numberVoice(size: Float) = if (size < 20f) Voice.Label else Voice.Display

/** A whole percentage with a smaller sign on the same line. Returns the width of its ink. */
private fun Scene.percent(x: Float, base: Float, p: Period, size: Float, color: Int = c.text, align: Align = Align.Start, draw: Boolean = true): Float {
    val num = "${p.percent}"
    val v = numberVoice(size)
    // Cells only spell a sign out when it is about as large as the digits.
    val sign = if (grainy) max(size * 0.5f, min(size, 18f)) else max(size * 0.5f, 11f)
    // A grid digit already brings an empty column with it.
    val gap = if (cellAt(size) > 0f) 0f else size * 0.03f
    val nw = measure(num, size, 700, v)
    val total = nw + gap + ink("%", sign, 600, Voice.Label)
    if (!draw) return total
    val left = when (align) { Align.Start -> x; Align.Center -> x - total / 2; Align.End -> x - total }
    text(num, left - if (grainy) 0f else size * 0.03f, base, size, color, Align.Start, 700, v)
    text("%", left + nw + gap, base, sign, c.dim, Align.Start, 600)
    return total
}

// ---- segments -----------------------------------------------------------------------------------------------

/**
 * How far [p] has come. Smooth, it is cut into its natural pieces: hours, days, months. On a grid every row keeps the
 * same pitch, so the rows line up into one display. Only the row that is [live] carries the colour.
 */
private fun Scene.pieces(p: Period, r: RectF, live: Boolean) {
    val tip = if (live) c.pop else c.text
    if (grainy || r.width() / p.segs < 3f) { if (live) level(r, p.frac) else meter(r, p.frac, c.text); return }
    val n = p.segs
    val gap = (r.width() / n * 0.22f).coerceIn(1.2f, 4f)
    val sw = (r.width() - gap * (n - 1)) / n
    val rad = min(min(sw, r.height()) * 0.4f, 5f)
    for (i in 0 until n) {
        val x = r.left + (sw + gap) * i
        rect(RectF(x, r.top, x + sw, r.bottom), when { i < p.done.toInt() -> c.text; i == p.done.toInt() -> tip; else -> c.track }, rad)
    }
}

private fun Scene.segments(ps: List<Period>) {
    val a = area
    val n = ps.size
    val ls = (a.height() / n * 0.36f).coerceIn(12.5f, 20f)
    val cap = digitH(ls, 600, Voice.Label)
    val gap = ls * 0.55f
    val between = (a.height() / n * 0.24f).coerceIn(9f, 26f)
    val sh = ((a.height() - between * (n - 1)) / n - cap - gap).coerceIn(5f, 26f)
    val rowH = cap + gap + sh
    val step = if (n > 1) min((a.height() - rowH) / (n - 1), rowH * 2.2f) else 0f
    val top = a.centerY() - (rowH + step * (n - 1)) / 2
    ps.forEachIndexed { i, p ->
        val base = top + step * i + cap
        val pw = percent(a.right, base, p, ls, align = Align.End)
        val room = a.width() - pw - 10
        val label = if (measure(p.label, ls, 600) <= room) p.label else p.short
        val lw = text(label, a.left, base, ls, c.text, weight = 600, maxW = room)
        if (room - lw - 12 >= measure(p.left, ls)) text(p.left, a.left + lw + 10, base, ls, c.dim)
        pieces(p, RectF(a.left, base + gap, a.right, base + gap + sh), i == 0)
    }
}

/** Only one period chosen: the number is the hero and its pieces run along the floor. */
private fun Scene.solo(p: Period) {
    val a = area
    val gh = (h * 0.13f).coerceIn(12f, 30f)
    val ls = (s * 0.09f).coerceIn(12.5f, 18f)
    val cap = digitH(ls, 600, Voice.Label)
    val lw = text(p.label, a.left, a.top + cap, ls, c.text, weight = 600, maxW = a.width())
    if (a.width() - lw - 14 >= measure(p.left, ls)) text(p.left, optical(a.right, ls, Align.End, 500, Voice.Label), a.top + cap, ls, c.dim, Align.End)
    val ns = fit("88", a.width() * 0.66f, a.height() - cap - gh - ls * 2.4f, 700)
    percent(a.left, a.bottom - gh - ls * 1.1f, p, ns)
    pieces(p, RectF(a.left, a.bottom - gh, a.right, a.bottom), true)
}

/** A cell or a short strip: as many periods as have room, side by side or stacked. */
private fun Scene.strip(ps: List<Period>) {
    val a = area
    val gap = if (w >= 250) 18f else 14f
    val cols = min(ps.size, max(1, ((a.width() + gap) / 66f).toInt()))
    val rows = min((ps.size + cols - 1) / cols, max(1, (a.height() / 74f).toInt()))
    val cw = (a.width() - gap * (cols - 1)) / cols
    val rh = a.height() / rows
    val ls = 12f
    val cap = digitH(ls, 500, Voice.Label)
    val label = rh >= 56
    val gh = if (rh >= 56) 7f else 5f
    for (i in 0 until min(ps.size, cols * rows)) {
        val p = ps[i]
        val x = a.left + (cw + gap) * (i % cols)
        val y = a.top + rh * (i / cols)
        // Room for "88%": the sign takes about a third of the number's width.
        val ns = fit("88", cw * 0.68f, min(rh * 0.42f, 34f), 700)
        val dh = digitH(ns, 700, numberVoice(ns))
        val block = dh + (if (label) cap + 8f else 0f) + 9f + gh
        val top = y + (rh - block) / 2
        percent(x, top + dh, p, ns)
        if (label) text(p.short, x, top + dh + 8f + cap, ls, c.dim, maxW = cw)
        pieces(p, RectF(x, top + block - gh, x + cw, top + block), i == 0)
    }
}

// ---- a hundred cells ----------------------------------------------------------------------------------------

/** One period as a hundred cells, one for each percent, with the one being used up now in colour. */
private fun Scene.hundred(p: Period) {
    val a = area
    val now = min(p.percent, 99)
    val ls = (s * 0.09f).coerceIn(12f, 18f)
    val cap = digitH(ls, 500, Voice.Label)
    fun cells(r: RectF, cols: List<Int>) = fieldIn(100, r, cols).let { paint(it, now) { i -> spent(i, now) } }
    if (w > h * 1.25f && w >= 116) {
        // The cells make a square at the right; the number stands beside it as large as it can.
        // On a long strip five rows of twenty fill the length instead.
        val long = w > h * 2.6f
        val side = if (long) a.width() * 0.6f else min(a.height(), a.width() * 0.56f)
        val high = if (long) a.height() else side
        val field = RectF(a.right - side, cy - high / 2, a.right, cy + high / 2)
        cells(field, listOf(if (long) 20 else 10))
        val room = field.left - a.left - (w * 0.05f).coerceIn(10f, 24f)
        var ns = fit("88", room * 0.7f, field.height() * 0.66f, 700)
        while (ns > 12f && percent(0f, 0f, p, ns, draw = false) > room) ns *= 0.94f
        percent(a.left, field.top + digitH(ns, 700, numberVoice(ns)), p, ns)
        text(if (measure(p.left, ls) <= room) p.left else p.short, a.left, field.bottom, ls, c.dim, maxW = room)
        if (measure(p.left, ls) <= room && field.height() - digitH(ns, 700) - cap * 2 - ls * 1.6f > 0) text(p.label, a.left, field.bottom - cap - ls * 0.7f, ls, c.text, weight = 600, maxW = room)
        return
    }
    if (h < 74) { cells(a, listOf(10)); return }
    val field = RectF(a)
    if (s < 100) {
        text("${p.percent}%", a.left + 3, a.top + cap, ls, c.text, weight = 600)
        field.top = a.top + cap + 7f
    } else {
        val least = measure(p.short, ls) + 12
        var ns = fit("88", a.width() * 0.5f, max(a.height() - a.width() - 8f, a.height() * 0.2f), 700)
        while (ns > 20f && a.width() - percent(0f, 0f, p, ns, draw = false) < least) ns *= 0.94f
        val dh = digitH(ns, 700, numberVoice(ns))
        val nw = percent(a.left, a.top + dh, p, ns)
        val room = a.width() - nw - 12
        text(if (measure(p.label, ls) <= room) p.label else p.short, optical(a.right, ls, Align.End, 500, Voice.Label), a.top + dh, ls, c.dim, Align.End, maxW = room + 2)
        field.top = a.top + dh + (h * 0.07f).coerceIn(10f, 20f)
    }
    cells(field, listOf(10))
}
