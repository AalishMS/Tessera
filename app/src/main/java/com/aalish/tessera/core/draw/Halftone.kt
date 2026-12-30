package com.aalish.tessera.core.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import com.aalish.tessera.core.color.tone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Pictures redrawn as dots, pixels or black and white. All three crop [b] to fill [r] like Scene.image and keep to
 * [shape]. They work from one colour per cell of a small averaged copy, so the cost follows the number of cells, not
 * the size of the photo.
 */

/** One averaged colour per cell of a grid laid over the shape. [px] is row by row. */
private class Cells(val cols: Int, val rows: Int, val left: Float, val top: Float, val cw: Float, val ch: Float, val px: IntArray) {
    val size get() = cols * rows
    fun x(i: Int) = left + (i % cols + 0.5f) * cw
    fun y(i: Int) = top + (i / cols + 0.5f) * ch
}

private const val MAX_CELLS = 9000

/** The part of [r] the shape lets through. */
private fun window(r: RectF, shape: Path) = RectF().also { shape.computeBounds(it, true); if (!it.intersect(r)) it.setEmpty() }

/** [b] scaled to exactly [w] x [h] so that [from], a rectangle in the same space as [r], fills it. Halves first, so nothing is skipped. */
private fun shrink(b: Bitmap, r: RectF, from: RectF, w: Int, h: Int): Bitmap {
    var src = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    val k = max(r.width() / b.width, r.height() / b.height)
    // Source pixels under one target pixel.
    var over = min(from.width() / w, from.height() / h) / k
    while (over > 2f && min(src.width, src.height) > 2) {
        src = Bitmap.createScaledBitmap(src, max(1, src.width / 2), max(1, src.height / 2), true)
        over /= 2
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val left = r.centerX() - b.width * k / 2
    val top = r.centerY() - b.height * k / 2
    val m = Matrix()
    m.setScale(b.width * k / src.width, b.height * k / src.height)
    m.postTranslate(left - from.left, top - from.top)
    m.postScale(w / from.width(), h / from.height())
    Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

private fun cells(b: Bitmap, r: RectF, shape: Path, size: Float, inset: Float = 0f): Cells? {
    val f = window(r, shape).apply { inset(inset, inset) }
    if (f.width() < 2f || f.height() < 2f) return null
    // Whole cells from edge to edge, so the grid sits evenly in the panel. A cell may be a hair off square.
    val at = max(size, sqrt(f.width() * f.height() / MAX_CELLS))
    val cols = (f.width() / at).roundToInt().coerceAtLeast(1)
    val rows = (f.height() / at).roundToInt().coerceAtLeast(1)
    val s = shrink(b, r, f, cols * 2, rows * 2)
    val raw = IntArray(cols * rows * 4).also { s.getPixels(it, 0, cols * 2, 0, 0, cols * 2, rows * 2) }
    val px = IntArray(cols * rows) { i ->
        val a = (i / cols) * 2 * cols * 2 + (i % cols) * 2
        var red = 0; var green = 0; var blue = 0
        for (j in intArrayOf(a, a + 1, a + cols * 2, a + cols * 2 + 1)) { val c = raw[j]; red += c shr 16 and 255; green += c shr 8 and 255; blue += c and 255 }
        0xFF000000.toInt() or (red / 4 shl 16) or (green / 4 shl 8) or (blue / 4)
    }
    return Cells(cols, rows, f.left, f.top, f.width() / cols, f.height() / rows, px)
}

/** Tells whether a point is inside the shape. Works on a grid eight times finer than a unit. */
private class Inside(shape: Path) {
    private val k = 8f
    private val region = Region().also { rg ->
        val p = Path().also { shape.transform(Matrix().apply { setScale(k, k) }, it) }
        val f = RectF().also { p.computeBounds(it, true) }
        rg.setPath(p, Region(f.left.toInt() - 1, f.top.toInt() - 1, f.right.toInt() + 2, f.bottom.toInt() + 2))
    }
    fun has(x: Float, y: Float) = region.contains((x * k).roundToInt(), (y * k).roundToInt())
    /** Whether a dot of radius [d] fits, near enough. */
    fun fits(x: Float, y: Float, d: Float): Boolean {
        val e = d * 0.72f
        return has(x - d, y) && has(x + d, y) && has(x, y - d) && has(x, y + d) && has(x - e, y - e) && has(x + e, y - e) && has(x - e, y + e) && has(x + e, y + e)
    }
}

private fun luma(c: Int) = ((c shr 16 and 255) * 0.299f + (c shr 8 and 255) * 0.587f + (c and 255) * 0.114f) / 255f

/** The dark and light ends of a picture, ignoring stray extremes. A flat picture is not stretched into noise. */
private fun ends(l: FloatArray, low: Float = 0.02f, high: Float = 0.985f): Pair<Float, Float> {
    val s = l.sortedArray()
    val a = s[((s.size - 1) * low).toInt()]
    val z = s[((s.size - 1) * high).toInt()]
    val room = 0.3f - (z - a)
    return if (room <= 0) a to z else (a - room * a) to (z + room * (1 - a))
}

/** Lifts each cell away from the average of its neighbourhood, so shapes survive being drawn with a few dozen dots. */
private fun crisp(g: Cells, l: FloatArray, reach: Int, amount: Float): FloatArray {
    // Running sums make the averages cheap at any reach.
    val sum = FloatArray((g.cols + 1) * (g.rows + 1))
    val row = g.cols + 1
    for (y in 0 until g.rows) for (x in 0 until g.cols) sum[(y + 1) * row + x + 1] = l[y * g.cols + x] + sum[y * row + x + 1] + sum[(y + 1) * row + x] - sum[y * row + x]
    return FloatArray(g.size) { i ->
        val x = i % g.cols; val y = i / g.cols
        val x0 = max(0, x - reach); val x1 = min(g.cols, x + reach + 1)
        val y0 = max(0, y - reach); val y1 = min(g.rows, y + reach + 1)
        val mean = (sum[y1 * row + x1] - sum[y0 * row + x1] - sum[y1 * row + x0] + sum[y0 * row + x0]) / ((x1 - x0) * (y1 - y0))
        (l[i] + (l[i] - mean) * amount).coerceIn(0f, 1f)
    }
}

/** A gentle S through 0, 0.5 and 1. */
private fun curve(v: Float, amount: Float): Float { val s = v * v * (3 - 2 * v); return v + (s - v) * amount }

/**
 * A dot-matrix picture. Every cell of a grid [pitch] units apart becomes a dot whose size follows the brightness of the
 * picture there. Light [ink] makes bright parts big, dark ink makes dark parts big, so the picture is never a negative.
 * [paper] fills [shape] first, unless it is transparent. With [pop], a subject that stands out by its colour or its
 * brightness takes that colour; a picture with no such subject stays in one ink.
 */
fun Scene.halftone(b: Bitmap, r: RectF, shape: Path, pitch: Float, ink: Int, paper: Int, pop: Int? = null) {
    if (paper ushr 24 > 0) path(shape, paper)
    // The grid stops short of the edge: a cut or crowded row of dots there looks like a mistake.
    val g = cells(b, r, shape, pitch, pitch * 0.7f) ?: return
    val light = ink.tone() > 50
    val raw = FloatArray(g.size) { luma(g.px[it]) }
    val (lo, hi) = ends(raw)
    val span = (hi - lo).coerceAtLeast(0.01f)
    for (i in raw.indices) raw[i] = ((raw[i] - lo) / span).coerceIn(0f, 1f)
    // Half of the way to an even spread of tones: a dark sea or a pale sky would otherwise be one flat patch.
    val order = raw.sortedArray()
    val even = FloatArray(g.size) { i -> raw[i] * 0.55f + 0.45f * order.binarySearch(raw[i]).let { if (it < 0) -it - 1 else it } / (g.size - 1).coerceAtLeast(1) }
    val l = crisp(g, even, 3, 0.75f)
    val full = min(g.cw, g.ch) * 0.47f
    // On some backdrops the accent is all but the ink, and a subject in it would sink into the dots around it.
    val hot = if (pop == null || near(pop, ink)) null else subject(g, raw)
    val inside = Inside(shape)
    // Empty cells keep a speck, which is what makes it read as a display and not as spots.
    val speck = full * 0.24f
    val quiet = fade(ink, 0.45f)
    for (i in l.indices) {
        val x = g.x(i); val y = g.y(i)
        if (!inside.fits(x, y, full)) continue
        val d = full * (if (light) l[i].pow(0.9f) else (1 - l[i]).pow(0.72f))
        when {
            // The subject stays solid whichever way the ink runs: bright means big here even on light paper.
            hot != null && hot[i] -> circle(x, y, full * (0.5f + 0.5f * l[i]), pop!!)
            d <= speck -> circle(x, y, speck, quiet)
            else -> circle(x, y, d, ink)
        }
    }
}

private fun near(a: Int, b: Int): Boolean {
    fun d(shift: Int) = Math.abs((a shr shift and 255) - (b shr shift and 255))
    return d(16) + d(8) + d(0) < 60
}

private fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or (((c ushr 24) * a).toInt() shl 24)

/** The cells that take the pop colour: one joined patch that is most of what stands out, or null. */
private fun subject(g: Cells, l: FloatArray): BooleanArray? {
    val hsv = FloatArray(3)
    val hue = FloatArray(g.size)
    val strong = FloatArray(g.size) { i ->
        android.graphics.Color.colorToHSV(g.px[i], hsv)
        hue[i] = hsv[0]
        hsv[1] * hsv[2]
    }
    /**
     * The largest patch of [on], if it is the size of a subject, little of [on] lies elsewhere and it is no piece of
     * ground that runs out of the frame. A [loud] colour, a red mountain say, may be larger and touch the frame, but
     * then nearly all of it has to be in that one patch.
     */
    fun patch(on: BooleanArray, most: Float, loud: Boolean = false): BooleanArray? {
        val p = biggest(g, on)
        val n = p.count { it }
        val cut = p.indices.count { p[it] && (it % g.cols == 0 || it % g.cols == g.cols - 1 || it / g.cols == 0 || it / g.cols == g.rows - 1) }
        return p.takeIf { n >= g.size * 0.008f && n <= g.size * most && n >= on.count { it } * (if (loud) 0.9f else 0.75f) && (loud || cut <= sqrt(n.toFloat()) * 0.4f) }
    }
    val top = strong.sortedArray()[((g.size - 1) * 0.985f).toInt()]
    if (top > 0.3f) {
        // Average direction of the strongest hues, then everything close to it.
        var sx = 0.0; var sy = 0.0
        for (i in strong.indices) if (strong[i] >= top) { sx += Math.cos(Math.toRadians(hue[i].toDouble())); sy += Math.sin(Math.toRadians(hue[i].toDouble())) }
        val main = Math.toDegrees(Math.atan2(sy, sx)).toFloat()
        val on = BooleanArray(g.size) { i -> strong[i] > top * 0.45f && Math.abs(((hue[i] - main + 540) % 360) - 180) < 28 }
        ((if (top > 0.4f) patch(on, 0.5f, loud = true) else null) ?: patch(on, 0.27f))?.let { return it }
    }
    return patch(BooleanArray(g.size) { l[it] > 0.6f }, 0.1f)
}

private fun biggest(g: Cells, on: BooleanArray): BooleanArray {
    val group = IntArray(g.size)
    val queue = IntArray(g.size)
    var best = 0; var bestSize = 0; var n = 0
    for (start in on.indices) {
        if (!on[start] || group[start] != 0) continue
        n++
        var head = 0; var tail = 0
        queue[tail++] = start; group[start] = n
        while (head < tail) {
            val i = queue[head++]
            val cx = i % g.cols; val cy = i / g.cols
            for (y in max(0, cy - 1)..min(g.rows - 1, cy + 1)) for (x in max(0, cx - 1)..min(g.cols - 1, cx + 1)) {
                val j = y * g.cols + x
                if (on[j] && group[j] == 0) { group[j] = n; queue[tail++] = j }
            }
        }
        if (tail > bestSize) { bestSize = tail; best = n }
    }
    return BooleanArray(g.size) { best != 0 && group[it] == best }
}

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/**
 * The picture as square pixels about [cell] units wide, each the average of what it covers. With [colors] above zero it
 * uses only that many, picked from the picture, and mixes between them in an ordered pattern the way old games did.
 * Pixels are whole: the edge of a curved panel becomes steps. Returns that stepped outline, for anything drawn on top.
 */
fun Scene.pixelated(b: Bitmap, r: RectF, shape: Path, cell: Float, colors: Int = 0): Path {
    val edge = Path()
    val g = cells(b, r, shape, cell) ?: return edge
    val px = if (colors in 2 until g.size) dithered(g, colors) else g.px
    val inside = Inside(shape)
    for (i in px.indices) if (!inside.has(g.x(i), g.y(i))) px[i] = 0
    val small = Bitmap.createBitmap(g.cols, g.rows, Bitmap.Config.ARGB_8888)
    small.setPixels(px, 0, g.cols, 0, 0, g.cols, g.rows)
    // A new Paint smooths bitmaps unless told not to, and these need hard edges.
    canvas.drawBitmap(small, null, RectF(g.left, g.top, g.left + g.cw * g.cols, g.top + g.ch * g.rows), Paint().apply { isFilterBitmap = false })
    for (y in 0 until g.rows) {
        var x = 0
        while (x < g.cols) {
            val from = x
            while (x < g.cols && px[y * g.cols + x] != 0) x++
            if (x > from) edge.addRect(g.left + from * g.cw, g.top + y * g.ch, g.left + x * g.cw, g.top + (y + 1) * g.ch, Path.Direction.CW)
            x++
        }
    }
    return edge
}

private fun dithered(g: Cells, colors: Int): IntArray {
    val n = g.size
    // Brightness counts more than colour, as it does to the eye.
    val v = FloatArray(n * 3)
    val l = FloatArray(n) { luma(g.px[it]) }
    val (lo, hi) = ends(l, 0.01f, 0.99f)
    val gain = (1 / (hi - lo).coerceAtLeast(0.01f)).coerceAtMost(1.35f)
    val mid = (lo + hi) / 2
    val aim = mid + (0.5f - mid) * 0.35f
    for (i in 0 until n) {
        val c = g.px[i]
        v[i * 3] = (aim + (l[i] - mid) * gain).coerceIn(0f, 1f) * 1.5f
        v[i * 3 + 1] = ((c shr 16 and 255) / 255f - l[i]) * 1.12f
        v[i * 3 + 2] = ((c and 255) / 255f - l[i]) * 1.12f
    }
    fun dist(i: Int, p: FloatArray, k: Int): Float { val a = v[i * 3] - p[k * 3]; val e = v[i * 3 + 1] - p[k * 3 + 1]; val f = v[i * 3 + 2] - p[k * 3 + 2]; return a * a + e * e + f * f }

    // Start from colours far apart, so a small bright thing gets a colour of its own, then settle.
    val pal = FloatArray(colors * 3)
    val gap = FloatArray(n) { Float.MAX_VALUE }
    var next = l.indices.minBy { l[it] }
    for (k in 0 until colors) {
        for (j in 0..2) pal[k * 3 + j] = v[next * 3 + j]
        for (i in 0 until n) gap[i] = min(gap[i], dist(i, pal, k))
        next = gap.indices.maxBy { gap[it] }
    }
    val sum = FloatArray(colors * 4)
    repeat(6) {
        sum.fill(0f)
        for (i in 0 until n) {
            var best = 0; var bd = Float.MAX_VALUE
            for (k in 0 until colors) { val d = dist(i, pal, k); if (d < bd) { bd = d; best = k } }
            for (j in 0..2) sum[best * 4 + j] += v[i * 3 + j]
            sum[best * 4 + 3] += 1f
        }
        for (k in 0 until colors) if (sum[k * 4 + 3] > 0) for (j in 0..2) pal[k * 3 + j] = sum[k * 4 + j] / sum[k * 4 + 3]
    }
    val rgb = IntArray(colors) { k ->
        val y = pal[k * 3] / 1.5f
        val red = y + pal[k * 3 + 1]
        val blue = y + pal[k * 3 + 2]
        val green = (y - 0.299f * red - 0.114f * blue) / 0.587f
        fun byte(f: Float) = (f * 255).roundToInt().coerceIn(0, 255)
        0xFF000000.toInt() or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)
    }
    return IntArray(n) { i ->
        var a = 0; var ad = Float.MAX_VALUE
        for (k in 0 until colors) { val d = dist(i, pal, k); if (d < ad) { ad = d; a = k } }
        // The neighbour that, mixed with the nearest colour, comes closest to the real one.
        var z = a; var zt = 0f; var zd = ad
        for (k in 0 until colors) {
            if (k == a) continue
            var dot = 0f; var len = 0f
            for (j in 0..2) { val s = pal[k * 3 + j] - pal[a * 3 + j]; dot += s * (v[i * 3 + j] - pal[a * 3 + j]); len += s * s }
            // Far-apart colours make loud speckle, so leave those pairs alone.
            if (len < 1e-5f || len > 0.09f) continue
            // A trace of the other colour would leave lone pixels at every fourth step, so round it away.
            val t = (dot / len).coerceIn(0f, 0.5f).let { if (it < 0.16f) 0f else it }
            var d = 0f
            for (j in 0..2) { val e = v[i * 3 + j] - pal[a * 3 + j] - t * (pal[k * 3 + j] - pal[a * 3 + j]); d += e * e }
            if (d < zd) { zd = d; z = k; zt = t }
        }
        val step = (BAYER[(i / g.cols % 4) * 4 + i % g.cols % 4] + 0.5f) / 16
        rgb[if (step < zt) z else a]
    }
}

/** The picture in deep black and white: stretched to full range, reds a little darker, with a soft S-curve. */
fun Scene.mono(b: Bitmap, r: RectF, shape: Path, alpha: Float = 1f) {
    val f = window(r, shape)
    if (f.width() < 1f || f.height() < 1f) return
    // No finer than the photo itself or the screen.
    val k = min(max(u, 2f), 1 / max(r.width() / b.width, r.height() / b.height)).coerceAtLeast(0.5f)
    val w = (f.width() * k).roundToInt().coerceIn(1, 1600)
    val h = (f.height() * k).roundToInt().coerceIn(1, 1600)
    val s = shrink(b, r, f, w, h)
    val px = IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }
    fun grey(c: Int) = ((c shr 16 and 255) * 66 + (c shr 8 and 255) * 158 + (c and 255) * 32) shr 8
    val count = IntArray(256)
    for (c in px) count[grey(c)]++
    fun level(share: Float): Int { var left = (px.size * share).toInt(); for (i in 0..255) { left -= count[i]; if (left < 0) return i }; return 255 }
    val lo = min(level(0.005f), 60)
    val hi = max(level(0.995f), 170)
    val map = IntArray(256) { i -> val v = (curve(((i - lo) / (hi - lo).toFloat()).coerceIn(0f, 1f), 0.6f) * 255).roundToInt(); 0xFF000000.toInt() or (v shl 16) or (v shl 8) or v }
    for (i in px.indices) px[i] = map[grey(px[i])]
    s.setPixels(px, 0, w, 0, 0, w, h)
    image(s, f, shape, alpha)
}
