package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Days until a date, or since it once it has passed. */
val countdownSpec = WidgetSpec(
    id = "countdown", name = "Countdown", category = Category.Calendar,
    blurb = "Days until the thing you are waiting for, or since the day that mattered.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("number", "Big number"), StyleSpec("ring", "Ring"), StyleSpec("ticket", "Ticket"), StyleSpec("poster", "Poster")),
    options = listOf(
        OptionSpec.Text("title", "Title", "Holiday", "What are you counting to?"),
        // Six weeks from the day the app starts, so a new countdown is never already over.
        OptionSpec.Date("date", "Date", LocalDate.now().plusDays(42).toString()),
    ),
    refresh = Refresh.Daily,
) {
    val k = count()
    description = if (k.n == 0) "${k.title}, today" else "${k.title}, ${abs(k.n)} ${k.unit}"
    whole(Action.CalendarAt(dayMs(k.day)))
    when {
        w < 100 && h < 130 -> cell(k)
        h < 120 -> strip(k)
        style == "ring" -> ringFace(k)
        style == "ticket" -> ticket(k)
        style == "poster" -> poster(k)
        else -> number(k)
    }
}

/** [n] is days from today: positive ahead, negative behind. [big] is what the hero shows. */
private class Count(val title: String, val day: LocalDate, val n: Int, val big: String, val unit: String, val short: String, val date: String, val brief: String, val frac: Float)

