package com.aalish.tessera.widgets.time

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val H24 = "HH"
private const val H12 = "hh"
private const val T24 = "HH:mm"
private const val T12 = "h:mm"

/** The flagship clock. */
val clockDigitalSpec = WidgetSpec(
    id = "clock_digital", name = "Digital clock", category = Category.Time,
    blurb = "The time, set large: on one line, stacked, in two weights, or on a dot-matrix board.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("line", "Classic"), StyleSpec("board", "Board"), StyleSpec("stack", "Stacked"), StyleSpec("duo", "Two-tone")),
    options = listOf(
        OptionSpec.Toggle("date", "Show the date", true),
        OptionSpec.Choice("accent_on", "Pop color on", listOf("auto" to "Automatic", "minutes" to "Minutes", "ones" to "Every 1", "colon" to "Colon", "none" to "Nothing"), "auto"),
    ),
    refresh = Refresh.Daily,
) {
    description = "Clock"
    val date = cfg.flag("date", true)
    whole(Action.Alarms)
    when {
        style == "board" -> board(date)
        w < 100 || h < 60 || (s < 100 && !wide) -> mini()
        style == "stack" -> stack(date)
        style == "duo" -> duo(date)
        else -> classic(date)
    }
}

private val Scene.strip get() = wide && h < 112
private fun Scene.calendarTap(r: RectF) = tap(r, Action.CalendarAt(nowMs))

// ---- what pops -----------------------------------------------------------------------------------------------------

private enum class Pop { Minutes, Ones, Colon, None }

/** What takes the pop colour in a layout that has a colon, or in one that sets hours over minutes without. */
private fun Scene.popOn(colon: Boolean): Pop = when (cfg.opt("accent_on", "auto")) {
    "minutes" -> Pop.Minutes
    "ones" -> Pop.Ones
    "colon" -> Pop.Colon
    "none" -> Pop.None
    else -> when {
        colon -> Pop.Colon
        // The system font ticks by itself in one colour, so nothing beside it may depend on the minute.
        style != "board" && (!grainy || cfg.font == Fonts.SYSTEM) -> Pop.Minutes
        // "11" would turn a whole number red, and at 11:11 the whole clock.
        listOf(format(hourPattern(H24, H12)), format("mm")).let { p -> p.any { '1' in it } && "11" !in p } -> Pop.Ones
        else -> Pop.Colon
    }
}

private fun isOne(t: String, i: Int) = t[i] == '1'

/** Hours or minutes alone, coloured by [on]. [weight] and place work as for [Scene.clock]. */
private fun Scene.part(hours: Boolean, x: Float, y: Float, size: Float, align: Align, weight: Int, on: Pop) {
    val ink = if (!hours && on == Pop.Minutes) c.pop else c.text
    if (hours) clock(H24, H12, x, y, size, ink, align, weight, pop = if (on == Pop.Ones) ::isOne else null)
    else clock("mm", "mm", x, y, size, ink, align, weight, pop = if (on == Pop.Ones) ::isOne else null)
}

/** The whole time on one line. */
private fun Scene.time(x: Float, y: Float, size: Float, align: Align, weight: Int) {
    val on = popOn(true)
    clock(T24, T12, x, y, size, c.text, align, weight, pop = when (on) {
        Pop.Colon -> { t, i -> t[i] == ':' }
        Pop.Ones -> ::isOne
        Pop.Minutes -> { t, i -> i > t.indexOf(':') }
        Pop.None -> null
    })
}

/** A colon lying on its side: the only way to have one between hours and the minutes under them. */
private fun Scene.lyingColon(x: Float, y: Float, digit: Float, cell: Float) {
    val m = if (cell > 0) cell * MARK else max(digit * 0.09f, 2f)
    val off = if (cell > 0) cell * 1.5f else m * 1.25f
    marks(floatArrayOf(x - off, y, x + off, y), 4, m, c.pop)
}

/** Space between hours and the minutes under them, in digit heights: three rows of a grid font, so a colon can lie in it. */
private fun Scene.lead(weight: Int, smooth: Float) = textCell(100f, weight).let { if (it > 0) 3 * it / digitH(100f, weight) else smooth }

