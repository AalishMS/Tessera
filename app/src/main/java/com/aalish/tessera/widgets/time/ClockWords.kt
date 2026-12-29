package com.aalish.tessera.widgets.time

import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min

private val NUMBERS = listOf(
    "twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
    "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
)
private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty")

private fun hourWord(h: Int) = NUMBERS[h % 12]
private fun numberWord(n: Int) = if (n < 20) NUMBERS[n] else TENS[n / 10] + if (n % 10 > 0) "-" + NUMBERS[n % 10] else ""

/** The time written out. Redrawn every minute, since none of it can tick natively. */
val clockWordsSpec = WidgetSpec(
    id = "clock_words", name = "Word clock", category = Category.Time,
    blurb = "The time the way you would say it, or lit up in a grid of letters.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("phrase", "Spoken"), StyleSpec("exact", "To the minute"), StyleSpec("grid", "Letter grid")),
    refresh = Refresh.Minute,
) {
    val (words, hero) = spoken(d.now)
    description = words.joinToString(" ")
    whole(Action.Alarms)
    when {
        style == "grid" && lettersFit() -> letterGrid()
        style == "exact" -> exact()
        else -> lines(words, hero)
    }
}

/** "Ten past ten", to the nearest five minutes. Returns the words and the index of the hour. */
private fun spoken(t: ZonedDateTime): Pair<List<String>, Int> {
    val r = (t.minute * 60 + t.second + 150) / 300 * 5
    val h = hourWord(t.hour + if (r > 30) 1 else 0)
    val w = when (r) {
        0, 60 -> listOf(h, "o'clock")
        5 -> listOf("five", "past", h)
        10 -> listOf("ten", "past", h)
        15 -> listOf("quarter", "past", h)
        20 -> listOf("twenty", "past", h)
        25 -> listOf("twenty-five", "past", h)
        30 -> listOf("half", "past", h)
        35 -> listOf("twenty-five", "to", h)
        40 -> listOf("twenty", "to", h)
        45 -> listOf("quarter", "to", h)
        50 -> listOf("ten", "to", h)
        else -> listOf("five", "to", h)
    }
    return w.mapIndexed { i, x -> if (i == 0) x.replaceFirstChar { it.uppercase() } else x } to w.lastIndexOf(h)
}

/** Every way of breaking [words] into consecutive lines. */
private fun breaks(words: List<String>): List<List<List<String>>> {
    if (words.size <= 1) return listOf(listOf(words))
    val rest = breaks(words.drop(1))
    return rest.map { listOf(listOf(words[0])) + it } + rest.map { listOf(listOf(words[0]) + it[0]) + it.drop(1) }
}

/** Sets the words as large as the box allows, choosing the line breaks that give the biggest type. */
private fun Scene.lines(words: List<String>, hero: Int) {
    val a = area
    val wt = 600
    val lh = 1.04f
    var best: List<List<String>> = listOf(words)
    var bestSize = 0f
    for (b in breaks(words)) {
        val widest = b.maxOf { measure(it.joinToString(" "), 100f, wt, Voice.Display) } * 1.02f
        // Descenders need room below the last baseline, ascenders above the first.
        val size = min(a.width() / widest * 100f, a.height() / (b.size * lh + 0.12f))
        if (size > bestSize * 1.02f) { bestSize = size; best = b }
    }
    val size = bestSize
    val cap = digitH(size, wt)
    val block = cap + (best.size - 1) * size * lh
    var y = a.top + (a.height() - block) / 2 + cap
    var i = 0
    for (line in best) {
        // Each word starts where it would in the whole line, so the measured width holds.
        var before = ""
        for (word in line) {
            text(word, a.left + measure(before, size, wt, Voice.Display), y, size, if (i == hero) c.accent else c.text, weight = wt, voice = Voice.Display)
            before += "$word "
            i++
        }
        y += size * lh
    }
}

/** The hour as the hero and the exact minutes beneath it: "Ten" over "oh nine". */
private fun Scene.exact() {
    val a = area
    val t = d.now
    val hour = hourWord(t.hour).replaceFirstChar { it.uppercase() }
    val mins = when {
        t.minute == 0 -> "o'clock"
        t.minute < 10 -> "oh " + NUMBERS[t.minute]
        else -> numberWord(t.minute)
    }
    val part = when (t.hour) { in 5..11 -> "in the morning"; in 12..16 -> "in the afternoon"; in 17..20 -> "in the evening"; else -> "at night" }
    val both = "$hour $mins"
    // Measured as it is drawn: each word in its own weight, in the display face.
    val line100 = measure(hour, 100f, 700, Voice.Display) + measure(" ", 100f, 600, Voice.Display) + measure(mins, 100f, 400, Voice.Display)
    // A hair under the full width: a line that fits exactly is cut with an ellipsis by rounding.
    val lineFit = a.width() / line100 * 98f
    if (wide && h < 112 && lineFit >= a.height() * 0.42f) {
        // One line: the hour, then the minutes after it.
        val size = min(min(lineFit, fit(both, 1e6f, a.height() * 0.5f, 600)), a.height() * 0.62f)
        val x = a.left + text(hour, a.left, cy + digitH(size, 700) / 2, size, c.accent, weight = 700, voice = Voice.Display) + measure(" ", size, 600, Voice.Display)
        text(mins, x, cy + digitH(size, 700) / 2, size, c.text, weight = 400, voice = Voice.Display, maxW = a.right - x)
        return
    }
    val showPart = h >= 150 && w >= 110
    val ps = 13f
    val partH = if (showPart) ps * 1.9f else 0f
    val hs = min(fit(hour, a.width(), 1e6f, 700), (a.height() - partH) * 0.52f)
    val ms = min(fit(mins, a.width(), 1e6f, 400), hs * 0.62f).coerceAtMost((a.height() - partH) * 0.3f)
    val hc = digitH(hs, 700)
    val block = hc + hs * 0.34f + ms * 0.9f
    val top = a.top + (a.height() - partH - block) / 2
    text(hour, a.left - hs * 0.03f, top + hc, hs, c.accent, weight = 700, voice = Voice.Display)
    text(mins, a.left, top + hc + hs * 0.34f + ms * 0.72f, ms, c.text, weight = 400, voice = Voice.Display)
    if (showPart) text(part, a.left + 1, a.bottom - 1, ps, c.dim, maxW = a.width())
}

