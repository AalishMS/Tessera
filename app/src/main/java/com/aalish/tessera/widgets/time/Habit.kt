package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.drawSprite
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.lit
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val habitIcons = listOf(
    "menu_book" to "Reading", "directions_run" to "Running", "fitness_center" to "Workout", "self_improvement" to "Meditation",
    "directions_walk" to "Walking", "pedal_bike" to "Cycling", "bedtime" to "Sleep", "water_drop" to "Water", "edit" to "Writing",
    "school" to "Study", "code" to "Coding", "piano" to "Music", "brush" to "Art", "medication" to "Medication", "eco" to "Plants",
    "smoke_free" to "No smoking", "favorite" to "Heart", "star" to "Star", "check" to "Tick",
)

/** One habit, ticked off day by day. A tap anywhere marks today; in the seven-day face each day has its own tap. */
val habitSpec = WidgetSpec(
    id = "habit", name = "Habit", category = Category.Personal,
    blurb = "One habit, one tap a day, and every day you kept it.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("heat", "Heatmap"), StyleSpec("week", "Seven days")),
    options = listOf(
        OptionSpec.Text("title", "Habit", "Read", "What do you want to do every day?"),
        OptionSpec.Choice("icon", "Icon", habitIcons, "menu_book"),
    ),
    refresh = Refresh.Daily,
) {
    val hb = habit()
    description = "${hb.title}, ${if (hb.today) "done today" else "not done today"}, ${hb.streak} ${plural(hb.streak, "day")} in a row"
    whole(hb.flip(d.today))
    val a = area
    when {
        w < 100 && h < 130 -> cell(hb)
        h < 120 -> strip(hb)
        else -> {
            val field = RectF(a.left, a.top + 32, a.right, a.bottom)
            // The seven-day face shows the streak in its own grid when it stacks into two rows.
            val stacked = style == "week" && (field.width() - 36f) / 7 < 30 && min((field.width() - 24f) / 4, (field.height() - 10f) / 2 - 17f) >= (field.width() - 36f) / 7 * 1.2f
            val counted = style == "week" && !stacked && field.height() >= 96
            head(hb, a, streak = !stacked && !counted)
            if (counted) countedWeek(hb, field) else if (style == "week") sevenDays(hb, field) else heat(hb, field)
        }
    }
}

private class Habit(val title: String, val icon: String, val streak: Int, val today: Boolean, val done: (LocalDate) -> Boolean) {
    fun flip(day: LocalDate): Action = Action.Flip("h:$day")
}

private fun Scene.habit(): Habit {
    val sample = d.sample && state.isEmpty()
    val today = d.today
    // A preview has no history: six days running, a gap, and a believable scatter before that.
    fun done(day: LocalDate): Boolean {
        if (day.isAfter(today)) return false
        if (!sample) return state["h:$day"] == "1"
        val back = ChronoUnit.DAYS.between(day, today).toInt()
        return when { back <= 5 -> true; back == 6 -> false; else -> noise(day.toEpochDay().toInt(), 7) < 0.68f }
    }
    var n = 0
    var day = if (done(today)) today else today.minusDays(1)
    while (n < 3660 && done(day)) { n++; day = day.minusDays(1) }
    val icon = cfg.opt("icon", "menu_book").takeIf { k -> habitIcons.any { it.first == k } } ?: "menu_book"
    return Habit(cfg.opt("title", "Read").trim().ifEmpty { "Habit" }, icon, n, done(today), ::done)
}

/** Icon and name on the left, the streak with its flame on the right. Returns the bottom of the line. */
private fun Scene.head(hb: Habit, a: RectF, streak: Boolean = true): Float {
    val ts = if (s >= 180) 16f else 14.5f
    val mid = a.top + 9
    icon(hb.icon, a.left + 9, mid, 20f, c.dim, true)
    var right = a.right
    if (streak && hb.streak > 0 && a.width() >= 110) {
        val nw = textMid("${hb.streak}", a.right, mid, 15.5f, c.text, Align.End, 700, Voice.Label)
        icon("local_fire_department", a.right - nw - 11, mid, 16f, c.dim, true)
        right = a.right - nw - 24
    }
    textMid(hb.title, a.left + 25, mid, ts, c.text, weight = 600, maxW = right - a.left - 25)
    return a.top + 18
}

/**
 * A week is a line of seven squares; as many weeks as fit, newest last. Weeks run as columns in a wide widget
 * and as rows in a tall one, whichever shows more of them.
 */
