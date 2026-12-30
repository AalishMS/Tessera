package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.meter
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

private val tiles = listOf(
    Triple("clock", "Clock", "schedule"), Triple("date", "Date", "calendar_today"), Triple("weather", "Weather", "partly_cloudy_day"), Triple("battery", "Battery", "battery_full"),
    Triple("event", "Next event", "event"), Triple("music", "Music", "music_note"), Triple("steps", "Steps", "footprint"), Triple("tasks", "Tasks", "checklist"),
    Triple("storage", "Storage", "hard_drive"), Triple("day", "Day so far", "hourglass_top"),
)
private const val START = "clock,weather,battery,date,event,steps,music,tasks"

/** One instrument panel for everything. The first tile is the hero; the rest line up under it in rows that always close. */
val bentoSpec = WidgetSpec(
    id = "bento", name = "Bento", category = Category.Mix,
    blurb = "Several widgets in one, packed to fit any size.",
    cols = 4, rows = 3,
    styles = listOf(StyleSpec("quiet", "Quiet")),
    options = listOf(OptionSpec.Pick("tiles", "Tiles, first one largest", tiles, 10, START)),
    needs = setOf(Need.Battery, Need.Weather, Need.Calendar, Need.Steps, Need.Media, Need.Tasks, Need.Device),
    refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    description = "Dashboard"
    val ids = cfg.opt("tiles", START).split(',').filter { id -> tiles.any { it.first == id } && !(id == "music" && !d.sample && d.media?.title.isNullOrBlank()) && !(id == "event" && !d.sample && d.calendar != null && nextEvent() == null) }
    if (ids.isEmpty()) { panel(); needs("dashboard_customize", "Choose tiles", Action.Edit); return@WidgetSpec }
    // In dots and pixels it is one panel split by rules. Smooth tiles are separate pieces with air between them.
    if (grainy) panel()
    val gap = if (grainy) 0f else if (cfg.backdrop == Backdrop.Clear) 4f else 7f
    val lanes = (w / 78f).roundToInt().coerceIn(1, 6)
    val rows = flow(ids, lanes, (h / 96f).roundToInt().coerceIn(1, 6))
    val edge = if (grainy) pad * 0.35f else 0f
    // The hero's row stands taller than the others.
    val lead = if (rows.size > 1) 1.28f else 1f
    val unit = (h - edge * 2 - gap * (rows.size - 1)) / (rows.size - 1 + lead)
    // Values share one size, so the rows read as one set of instruments.
    val lane = (w - edge * 2) / lanes
    val value = min(fit("88°", lane - 18, unit * 0.36f, 600), 44f)
    // Same inset everywhere, so left edges line up down the panel.
    val air = if (grainy) (min(lane, unit) * 0.15f).coerceIn(8f, 14f) else 0f
    val seen = rows.flatten().map { it.first }.toSet()
    var y = edge
    rows.forEachIndexed { j, row ->
        val rh = if (j == 0) unit * lead else unit
        val total = row.sumOf { it.second }
        val each = (w - edge * 2 - gap * (row.size - 1)) / total
        var x = edge
        row.forEachIndexed { i, (id, span) ->
            val r = RectF(x, y, x + each * span, y + rh)
            if (grainy && i > 0) rule(x, y + rh * 0.17f, x, y + rh * 0.83f)
            tile(id, r, j == 0 && i == 0, value, air, seen)
            x = r.right + gap
        }
        if (grainy && j > 0) rule(edge + pad * 0.7f, y, w - edge - pad * 0.7f, y)
        y += rh + gap
    }
}

