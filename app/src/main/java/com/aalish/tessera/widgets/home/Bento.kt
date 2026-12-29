package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.sky
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private class Slot(val id: String, var x: Int, var y: Int, var cw: Int, var ch: Int)

private val tiles = listOf(
    Triple("clock", "Clock", "schedule"), Triple("date", "Date", "calendar_today"), Triple("weather", "Weather", "partly_cloudy_day"), Triple("battery", "Battery", "battery_full"),
    Triple("event", "Next event", "event"), Triple("music", "Music", "music_note"), Triple("steps", "Steps", "footprint"), Triple("tasks", "Tasks", "checklist"),
    Triple("storage", "Storage", "hard_drive"), Triple("day", "Day so far", "hourglass_top"),
)
private const val START = "clock,weather,battery,date,event,steps,music,tasks"

/** One widget that is several: tiles pack themselves into whatever size you drag it to. */
val bentoSpec = WidgetSpec(
    id = "bento", name = "Bento", category = Category.Mix,
    blurb = "Several widgets in one, packed to fit any size.",
    cols = 4, rows = 3,
    styles = listOf(StyleSpec("color", "Colorful"), StyleSpec("quiet", "Quiet")),
    options = listOf(OptionSpec.Pick("tiles", "Tiles", tiles, 10, START)),
    needs = setOf(Need.Battery, Need.Weather, Need.Calendar, Need.Steps, Need.Media, Need.Tasks, Need.Device),
    refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    description = "Dashboard"
    val gap = if (cfg.backdrop == Backdrop.Clear) 4f else 8f
    val gc = (w / 78f).roundToInt().coerceIn(1, 6)
    val gr = (h / 84f).roundToInt().coerceIn(1, 7)
    val ids = cfg.opt("tiles", START).split(',').filter { id -> tiles.any { it.first == id } && !(id == "music" && !d.sample && d.media?.title.isNullOrBlank()) && !(id == "event" && !d.sample && d.calendar != null && nextEvent() == null) }
    if (ids.isEmpty()) { panel(); needs("dashboard_customize", "Choose tiles", Action.Edit); return@WidgetSpec }
    val cw = (w - gap * (gc - 1)) / gc
    val ch = (h - gap * (gr - 1)) / gr
    pack(ids, gc, gr).forEachIndexed { i, s ->
        val r = RectF(s.x * (cw + gap), s.y * (ch + gap), 0f, 0f).apply { right = left + s.cw * cw + (s.cw - 1) * gap; bottom = top + s.ch * ch + (s.ch - 1) * gap }
        tileFace(s.id, r, i)
    }
}

/** First-fit packing by preferred size, then neighbours grow into any holes so the block always closes. */
private fun pack(ids: List<String>, gc: Int, gr: Int): List<Slot> {
    val grid = Array(gr) { IntArray(gc) { -1 } }
    val out = ArrayList<Slot>()
    fun free(x: Int, y: Int, w: Int, h: Int) = x + w <= gc && y + h <= gr && (y until y + h).all { r -> (x until x + w).all { grid[r][it] < 0 } }
    fun mark(s: Slot, i: Int) { for (r in s.y until s.y + s.ch) for (k in s.x until s.x + s.cw) grid[r][k] = i }
    val left = { grid.sumOf { r -> r.count { it < 0 } } }
    for ((n, id) in ids.withIndex()) {
        val rest = ids.size - n - 1
        val wishes = when (id) {
            "clock", "event", "music" -> listOf(2 to 1, 1 to 1)
            "weather" -> if (gc >= 4 && gr >= 3) listOf(2 to 2, 2 to 1, 1 to 1) else listOf(2 to 1, 1 to 1)
            else -> listOf(1 to 1)
        }
        val spot = wishes.firstNotNullOfOrNull { (cw, ch) ->
            // Skip a roomy size when it would push out tiles that still need a cell.
            if (cw * ch > 1 && left() - cw * ch < min(rest, 1)) return@firstNotNullOfOrNull null
            (0..gr - ch).firstNotNullOfOrNull { y -> (0..gc - cw).firstOrNull { x -> free(x, y, cw, ch) }?.let { x -> Slot(id, x, y, cw, ch) } }
        } ?: continue
        mark(spot, out.size); out += spot
    }
    // Smallest neighbours first, so growth evens sizes out.
    var moved = true
    while (moved && left() > 0) {
        moved = false
        for (s in out.sortedBy { it.cw * it.ch }) {
            val i = out.indexOf(s)
            if (free(s.x + s.cw, s.y, 1, s.ch)) { s.cw++; mark(s, i); moved = true; break }
            if (free(s.x, s.y + s.ch, s.cw, 1)) { s.ch++; mark(s, i); moved = true; break }
            if (s.x > 0 && free(s.x - 1, s.y, 1, s.ch)) { s.x--; s.cw++; mark(s, i); moved = true; break }
            if (s.y > 0 && free(s.x, s.y - 1, s.cw, 1)) { s.y--; s.ch++; mark(s, i); moved = true; break }
        }
    }
    return out
}

