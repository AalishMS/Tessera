package com.aalish.tessera.widgets.time

import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min

private val NUMBERS = listOf(
    "twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
)
private fun hourWord(h: Int) = NUMBERS[h % 12]
private val nextAlarm = alarmOption(true, "grid")

/** The time written out. Redrawn every minute, since none of it can tick natively. */
val clockWordsSpec = WidgetSpec(
    id = "clock_words", name = "Word clock", category = Category.Time,
    blurb = "The time lit up in a grid of letters, or written the way you would say it.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("grid", "Letter grid"), StyleSpec("phrase", "Spoken")),
    options = listOf(nextAlarm),
    needs = setOf(Need.Alarm), refresh = Refresh.Minute,
) {
    val words = spoken(d.now)
    description = words.joinToString(" ")
    whole(Action.Alarms)
    when {
        style != "phrase" && lettersFit() -> letterGrid(alarmText(nextAlarm))
        else -> lines(words, alarmText(nextAlarm))
    }
}

/** "Ten past ten", to the nearest five minutes. */
private fun spoken(t: ZonedDateTime): List<String> {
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
    return w.mapIndexed { i, x -> if (i == 0) x.replaceFirstChar { it.uppercase() } else x }
}

/** Every way of breaking [words] into consecutive lines. */
private fun breaks(words: List<String>): List<List<List<String>>> {
    if (words.size <= 1) return listOf(listOf(words))
    val rest = breaks(words.drop(1))
    return rest.map { listOf(listOf(words[0])) + it } + rest.map { listOf(listOf(words[0]) + it[0]) + it.drop(1) }
}

/** Sets the words as large as the box allows, choosing the line breaks that give the biggest type. The full stop pops. */
private fun Scene.lines(spoken: List<String>, alarm: String?) {
    val a = area
    val small = (s * 0.085f).coerceIn(13f, 17f)
    if (alarm != null && h >= 130 && alarmWidth(alarm, small) <= a.width()) {
        alarmLine(alarm, a.left, a.bottom, small)
        a.bottom -= digitH(small, 500, Voice.Label) + small * 0.8f
    }
    val wt = 600
    val lh = if (grainy) 1.12f else 1.04f
    val words = spoken.dropLast(1) + (spoken.last() + ".")
    val capEm = digitH(100f, wt) / 100f
    var best: List<List<String>> = listOf(words)
    var size = 0f
    for (b in breaks(words)) {
        // Descenders need room below the last baseline, ascenders above the first.
        val tall = a.height() / (b.size * lh + 0.12f) * capEm
        val fits = b.minOf { fit(it.joinToString(" "), a.width() * 0.985f, tall, wt) }
        if (fits > size * 1.02f) { size = fits; best = b }
    }
    val cap = digitH(size, wt)
    val block = cap + (best.size - 1) * size * lh
    var y = a.top + (a.height() - block) / 2 + cap
    for (line in best) {
        // Each word starts where it would in the whole line, so the measured width holds.
        var before = ""
        for (word in line) {
            val joins = word == "past" || word == "to"
            text(word, a.left + measure(before, size, wt, Voice.Display), y, size, if (joins && !grainy) c.dim else c.text, weight = wt, voice = Voice.Display) { t, i -> t[i] == '.' }
            before += "$word "
        }
        y += size * lh
    }
}

// ---- letter grid -------------------------------------------------------------------------------------------------

private val GRID = listOf(
    "IT", "IS", "HALF", "TEN", "QUARTER", "TWENTY", "FIVE", "PAST", "TO",
    "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN", "TWELVE", "OCLOCK",
)
/** Words that can be lit together and would run into each other without a letter between them. */
private val SPACED = setOf(1, 2, 7, 9, 21)
private const val FILLER = "AXKBDGMRCJLUWYVEPZQS"

/** [word] says which of [GRID] each letter belongs to, -1 for filler. */
private class Layout(val rows: List<String>, val word: List<IntArray>)

