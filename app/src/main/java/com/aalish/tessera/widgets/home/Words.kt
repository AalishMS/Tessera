package com.aalish.tessera.widgets.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private const val HINT = "Try {day}, {date}, {month}, {year}, {time}, {battery}"

/** Fills in the live words people can write between braces. */
private fun Scene.live(t: String): String {
    if ("{time}" in t) staleAfter(Refresh.Minute)
    return t.replace("{day}", format("EEEE")).replace("{date}", format("d")).replace("{month}", format("MMMM")).replace("{year}", format("yyyy"))
        .replace("{time}", format(hourPattern("HH:mm", "h:mm"))).replace("{battery}", "${d.battery?.level ?: 0}%")
}

/** Your own words, as an LED sign or as bare lettering. */
val wordsSpec = WidgetSpec(
    id = "words", name = "Lettering", category = Category.Personal,
    blurb = "Your own words on an LED sign. They can hold live values.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("board", "Board"), StyleSpec("plain", "Plain")),
    options = listOf(
        OptionSpec.Text("text", "Words", "Good things take {day}", HINT, 2),
        OptionSpec.Choice("side", "Align", listOf("start" to "Left", "center" to "Center", "end" to "Right"), "start"),
        OptionSpec.Choice("hot", "In color", listOf("end" to "End mark", "first" to "First word", "last" to "Last word", "none" to "Nothing"), "end"),
    ),
    needs = setOf(Need.Battery), refresh = Refresh.Quarter,
    // Lettering sits on the wallpaper; a sign needs its panel.
    defaults = { it.copy(backdrop = if (it.style == "plain") Backdrop.Clear else Backdrop.Black, weight = 700) },
) {
    val t = live(cfg.opt("text", "Good things take {day}")).ifBlank { "Tap to write" }.trim()
    description = t
    tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner)
    val al = when (cfg.opt("side", "start")) { "center" -> Align.Center; "end" -> Align.End; else -> Align.Start }
    val hot = cfg.opt("hot", "end")
    if (style == "plain") plain(t, al, hot) else board(t, al, hot)
}

private fun Scene.plain(t: String, al: Align, hot: String) {
    val a = area
    val set = setWords(if (hot == "end" && t.last() !in ".!?") "$t." else t, a.width(), a.height(), 11f, 130f, 700)
    drawWords(set, a, a.centerY() - set.height / 2, align = al, weight = 700) { l, i, n ->
        when (hot) {
            "end" -> set.isEnd(l, i, n)
            "first" -> n == 0 && i < l.indexOf(' ').let { if (it < 0) l.length else it }
            "last" -> n == set.lines.lastIndex && i > l.lastIndexOf(' ')
            else -> false
        }
    }
}

// ---- board -------------------------------------------------------------------------------------------------------

/** Cells above the baseline, below it, and from one baseline to the next. */
private const val CAP = 8
private const val TAIL = 2
private const val LEAD = 11

/** A run of text read off a grid font, one flag per cell, with [CAP] rows above the baseline and [TAIL] below. */
private class Cells(val w: Int, val on: BooleanArray) {
    fun has(x: Int, y: Int) = x in 0 until w && y in 0 until CAP + TAIL && on[y * w + x]
}

/** Draws text in the look's own grid font large enough to look up every cell, and remembers each word. */
private class Reader(s: Scene) {
    private val k = 6
    private val paint = Paint().apply {
        val f = Fonts.face(Fonts.family(if (s.blocky) "pixel" else "dot"), if (s.blocky) 400 else 600)
        typeface = Fonts.typeface(s.ctx, f.font); textSize = k / f.cell; color = -1
    }
    private val seen = HashMap<String, Cells>()
    val space = (paint.measureText(" ") / k).roundToInt()

    fun read(t: String): Cells = seen.getOrPut(t) {
        // The last cell of every advance is the gap to the next letter.
        val cols = (paint.measureText(t) / k).roundToInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(cols * k, (CAP + TAIL) * k, Bitmap.Config.ARGB_8888)
        Canvas(b).drawText(t, 0f, (CAP * k).toFloat(), paint)
        Cells(cols, BooleanArray(cols * (CAP + TAIL)) { b.getPixel(it % cols * k + k / 2, it / cols * k + k / 2) ushr 24 > 128 }).also { b.recycle() }
    }
}


/** The first letter of [t] in the heavy dot font, cell by cell. */
internal fun Scene.letter(t: String): Sprite? {
    val f = Fonts.face(Fonts.family("dot"), 900)
    val k = 6
    val p = Paint().apply { typeface = Fonts.typeface(ctx, f.font); textSize = k / f.cell; color = -1 }
    val one = t.take(1).uppercase().ifBlank { return null }
    val cols = (p.measureText(one) / k).roundToInt() - 1
    if (cols < 2) return null
    val b = Bitmap.createBitmap(cols * k, 10 * k, Bitmap.Config.ARGB_8888)
    Canvas(b).drawText(one, 0f, 10f * k, p)
    return Sprite(*Array(10) { y -> String(CharArray(cols) { x -> if (b.getPixel(x * k + k / 2, y * k + k / 2) ushr 24 > 128) '#' else '.' }) }).also { b.recycle() }
}

