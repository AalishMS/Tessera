package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

/** Today's date. All of it is clock text, so it turns over by itself at midnight. */
val dateSpec = WidgetSpec(
    id = "date", name = "Date", category = Category.Calendar,
    blurb = "Today as one huge number, as the name of the day, or as a page off the calendar.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("numeral", "Numeral"), StyleSpec("weekday", "Weekday"), StyleSpec("page", "Calendar page")),
    refresh = Refresh.Daily,
) {
    description = format("EEEE d MMMM")
    whole(Action.CalendarAt(nowMs))
    val across = w > h * 1.3f
    when {
        style == "weekday" -> weekdayLed(across)
        style == "page" && min(w, h) >= (if (grainy) 100 else 56) -> page(across)
        style == "page" && across && h >= 74 -> page(true)
        else -> numeral(across)
    }
}

/** A whole date in one launcher cell. */
internal fun Scene.dateMini() = numeral(w > h * 1.3f)

/**
 * Weekday over month for the side of a wide layout, standing on [base]. Words are abbreviated before they are shrunk,
 * and left out when even that would not be readable. Returns the top of the first.
 */
private fun Scene.words(x: Float, base: Float, maxW: Float, align: Align, below: String = "MMMM"): Float {
    val big = (h * 0.15f).coerceIn(16f, 30f)
    val v = if (big >= 24f) Voice.Display else Voice.Label
    val p1 = if (fitClock("EEEE", maxW, 1e6f, 600, v) >= 14f) "EEEE" else "EEE"
    val s1 = clockSize(p1, maxW, big, 600, v)
    if (s1 < 11f) return base
    val p2 = if (below != "MMMM" || fitClock("MMMM", maxW, 1e6f, 500, Voice.Label) >= 13f) below else "MMM"
    val s2 = clockSize(p2, maxW, (h * 0.1f).coerceIn(13f, 20f), 500, Voice.Label)
    clock(p2, p2, optical(x, s2, align, 500, Voice.Label), base, s2, c.dim, align, 500, Voice.Label)
    val y = base - digitH(s2, 500, Voice.Label) - s1 * 0.62f
    clock(p1, p1, optical(x, s1, align, 600, v), y, s1, c.text, align, 600, v)
    return y - digitH(s1, 600, v)
}

/** Nothing but the number, as large as the widget lets it be, the day's name, and one spot of colour. */
private fun Scene.numeral(across: Boolean) {
    val a = area
    if (across) {
        val size = fitClockInk("d", a.width() * 0.62f, a.height())
        val dh = digitH(size, 700)
        val base = cy + dh / 2
        clock("d", "d", a.left - if (grainy) 0f else size * 0.04f, base, size, c.text, Align.Start, 700)
        val room = a.right - a.left - clockWidth("d", size, 700) - 8
        val top = words(a.right, base, room, Align.End)
        val k = spotSize(size)
        // Level with the top of the number, or higher when the words come up that far.
        spot(a.right - k / 2, min(base - dh + k / 2, top - k * 2f).coerceAtLeast(a.top + k / 2), k)
        return
    }
    val ls = (s * 0.1f).coerceIn(12f, 20f)
    val cap = digitH(ls, 600, Voice.Label)
    val named = a.height() >= 56
    val size = fitClockInk("d", a.width(), a.height() - if (named) cap + ls * 0.8f else 8f)
    val dh = digitH(size, 700)
    clock("d", "d", a.left - if (grainy) 0f else size * 0.04f, a.bottom, size, c.text, Align.Start, 700)
    val k = spotSize(size)
    if (named) {
        // In one cell the corner curve comes close, so the top line steps in from it.
        val inset = if (s < 100 && !blocky) 3f else 0f
        clock("EEE", "EEE", a.left + inset, a.top + cap, ls, c.text, Align.Start, 600, Voice.Label)
        // The month only when there is a clear line for it.
        if (a.height() - dh - cap * 2 - ls * 0.7f >= ls * 1.1f) clock("MMMM", "MMMM", a.left + inset, a.top + cap * 2 + ls * 0.7f, ls, c.dim, Align.Start, 500, Voice.Label)
    }
    spot(a.right - k / 2 - if (s < 100 && !blocky) 3f else 0f, a.top + if (named) max(cap, k) / 2 else k / 2, k)
}

/** The day's name leads, over the seven days of the week with today lit. */
private fun Scene.weekdayLed(across: Boolean) {
    val a = area
    val full = fitClockInk("EEEE", a.width(), a.height() * 0.62f)
    val p = if (across && digitH(full, 700) >= 25f) "EEEE" else "EEE"
    val dated = a.height() >= 56
    val ls = (s * 0.1f).coerceIn(12f, 20f)
    val cap = digitH(ls, 500, Voice.Label)
    val line = across && w >= 150
    val size = if (p == "EEEE") full else fitClockInk("EEE", a.width(), a.height() - (if (dated) cap else 0f) - (if (line) 14f else 26f))
    val dh = digitH(size, 700)
    clock(p, p, a.left - if (grainy) 0f else size * 0.03f, a.top + dh, size, c.text, Align.Start, 700)
    val day = (d.today.dayOfWeek.value - d.weekStart + 7) % 7
    val m = if (line) (h * 0.075f).coerceIn(7f, 12f) else (a.width() / 6.8f * 0.55f).coerceAtMost(12f)
    if (!line) {
        if (dated) {
            val pm = listOf("d MMMM", "d MMM").firstOrNull { clockWidth(it, ls, 500, Voice.Label) <= a.width() + 2 } ?: "d MMM"
            clock(pm, pm, a.left, a.bottom, clockSize(pm, a.width() + 2, ls, 500, Voice.Label), c.text, Align.Start, 500, Voice.Label)
        }
        markRow(7, a.left, a.right, a.bottom - (if (dated) cap + ls * 0.85f else 0f) - m / 2, m) { spent(it, day) }
        return
    }
    val span = min(m * 7 + m * 0.9f * 6, a.width() * 0.45f)
    val pm = if (clockWidth("d MMMM", ls, 500, Voice.Label) <= a.width() - span - 12) "d MMMM" else "d MMM"
    clock(pm, pm, a.left, a.bottom, ls, c.text, Align.Start, 500, Voice.Label)
    markRow(7, a.right - span, a.right, a.bottom - cap / 2, m) { spent(it, day) }
}

