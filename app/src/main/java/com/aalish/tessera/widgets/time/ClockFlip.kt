package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.mix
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

/**
 * Split-flap clock. The seam has to cut through the digits, which a native clock view cannot do, so the
 * digits are drawn from the snapshot and the widget is redrawn every minute.
 */
val clockFlipSpec = WidgetSpec(
    id = "clock_flip", name = "Flip clock", category = Category.Time,
    blurb = "Split-flap cards, as on a station departure board.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("pair", "Two cards"), StyleSpec("digits", "Four flaps"), StyleSpec("board", "Departure board")),
    refresh = Refresh.Minute,
) {
    description = format(hourPattern("HH:mm", "h:mm a"))
    whole(Action.Alarms)
    val hh = format(hourPattern("HH", "h")).padStart(2, ' ')
    val mm = format("mm")
    when {
        style == "digits" && w >= 100 -> fourFlaps(hh, mm)
        style == "board" && h >= 130 && w >= 110 -> board(hh, mm)
        else -> twoCards(area, hh, mm, true)
    }
}

/**
 * One flap card: two halves with a real gap between them and a hinge notch at each end, then [label] cut by
 * the same gap. [tag] is a small caption in the top left corner.
 */
private fun Scene.flap(r: RectF, label: String, weight: Int = 700, fill: Float = 0.6f, tag: String? = null) {
    val rad = min(r.width(), r.height()) * 0.15f
    // On a small flap the seam would strike the label out, so there it stays behind the text.
    val cutText = r.height() >= 56
    val seam = if (cutText) max(1.4f, r.height() * 0.014f) else 1f
    val notchW = max(2.5f, r.width() * 0.03f)
    val notchH = max(5f, r.height() * 0.085f)
    val mid = r.centerY()
    val card = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
    val cut = Path().apply {
        addRect(r.left, mid - seam / 2, r.right, mid + seam / 2, Path.Direction.CW)
        addRoundRect(RectF(r.left - 1, mid - notchH / 2, r.left + notchW, mid + notchH / 2), notchW / 2, notchW / 2, Path.Direction.CW)
        addRoundRect(RectF(r.right - notchW, mid - notchH / 2, r.right + 1, mid + notchH / 2), notchW / 2, notchW / 2, Path.Direction.CW)
    }
    card.op(cut, Path.Op.DIFFERENCE)
    // Small flaps hold labels, which decorative display fonts cannot carry.
    val voice = if (r.height() * fill < 20f) Voice.Label else Voice.Display
    val size = fit(label.replace(' ', '0').map { if (it.isDigit()) '0' else it }.joinToString(""), r.width() * 0.8f, r.height() * fill, weight, voice)
    clipped(card) {
        rect(RectF(r.left, r.top, r.right, mid), c.tile)
        // The lower flap catches a little more light, which is what makes the card read as two pieces.
        rect(RectF(r.left, mid, r.right, r.bottom), mix(c.tile, c.text, 0.05f))
        if (cutText) textMid(label.trim(), r.centerX(), mid, size, c.text, Align.Center, weight, voice)
        // AM or PM sits in the corner unless tall digits in a small card would run into it.
        val clash = tag != null && r.centerX() - measure(label.trim(), size, weight, voice) / 2 < r.left + rad * 0.7f + measure(tag, 11f, 600) + 3 &&
            mid - digitH(size, weight, voice) / 2 < r.top + rad * 0.5f + 14f
        if (tag != null && r.height() >= 70 && !clash) text(tag, r.left + rad * 0.7f, r.top + rad * 0.5f + 11f, 11f, c.dim, weight = 600)
    }
    if (!cutText) textMid(label.trim(), r.centerX(), mid, size, c.text, Align.Center, weight, voice)
}

/** Hours and minutes on a card each: side by side, or stacked when the space is taller than wide. */
private fun Scene.twoCards(a: RectF, hh: String, mm: String, tags: Boolean) {
    val tag = if (tags && !d.use24h) format("a") else null
    val gap = (min(a.width(), a.height()) * 0.06f).coerceIn(5f, 12f)
    if (a.height() > a.width() * 0.9f) {
        val ch = (a.height() - gap) / 2
        val cw = min(a.width(), ch * 2f)
        val l = a.centerX() - cw / 2
        flap(RectF(l, a.top, l + cw, a.top + ch), hh, tag = tag)
        flap(RectF(l, a.bottom - ch, l + cw, a.bottom), mm)
    } else {
        val cw = min((a.width() - gap) / 2, a.height() * 2.2f)
        val ch = min(a.height(), cw * 1.5f)
        val l = a.centerX() - cw - gap / 2
        val t = a.centerY() - ch / 2
        flap(RectF(l, t, l + cw, t + ch), hh, tag = tag)
        flap(RectF(l + cw + gap, t, l + cw * 2 + gap, t + ch), mm)
    }
}

/** A flap per digit: four in a row with the colon's gap in the middle, or two by two when narrow. */
private fun Scene.fourFlaps(hh: String, mm: String) {
    val a = area
    val digits = (hh + mm).map { it.toString() }
    val gap = (s * 0.035f).coerceIn(4f, 8f)
    if (a.height() > a.width() * 0.8f) {
        val cw = (a.width() - gap) / 2
        val ch = min((a.height() - gap * 2.2f) / 2, cw * 1.6f)
        val top = a.centerY() - ch - gap * 1.1f
        for (i in 0 until 4) {
            val l = a.left + (i % 2) * (cw + gap)
            val t = top + (i / 2) * (ch + gap * 2.2f)
            flap(RectF(l, t, l + cw, t + ch), digits[i], fill = 0.62f)
        }
        return
    }
    val colon = gap * 3.4f
    val cw = min((a.width() - gap * 2 - colon) / 4, a.height() * 0.78f)
    val ch = min(a.height(), cw * 1.7f)
    val total = cw * 4 + gap * 2 + colon
    var x = a.centerX() - total / 2
    val t = a.centerY() - ch / 2
    for (i in 0 until 4) {
        flap(RectF(x, t, x + cw, t + ch), digits[i], fill = 0.62f)
        x += cw + if (i == 1) colon else gap
        if (i == 1) {
            val dx = x - colon / 2
            val dr = max(1.8f, ch * 0.03f)
            circle(dx, a.centerY() - ch * 0.15f, dr, c.dim)
            circle(dx, a.centerY() + ch * 0.15f, dr, c.dim)
        }
    }
}

/** The time on two cards with the date on a row of small flaps underneath. */
private fun Scene.board(hh: String, mm: String) {
    val a = area
    val gap = (s * 0.05f).coerceIn(6f, 10f)
    val rowH = (a.height() * 0.24f).coerceIn(26f, 40f)
    twoCards(RectF(a.left, a.top, a.right, a.bottom - rowH - gap), hh, mm, false)
    // Day, date and month share the row in proportion to what they hold.
    val parts = if (a.width() >= 230) listOf(format("EEEE") to 5f, format("d") to 2f, format("MMMM") to 4.4f) else listOf(format("EEE") to 3f, format("d") to 2.2f, format("MMM") to 3f)
    val total = parts.sumOf { it.second.toDouble() }.toFloat()
    val unit = (a.width() - gap * (parts.size - 1)) / total
    var x = a.left
    for ((label, share) in parts) {
        flap(RectF(x, a.bottom - rowH, x + unit * share, a.bottom), label, 600, 0.36f)
        x += unit * share + gap
    }
    tap(RectF(0f, a.bottom - rowH - gap / 2, w, h), Action.CalendarAt(nowMs))
}
