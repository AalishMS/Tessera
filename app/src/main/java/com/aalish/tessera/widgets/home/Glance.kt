package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.data.CalEvent
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.sky
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun Scene.ms() = d.now.toInstant().toEpochMilli()
internal fun Scene.clockText(ms: Long): String = format(if (d.use24h) "HH:mm" else "h:mm a", java.time.Instant.ofEpochMilli(ms).atZone(d.now.zone)).lowercase()

/** The next timed event today or tomorrow, or an all-day one if that is all there is. */
internal fun Scene.nextEvent(): CalEvent? {
    val now = ms()
    val end = d.today.plusDays(2).atStartOfDay(d.now.zone).toInstant().toEpochMilli()
    val soon = d.calendar.orEmpty().filter { it.end > now && it.begin < end }
    return soon.filter { !it.allDay }.minByOrNull { it.begin } ?: soon.minByOrNull { it.begin }
}

/** "in 24 min", "at 14:00", "tomorrow at 9:00", "now". */
internal fun Scene.whenText(e: CalEvent): String {
    val mins = ((e.begin - ms()) / 60_000f).roundToInt()
    val day = java.time.Instant.ofEpochMilli(e.begin).atZone(d.now.zone).toLocalDate()
    return when {
        e.allDay -> if (day <= d.today) "all day" else "tomorrow"
        mins <= 0 -> "until ${clockText(e.end)}"
        mins < 60 -> "in $mins min"
        day == d.today -> "at ${clockText(e.begin)}"
        else -> "tomorrow at ${clockText(e.begin)}"
    }
}

/** Date, weather and what comes next, said in as few words as possible. */
val glanceSpec = WidgetSpec(
    id = "glance", name = "At a glance", category = Category.Mix,
    blurb = "The date, the weather and what comes next.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("line", "Headline"), StyleSpec("day", "Day card")),
    options = listOf(OptionSpec.Toggle("event", "Next event", true), OptionSpec.Toggle("weather", "Weather", true)),
    needs = setOf(Need.Weather, Need.Calendar),
    refresh = Refresh.Quarter,
    defaults = { it.copy(backdrop = Backdrop.Clear) },
) {
    val e = if (cfg.flag("event", true)) nextEvent() else null
    val wx = if (cfg.flag("weather", true)) d.weather else null
    if (e != null && !e.allDay && (e.begin - ms()) in 0..3_600_000) staleAfter(Refresh.Minute)
    description = listOfNotNull(format("EEEE, d MMMM"), wx?.let { "${it.temp.roundToInt()} degrees, ${it.sky.label}" }, e?.let { "${it.title} ${whenText(it)}" }).joinToString(". ")
    tap(RectF(0f, 0f, w, h), Action.CalendarAt(ms()), cfg.corner)
    if (style == "day") dayCard(e) else headline(e)
}

/** From the left edge of a sky to the temperature beside it, in widths of the sky. A sprite fills its square, rays and all. */
private val Scene.beside get() = if (grainy) 1.32f else 1.12f

/** Sky and temperature with [mid] as their middle. Returns the width used. */
private fun Scene.outside(x: Float, mid: Float, size: Float, k: Float, align: Align = Align.Start): Float {
    val wx = d.weather ?: return 0f
    val t = "${wx.temp.roundToInt()}°"
    val all = k * beside + measure(t, size, 600)
    val l = if (align == Align.End) x - all else x
    // The date or the minutes left carry the colour here, so the sun stays white.
    sky(wx.sky, wx.day, l + k / 2, mid, k, pop = c.text)
    textMid(t, l + k * beside, mid, size, weight = 600)
    // A tap chosen for the whole widget covers the weather too.
    if (cfg.tap.isBlank()) tap(RectF(l - 4, mid - 20, l + all + 6, mid + 20), Action.Weather, 16f)
    return all
}

