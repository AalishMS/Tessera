package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min

/** Today's date. All of it is clock text, so it turns over by itself at midnight. */
val dateSpec = WidgetSpec(
    id = "date", name = "Date", category = Category.Calendar,
    blurb = "Today, from a tear-off calendar page to one quiet line.",
    cols = 2, rows = 2,
    styles = listOf(
        StyleSpec("page", "Calendar page"), StyleSpec("numeral", "Numeral"), StyleSpec("weekday", "Weekday"),
        StyleSpec("split", "Split"), StyleSpec("ring", "Month ring"), StyleSpec("line", "One line"),
    ),
    refresh = Refresh.Daily,
) {
    description = format("EEEE d MMMM")
    whole(Action.CalendarAt(nowMs))
    val across = w > h * 1.3f
    when {
        w < 76 || h < 60 || (s < 84 && !across) -> dateMini()
        style == "numeral" -> numeral(across)
        style == "weekday" -> weekdayLed(across)
        style == "split" -> split(across)
        style == "ring" -> monthRing(across)
        style == "line" -> oneLine(across)
        else -> page(across)
    }
}

/** Weekday, number, month: a whole date in one launcher cell. */
internal fun Scene.dateMini() {
    val a = area
    val ls = 11.5f
    val cap = digitH(ls, 600, Voice.Label)
    val labels = a.height() >= 62
    val size = fitClock("d", a.width(), a.height() - if (labels) (cap + ls * 0.75f) * 2 else 0f, 700)
    val dh = digitH(size, 700)
    val block = dh + if (labels) (cap + ls * 0.75f) * 2 else 0f
    val top = cy - block / 2
    if (labels) clock("EEE", "EEE", cx, top + cap, ls, c.accent, Align.Center, 600, Voice.Label)
    clock("d", "d", cx, top + (if (labels) cap + ls * 0.75f else 0f) + dh, size, c.text, Align.Center, 700)
    if (labels) clock("MMM", "MMM", cx, top + block, ls, c.dim, Align.Center, 500, Voice.Label)
}

/**
 * Weekday over month and year, for the open side of a wide layout. [mid] is the middle of the two lines.
 * Words are abbreviated before they are shrunk, and left out when even that would not be readable.
 */
private fun Scene.words(x: Float, mid: Float, maxW: Float, align: Align = Align.Start, first: Int = c.text) {
    val big = (h * 0.16f).coerceIn(16f, 34f)
    val v = if (big >= 26f) Voice.Display else Voice.Label
    val p1 = if (fitClock("EEEE", maxW, 1e6f, 600, v) >= 13.5f) "EEEE" else "EEE"
    val s1 = clockSize(p1, maxW, big, 600, v)
    if (s1 < 11f) return
    val p2 = listOf("MMMM yyyy", "MMMM", "MMM").first { it == "MMM" || fitClock(it, maxW, 1e6f, 500, Voice.Label) >= 12.5f }
    val s2 = clockSize(p2, maxW, (h * 0.085f).coerceIn(12.5f, 18f), 500, Voice.Label)
    val c1 = digitH(s1, 600, v)
    val c2 = digitH(s2, 500, Voice.Label)
    val top = mid - (c1 + s2 * 0.78f + c2) / 2
    clock(p1, p1, x, top + c1, s1, first, align, 600, v)
    if (s2 >= 11f) clock(p2, p2, x, top + c1 + s2 * 0.78f + c2, s2, c.dim, align, 500, Voice.Label)
}

/** A tear-off page: the month on a coloured header, the day beneath. */
private fun Scene.page(across: Boolean) {
    val a = area
    if (across) {
        // The page becomes a leaf at the left, with the words beside it.
        val leaf = RectF(a.left, a.top, a.left + min(a.height() * 1.05f, a.width() * 0.4f), a.bottom)
        val rad = innerRadius()
        val band = (leaf.height() * 0.3f).coerceIn(20f, 34f)
        clipped(Shapes.squircle(leaf, rad)) {
            rect(leaf, c.tile)
            rect(RectF(leaf.left, leaf.top, leaf.right, leaf.top + band), c.accent)
        }
        clockMid("MMM", "MMM", leaf.centerX(), leaf.top + band / 2, clockSize("MMM", leaf.width() - 10, 13f, 600, Voice.Label), c.onAccent, Align.Center, 600, Voice.Label)
        val size = fitClock("d", leaf.width() * 0.74f, (leaf.height() - band) * 0.56f, 700)
        clockMid("d", "d", leaf.centerX(), leaf.top + band + (leaf.height() - band) / 2, size, c.text, Align.Center, 700)
        val x = leaf.right + (w * 0.05f).coerceIn(12f, 20f)
        if (a.right - x > 26) words(x, cy, a.right - x)
        return
    }
    val band = (h * 0.2f).coerceIn(28f, 46f)
    if (!bare) clipped(panelPath()) { rect(RectF(0f, 0f, w, band), c.accent) }
    val ms = clockSize("MMMM", a.width(), (band * 0.4f).coerceIn(13f, 18f), 600, Voice.Label)
    clockMid("MMMM", "MMMM", cx, if (bare) a.top + band / 2 else band / 2 + 1, ms, if (bare) c.accent else c.onAccent, Align.Center, 600, Voice.Label)
    val ws = (s * 0.085f).coerceIn(12.5f, 16f)
    val foot = a.bottom
    val top = band + (h - band) * 0.08f
    val room = foot - ws * 1.7f - top
    val size = fitClock("d", a.width(), room * 0.86f, 700)
    clockMid("d", "d", cx, top + room / 2, size, c.text, Align.Center, 700)
    val p = if (clockWidth("EEEE", ws, 500, Voice.Label) <= a.width()) "EEEE" else "EEE"
    clock(p, p, cx, foot, ws, c.dim, Align.Center, 500, Voice.Label)
}