/** Hours over minutes with digits [size] tall-ish, the top of the hours at [top]. */
private fun Scene.stacked(x: Float, top: Float, size: Float, align: Align, wH: Int, wM: Int, on: Pop, gap: Float) {
    val dh = digitH(size, wH)
    part(true, x, top + dh, size, align, wH, on)
    part(false, x, top + dh * (2 + gap), size, align, wM, on)
    if (on != Pop.Colon) return
    // Centred on the digits that are there, not on the widest ones, and between two cells so its dots lie on the grid.
    val cell = textCell(size, wH)
    val tw = if (cfg.font == Fonts.SYSTEM) clockWidth("mm", size, wM)
    else max(measure(format(hourPattern(H24, H12)), size, wH, Voice.Display), measure(format("mm"), size, wM, Voice.Display))
    val half = if (cell > 0) (tw / 2 / cell).roundToInt() * cell else tw / 2
    lyingColon(when (align) { Align.Start -> x + half; Align.Center -> x; Align.End -> x - half }, top + dh * (1 + gap / 2), dh, textCell(size, wH))
}

// ---- shared pieces -------------------------------------------------------------------------------------------------

/** One cell: hours over minutes, or a single line when the cell is wide. */
private fun Scene.mini() {
    val a = area
    val wt = when (style) { "line" -> 500; "duo" -> 900; else -> 700 }
    val across = aspect > if (style == "stack") 1.5f else 1.15f
    if (style == "duo" && grainy) { duoCells(a, !across); return }
    if (across) {
        if (style == "duo") {
            val p = pairFit(a.width(), a.height() * 0.8f, 900, 300)
            pairDraw(p, cx - p.width / 2, cy, 900, 300)
            return
        }
        val size = fitClock(hourPattern(T24, T12), a.width(), a.height() * 0.8f, wt)
        time(cx, cy + digitH(size, wt) / 2, size, Align.Center, wt)
        return
    }
    val gap = lead(wt, 0.22f)
    val size = fitClock(H24, a.width(), a.height() / (2 + gap), wt)
    stacked(cx, cy - digitH(size, wt) * (2 + gap) / 2, size, Align.Center, wt, if (style == "duo") 300 else wt, popOn(false), gap)
}

/** Hours and minutes on one baseline with no colon, each with its own weight. */
private class Pair2(val size: Float, val wh: Float, val wm: Float, val gap: Float) { val width get() = wh + gap + wm }

private fun Scene.pairFit(maxW: Float, maxH: Float, wH: Int, wM: Int): Pair2 {
    val kh = clockWidth(H24, 100f, wH)
    val km = clockWidth("mm", 100f, wM)
    // Grid letters bring one empty cell of their own, and a colon with air around it takes two more.
    val gapEm = textCell(100f, wH).let { if (it > 0) it * 2 / 100f else 0.13f }
    val size = fit("0", 1e6f, min(maxW / (kh + km + gapEm * 100f), maxH / digitH(100f, wH)) * digitH(100f, wH), wH)
    // Native clocks move on without a redraw, so only they need room kept for the widest hour.
    val own = cfg.font != Fonts.SYSTEM
    val wh = if (own) measure(format(hourPattern(H24, H12)), size, wH, Voice.Display) else kh * size / 100
    val wm = if (own) measure(format("mm"), size, wM, Voice.Display) else km * size / 100
    return Pair2(size, wh, wm, gapEm * size)
}

private fun Scene.pairDraw(p: Pair2, left: Float, mid: Float, wH: Int, wM: Int) {
    val on = popOn(false)
    val dh = digitH(p.size, wH)
    part(true, left + p.wh, mid + dh / 2, p.size, Align.End, wH, on)
    part(false, left + p.wh + p.gap, mid + dh / 2, p.size, Align.Start, wM, on)
    if (on != Pop.Colon) return
    val cell = textCell(p.size, wH)
    val x = left + p.wh + (p.gap - cell) / 2
    val m = if (cell > 0) cell * MARK else dh * 0.09f
    val off = if (cell > 0) cell * 1.5f else dh * 0.2f
    marks(floatArrayOf(x, mid - off, x, mid + off), 4, m, c.pop)
}

private class DateLines(val s1: Float, val s2: Float, val c1: Float, val c2: Float, val gap: Float, val voice: Voice) { val height get() = c1 + gap + c2 }

