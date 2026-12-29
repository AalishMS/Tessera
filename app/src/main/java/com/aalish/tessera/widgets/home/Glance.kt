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

internal fun Scene.greeting(): String = when (d.now.hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }

/** Date, weather and what comes next, said in as few words as possible. */
val glanceSpec = WidgetSpec(
    id = "glance", name = "At a glance", category = Category.Mix,
    blurb = "The date, the weather and what comes next.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("line", "Headline"), StyleSpec("hello", "In words"), StyleSpec("day", "Day card")),
    options = listOf(OptionSpec.Text("name", "Your name", "", "So it can greet you"), OptionSpec.Toggle("event", "Next event", true), OptionSpec.Toggle("weather", "Weather", true)),
    needs = setOf(Need.Weather, Need.Calendar, Need.Battery),
    refresh = Refresh.Quarter,
    defaults = { it.copy(backdrop = Backdrop.Clear) },
) {
    val e = if (cfg.flag("event", true)) nextEvent() else null
    val wx = if (cfg.flag("weather", true)) d.weather else null
    if (e != null && !e.allDay && (e.begin - ms()) in 0..3_600_000) staleAfter(Refresh.Minute)
    description = listOfNotNull(format("EEEE, d MMMM"), wx?.let { "${it.temp.roundToInt()} degrees, ${it.sky.label}" }, e?.let { "${it.title} ${whenText(it)}" }).joinToString(". ")
    tap(RectF(0f, 0f, w, h), Action.CalendarAt(ms()), cfg.corner)
    when (style) { "hello" -> hello(e); "day" -> dayCard(e); else -> headline(e) }
}

private fun Scene.headline(e: CalEvent?) {
    val a = if (c.clear) RectF(2f, 0f, w - 2, h) else area.apply { left += 4; right -= 4 }
    val wx = if (cfg.flag("weather", true)) d.weather else null
    val soon = e?.takeIf { !it.allDay && it.begin - ms() < 7_200_000 }
    val date = if (w > 230) format("EEEE, d MMMM") else format("EEE, d MMM")
    val top = soon?.takeIf { w > 120 }?.let { "${it.title} ${whenText(it)}" } ?: date
    var size = min(fit(top, a.width(), a.height() * 0.34f, 600), 27f).coerceAtLeast(16f)
    if (h < 60) size = min(size, 20f)
    val small = (size * 0.66f).coerceIn(13f, 18f)
    val rowH = small * 1.5f
    val two = h > size + rowH + 10
    val used = if (two) size + 10 + rowH else size
    val y0 = a.centerY() - used / 2
    text(top, a.left, y0 + size * 0.84f, size, weight = 600, voice = Voice.Display, maxW = a.width())
    if (!two) return
    val mid = y0 + size + 10 + rowH / 2
    var x = a.left
    if (wx != null) {
        sky(wx.sky, wx.day, x + rowH * 0.52f, mid, rowH * 1.1f)
        x += rowH * 1.18f
        val tw = textMid("${wx.temp.roundToInt()}°", x, mid, small, weight = 600)
        tap(RectF(a.left - 4, mid - 20, x + tw + 8, mid + 20), Action.Page("weather"), 16f)
        x += tw + small
    }
    val second = when { soon != null && w <= 120 -> ""; soon != null -> date; e != null -> "${e.title} ${whenText(e)}"; else -> d.battery?.let { if (it.charging) "Charging, ${it.level}%" else "${it.level}% battery" } ?: "" }
    if (second.isNotEmpty() && a.right - x > 40) {
        if (e != null && soon == null) { rect(RectF(x, mid - small * 0.5f, x + 3.5f, mid + small * 0.5f), c.accent, 2f); x += 10 }
        val tw = textMid(second, x, mid, small, if (c.clear) c.text else c.dim, weight = 500, maxW = a.right - x)
        if (e != null) tap(RectF(x - 6, mid - 20, x + tw + 6, mid + 20), Action.CalendarEvent(e.id, e.begin, e.end), 16f)
    }
}