/** One lattice of cells with the words lit in it, in the largest cells that let every word fit. */
private fun Scene.board(t: String, al: Align, hot: String) {
    val reader = Reader(this)
    val words = t.split(' ', '\n').filter { it.isNotEmpty() }
    val lastIndex = words.lastIndex
    // With no end mark of its own, the text gets a square one, two cells wide.
    val stop = hot == "end" && words.last().last() !in ".!?"
    fun len(i: Int) = reader.read(words[i]).w - 1 + if (i == lastIndex && stop) 3 else 0
    val edge = 2
    val all = RectF(0f, 0f, w, h)

    /** Word ranges per line, or null when a word is wider than the board. [force] keeps going regardless. */
    fun wrap(cols: Int, force: Boolean = false): List<IntRange>? {
        val out = ArrayList<IntRange>()
        var from = 0; var used = 0
        for (i in words.indices) {
            val need = len(i)
            if (need > cols && !force) return null
            if (i > from && used + 1 + reader.space + need > cols) { out += from until i; from = i; used = need }
            else used = if (i == from) need else used + 1 + reader.space + need
        }
        out += from..lastIndex
        return out
    }

    /** The colour of every cell with [lines] set on a board of [cols] x [rows]. */
    fun set(lines: List<IntRange>, cols: Int, rows: Int, bareCells: Boolean): IntArray {
        val color = IntArray(cols * rows)
        fun light(x: Int, y: Int, c: Int) { if (x in 0 until cols && y in 0 until rows) color[y * cols + x] = c }
        val top = (rows - (lines.size * LEAD - (LEAD - CAP))) / 2
        fun wide(r: IntRange) = r.sumOf { len(it) } + (r.last - r.first) * (reader.space + 1)
        // Without the lattice there is no frame to lean on, so the block moves in from the edge.
        val margin = if (bareCells) max(0, (cols - lines.maxOf { wide(it) }) / 2) else edge
        lines.forEachIndexed { n, range ->
            val wide = wide(range)
            var x = when (al) { Align.Start -> margin; Align.Center -> max(0, (cols - wide) / 2); Align.End -> max(0, cols - margin - wide) }
            val y = top + n * LEAD
            for (i in range) {
                val g = reader.read(words[i])
                val lit = hot == "first" && i == 0 || hot == "last" && i == lastIndex
                // The user's own full stop is the last letter's worth of cells in the last word.
                val mark = if (hot == "end" && i == lastIndex && !stop) (if (words[i].length > 1) reader.read(words[i].dropLast(1)).w else 0) else Int.MAX_VALUE
                for (v in 0 until CAP + TAIL) for (k in 0 until g.w) if (g.has(k, v)) light(x + k, y + v, if (lit || k >= mark) c.pop else c.text)
                x += g.w
                if (i == lastIndex && stop) for (v in 0..1) for (k in 0..1) light(x + k, y + CAP - 2 + v, c.pop)
                x += reader.space
            }
        }
        return color
    }

    val small = max(2f, floor(1.3f * u))
    var px = max(small, floor(h * u / (CAP + edge * 2)))
    while (true) {
        val p = px / u
        val cols = floor(w / p).toInt(); val rows = floor(h / p).toInt()
        val free = cols - edge * 2
        val room = max(1, (rows - edge * 2 + LEAD - CAP) / LEAD)
        val last = px <= small
        val fit = wrap(free)?.takeIf { it.size <= room }
        // As few lines as they need, but as even as they go. When even the smallest cells are too large, the end is cut.
        val lines = if (fit != null) (free * 2 / 5..free).firstNotNullOf { n -> wrap(n)?.takeIf { it.size == fit.size } } else if (last) wrap(free, true)!!.take(room) else null
        if (lines != null) {
            val shape = panelOutline(inset(all, p * 0.5f))
            val color = set(lines, cols, rows, px < 4f)
            val inside = Inside(shape)
            val x0 = cx - (cols - 1) * p / 2; val y0 = cy - (rows - 1) * p / 2
            // Rounded corners must not bite into a letter.
            if (last || color.indices.all { color[it] == 0 || inside.fits(x0 + it % cols * p, y0 + it / cols * p, p * 0.42f) }) {
                // Cells this small would blur into a grey sheet, so only the letters are drawn.
                display(all, shape, p, cols, rows, if (px < 4f) 0 else unlit) { i, j, _, _ -> color[j * cols + i] }
                return
            }
        }
        px--
    }
}
