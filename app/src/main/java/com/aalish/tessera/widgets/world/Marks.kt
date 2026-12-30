package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.columns
import com.aalish.tessera.core.draw.lattice
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Boards of marks shared by the phone, body and media faces.

/** Number of marks [pitch] apart that fit in [length]. */
internal fun marksIn(length: Float, pitch: Float): Int = ((length - pitch * MARK) / pitch + 0.01f).toInt() + 1

/** The pitch near [want] at which whole marks run exactly from edge to edge of [length]. */
internal fun pitchFor(length: Float, want: Float): Float = length / (((length / want + 1 - MARK).roundToInt()).coerceAtLeast(2) - 1 + MARK)

/** The tip of a gauge in [tone]. Where the accent is the pop, a gauge that warns keeps its own colour to the end. */
internal fun Scene.tipOf(tone: Int): Int = if (c.pop == c.accent) tone else c.pop

/** A mark that is lit but not the loudest thing: bright when something else pops, quieter when the accent is the pop. */
internal val Scene.lit: Int get() = if (c.pop != c.accent) c.text else mix(c.accent, c.track, 0.3f)
/** Halfway between lit and off. */
internal val Scene.half: Int get() = mix(lit, c.track, if (c.pop != c.accent) 0.58f else 0.55f)

/**
 * Fills [r] with marks and lights [frac] of them, so the board can be read to a single mark. The last lit one takes [tip].
 * It fills column by column from the left, or row by row from the bottom when [up] is set. Marks start at the left edge
 * and stand on the bottom edge of [r].
 */
internal fun Scene.board(r: RectF, frac: Float, want: Float = pitch, color: Int = c.accent, tip: Int = c.pop, up: Boolean = false) {
    val p = pitchFor(r.width(), want)
    val rows = marksIn(r.height(), p).coerceAtLeast(1)
    val cols = marksIn(r.width(), p)
    val n = lights(cols * rows, frac)
    lattice(RectF(r.left, r.bottom - (rows - 1 + MARK) * p - 0.02f, r.right + 0.02f, r.bottom), p) { i, j, _, _ ->
        val at = if (up) (rows - 1 - j) * cols + i else i * rows + rows - 1 - j
        if (at == n - 1) tip else if (at < n) color else c.track
    }
}

/** How many of [total] marks stand for [frac]: never none for a little, never all for almost. */
internal fun lights(total: Int, frac: Float): Int = when {
    frac <= 0f -> 0
    frac >= 1f -> total
    else -> (total * frac).roundToInt().coerceIn(1, max(1, total - 1))
}

private val DIGITS = listOf(
    ".###.#...##...##...##...##...#.###.", "..#...##....#....#....#....#...###.", ".###.#...#....#...#...#...#...#####", "#####...#...#...###.....##...#.###.",
    "...#...##..#.#.#..#.#####...#....#.", "######....####.....#....##...#.###.", "..##..#...#....####.#...##...#.###.", "#####....#...#...#...#....#....#...",
    ".###.#...##...#.###.#...##...#.###.", ".###.#...##...#.####....#...#..##..",
)

/** Marks a number is wide when written on a lattice; it is seven high. Digits are five wide with one between. */
internal fun digitCols(t: String) = t.length * 6 - 1

/** Whether the mark at [x],[y] belongs to the number [t], counted from its top left. */
internal fun digitAt(t: String, x: Int, y: Int): Boolean {
    if (x < 0 || y !in 0..6 || x % 6 == 5) return false
    return DIGITS[(t.getOrNull(x / 6) ?: return false).digitToIntOrNull() ?: return false][y * 5 + x % 6] == '#'
}

/**
 * [size], or less, so that [t] is no wider than [maxW]. Grid faces round to whole cells and can round back up past the
 * edge, so this measures every step instead of working the size out.
 */
internal fun Scene.snug(t: String, maxW: Float, size: Float, weight: Int = 500, floor: Float = 11f): Float {
    var s = size
    while (s > floor && measure(t, s, weight) > maxW) s = max(floor, s - 0.5f)
    return s
}

/** [snug] in the face [show] picks for the result. */
internal fun Scene.snugShow(t: String, maxW: Float, size: Float, weight: Int = 600, floor: Float = 12f): Pair<Float, Voice> {
    var s = size
    while (s > floor && measure(t, s, weight, show(s)) > maxW) s = max(floor, s - 0.5f)
    return s to show(s)
}

/** Names for the last [n] days ending today: "Thu" when a bar has room for it, else "T". */
internal fun Scene.dayLabels(n: Int, width: Float): List<String> {
    val long = width / n.coerceAtLeast(1) >= 30
    return List(n) { i -> format("EEE", d.now.minusDays((n - 1 - i).toLong())).let { if (long) it else it.take(1) } }
}

/**
 * Bars from edge to edge, with [hot] as the one that pops. [mark] is a reference value: a dashed line in the smooth look,
 * while in dots and pixels the bars that reach it are brighter than those that do not.
 */
internal fun Scene.barChart(r: RectF, values: List<Float>, labels: List<String>?, hot: Int, top: Float, mark: Float? = null) {
    val n = values.size
    if (n == 0 || r.width() < 10) return
    val plot = RectF(r.left, r.top, r.right, r.bottom - if (labels != null) 18f else 0f)
    val scale = max(top, 1f)
    var gap = plot.width() / n * 0.36f
    if (grainy) {
        // Bars and the gaps between them share one pitch, so the whole chart is a single lattice.
        val want = pitch * 1.1f
        val gaps = if (n > 12) 0..0 else 1..2
        var best = Float.MAX_VALUE
        var cell = 0f
        for (k in 1..9) for (e in gaps) {
            val p = plot.width() / (n * (k + e) - e - 1 + MARK)
            if (((k - 1 + MARK) * p / want).roundToInt() != k || p > pitch * 1.75f || abs(p - want) >= best) continue
            best = abs(p - want); cell = p; gap = (e + 1 - MARK) * p
        }
        if (cell > 0) plot.top = plot.bottom - (marksIn(plot.height(), cell) - 1 + MARK) * cell - 0.02f
    } else if (mark != null && mark <= scale) {
        val y = plot.bottom - plot.height() * mark / scale
        var x = plot.left
        while (x < plot.right) { line(x, y, min(x + 3f, plot.right), y, 1.2f, c.faint); x += 7f }
    }
    columns(plot, values.map { it / scale }, gap) { i -> if (values[i] <= 0f) c.track else if (i == hot) c.pop else if (grainy && mark != null && values[i] < mark) half else lit }
    val bw = (plot.width() - gap * (n - 1)) / n
    labels?.forEachIndexed { i, t ->
        if (t.isNotEmpty()) text(t, plot.left + i * (bw + gap) + bw / 2, r.bottom, 11.5f, if (i == hot) c.text else c.dim, Align.Center, if (i == hot) 700 else 500)
    }
}