private fun Scene.heat(hb: Habit, r: RectF, popToday: Boolean = true) {
    val gap = if (min(r.width(), r.height()) >= 90) 3f else 2f
    val down = (r.height() - gap * 6) / 7
    val across = (r.width() - gap * 6) / 7
    // Columns of weeks unless the widget is tall enough that rows of weeks give the finer grid.
    val columns = down <= across || across < 8f
    val long = if (columns) r.width() else r.height()
    val across7 = if (columns) r.height() else r.width()
    val full = min(if (columns) down else across, 48f)
    // As many weeks as fit, or one more with slightly smaller cells: whichever leaves the same gap both ways.
    val fits = ((long + gap) / (full + gap)).toInt().coerceAtLeast(1)
    fun cellFor(n: Int) = min(full, (long - gap * (n - 1)) / n)
    fun uneven(n: Int): Float {
        val cl = cellFor(n)
        return abs((if (n > 1) (long - n * cl) / (n - 1) else 0f) - (across7 - cl * 7) / 6)
    }
    val weeks = if (uneven(fits + 1) < uneven(fits) && cellFor(fits + 1) >= 8f) fits + 1 else fits
    val cell = cellFor(weeks)
    // Spread so the grid meets both edges, but never so far that it falls apart.
    val step = cell + if (weeks > 1) min((long - weeks * cell) / (weeks - 1), cell * 0.6f) else 0f
    val short = cell + min((across7 - cell * 7) / 6, cell * 0.6f)
    val today = d.today
    val start = today.minusDays(((today.dayOfWeek.value - d.weekStart + 7) % 7).toLong())
    val rad = cell * 0.28f
    for (k in 0 until weeks) {
        for (i in 0 until 7) {
            val day = start.minusWeeks(k.toLong()).plusDays(i.toLong())
            val x = if (columns) r.right - cell - k * step else r.left + i * short
            val y = if (columns) r.top + i * short else r.bottom - cell - k * step
            if (day.isAfter(today)) {
                circle(x + cell / 2, y + cell / 2, max(1f, cell * 0.09f), c.track)
                continue
            }
            val on = hb.done(day)
            val now = popToday && day == today
            val color = if (on) (if (now) c.pop else lit) else c.track
            if (dotted) circle(x + cell / 2, y + cell / 2, cell / 2, color)
            else rect(RectF(x, y, x + cell, y + cell), color, if (blocky) 0f else rad)
            // Today waits with a small light in the middle until it is ticked.
            if (now && !on) (cell * 0.22f).let { e -> if (blocky) rect(RectF(x + cell / 2 - e, y + cell / 2 - e, x + cell / 2 + e, y + cell / 2 + e), c.pop) else circle(x + cell / 2, y + cell / 2, e, c.pop) }
        }
    }
}

/** A disc of marks with a tick cut out of it, and the empty ring it fills. */
private val TICKED = Sprite(
    "...#####...",
    "..#######..",
    ".#########.",
    "########.##",
    "#######..##",
    "##.###..###",
    "##..#..####",
    "###...#####",
    ".###.#####.",
    "..#######..",
    "...#####...",
)
private val OPEN = Sprite(
    "...#####...",
    "..#.....#..",
    ".#.......#.",
    "#.........#",
    "#.........#",
    "#.........#",
    "#.........#",
    "#.........#",
    ".#.......#.",
    "..#.....#..",
    "...#####...",
)

/** One of the last seven days as a disc that can be tapped to correct it. Today is the one that pops. */
private fun Scene.dayMark(hb: Habit, day: LocalDate, x: Float, y: Float, dd: Float) {
    val on = hb.done(day)
    val now = day == d.today
    val ink = if (on) (if (now) c.pop else lit) else if (now) c.pop else c.track
    if (grainy) drawSprite(if (on) TICKED else OPEN, RectF(x - dd / 2, y - dd / 2, x + dd / 2, y + dd / 2), ink, ink, ink, dotted)
    else if (on) {
        circle(x, y, dd / 2, ink)
        icon("check", x, y, dd * 0.6f, if (now) c.onPop else c.onAccent)
    } else {
        val sw = (dd * 0.075f).coerceIn(1.8f, 3.5f)
        ring(x, y, dd / 2 - sw / 2, sw, ink)
    }
    val name = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
    text(name, x, y + dd / 2 + 15.5f, 11.5f, if (now) c.text else c.dim, Align.Center, if (now) 700 else 500)
    tap(RectF(x - dd / 2 - 3, y - dd / 2 - 3, x + dd / 2 + 3, y + dd / 2 + 17), hb.flip(day), 12f)
}

/** The streak as a large number, with the week that ends it along the foot. */
private fun Scene.countedWeek(hb: Habit, r: RectF) {
    val dd = min((r.width() - 8f * 6) / 7, 40f)
    val step = (r.width() - dd) / 6
    for (i in 0 until 7) dayMark(hb, d.today.minusDays((6 - i).toLong()), r.left + dd / 2 + step * i, r.bottom - 16 - dd / 2, dd)
    streak(hb, RectF(r.left, r.top, r.right, r.bottom - 16 - dd - 18))
}

/** Days in a row as a large number in the middle of [r]'s height, with the words after it. */
private fun Scene.streak(hb: Habit, r: RectF) {
    val ns = fit("${hb.streak}", r.width() * 0.5f, min(r.height(), 84f), 700)
    val base = r.centerY() + digitH(ns, 700) / 2
    val nw = text("${hb.streak}", r.left, base, ns, c.text, Align.Start, 700, Voice.Display)
    val days = plural(hb.streak, "day")
    text(if (measure("$days in a row", 13.5f) <= r.width() - nw - 10) "$days in a row" else days, r.left + nw + 10, base, 13.5f, c.dim, maxW = r.width() - nw - 10)
}

