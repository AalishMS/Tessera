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
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.min

/** A life drawn as a field of weeks: the ones lived, this one, and the ones still open. Facts only, no countdown. */
val lifeSpec = WidgetSpec(
    id = "life", name = "Life in weeks", category = Category.Personal,
    blurb = "Every week of a long life as a dot, with the ones you have lived filled in.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("weeks", "Weeks"), StyleSpec("decades", "By decade"), StyleSpec("years", "Years")),
    options = listOf(
        OptionSpec.Date("birth", "Date of birth", LocalDate.now().minusYears(30).toString()),
        OptionSpec.Slider("years", "Years shown", 60, 110, 90, "years"),
    ),
    refresh = Refresh.Daily,
) {
    val l = life()
    description = "${l.age} years, week ${"%,d".format(l.weeks + 1)}"
    whole(Action.Edit)
    val a = area
    val field = RectF(a)
    var said: (String) -> Unit = {}
    if (h >= 120 && w >= 100) {
        // The age is the one thing to read; the field is the thing to look at.
        val hs = (s * 0.125f).coerceIn(20f, 34f)
        val dh = digitH(hs, 700)
        val nw = text("${l.age}", a.left - hs * 0.03f, a.top + dh, hs, c.text, Align.Start, 700, Voice.Display)
        val yw = text(plural(l.age, "year"), a.left + nw + 6, a.top + dh, 13.5f, c.dim, weight = 500)
        said = { t -> if (a.width() - nw - yw - 22 >= measure(t, 12.5f)) text(t, a.right, a.top + dh, 12.5f, c.dim, Align.End) }
        field.top = a.top + dh + 13
    }
    when (if (style == "decades" && field.top == a.top) "weeks" else style) {
        "years" -> { years(l, field); said("${"%,d".format(l.weeks)} weeks") }
        "decades" -> said(decades(l, field))
        else -> said(weeks(l, field))
    }
}

/** [frac] is the share of the span already lived. */
private class Life(val age: Int, val weeks: Int, val months: Int, val span: Int, val frac: Float)

private fun Scene.life(): Life {
    // A preview has no saved date: someone a little past thirty-one.
    val birth = cfg.options["birth"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isAfter(d.today) } ?: d.today.minusYears(31).minusDays(150)
    val span = cfg.num("years", 90).coerceIn(30, 130)
    val days = ChronoUnit.DAYS.between(birth, d.today)
    return Life(
        ChronoUnit.YEARS.between(birth, d.today).toInt(), (days / 7).toInt(), ChronoUnit.MONTHS.between(birth, d.today).toInt(),
        span, (days / (span * 365.25f)).coerceIn(0f, 1f),
    )
}

/** The finest grain that can still be seen in [r]: weeks, then months, then years. Returns marks per year. */
private fun Scene.grain(years: Int, r: RectF): Int = when {
    cellOf(years * 52, solve(years * 52, r), r) >= 3.1f -> 52
    cellOf(years * 12, solve(years * 12, r), r) >= 3.4f -> 12
    else -> 1
}

private fun said(l: Life, per: Int): String = when (per) {
    52 -> "${"%,d".format(l.weeks)} weeks"
    12 -> "${"%,d".format(l.months)} months"
    else -> ""
}

/** One unbroken field, solved for the widget's shape. */
private fun Scene.weeks(l: Life, r: RectF): String {
    val per = grain(l.span, r)
    val n = l.span * per
    lattice(n, min((l.frac * n).toInt(), n - 1), solve(n, r), r, square = false, centre = true)
    return said(l, per)
}

/** A band for each decade, with the age it starts at, so the field can be read as well as seen. */
private fun Scene.decades(l: Life, r: RectF): String {
    val bands = ceil(l.span / 10f).toInt()
    val lw = if (r.width() >= 120) 20f else 0f
    val gap = (r.height() / bands * 0.16f).coerceIn(2.5f, 9f)
    val bh = (r.height() - gap * (bands - 1)) / bands
    val box = RectF(0f, 0f, r.width() - lw, bh)
    val per = grain(10, box)
    val cols = solve(10 * per, box)
    val pitch = cellOf(10 * per, cols, box)
    val now = (l.frac * l.span * per).toInt()
    for (b in 0 until bands) {
        val top = r.top + (bh + gap) * b
        val n = min(10, l.span - b * 10) * per
        if (lw > 0 && bh >= 11) textMid("${b * 10}", r.left, top + bh / 2, 11f, c.dim, weight = 500)
        lattice(n, (now - b * 10 * per).coerceIn(-1, n), cols, RectF(r.left + lw, top, r.right, top + bh), square = false, centre = false, pitch = pitch, stretch = 1.4f)
    }
    return said(l, per)
}

/** One large dot a year, in rows that are multiples of ten. */
private fun Scene.years(l: Life, r: RectF) {
    var cols = 10
    var best = 0f
    for (k in listOf(5, 10, 15, 20, 30, 45)) {
        val cell = cellOf(l.span, k, r)
        if (cell > best) { best = cell; cols = k }
    }
    lattice(l.span, min(l.age, l.span - 1), cols, r, square = false, centre = true)
}