private class Ink(val text: Int, val dim: Int, val accent: Int, val track: Int)

private fun Scene.tileFace(id: String, r: RectF, i: Int) {
    val rad = min(cfg.corner, min(r.width(), r.height()) / 2)
    // Colour only makes sense where the panel is a plain surface; every other material already has its own.
    val hue = if (style == "color" && (cfg.backdrop == Backdrop.Solid || cfg.backdrop == Backdrop.Black)) id else ""
    fun soft(bg: Int, fg: Int, ac: Int): Ink { tile(r, bg, rad); return Ink(fg, mixInk(fg), ac, fg and 0xFFFFFF or (0x2E shl 24)) }
    val k = when (hue) {
        "clock" -> soft(c.accent, c.onAccent, c.onAccent)
        "weather" -> soft(c.soft, c.onSoft, c.onSoft)
        "event" -> soft(c.soft3, c.onSoft3, c.onSoft3)
        "steps" -> soft(c.accent3, c.onAccent3, c.onAccent3)
        "date" -> soft(c.soft2, c.onSoft2, c.onSoft2)
        "day" -> soft(c.accent2, c.onAccent2, c.onAccent2)
        else -> { panel(r, corner = rad); Ink(c.text, c.dim, c.accent, c.track) }
    }
    val p = (min(r.width(), r.height()) * 0.15f).coerceIn(8f, 18f)
    val a = RectF(r.left + p, r.top + p, r.right - p, r.bottom - p)
    val big = r.height() > 120 && r.width() > 120
    val broad = r.width() > r.height() * 1.35f
    when (id) {
        "clock" -> {
            tap(r, Action.Alarms, rad)
            if (!broad && r.width() < 110) {
                val sz = min(fitClock("HH", a.width() * 0.86f, a.height() * 0.4f, 700), 90f); val dh = digitH(sz, 700)
                clock("HH", "hh", a.centerX(), a.centerY() - 3, sz, k.text, Align.Center, 700)
                clock("mm", "mm", a.centerX(), a.centerY() + 3 + dh, sz, k.dim, Align.Center, 700)
            } else {
                val withDate = big
                val sz = min(fitClock(hourPattern("HH:mm", "h:mm"), a.width(), a.height() * if (withDate) 0.5f else 0.72f, 600), 130f)
                val mid = if (withDate) a.top + a.height() * 0.4f else a.centerY()
                clock("HH:mm", "h:mm", a.centerX(), mid + digitH(sz, 600) / 2, sz, k.text, Align.Center, 600)
                if (withDate) text(format("EEEE, d MMMM"), a.centerX(), a.bottom - 4, 14f, k.dim, Align.Center, 500, maxW = a.width())
            }
        }
        "date" -> {
            tap(r, Action.CalendarAt(ms()), rad)
            if (broad && r.height() < 110) {
                val sz = min(fit("28", a.width() * 0.4f, a.height() * 0.66f, 700), 60f)
                textMid(format("d"), a.left + 2, a.centerY(), sz, k.text, weight = 700, voice = Voice.Display)
                val x = a.left + 12 + measure("28", sz, 700, Voice.Display)
                text(format(if (a.right - x > 80) "EEEE" else "EEE"), x, a.centerY() - 2, 14f, k.text, weight = 700, maxW = a.right - x)
                text(format(if (a.right - x > 80) "MMMM" else "MMM"), x, a.centerY() + 15, 13f, k.dim, maxW = a.right - x)
            } else {
                val sz = min(fit("28", a.width() * 0.92f, a.height() * 0.52f, 700), 110f); val dh = digitH(sz, 700)
                val top = a.centerY() - (dh + 20) / 2
                text(format("EEE"), a.centerX(), top + 11, 13f, k.dim, Align.Center, 600)
                text(format("d"), a.centerX(), top + 20 + dh, sz, k.text, Align.Center, 700, Voice.Display)
            }
        }
        "weather" -> {
            val wx = d.weather
            tap(r, Action.Page("weather"), rad)
            if (wx == null) { hintTile("partly_cloudy_day", "Set up weather", r, k); return }
            val t = "${wx.temp.roundToInt()}°"
            val light = !c.dark && hue.isEmpty() || hue.isNotEmpty() && !c.dark
            if (big) {
                val s0 = min(a.width(), a.height())
                sky(wx.sky, wx.day, a.right - s0 * 0.2f, a.top + s0 * 0.2f, s0 * 0.44f, onLight = light)
                val sz = min(fit(t, a.width() * 0.56f, a.height() * 0.3f, 600), 76f)
                text(t, a.left, a.top + digitH(sz, 600) + 2, sz, k.text, weight = 600, voice = Voice.Display)
                val today = wx.days.firstOrNull()
                text(wx.sky.label, a.left, a.bottom - 22, 15f, k.text, weight = 600, maxW = a.width())
                if (today != null) text("${today.hi.roundToInt()}° high, ${today.lo.roundToInt()}° low", a.left, a.bottom - 4, 13f, k.dim, maxW = a.width())
            } else if (broad) {
                val s0 = min(a.height(), a.width() * 0.4f)
                sky(wx.sky, wx.day, a.left + s0 / 2, a.centerY(), s0 * 1.05f, onLight = light)
                val x = a.left + s0 + 10
                val sz = min(fit(t, a.right - x, a.height() * 0.5f, 600), 34f)
                textMid(t, x, a.centerY() - 8, sz, k.text, weight = 600, voice = Voice.Display)
                text(wx.sky.label, x, a.bottom - 1, 12.5f, k.dim, maxW = a.right - x + 4)
            } else {
                val s0 = min(a.width(), a.height() * 0.6f)
                sky(wx.sky, wx.day, a.centerX(), a.top + s0 * 0.45f, s0 * 0.95f, onLight = light)
                val sz = min(fit(t, a.width() * 0.8f, a.height() * 0.3f, 600), 34f)
                text(t, a.centerX() + 2, a.bottom - 2, sz, k.text, Align.Center, 600, Voice.Display)
            }
        }
        "battery" -> {
            val b = d.battery ?: return
            tap(r, Action.Screen("android.intent.action.POWER_USAGE_SUMMARY"), rad)
            gauge(a, broad, b.level / 100f, if (b.charging) "bolt" else "battery_full", "${b.level}", if (b.charging) "Charging" else "Battery", k, if (b.level <= 15 && !b.charging && hue.isEmpty()) c.bad else k.accent)
        }
        "steps" -> {
            val s = d.steps
            tap(r, if (s == null) Action.Page("permissions/Steps") else Action.Edit, rad)
            if (s == null) { hintTile("footprint", "Allow steps", r, k); return }
            gauge(a, broad, s.today / s.goal.toFloat().coerceAtLeast(1f), "footprint", if (s.today >= 10_000) "${s.today / 1000}k" else "%,d".format(s.today), "Steps", k, k.accent)
        }
        "storage" -> {
            val v = d.device ?: return
            tap(r, Action.Screen("android.settings.INTERNAL_STORAGE_SETTINGS"), rad)
            gauge(a, broad, v.storageUsed / v.storageTotal.toFloat().coerceAtLeast(1f), "hard_drive", "${(v.storageUsed * 100 / v.storageTotal.coerceAtLeast(1))}", "Storage", k, k.accent)
        }
        "day" -> {
            tap(r, Action.Edit, rad)
            val f = (d.now.hour * 60 + d.now.minute) / 1440f
            gauge(a, broad, f, "hourglass_top", "${(f * 100).toInt()}", "Of today", k, k.accent)
        }
        "event" -> {
            if (d.calendar == null) { tap(r, Action.Page("permissions/Calendar"), rad); hintTile("event", "Allow calendar", r, k); return }
            val e = nextEvent()
            tap(r, e?.let { Action.CalendarEvent(it.id, it.begin, it.end) } ?: Action.CalendarAt(ms()), rad)
            if (e == null) { hintTile("event", "Nothing planned", r, k); return }
            if (!e.allDay && (e.begin - ms()) in 0..3_600_000) staleAfter(Refresh.Minute)
            if (r.width() < 110) { icon("event", a.centerX(), a.centerY() - 9, 24f, k.text, true); text(if (e.allDay) "Today" else clockText(e.begin), a.centerX(), a.bottom - 2, 13f, k.text, Align.Center, 600, maxW = a.width() + 6); return }
            val lines = if (r.height() > 110) 3 else 1
            val sz = if (big) 20f else 16f
            text(whenText(e).replaceFirstChar { it.uppercase() }, a.left + 2, a.top + if (r.height() > 74) 13 else 10, 13f, k.dim, weight = 600, maxW = a.width())
            if (lines == 1) text(e.title, a.left + 2, a.bottom - if (r.height() > 74) 7 else 3, sz, k.text, weight = 700, voice = Voice.Display, maxW = a.width())
            else { val hh = paragraph(e.title, 0f, 0f, a.width(), sz, weight = 700, voice = Voice.Display, maxLines = lines, measureOnly = true); paragraph(e.title, a.left + 2, a.bottom - hh, a.width(), sz, k.text, weight = 700, voice = Voice.Display, maxLines = lines) }
        }
        "music" -> {
            val m = d.media
            if (m == null) { tap(r, Action.Page("permissions/Media"), rad); hintTile("music_note", "Allow music", r, k); return }
            if (m.pkg.isNotEmpty()) tap(r, Action.App(m.pkg), rad)
            val sq = r.width() < r.height() * 1.35f
            val art = m.art
            if (sq) {
                if (art != null) image(art, r, rad)
                val br = min(r.width(), r.height()) * 0.24f
                circle(r.centerX(), r.centerY(), br, 0xB3000000.toInt()); icon(if (m.playing) "pause" else "play_arrow", r.centerX(), r.centerY(), br * 1.2f, -1, true)
                tap(r, Action.Media("toggle"), rad); return
            }
            val s0 = min(r.height() - p * 1.3f, r.width() * 0.36f)
            val ar = RectF(r.left + p * 0.65f, r.centerY() - s0 / 2, r.left + p * 0.65f + s0, r.centerY() + s0 / 2)
            if (art != null) image(art, ar, max(rad - p * 0.65f, 8f)) else { tile(ar, c.soft, max(rad - p * 0.65f, 8f)); icon("music_note", ar.centerX(), ar.centerY(), s0 * 0.45f, c.onSoft, true) }
            val br = min(20f, r.height() * 0.26f)
            val x = ar.right + 11
            // On short tiles the art doubles as the play button, which leaves the title its room.
            val onArt = r.right - p * 0.8f - br * 2 - 8 - x < 84
            val tw = if (onArt) r.right - p - x else r.right - p * 0.8f - br * 2 - 8 - x
            text(m.title, x, r.centerY() - 2, 15f, k.text, weight = 700, maxW = tw)
            text(m.artist, x, r.centerY() + 15, 13f, k.dim, maxW = tw)
            if (onArt) {
                val q = s0 * 0.27f
                circle(ar.centerX(), ar.centerY(), q, 0xB3000000.toInt()); icon(if (m.playing) "pause" else "play_arrow", ar.centerX(), ar.centerY(), q * 1.25f, -1, true)
                tap(RectF(r.left, r.top, ar.right + 4, r.bottom), Action.Media("toggle"), rad); return
            }
            circle(r.right - p * 0.8f - br, r.centerY(), br, c.accent); icon(if (m.playing) "pause" else "play_arrow", r.right - p * 0.8f - br, r.centerY(), br * 1.25f, c.onAccent, true)
            tap(RectF(r.right - p - br * 2 - 6, r.top, r.right, r.bottom), Action.Media("toggle"), rad)
        }
        "tasks" -> {
            val open = d.tasks.filter { !it.done }
            tap(r, Action.Page("tasks"), rad)
            if (r.width() < 130) {
                val sz = min(fit("${open.size}", a.width() * 0.7f, a.height() * 0.42f, 700), 60f)
                val dh = digitH(sz, 700)
                val y0 = a.centerY() - (dh + 19) / 2
                text("${open.size}", a.centerX(), y0 + dh, sz, k.text, Align.Center, 700, Voice.Display)
                text(if (open.size == 1) "task" else "tasks", a.centerX(), y0 + dh + 18, 13f, k.dim, Align.Center)
            } else {
                val rh = 27f
                val n = (a.height() / rh).toInt().coerceIn(1, 6)
                if (open.isEmpty()) { textMid("All done", a.centerX(), a.centerY(), 15f, k.text, Align.Center, 600); return }
                val used = min(n, open.size) * rh
                val y0 = if (r.height() < 110) a.centerY() - used / 2 else a.top
                open.take(n).forEachIndexed { j, t ->
                    val y = y0 + rh * (j + 0.5f)
                    ring(a.left + 9, y, 7.5f, 2f, k.accent)
                    textMid(t.text, a.left + 25, y, 14f, k.text, maxW = a.width() - 25)
                    tap(RectF(r.left, y - rh / 2, a.left + 28, y + rh / 2), Action.TaskToggle(t.id), 10f)
                }
            }
        }
    }
}

