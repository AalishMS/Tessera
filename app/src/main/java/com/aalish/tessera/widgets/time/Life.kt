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
    blurb = "A long life as a field of years or weeks, with the ones you have lived filled in.",
    cols = 3, rows = 3,
    styles = listOf(StyleSpec("years", "Years"), StyleSpec("weeks", "Weeks")),
    options = listOf(
        OptionSpec.Date("birth", "Date of birth", LocalDate.now().minusYears(30).toString()),
        OptionSpec.Slider("years", "Years shown", 60, 110, 90, "years"),
    ),
    refresh = Refresh.Daily,
) {
    val l = life()
    val years = style != "weeks"
    description = "${l.age} years, week ${"%,d".format(l.weeks + 1)}"
    whole(Action.Edit)
    val a = area
    val big = if (years) "${l.age}" else "%,d".format(l.weeks)
    val unit = if (years) plural(l.age, "year") else plural(l.weeks, "week")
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
    }
    if (years) {
        val now = min(l.age, l.span - 1)
        paint(fieldIn(l.span, field), now) { spent(it, now) }
    } else weeks(l, field)
}

/** [frac] is the share of the span already lived. */
private class Life(val age: Int, val weeks: Int, val span: Int, val frac: Float)

private fun Scene.life(): Life {
    // A preview has no saved date: someone a little past thirty-one.
    val birth = cfg.options["birth"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isAfter(d.today) } ?: d.today.minusYears(31).minusDays(150)
    val span = cfg.num("years", 90).coerceIn(30, 130)
    val days = ChronoUnit.DAYS.between(birth, d.today)
    return Life(ChronoUnit.YEARS.between(birth, d.today).toInt(), (days / 7).toInt(), span, (days / (span * 365.25f)).coerceIn(0f, 1f))
}

/** Thousands of specks are noise, so a mark stands for one week, four, a quarter or half a year: the finest that still reads as a mark. */
private fun Scene.weeks(l: Life, r: RectF) {
    var f: Field? = null
    for (per in listOf(52, 13, 4, 2)) {
        f = fieldIn(l.span * per, r, 5..160)
        if (min(f.dx, f.dy) >= 4.8f) break
    }
    f ?: return
    val now = min((l.frac * f.n).toInt(), f.n - 1)
    paint(f, now) { spent(it, now) }
}
