package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private val nextAlarm = alarmOption(true, "pair")

/**
 * Split-flap clock. The seam has to cut through the digits, which a native clock view cannot do, so the
 * digits are drawn from the snapshot and the widget is redrawn every minute.
 */
val clockFlipSpec = WidgetSpec(
    id = "clock_flip", name = "Flip clock", category = Category.Time,
    blurb = "Split-flap cards, as on a station departure board. In dots, a flip-dot sign.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("pair", "Two cards"), StyleSpec("board", "Departure board")),
    options = listOf(nextAlarm),
    needs = setOf(Need.Alarm), refresh = Refresh.Minute,
) {
    description = format(hourPattern("HH:mm", "h:mm a"))
    whole(Action.Alarms)
    val hh = format(hourPattern("HH", "h")).padStart(2, ' ')
    val mm = format("mm")
    val roomy = h >= 130 && w >= 110
    val dated = style == "board" && roomy
    val alarm = if (roomy) alarmText(nextAlarm) else null
    when {
        // Some languages have digits that a grid font lacks.
        dotted && cellText(hh.trim() + mm) != null -> {
            val bell = alarmCells(alarm)
            if (bell == null || !dotAlarm(hh, mm, dated, bell)) { if (dated) dotBoard(hh, mm) else dotPair(hh, mm) }
        }
        dated -> board(hh, mm, alarm)
        else -> {
            val a = area
            if (alarm != null) a.bottom -= alarmFlap(RectF(a.left, a.bottom - (a.height() * 0.2f).coerceIn(26f, 36f), a.right, a.bottom), alarm)
            twoCards(a, hh, mm, tags = true, colon = true)
        }
    }
}

/**
 * One flap card: two halves with a real gap between them and a hinge notch at each end, then [label] cut by
 * the same gap. [tag] is a small caption in the top left corner. [print] draws something else than a word, around the
 * middle it is given.
 */
private fun Scene.flap(r: RectF, label: String, weight: Int = 700, fill: Float = 0.6f, tag: String? = null, color: Int = c.text, print: ((Float) -> Unit)? = null) {
    if (blocky) { blockFlap(r, label, weight, fill, tag, color, print); return }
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
    val size = fit(label.replace(' ', '0').map { if (it.isDigit()) '0' else it }.joinToString(""), r.width() * if (r.height() < 56) 0.72f else 0.8f, r.height() * fill, weight, voice)
    clipped(card) {
        rect(RectF(r.left, r.top, r.right, mid), c.tile)
        // The lower flap catches a little more light, which is what makes the card read as two pieces.
        rect(RectF(r.left, mid, r.right, r.bottom), mix(c.tile, c.text, 0.05f))
        if (cutText) textMid(label.trim(), r.centerX(), mid, size, color, Align.Center, weight, voice)
        // AM or PM sits in the corner unless tall digits in a small card would run into it.
        val clash = tag != null && r.centerX() - measure(label.trim(), size, weight, voice) / 2 < r.left + rad * 0.7f + measure(tag, 11f, 600) + 3 &&
            mid - digitH(size, weight, voice) / 2 < r.top + rad * 0.5f + 21f
        if (tag != null && r.height() >= 70 && !clash) text(tag, r.left + rad * 0.7f, r.top + rad * 0.5f + 11f, 11f, c.dim, weight = 600)
    }
    if (print != null) print(mid)
    else if (!cutText) textMid(label.trim(), r.centerX(), mid, size, color, Align.Center, weight, voice)
}