private fun mixInk(v: Int) = v and 0xFFFFFF or (0xC4 shl 24)

/** A reading as a ring when square, as a filled pill row when wide. */
private fun Scene.gauge(a: RectF, broad: Boolean, f: Float, ic: String, value: String, label: String, k: Ink, color: Int) {
    val p = f.coerceIn(0f, 1f)
    if (broad && a.width() > 96) {
        val s0 = min(a.height(), 64f)
        val x = a.left + s0 / 2 + 1
        val sw = max(5f, s0 * 0.12f)
        ring(x, a.centerY(), s0 / 2 - sw / 2, sw, k.track); arc(x, a.centerY(), s0 / 2 - sw / 2, 0f, 360 * p, sw, color)
        icon(ic, x, a.centerY(), s0 * 0.42f, k.text, true)
        val tx = a.left + s0 + 12
        val sz = min(fit(value, a.right - tx, a.height() * 0.42f, 700), 26f)
        text(value, tx, a.centerY() + 1, sz, k.text, weight = 700, voice = Voice.Display)
        text(label, tx, a.centerY() + 17, 13f, k.dim, maxW = a.right - tx)
        return
    }
    val s0 = min(a.width(), a.height())
    val sw = max(5f, s0 * 0.12f)
    val rr = s0 / 2 - sw / 2
    ring(a.centerX(), a.centerY(), rr, sw, k.track)
    arc(a.centerX(), a.centerY(), rr, 0f, 360 * p, sw, color)
    val sz = min(fit(value, rr * 1.32f, s0 * 0.26f, 700), 46f)
    textMid(value, a.centerX(), a.centerY() - s0 * 0.07f, sz, k.text, Align.Center, 700, Voice.Display)
    icon(ic, a.centerX(), a.centerY() + s0 * 0.21f, max(12f, s0 * 0.2f), k.dim, true)
}

