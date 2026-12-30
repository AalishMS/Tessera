package com.aalish.tessera.core.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Pieces that look different in each grain. Faces say what they mean (a meter, a dial, columns) and the look decides
// whether it comes out as a smooth bar, a string of dots or a row of blocks.

/**
 * A progress bar filled to [frac], growing right, or up when [r] is taller than wide. In dots and pixels the last lit
 * mark can take [tip], which is the usual place for the pop colour.
 */
fun Scene.meter(r: RectF, frac: Float, color: Int = c.accent, track: Int = c.track, tip: Int? = null) {
    val f = frac.coerceIn(0f, 1f)
    val across = r.width() >= r.height()
    val thick = min(r.width(), r.height())
    if (!grainy) {
        rect(r, track, thick / 2)
        if (f <= 0f) return
        val len = max(thick, max(r.width(), r.height()) * f)
        rect(if (across) RectF(r.left, r.top, r.left + len, r.bottom) else RectF(r.left, r.bottom - len, r.right, r.bottom), color, thick / 2)
        return
    }
    // Thick bars get several rows of marks rather than one row of giant ones.
    val rows = max(1, (thick / (if (blocky) pitch * 1.5f else pitch * 1.35f)).roundToInt())
    val cell = thick / (rows - 1 + MARK)
    val span = max(r.width(), r.height())
    val cols = max(2, ((span - cell * MARK) / cell).roundToInt() + 1)
    val step = (span - cell * MARK) / (cols - 1)
    val lit = if (f <= 0f) 0 else (cols * f).roundToInt().coerceIn(1, cols)
    grid(cols, rows, cell * MARK) { i, j, put ->
        val a = cell * MARK / 2 + i * step
        val b = cell * MARK / 2 + j * cell
        put(if (across) r.left + a else r.left + b, if (across) r.top + b else r.bottom - a, when { i == lit - 1 && tip != null -> tip; i < lit -> color; else -> track })
    }
}

/** Ring filled clockwise to [frac] from [start] over [sweep] degrees. [tip] colours the last lit mark in dots and pixels. */
fun Scene.dial(x: Float, y: Float, r: Float, width: Float, frac: Float, color: Int = c.accent, track: Int = c.track, tip: Int? = null, start: Float = 0f, sweep: Float = 360f) {
    val f = frac.coerceIn(0f, 1f)
    if (dotted) {
        // An open dial has a dot at both ends, so that it hangs level. Every dot is drawn once, in its own colour.
        val step = 360f / ringMarks(r, width)
        val closed = sweep >= 360f
        val n = if (closed) ringMarks(r, width) else floor(sweep / step + 0.01f).toInt() + 1
        val from = if (closed) (start / step).roundToInt() * step else start + (sweep - (n - 1) * step) / 2
        val lit = if (f <= 0f) 0 else (n * f).roundToInt().coerceIn(1, n)
        val plain = if (tip != null && lit > 0) lit - 1 else lit
        dotArc(x, y, r, from, step, plain, width, color)
        if (tip != null && lit > 0) dotArc(x, y, r, from + plain * step, step, 1, width, tip)
        dotArc(x, y, r, from + lit * step, step, n - lit, width, track)
        return
    }
    arc(x, y, r, start, sweep, width, track)
    if (f <= 0f) return
    // A square tip covers the end of the arc, which stops under its middle so that no lit cell looks out behind it.
    val half = if (tip != null && blocky) min(Math.toDegrees((width / r / 2).toDouble()).toFloat(), sweep * f) else 0f
    arc(x, y, r, start, sweep * f - half, width, color)
    if (tip == null || !blocky) return
    // One square block, as wide as the ring and on the ring's own cells. A wedge would leave ragged corners.
    val k = ringCell(width)
    val n = max(1, (width / k).roundToInt())
    val mid = ((r + width / 2) / k).roundToInt() * k - n * k / 2
    val at = Math.toRadians((start + sweep * f - half).toDouble())
    val left = crisp(x) + ((sin(at) * mid / k).toFloat() - n / 2f).roundToInt() * k
    val top = crisp(y) + ((-cos(at) * mid / k).toFloat() - n / 2f).roundToInt() * k
    rect(RectF(left, top, left + n * k, top + n * k), tip)
}

