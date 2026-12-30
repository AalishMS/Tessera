package com.aalish.tessera.core.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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
    arc(x, y, r, start, sweep, width, track)
    if (f <= 0f) return
    arc(x, y, r, start, sweep * f, width, color)
    if (tip == null || !grainy) return
    if (dotted) {
        val step = 360f / ringMarks(r, width)
        val last = (sweep * f / step).roundToInt().coerceAtLeast(1) - 1
        arc(x, y, r, start + last * step, step * 0.6f, width, tip)
    } else {
        val bite = Math.toDegrees((width / r).toDouble()).toFloat()
        arc(x, y, r, start + max(0f, sweep * f - bite), min(bite, sweep * f), width, tip)
    }
}

/**
 * Column chart. [values] are 0..1 and [color] picks each column's colour. In dots and pixels every column is a stack of
 * marks with the unlit ones faintly visible when [ghost] is set.
 */
fun Scene.columns(r: RectF, values: List<Float>, gap: Float = 6f, ghost: Boolean = true, color: (Int) -> Int) {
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
    values.forEachIndexed { i, v ->
        val left = r.left + i * (bw + gap) + (bw - cell * (lanes - 1 + MARK)) / 2 + cell * MARK / 2
        val lit = (v.coerceIn(0f, 1f) * rows).roundToInt().coerceAtLeast(1)
        grid(lanes, rows, cell * MARK) { a, b, put ->
            if (b < lit || ghost) put(left + a * cell, r.bottom - cell * MARK / 2 - b * step, if (b < lit) color(i) else c.track)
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

/**
 * Draws [block] at one sample per cell and repaints the result as dots or pixels, for illustrations such as the moon that
 * are easier to draw smoothly first. In the smooth look it simply draws.
 */
fun Scene.gridded(r: RectF, cell: Float = pitch, block: Scene.() -> Unit) {
    if (!grainy) { block(); return }
    val cols = (r.width() / cell).toInt().coerceAtLeast(1)
    val rows = (r.height() / cell).toInt().coerceAtLeast(1)
    val fine = 4
    val big = Bitmap.createBitmap(cols * fine, rows * fine, Bitmap.Config.ARGB_8888)
    val left = r.centerX() - cols * cell / 2
    val top = r.centerY() - rows * cell / 2
    onto(Canvas(big).apply { scale(fine / cell, fine / cell); translate(-left, -top) }, block)
    val small = Bitmap.createScaledBitmap(big, cols, rows, true)
    val px = IntArray(cols * rows).also { small.getPixels(it, 0, cols, 0, 0, cols, rows) }
    if (small !== big) small.recycle()
    big.recycle()
    grid(cols, rows, cell * if (dotted) MARK else 1f) { i, j, put ->
        val v = px[j * cols + i]
        if (v ushr 24 >= 110) put(left + (i + 0.5f) * cell, top + (j + 0.5f) * cell, v or (0xFF shl 24))
    }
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