/** One thing said large: what comes up in the next two hours, or else the date. */
private fun Scene.headline(e: CalEvent?) {
    val a = if (bare) RectF(2f, 2f, w - 2, h - 2) else area.apply { if (h < 130) { left += 3; right -= 3 } }
    val wx = cfg.flag("weather", true) && d.weather != null
    val soon = e?.takeIf { !it.allDay && it.begin - ms() < 7_200_000 }?.takeIf { w > 120 }
    val date = if (w > 230) format("EEEE, d MMMM") else format("EEE, d MMM")
    val top = if (soon != null) "${soon.title} ${whenText(soon)}" else if (w <= 120) format("EEE d") else if (h > 130) format("EEEE d MMMM") else date
    val two = h > 58
    val small = if (h > 130) 16f else if (w < 70) 12.5f else 14.5f
    val rowH = small * 1.7f
    val gap = if (h > 130) 14f else 11f
    val set = setWords(top, a.width(), a.height() - if (two) rowH + gap else 0f, 13f, if (h > 130) 64f else 34f)
    // Tall widgets hang the words from the top and stand the facts on the floor. Low ones keep the two together.
    val apart = h > 130 && !bare
    val y0 = if (apart) a.top + 2 else a.centerY() - (set.height + if (two) gap + rowH else 0f) / 2
    // The number that changes: minutes to go, the hour it starts, or today's date.
    val from = top.length - (soon?.let { whenText(it).length } ?: top.length)
    val before = IntArray(set.lines.size).also { for (i in 1 until it.size) it[i] = it[i - 1] + set.lines[i - 1].length + 1 }
    drawWords(set, a, y0) { l, i, n -> before[n] + i >= from && l[i].isDigit() }
    if (soon != null) tap(RectF(0f, 0f, w, y0 + set.height + 8), Action.CalendarEvent(soon.id, soon.begin, soon.end), cfg.corner)
    if (!two) return
    val mid = if (apart) a.bottom - rowH / 2 else y0 + set.height + gap + rowH / 2
    var x = a.left
    if (wx) x += outside(x, mid, small, rowH) + small
    val second = when { soon != null -> date; e != null && w > 120 -> "${e.title} ${whenText(e)}"; w <= 120 -> if (wx) "" else format("MMM"); else -> "" }
    if (second.isEmpty()) return
    val tw = measure(second, small, 500)
    // A cut date says less than a short one.
    val say = if (tw > a.right - x && soon != null) format("EEE d") else second
    if (measure(say, small, 500) > a.right - x && soon != null) return
    text(say, if (apart && soon != null) a.right else x, mid + digitH(small, 500, Voice.Label) / 2, small, if (c.clear) c.text else c.dim, if (apart && soon != null) Align.End else Align.Start, 500, maxW = a.right - x)
    if (e != null && soon == null) tap(RectF(x - 6, mid - 20, a.right, mid + 20), Action.CalendarEvent(e.id, e.begin, e.end), 16f)
}

/** The week as seven marks: gone, today, to come. */
private fun Scene.week(l: Float, mid: Float, width: Float, k: Float) {
    val today = Math.floorMod(d.today.dayOfWeek.value - d.weekStart, 7)
    val step = (width - k) / 6
    for (i in 0 until 7) {
        val x = l + k / 2 + i * step
        val col = when { i == today -> c.pop; i < today -> c.text; else -> if (grainy && c.pop != c.accent) c.faint else c.track }
        if (blocky) rect(square(crisp(x), crisp(mid), crisp(k)), col) else circle(x, mid, k / 2, col)
    }
}

