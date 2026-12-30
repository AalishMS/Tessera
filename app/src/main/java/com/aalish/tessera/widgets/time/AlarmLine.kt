package com.aalish.tessera.widgets.time

import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.drawSprite
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.widgets.home.clockText
import java.time.Instant

// The next alarm, as a small line that any clock can find a place for. Faces decide where it goes and leave it out when
// there is no room. It never pops: the time does. A press on it falls through to the widget's own tap, which on every
// clock opens the alarms, so keep the calendar's tap zones clear of it.

/** On unless [on] is false or the style is one of [except], which are left bare until someone asks for more. */
internal fun alarmOption(on: Boolean = true, vararg except: String) = OptionSpec.Toggle("alarm", "Next alarm", on, except.toSet())

private const val DAY = 86_400_000L

/** "06:45", or "Thu 06:45" when that is more than a day away. Null when no alarm is set or the option is off. */
internal fun Scene.alarmText(option: OptionSpec.Toggle): String? {
    val at = d.nextAlarm ?: return null
    if (!cfg.flag(option.key, option.startsOn(style)) || at <= nowMs) return null
    if (at - nowMs <= DAY) return clockText(at)
    // The weekday goes away once the alarm comes within a day.
    staleAfter(Refresh.Hourly)
    return format("EEE", Instant.ofEpochMilli(at).atZone(d.now.zone)) + " " + clockText(at)
}

/** An alarm clock as tall as the digits of the grid fonts, so it reads as one more letter. */
private val BELLS = Sprite(
    ".##...##.",
    "##.###.##",
    "..#...#..",
    ".#..#..#.",
    ".#..##.#.",
    ".#.....#.",
    "..#...#..",
    ".#.###.#.",
)

/** Cells between the alarm clock and the time after it. */
private const val SPACE = 3

private fun Scene.alarmCell(size: Float) = if (grainy) textCell(size, 500, Voice.Label) else 0f

/** Width of [alarmLine]. */
internal fun Scene.alarmWidth(t: String, size: Float): Float {
    val cell = alarmCell(size)
    return (if (cell > 0) (BELLS.w + SPACE) * cell else size * 1.36f) + measure(t, size)
}

/** The alarm clock and [t] in the look's own marks, with the baseline at [y]. */
internal fun Scene.alarmLine(t: String, x: Float, y: Float, size: Float, align: Align = Align.Start, color: Int = c.dim) {
    val all = alarmWidth(t, size)
    val left = when (align) { Align.Start -> x; Align.Center -> x - all / 2; Align.End -> x - all }
    val cell = alarmCell(size)
    if (cell > 0) {
        val l = crisp(left)
        val b = crisp(y)
        drawSprite(BELLS, rectOf(l, b - BELLS.h * cell, BELLS.w * cell + 0.001f, BELLS.h * cell + 0.001f), color, color, color, dotted)
        text(t, l + (BELLS.w + SPACE) * cell, y, size, color)
    } else {
        icon("alarm", left + size * 0.56f, y - digitH(size, 500, Voice.Label) / 2, size * 1.16f, color)
        text(t, left + size * 1.36f, y, size, color)
    }
    announceAlarm(t)
}

private fun Scene.announceAlarm(t: String) { if ("Next alarm" !in description) description = "$description. Next alarm $t" }

/** The largest size up to [most] at which [alarmLine] is no wider than [maxW]. */
internal fun Scene.alarmFit(t: String, maxW: Float, most: Float): Float {
    var size = most
    while (size > 11f && alarmWidth(t, size) > maxW) size -= 0.5f
    return size
}

/** [alarmLine] in cells of a [Board]. */
internal class AlarmCells(val t: String, val text: CellText) {
    val cols get() = BELLS.w + SPACE + text.cols

    /** Lights it with its left edge at [col] and its last row above the baseline at [base] - 1. */
    fun write(b: Board, col: Int, base: Int, color: Int, scene: Scene) {
        BELLS.rows.forEachIndexed { r, row -> row.forEachIndexed { c, ch -> if (ch == '#') b[col + c, base - BELLS.h + r] = color } }
        b.write(text, col + BELLS.w + SPACE, base, color)
        scene.announceAlarm(t)
    }
}

/** The alarm in cells, or null when the grid font cannot write it. */
internal fun Scene.alarmCells(t: String?): AlarmCells? = t?.let { s -> cellText(s)?.let { AlarmCells(s, it) } }
