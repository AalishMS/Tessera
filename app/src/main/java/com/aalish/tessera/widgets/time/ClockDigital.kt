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
import com.aalish.tessera.core.model.Need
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

private val nextAlarm = alarmOption()

/** The flagship clock. */
val clockDigitalSpec = WidgetSpec(
    id = "clock_digital", name = "Digital clock", category = Category.Time,
    blurb = "The time, set large: on one line, stacked, or on a dot-matrix board.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("line", "Classic"), StyleSpec("board", "Board"), StyleSpec("stack", "Stacked")),
    options = listOf(
        OptionSpec.Toggle("date", "Show the date", true),
        nextAlarm,
        OptionSpec.Choice("accent_on", "Pop color on", listOf("auto" to "Automatic", "minutes" to "Minutes", "ones" to "Every 1", "colon" to "Colon", "none" to "Nothing"), "auto"),
    ),
    needs = setOf(Need.Alarm), refresh = Refresh.Daily,
) {
    description = "Clock"
    val date = cfg.flag("date", true)
    val alarm = alarmText(nextAlarm)
    whole(Action.Alarms)
    when {
        // Some languages have digits that a grid font lacks.
        style == "board" && cellText(format("HH:mm"), blocky) != null -> board(date, alarm)
        w < 100 || h < 60 || (s < 100 && !wide) -> mini()
        style == "stack" -> stack(date, alarm)
        else -> classic(date, alarm)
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
    val wt = if (style == "line") 500 else 700
    val across = aspect > if (style == "stack") 1.5f else 1.15f
    if (across) {
        val size = fitClock(hourPattern(T24, T12), a.width(), a.height() * 0.8f, wt)
        time(cx, cy + digitH(size, wt) / 2, size, Align.Center, wt)
        return
    }
    val gap = lead(wt, 0.22f)
    val size = fitClock(H24, a.width(), a.height() / (2 + gap), wt)
    stacked(cx, cy - digitH(size, wt) * (2 + gap) / 2, size, Align.Center, wt, wt, popOn(false), gap)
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

/** The date at the right end of a strip, with the alarm as its last line, centred on the middle. */
private fun Scene.stripSide(left: Float, date: Boolean, alarm: String?) {
    val a = area
    val l = dateFit(a.right - left, 19f, 13.5f)
    val lines = if (date) l.height else 0f
    val gap = if (date) l.gap else 0f
    val line = alarm?.takeIf { alarmWidth(it, l.s2) <= a.right - left && lines + gap + l.c2 <= a.height() }
    val top = cy - (lines + if (line != null) gap + l.c2 else 0f) / 2
    if (date) dateDraw(l, a.right, top, Align.End)
    if (line != null) alarmLine(line, a.right, top + lines + gap + l.c2, l.s2, Align.End)
    if (date) calendarTap(RectF(left, 0f, w, if (line != null) top + lines + gap / 2 else h))
}

// ---- stack ---------------------------------------------------------------------------------------------------------

private fun Scene.stack(date: Boolean, alarm: String?) {
    val a = area
    val wt = 800
    if (strip) {
        val beside = (date || alarm != null) && w > 250
        val p = pairFit(if (beside) a.width() * 0.56f else a.width(), a.height() * 0.84f, wt, wt)
        val left = if (beside) a.left else cx - p.width / 2
        pairDraw(p, left, cy, wt, wt)
        if (beside) stripSide(left + p.width + 14, date, alarm)
        return
    }
    val more = date || alarm != null
    val side = more && w >= 250 && w > h * 1.25f
    val foot = if (!side && more && (h >= 240 || (h > w * 1.1f && h >= 180))) footFit(a.width(), date, alarm) else null
    val below = foot != null
    val gap = lead(wt, 0.18f)
    val dateH = if (below) 34f else 0f
    val size = fitClock(H24, if (side) a.width() * 0.5f else a.width(), (a.height() - dateH) / (2 + gap), wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dateH - dh * (2 + gap)) / 2
    stacked(if (side) a.left - (if (grainy) 0f else size * 0.03f) else cx, top, size, if (side) Align.Start else Align.Center, wt, wt, popOn(false), gap)
    if (side) {
        val tw = clockWidth(H24, size, wt)
        // The date stands beside the minutes, on the same floor.
        val left = a.left + tw + (w * 0.05f).coerceIn(12f, 22f)
        val l = dateFit(a.right - left, (h * 0.21f).coerceIn(22f, 44f), (h * 0.1f).coerceIn(14f, 20f))
        if (date) {
            dateDraw(l, left, top + dh * (2 + gap) - l.height, Align.Start)
            calendarTap(RectF(a.left + tw + 10, cy, w, h))
        }
        // The alarm keeps the hours company the way the date does the minutes.
        if (alarm != null && alarmWidth(alarm, l.s2) <= a.right - left) alarmLine(alarm, left, top + l.c2, l.s2)
    } else if (foot != null) {
        val x = cx - foot.width / 2
        foot.pattern?.let { clock(it, it, if (foot.alarm != null) x else cx, a.bottom, foot.size, c.dim, if (foot.alarm != null) Align.Start else Align.Center, 500, Voice.Label) }
        foot.alarm?.let { alarmLine(it, x + foot.width, a.bottom, foot.size, Align.End) }
        if (foot.pattern != null) calendarTap(RectF(0f, a.bottom - 30, if (foot.alarm != null) x + foot.date + 6 else w, h))
    }
}

/** One centred line with the date, the alarm or both, at [size]. */
private class Foot(val pattern: String?, val alarm: String?, val size: Float, val date: Float, val width: Float)

/** The fullest line that fits [maxW]. The month goes first, then the alarm: a line is never squeezed to hold both. */
private fun Scene.footFit(maxW: Float, date: Boolean, alarm: String?): Foot? {
    fun wide(p: String, size: Float) = if (cfg.font == Fonts.SYSTEM) clockWidth(p, size, 500, Voice.Label) else measure(format(p), size)
    if (alarm != null) for (p in if (date) listOf("EEE d MMM", "EEE d") else listOf(null)) for (size in listOf(15f, 13.5f, 12.5f)) {
        val dw = if (p != null) wide(p, size) else 0f
        val all = dw + (if (p != null) size * 0.95f else 0f) + alarmWidth(alarm, size)
        if (all <= maxW) return Foot(p, alarm, size, dw, all)
    }
    if (!date) return null
    val size = clockSize("EEE d MMM", maxW, 15f, 500, Voice.Label)
    return wide("EEE d MMM", size).let { Foot("EEE d MMM", null, size, it, it) }
}

// ---- line ----------------------------------------------------------------------------------------------------------

private fun Scene.classic(date: Boolean, alarm: String?) {
    val a = area
    val wt = 500
    val tp = hourPattern(T24, T12)
    val nudge = if (grainy) 0f else 0.03f
    if (strip) {
        val beside = (date || alarm != null) && w > 250
        val size = fitClock(tp, if (beside) a.width() * 0.56f else a.width(), a.height() * 0.76f, wt)
        val base = cy + digitH(size, wt) / 2
        if (beside) {
            time(a.left - size * nudge, base, size, Align.Start, wt)
            stripSide(a.left + clockWidth(tp, size, wt) + 14, date, alarm)
        } else time(cx, base, size, Align.Center, wt)
        return
    }
    if (date && !wide && h > 150) {
        // Too narrow for the time to fill the height, so the date takes the top and the time the bottom.
        val size = fitClock(tp, a.width(), a.height() * 0.5f, wt)
        val dh = digitH(size, wt)
        val l = dateFit(a.width() - 2, (s * 0.13f).coerceIn(18f, 30f), (s * 0.085f).coerceIn(13.5f, 18f))
        dateDraw(l, a.left + 1, a.top + 2, Align.Start)
        val dateEnd = a.top + 2 + l.height
        /** The alarm as the third line of the date. */
        fun under() { alarmLine(alarm!!, a.left + 1, dateEnd + l.gap + l.c2, l.s2); calendarTap(RectF(0f, 0f, w, dateEnd + l.gap / 2)) }
        val third = if (alarm != null && alarmWidth(alarm, l.s2) <= a.width() - 2) l.gap + l.c2 else 0f
        if (dh < a.height() * 0.22f) {
            // One line would leave most of a tall panel empty, so the minutes go under the hours.
            val gap = lead(wt, 0.2f)
            fun bigFor(taken: Float) = fitClock(H24, a.width(), (a.height() - taken - 22) / (2 + gap), wt)
            var big = bigFor(l.height)
            // Beside the minutes is free room. Without it the alarm goes under the date, if the digits hardly notice.
            val corner = alarm != null && clockWidth(H24, big, wt) + 12 + alarmWidth(alarm, l.s2) <= a.width()
            val below = !corner && third > 0f && bigFor(l.height + third) >= big * 0.8f
            if (below) big = bigFor(l.height + third)
            stacked(a.left - big * nudge, a.bottom - digitH(big, wt) * (2 + gap), big, Align.Start, wt, wt, popOn(false), gap)
            if (corner) alarmLine(alarm!!, a.right, a.bottom, l.s2, Align.End)
            if (below) under() else calendarTap(RectF(0f, 0f, w, a.top + l.height + 12))
            return
        }
        time(a.left - size * nudge, a.bottom, size, Align.Start, wt)
        val ampm = !d.use24h && a.bottom - dh - 14 > a.top + l.height + 20
        if (ampm) clock("", "a", a.left + 1, a.bottom - dh - 9, 13f, c.dim, Align.Start, 600, Voice.Label)
        if (third > 0f && dateEnd + third + 14 <= a.bottom - dh - if (ampm) 20 else 0) under() else calendarTap(RectF(0f, 0f, w, a.top + l.height + 12))
        return
    }
    val ds = (s * 0.085f).coerceIn(13f, 17f)
    fun wide(p: String) = clockWidth(p, ds, 500, Voice.Label)
    // The alarm shares the line under the time with the date, which gives up its long form for it but not its number.
    val line = alarm?.takeIf { (if (date) wide("EEE d") + 14 else 0f) + alarmWidth(it, ds) <= a.width() - 2 }
    val foot = date || line != null
    val footH = if (foot) digitH(ds, 500, Voice.Label) + ds * 1.05f else 0f
    // AM next to an alarm would read as part of it, so there it goes beside the time.
    val ampm = if (d.use24h || !date) 0f else measure("AM", ds, 600)
    val size = fitClock(tp, a.width() - if (line != null && ampm > 0) ampm + 10 else 0f, a.height() - footH, wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dh - footH) / 2
    time(a.left - size * nudge, top + dh, size, Align.Start, wt)
    if (!foot) return
    val y = top + dh + footH
    val lineW = if (line != null) alarmWidth(line, ds) + 14 else 0f
    if (ampm > 0) clock("", "a", a.right, if (line != null) top + dh else y, ds, c.dim, Align.End, 600, Voice.Label)
    if (line != null) alarmLine(line, if (date) a.right else a.left + 1, y, ds, if (date) Align.End else Align.Start)
    if (!date) return
    val room = a.width() - 2 - if (line != null) lineW else if (ampm > 0) ampm + 10 else 0f
    val p = listOf("EEEE, d MMMM", "EEE d MMM").firstOrNull { wide(it) <= room } ?: if (line != null) "EEE d" else "EEE d MMM"
    clock(p, p, a.left + 1, y, min(ds, clockSize(p, room, ds, 500, Voice.Label)), c.dim, Align.Start, 500, Voice.Label)
    calendarTap(RectF(0f, top + dh + 4, if (line != null) a.right - lineW + 7 else w, h))
}

// ---- board ---------------------------------------------------------------------------------------------------------

/** One way to lay the board out: digits [k] cells thick, the cells it takes, and what it says besides the time. */
private class Plan(val k: Int, val shape: Int, val pitch: Float, val cols: Int, val rows: Int, val dated: Boolean, val alarmed: Boolean)

private const val LINE = 0
private const val STACK = 1
private const val BESIDE = 2
/** Unlit rows between two lines of small letters; the tails of a g need two of them. */
private const val LINE_GAP = 3

/**
 * One lattice of cells from edge to edge, with the time lit in it. Everything on the panel is a cell of the same grid:
 * large digits are the small ones grown two or three times over, never text laid on a pattern.
 */
private fun Scene.board(date: Boolean, alarm: String?) {
    staleAfter(Refresh.Minute)
    val heavy = blocky
    val tall = if (heavy) HEAVY_ROWS else LIGHT_ROWS
    val inner = if (roundShape) s * 0.76f else 0f
    val aw = if (roundShape) inner else w
    val ah = if (roundShape) inner else h
    val w2 = cellText("00", heavy)!!.cols
    val w5 = cellText("00:00", heavy)!!.cols
    val dateWide = 29
    val bell = alarmCells(alarm)
    val shortDay = if (bell == null) 0 else listOf("EEE d", "d").firstNotNullOfOrNull { cellText(format(it)) }?.cols ?: 0

    var best: Plan? = null
    var bestScore = 0f
    for (k in 1..6) for (shape in LINE..BESIDE) for (dated in listOf(false, true)) for (alarmed in listOf(false, true)) {
        if (k == 5 || (dated && !date) || (alarmed && bell == null) || ((dated || alarmed) && k == 1) || (alarmed && date && !dated) || (shape == BESIDE && !dated && !alarmed)) continue
        // The date outranks the alarm: where only one of them has room, it is the date.
        val m = if (k == 1) 2 else 3
        val aw2 = if (alarmed) bell!!.cols else 0
        // Under the time a line holds both, date left and alarm right. Stacked digits are narrow, so there each has its own.
        val lines = if (shape == BESIDE) 0 else if (shape == STACK && dated && alarmed) 2 else if (dated || alarmed) 1 else 0
        val under = if (lines == 0) 0 else k + 2 + LIGHT_ROWS * lines + (lines - 1) * LINE_GAP
        val wide = when (shape) {
            STACK -> max(w2 * k, max(if (dated) dateWide - 2 else 0, aw2))
            BESIDE -> w5 * k + 4 + max(if (dated) dateWide else 0, aw2)
            else -> max(w5 * k, if (dated && alarmed) shortDay + 5 + aw2 else aw2)
        }
        val tallest = if (shape == BESIDE && dated && alarmed) max(tall * k, LIGHT_ROWS * 2 + LINE_GAP) else tall * k
        val rows = (if (shape == STACK) tall * 2 * k + k + 2 else tallest) + under + m * 2 - (if ((dated || alarmed) && shape == STACK) 1 else 0)
        val p = floor(min(min(aw / (wide + m * 2), ah / rows), 6.4f) * u) / u
        if (p <= 0f) continue
        // Bigger digits win; cells too fine to see lose, and the date and the alarm are each worth a fair step in size.
        val fine = if (alarmed) 2.9f else 3.4f
        var score = p * k * (1 + 0.02f * k)
        if (p < fine) score *= (p / fine) * (p / fine) * 0.7f
        if (dated) score *= 1.35f
        if (alarmed) score *= 1.25f
        if (score > bestScore) { bestScore = score; best = Plan(k, shape, p, wide, rows - m * 2, dated, alarmed) }
    }
    val plan = best ?: return
    val k = plan.k
    val shape = plan.shape
    val dated = plan.dated
    val ring = bell?.takeIf { plan.alarmed }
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
    // On a wide board the time starts at the left like any line of text; the empty cells after it are part of the look.
    val left = ((b.cols - plan.cols) / 2).let { if (k == 1 || roundShape) it else min(it, max(4, (cfg.corner * 0.5f / p).toInt())) }
    val top = (b.rows - plan.rows) / 2
    val base = top + tall * k + if (shape == BESIDE) (plan.rows - tall * k + 1) / 2 else 0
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
    // Where the first line of small letters stands, and the alarm if it needs a line of its own.
    val pair = dated && ring != null
    val first = if (shape != BESIDE) end + k + 2 + LIGHT_ROWS else if (pair) base + (LINE_GAP - tall * k + LIGHT_ROWS * 2 + 1) / 2 - LIGHT_ROWS - LINE_GAP else base
    val ringAt = if (ring != null) b.cols - left - ring.cols else 0
    if (dated) {
        val room = when (shape) { BESIDE -> plan.cols - w5 * k - 2; LINE -> b.cols - left * 2 + 1 - if (ring != null) ring.cols + 5 else 0; else -> b.cols - left * 2 + 1 }
        // Longer dates only when they leave clear air before the alarm.
        val air = if (shape == LINE && ring != null) 5 else 0
        val day = listOf("EEEE d MMMM", "EEEE d MMM", "EEE d MMMM", "EEE d MMM", "EEE d", "EEE", "d.M").firstNotNullOfOrNull { pt -> cellText(format(pt))?.takeIf { it.cols <= room - if (pt.length > 5) air else 0 } }
        if (day != null) {
            val dx = if (shape == BESIDE) b.cols - left - day.cols else if (shape == STACK && k == 1) left + (w2 * k - day.cols) / 2 else left
            b.write(day, dx, first, c.dim)
            if (shape == STACK && on == Pop.Colon) b.fill(dx + day.cols + 1, first - 2, 2, 2, c.pop)
            calendarTap(when {
                shape == BESIDE -> RectF(x0 + (dx - 2) * p, 0f, w, if (pair) y0 + (first + 1) * p else h)
                shape == LINE && pair -> RectF(0f, y0 + (end + 1) * p, x0 + (ringAt - 2) * p, h)
                else -> RectF(0f, y0 + (end + 1) * p, w, if (pair) y0 + (first + 1) * p else h)
            })
        }
    }
    ring?.write(b, if (shape == BESIDE || (shape == LINE && pair)) ringAt else left, if (!pair || shape == LINE) first else first + LIGHT_ROWS + LINE_GAP, c.dim, this)
    b.show(this, cx, cy, p)
}
