package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.meter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Marks that stand for days, weeks and years, shared by the date faces.

/** [n] marks in rows. [x0], [y0] is the centre of the first one. */
internal class Field(val n: Int, val cols: Int, val x0: Float, val y0: Float, val dx: Float, val dy: Float, val size: Float) {
    fun x(i: Int) = x0 + dx * (i % cols)
    fun y(i: Int) = y0 + dy * (i / cols)
}

private fun Scene.down(v: Float) = if (blocky) floor(v * u + 0.01f) / u else v

/**
 * Lays [n] marks out so that rows and columns are as evenly spaced as possible and the outer marks touch the edges of
 * [r]. In pixels every step is a whole number of device pixels. [cols] limits the column counts to choose from.
 */
internal fun Scene.fieldIn(n: Int, r: RectF, cols: Iterable<Int> = 1..n, fill: Float = if (grainy) MARK else 0.72f): Field {
    var best: Field? = null
    var top = -1f
    for (k in cols) {
        if (k > n) continue
        val rows = ceil(n / k.toFloat()).toInt()
        val fx = r.width() / (k - 1 + fill)
        val fy = r.height() / (rows - 1 + fill)
        val dx = down(min(fx, fy * 1.3f))
        val dy = down(min(fy, fx * 1.3f))
        val m = down(min(dx, dy) * fill).coerceAtLeast(1 / u)
        val cw = (k - 1) * dx + m
        val ch = (rows - 1) * dy + m
        val full = (n - (rows - 1) * k) / k.toFloat()
        val score = min(dx, dy) / max(dx, dy).coerceAtLeast(0.01f) * (cw / r.width()).pow(2) * (ch / r.height()).pow(2) * (0.8f + 0.2f * full)
        if (score > top) {
            top = score
            val left = r.left + (r.width() - cw) / 2
            val up = r.top + (r.height() - ch) / 2
            best = Field(n, k, (if (blocky) crisp(left) else left) + m / 2, (if (blocky) crisp(up) else up) + m / 2, dx, dy, m)
        }
    }
    return best ?: Field(n, n, r.left, r.top, 1f, 1f, 1f)
}

/** Paints [f], one colour at a time. In the smooth look mark [big] is a little larger; on a grid all marks are equal. */
internal fun Scene.paint(f: Field, big: Int = -1, color: (Int) -> Int) {
    val by = LinkedHashMap<Int, ArrayList<Int>>()
    for (i in 0 until f.n) if (grainy || i != big) color(i).let { if (it != 0) by.getOrPut(it) { ArrayList() }.add(i) }
    for ((col, ids) in by) {
        val xy = FloatArray(ids.size * 2)
        ids.forEachIndexed { j, i -> xy[j * 2] = f.x(i); xy[j * 2 + 1] = f.y(i) }
        marks(xy, xy.size, f.size, col)
    }
    if (!grainy && big in 0 until f.n) circle(f.x(big), f.y(big), min(f.size * 0.64f, min(f.dx, f.dy) * 0.49f), color(big))
}

/**
 * A number that says what a small field of marks counts: left of it when [r] is long, above it otherwise. Returns the
 * room it leaves for the marks.
 */
internal fun Scene.counted(r: RectF, n: String, unit: String): RectF {
    val us = 12f
    if (r.width() >= r.height() * 1.5f) {
        val foot = if (r.height() >= 44) digitH(us, 500, Voice.Label) + 9 else 0f
        val size = fitInk(n, r.width() * 0.3f, r.height() - foot)
        val dh = digitH(size, 700)
        val top = r.centerY() - (dh + foot) / 2
        text(n, r.left - if (grainy) 0f else size * 0.03f, top + dh, size, c.text, weight = 700, voice = Voice.Display)
        if (foot > 0f) text(unit, r.left, top + dh + foot, us, c.dim)
        return RectF(r.left + max(ink(n, size), if (foot > 0f) measure(unit, us) else 0f) + 14, r.top, r.right, r.bottom)
    }
    val size = fitInk(n, r.width() * 0.62f, r.height() * 0.28f)
    val dh = digitH(size, 700)
    val nw = ink(n, size)
    text(n, r.left - if (grainy) 0f else size * 0.03f, r.top + dh, size, c.text, weight = 700, voice = Voice.Display)
    if (r.width() - nw - 6 >= measure(unit, us)) text(unit, r.left + nw + 6, r.top + dh, us, c.dim)
    return RectF(r.left, r.top + dh + (r.height() * 0.12f).coerceIn(6f, 12f), r.right, r.bottom)
}

/** Spent, now, still to come: the colours every count of days uses. */
internal fun Scene.spent(i: Int, now: Int): Int = when { i < now -> c.text; i == now -> c.pop; else -> c.track }