private fun Scene.hintTile(ic: String, t: String, r: RectF, k: Ink) {
    if (r.width() < 110 && r.height() < 100) { icon(ic, r.centerX(), r.centerY(), min(r.width(), r.height()) * 0.36f, k.dim, true); return }
    if (r.width() > r.height() * 1.35f) { icon(ic, r.left + 28, r.centerY(), 24f, k.text, true); textMid(t, r.left + 48, r.centerY(), 14f, k.text, weight = 600, maxW = r.width() - 58) }
    else { icon(ic, r.centerX(), r.centerY() - 12, 28f, k.text, true); text(t, r.centerX(), r.centerY() + 20, 13f, k.text, Align.Center, 600, maxW = r.width() - 16) }
}

// ---- rings -----------------------------------------------------------------------------------------------------

private val gauges = listOf(Triple("battery", "Battery", "battery_full"), Triple("steps", "Steps", "footprint"), Triple("day", "Day", "sunny"), Triple("screen", "Screen time", "smartphone"), Triple("storage", "Storage", "hard_drive"), Triple("memory", "Memory", "memory"), Triple("week", "Week", "date_range"), Triple("year", "Year", "calendar_month"), Triple("tasks", "Tasks", "task_alt"))

private class Reading(val name: String, val icon: String, val f: Float, val say: String)

