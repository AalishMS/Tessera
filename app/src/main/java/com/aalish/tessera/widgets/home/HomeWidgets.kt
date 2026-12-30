package com.aalish.tessera.widgets.home

import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.SPRITES
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.lattice
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

val homeWidgets: List<WidgetSpec> = listOf(bentoSpec, glanceSpec, dockSpec, searchSpec, togglesSpec, tasksSpec, noteSpec, wordsSpec, diceSpec)

// ---- shared by the faces of this family --------------------------------------------------------------------------

/** The pop colour, unless it would vanish on a shape already filled with the accent or, as its opposite, fight with it. */
internal fun Scene.popOn(plain: Int): Int = if (c.pop == c.accent || cfg.pop == WidgetConfig.POP_CONTRAST) plain else c.pop

/** A small label that has to hold its own on a lit shape: dots cover little of a letter, so they are laid down three times. */
internal fun Scene.firm(t: String, x: Float, y: Float, size: Float, color: Int, align: Align = Align.Start, weight: Int = 600, maxW: Float = Float.MAX_VALUE) {
    repeat(if (dotted) 3 else 1) { text(t, x, y, size, color, align, weight, maxW = maxW) }
}

/** A dividing line in the marks of the look. Straight across or straight down. */
internal fun Scene.rule(x0: Float, y0: Float, x1: Float, y1: Float) {
    if (!grainy) { line(x0, y0, x1, y1, 1.2f, c.track); return }
    val size = crisp(1.6f).coerceAtLeast(1 / u)
    val step = crisp(size * if (blocky) 2f else 2.6f)
    val across = x1 - x0 > y1 - y0
    val n = (max(x1 - x0, y1 - y0) / step).toInt() + 1
    val from = crisp((if (across) (x0 + x1) else (y0 + y1)) / 2 - (n - 1) * step / 2) + size / 2
    val xy = FloatArray(n * 2)
    for (i in 0 until n) {
        xy[i * 2] = if (across) from + i * step else crisp(x0) + size / 2
        xy[i * 2 + 1] = if (across) crisp(y0) + size / 2 else from + i * step
    }
    marks(xy, xy.size, size, c.faint)
}

// ---- big words ---------------------------------------------------------------------------------------------------

/** Words broken into lines, with the size that makes them fill their box. */
internal class Setting(val lines: List<String>, val size: Float, val cap: Float, val step: Float) {
    /** From the top of the capitals to the last baseline. */
    val height get() = cap + (lines.size - 1) * step
}

/** Fewest lines at this width, then the narrowest width that still gives that many, so no line is left short. */
private fun breakLines(words: List<List<String>>, width: Float, len: (String) -> Float): List<String>? {
    fun greedy(room: Float): List<String>? {
        val out = ArrayList<String>()
        for (part in words) {
            var line = ""
            for (word in part) {
                if (len(word) > room) return null
                val next = if (line.isEmpty()) word else "$line $word"
                if (len(next) <= room) line = next else { out += line; line = word }
            }
            out += line
        }
        return out
    }
    val best = greedy(width) ?: return null
    var lo = width * 0.4f; var hi = width
    var pick = best
    repeat(7) { val m = (lo + hi) / 2; val g = greedy(m); if (g != null && g.size == best.size) { pick = g; hi = m } else lo = m }
    return pick
}

/**
 * The largest setting of [t] in the display font that fits [width] x [height], between [least] and [most]. In a grid font
 * the sizes tried are the ones whose cells are whole pixels, and lines keep one free cell between tails and tops.
 */
internal fun Scene.setWords(t: String, width: Float, height: Float, least: Float, most: Float, weight: Int = 600): Setting {
    val words = t.trim().split('\n').map { l -> l.split(' ').filter { it.isNotEmpty() } }
    val em = textCell(1000f, weight) / 1000f
    fun at(size: Float): Setting? {
        val lines = breakLines(words, width) { measure(it, size, weight, Voice.Display) } ?: return null
        return shape(lines, size, weight).takeIf { it.height + tail(it) <= height + 0.5f }
    }
    if (em > 0f) {
        var px = floor(most * u * em)
        while (px >= least * u * em - 0.26f && px >= 1.5f) { at(px / (u * em))?.let { return it }; px -= if (px > 3f) 1f else 0.5f }
    } else {
        var size = most
        while (size >= least) { at(size)?.let { return it }; size *= 0.965f }
    }
    // Too much text even at the smallest size: show what fits and end it honestly.
    val all = words.flatMap { it + "\n" }.dropLast(1)
    val out = ArrayList<String>()
    var line = ""
    for (word in all) {
        if (word == "\n") { out += line; line = ""; continue }
        val next = if (line.isEmpty()) word else "$line $word"
        if (line.isEmpty() || measure(next, least, weight, Voice.Display) <= width) line = next else { out += line; line = word }
    }
    out += line
    val s = shape(out, least, weight)
    val n = ((height - s.cap) / s.step + 1).toInt().coerceIn(1, out.size)
    return Setting(out.take(n).mapIndexed { i, l -> if (i == n - 1 && n < out.size) "$l…" else l }, least, s.cap, s.step)
}