private fun Scene.dateFit(maxW: Float, big: Float = 21f, small: Float = 14f): DateLines {
    // Decorative display fonts only carry a word once it is large.
    val v = if (big >= 26f) Voice.Display else Voice.Label
    val s1 = clockSize("EEEE", maxW, big, 600, v)
    val s2 = clockSize("d MMMM", maxW, small, 500, Voice.Label)
    return DateLines(s1, s2, digitH(s1, 600, v), digitH(s2, 500, Voice.Label), s2 * 0.72f, v)
}

/** Weekday over day and month, with [top] at the cap line of the weekday. */
private fun Scene.dateDraw(l: DateLines, x: Float, top: Float, align: Align, first: Int = c.text) {
    clock("EEEE", "EEEE", x, top + l.c1, l.s1, first, align, 600, l.voice)
    clock("d MMMM", "d MMMM", x, top + l.height, l.s2, c.dim, align, 500, Voice.Label)
}

/** The date at the right end of a strip, centred on the middle. */
private fun Scene.stripDate(left: Float) {
    val a = area
    val l = dateFit(a.right - left, 19f, 13.5f)
    dateDraw(l, a.right, cy - l.height / 2, Align.End)
    calendarTap(RectF(left, 0f, w, h))
}

// ---- stack ---------------------------------------------------------------------------------------------------------

private fun Scene.stack(date: Boolean) {
    val a = area
    val wt = 800
    if (strip) {
        val showDate = date && w > 250
        val p = pairFit(if (showDate) a.width() * 0.56f else a.width(), a.height() * 0.84f, wt, wt)
        val left = if (showDate) a.left else cx - p.width / 2
        pairDraw(p, left, cy, wt, wt)
        if (showDate) stripDate(left + p.width + 14)
        return
    }
    val side = date && w >= 250 && w > h * 1.25f
    val below = !side && date && (h >= 240 || (h > w * 1.1f && h >= 180))
    val gap = lead(wt, 0.18f)
    val dateH = if (below) 34f else 0f
    val size = fitClock(H24, if (side) a.width() * 0.5f else a.width(), (a.height() - dateH) / (2 + gap), wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dateH - dh * (2 + gap)) / 2
    stacked(if (side) a.left - (if (grainy) 0f else size * 0.03f) else cx, top, size, if (side) Align.Start else Align.Center, wt, wt, popOn(false), gap)
    if (side) {
        val tw = clockWidth(H24, size, wt)
        val l = dateFit(a.width() - tw - 18, 24f, 15f)
        dateDraw(l, a.right, top + dh * (2 + gap) - l.height, Align.End)
        calendarTap(RectF(a.left + tw + 10, cy, w, h))
    } else if (below) {
        val ds = clockSize("EEE d MMM", a.width(), 15f, 500, Voice.Label)
        clock("EEE d MMM", "EEE d MMM", cx, a.bottom, ds, c.dim, Align.Center, 500, Voice.Label)
        calendarTap(RectF(0f, a.bottom - 30, w, h))
    }
}

// ---- line ----------------------------------------------------------------------------------------------------------

private fun Scene.classic(date: Boolean) {
    val a = area
    val wt = 500
    val tp = hourPattern(T24, T12)
    val nudge = if (grainy) 0f else 0.03f
    if (strip) {
        val showDate = date && w > 250
        val size = fitClock(tp, if (showDate) a.width() * 0.56f else a.width(), a.height() * 0.76f, wt)
        val base = cy + digitH(size, wt) / 2
        if (showDate) {
            time(a.left - size * nudge, base, size, Align.Start, wt)
            stripDate(a.left + clockWidth(tp, size, wt) + 14)
        } else time(cx, base, size, Align.Center, wt)
        return
    }
    if (date && !wide && h > 150) {
        // Too narrow for the time to fill the height, so the date takes the top and the time the bottom.
        val size = fitClock(tp, a.width(), a.height() * 0.5f, wt)
        val dh = digitH(size, wt)
        time(a.left - size * nudge, a.bottom, size, Align.Start, wt)
        val l = dateFit(a.width() - 2, (s * 0.13f).coerceIn(18f, 30f), (s * 0.085f).coerceIn(13.5f, 18f))
        dateDraw(l, a.left + 1, a.top + 2, Align.Start)
        if (!d.use24h && a.bottom - dh - 14 > a.top + l.height + 20) clock("", "a", a.left + 1, a.bottom - dh - 9, 13f, c.dim, Align.Start, 600, Voice.Label)
        calendarTap(RectF(0f, 0f, w, a.top + l.height + 12))
        return
    }
    val ds = (s * 0.085f).coerceIn(13f, 17f)
    val dateH = if (date) digitH(ds, 500, Voice.Label) + ds * 1.05f else 0f
    val size = fitClock(tp, a.width(), a.height() - dateH, wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dh - dateH) / 2
    time(a.left - size * nudge, top + dh, size, Align.Start, wt)
    if (!date) return
    val y = top + dh + dateH
    val ampm = if (d.use24h) 0f else measure("AM", ds, 600) + 10
    val long = clockWidth("EEEE, d MMMM", ds, 500, Voice.Label) <= a.width() - ampm - 2
    val p = if (long) "EEEE, d MMMM" else "EEE d MMM"
    clock(p, p, a.left + 1, y, min(ds, clockSize(p, a.width() - ampm - 2, ds, 500, Voice.Label)), c.dim, Align.Start, 500, Voice.Label)
    if (!d.use24h) clock("", "a", a.right, y, ds, c.dim, Align.End, 600, Voice.Label)
    calendarTap(RectF(0f, top + dh + 4, w, h))
}