private fun Scene.reading(id: String): Reading? {
    val (_, name, ic) = gauges.firstOrNull { it.first == id } ?: return null
    val day = (d.now.hour * 60 + d.now.minute) / 1440f
    fun pct(f: Float) = "${(f * 100).roundToInt()}%"
    val f: Float; val say: String
    when (id) {
        "battery" -> { f = (d.battery?.level ?: 0) / 100f; say = pct(f) }
        "steps" -> { val s = d.steps; f = if (s == null) 0f else s.today / s.goal.toFloat().coerceAtLeast(1f); say = s?.let { "%,d".format(it.today) } ?: "Off" }
        "screen" -> { val m = d.screenTime?.today; f = (m ?: 0) / 360f; say = m?.let { "${it / 60}h ${it % 60}m" } ?: "Off" }
        "storage" -> { val v = d.device; f = if (v == null) 0f else v.storageUsed / v.storageTotal.toFloat().coerceAtLeast(1f); say = pct(f) }
        "memory" -> { val v = d.device; f = if (v == null) 0f else v.ramUsed / v.ramTotal.toFloat().coerceAtLeast(1f); say = pct(f) }
        "week" -> { f = (Math.floorMod(d.today.dayOfWeek.value - d.weekStart, 7) + day) / 7f; say = pct(f) }
        "year" -> { f = (d.today.dayOfYear - 1 + day) / d.today.lengthOfYear(); say = pct(f) }
        "tasks" -> { val n = d.tasks.size; val done = d.tasks.count { it.done }; f = if (n == 0) 0f else done / n.toFloat(); say = "$done of $n" }
        else -> { f = day; say = pct(f) }
    }
    return Reading(name, ic, f, say)
}