/** The flap in pixels: the halves move apart by the width of the seam, so no row of the digits is lost to it. */
private fun Scene.blockFlap(r: RectF, label: String, weight: Int, fill: Float, tag: String?, color: Int, print: ((Float) -> Unit)?) {
    val voice = if (r.height() * fill < 20f && !label.trim().all { it.isDigit() }) Voice.Label else Voice.Display
    val size = fit(label.replace(' ', '0').map { if (it.isDigit()) '0' else it }.joinToString(""), r.width() * if (r.height() < 56) 0.76f else 0.84f, r.height() * fill, weight, voice)
    val seam = crisp((textCell(size, weight, voice) * 0.5f).coerceIn(1f, 4f))
    val mid = crisp(r.centerY())
    val step = min(block, r.height() / 12)
    val card = outline(RectF(crisp(r.left), crisp(r.top), crisp(r.right), crisp(r.bottom)), min(r.width(), r.height()) * 0.14f)
    val notch = max(seam, step * 1.5f)
    for (upper in listOf(true, false)) {
        val y = mid + if (upper) -seam / 2 else seam / 2
        // The hinge: a square bite out of each end of the seam.
        val half = Path().apply {
            if (upper) addRect(r.left, r.top - 1, r.right, y, Path.Direction.CW) else addRect(r.left, y, r.right, r.bottom + 1, Path.Direction.CW)
            val bite = Path().apply {
                addRect(r.left - 1, mid - notch, r.left + step, mid + notch, Path.Direction.CW)
                addRect(r.right - step, mid - notch, r.right + 1, mid + notch, Path.Direction.CW)
            }
            op(bite, Path.Op.DIFFERENCE)
        }
        clipped(half) {
            path(card, if (upper) c.tile else mix(c.tile, c.text, 0.07f))
            if (print != null) print(y) else textMid(label.trim(), optical(r.centerX(), size, Align.Center, weight, voice), y, size, color, Align.Center, weight, voice)
            if (upper && tag != null && r.height() >= 70 && r.centerX() - measure(label.trim(), size, weight, voice) / 2 > r.left + 14f + measure(tag, 11f, 600))
                text(tag, r.left + 10f, r.top + 19f, 11f, c.dim, weight = 600)
        }
    }
}

/** Hours and minutes on a card each: side by side, or stacked when the space is taller than wide. [colon] pops between them. */
private fun Scene.twoCards(a: RectF, hh: String, mm: String, tags: Boolean, colon: Boolean) {
    val tag = if (tags && !d.use24h) format("a") else null
    val dot = (min(a.width(), a.height()) * 0.05f).coerceIn(3.4f, 9f)
    val gap = if (colon) dot * 3 else (min(a.width(), a.height()) * 0.06f).coerceIn(5f, 12f)
    if (a.height() > a.width() * 0.9f) {
        val ch = (a.height() - gap) / 2
        val cw = min(a.width(), ch * 2f)
        val l = a.centerX() - cw / 2
        flap(RectF(l, a.top, l + cw, a.top + ch), hh, tag = tag)
        flap(RectF(l, a.bottom - ch, l + cw, a.bottom), mm)
        if (colon) marks(floatArrayOf(a.centerX() - dot * 1.2f, a.centerY(), a.centerX() + dot * 1.2f, a.centerY()), 4, dot, c.pop)
    } else {
        val cw = min((a.width() - gap) / 2, a.height() * 2.2f)
        val ch = min(a.height(), cw * 1.5f)
        val l = a.centerX() - cw - gap / 2
        val t = a.centerY() - ch / 2
        flap(RectF(l, t, l + cw, t + ch), hh, tag = tag)
        flap(RectF(l + cw + gap, t, l + cw * 2 + gap, t + ch), mm)
        if (colon) marks(floatArrayOf(a.centerX(), a.centerY() - ch * 0.14f, a.centerX(), a.centerY() + ch * 0.14f), 4, dot, c.pop)
    }
}

/** A flap with the next alarm on it. Returns the height it takes, air above it included. */
private fun Scene.alarmFlap(r: RectF, alarm: String): Float {
    val size = alarmFit(alarm, r.width() * 0.86f, fit("0", 1e6f, r.height() * if (blocky) 0.42f else 0.36f, 500, Voice.Label))
    flap(r, "", 600) { mid -> alarmLine(alarm, r.centerX(), mid + digitH(size, 500, Voice.Label) / 2, size, Align.Center, c.text) }
    return r.height() + (s * 0.05f).coerceIn(6f, 10f)
}