private fun Scene.hello(e: CalEvent?) {
    val a = if (c.clear) RectF(2f, 0f, w - 2, h) else area
    val name = cfg.opt("name").trim()
    staleAfter(Refresh.Hourly)
    val wx = if (cfg.flag("weather", true)) d.weather else null
    val parts = ArrayList<Pair<String, Boolean>>()
    parts += greeting() to true
    parts += (if (name.isNotEmpty()) ", $name. " else ". ") to true
    if (h > 58) {
        parts += "It's " to false; parts += format("EEEE") to true
        if (wx != null) { parts += ", " to false; parts += "${wx.temp.roundToInt()}°" to true; parts += " and " to false; parts += wx.sky.label.lowercase() to true }
        parts += ". " to false
        if (e != null && w * h > 14_000) { parts += "Next is " to false; parts += e.title to true; parts += " ${whenText(e)}." to false }
    }
    sentence(parts, a, 12f, 34f, bottom = c.clear && h > 150)
    if (e != null) tap(RectF(0f, h * 0.5f, w, h), Action.CalendarEvent(e.id, e.begin, e.end), cfg.corner)
}

private fun Scene.dayCard(e: CalEvent?) {
    val a = area
    val wx = if (cfg.flag("weather", true)) d.weather else null
    val num = format("d")
    if (!wide || h < 60) {
        val sz = fit("28", a.width() * 0.8f, a.height() * if (h > 110) 0.42f else 0.5f, 700)
        val dh = digitH(sz, 700)
        text(format(if (w > 110 && h > 110) "EEEE" else "EEE"), a.left, a.top + 13, 14f, c.accent, weight = 600, maxW = a.width())
        text(num, a.left - 1, a.top + 22 + dh, sz, weight = 700, voice = Voice.Display)
        if (h > 150 || (h > 110 && w > 110)) {
            if (wx != null) { sky(wx.sky, wx.day, a.left + 12, a.bottom - 10, 24f); text("${wx.temp.roundToInt()}°", a.left + 30, a.bottom - 5, 15f, weight = 600) }
            if (e != null && h > 190) { text(e.title, a.left, a.bottom - 50, 14f, weight = 600, maxW = a.width()); text(whenText(e), a.left, a.bottom - 33, 12.5f, c.dim, maxW = a.width()) }
        }
        return
    }
    val sz = min(fit("28", a.width() * 0.26f, a.height() * 0.78f, 700), 120f)
    val nw = measure("28", sz, 700, Voice.Display)
    textMid(num, a.left + nw / 2, cy, sz, c.accent, Align.Center, 700, Voice.Display)
    val x = a.left + nw + min(20f, w * 0.05f)
    val tw = a.right - x
    val lines = ArrayList<Triple<String, Float, Int>>()
    lines += Triple(format(if (tw > 96) "EEEE" else "EEE"), 19f, c.text)
    if (h > 62) lines += Triple(if (e != null && tw > 130) "${e.title} ${whenText(e)}" else format("MMMM"), 14f, c.dim)
    val hh = lines.sumOf { it.second * 1.42 }.toFloat() + if (wx != null && h > 100) 30f else 0f
    var y = cy - hh / 2
    lines.forEachIndexed { i, (t, s2, col) -> y += s2 * 1.42f; text(t, x, y - s2 * 0.36f, s2, col, weight = if (i == 0) 700 else 500, voice = if (i == 0) Voice.Display else Voice.Label, maxW = tw) }
    if (wx != null && h > 100) {
        sky(wx.sky, wx.day, x + 12, y + 17, 25f)
        text("${wx.temp.roundToInt()}° ${wx.sky.label.lowercase()}", x + 31, y + 22, 14f, weight = 600, maxW = tw - 31)
        tap(RectF(x, y, w, y + 36), Action.Page("weather"))
    }
}