/** Nested rings for anything that fills up. */
val ringsSpec = WidgetSpec(
    id = "rings", name = "Rings", category = Category.Mix,
    blurb = "Battery, steps, your day and more as nested rings.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("nest", "Nested"), StyleSpec("row", "Side by side"), StyleSpec("bars", "Bars")),
    options = listOf(OptionSpec.Pick("rings", "Show", gauges, 4, "battery,steps,day")),
    needs = setOf(Need.Battery, Need.Steps, Need.Device, Need.ScreenTime, Need.Tasks),
    refresh = Refresh.Quarter,
) {
    val list = cfg.opt("rings", "battery,steps,day").split(',').mapNotNull { reading(it) }
    if (list.isEmpty()) { needs("data_usage", "Choose what to show", Action.Edit); return@WidgetSpec }
    description = list.joinToString { "${it.name} ${it.say}" }
    tap(RectF(0f, 0f, w, h), Action.Edit, cfg.corner)
    val colors = listOf(c.accent, c.accent3, c.accent2, c.good)
    when (style) { "row" -> ringRow(list, colors); "bars" -> ringBars(list, colors); else -> ringNest(list, colors) }
}

private fun Scene.ringNest(list: List<Reading>, colors: List<Int>) {
    val a = area
    val n = list.size
    val side = wide && w > 180
    val under = !side && h > w * 1.22f && h - w > 34
    val s0 = if (side) min(a.height(), a.width() * 0.5f) else min(a.width(), a.height() - if (under) min(n * 21f, h - w) else 0f)
    val key = if (side) min(a.width() - s0 - 18, 112f) else 0f
    // Rings and key sit together in the middle rather than leaving one side empty.
    val from = if (side && a.height() > 96) max(a.left, a.centerX() - (s0 + 18 + key) / 2) else a.left
    val x = if (side) from + s0 / 2 else cx
    val y = if (under) a.top + s0 / 2 else cy
    val sw = min(s0 * 0.5f / (n + 0.9f) * 0.8f, 24f)
    val gap = sw * 0.2f
    list.forEachIndexed { i, g ->
        val r = s0 / 2 - sw / 2 - i * (sw + gap)
        if (r < sw * 0.4f) return@forEachIndexed
        ring(x, y, r, sw, colors[i] and 0xFFFFFF or (0x33 shl 24))
        arc(x, y, r, 0f, 360 * g.f.coerceIn(0.004f, 1f), sw, colors[i])
        // Past the goal the ring laps itself, so show where the second lap has got to.
        if (g.f > 1f) { arc(x, y, r, 0f, 360 * min(g.f - 1f, 0.98f), sw * 0.36f, c.bg or (0xFF shl 24)) }
        if (sw > 13) icon(g.icon, x, y - r, sw * 0.68f, listOf(c.onAccent, c.onAccent3, c.onAccent2, c.onAccent)[i], true)
    }
    if (side) legend(list, colors, RectF(from + s0 + 18, a.top, if (a.height() > 96) from + s0 + 18 + key else a.right, a.bottom), true)
    else if (under) legend(list, colors, RectF(a.left + 2, a.top + s0 + 10, a.right - 2, a.bottom), false)
}