/**
 * Column chart. [values] are 0..1 and [color] picks each column's colour. In dots and pixels every column is a stack of
 * marks with the unlit ones faintly visible when [ghost] is set, and [line] is a level the columns are measured against,
 * drawn as a brighter row behind them.
 */
fun Scene.columns(r: RectF, values: List<Float>, gap: Float = 6f, ghost: Boolean = true, line: Float? = null, color: (Int) -> Int) {
    if (values.isEmpty()) return
    val bw = (r.width() - gap * (values.size - 1)) / values.size
    if (!grainy) {
        values.forEachIndexed { i, v ->
            val x = r.left + i * (bw + gap)
            val bh = max(min(bw, 4f), r.height() * v.coerceIn(0f, 1f))
            rect(RectF(x, r.bottom - bh, x + bw, r.bottom), color(i), min(bw / 2, 7f))
        }
        return
    }
    val lanes = max(1, (bw / (pitch * 1.1f)).roundToInt())
    val cell = (bw / (lanes - 1 + MARK)).coerceAtMost(pitch * 1.8f)
    val rows = max(2, ((r.height() - cell * MARK) / cell).toInt() + 1)
    val step = (r.height() - cell * MARK) / (rows - 1)
    val level = if (line == null) -1 else (line.coerceIn(0f, 1f) * rows).roundToInt().coerceAtLeast(1) - 1
    values.forEachIndexed { i, v ->
        val left = r.left + i * (bw + gap) + (bw - cell * (lanes - 1 + MARK)) / 2 + cell * MARK / 2
        val lit = (v.coerceIn(0f, 1f) * rows).roundToInt().coerceAtLeast(1)
        grid(lanes, rows, cell * MARK) { a, b, put ->
            if (b < lit || ghost) put(left + a * cell, r.bottom - cell * MARK / 2 - b * step, if (b < lit) color(i) else if (b == level) c.dim else c.track)
        }
    }
}

/**
 * Fills [r] with an even grid of marks and asks [color] for each one: column, row, number of columns, number of rows.
 * Return 0 to leave a cell empty. In the smooth look the marks are small dots.
 */
fun Scene.lattice(r: RectF, pitch: Float = this.pitch, color: (Int, Int, Int, Int) -> Int) {
    val m = pitch * MARK
    val cols = ((r.width() - m) / pitch).toInt() + 1
    val rows = ((r.height() - m) / pitch).toInt() + 1
    if (cols < 1 || rows < 1) return
    val x0 = crisp(r.centerX() - (cols - 1) * pitch / 2)
    val y0 = crisp(r.centerY() - (rows - 1) * pitch / 2)
    grid(cols, rows, m) { i, j, put -> color(i, j, cols, rows).let { if (it != 0) put(x0 + i * pitch, y0 + j * pitch, it) } }
}

/** Share of a cell its mark covers. */
const val MARK = 0.8f

/** Walks a grid and paints all marks of one colour in one call. */
private inline fun Scene.grid(cols: Int, rows: Int, size: Float, each: (Int, Int, (Float, Float, Int) -> Unit) -> Unit) {
    val by = LinkedHashMap<Int, Marks>()
    val put = { x: Float, y: Float, color: Int -> by.getOrPut(color) { Marks(cols * rows) }.add(x, y) }
    for (j in 0 until rows) for (i in 0 until cols) each(i, j, put)
    for ((color, m) in by) marks(m.xy, m.n, size, color)
}

private class Marks(max: Int) {
    val xy = FloatArray(max * 2)
    var n = 0
    fun add(x: Float, y: Float) { if (n + 1 < xy.size) { xy[n++] = x; xy[n++] = y } }
}