/** Fills rows of [lanes] in order. A wide tile that no longer fits lets the next small one go first, and shrinks if it must. */
private fun flow(ids: List<String>, lanes: Int, rows: Int): List<List<Pair<String, Int>>> {
    fun wish(id: String, first: Boolean) = when {
        lanes == 1 -> 1
        // On a big panel the hero is three quarters of the top row.
        first -> if (lanes >= 4 && rows > 1) lanes - 1 else 2
        id == "event" || id == "music" -> 2
        else -> 1
    }
    val left = ids.toMutableList()
    val out = ArrayList<List<Pair<String, Int>>>()
    while (left.isNotEmpty() && out.size < rows) {
        var room = lanes
        val row = ArrayList<Pair<String, Int>>()
        while (room > 0 && left.isNotEmpty()) {
            val first = out.isEmpty() && row.isEmpty()
            val at = left.indexOfFirst { wish(it, first) <= room }.let { if (it < 0) 0 else it }
            val id = left.removeAt(at)
            val span = min(wish(id, first), room)
            row += id to span
            room -= span
        }
        // Whatever is over goes to the tile that can say most with it.
        if (room > 0) { val i = row.indexOfFirst { it.first in setOf("event", "music", "tasks", "clock") }.let { if (it < 0) row.lastIndex else it }; row[i] = row[i].first to row[i].second + room }
        out += row
    }
    return out
}

