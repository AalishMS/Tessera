package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** How much of the day, week, month and year has gone. */
val progressSpec = WidgetSpec(
    id = "progress", name = "Time gone", category = Category.Calendar,
    blurb = "How much of today, this week, this month and this year is already behind you.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("bars", "Bars"), StyleSpec("rings", "Rings"), StyleSpec("segments", "Segments")),
    options = listOf(
        OptionSpec.Toggle("day", "Today", true),
        OptionSpec.Toggle("week", "This week", true),
        OptionSpec.Toggle("month", "This month", true),
        OptionSpec.Toggle("year", "This year", true),
    ),
    refresh = Refresh.Quarter,
) {
    val ps = periods()
    description = ps.joinToString(", ") { "${it.label} ${(it.frac * 100).toInt()}%" }
    whole(Action.CalendarAt(nowMs))
    val a = area
    when {
        w < 100 && h < 130 -> cell(ps.first())
        h < 120 -> strip(ps)
        w < 100 && style != "rings" -> column(ps)
        ps.size == 1 && style != "rings" -> solo(ps.first())
        style == "rings" -> rings(ps, a)
        style == "segments" -> segments(ps, a)
        else -> bars(ps, a)
    }
}

/**
 * One span of time. [segs] is how many natural pieces it has (hours, days, months) and [done] how many of
 * those have passed, with a fraction for the one under way.
 */
private class Period(val label: String, val short: String, val frac: Float, val left: String, val segs: Int, val done: Float)

private fun Scene.periods(): List<Period> {
    val now = d.now
    val today = d.today
    val dayF = now.toLocalTime().toSecondOfDay() / 86400f
    val len = today.lengthOfMonth()
    val monthF = (today.dayOfMonth - 1 + dayF) / len
    fun day(): Period {
        val mins = 1440 - now.hour * 60 - now.minute
        return Period("Today", "Today", dayF, if (mins >= 90) "${(mins + 30) / 60} hours left" else "$mins min left", 24, dayF * 24)
    }
    val out = ArrayList<Period>()
    if (cfg.flag("day", true)) out += day()
    if (cfg.flag("week", true)) {
        val i = (today.dayOfWeek.value - d.weekStart + 7) % 7
        out += Period("This week", "Week", (i + dayF) / 7, if (i == 6) "Last day" else "${6 - i} ${plural(6 - i, "day")} left", 7, i + dayF)
    }
    if (cfg.flag("month", true)) {
        val n = len - today.dayOfMonth
        out += Period(format("MMMM"), format("MMM"), monthF, if (n == 0) "Last day" else "$n ${plural(n, "day")} left", len, today.dayOfMonth - 1 + dayF)
    }
    if (cfg.flag("year", true)) {
        val n = today.lengthOfYear() - today.dayOfYear
        out += Period(format("yyyy"), format("yyyy"), (today.dayOfYear - 1 + dayF) / today.lengthOfYear(), if (n == 0) "Last day" else "$n ${plural(n, "day")} left", 12, today.monthValue - 1 + monthF)
    }
    if (out.isEmpty()) out += day()
    return out
}

/** Decorative display fonts only carry a number once it is large; small figures use the label face. */
private fun numberVoice(size: Float) = if (size < 22f) Voice.Label else Voice.Display

private fun Scene.percentWidth(frac: Float, size: Float, weight: Int = 700): Float =
    measure("${(frac * 100).toInt()}", size, weight, numberVoice(size)) + size * 0.05f + measure("%", size * 0.6f, weight, Voice.Label)

/** A whole percentage with a smaller sign, centred on [mid]. Returns its width. */
private fun Scene.percent(x: Float, mid: Float, frac: Float, size: Float, color: Int, align: Align = Align.Start, weight: Int = 700): Float {
    val num = "${(frac * 100).toInt()}"
    val v = numberVoice(size)
    val nw = measure(num, size, weight, v)
    val total = percentWidth(frac, size, weight)
    val left = when (align) { Align.Start -> x; Align.Center -> x - total / 2; Align.End -> x - total }
    val base = mid + digitH(size, weight, v) / 2
    text(num, left, base, size, color, Align.Start, weight, v)
    // The sign is always small, so it is always in the label face.
    text("%", left + nw + size * 0.05f, base, size * 0.6f, color, Align.Start, weight, Voice.Label)
    return total
}

// ---- bars ---------------------------------------------------------------------------------------------------