private fun Scene.legend(list: List<Reading>, colors: List<Int>, r: RectF, stacked: Boolean) {
    val tall = stacked && r.height() / list.size > 34 && r.width() > 70
    val rh = min(r.height() / list.size, if (tall) 46f else 24f)
    val shown = list.take((r.height() / min(rh, 19f)).toInt().coerceAtLeast(0))
    if (rh < 14) return
    val y0 = r.centerY() - rh * shown.size / 2
    shown.forEachIndexed { i, g ->
        val y = y0 + rh * (i + 0.5f)
        if (tall) {
            text(g.say, r.left, y + 1, min(20f, rh * 0.46f), colors[i], weight = 700, voice = Voice.Display, maxW = r.width())
            text(g.name, r.left, y + 15, 12.5f, c.dim, maxW = r.width())
        } else {
            circle(r.left + 4, y, 4f, colors[i])
            val vw = measure(g.say, 13.5f, 700)
            textMid(g.say, r.right, y, 13.5f, align = Align.End, weight = 700)
            if (r.width() - vw - 24 > 36) textMid(g.name, r.left + 15, y, 13f, c.dim, maxW = r.width() - vw - 24)
        }
    }
}

private fun Scene.ringRow(list: List<Reading>, colors: List<Int>) {
    val a = area
    val n = list.size
    val cols = (1..n).maxBy { k -> val r = (n + k - 1) / k; min(a.width() / k, a.height() / r) * 100 - (r * k - n) }
    val rows = (n + cols - 1) / cols
    val cw = a.width() / cols; val ch = a.height() / rows
    val label = ch > cw * 1.12f && ch > 74
    list.forEachIndexed { i, g ->
        val row = i / cols; val inRow = if (row == rows - 1) n - row * cols else cols
        val x = a.left + (a.width() - inRow * cw) / 2 + (i % cols + 0.5f) * cw
        val s0 = min(cw - 8, ch - (if (label) 20f else 0f) - if (rows > 1) 8f else 0f).coerceAtMost(150f)
        val y = a.top + (row + 0.5f) * ch - if (label) 10f else 0f
        val sw = max(4.5f, s0 * 0.105f)
        ring(x, y, s0 / 2 - sw / 2, sw, colors[i] and 0xFFFFFF or (0x33 shl 24))
        arc(x, y, s0 / 2 - sw / 2, 0f, 360 * g.f.coerceIn(0.004f, 1f), sw, colors[i])
        if (s0 > 62) {
            icon(g.icon, x, y - s0 * 0.15f, s0 * 0.22f, colors[i], true)
            val sz = min(fit(g.say, s0 * 0.62f, s0 * 0.16f, 700), 26f)
            textMid(g.say, x, y + s0 * 0.13f, sz, align = Align.Center, weight = 700, voice = Voice.Display)
        } else icon(g.icon, x, y, s0 * 0.42f, colors[i], true)
        if (label) text(g.name, x, y + s0 / 2 + 17, 12.5f, c.dim, Align.Center, maxW = cw - 4)
    }
}

