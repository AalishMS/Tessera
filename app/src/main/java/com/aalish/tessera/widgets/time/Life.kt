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
import kotlin.math.min

/** A life drawn as a field of years or weeks: the ones lived, this one, and the ones still open. Facts only, no countdown. */
val lifeSpec = WidgetSpec(
    id = "life", name = "Life in weeks", category = Category.Personal,
    blurb = "A long life as a field of years, months or weeks, with the ones you have lived filled in.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("years", "Years"), StyleSpec("weeks", "Weeks or months")),
    options = listOf(
        OptionSpec.Date("birth", "Date of birth", LocalDate.now().minusYears(30).toString()),
        OptionSpec.Slider("years", "Years shown", 60, 110, 90, "years"),
    ),
    refresh = Refresh.Daily,
) {
    val l = life()
    // Thousands of specks are noise, so where weeks do not fit a mark stands for a month or a year, and the number says which.
    val per = if (style != "weeks") 1 else listOf(52 to 4.2f, 12 to 3.4f).firstOrNull { (n, least) -> fieldIn(l.span * n, roomFor(), 5..160).let { min(it.dx, it.dy) >= least } }?.first ?: 1
    val years = per == 1
    description = "${l.age} years, week ${"%,d".format(l.weeks + 1)}"
    whole(Action.Edit)
    val a = area
    val n = when (per) { 1 -> l.age; 12 -> l.months; else -> l.weeks }
    val big = "%,d".format(n)
    val unit = plural(n, when (per) { 1 -> "year"; 12 -> "month"; else -> "week" })
    val us = (s * 0.085f).coerceIn(12.5f, 18f)
    val field = RectF(a)
    val nudge = if (grainy) 0f else 0.03f
    when {
        w > h * 1.3f && w >= 150 -> {
            // The number at the left, standing as tall as it can; the field beside it.
            val size = fitInk(big, a.width() * if (years) 0.3f else 0.36f, a.height() * 0.62f)
            val dh = digitH(size, 700)
            text(big, a.left - size * nudge, a.top + dh, size, c.text, Align.Start, 700, Voice.Display)
            text(unit, a.left, a.bottom, us, c.dim)
            field.left = a.left + maxOf(ink(big, size), measure(unit, us)) + (w * 0.06f).coerceIn(12f, 28f)
        }
        h >= 120 && w >= 100 -> {
            val size = fitInk(big, min(a.width() * 0.6f, a.width() - measure(unit, us) - us * 0.7f), (h * 0.15f).coerceIn(22f, 56f))
            val dh = digitH(size, 700)
            val nw = ink(big, size)
            text(big, a.left - size * nudge, a.top + dh, size, c.text, Align.Start, 700, Voice.Display)
            text(unit, a.left + nw + us * 0.6f, a.top + dh, us, c.dim, maxW = a.width() - nw - us * 0.6f + 2)
            field.top = a.top + dh + (h * 0.07f).coerceIn(12f, 22f)
        }
        else -> field.set(counted(a, big, unit))
    }
    val marks = l.span * per
    val now = min(if (years) l.age else (l.frac * marks).toInt(), marks - 1)
    paint(if (years) fieldIn(marks, field) else fieldIn(marks, field, 5..160), now) { spent(it, now) }
}

/** About what the number leaves for the marks. */
private fun Scene.roomFor(): RectF = area.apply { if (w > h * 1.3f && w >= 150) left += width() * 0.42f else top += (h * 0.22f).coerceIn(20f, 78f) }

/** [frac] is the share of the span already lived. */
private class Life(val age: Int, val months: Int, val weeks: Int, val span: Int, val frac: Float)

private fun Scene.life(): Life {
    // A preview has no saved date: someone a little past thirty-one.
    val birth = cfg.options["birth"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isAfter(d.today) } ?: d.today.minusYears(31).minusDays(150)
    val span = cfg.num("years", 90).coerceIn(30, 130)
    val days = ChronoUnit.DAYS.between(birth, d.today)
    return Life(ChronoUnit.YEARS.between(birth, d.today).toInt(), ChronoUnit.MONTHS.between(birth, d.today).toInt(), (days / 7).toInt(), span, (days / (span * 365.25f)).coerceIn(0f, 1f))
}