/** One row of [n] marks from edge to edge of [left]..[right], at most [most] across. */
internal fun Scene.markRow(n: Int, left: Float, right: Float, mid: Float, most: Float, color: (Int) -> Int) {
    val w = right - left
    val m = down(min(most, w / (n - 1 + 0.8f) * 0.8f)).coerceAtLeast(1 / u)
    val dx = down((w - m) / (n - 1))
    val x = left + (w - (n - 1) * dx - m) / 2
    paint(Field(n, n, (if (blocky) crisp(x) else x) + m / 2, (if (blocky) crisp(mid - m / 2) + m / 2 else mid), dx, dx, m), color = color)
}

/** One mark of [size] whose centre is near [x], [y]: the single spot of colour on a face. */
internal fun Scene.spot(x: Float, y: Float, size: Float, color: Int = c.pop) {
    val m = if (blocky) crisp(size).coerceAtLeast(1 / u) else size
    val px = if (blocky) crisp(x - m / 2) + m / 2 else x
    val py = if (blocky) crisp(y - m / 2) + m / 2 else y
    marks(floatArrayOf(px, py), 2, m, color)
}

/** What is left, or gone, as a bar. Smooth it is one line of colour; on a grid only the last lit mark has the colour. */
internal fun Scene.level(r: RectF, frac: Float) = meter(r, frac, if (grainy) c.text else c.pop, tip = c.pop)

/** The larger of [size] and a step down, whichever shows [t] whole. */
internal fun Scene.whole(t: String, size: Float, room: Float, weight: Int, least: Float = 12f): Float =
    if (measure(t, size, weight) <= room) size else fit(t, room, 1e6f, weight, Voice.Label).coerceIn(least, size)

/** Side of one cell of display text at [size] in dots and pixels, else 0. */
internal fun Scene.cellAt(size: Float, weight: Int = 700): Float = if (grainy) textCell(size, weight) else 0f

/** A mark that belongs beside a number set at [size]: one of its own dots, or a dot in proportion. */
internal fun Scene.spotSize(size: Float, weight: Int = 700): Float {
    val cell = cellAt(size, weight)
    return (if (cell <= 0f) digitH(size, weight) * 0.12f else if (dotted) cell * 0.86f else cell).coerceIn(4f, 18f)
}

/** Grid letters carry an empty column on their right; this is [w] with room for it to hang over the edge. */
private fun Scene.hang(t: String, w: Float, weight: Int, voice: Voice): Float {
    val cell = textCell(1000f, weight, voice)
    if (cell <= 0f) return w
    val cols = measure(t, 1000f, weight, voice) / cell
    return w * cols / (cols - 1).coerceAtLeast(1f)
}

/** [Scene.fit] that lets ink, not letter spacing, reach the edge. */
internal fun Scene.fitInk(t: String, maxW: Float, maxH: Float, weight: Int = 700, voice: Voice = Voice.Display) = fit(t, hang(t, maxW, weight, voice), maxH, weight, voice)

/** [Scene.fitClock] that lets ink, not letter spacing, reach the edge. */
internal fun Scene.fitClockInk(p: String, maxW: Float, maxH: Float, weight: Int = 700, voice: Voice = Voice.Display) =
    fitClock(p, hang(if (p == "d") "28" else format(p), maxW, weight, voice), maxH, weight, voice)

/** Width of the ink of [t]. */
internal fun Scene.ink(t: String, size: Float, weight: Int = 700, voice: Voice = Voice.Display) = measure(t, size, weight, voice) - textCell(size, weight, voice)

/** Where to put the anchor of centred or right-aligned text at [size] so that its ink, not its spacing, lands on [x]. */
internal fun Scene.optical(x: Float, size: Float, align: Align, weight: Int = 700, voice: Voice = Voice.Display): Float =
    x + textCell(size, weight, voice) * when (align) { Align.Start -> 0f; Align.Center -> 0.5f; Align.End -> 1f }

/** Unlit cells over [r] on the same grid as text at [size] that starts at [left] with its baseline at [base]. */
internal fun Scene.board(r: RectF, size: Float, left: Float, base: Float, color: Int = c.track, weight: Int = 700) {
    val k = cellAt(size, weight)
    if (k <= 0f) return
    val x0 = crisp(left)
    val y0 = crisp(base)
    // Tolerant of an edge that is off by a rounded pixel.
    val e = 0.25f
    val i0 = ceil((r.left - x0) / k - e).toInt(); val i1 = floor((r.right - x0) / k + e).toInt()
    val j0 = ceil((r.top - y0) / k - e).toInt(); val j1 = floor((r.bottom - y0) / k + e).toInt()
    if (i1 <= i0 || j1 <= j0) return
    val xy = FloatArray((i1 - i0) * (j1 - j0) * 2)
    var n = 0
    for (j in j0 until j1) for (i in i0 until i1) { xy[n++] = x0 + (i + 0.5f) * k; xy[n++] = y0 + (j + 0.5f) * k }
    marks(xy, n, if (dotted) k * 0.86f else crisp(k * MARK).coerceAtLeast(1 / u), color)
}