/** Nothing but the number, as large as the widget lets it be. */
private fun Scene.numeral(across: Boolean) {
    val a = area
    if (across) {
        val size = fitClock("d", a.width() * 0.5f, a.height() * 0.92f, 700)
        clockMid("d", "d", a.left - size * 0.04f, cy, size, c.text, Align.Start, 700)
        val x = a.left + clockWidth("d", size, 700) + 12
        if (a.right - x > 26) words(a.right, cy, a.right - x, Align.End, c.accent)
        return
    }
    val ls = (s * 0.09f).coerceIn(13f, 17f)
    val cap = digitH(ls, 600, Voice.Label)
    clock("EEE", "EEE", a.left + 1, a.top + cap, ls, c.accent, Align.Start, 600, Voice.Label)
    clock("MMM", "MMM", a.right - 1, a.top + cap, ls, c.dim, Align.End, 500, Voice.Label)
    // The number may run closer to the edges than the labels do.
    val size = fitClock("d", w - min(pad, 10f) * 2, a.height() - cap - ls * 0.9f, 700)
    clock("d", "d", cx, a.bottom, size, c.text, Align.Center, 700)
}

/** The day's name leads; the date follows quietly. */
private fun Scene.weekdayLed(across: Boolean) {
    val a = area
    if (across) {
        val ds = (h * 0.11f).coerceIn(13f, 22f)
        val cap = digitH(ds, 500, Voice.Label)
        val size = fitClock("EEEE", a.width(), a.height() - cap - ds * 1.1f, 700)
        val dh = digitH(size, 700)
        val top = cy - (dh + ds * 1.0f + cap) / 2
        clock("EEEE", "EEEE", a.left - size * 0.03f, top + dh, size, c.accent, Align.Start, 700)
        clock("d MMMM", "d MMMM", a.left + 1, top + dh + ds * 1.0f + cap, ds, c.text, Align.Start, 500, Voice.Label)
        return
    }
    val size = fitClock("EEE", a.width(), a.height() * 0.34f, 700)
    val dh = digitH(size, 700)
    clock("EEE", "EEE", a.left - size * 0.03f, a.top + dh + 2, size, c.accent, Align.Start, 700)
    // The date sits on the floor of the widget, the number carrying more weight than the month.
    val ns = fitClock("d", a.width() * 0.5f, min(a.height() * 0.2f, dh * 0.8f), 600)
    val room = a.width() - clockWidth("d", ns, 600) - 8
    val pm = if (fitClock("MMMM", room, 1e6f, 500, Voice.Label) >= 12.5f) "MMMM" else "MMM"
    val ms = clockSize(pm, room, (ns * 0.5f).coerceIn(12.5f, 22f), 500, Voice.Label)
    clock("d", "d", a.left - ns * 0.03f, a.bottom, ns, c.text, Align.Start, 600)
    clock(pm, pm, a.left + clockWidth("d", ns, 600) + 7, a.bottom, ms, c.dim, Align.Start, 500, Voice.Label)
}