/** Today's number, with the week underneath and the day's facts beside it. */
private fun Scene.dayCard(e: CalEvent?) {
    val a = area
    val wx = cfg.flag("weather", true) && d.weather != null
    val num = format("d")
    if (!wide && !(w > 230 && w > h * 1.2f)) {
        val k = (a.width() * 0.075f).coerceIn(4f, 9f)
        val event = e != null && h > 180
        val facts = h > 150
        val floor = a.bottom - if (event) 42f else 0f
        val day = if (facts) 16f else 13.5f
        val sky = if (!facts || !wx) 0f else 24f * beside + measure("${d.weather!!.temp.roundToInt()}°", 14f, 600)
        val name = format("EEEE").takeIf { w > 110 && measure(it, day, 600) <= a.width() - sky - if (sky > 0) 8f else 0f } ?: format("EEE")
        text(name, a.left, a.top + 13, day, if (facts) c.text else c.dim, weight = 600)
        if (sky > 0f) outside(a.right, a.top + 8, 14f, 24f, Align.End)
        // Between the weekday and the event the number takes what it can, with the week close under it.
        val top = a.top + if (facts) 28f else 20f
        val under = if (facts) 13f else 9f
        val sz = fit("28", a.width() * if (facts) 0.94f else 0.86f, floor - top - k - under, 700)
        val dh = digitH(sz, 700)
        val y0 = top + (floor - top - dh - under - k) / 2
        text(num, a.left - 1, y0 + dh, sz, weight = 700, voice = Voice.Display)
        week(a.left, y0 + dh + under + k / 2, if (facts) max(measure("28", sz, 700, Voice.Display) * 0.96f, 60f) else a.width(), k)
        if (event && e != null) {
            text(e.title, a.left, a.bottom - 18, 14.5f, weight = 600, maxW = a.width())
            text(whenText(e), a.left, a.bottom - 1, 13f, c.dim, maxW = a.width())
            tap(RectF(0f, floor, w, h), Action.CalendarEvent(e.id, e.begin, e.end), 12f)
        }
        return
    }
    val tall = h > 130
    val k = if (tall) 9f else if (w > 230) 6f else 4f
    val sz = fit("28", a.width() * if (tall) (if (w > 300) 0.5f else 0.4f) else if (w > 230) 0.3f else 0.38f, a.height() - k - if (tall) 22f else 12f, 700)
    val dh = digitH(sz, 700)
    val nw = measure("28", sz, 700, Voice.Display)
    val gap = if (tall) 20f else 11f
    val y0 = cy - (dh + gap + k) / 2
    text(num, a.left, y0 + dh, sz, weight = 700, voice = Voice.Display)
    week(a.left, y0 + dh + gap + k / 2, nw * 0.96f, k)
    val x = a.left + nw + (w * 0.06f).coerceIn(10f, 26f)
    val tw = a.right - x
    val name = format("EEEE").let { if (measure(it, 16f, 600, Voice.Display) <= tw) it else format("EEE") }
    val head = min(fit(name, tw, if (tall) 20f else 15f, 600), 30f)
    val hh = digitH(head, 600)
    text(name, x, y0 + hh, head, weight = 600, voice = Voice.Display)
    if (tall) {
        val base = y0 + dh + gap + k
        // The month only when it does not crowd the event.
        if (e == null || base - 68 > y0 + hh + 30) text(format("MMMM"), x, y0 + hh + 22, 15f, c.dim)
        if (wx) outside(x, base - 12, 16f, 28f)
        if (e != null) {
            text(e.title, x, base - 52, if (measure(e.title, 16f, 600) <= tw) 16f else 13.5f, weight = 600, maxW = tw)
            text(whenText(e), x, base - 34, 14f, c.dim, maxW = tw)
            tap(RectF(x - 6, base - 70, w, base - 28), Action.CalendarEvent(e.id, e.begin, e.end), 14f)
        }
        return
    }
    val base = y0 + dh + gap + k
    if (e != null && tw > 150) {
        text(e.title, x, base - 17, 14f, weight = 600, maxW = tw)
        text(whenText(e), x, base, 13f, c.dim, maxW = tw)
        if (wx && tw > 190) outside(a.right - 3, y0 + hh / 2, 14f, 26f, Align.End)
        tap(RectF(x - 6, base - 34, a.right - 70, h), Action.CalendarEvent(e.id, e.begin, e.end), 14f)
    } else if (wx) outside(x, base - 9, 14f, 24f) else text(format("MMMM"), x, base, 14f, c.dim, maxW = tw)
}
