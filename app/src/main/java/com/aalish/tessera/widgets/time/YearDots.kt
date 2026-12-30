package com.aalish.tessera.widgets.time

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
import kotlin.math.min

/** The year as a field of days. The grid is solved for the widget's own shape, so it fills any size. */
val yearDotsSpec = WidgetSpec(
    id = "year_dots", name = "Year in dots", category = Category.Calendar,
    blurb = "Every day of the year as a dot: the ones behind you, today, and the ones still to come.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("dots", "Dots"), StyleSpec("months", "By month")),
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
    if (count.isNotEmpty() && h >= 130 && w >= 96) {
        // One quiet line under the field: the year, and the count.
        val ls = (s * 0.075f).coerceIn(12.5f, 18f)
        val cap = digitH(ls, 700, Voice.Label)
        val year = "${today.year}"
        if (measure(year, ls, 700) + measure(count, ls) + 10 <= a.width()) {
            text(year, a.left, a.bottom, ls, c.text, weight = 700)
            text(count, optical(a.right, ls, Align.End, 500, Voice.Label), a.bottom, ls, c.dim, Align.End)
        } else {
            text(count, a.left, a.bottom, fit(count, a.width() + 1, 1e6f, 500, Voice.Label).coerceAtMost(ls), c.text)
        }
        field.bottom = a.bottom - cap - ls * 0.95f
    } else if (count.isNotEmpty()) {
        field.set(when (cfg.opt("count", "left")) {
            "gone" -> counted(a, "${today.dayOfYear}", plural(today.dayOfYear, "day"))
            "percent" -> counted(a, "${today.dayOfYear * 100 / len}", "%")
            else -> counted(a, "$left", "left")
        })
    }
    if (style == "months") byMonth(field) else days(field)
}

/** Days when they can be told apart, weeks when they cannot. */
private fun Scene.days(r: RectF) {
    val today = d.today
    val len = today.lengthOfYear()
    val f = fieldIn(len, r, 7..80)
    if (min(f.dx, f.dy) >= 5.4f) { paint(f, today.dayOfYear - 1) { spent(it, today.dayOfYear - 1) }; return }
    val weeks = ceil(len / 7f).toInt()
    val now = (today.dayOfYear - 1) / 7
    paint(fieldIn(weeks, r), now) { spent(it, now) }
}

/** Twelve small fields under their names, spread so the outer ones meet the edges. Twelve plain marks when there is no room. */
private fun Scene.byMonth(r: RectF) {
    val today = d.today
    val ls = (s * 0.06f).coerceIn(11.5f, 15f)
    val head = digitH(ls, 500, Voice.Label) + ls * 0.55f
    var best: Field? = null
    var across = 0
    var top = 0f
    var lead = head
    // With names if the days stay big enough to count, else without.
    for (named in listOf(true, false)) for (cols in listOf(12, 6, 4, 3, 2)) {
        if (!named && top >= 4.2f && lead > 0f) continue
        val head = if (named) head else 0f
        val rows = 12 / cols
        val gx = (r.width() * 0.05f).coerceIn(8f, 18f)
        val gy = (r.height() * 0.06f).coerceIn(7f, 18f)
        val box = RectF(0f, 0f, (r.width() - gx * (cols - 1)) / cols, (r.height() - gy * (rows - 1)) / rows - head)
        if (box.height() < 10 || box.width() < 18) continue
        // Widths that would leave the 31st alone on a line are not offered.
        val f = fieldIn(31, box, listOf(7, 8, 11))
        if (min(f.dx, f.dy) > top) { top = min(f.dx, f.dy); best = f; across = cols; lead = head }
    }
    val f = best
    if (f == null || top < 4.2f) {
        paint(fieldIn(12, r, listOf(3, 4, 6, 12)), today.monthValue - 1) { spent(it, today.monthValue - 1) }
        return
    }
    val rows = 12 / across
    // One pitch for both directions, so every month is the same even cloth.
    val inRow = f.cols
    val lines = ceil(31f / inRow).toInt()
    val bw = f.dx * (inRow - 1) + f.size
    val bh = lead + f.dy * (lines - 1) + f.size
    val sx = if (across > 1) (r.width() - bw) / (across - 1) else 0f
    val sy = if (rows > 1) (r.height() - bh) / (rows - 1) else 0f
    for (m in 1..12) {
        val x = r.left + sx * ((m - 1) % across)
        val y = r.top + sy * ((m - 1) / across) + if (rows == 1) (r.height() - bh) / 2 else 0f
        val first = LocalDate.of(today.year, m, 1)
        val current = m == today.monthValue
        val name = first.month.getDisplayName(if (sx >= measure("Mar", ls, 600) + 5) TextStyle.SHORT else TextStyle.NARROW, Locale.getDefault()).trimEnd('.').take(3)
        if (lead > 0f) text(name, x, y + digitH(ls, 500, Voice.Label), ls, if (current) c.text else c.dim, weight = if (current) 700 else 500)
        val now = when { m < today.monthValue -> 99; current -> today.dayOfMonth - 1; else -> -1 }
        val half = f.size / 2
        val x0 = if (blocky) crisp(x) else x
        val y0 = if (blocky) crisp(y + lead) else y + lead
        paint(Field(first.lengthOfMonth(), inRow, x0 + half, y0 + half, f.dx, f.dy, f.size), now) { spent(it, now) }
    }
}