/** Thick capsules with the words set inside them; the words change colour where the fill passes under. */
private fun Scene.bars(ps: List<Period>, r: RectF) {
    val n = ps.size
    val gap = if (r.height() / n > 30) 7f else 5f
    val bh = ((r.height() - gap * (n - 1)) / n).coerceAtMost(min(56f, max(38f, r.width() * 0.3f)))
    var y = r.centerY() - (bh * n + gap * (n - 1)) / 2
    for (p in ps) {
        capsule(p, RectF(r.left, y, r.right, y + bh))
        y += bh + gap
    }
}

private fun Scene.capsule(p: Period, r: RectF) {
    val rad = r.height() / 2
    val shape = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
    val fill = Path().apply { addRoundRect(RectF(r.left, r.top, r.left + max(r.height(), r.width() * p.frac), r.bottom), rad, rad, Path.Direction.CW) }
    path(shape, c.track)
    path(fill, c.accent)
    // A narrow capsule gives the words what room it has.
    val tight = r.width() < 124
    val ls = if (tight) 12f else (r.height() * 0.38f).coerceIn(12f, 16f)
    val ns = if (tight) 14f else (r.height() * 0.46f).coerceIn(13f, 22f)
    val inset = if (tight) 10f else max(rad * 0.82f, 10f)
    val room = r.width() - inset * 2 - percentWidth(p.frac, ns) - 8
    val label = if (measure(p.label, ls, 600) <= room) p.label else p.short
    fun words(color: Int) {
        textMid(label, r.left + inset, r.centerY(), ls, color, weight = 600, maxW = room)
        percent(r.right - inset, r.centerY(), p.frac, ns, color, Align.End)
    }
    val n = canvas.save()
    canvas.clipOutPath(fill)
    words(c.text)
    canvas.restoreToCount(n)
    clipped(fill) { words(c.onAccent) }
}

/** A thin bar for the small layouts. */
private fun Scene.thinBar(p: Period, r: RectF) {
    rect(r, c.track, r.height() / 2)
    rect(RectF(r.left, r.top, r.left + max(r.height(), r.width() * p.frac), r.bottom), c.accent, r.height() / 2)
}

// ---- rings --------------------------------------------------------------------------------------------------

private fun Scene.gauge(x: Float, y: Float, dia: Float, frac: Float) {
    val sw = (dia * 0.105f).coerceIn(3.5f, 13f)
    ring(x, y, dia / 2 - sw / 2, sw, c.track)
    arc(x, y, dia / 2 - sw / 2, 0f, 360f * frac.coerceIn(0.004f, 1f), sw, c.accent)
}

/**
 * A ring for each period, in whichever grid gives the largest rings. A ring either holds its number with the
 * name beneath, or stands beside both when its cell is wider than it is tall.
 */
private fun Scene.rings(ps: List<Period>, r: RectF) {
    val n = ps.size
    var cols = 1
    var dia = 0f
    var inline = false
    var best = 0f
    for (k in 1..n) {
        val rows = ceil(n / k.toFloat()).toInt()
        val cw = r.width() / k
        val ch = r.height() / rows
        val ds = min(cw - 10, ch - 26)
        val di = min(min(ch - 8, cw - 62), 64f)
        val ss = if (ds >= 44) ds else ds * 0.5f
        val si = if (di < 26) 0f else if (cw > ch * 1.25f) di * 1.05f else di * 0.8f
        if (ss > best) { best = ss; cols = k; dia = ds; inline = false }
        if (si > best) { best = si; cols = k; dia = di; inline = true }
    }
    val rows = ceil(n / cols.toFloat()).toInt()
    val cw = r.width() / cols
    val ch = r.height() / rows
    ps.forEachIndexed { i, p ->
        // A short last row sits in the middle.
        val inRow = if (i / cols == rows - 1) n - cols * (rows - 1) else cols
        val x0 = r.left + (r.width() - cw * inRow) / 2 + cw * (i % cols)
        val y0 = r.top + ch * (i / cols)
        if (inline) {
            val ns = (dia * 0.36f).coerceIn(16f, 24f)
            val ls = if (dia >= 48) 13f else 12f
            val left = if (cols == 1) r.left else x0 + 2
            gauge(left + dia / 2, y0 + ch / 2, dia, p.frac)
            val tx = left + dia + 10
            val dh = digitH(ns, 700)
            val cap = digitH(ls, 500, Voice.Label)
            val top = y0 + ch / 2 - (dh + 7 + cap) / 2
            percent(tx, top + dh / 2, p.frac, ns, c.text)
            text(if (measure(p.label, ls) <= x0 + cw - tx) p.label else p.short, tx, top + dh + 7 + cap, ls, c.dim, maxW = x0 + cw - tx)
        } else {
            val d2 = min(dia, 150f)
            val two = ch - d2 >= 50 && cw >= 74
            val ls = if (d2 >= 90) 14.5f else 12.5f
            val block = d2 + 9 + digitH(ls, 600, Voice.Label) + if (two) 17f else 0f
            val top = y0 + (ch - block) / 2
            val mx = x0 + cw / 2
            gauge(mx, top + d2 / 2, d2, p.frac)
            if (d2 >= 44) percent(mx, top + d2 / 2, p.frac, (d2 * 0.27f).coerceAtMost(40f), c.text, Align.Center)
            val label = if (measure(p.label, ls, 600) <= cw - 6) p.label else p.short
            text(label, mx, top + d2 + 9 + digitH(ls, 600, Voice.Label), ls, if (d2 >= 44) c.text else c.dim, Align.Center, 600, maxW = cw - 4)
            if (two) text(p.left, mx, top + block, 12f, c.dim, Align.Center, maxW = cw - 4)
        }
    }
}