// ---- letter grid -------------------------------------------------------------------------------------------------

private val GRID = listOf(
    "IT", "IS", "HALF", "TEN", "QUARTER", "TWENTY", "FIVE", "PAST", "TO",
    "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN", "TWELVE", "OCLOCK",
)
/** Words that can be lit together and would run into each other without a letter between them. */
private val SPACED = setOf(1, 2, 7, 9, 21)
private const val FILLER = "AXKBDGMRCJLUWYVEPZQS"

private class Layout(val cols: Int, val rows: List<String>, val lit: List<BooleanArray>)

/** Flows the words into rows of [cols] letters, padding with filler, and marks the letters of the [on] words. */
private fun flow(cols: Int, on: Set<Int>): Layout {
    val rows = ArrayList<StringBuilder>()
    val lit = ArrayList<ArrayList<Boolean>>()
    var n = 0
    fun filler() = FILLER[(n++ * 7 + rows.size * 3) % FILLER.length]
    fun newRow() { rows += StringBuilder(); lit += ArrayList<Boolean>() }
    fun pad() { while (rows.last().length < cols) { rows.last().append(filler()); lit.last() += false } }
    newRow()
    GRID.forEachIndexed { i, word ->
        val gap = if (i in SPACED && rows.last().isNotEmpty()) 1 else 0
        if (rows.last().length + gap + word.length > cols) { pad(); newRow() }
        else if (gap == 1) { rows.last().append(filler()); lit.last() += false }
        rows.last().append(word)
        repeat(word.length) { lit.last() += i in on }
    }
    pad()
    return Layout(cols, rows.map { it.toString() }, lit.map { it.toBooleanArray() })
}

private fun litWords(t: ZonedDateTime): Set<Int> {
    val m = t.minute / 5 * 5
    val hour = (t.hour + if (m > 30) 1 else 0) % 12
    val on = hashSetOf(0, 1, 9 + (hour + 11) % 12)
    when (m) {
        0 -> on += 21
        5, 55 -> on += 6
        10, 50 -> on += 3
        15, 45 -> on += 4
        20, 40 -> on += 5
        25, 35 -> { on += 5; on += 6 }
        30 -> on += 2
    }
    if (m in 5..30) on += 7 else if (m > 30) on += 8
    return on
}

private class GridFit(val layout: Layout, val px: Float, val py: Float, val size: Float)

private fun Scene.gridFit(): GridFit {
    val inset = pad * 0.7f
    val gw = w - inset * 2
    val gh = h - inset * 2 - 8f
    var best: GridFit? = null
    for (cols in 7..26) {
        val l = flow(cols, litWords(d.now))
        val px = gw / cols
        val py = min(gh / l.rows.size, px * 1.5f)
        val size = min(px * 0.88f, py * 0.86f)
        if (best == null || size > best.size * 1.01f) best = GridFit(l, px, py, size)
    }
    return best!!
}

/** Capitals at 10 units stand as tall as lower case at 14, which is as small as the grid is allowed to go. */
private fun Scene.lettersFit() = gridFit().size >= 10f

/** A wall of letters in which the words of the current time are lit. Four dots count the minutes past the five. */
private fun Scene.letterGrid() {
    val g = gridFit()
    val inset = pad * 0.7f
    val rows = g.layout.rows
    val gh = rows.size * g.py
    val top = (h - 9f - gh) / 2
    val size = g.size
    for ((r, row) in rows.withIndex()) {
        val y = top + g.py * (r + 0.5f)
        for ((i, ch) in row.withIndex()) {
            val on = g.layout.lit[r][i]
            textMid(ch.toString(), inset + g.px * (i + 0.5f), y, size, if (on) c.text else c.faint, Align.Center, if (on) 700 else 500, Voice.Display)
        }
    }
    val extra = d.now.minute % 5
    val dy = top + gh + (h - top - gh) / 2
    val step = max(9f, g.px * 0.7f)
    for (i in 0 until 4) circle(cx + (i - 1.5f) * step, dy, 1.9f, if (i < extra) c.accent else c.track)
}