/** A tear-off page. On a grid the tear line is the month itself: one mark a day, today's in colour. */
private fun Scene.page(across: Boolean) {
    val a = area
    val today = d.today
    if (grainy) {
        val m = (a.width() / today.lengthOfMonth() * 0.62f).coerceIn(3f, 7f)
        fun month(y: Float) = markRow(today.lengthOfMonth(), a.left, a.right, y, m) { spent(it, today.dayOfMonth - 1) }
        if (across) {
            month(a.bottom - m / 2)
            val size = fitClockInk("d", a.width() * 0.55f, a.height() - m - (h * 0.075f).coerceAtLeast(9f))
            val base = a.top + digitH(size, 700)
            clock("d", "d", a.left, base, size, c.text, Align.Start, 700)
            words(a.right, base, a.width() - clockWidth("d", size, 700) - 8, Align.End)
            return
        }
        val ls = (s * 0.1f).coerceIn(12f, 20f)
        val cap = digitH(ls, 600, Voice.Label)
        clock("MMMM", "MMMM", optical(cx, ls, Align.Center, 600, Voice.Label), a.top + cap, ls, c.text, Align.Center, 600, Voice.Label)
        val tear = a.top + cap + ls * 0.8f + m / 2
        month(tear)
        val top = tear + m / 2
        val room = a.bottom - cap - top
        val size = fitClockInk("d", a.width() * 0.86f, room - ls * 1.6f)
        clock("d", "d", optical(cx, size, Align.Center), top + room / 2 + digitH(size, 700) / 2, size, c.text, Align.Center, 700)
        clock("EEEE", "EEEE", optical(cx, ls, Align.Center, 500, Voice.Label), a.bottom, clockSize("EEEE", a.width() + 2, ls, 500, Voice.Label), c.dim, Align.Center, 500, Voice.Label)
        return
    }
    if (across) {
        // The page becomes a leaf at the left, with the words beside it.
        val leaf = RectF(a.left, a.top, a.left + min(a.height() * 1.05f, a.width() * 0.44f), a.bottom)
        val band = (leaf.height() * 0.27f).coerceIn(20f, 40f)
        clipped(outline(leaf, innerRadius())) {
            rect(leaf, c.tile)
            rect(RectF(leaf.left, leaf.top, leaf.right, leaf.top + band), c.accent)
        }
        val ms = clockSize("MMM", leaf.width() - 10, (band * 0.5f).coerceIn(12.5f, 18f), 600, Voice.Label)
        clockMid("MMM", "MMM", leaf.centerX(), leaf.top + band / 2, ms, c.onAccent, Align.Center, 600, Voice.Label)
        val size = fitClock("d", leaf.width() * 0.76f, (leaf.height() - band) * 0.66f, 700)
        clockMid("d", "d", leaf.centerX(), leaf.top + band + (leaf.height() - band) / 2, size, c.text, Align.Center, 700)
        words(leaf.right + (w * 0.05f).coerceIn(12f, 20f), a.bottom - (h * 0.03f), a.right - leaf.right - (w * 0.05f).coerceIn(12f, 20f), Align.Start, "yyyy")
        return
    }
    val small = h < 120
    val band = (h * 0.2f).coerceIn(22f, 46f)
    if (!bare) clipped(panelPath()) { rect(RectF(0f, 0f, w, band), c.accent) }
    val pm = if (small) "MMM" else "MMMM"
    val ms = clockSize(pm, a.width(), (band * 0.42f).coerceIn(12f, 18f), 600, Voice.Label)
    clockMid(pm, pm, cx, if (bare) a.top + band / 2 else band / 2 + 1, ms, if (bare) c.accent else c.onAccent, Align.Center, 600, Voice.Label)
    if (small) {
        clockMid("d", "d", cx, (band + h) / 2, fitClock("d", a.width(), (h - band) * 0.62f, 700), c.text, Align.Center, 700)
        return
    }
    val ws = (s * 0.085f).coerceIn(12.5f, 16f)
    val top = band + (h - band) * 0.06f
    val room = a.bottom - ws * 1.7f - top
    clockMid("d", "d", cx, top + room / 2, fitClock("d", a.width(), room * 0.92f, 700), c.text, Align.Center, 700)
    val p = if (clockWidth("EEEE", ws, 500, Voice.Label) <= a.width()) "EEEE" else "EEE"
    clock(p, p, cx, a.bottom, ws, c.dim, Align.Center, 500, Voice.Label)
}
