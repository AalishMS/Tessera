package com.aalish.tessera.widgets.time

import android.graphics.RectF
import android.os.SystemClock
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

/**
 * A focus timer. Tapping the widget starts or pauses it; the seconds are counted by the system, and the ring
 * catches up every minute.
 */
val focusSpec = WidgetSpec(
    id = "focus", name = "Focus timer", category = Category.Personal,
    blurb = "One tap starts a focus session and counts it down right on the home screen.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ring", "Ring"), StyleSpec("ticks", "Dial"), StyleSpec("block", "Big digits")),
    options = listOf(OptionSpec.Slider("minutes", "Session length", 5, 90, 25, "min")),
    refresh = Refresh.Minute,
) {
    val f = focus()
    description = when { f.running -> "Focus timer running, ${f.clock} left"; f.paused -> "Focus timer paused at ${f.clock}"; else -> "Focus timer, ${f.minutes} minutes" }
    whole(f.main)
    when {
        w < 100 && h < 130 -> cell(f)
        h < 120 -> strip(f)
        style == "block" -> block(f)
        else -> dial(f, ticks = style == "ticks")
    }
}

private class Focus(val minutes: Int, val total: Long, val left: Long, val running: Boolean, val paused: Boolean, val end: Long, val done: Int) {
    val idle get() = !running && !paused
    /** Share of the session still to go. */
    val frac get() = (left.toFloat() / total).coerceIn(0f, 1f)
    val clock: String get() = (left / 1000).let { if (it >= 3600) "%d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) else "%d:%02d".format(it / 60, it % 60) }
    /** The widest thing the clock can show, for sizing. */
    val widest get() = if (total >= 3_600_000) "8:88:88" else "88:88"
    val status get() = when { running -> "Focusing"; paused -> "Paused"; else -> "Ready" }
    val main: Action get() = Action.Timer(if (running) "pause" else "start", minutes)
    val reset: Action get() = Action.Timer("reset", minutes)
}

private fun Scene.focus(): Focus {
    val minutes = cfg.num("minutes", 25).coerceIn(1, 180)
    val total = minutes * 60_000L
    // A preview has no state: show a session a little way in.
    if (d.sample && state.isEmpty()) return Focus(minutes, total, total * 7 / 10, true, false, 0L, 2)
    val now = SystemClock.elapsedRealtime()
    val end = state["end"]?.toLongOrNull() ?: 0L
    val running = stateFlag("running") && end > now
    val kept = state["left"]?.toLongOrNull()?.takeIf { it > 0 }
    val left = when { running -> end - now; kept != null -> kept; else -> total }
    return Focus(minutes, total, left.coerceIn(0, total), running, !running && kept != null, end, stateInt("done"))
}

/** The time: native and ticking while running (system font, so sized with room to spare), drawn otherwise. */
private fun Scene.time(f: Focus, x: Float, base: Float, size: Float, color: Int, align: Align, weight: Int) =
    chrono(f.end, countDown = true, running = f.running, idle = f.clock, x = x, y = base, size = size, color = color, align = align, weight = weight, voice = Voice.Display)

/** Four small marks: sessions finished in the current set of four. */
private fun Scene.sessions(f: Focus, x: Float, y: Float, align: Align = Align.Center) {
    val gap = 9f
    val left = when (align) { Align.Start -> x + 2.5f; Align.End -> x - gap * 3 - 2.5f; Align.Center -> x - gap * 1.5f }
    val lit = if (f.done > 0 && f.done % 4 == 0) 4 else f.done % 4
    for (i in 0 until 4) circle(left + gap * i, y, 2.5f, if (i < lit) c.accent else c.track)
}

/** Start or pause as a filled pill, and reset beside it once a session is under way. Returns nothing; [x] is the row's centre or left edge. */
private fun Scene.controls(f: Focus, x: Float, mid: Float, hgt: Float, align: Align, label: Boolean) {
    val name = when { f.running -> "Pause"; f.paused -> "Resume"; else -> "Start" }
    val ic = if (f.running) "pause" else "play_arrow"
    val pw = if (label) hgt * 0.62f + measure(name, 13.5f, 600) + hgt * 0.5f + 8 else hgt * 1.75f
    val total = pw + if (f.idle) 0f else hgt + 8
    val left = when (align) { Align.Start -> x; Align.End -> x - total; Align.Center -> x - total / 2 }
    val pill = RectF(left, mid - hgt / 2, left + pw, mid + hgt / 2)
    rect(pill, c.accent, hgt / 2)
    if (label) {
        icon(ic, left + hgt * 0.62f, mid, hgt * 0.62f, c.onAccent, true)
        textMid(name, left + hgt * 0.62f + hgt * 0.31f + 5, mid, 13.5f, c.onAccent, weight = 600)
    } else {
        icon(ic, pill.centerX(), mid, hgt * 0.66f, c.onAccent, true)
    }
    tap(pill, f.main, hgt / 2)
    if (!f.idle) {
        val rx = left + pw + 8 + hgt / 2
        circle(rx, mid, hgt / 2, c.tile)
        icon("restart_alt", rx, mid, hgt * 0.58f, c.text)
        tap(RectF(rx - hgt / 2 - 3, mid - hgt / 2 - 3, rx + hgt / 2 + 3, mid + hgt / 2 + 3), f.reset, hgt / 2 + 3)
    }
}

/** The gauge shows what is left: a ring that shortens, or sixty ticks that go out one by one. */
private fun Scene.gauge(f: Focus, x: Float, y: Float, dia: Float, ticks: Boolean) {
    if (ticks) {
        val r = dia / 2
        val lit = (f.frac * 60).toInt().let { if (f.frac > 0 && it == 0) 1 else it }
        for (i in 0 until 60) {
            val major = i % 5 == 0
            val (x0, y0) = polar(x, y, r * (if (major) 0.82f else 0.87f), i * 6f)
            val (x1, y1) = polar(x, y, r - 1, i * 6f)
            line(x0, y0, x1, y1, (dia * (if (major) 0.022f else 0.016f)).coerceIn(1.4f, 4f), if (i < lit) c.accent else c.track)
        }
    } else {
        val sw = (dia * 0.085f).coerceIn(5f, 14f)
        ring(x, y, dia / 2 - sw / 2, sw, c.track)
        arc(x, y, dia / 2 - sw / 2, 0f, 360f * f.frac.coerceAtLeast(0.004f), sw, c.accent)
    }
}

private fun Scene.dial(f: Focus, ticks: Boolean) {
    val a = area
    val side = wide && w >= 240
    val row = if (s >= 190) 38f else 34f
    val under = !side && min(a.width(), a.height() - row - 10) >= 84
    val dia = if (side) a.height() else if (under) min(a.width(), a.height() - row - 10) else min(a.width(), a.height())
    val x = if (side) a.left + dia / 2 else cx
    val top = if (side) a.top else cy - (dia + if (under) row + 10 else 0f) / 2
    val y = top + dia / 2
    gauge(f, x, y, dia, ticks)
    val inner = dia * if (ticks) 0.6f else 0.64f
    val ts = fit(f.widest, inner, dia * 0.2f, 600)
    val dh = digitH(ts, 600)
    time(f, x, y + dh / 2, ts, c.text, Align.Center, 600)
    if (dia >= 96) text(f.status, x, y + dh / 2 + 19, 12.5f, if (f.running) c.accent else c.dim, Align.Center, 600)
    if (dia >= 112) sessions(f, x, y - dh / 2 - 15)
    if (side) {
        val tx = a.left + dia + 20
        val sub = if (f.done > 0) "${f.done} ${plural(f.done, "session")} done" else "${f.minutes} min session"
        val blockH = 13 + 20 + 18 + row
        val t0 = cy - blockH / 2
        text("Focus", tx, t0 + 13, 17f, c.text, weight = 600)
        text(sub, tx, t0 + 33, 12.5f, c.dim, maxW = a.right - tx)
        controls(f, tx, t0 + blockH - row / 2, row, Align.Start, label = a.right - tx >= 140)
    } else if (under) {
        controls(f, cx, top + dia + 10 + row / 2, row, Align.Center, label = a.width() >= 150)
    }
}

/** The digits as the hero, a thick bar of what is left, and the buttons along the bottom. */
private fun Scene.block(f: Focus) {
    val a = area
    val row = if (s >= 190) 38f else 34f
    text(f.status, a.left + 0.5f, a.top + 10, 13.5f, if (f.running) c.accent else c.dim, weight = 600)
    sessions(f, a.right, a.top + 5.5f, Align.End)
    val bar = (s * 0.055f).coerceIn(8f, 13f)
    val room = a.height() - 22 - row - 14 - bar - 12
    val ts = fit(f.widest, a.width() * (if (wide) 0.62f else 1f), room, 700)
    val dh = digitH(ts, 700)
    val mid = a.top + 22 + (a.bottom - row - 14 - a.top - 22) / 2
    val base = mid - (dh + 12 + bar) / 2 + dh
    time(f, a.left - ts * 0.03f, base, ts, c.text, Align.Start, 700)
    val track = RectF(a.left, base + 12, a.right, base + 12 + bar)
    rect(track, c.track, bar / 2)
    rect(RectF(a.left, track.top, a.left + max(bar, a.width() * f.frac), track.bottom), c.accent, bar / 2)
    controls(f, a.left, a.bottom - row / 2, row, Align.Start, label = a.width() >= 124)
    if (a.width() >= 250) text(if (f.done > 0) "${f.done} ${plural(f.done, "session")} done" else "${f.minutes} min session", a.right, a.bottom - row / 2 + 4.5f, 12.5f, c.dim, Align.End)
}

/** A strip: the time, a thin line of what is left, and one round button. */
private fun Scene.strip(f: Focus) {
    val a = area
    val br = min(a.height() / 2, 22f)
    val bx = a.right - br
    circle(bx, cy, br, c.accent)
    icon(if (f.running) "pause" else "play_arrow", bx, cy, br * 1.2f, c.onAccent, true)
    tap(RectF(bx - br - 4, cy - br - 4, bx + br + 4, cy + br + 4), f.main, br + 4)
    var right = bx - br - 12
    if (!f.idle && w >= 250) {
        val rx = right - br
        circle(rx, cy, br, c.tile)
        icon("restart_alt", rx, cy, br * 1.05f, c.text)
        tap(RectF(rx - br - 3, cy - br - 3, rx + br + 3, cy + br + 3), f.reset, br + 3)
        right = rx - br - 12
    }
    val ts = fit(f.widest, right - a.left, a.height() * 0.46f, 700)
    val dh = digitH(ts, 700)
    val lineH = 5f
    val top = cy - (dh + 10 + lineH) / 2
    time(f, a.left - ts * 0.03f, top + dh, ts, c.text, Align.Start, 700)
    val lw = min(right - a.left, measure(f.widest, ts, 700, Voice.Display))
    rect(RectF(a.left, top + dh + 10, a.left + lw, top + dh + 10 + lineH), c.track, lineH / 2)
    rect(RectF(a.left, top + dh + 10, a.left + max(lineH, lw * f.frac), top + dh + 10 + lineH), c.accent, lineH / 2)
}

/** One cell: the time with the ring round it when it fits, and a tap anywhere to start or pause. */
private fun Scene.cell(f: Focus) {
    val a = area
    val ts = min(fit(f.widest, a.width(), 1e6f, 700), h * 0.24f)
    val dh = digitH(ts, 700)
    val gh = if (h >= 70) 5f else 0f
    val ih = if (h >= 84) 22f else 0f
    val block = ih + dh + (if (gh > 0) 9 + gh else 0f)
    val top = cy - block / 2
    if (ih > 0) icon(if (f.running) "pause" else "play_arrow", cx, top + 8, 18f, c.accent, true)
    time(f, cx, top + ih + dh, ts, c.text, Align.Center, 700)
    if (gh > 0) {
        rect(RectF(a.left, top + block - gh, a.right, top + block), c.track, gh / 2)
        rect(RectF(a.left, top + block - gh, a.left + max(gh, a.width() * f.frac), top + block), c.accent, gh / 2)
    }
}