// ---- duo -----------------------------------------------------------------------------------------------------------

/**
 * A grid font has no thin weight, but its marks can be small: heavy hours and light minutes lie on the same grid.
 * Returns the box that was drawn.
 */
private fun Scene.duoCells(r: RectF, stacked: Boolean, left: Boolean = false): RectF {
    staleAfter(Refresh.Minute)
    val heavy = blocky
    val tall = if (heavy) HEAVY_ROWS else LIGHT_ROWS
    val hh = cellText(format(hourPattern(H24, H12)), heavy)!!
    val mm = cellText(format("mm"), heavy)!!
    val one = cellText("00", heavy)!!.cols
    val cols = if (stacked) one else one * 2 + 3
    val rows = if (stacked) tall * 2 + 3 else tall
    val p = max(floor(min(r.width() / cols, r.height() / rows) * u) / u, 1 / u)
    // Side by side the numbers take the room they need; stacked they share a middle.
    val wide = if (stacked) cols else hh.cols + 3 + mm.cols
    val x = if (left) r.left else r.centerX() - wide * p / 2
    val y = r.centerY() - rows * p / 2
    val on = popOn(false)
    val base = y + tall * p
    val mx = if (stacked) x else x + (hh.cols + 3) * p
    val mb = if (stacked) base + (tall + 3) * p else base
    fun ones(t: String): (Int) -> Boolean = { on == Pop.Ones && t[it] == '1' }
    cells(hh, if (stacked) x + (one - hh.cols) * p / 2 else x, base, p, c.text, if (blocky) 1f else 0.94f, ones(format(hourPattern(H24, H12))))
    cells(mm, if (stacked) mx + (one - mm.cols) * p / 2 else mx, mb, p, if (on == Pop.Minutes) c.pop else c.text, if (blocky) 0.5f else 0.44f, ones(format("mm")))
    if (on == Pop.Colon) {
        if (stacked) lyingColon(x + one * p / 2, base + 1.5f * p, 0f, p)
        else (x + (hh.cols + 1.5f) * p).let { marks(floatArrayOf(it, y + (tall / 2 - 1.5f) * p, it, y + (tall / 2 + 1.5f) * p), 4, p * MARK, c.pop) }
    }
    return RectF(x, y, x + wide * p, y + rows * p)
}