/** The time on two cards with the date on a row of small flaps underneath, and the alarm on one more. */
private fun Scene.board(hh: String, mm: String, alarm: String?) {
    val a = area
    val gap = (s * 0.05f).coerceIn(6f, 10f)
    val long = a.width() >= 230
    // A short row has no room for a fourth flap, so there the alarm gets a row of its own if the cards stay large.
    val under = alarm != null && !long && a.height() >= 150
    val rowH = (a.height() * if (under) 0.18f else 0.24f).coerceIn(26f, 40f)
    if (under) a.bottom -= alarmFlap(RectF(a.left, a.bottom - rowH, a.right, a.bottom), alarm!!)
    twoCards(RectF(a.left, a.top, a.right, a.bottom - rowH - gap), hh, mm, tags = false, colon = false)
    // Day, date and month share the row in proportion to what they hold.
    val fourth = if (long && alarm != null) (if (alarm.length > 8) 6.6f else 5f) else 0f
    val parts = if (long && fourth == 0f) listOf(format("EEEE") to 5f, format("d") to 2f, format("MMMM") to 4.4f) else listOf(format("EEE") to 3f, format("d") to 2.2f, format("MMM") to 3f)
    val total = parts.sumOf { it.second.toDouble() }.toFloat() + fourth
    val unit = (a.width() - gap * (parts.size - if (fourth > 0f) 0 else 1)) / total
    var x = a.left
    for ((label, share) in parts) {
        flap(RectF(x, a.bottom - rowH, x + unit * share, a.bottom), label, 600, if (blocky) 0.42f else 0.36f, color = if (label == format("d")) c.pop else c.text)
        x += unit * share + gap
    }
    if (fourth > 0f) alarmFlap(RectF(x, a.bottom - rowH, a.right, a.bottom), alarm!!)
    tap(RectF(0f, a.bottom - rowH - gap / 2, if (fourth > 0f) x - gap / 2 else w, if (under) a.bottom + gap / 2 else h), Action.CalendarAt(nowMs))
}

// ---- flip dots -----------------------------------------------------------------------------------------------------

/** Pitch at which [cols] x [rows] discs fill [a], in whole device pixels. */
private fun Scene.discPitch(a: RectF, cols: Int, rows: Int) = (floor(min(a.width() / cols, a.height() / rows).coerceAtMost(12f) * u) / u).coerceAtLeast(1 / u)

/** One module of the sign: a block of discs, all turned dark, with [t] in the middle turned light. */
private fun Board.module(col: Int, row: Int, w: Int, h: Int, t: CellText, scene: Scene, pop: (Int) -> Boolean = { false }) {
    fill(col, row, w, h, scene.c.track)
    val digits = LIGHT_ROWS * (t.rise / LIGHT_ROWS).coerceAtLeast(1)
    // Letters hang up to two rows below the line, so a row of words sits one row high.
    write(t, col + (w - t.cols + 1) / 2, row + (h - digits) / 2 + digits, scene.c.text, scene.c.pop, pop)
}

/** Two modules of big discs with the colon in the gap between them. */
private fun Scene.dotPair(hh: String, mm: String) {
    val a = area
    val h1 = cellText(hh.trim())!!
    val m1 = cellText(mm)!!
    if (a.height() > a.width() * 0.9f) {
        val p = discPitch(a, 13, 23)
        val b = Board((a.width() / p).toInt(), (a.height() / p).toInt().let { it - (it - 3) % 2 })
        val mh = (b.rows - 3) / 2
        b.module(0, 0, b.cols, mh, h1, this)
        b.module(0, mh + 3, b.cols, mh, m1, this)
        b[b.cols / 2 - 2, mh + 1] = c.pop
        b[b.cols / 2 + 1, mh + 1] = c.pop
        b.show(this, cx, cy, p)
        return
    }
    val p = discPitch(a, 29, 10)
    val b = Board((a.width() / p).toInt().let { it - (it - 3) % 2 }, (a.height() / p).toInt().let { it - it % 2 })
    val mw = (b.cols - 3) / 2
    b.module(0, 0, mw, b.rows, h1, this)
    b.module(mw + 3, 0, mw, b.rows, m1, this)
    b[mw + 1, b.rows / 2 - 2] = c.pop
    b[mw + 1, b.rows / 2 + 1] = c.pop
    b.show(this, cx, cy, p)
}

