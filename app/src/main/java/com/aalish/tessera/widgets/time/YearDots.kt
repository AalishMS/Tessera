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
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The year as a field of days. The grid is solved for the widget's own shape, so it fills any size. */
val yearDotsSpec = WidgetSpec(
    id = "year_dots", name = "Year in dots", category = Category.Calendar,
    blurb = "Every day of the year as a dot: the ones behind you, today, and the ones still to come.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("dots", "Dots"), StyleSpec("months", "By month"), StyleSpec("bars", "Bars"), StyleSpec("squares", "Squares")),
    options = listOf(
        OptionSpec.Choice("count", "Count shown", listOf("left" to "Days left", "gone" to "Days gone", "percent" to "Percent", "none" to "Nothing"), "left"),
    ),
    refresh = Refresh.Daily,
) {
    val today = d.today
    val len = today.lengthOfYear()
    val left = len - today.dayOfYear
    val count = when (cfg.opt("count", "left")) {
        "gone" -> "Day ${today.dayOfYear} of $len"
        "percent" -> "${today.dayOfYear * 100 / len}% gone"
        "none" -> ""
        else -> if (left == 0) "Last day" else "$left ${plural(left, "day")} left"
    }
    description = "${today.year}, day ${today.dayOfYear} of $len"
    whole(Action.CalendarAt(nowMs))
    val a = area
    val field = RectF(a)
    if (count.isNotEmpty() && h >= 96 && w >= 96) {
        // One quiet line under the field: the year, and the count.
        val base = a.bottom - 1
        val year = "${today.year}"
        val both = measure(year, 15f, 700, Voice.Display) + measure(count, 12.5f) + 12 <= a.width()
        if (both) {
            text(year, a.left, base, 15f, c.text, Align.Start, 700, Voice.Display)
            text(count, a.right, base, 12.5f, c.dim, Align.End)
        } else {
            text(count, a.left, base, 12.5f, c.dim, maxW = a.width())
        }
        field.bottom = a.bottom - 22
    }
    when (style) {
        "months" -> byMonth(field)
        "bars" -> monthBars(field)
        else -> days(field, square = style == "squares")
    }
}

/** Columns that give [n] marks the largest cell in [r], leaning towards a full last row. */
internal fun solve(n: Int, r: RectF): Int {
    var best = 1
    var score = 0f
    for (cols in 1..n) {
        val rows = ceil(n / cols.toFloat()).toInt()
        val cell = min(r.width() / cols, r.height() / rows)
        val sc = cell * (1f - 0.12f * (cols * rows - n) / cols)
        if (sc > score) { score = sc; best = cols }
    }
    return best
}

internal fun cellOf(n: Int, cols: Int, r: RectF): Float = min(r.width() / cols, r.height() / ceil(n / cols.toFloat()).toInt())

/**
 * Draws [n] marks in [r]. Mark [now] is today's; those before it are spent. The lattice is stretched a little
 * so its outer marks touch the edges of [r], which keeps it aligned with the text around it.
 */
internal fun Scene.lattice(n: Int, now: Int, cols: Int, r: RectF, square: Boolean, centre: Boolean, pitch: Float = cellOf(n, cols, r), stretch: Float = 1.3f) {
    val rows = ceil(n / cols.toFloat()).toInt()
    val half = pitch * if (square) 0.4f else 0.34f
    val stepX = if (cols > 1) min((r.width() - half * 2) / (cols - 1), pitch * stretch) else 0f
    val stepY = if (rows > 1) min((r.height() - half * 2) / (rows - 1), pitch * stretch) else 0f
    val x0 = if (centre) r.centerX() - stepX * (cols - 1) / 2 else r.left + half
    val y0 = if (centre) r.centerY() - stepY * (rows - 1) / 2 else r.top + half
    for (i in 0 until n) {
        val x = x0 + stepX * (i % cols)
        val y = y0 + stepY * (i / cols)
        val color = when { i < now -> c.text; i == now -> c.accent; else -> c.track }
        if (square) {
            val k = if (i == now) min(half * 1.12f, pitch * 0.48f) else half
            rect(RectF(x - k, y - k, x + k, y + k), color, k * 0.5f)
        } else {
            circle(x, y, if (i == now) min(half * 1.3f, pitch * 0.48f) else half, color)
        }
    }
}

/** Days when they can be told apart, weeks when they cannot, months when the widget is tiny. */
private fun Scene.days(r: RectF, square: Boolean) {
    val today = d.today
    val len = today.lengthOfYear()
    val weeks = ceil(len / 7f).toInt()
    val (n, now) = when {
        cellOf(len, solve(len, r), r) >= 5.6f -> len to today.dayOfYear - 1
        cellOf(weeks, solve(weeks, r), r) >= 5f -> weeks to (today.dayOfYear - 1) / 7
        else -> 12 to today.monthValue - 1
    }
    lattice(n, now, solve(n, r), r, square, centre = true)
}

