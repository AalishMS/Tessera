package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// A grid with known positions, so that plots, labels and holes for text can agree on where every mark is.

/** [x0],[y0] is the centre of the top left mark and [mark] the size of one. */
internal class Board(val pitch: Float, val cols: Int, val rows: Int, val x0: Float, val y0: Float, val mark: Float = pitch * MARK) {
    fun x(i: Int) = x0 + i * pitch
    fun y(j: Int) = y0 + j * pitch
    fun col(x: Float) = ((x - x0) / pitch).roundToInt().coerceIn(0, cols - 1)
}

/**
 * A grid of about [target] units per cell that starts on the left edge of [r] and stands on its bottom edge. The pitch is
 * the whole number of pixels near [target] that leaves the least space over on the right.
 */
internal fun Scene.board(r: RectF, target: Float): Board {
    val px = (target * u).roundToInt().coerceAtLeast(2)
    val best = (max(2, px - 1)..px + 1).minBy { p -> val cell = p / u; val free = r.width() - cell * MARK; free - floor(free / cell + 0.01f) * cell }
    val cell = best / u
    val m = markOf(cell)
    val cols = (floor((r.width() - m) / cell + 0.01f).toInt() + 1).coerceAtLeast(1)
    val rows = (floor((r.height() - m) / cell + 0.01f).toInt() + 1).coerceAtLeast(1)
    return Board(cell, cols, rows, crisp(r.left) + m / 2, crisp(r.bottom - m - (rows - 1) * cell) + m / 2, m)
}

/** Size of a mark in a grid of [cell]: whole pixels for squares, so their edges stay sharp. */
internal fun Scene.markOf(cell: Float): Float = if (blocky) crisp(cell * MARK).coerceAtLeast(1 / u) else cell * MARK

/** Paints every cell of [b]; [color] gets the column and the row from the top, and returns 0 for a hole. */
internal fun Scene.fill(b: Board, color: (Int, Int) -> Int) {
    val by = LinkedHashMap<Int, ArrayList<Float>>()
    for (j in 0 until b.rows) for (i in 0 until b.cols) {
        val ink = color(i, j)
        if (ink != 0) by.getOrPut(ink) { ArrayList() }.run { add(b.x(i)); add(b.y(j)) }
    }
    for ((ink, xy) in by) marks(xy.toFloatArray(), xy.size, b.mark, ink)
}

/** True when the mark at [i],[j] would touch one of [holes]. */
internal fun Board.under(i: Int, j: Int, holes: List<RectF>): Boolean {
    val m = pitch * 0.5f
    return holes.any { x(i) + m > it.left && x(i) - m < it.right && y(j) + m > it.top && y(j) - m < it.bottom }
}

/** Font size whose dots or pixels are [cell] wide, or 0 when the user's font is not on a grid. */
internal fun Scene.sizeForCell(cell: Float): Float = textCell(400f).let { if (it <= 0f) 0f else cell * 400f / it }

/** Largest cell of whole pixels with which [cols] x [rows] fit the box. */
internal fun Scene.cellFor(maxW: Float, maxH: Float, cols: Float, rows: Float): Float =
    floor(min(maxW / cols, maxH / rows) * u + 0.01f).coerceAtLeast(1f) / u

/** Label size of at most [size] at which [t] really fits [maxW]; grid fonts snap down instead of to the nearest size. */
internal fun Scene.snug(t: String, maxW: Float, size: Float, weight: Int = 500, floor: Float = 11f): Float =
    if (measure(t, size, weight) <= maxW) size else min(size, fit(t, maxW, 999f, weight, Voice.Label)).coerceAtLeast(floor)

/** [t] with a round pop mark in front of it, centred on [x]: "this one is now" where nothing bigger can say so. */
internal fun Scene.nowLabel(t: String, x: Float, base: Float, size: Float, align: Align = Align.Center) {
    val r = 2.4f
    val lead = r * 2 + 4
    val tw = measure(t, size, 700)
    val left = if (align == Align.Center) x - (tw + lead) / 2 else x
    circle(left + r, base - digitH(size, 700, Voice.Label) / 2, r, c.pop)
    text(t, left + lead, base, size, c.text, weight = 700)
}

/** Like [snug] for a word that may be large: the display face, or the label face once it gets small. */
internal fun Scene.snugShow(t: String, maxW: Float, size: Float, weight: Int = 600): Pair<Float, Voice> {
    val big = min(size, fit(t, maxW, 999f, weight, Voice.Display))
    return if (big >= 15f && show(big) == Voice.Display) big to Voice.Display else snug(t, maxW, min(size, 17f), weight) to Voice.Label
}