/** The whole sign: the time on two modules and the date on the ones below, all on one grid. Today's number pops. */
private fun Scene.dotBoard(hh: String, mm: String) {
    val a = area
    val row = 11
    val h1 = cellText(hh.trim())!!
    val m1 = cellText(mm)!!
    val num = cellText(format("d"))!!
    val day = cellText(format("EEE")) ?: num
    val month = cellText(format("MMM")) ?: cellText(format("M"))!!
    val wide = day.cols + month.cols + 11 + 8
    if (a.width() >= a.height() * 1.15f && a.width() / wide >= 3.4f) {
        val p = discPitch(a, max(wide, 49), 20 + 1 + row)
        val b = Board((a.width() / p).toInt().let { it - (it - 1) % 2 }, (a.height() / p).toInt())
        val mw = (b.cols - 1) / 2
        val mh = b.rows - row - 1
        val k = min((mw - 2) / 11, (mh - 2) / LIGHT_ROWS).coerceIn(1, 3)
        b.module(0, 0, mw, mh, h1.grown(k), this)
        b.module(mw + 1, 0, mw, mh, m1.grown(k), this)
        val nw = 13 + (b.cols - wide) / 4
        val dw = (b.cols - nw - 2) * day.cols / (day.cols + month.cols)
        b.module(0, mh + 1, dw, row, day, this)
        b.module(dw + 1, mh + 1, nw, row, num, this) { true }
        b.module(dw + nw + 2, mh + 1, b.cols - dw - nw - 2, row, month, this)
        b.show(this, cx, cy, p)
        tap(RectF(0f, cy + (mh + 1 - b.rows / 2f) * p, w, h), Action.CalendarAt(nowMs))
        return
    }
    val text = format("d MMM")
    val date = cellText(text) ?: num
    if (a.height() > a.width() * 1.45f) {
        // Tall: big hours over big minutes, and the date under them.
        val p = discPitch(a, max(date.cols + 2, 25), 18 * 2 + 1 + row + 1)
        val b = Board((a.width() / p).toInt(), (a.height() / p).toInt().let { it - (it - row) % 2 })
        val mh = (b.rows - row - 2) / 2
        b.module(0, 0, b.cols, mh, h1.grown(2), this)
        b.module(0, mh + 1, b.cols, mh, m1.grown(2), this)
        b.module(0, mh * 2 + 2, b.cols, row, date, this) { it < text.length && text[it].isDigit() }
        b.show(this, cx, cy, p)
        tap(RectF(0f, cy + (mh * 2 + 2 - b.rows / 2f) * p, w, h), Action.CalendarAt(nowMs))
        return
    }
    val line = listOf("EEE d MMM", "EEE d", "d MMM").firstNotNullOfOrNull { f -> format(f).let { t -> cellText(t)?.takeIf { it.cols <= 47 }?.let { t to it } } }
    val q = discPitch(a, 49, 20 + 1 + row)
    if (line != null && q >= 2.5f) {
        // Square: the time in large digits over one line with the date.
        val b = Board((a.width() / q).toInt().let { it - (it - 1) % 2 }, (a.height() / q).toInt())
        val mw = (b.cols - 1) / 2
        val mh = b.rows - row - 1
        b.module(0, 0, mw, mh, h1.grown(2), this)
        b.module(mw + 1, 0, mw, mh, m1.grown(2), this)
        b.module(0, mh + 1, b.cols, row, line.second, this) { it < line.first.length && line.first[it].isDigit() }
        b.show(this, cx, cy, q)
        tap(RectF(0f, cy + (mh + 1 - b.rows / 2f) * q, w, h), Action.CalendarAt(nowMs))
        return
    }
    // Narrow: weekday and date take a line each.
    val p = discPitch(a, max(date.cols + 2, 27), 10 + 2 * (row + 1))
    val b = Board((a.width() / p).toInt().let { it - (it - 1) % 2 }, (a.height() / p).toInt())
    val mw = (b.cols - 1) / 2
    val mh = b.rows - 2 * (row + 1)
    b.module(0, 0, mw, mh, h1, this)
    b.module(mw + 1, 0, mw, mh, m1, this)
    b.module(0, mh + 1, b.cols, row, day, this)
    b.module(0, mh + row + 2, b.cols, row, date, this) { it < text.length && text[it].isDigit() }
    b.show(this, cx, cy, p)
    tap(RectF(0f, cy + (mh + 1 - b.rows / 2f) * p, w, h), Action.CalendarAt(nowMs))
}