private fun Scene.duo(date: Boolean) {
    val a = area
    if (strip) {
        val showDate = date && w > 250
        val room = RectF(a.left, cy - a.height() * 0.42f, if (showDate) a.left + a.width() * 0.56f else a.right, cy + a.height() * 0.42f)
        if (grainy) {
            val box = duoCells(room, false, showDate)
            if (showDate) stripDate(box.right + 14)
            return
        }
        val p = pairFit(room.width(), room.height(), 900, 300)
        val left = if (showDate) a.left else cx - p.width / 2
        pairDraw(p, left, cy, 900, 300)
        if (showDate) stripDate(left + p.width + 14)
        return
    }
    val showDate = date && h >= 150
    val ds = 14f
    val dateH = if (showDate) digitH(ds, 500, Voice.Label) + ds * 1.2f else 0f
    if (aspect < 1.3f) {
        if (grainy) duoCells(RectF(a.left, a.top, a.right, a.bottom - dateH), true)
        else {
            val gap = 0.2f
            val size = fitClock(H24, a.width(), (a.height() - dateH) / (2 + gap), 900)
            stacked(cx, a.top + (a.height() - dateH - digitH(size, 900) * (2 + gap)) / 2, size, Align.Center, 900, 300, popOn(false), gap)
        }
        if (showDate) {
            clock("EEE d MMM", "EEE d MMM", cx, a.bottom, clockSize("EEE d MMM", a.width(), ds, 500, Voice.Label), c.dim, Align.Center, 500, Voice.Label)
            calendarTap(RectF(0f, a.bottom - 26, w, h))
        }
        return
    }
    val left: Float
    val base: Float
    if (grainy) {
        val box = duoCells(RectF(a.left, a.top, a.right, a.bottom - dateH), false, true)
        left = box.left; base = box.bottom
    } else {
        val p = pairFit(a.width(), a.height() - dateH, 900, 300)
        val dh = digitH(p.size, 900)
        left = a.left
        base = a.top + (a.height() - dateH - dh) / 2 + dh
        pairDraw(p, left, base - dh / 2, 900, 300)
    }
    if (showDate) {
        val pt = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= a.width()) "EEEE d MMMM" else "EEE d MMM"
        clock(pt, pt, left + 1, base + dateH, ds, c.dim, Align.Start, 500, Voice.Label)
        calendarTap(RectF(0f, base + 4, w, h))
    }
}

// ---- board ---------------------------------------------------------------------------------------------------------

/** One way to lay the board out: digits [k] cells thick and the cells it takes. */
private class Plan(val k: Int, val shape: Int, val pitch: Float, val rows: Int)

private const val LINE = 0
private const val STACK = 1
private const val BESIDE = 2

/**
 * One lattice of cells from edge to edge, with the time lit in it. Everything on the panel is a cell of the same grid:
 * large digits are the small ones grown two or three times over, never text laid on a pattern.
 */