/** Twelve small fields, each under its month, spread so the outer ones meet the edges. */
private fun Scene.byMonth(r: RectF) {
    val today = d.today
    val lh = 16f
    var score = 0f
    var pitch = 0f
    var across = 4
    var inner = 7
    for (cols in listOf(12, 6, 4, 3, 2)) {
        val rows = 12 / cols
        val box = RectF(0f, 0f, (r.width() - 8f * (cols - 1)) / cols, (r.height() - 7f * (rows - 1)) / rows - lh)
        if (box.height() <= 4 || box.width() <= 4) continue
        // A month reads as a month when it is about a week wide; thin ribbons of days do not.
        for (k in 4..11) {
            val cell = cellOf(31, k, box)
            val sc = cell * when (k) { 7, 8 -> 1f; 5, 6, 9, 10 -> 0.9f; else -> 0.8f }
            if (sc > score) { score = sc; pitch = cell; across = cols; inner = k }
        }
    }
    if (pitch < 3.4f) {
        days(r, square = false)
        return
    }
    val rows = 12 / across
    val half = pitch * 0.34f
    val bw = pitch * (inner - 1) + half * 2
    val bh = lh + pitch * (ceil(31f / inner).toInt() - 1) + half * 2
    val stepX = if (across > 1) (r.width() - bw) / (across - 1) else 0f
    val stepY = if (rows > 1) min((r.height() - bh) / (rows - 1), bh + 28f) else 0f
    val x0 = if (across > 1) r.left else r.centerX() - bw / 2
    val y0 = r.top + (r.height() - bh - stepY * (rows - 1)) / 2
    val long = bw >= 26 && stepX >= 30
    for (m in 1..12) {
        val x = x0 + stepX * ((m - 1) % across)
        val y = y0 + stepY * ((m - 1) / across)
        val first = LocalDate.of(today.year, m, 1)
        val name = first.month.getDisplayName(if (long) TextStyle.SHORT else TextStyle.NARROW, Locale.getDefault()).trimEnd('.')
        val current = m == today.monthValue
        text(name, x + 0.5f, y + 9.5f, 11.5f, if (current) c.accent else c.dim, weight = if (current) 700 else 500)
        val now = when { m < today.monthValue -> 99; current -> today.dayOfMonth - 1; else -> -1 }
        lattice(first.lengthOfMonth(), now, inner, RectF(x, y + lh, x + bw, y + bh), square = false, centre = false, pitch = pitch, stretch = 1f)
    }
}

/** Twelve bars, one a month: full, filling, or still empty. */
private fun Scene.monthBars(r: RectF) {
    val today = d.today
    val frac = (today.dayOfMonth - 0.5f) / today.lengthOfMonth()
    fun name(m: Int, style: TextStyle) = LocalDate.of(today.year, m, 1).month.getDisplayName(style, Locale.getDefault()).trimEnd('.')
    if (r.width() >= r.height() * 0.8f) {
        // Every month's initial when they have room; otherwise only the name of the month under way.
        val label = r.height() >= 60 && r.width() / 12 >= 13f
        val only = !label && r.height() >= 60 && r.width() >= 80
        val lh = if (label || only) 17f else 0f
        val gap = (r.width() / 12 * 0.3f).coerceIn(2f, 10f)
        val bw = (r.width() - gap * 11) / 12
        val rad = min(bw / 2, 10f)
        for (m in 1..12) {
            val x = r.left + (bw + gap) * (m - 1)
            val box = RectF(x, r.top, x + bw, r.bottom - lh)
            when {
                m < today.monthValue -> rect(box, c.text, rad)
                m > today.monthValue -> rect(box, c.track, rad)
                else -> {
                    rect(box, c.track, rad)
                    clipped(Path().apply { addRect(box.left, box.bottom - max(box.height() * frac, min(bw, box.height())), box.right, box.bottom, Path.Direction.CW) }) { rect(box, c.accent, rad) }
                }
            }
            if (label) text(name(m, TextStyle.NARROW), x + bw / 2, r.bottom - 1, 11.5f, if (m == today.monthValue) c.accent else c.dim, Align.Center, if (m == today.monthValue) 700 else 500)
            if (only && m == today.monthValue) {
                val t = name(m, TextStyle.SHORT)
                val tw = measure(t, 11.5f, 700)
                text(t, (x + bw / 2 - tw / 2).coerceIn(r.left, r.right - tw), r.bottom - 1, 11.5f, c.accent, weight = 700)
            }
        }
    } else {
        val pitch = r.height() / 12
        val label = pitch >= 12.5f
        val long = r.width() >= 120
        val lw = if (!label) 0f else if (long) 34f else 16f
        val bh = (pitch * 0.7f).coerceAtMost(18f)
        for (m in 1..12) {
            val mid = r.top + pitch * (m - 0.5f)
            val box = RectF(r.left + lw, mid - bh / 2, r.right, mid + bh / 2)
            when {
                m < today.monthValue -> rect(box, c.text, bh / 2)
                m > today.monthValue -> rect(box, c.track, bh / 2)
                else -> {
                    rect(box, c.track, bh / 2)
                    rect(RectF(box.left, box.top, box.left + max(box.width() * frac, bh), box.bottom), c.accent, bh / 2)
                }
            }
            if (label) textMid(name(m, if (long) TextStyle.SHORT else TextStyle.NARROW), r.left, mid, 11.5f, if (m == today.monthValue) c.accent else c.dim, weight = if (m == today.monthValue) 700 else 500)
        }
    }
}