private fun Scene.ringBars(list: List<Reading>, colors: List<Int>) {
    val a = if (c.clear) area else RectF(pad * 0.7f, pad * 0.7f, w - pad * 0.7f, h - pad * 0.7f)
    val gap = 6f
    val shown = list.take(((a.height() + gap) / 28f).toInt().coerceAtLeast(1))
    val bh = min((a.height() - gap * (shown.size - 1)) / shown.size, 64f)
    val y0 = a.centerY() - (bh * shown.size + gap * (shown.size - 1)) / 2
    val rad = min(innerRadius(pad * 0.7f), bh / 2)
    shown.forEachIndexed { i, g ->
        val r = RectF(a.left, y0 + i * (bh + gap), a.right, y0 + i * (bh + gap) + bh)
        val shape = com.aalish.tessera.core.draw.Shapes.squircle(r, rad)
        path(shape, colors[i] and 0xFFFFFF or (0x33 shl 24))
        val x = r.left + r.width() * g.f.coerceIn(0f, 1f)
        fun words(fg: Int, sub: Int) {
            icon(g.icon, r.left + min(bh * 0.52f, 26f), r.centerY(), min(bh * 0.5f, 24f), fg, true)
            val tx = r.left + min(bh * 0.52f, 26f) * 2
            val sz = min(19f, bh * 0.42f).coerceAtLeast(12f)
            val vw = measure(g.say, sz, 700, Voice.Display)
            textMid(g.say, r.right - 12, r.centerY(), sz, fg, Align.End, 700, Voice.Display)
            if (r.right - 24 - vw - tx > 40) textMid(g.name, tx, r.centerY(), min(15f, sz), sub, weight = 600, maxW = r.right - 24 - vw - tx)
        }
        words(c.text, c.text)
        // The same words again in the fill's own ink, revealed only where the bar has reached.
        clipped(shape) {
            val cut = android.graphics.Path().apply { addRoundRect(RectF(r.left, r.top, x, r.bottom), min(rad, bh / 2) * 0.6f, min(rad, bh / 2) * 0.6f, android.graphics.Path.Direction.CW) }
            clipped(cut) { rect(r, colors[i]); val on = listOf(c.onAccent, c.onAccent3, c.onAccent2, c.onAccent)[i]; words(on, on) }
        }
    }
}