/**
 * The sign with one more module for the alarm, all on one grid: the time, then the weekday and date if [date] is set, then
 * the alarm. Without a date the colon pops, as on two cards. False when every layout would need discs too small to see.
 */
private fun Scene.dotAlarm(hh: String, mm: String, date: Boolean, bell: AlarmCells): Boolean {
    val a = area
    val row = LIGHT_ROWS + 3
    val text = format("EEE d")
    val day = if (date) cellText(text) ?: return false else null
    class Fit(val k: Int, val stacked: Boolean, val split: Boolean, val pitch: Float, val gap: Int)
    var best: Fit? = null
    for (k in 1..3) for (stacked in listOf(false, true)) for (split in listOf(false, true)) {
        if (split && day == null) continue
        val gap = if (date) 1 else k + 2
        val lower = if (day == null) bell.cols + 2 else if (split) max(day.cols, bell.cols) + 2 else day.cols + bell.cols + 5
        val cols = max(if (stacked) 11 * k + 2 else (11 * k + 2) * 2 + gap, lower)
        val rows = (if (stacked) (LIGHT_ROWS * k + 2) * 2 + gap else LIGHT_ROWS * k + 2) + (row + 1) * if (split) 2 else 1
        val p = discPitch(a, cols, rows)
        if (p >= 2.5f && p * k > (best?.let { it.pitch * it.k } ?: 0f)) best = Fit(k, stacked, split, p, gap)
    }
    val f = best ?: return false
    val k = f.k
    val low = (row + 1) * if (f.split) 2 else 1
    // Both halves of the time are the same size, so what is left over must be even.
    val b = Board((a.width() / f.pitch).toInt().let { if (f.stacked) it else it - (it - f.gap) % 2 }, (a.height() / f.pitch).toInt().let { if (f.stacked) it - (it - low - f.gap) % 2 else it })
    val mw = if (f.stacked) b.cols else (b.cols - f.gap) / 2
    val mh = if (f.stacked) (b.rows - low - f.gap) / 2 else b.rows - low
    b.module(0, 0, mw, mh, cellText(hh.trim())!!.grown(k), this)
    b.module(if (f.stacked) 0 else mw + f.gap, if (f.stacked) mh + f.gap else 0, mw, mh, cellText(mm)!!.grown(k), this)
    if (!date) for (side in listOf(-1, 1)) {
        if (f.stacked) b.fill((b.cols - k) / 2 + side * (k + k / 2 + 1), mh + 1, k, k, c.pop)
        else b.fill(mw + 1, (mh - k) / 2 + side * (k + k / 2 + 1), k, k, c.pop)
    }
    var y = b.rows - low + 1
    var x = 0
    if (day != null) {
        val dw = if (f.split) b.cols else (b.cols - 1) * (day.cols + 2) / (day.cols + bell.cols + 4)
        b.module(0, y, dw, row, day, this) { it < text.length && text[it].isDigit() }
        val top = cy + (y - 0.5f - b.rows / 2f) * f.pitch
        if (f.split) { tap(RectF(0f, top, w, top + (row + 1) * f.pitch), Action.CalendarAt(nowMs)); y += row + 1 }
        else { x = dw + 1; tap(RectF(0f, top, cx + (x - 0.5f - b.cols / 2f) * f.pitch, h), Action.CalendarAt(nowMs)) }
    }
    b.fill(x, y, b.cols - x, row, c.track)
    bell.write(b, x + (b.cols - x - bell.cols + 1) / 2, y + (row - LIGHT_ROWS) / 2 + LIGHT_ROWS, c.text, this)
    b.show(this, cx, cy, f.pitch)
    return true
}