/** Flows the words into rows of [cols] letters, padding with filler, and remembers whose letters they are. */
private fun flow(cols: Int): Layout {
    val rows = ArrayList<StringBuilder>()
    val own = ArrayList<ArrayList<Int>>()
    var n = 0
    fun filler() = FILLER[(n++ * 7 + rows.size * 3) % FILLER.length]
    fun newRow() { rows += StringBuilder(); own += ArrayList<Int>() }
    fun pad() { while (rows.last().length < cols) { rows.last().append(filler()); own.last() += -1 } }
    newRow()
    GRID.forEachIndexed { i, word ->
        val gap = if (i in SPACED && rows.last().isNotEmpty()) 1 else 0
        if (rows.last().length + gap + word.length > cols) { pad(); newRow() }
        else if (gap == 1) { rows.last().append(filler()); own.last() += -1 }
        rows.last().append(word)
        repeat(word.length) { own.last() += i }
    }
    pad()
    return Layout(rows.map { it.toString() }, own.map { it.toIntArray() })
}

/** The word of the hour in [GRID]. */
private fun hourIndex(t: ZonedDateTime) = 9 + (t.hour + (if (t.minute / 5 * 5 > 30) 1 else 0) + 11) % 12

private fun litWords(t: ZonedDateTime): Set<Int> {
    val m = t.minute / 5 * 5
    val on = hashSetOf(0, 1, hourIndex(t))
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

private fun Scene.gridFit(foot: Float = 8f): GridFit {
    val inset = pad * 0.7f
    val gw = w - inset * 2
    val gh = h - inset * 2 - foot
    var best: GridFit? = null
    for (cols in 7..26) {
        val l = flow(cols)
        val px = gw / cols
        val py = min(gh / l.rows.size, px * 1.5f)
        val size = min(px * 0.88f, py * 0.86f)
        if (best == null || size > best.size * 1.01f) best = GridFit(l, px, py, size)
    }
    return best!!
}

/** Capitals at 10 units stand as tall as lower case at 14, which is as small as the grid is allowed to go. */
private fun Scene.lettersFit() = gridFit().size >= 10f

/** A wall of letters in which the words of the current time are lit and the hour pops. Four dots count the minutes past the five. */
private fun Scene.letterGrid(alarm: String?) {
    val inset = pad * 0.7f
    // With an alarm the last line has it on the right and the dots on the left, and the letters make room for it.
    val small = (s * 0.075f).coerceIn(12.5f, 15f)
    val fits = if (alarm != null && h >= 130 && alarmWidth(alarm, small) + 60 <= w - inset * 2) gridFit(18f).takeIf { it.size >= 10f } else null
    val g = fits ?: gridFit()
    val rows = g.layout.rows
    val gh = rows.size * g.py
    val top = if (fits != null) (h - 22f - gh) / 2 else (h - 9f - gh) / 2
    // Grid letters round to whole pixels, so round down or neighbours would touch.
    val size = fit("0", 1e6f, g.size * digitH(100f, 600) / 100f, 600)
    // At this size a letter of dots gives off little light, so lit ones close up into solid strokes.
    val solid = dotted && textCell(size, 600) < 1.7f
    val on = litWords(d.now)
    val hour = hourIndex(d.now)
    for ((r, row) in rows.withIndex()) {
        val y = top + g.py * (r + 0.5f)
        for ((i, ch) in row.withIndex()) {
            val word = g.layout.word[r][i]
            textMid(ch.toString(), inset + g.px * (i + 0.5f), y, size, when (word) { hour -> c.pop; in on -> c.text; else -> c.faint }, Align.Center, if (word in on) 700 else 500, if (solid && word in on) Voice.Label else Voice.Display, font = if (solid && word in on) "pixel" else null)
        }
    }
    val extra = d.now.minute % 5
    val dy = top + gh + (h - top - gh) / 2
    val step = max(9f, g.px * 0.7f)
    // Under the first and the last column of letters.
    val edge = inset + (g.px - measure("M", size, 600, Voice.Display)) / 2
    val x0 = if (fits != null) edge + 1.9f else cx - 1.5f * step
    for (i in 0 until 4) marks(floatArrayOf(crisp(x0 + i * step), crisp(dy)), 2, 3.8f, if (i < extra) c.text else c.track)
    if (fits != null) alarmLine(alarm!!, w - edge, dy + digitH(small, 500, Voice.Label) / 2, small, Align.End)
}