// ---- segments -----------------------------------------------------------------------------------------------

/** The period cut into its natural pieces: hours, days, months. */
private fun Scene.pieces(p: Period, r: RectF) {
    val n = p.segs
    val gap = if (r.width() / n > 8) 2.5f else if (r.width() / n > 4.5f) 1.5f else 1f
    val sw = (r.width() - gap * (n - 1)) / n
    val rad = min(sw, r.height()) * 0.32f
    for (i in 0 until n) {
        val x = r.left + (sw + gap) * i
        val box = RectF(x, r.top, x + sw, r.bottom)
        val part = (p.done - i).coerceIn(0f, 1f)
        if (part < 1f) rect(box, c.track, rad)
        if (part >= 1f) rect(box, c.accent, rad)
        else if (part > 0f) clipped(Path().apply { addRect(x, r.top, x + sw * part, r.bottom, Path.Direction.CW) }) { rect(box, c.accent, rad) }
    }
}

private fun Scene.segments(ps: List<Period>, r: RectF) {
    val n = ps.size
    val rowH = min(r.height() / n, 76f)
    val top = r.centerY() - rowH * n / 2
    val ls = if (rowH >= 54) 14.5f else 13f
    val cap = digitH(ls, 600, Voice.Label)
    ps.forEachIndexed { i, p ->
        val sh = (rowH - cap - 8 - 11).coerceIn(6f, 24f)
        val y = top + rowH * i + (rowH - (cap + 8 + sh)) / 2
        val pw = percentWidth(p.frac, ls + 1, 600)
        val label = if (measure(p.label, ls, 600) <= r.width() - pw - 8) p.label else p.short
        val lw = text(label, r.left, y + cap, ls, c.text, weight = 600, maxW = r.width() - pw - 8)
        val room = r.width() - lw - pw - 22
        if (room >= measure(p.left, 12f)) text(p.left, r.left + lw + 9, y + cap, 12f, c.dim)
        percent(r.right, y + cap / 2, p.frac, ls + 1, c.text, Align.End, 600)
        pieces(p, RectF(r.left, y + cap + 8, r.right, y + cap + 8 + sh))
    }
}

// ---- small and single ---------------------------------------------------------------------------------------

/** Only one period chosen: the number is the hero and the gauge runs along the bottom. */
private fun Scene.solo(p: Period) {
    val a = area
    val gh = if (style == "segments") (h * 0.13f).coerceIn(14f, 30f) else (h * 0.11f).coerceIn(12f, 24f)
    val ns = min(fit("100", a.width() * 0.62f, 1e6f, 700), (a.height() - gh - 46) * 1.25f).coerceAtMost(150f)
    val dh = digitH(ns, 700)
    text(p.label, a.left + 1, a.top + 12, 14.5f, c.dim, weight = 600, maxW = a.width())
    val mid = a.top + 22 + (a.bottom - gh - 12 - a.top - 22) / 2
    val nw = percent(a.left - ns * 0.03f, mid, p.frac, ns, c.text)
    if (a.width() - nw - 14 >= measure(p.left, 13f)) text(p.left, a.right, mid + dh / 2, 13f, c.dim, Align.End)
    val bar = RectF(a.left, a.bottom - gh, a.right, a.bottom)
    if (style == "segments") pieces(p, bar) else thinBar(p, bar)
}