/**
 * The last seven days as circles, today last: one row when the widget is wide, and two rows of four when it
 * is not, with the streak above them or, when there is no height for that, in the eighth place.
 */
private fun Scene.sevenDays(hb: Habit, r: RectF) {
    val today = d.today
    val one = (r.width() - 6f * 6) / 7
    val two = min((r.width() - 6f * 3) / 4, (r.height() - 10f) / 2 - 17f)
    if (one >= 30 || two < one * 1.2f) {
        val dd = min(one, r.height() - 17f).coerceAtMost(64f)
        val stepX = (r.width() - dd) / 6
        val y = r.centerY() - 17f / 2
        for (i in 0 until 7) dayMark(hb, today.minusDays((6 - i).toLong()), r.left + dd / 2 + stepX * i, y, dd)
        return
    }
    val dd = two.coerceAtMost(64f)
    val stepX = (r.width() - dd) / 3
    val bh = dd + 17
    val gap = min(r.height() - bh * 2, 18f)
    val over = r.height() - bh * 2 - gap - 16
    val counted = over >= 24
    val top = if (counted) r.bottom - bh * 2 - gap else r.top + (r.height() - bh * 2 - gap) / 2
    for (i in 0 until 7) dayMark(hb, today.minusDays((6 - i).toLong()), r.left + dd / 2 + stepX * (i % 4), top + (bh + gap) * (i / 4) + dd / 2, dd)
    if (counted) { streak(hb, RectF(r.left, r.top, r.right, r.top + over)); return }
    // The eighth place holds the streak.
    val x = r.left + dd / 2 + stepX * 3
    val y = top + bh + gap + dd / 2
    val ss = fit("${hb.streak}", dd, dd * 0.74f, 700)
    textMid("${hb.streak}", x, y, ss, c.text, Align.Center, 700, if (ss < 18f) Voice.Label else Voice.Display)
    icon("local_fire_department", x, y + dd / 2 + 11f, 14f, c.dim, true)
}

/** A round button for today: the habit's icon until it is done, then a tick on the accent. */
private fun Scene.todayButton(hb: Habit, x: Float, y: Float, r: Float) {
    if (grainy && hb.today) { drawSprite(TICKED, RectF(x - r, y - r, x + r, y + r), c.pop, c.pop, c.pop, dotted); return }
    circle(x, y, r, if (hb.today) c.pop else c.tile)
    icon(if (hb.today) "check" else hb.icon, x, y, r * 1.08f, if (hb.today) c.onPop else c.text, !hb.today)
}

private fun Scene.strip(hb: Habit) {
    val a = area
    val r = min(a.height() / 2, 23f)
    todayButton(hb, a.left + r, cy, r)
    val x = a.left + r * 2 + 12
    val extra = w >= 250
    val side = if (!extra) 0f else if (style == "heat") min(a.width() * 0.42f, 150f) else min(a.width() * 0.4f, 130f)
    val room = a.right - side - (if (extra) 14 else 0) - x
    textMid(hb.title, x, cy - 10, 15f, c.text, weight = 600, maxW = room)
    val long = "${hb.streak} ${plural(hb.streak, "day")} in a row"
    textMid(if (hb.streak > 0) (if (measure(long, 12.5f) <= room) long else "${hb.streak} ${plural(hb.streak, "day")}") else if (hb.today) "Done today" else "Not yet today", x, cy + 10.5f, 12.5f, c.dim, weight = 500, maxW = room)
    if (!extra) return
    val box = RectF(a.right - side, a.top, a.right, a.bottom)
    if (style == "heat") {
        heat(hb, box, popToday = false)
    } else {
        // The week as a row of marks, newest on the right.
        val step = side / 7
        for (i in 0 until 7) {
            val day = d.today.minusDays(i.toLong())
            val px = a.right - step * (i + 0.5f)
            val rr = min(step * 0.36f, 7f)
            if (blocky) rect(RectF(px - rr, cy - rr, px + rr, cy + rr), if (hb.done(day)) lit else c.track) else circle(px, cy, rr, if (hb.done(day)) lit else c.track)
        }
    }
}

private fun Scene.cell(hb: Habit) {
    val a = area
    val count = h >= 78
    val r = min(a.width() / 2, (a.height() - if (count) 20f else 0f) / 2).coerceAtMost(26f)
    val block = r * 2 + if (count) 19f else 0f
    val top = cy - block / 2
    todayButton(hb, cx, top + r, r)
    if (count) {
        val t = "${hb.streak} ${plural(hb.streak, "day")}"
        text(if (measure(t, 11.5f, 600) <= a.width()) t else "${hb.streak}", cx, top + block, 11.5f, c.dim, Align.Center, 600)
    }
}
