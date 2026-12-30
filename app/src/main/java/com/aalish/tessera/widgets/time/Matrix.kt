package com.aalish.tessera.widgets.time

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.lattice

// Lettering read as grid cells, for clocks that are one dot matrix from edge to edge.

/** Rows a digit is tall in the light and in the heavy lettering. */
internal const val LIGHT_ROWS = 8
internal const val HEAVY_ROWS = 10

/** The cells a line of text covers. The baseline runs under row [rise] - 1; rows after that hang below it. */
internal class CellText(val cols: Int, val rows: Int, val rise: Int, private val on: BooleanArray, private val char: IntArray) {
    fun lit(col: Int, row: Int) = col in 0 until cols && row in 0 until rows && on[row * cols + col]
    /** Index of the character that column [col] belongs to. */
    fun charAt(col: Int) = char[col]

    /** [k] times the size. [round] smooths the staircases (Scale2x and Scale3x); without it every cell becomes a block. */
    fun grown(k: Int, round: Boolean = true): CellText = when {
        k == 1 -> this
        !round -> CellText(cols * k, rows * k, rise * k, BooleanArray(cols * k * rows * k) { on[it / (cols * k) / k * cols + it % (cols * k) / k] }, IntArray(cols * k) { char[it / k] })
        k <= 3 -> CellText(cols * k, rows * k, rise * k, BooleanArray(cols * k * rows * k).also { out ->
            for (y in 0 until rows) for (x in 0 until cols) {
                val a = lit(x - 1, y - 1); val b = lit(x, y - 1); val c = lit(x + 1, y - 1)
                val d = lit(x - 1, y); val e = lit(x, y); val f = lit(x + 1, y)
                val g = lit(x - 1, y + 1); val h = lit(x, y + 1); val i = lit(x + 1, y + 1)
                val tl = d == b && d != h && b != f
                val tr = b == f && b != d && f != h
                val bl = h == d && h != f && d != b
                val br = f == h && f != b && h != d
                fun set(dx: Int, dy: Int, v: Boolean) { out[(y * k + dy) * cols * k + x * k + dx] = v }
                val z = k - 1
                for (dy in 0 until k) for (dx in 0 until k) set(dx, dy, e)
                if (tl) set(0, 0, d)
                if (tr) set(z, 0, f)
                if (bl) set(0, z, d)
                if (br) set(z, z, f)
                if (k == 3) {
                    if ((tl && e != c) || (tr && e != a)) set(1, 0, b)
                    if ((bl && e != a) || (tl && e != g)) set(0, 1, d)
                    if ((tr && e != i) || (br && e != c)) set(2, 1, f)
                    if ((br && e != g) || (bl && e != i)) set(1, 2, h)
                }
            }
        }, IntArray(cols * k) { char[it / k] })
        else -> grown(2).grown(k / 2)
    }
}

/** Reads [t] off the bundled grid font, one cell per dot. Null when the font lacks one of its letters. */
internal fun Scene.cellText(t: String, heavy: Boolean = false): CellText? {
    val f = Fonts.face(Fonts.family("pixel"), if (heavy) 700 else 400)
    val px = 6
    val p = Paint().apply { typeface = Fonts.typeface(ctx, f.font); textSize = px / f.cell; isLinearText = true; isSubpixelText = true }
    if (t.isBlank() || t.any { it != ' ' && !p.hasGlyph(it.toString()) }) return null
    val above = 13
    val all = above + 4
    val wide = (p.measureText(t) / px).toInt() + 2
    val b = Bitmap.createBitmap(wide * px, all * px, Bitmap.Config.ARGB_8888)
    Canvas(b).drawText(t, 0f, above * px.toFloat(), p)
    fun at(x: Int, y: Int) = b.getPixel(x * px + px / 2, y * px + px / 2) ushr 24 > 127
    val full = Array(all) { y -> BooleanArray(wide) { x -> at(x, y) } }
    b.recycle()
    val used = full.indices.filter { y -> full[y].any { it } }
    val left = (0 until wide).first { x -> full.any { it[x] } }
    val right = (0 until wide).last { x -> full.any { it[x] } }
    val top = minOf(used.first(), above - if (heavy) HEAVY_ROWS else LIGHT_ROWS)
    val bottom = maxOf(used.last(), above - 1)
    val cols = right - left + 1
    val rows = bottom - top + 1
    val starts = t.indices.map { (p.measureText(t, 0, it) / px + 0.5f).toInt() - left }
    return CellText(cols, rows, above - top, BooleanArray(cols * rows) { full[top + it / cols][left + it % cols] }, IntArray(cols) { c -> starts.indexOfLast { it <= c }.coerceAtLeast(0) })
}

/** Draws [t] with its baseline at [y] and its left edge at [x]. Each mark covers [share] of a cell of [pitch]. */
internal fun Scene.cells(t: CellText, x: Float, y: Float, pitch: Float, color: Int, share: Float = MARK, pop: (Int) -> Boolean = { false }) {
    for (on in listOf(false, true)) {
        val xy = FloatArray(t.cols * t.rows * 2)
        var n = 0
        for (r in 0 until t.rows) for (c in 0 until t.cols) if (t.lit(c, r) && pop(t.charAt(c)) == on) {
            xy[n++] = crisp(x) + (c + 0.5f) * pitch
            xy[n++] = crisp(y) + (r - t.rise + 0.5f) * pitch
        }
        marks(xy, n, pitch * share, if (on) c.pop else color)
    }
}

/** A display of [cols] x [rows] cells. Colour the cells first, then [show] it. Cells left at 0 are not there at all. */
internal class Board(val cols: Int, val rows: Int) {
    private val color = IntArray(cols * rows)

    operator fun set(col: Int, row: Int, value: Int) { if (col in 0 until cols && row in 0 until rows) color[row * cols + col] = value }
    operator fun get(col: Int, row: Int) = color[row * cols + col]

    fun fill(col: Int, row: Int, w: Int, h: Int, value: Int) { for (r in row until row + h) for (c in col until col + w) this[c, r] = value }

    /** Lights [t] with its left edge at [col] and its last row above the baseline at [base] - 1. */
    fun write(t: CellText, col: Int, base: Int, value: Int, popped: Int = value, pop: (Int) -> Boolean = { false }) {
        for (r in 0 until t.rows) for (c in 0 until t.cols) if (t.lit(c, r)) this[col + c, base - t.rise + r] = if (pop(t.charAt(c))) popped else value
    }

    fun show(scene: Scene, x: Float, y: Float, pitch: Float) {
        // A hair over the exact size, so rounding cannot lose the last row or column.
        val halfW = (cols - 1 + MARK) * pitch / 2 + 0.02f
        val halfH = (rows - 1 + MARK) * pitch / 2 + 0.02f
        scene.lattice(RectF(x - halfW, y - halfH, x + halfW, y + halfH), pitch) { i, j, _, _ -> if (i < cols && j < rows) this[i, j] else 0 }
    }
}