/** A short strip: as many periods side by side as have room. */
private fun Scene.strip(ps: List<Period>) {
    val a = area
    val gap = 12f
    val cols = min(ps.size, max(1, ((a.width() + gap) / (if (style == "rings") 80f else 74f)).toInt()))
    val cw = (a.width() - gap * (cols - 1)) / cols
    for (i in 0 until cols) {
        val p = ps[i]
        val x = a.left + (cw + gap) * i
        if (style == "rings") {
            val dia = min(min(a.height(), 46f), cw - 40)
            gauge(x + dia / 2, cy, dia, p.frac)
            val tx = x + dia + 7
            percent(tx, cy - 8.5f, p.frac, if (cw - dia - 7 >= 44) 17f else 14.5f, c.text)
            textMid(p.short, tx, cy + 10.5f, 12f, c.dim, maxW = x + cw - tx)
            if (cols == 1 && x + cw - tx - 70 >= measure(p.left, 12.5f)) textMid(p.left, x + cw, cy, 12.5f, c.dim, Align.End)
        } else {
            val ns = min(26f, (a.height() - 34) * 1.15f).coerceAtLeast(16f)
            val dh = digitH(ns, 700)
            val gh = if (style == "segments") 9f else 6f
            val label = a.height() >= dh + gh + 30
            val block = dh + (if (label) 17f else 0f) + 9 + gh
            val top = cy - block / 2
            val nw = percent(x - ns * 0.03f, top + dh / 2, p.frac, ns, c.text)
            if (label) {
                text(p.short, x + 1, top + dh + 16, 12f, c.dim, maxW = cw)
                if (cols == 1 && cw - nw - 12 >= measure(p.left, 12f)) text(p.left, x + cw, top + dh, 12f, c.dim, Align.End)
            }
            val bar = RectF(x, top + block - gh, x + cw, top + block)
            if (style == "segments" && cw / p.segs >= 2.4f) pieces(p, bar) else thinBar(p, bar)
        }
    }
}

/** One column wide: the periods stacked, each a number, its name and a thin bar, so none goes unlabelled. */
private fun Scene.column(ps: List<Period>) {
    val a = area
    val n = min(ps.size, max(1, (a.height() / 56f).toInt()))
    val rowH = min(a.height() / n, 76f)
    val top0 = a.centerY() - rowH * n / 2
    val ns = 19f
    val dh = digitH(ns, 700)
    val gh = if (style == "segments") 8f else 5f
    val block = dh + 15f + 8 + gh
    for (i in 0 until n) {
        val p = ps[i]
        val top = top0 + rowH * i + (rowH - block) / 2
        percent(a.left - ns * 0.03f, top + dh / 2, p.frac, ns, c.text)
        text(p.short, a.left + 0.5f, top + dh + 14.5f, 11.5f, c.dim, maxW = a.width())
        val bar = RectF(a.left, top + block - gh, a.right, top + block)
        if (style == "segments" && a.width() / p.segs >= 2.4f) pieces(p, bar) else thinBar(p, bar)
    }
}

/** One cell: the first period only. */
private fun Scene.cell(p: Period) {
    val a = area
    if (style == "rings") {
        val inside = min(a.width(), a.height() - 20) >= 46
        val dia = if (inside) min(a.width(), a.height() - 20) else min(a.width(), a.height() - 22).coerceAtLeast(18f)
        val under = h >= 70
        val block = dia + if (under) 18f else 0f
        val top = cy - block / 2
        gauge(cx, top + dia / 2, dia, p.frac)
        if (inside) percent(cx, top + dia / 2, p.frac, dia * 0.27f, c.text, Align.Center)
        if (under) {
            if (inside) text(p.short, cx, top + block, 11.5f, c.dim, Align.Center, maxW = a.width())
            else percent(cx, top + block - 4.5f, p.frac, 13.5f, c.text, Align.Center)
        }
        return
    }
    val ns = min(fit("100", a.width() * 0.74f, 1e6f, 700), h * 0.3f)
    val dh = digitH(ns, 700)
    val label = h >= 80
    val gh = if (style == "segments") 8f else 6f
    val block = dh + (if (label) 17f else 0f) + 9 + gh
    val top = cy - block / 2
    percent(cx, top + dh / 2, p.frac, ns, c.text, Align.Center)
    if (label) text(p.short, cx, top + dh + 16, 11.5f, c.dim, Align.Center, maxW = a.width())
    val bar = RectF(a.left, top + block - gh, a.right, top + block)
    if (style == "segments" && a.width() / p.segs >= 2.4f) pieces(p, bar) else thinBar(p, bar)
}