private fun Scene.count(): Count {
    // A preview has no saved date; it counts to six weeks from its own "today".
    val day = cfg.options["date"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: d.today.plusDays(42)
    val n = ChronoUnit.DAYS.between(d.today, day).toInt()
    val a = abs(n)
    // The ring measures against the next round span: a week, a month, a hundred days, a year, and so on.
    val span = listOf(7, 30, 100, 365, 1000, 3650).firstOrNull { it >= a } ?: (a / 3650 + 1) * 3650
    val frac = if (n >= 0) 1f - a / span.toFloat() else a / span.toFloat()
    val at = day.atStartOfDay(d.now.zone)
    return Count(
        cfg.opt("title", "Holiday").trim().ifEmpty { "Countdown" }, day, n,
        if (n == 0) "Today" else "$a",
        when { n == 0 -> ""; n > 0 -> "${plural(a, "day")} to go"; else -> "${plural(a, "day")} since" },
        if (n == 0) "" else plural(a, "day"),
        format(if (day.year == d.today.year) "EEE d MMMM" else "d MMM yyyy", at),
        format(if (day.year == d.today.year) "d MMM" else "MMM yyyy", at),
        frac.coerceIn(0f, 1f),
    )
}

/** The date written out, or its short form where the long one would be cut off. */
private fun Scene.dateFor(k: Count, size: Float, room: Float) = if (measure(k.date, size) <= room) k.date else k.brief

/** Title above, the number as large as the tile allows below. */
private fun Scene.number(k: Count) {
    val a = area
    val ts = (s * 0.1f).coerceIn(14f, 20f)
    val th = paragraph(k.title, a.left, a.top - ts * 0.18f, if (wide) a.width() * 0.55f else a.width(), ts, weight = 600, maxLines = 2, lineHeight = 1f)
    val dated = h >= 150
    if (dated) text(dateFor(k, 12.5f, a.width()), a.left + 0.5f, a.top - ts * 0.18f + th + 13, 12.5f, c.dim, maxW = a.width())
    val top = a.top + th + if (dated) 24f else 6f
    val unit = k.unit.isNotEmpty()
    val us = if (s >= 180) 14.5f else 13f
    val room = a.bottom - top - (if (unit) us + 8 else 0f)
    val ns = fit(k.big, if (wide) a.width() * 0.6f else a.width(), room, 700).coerceAtMost(s * 0.78f)
    val base = a.bottom - if (unit) us + 7 else 0f
    val end = wide
    text(k.big, if (end) a.right + ns * 0.02f else a.left - ns * 0.04f, base, ns, c.text, if (end) Align.End else Align.Start, 700, Voice.Display)
    if (unit) text(k.unit, if (end) a.right else a.left + 0.5f, a.bottom - 1, us, c.accent, if (end) Align.End else Align.Start, 600)
}

/** A ring that closes as the day approaches, measured against the next round span of days. */
private fun Scene.ringFace(k: Count) {
    val a = area
    val side = w >= h * 1.25f && w >= 240
    val ts = (s * 0.085f).coerceIn(13.5f, 18f)
    val under = if (side) 0f else ts + 12 + (if (a.height() >= 150) 16f else 0f)
    val dia = min(if (side) a.width() * 0.5f else a.width(), a.height() - under)
    val x = if (side) a.left + dia / 2 else cx
    val block = dia + under
    val top = if (side) cy - dia / 2 else cy - block / 2
    val y = top + dia / 2
    val sw = (dia * 0.085f).coerceIn(5f, 13f)
    ring(x, y, dia / 2 - sw / 2, sw, c.track)
    arc(x, y, dia / 2 - sw / 2, 0f, 360f * k.frac.coerceAtLeast(0.004f), sw, c.accent)
    val inner = dia - sw * 2 - dia * 0.2f
    val label = k.short.isNotEmpty() && dia >= 76
    val ns = fit(k.big, inner, dia * 0.3f, 700)
    val dh = digitH(ns, 700)
    val mid = if (label) y - 8 else y
    textMid(k.big, x, mid, ns, c.text, Align.Center, 700, Voice.Display)
    if (label) text(k.short, x, mid + dh / 2 + 17, 12.5f, c.dim, Align.Center)
    if (side) {
        val tx = a.left + dia + 18
        val tw = a.right - tx
        val th = paragraph(k.title, tx, 0f, tw, ts + 2, weight = 600, maxLines = 2, lineHeight = 1f, measureOnly = true)
        val t0 = cy - (th + 32) / 2
        paragraph(k.title, tx, t0, tw, ts + 2, weight = 600, maxLines = 2, lineHeight = 1f)
        if (k.unit.isNotEmpty()) text(k.unit.replaceFirstChar { it.uppercase() }, tx, t0 + th + 13, 13f, c.accent, weight = 600, maxW = tw)
        text(dateFor(k, 12.5f, tw), tx, t0 + th + 31, 12.5f, c.dim, maxW = tw)
    } else {
        text(k.title, cx, top + dia + 10 + digitH(ts, 600, Voice.Label), ts, c.text, Align.Center, 600, maxW = a.width())
        if (a.height() >= 150) text(dateFor(k, 12f, a.width()), cx, top + block, 12f, c.dim, Align.Center, maxW = a.width())
    }
}

/** A ticket in the accent colour: what it is for on the main part, the days on the stub, a perforation between. */
private fun Scene.ticket(k: Count) {
    val inset = if (bare) 0f else min(pad * 0.4f, 6f)
    val r = RectF(inset, inset, w - inset, h - inset)
    val across = w > h * 1.25f
    val notch = (s * 0.045f).coerceIn(6f, 10f)
    // Where the stub tears off.
    val cut = if (across) r.right - max(r.height() * 0.62f, 86f) else r.bottom - max(r.height() * 0.46f, 70f)
    val shape = Shapes.squircle(r, if (bare) min(cfg.corner, 28f) else innerRadius(inset))
    val bites = Path().apply {
        if (across) { addCircle(cut, r.top, notch, Path.Direction.CW); addCircle(cut, r.bottom, notch, Path.Direction.CW) }
        else { addCircle(r.left, cut, notch, Path.Direction.CW); addCircle(r.right, cut, notch, Path.Direction.CW) }
    }
    shape.op(bites, Path.Op.DIFFERENCE)
    path(shape, c.accent)
    val on = c.onAccent
    val quiet = on.alpha(0.76f)
    val holes = on.alpha(0.3f)
    val m = (s * 0.085f).coerceIn(11f, 18f)
    if (across) {
        var y = r.top + notch + 7
        while (y <= r.bottom - notch - 6) { circle(cut, y, 1.3f, holes); y += 6.5f }
        val tw = cut - notch - r.left - m * 2
        val ts = (s * 0.11f).coerceIn(15f, 22f)
        val th = paragraph(k.title, 0f, 0f, tw, ts, weight = 700, maxLines = 2, lineHeight = 1f, measureOnly = true)
        val t0 = cy - (th + 19) / 2
        paragraph(k.title, r.left + m, t0, tw, ts, on, weight = 700, maxLines = 2, lineHeight = 1f)
        text(dateFor(k, 12.5f, tw), r.left + m + 0.5f, t0 + th + 16, 12.5f, quiet, maxW = tw)
        val sx = (cut + r.right) / 2
        val sw = r.right - cut - notch - 14
        val ns = fit(k.big, sw, r.height() * 0.36f, 700)
        val dh = digitH(ns, 700)
        val unit = k.short.isNotEmpty()
        val mid = if (unit) cy - 9 else cy
        textMid(k.big, sx, mid, ns, on, Align.Center, 700, Voice.Display)
        if (unit) text(k.unit, sx, mid + dh / 2 + 18, 12.5f, quiet, Align.Center, 600, maxW = sw + 8)
    } else {
        var x = r.left + notch + 7
        while (x <= r.right - notch - 6) { circle(x, cut, 1.3f, holes); x += 6.5f }
        val tw = r.width() - m * 2
        val ts = (s * 0.105f).coerceIn(14f, 21f)
        val dated = cut - r.top >= 78
        val th = paragraph(k.title, 0f, 0f, tw, ts, weight = 700, maxLines = 2, lineHeight = 1f, measureOnly = true)
        val t0 = (r.top + cut) / 2 - (th + if (dated) 17f else 0f) / 2
        paragraph(k.title, r.left + m, t0, tw, ts, on, weight = 700, maxLines = 2, lineHeight = 1f)
        if (dated) text(dateFor(k, 12.5f, tw), r.left + m + 0.5f, t0 + th + 15, 12.5f, quiet, maxW = tw)
        val unit = k.unit.isNotEmpty()
        val stub = r.bottom - cut
        val us = 12.5f
        val uw = if (unit) measure(k.unit, us, 600) else 0f
        // Number and unit share a baseline when there is width for both; otherwise the unit goes underneath.
        val beside = unit && tw >= 150
        val ns = fit(k.big, if (beside) tw - uw - 10 else tw, stub - notch - (if (unit && !beside) 34f else 20f), 700)
        val dh = digitH(ns, 700)
        if (beside) {
            val base = cut + stub / 2 + dh / 2 + notch * 0.2f
            val nw = text(k.big, r.left + m - ns * 0.03f, base, ns, on, Align.Start, 700, Voice.Display)
            text(k.unit, r.left + m + nw + 9, base, us, quiet, weight = 600)
        } else {
            val block = dh + if (unit) 17f else 0f
            val top = cut + notch * 0.3f + (stub - notch * 0.3f - block) / 2
            text(k.big, r.left + m - ns * 0.03f, top + dh, ns, on, Align.Start, 700, Voice.Display)
            if (unit) text(k.unit, r.left + m + 0.5f, top + block, us, quiet, weight = 600, maxW = tw)
        }
    }
}

/** A type poster: the number as a giant ghost running off the tile, the words set large over it. */
private fun Scene.poster(k: Count) {
    val a = area
    val ghost = if (bare) c.text.alpha(0.13f) else c.soft
    val gs = min(fit(k.big, w * 1.02f, 1e6f, 700), h * 1.15f)
    val gh = digitH(gs, 700)
    val draw = { text(k.big, w + gs * 0.03f, h + gh * (if (bare) 0f else 0.12f), gs, ghost, Align.End, 700, Voice.Display) }
    if (bare) draw() else clipped(panelPath()) { draw() }
    val ts = fitParagraph(k.title, a.width(), a.height() * 0.5f, 15f, (s * 0.19f).coerceIn(18f, 40f), 700, Voice.Display, 0.98f)
    val th = paragraph(k.title, a.left - ts * 0.03f, a.top - ts * 0.16f, a.width(), ts, c.text, weight = 700, voice = Voice.Display, maxLines = 3, lineHeight = 0.98f)
    val line = if (k.n == 0) "Today" else "${k.big} ${k.unit}"
    val ls = if (s >= 180) 15f else 13.5f
    text(line, a.left + 0.5f, a.top + th + ls * 0.9f, ls, c.accent, weight = 700, maxW = a.width())
    if (h >= 150) text(dateFor(k, 12.5f, a.width()), a.left + 0.5f, a.top + th + ls * 0.9f + 18, 12.5f, c.dim, maxW = a.width())
}

/** A strip: the number, then what it counts. */
private fun Scene.strip(k: Count) {
    val a = area
    val tile = style == "ticket"
    if (tile) {
        val inset = if (bare) 0f else min(pad * 0.4f, 6f)
        tile(RectF(inset, inset, w - inset, h - inset), c.accent, if (bare) min(cfg.corner, 28f) else innerRadius(inset))
    }
    val on = if (tile) c.onAccent else c.text
    val quiet = if (tile) c.onAccent.alpha(0.76f) else c.dim
    val left = a.left + if (tile) 5f else 0f
    if (w < 150) {
        // Too narrow for words beside the number: the title goes on top, in full if it can.
        val ns = min(fit(k.big, a.width() * 0.6f, 1e6f, 700), a.height() * 0.62f)
        val dh = digitH(ns, 700)
        val top = cy - (9 + 9 + dh) / 2
        text(k.title, left + 0.5f, top + 9, 12.5f, quiet, weight = 600, maxW = a.right - left - if (tile) 5f else 0f)
        val nw = text(k.big, left - ns * 0.03f, top + 18 + dh, ns, on, Align.Start, 700, Voice.Display)
        if (k.short.isNotEmpty()) text(k.short, left + nw + 6, top + 18 + dh, 12.5f, if (tile) quiet else c.accent, weight = 600)
        return
    }
    val ns = fit(k.big, a.width() * 0.44f, a.height() * 0.6f, 700)
    val nw = text(k.big, left - ns * 0.03f, cy + digitH(ns, 700) / 2, ns, on, Align.Start, 700, Voice.Display)
    val x = left + nw + 11
    val room = a.right - x - if (tile) 5f else 0f
    if (room < 34) return
    val long = w >= 250 && room - measure(k.title, 15f, 600) - 14 >= measure(k.date, 12.5f)
    val second = if (k.unit.isEmpty()) k.date else if (measure(k.unit, 12.5f, 600) <= room) k.unit else k.short
    textMid(k.title, x, cy - 10, 15f, on, weight = 600, maxW = room)
    textMid(second, x, cy + 10.5f, 12.5f, if (tile) quiet else c.accent, weight = 600, maxW = room)
    if (long) textMid(k.date, a.right - if (tile) 5f else 0f, cy, 12.5f, quiet, Align.End)
}

/** One cell: the number over its unit. */
private fun Scene.cell(k: Count) {
    val a = area
    val named = h >= 88 && measure(k.title, 11.5f, 600) <= a.width()
    val unit = k.short.isNotEmpty() && h >= 64
    val ns = min(fit(k.big, a.width(), 1e6f, 700), h * 0.36f)
    val dh = digitH(ns, 700)
    val block = (if (named) 18f else 0f) + dh + if (unit) 16f else 0f
    val top = cy - block / 2
    if (named) text(k.title, cx, top + 9, 11.5f, c.dim, Align.Center, 600, maxW = a.width())
    text(k.big, cx, top + (if (named) 18f else 0f) + dh, ns, c.text, Align.Center, 700, Voice.Display)
    if (unit) text(k.short, cx, top + block, 11.5f, c.accent, Align.Center, 600)
}