private fun Scene.tile(id: String, r: RectF, hero: Boolean, value: Float, air: Float, seen: Set<String>) {
    val rad = min(cfg.corner, least(r) / 2)
    if (!grainy) panel(r, corner = rad)
    val p = if (grainy) air else (least(r) * 0.16f).coerceIn(9f, 18f)
    val a = inset(r, p)
    // One colour on the whole panel, and it belongs to the hero.
    val pop = if (hero) c.pop else c.text
    val broad = r.width() > 118 && r.width() > r.height() * 1.15f
    val size = if (hero) min(fit("88°", a.width() * 0.6f, a.height() * 0.5f, 600), 80f) else value
    /** Icon above, number on the floor of the tile. Every small tile is built like this. */
    fun reading(ic: String, t: String, frac: Float?, sub: String? = null) {
        val k = min(18f, a.height() * 0.3f)
        iconFrom(ic, a.left, a.top + k / 2, k, c.dim, true)
        if (frac != null) {
            val mw = min(a.width() - k - 7, 84f)
            val mh = if (grainy) 4.5f else 5f
            if (mw > 14) meter(RectF(a.left + k + 7, a.top + k / 2 - mh / 2, a.left + k + 7 + mw, a.top + k / 2 + mh / 2), frac, if (hero || grainy) c.text else c.accent, tip = pop)
        }
        val sz = min(size, fit(t, a.width(), a.height() * 0.6f, 600))
        val tw = text(t, a.left, a.bottom - 1, sz, if (hero && frac == null) c.pop else c.text, weight = 600, voice = Voice.Display)
        if (sub != null && a.width() - tw > 60) text(sub, a.left + tw + 12, a.bottom - 1, 14f, c.dim, maxW = a.width() - tw - 12)
    }
    when (id) {
        "clock" -> { tap(r, Action.Alarms, rad); time(a, broad, hero, seen) }
        "date" -> {
            tap(r, Action.CalendarAt(ms()), rad)
            text(format(if (broad) "EEEE" else "EEE"), a.left, a.top + 12, 14f, c.dim, weight = 600, maxW = a.width())
            val tw = text(format("d"), a.left, a.bottom - 1, size, if (hero) c.pop else c.text, weight = 600, voice = Voice.Display)
            if (broad) text(format("MMMM"), a.left + tw + 10, a.bottom - 1, 14f, c.dim, maxW = a.width() - tw - 10)
        }
        "weather" -> {
            val wx = d.weather
            // A tap chosen for the whole widget covers the weather too.
            if (wx == null) tap(r, Action.Page("weather"), rad) else if (cfg.tap.isBlank()) tap(r, Action.Weather, rad)
            if (wx == null) { hint("partly_cloudy_day", "Set up weather", r); return }
            val t = "${wx.temp.roundToInt()}°"
            if (broad) {
                val k = min(a.height() * 0.86f, a.width() * 0.44f)
                sky(wx.sky, wx.day, a.right - k / 2, a.top + k / 2, k, pop = pop)
                val sz = min(fit("88°", a.width() - k - 8, a.height() * 0.44f, 600), 60f)
                text(t, a.left, a.top + digitH(sz, 600) + 1, sz, weight = 600, voice = Voice.Display)
                val label = wx.sky.label
                text(label, a.left, a.bottom - 2, 14f, c.dim, weight = 500, maxW = a.width())
            } else {
                val k = min(26f, a.height() * 0.42f)
                sky(wx.sky, wx.day, a.left + k / 2, a.top + k * 0.46f, k, pop = pop)
                text(t, a.left, a.bottom - 1, min(size, fit("88°", a.width() + 4, a.height() * 0.6f, 600)), weight = 600, voice = Voice.Display)
            }
        }
        "battery" -> {
            val b = d.battery ?: return
            tap(r, Action.Screen("android.intent.action.POWER_USAGE_SUMMARY"), rad)
            reading(if (b.charging) "bolt" else "battery_full", "${b.level}", b.level / 100f, if (b.charging) "percent, charging" else "percent")
        }
        "steps" -> {
            val s = d.steps
            tap(r, if (s == null) Action.Page("permissions/Steps") else Action.Edit, rad)
            if (s == null) { hint("footprint", "Allow steps", r); return }
            val short = if (s.today < 1000) "${s.today}" else if (s.today < 10_000) "%.1fk".format(s.today / 1000f) else "${s.today / 1000}k"
            reading("footprint", if (broad) "%,d".format(s.today) else short, s.today / s.goal.toFloat().coerceAtLeast(1f), "steps")
        }
        "storage" -> {
            val v = d.device ?: return
            tap(r, Action.Screen("android.settings.INTERNAL_STORAGE_SETTINGS"), rad)
            val f = v.storageUsed / v.storageTotal.toFloat().coerceAtLeast(1f)
            reading("hard_drive", "${(f * 100).toInt()}", f, "percent full")
        }
        "day" -> {
            tap(r, Action.Edit, rad)
            val f = (d.now.hour * 60 + d.now.minute) / 1440f
            reading("hourglass_top", "${(f * 100).toInt()}", f, "percent of today")
        }
        "event" -> {
            if (d.calendar == null) { tap(r, Action.Page("permissions/Calendar"), rad); hint("event", "Allow calendar", r); return }
            val e = nextEvent()
            tap(r, e?.let { Action.CalendarEvent(it.id, it.begin, it.end) } ?: Action.CalendarAt(ms()), rad)
            if (e == null) { hint("event", "Nothing planned", r); return }
            if (!e.allDay && (e.begin - ms()) in 0..3_600_000) staleAfter(Refresh.Minute)
            if (r.width() < 110) { reading("event", if (e.allDay) "Today" else clockText(e.begin).substringBefore(' '), null); return }
            text(whenText(e).replaceFirstChar { it.uppercase() }, a.left, a.top + 12, 14f, if (hero) c.pop else c.dim, weight = 600, maxW = a.width())
            val set = setWords(e.title, a.width(), a.height() - 24, 14f, if (hero) 34f else 24f)
            drawWords(set, a, a.bottom - set.height - 1)
        }
        "music" -> {
            val m = d.media
            if (m == null) { tap(r, Action.Page("permissions/Media"), rad); hint("music_note", "Allow music", r); return }
            if (m.pkg.isNotEmpty()) tap(r, Action.App(m.pkg), rad)
            val sign = if (m.playing) "pause" else "play_arrow"
            val art = m.art
            if (r.width() < 118) {
                if (!grainy && art != null) image(art, r, rad)
                val k = min(least(a) * 0.62f, 44f)
                if (!grainy) circle(r.centerX(), r.centerY(), k * 0.66f, if (art != null) 0xB3000000.toInt() else c.tile)
                icon(sign, r.centerX(), r.centerY(), k, if (!grainy && art != null) -1 else pop, true)
                tap(r, Action.Media("toggle"), rad); return
            }
            // A cover would be the only photograph on a panel of marks, so there the button stands in its place.
            val k = if (grainy) min(a.height() * 0.62f, 34f) else min(r.height() - p, a.width() * 0.38f)
            val box = if (grainy) RectF(a.left, a.centerY() - k / 2, a.left + k, a.centerY() + k / 2) else RectF(r.left + p * 0.5f, r.centerY() - k / 2, r.left + p * 0.5f + k, r.centerY() + k / 2)
            if (!grainy) {
                if (art != null) image(art, box, max(rad - p * 0.5f, 8f)) else tile(box, c.soft, max(rad - p * 0.5f, 8f))
                circle(box.centerX(), box.centerY(), k * 0.27f, 0xB3000000.toInt())
            }
            icon(sign, box.centerX(), box.centerY(), if (grainy) k else k * 0.34f, if (grainy) pop else -1, true)
            val x = box.right + if (grainy) 13f else 11f
            val tw = r.right - p * 0.7f - x
            // A long title takes a second line before it is cut.
            val hh = paragraph(m.title, x, 0f, tw, 15f, weight = 700, maxLines = if (r.height() > 78) 2 else 1, measureOnly = true)
            val y = r.centerY() - (hh + 18) / 2
            paragraph(m.title, x, y, tw, 15f, weight = 700, maxLines = if (r.height() > 78) 2 else 1)
            text(m.artist, x, y + hh + 14, 13f, c.dim, maxW = tw)
            tap(RectF(r.left, r.top, box.right + 5, r.bottom), Action.Media("toggle"), rad)
        }
        "tasks" -> {
            val open = d.tasks.filter { !it.done }
            tap(r, Action.Page("tasks"), rad)
            reading("checklist", "${open.size}", null, open.firstOrNull()?.text ?: "all done")
        }
    }
}