private fun Scene.shape(lines: List<String>, size: Float, weight: Int): Setting {
    val cap = digitH(size, weight)
    val cell = textCell(size, weight)
    val step = if (cell > 0f) round(cap / cell + 3) * cell else cap * 1.42f
    return Setting(lines, size, cap, step)
}

private fun tail(s: Setting) = if (s.lines.last().any { it in "gjpqy," }) s.cap * 0.27f else 0f

/** Draws [s] with the top of its first line at [y]. [pop] gets the line, the character's index in it, and the line number. */
internal fun Scene.drawWords(s: Setting, r: RectF, y: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 600, pop: ((String, Int, Int) -> Boolean)? = null) {
    val x = when (align) { Align.Start -> r.left; Align.Center -> r.centerX(); Align.End -> r.right }
    s.lines.forEachIndexed { n, l ->
        text(l, x, y + s.cap + n * s.step, s.size, color, align, weight, Voice.Display, maxW = r.width() + 1, pop = pop?.let { f -> { str, i -> f(str, i, n) } })
    }
}

/** True for the mark that ends the text. */
internal fun Setting.isEnd(line: String, i: Int, n: Int) = n == lines.lastIndex && i == line.lastIndex && line[i] in ".!?"

// ---- one grid of cells -------------------------------------------------------------------------------------------

/** Tells which cells of a grid lie wholly inside a shape. */
internal class Inside(shape: Path) {
    private val k = 4f
    private val region = Region().also { rg ->
        val p = Path().also { shape.transform(android.graphics.Matrix().apply { setScale(k, k) }, it) }
        val f = RectF().also { p.computeBounds(it, true) }
        rg.setPath(p, Region(f.left.toInt() - 1, f.top.toInt() - 1, f.right.toInt() + 2, f.bottom.toInt() + 2))
    }
    fun fits(x: Float, y: Float, d: Float) = has(x - d, y - d) && has(x + d, y - d) && has(x - d, y + d) && has(x + d, y + d)
    private fun has(x: Float, y: Float) = region.contains((x * k).roundToInt(), (y * k).roundToInt())
}

/** Cells of a [display] that are off. On a tinted panel the usual track colour is loud enough to fight with the words. */
internal val Scene.unlit: Int get() = if (c.clear || cfg.backdrop == Backdrop.Black) c.track else c.track.alpha(0.5f)

/** [icon] with the left edge of its drawing, not of its box, at [left]. Sprites have empty columns that would indent it. */
internal fun Scene.iconFrom(name: String, left: Float, y: Float, size: Float, color: Int, fill: Boolean = false) {
    val s = if (grainy) SPRITES[name] else null
    val blank = s?.rows?.minOf { r -> r.indexOfFirst { it != '.' }.let { if (it < 0) r.length else it } } ?: 0
    val cell = if (s == null) 0f else max(1f, round(size * 0.94f * u / max(s.w, s.h))) / u
    icon(name, if (s == null) left + size / 2 else left + (s.w / 2f - blank) * cell, y, size, color, fill)
}

/**
 * A display of cells [p] apart that fills [r] as far as [shape] allows. [lit] gets a cell's column and row and the size of
 * the grid, and returns its colour or 0 for unlit. The grid has as many spare columns and rows as [cols] and [rows] need to
 * sit exactly in its middle.
 */
internal fun Scene.display(r: RectF, shape: Path, p: Float, cols: Int, rows: Int, off: Int = unlit, lit: (Int, Int, Int, Int) -> Int) {
    var nc = floor(r.width() / p).toInt()
    var nr = floor(r.height() / p).toInt()
    if (nc > cols && (nc - cols) % 2 != 0) nc--
    if (nr > rows && (nr - rows) % 2 != 0) nr--
    if (nc < 1 || nr < 1) return
    val x0 = r.centerX() - (nc - 1) * p / 2
    val y0 = r.centerY() - (nr - 1) * p / 2
    val inside = Inside(shape)
    val box = RectF(r.centerX() - nc * p / 2, r.centerY() - nr * p / 2, r.centerX() + nc * p / 2, r.centerY() + nr * p / 2)
    lattice(box, p) { i, j, _, _ -> if (!inside.fits(x0 + i * p, y0 + j * p, p * 0.42f)) 0 else lit(i, j, nc, nr).let { if (it != 0) it else off } }
}

/** [s] lit in the middle of a [display]. */
internal fun Scene.spriteField(s: Sprite, r: RectF, shape: Path, p: Float, ink: Int, pop: Int = ink) =
    display(r, shape, p, s.w, s.h) { i, j, nc, nr ->
        when (s.rows.getOrNull(j - (nr - s.h) / 2)?.getOrNull(i - (nc - s.w) / 2)) { '#' -> ink; 'o' -> pop; '+' -> c.dim; else -> 0 }
    }

/** The largest whole-pixel cell that gives [n] of them in [room]. */
internal fun Scene.cellFor(room: Float, n: Int): Float = max(1f, floor(room * u / n)) / u

internal fun inset(r: RectF, by: Float) = RectF(r.left + by, r.top + by, r.right - by, r.bottom - by)
internal fun square(x: Float, y: Float, side: Float) = RectF(x - side / 2, y - side / 2, x + side / 2, y + side / 2)
internal fun least(r: RectF) = min(r.width(), r.height())