/** Two halves: the number on a block of colour, the words on the panel. */
private fun Scene.split(across: Boolean) {
    val a = area
    if (across) {
        val bw = min(h * 1.02f, w * 0.42f)
        val block = if (bare) RectF(a.left, a.top, a.left + bw, a.bottom) else RectF(0f, 0f, bw, h)
        if (bare) tile(block, c.accent) else clipped(panelPath()) { rect(block, c.accent) }
        clockMid("d", "d", block.centerX(), cy, fitClock("d", block.width() * 0.66f, block.height() * 0.46f, 700), c.onAccent, Align.Center, 700)
        val x = block.right + (w * 0.05f).coerceIn(12f, 20f)
        if (a.right - x > 26) words(x, cy, a.right - x)
        return
    }
    val bh = h * 0.56f
    val block = if (bare) RectF(a.left, a.top, a.right, bh) else RectF(0f, 0f, w, bh)
    if (bare) tile(block, c.accent) else clipped(panelPath()) { rect(block, c.accent) }
    clockMid("d", "d", cx, block.centerY() + (if (bare) 0f else pad * 0.15f), fitClock("d", a.width() * 0.8f, block.height() * 0.5f, 700), c.onAccent, Align.Center, 700)
    val s1 = clockSize("MMMM", a.width(), (s * 0.11f).coerceIn(14f, 22f), 600, Voice.Label)
    val s2 = clockSize("EEEE", a.width(), (s * 0.085f).coerceIn(12.5f, 16f), 500, Voice.Label)
    val c1 = digitH(s1, 600, Voice.Label)
    val c2 = digitH(s2, 500, Voice.Label)
    val top = bh + (a.bottom + pad * 0.3f - bh - (c1 + s2 * 0.8f + c2)) / 2
    clock("MMMM", "MMMM", cx, top + c1, s1, c.text, Align.Center, 600, Voice.Label)
    clock("EEEE", "EEEE", cx, top + c1 + s2 * 0.8f + c2, s2, c.dim, Align.Center, 500, Voice.Label)
}

/** The number inside a ring that fills as the month goes by. */
private fun Scene.monthRing(across: Boolean) {
    val a = area
    val done = d.today.dayOfMonth / d.today.lengthOfMonth().toFloat()
    val ls = (s * 0.085f).coerceIn(12.5f, 16f)
    val dia = if (across) min(a.height(), a.width() * 0.45f) else min(a.width(), a.height() - ls * 2.1f)
    val r = dia / 2
    val x = if (across) a.left + r else cx
    val y = if (across) cy else a.top + (a.height() - ls * 2.1f - dia) / 2 + r
    val sw = (dia * 0.085f).coerceIn(4f, 13f)
    ring(x, y, r - sw / 2, sw, c.track)
    arc(x, y, r - sw / 2, 0f, 360f * done, sw, c.accent)
    val inner = dia - sw * 2
    val month = inner >= 74
    val size = fitClock("d", inner * 0.62f, inner * (if (month) 0.34f else 0.4f), 700)
    val dh = digitH(size, 700)
    val ms = (inner * 0.13f).coerceIn(11f, 16f)
    val block = dh + if (month) ms * 1.25f else 0f
    clock("d", "d", x, y - block / 2 + dh, size, c.text, Align.Center, 700)
    if (month) clock("MMM", "MMM", x, y + block / 2, ms, c.dim, Align.Center, 500, Voice.Label)
    if (across) {
        val tx = a.left + dia + (w * 0.05f).coerceIn(12f, 20f)
        if (a.right - tx > 26) words(tx, cy, a.right - tx)
    } else {
        val p = if (clockWidth("EEEE", ls, 600, Voice.Label) <= a.width()) "EEEE" else "EEE"
        clock(p, p, cx, a.bottom, ls, c.text, Align.Center, 600, Voice.Label)
    }
}

/** The whole date on one line, with the day's name in colour. */
private fun Scene.oneLine(across: Boolean) {
    val a = area
    if (across && h < 112) {
        // Weekday and date share a baseline; the gap between them follows today's actual word.
        val full = clockSize("EEEE d MMMM", a.width(), min(a.height() * 0.5f, 40f), 600)
        val p1 = if (full >= 15f) "EEEE" else "EEE"
        val p2 = if (full >= 15f) "d MMMM" else "d MMM"
        val size = if (full >= 15f) full else clockSize("EEE d MMM", a.width(), min(a.height() * 0.5f, 40f), 600)
        val wd = format(p1)
        val total = measure("$wd ${format(p2)}", size, 600, Voice.Display)
        val left = cx - total / 2
        clockMid(p1, p1, left, cy, size, c.accent, Align.Start, 600)
        clockMid(p2, p2, left + measure("$wd ", size, 600, Voice.Display), cy, size, c.text, Align.Start, 600)
        return
    }
    val ls = (s * 0.1f).coerceIn(13f, 20f)
    val cap = digitH(ls, 600, Voice.Label)
    // Sized to today's own words: the face is redrawn every day, so a short month may stand larger.
    fun fill(p: String) = min(100f * a.width() / measure(format(p), 100f, 600, Voice.Display), a.height() * 0.5f)
    val p = if (fill("d MMMM") >= 22f) "d MMMM" else "d MMM"
    val size = min(fill(p), s * 0.36f)
    val dh = digitH(size, 600)
    val top = cy - (cap + ls * 0.9f + dh) / 2
    clock("EEEE", "EEEE", a.left + 1, top + cap, clockSize("EEEE", a.width(), ls, 600, Voice.Label), c.accent, Align.Start, 600, Voice.Label)
    clock(p, p, a.left - size * 0.03f, top + cap + ls * 0.9f + dh, size, c.text, Align.Start, 600)
}