/** The time as large as the tile allows. On its own it also carries the date and the temperature. */
private fun Scene.time(a: RectF, broad: Boolean, hero: Boolean, seen: Set<String>) {
    val alone = w < 200 && h < 130
    if (!broad && a.width() < 100) {
        val sz = min(fitClock("HH", a.width() * 0.92f, a.height() * 0.37f, 600), 90f)
        val dh = digitH(sz, 600)
        val gap = max(12f, dh * 0.42f)
        // The two dots of the colon, lying down between the hours and the minutes.
        clock("HH", "hh", a.centerX(), a.centerY() - gap / 2, sz, align = Align.Center, weight = 600)
        clock("mm", "mm", a.centerX(), a.centerY() + gap / 2 + dh, sz, align = Align.Center, weight = 600)
        val dot = max(textCell(sz, 600), if (grainy) 0f else sz * 0.11f)
        for (i in listOf(-1, 1)) circle(a.centerX() + i * dot * 1.5f, a.centerY(), dot / 2, if (hero) c.pop else c.text)
        return
    }
    val foot = a.height() > 62 && "date" !in seen
    val sz = min(fitClock(hourPattern("HH:mm", "h:mm"), a.width(), a.height() - if (foot) 24f else 0f, 600), 150f)
    val dh = digitH(sz, 600)
    val y = if (foot) a.top + (a.height() - 22 - dh) / 2 + dh else a.centerY() + dh / 2
    clock("HH:mm", "h:mm", a.left, y, sz, weight = 600, pop = if (hero) { s, i -> s[i] == ':' } else null)
    if (!foot) return
    val temp = if (alone) d.weather?.let { "${it.temp.roundToInt()}°" } else null
    val room = a.width() - if (temp != null) measure(temp, 14f, 600) + 12 else 0f
    val long = format(if (a.width() > 190 || !alone && a.width() > 140) "EEEE, d MMMM" else "EEE d MMM")
    text(if (measure(long, 14f, 500) <= room) long else format("EEE d"), a.left, a.bottom - 2, 14f, c.dim, weight = 500, maxW = room)
    if (temp != null) text(temp, a.right, a.bottom - 2, 14f, c.text, Align.End, 600)
}

private fun Scene.hint(ic: String, t: String, r: RectF) {
    if (r.width() < 118) { icon(ic, r.centerX(), r.centerY(), least(r) * 0.36f, c.dim, true); return }
    icon(ic, r.left + 28, r.centerY(), 24f, c.dim, true)
    textMid(t, r.left + 50, r.centerY(), 14f, weight = 600, maxW = r.width() - 60)
}