private fun Scene.board(date: Boolean) {
    staleAfter(Refresh.Minute)
    val heavy = blocky
    val tall = if (heavy) HEAVY_ROWS else LIGHT_ROWS
    val inner = if (roundShape) s * 0.76f else 0f
    val aw = if (roundShape) inner else w
    val ah = if (roundShape) inner else h
    val w2 = cellText("00", heavy)!!.cols
    val w5 = cellText("00:00", heavy)!!.cols
    val dateWide = 29

    var best: Plan? = null
    var bestScore = 0f
    for (k in 1..6) for (shape in LINE..BESIDE) for (dated in listOf(false, true)) {
        if (k == 5 || (dated && (!date || k == 1)) || (shape == BESIDE && !dated)) continue
        val m = if (k == 1) 2 else 3
        val under = if (dated && shape != BESIDE) LIGHT_ROWS + k + 2 else 0
        val cols = when (shape) { STACK -> max(w2 * k, if (dated) dateWide - 2 else 0); BESIDE -> w5 * k + 4 + dateWide; else -> w5 * k } + m * 2
        val rows = (if (shape == STACK) tall * 2 * k + k + 2 else tall * k) + under + m * 2 - (if (dated && shape == STACK) 1 else 0)
        val p = floor(min(min(aw / cols, ah / rows), 6.4f) * u) / u
        if (p <= 0f) continue
        // Bigger digits win; cells too fine to see lose, and the date is worth a fair step in size.
        var score = p * k * (1 + 0.02f * k)
        if (p < 3.4f) score *= (p / 3.4f) * (p / 3.4f) * 0.7f
        if (dated) score *= 1.35f
        if (score > bestScore) { bestScore = score; best = Plan(k, if (dated) shape or 4 else shape, p, rows - m * 2) }
    }
    val plan = best ?: return
    val k = plan.k
    val shape = plan.shape and 3
    val dated = plan.shape and 4 != 0
    val p = plan.pitch
    val b = Board(((w - p * 0.9f) / p).toInt() + 1, ((h - p * 0.9f) / p).toInt() + 1)

    // Unlit cells, wherever a whole one fits inside the panel. Squares cover more than dots, so theirs are fainter.
    val off = if (blocky && c.bg ushr 24 == 255) mix(c.bg, c.track, 0.55f) else c.track
    val scale = 2f
    val mask = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    Canvas(mask).apply { scale(scale, scale); drawPath(panelOutline(), Paint().apply { color = -1 }) }
    val x0 = crisp(cx - (b.cols - 1) * p / 2)
    val y0 = crisp(cy - (b.rows - 1) * p / 2)
    fun inside(x: Float, y: Float) = (x * scale).toInt().let { i -> (y * scale).toInt().let { j -> i in 0 until mask.width && j in 0 until mask.height && mask.getPixel(i, j) != 0 } }
    val reach = p * MARK * 0.5f + 0.8f
    val diag = if (blocky) reach else reach * 0.7f
    for (j in 0 until b.rows) for (i in 0 until b.cols) {
        val x = x0 + i * p
        val y = y0 + j * p
        if (inside(x - reach, y) && inside(x + reach, y) && inside(x, y - reach) && inside(x, y + reach) &&
            inside(x - diag, y - diag) && inside(x + diag, y - diag) && inside(x - diag, y + diag) && inside(x + diag, y + diag)) b[i, j] = off
    }
    mask.recycle()

    val on = popOn(shape != STACK)
    val widest = when (shape) { STACK -> max(w2 * k, if (dated) dateWide - 2 else 0); BESIDE -> w5 * k + 4 + dateWide; else -> w5 * k }
    // On a wide board the time starts at the left like any line of text; the empty cells after it are part of the look.
    val left = ((b.cols - widest) / 2).let { if (k == 1 || roundShape) it else min(it, max(4, (cfg.corner * 0.5f / p).toInt())) }
    val top = (b.rows - plan.rows) / 2
    val base = top + tall * k
    fun put(t: String, x: Int, y: Int, min: Boolean, centred: Boolean = false) {
        val text = cellText(t, heavy)!!.grown(k, !blocky)
        val at = if (centred) x + (w2 * k - text.cols) / 2 else x
        b.write(text, at, y, if (min && on == Pop.Minutes) c.pop else c.text, c.pop) { i ->
            when (on) { Pop.Ones -> t[i] == '1'; Pop.Colon -> t[i] == ':'; Pop.Minutes -> t.indexOf(':').let { at -> at in 0 until i }; Pop.None -> false }
        }
    }
    var end = base
    if (shape == STACK) {
        end = base + k + 2 + tall * k
        put(format(hourPattern(H24, H12)), left, base, false, k == 1)
        put(format("mm"), left, end, true, k == 1)
        // With a date to sit by, the lone dot goes there instead.
        if (on == Pop.Colon && !dated) {
            val c0 = left + (if (k == 1) w2 else listOf(hourPattern(H24, H12), "mm").maxOf { cellText(format(it), heavy)!!.cols * k }) / 2
            b.fill(c0 - k - k / 2, base + 1, k, k, c.pop)
            b.fill(c0 + k - k / 2, base + 1, k, k, c.pop)
        }
    } else format(hourPattern(T24, T12)).let { put(it, if (k == 1 && shape == LINE) (b.cols - cellText(it, heavy)!!.cols + 1) / 2 else left, base, false) }
    if (dated) {
        val room = when (shape) { BESIDE -> dateWide + 2; else -> b.cols - left * 2 + 1 }
        val day = listOf("EEEE d MMMM", "EEEE d MMM", "EEE d MMMM", "EEE d MMM", "EEE d", "EEE", "d.M").firstNotNullOfOrNull { pt -> cellText(format(pt))?.takeIf { it.cols <= room } }
        if (day != null) {
            val dx = if (shape == BESIDE) b.cols - left - day.cols else if (shape == STACK && k == 1) left + (w2 * k - day.cols) / 2 else left
            val dy = if (shape == BESIDE) base else end + k + 2 + LIGHT_ROWS
            b.write(day, dx, dy, c.dim)
            if (shape == STACK && on == Pop.Colon) b.fill(dx + day.cols + 1, dy - 2, 2, 2, c.pop)
            calendarTap(if (shape == BESIDE) RectF(x0 + (dx - 2) * p, 0f, w, h) else RectF(0f, y0 + (end + 1) * p, w, h))
        }
    }
    b.show(this, cx, cy, p)
}
