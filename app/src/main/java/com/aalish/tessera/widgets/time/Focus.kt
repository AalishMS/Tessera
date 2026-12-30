package com.aalish.tessera.widgets.time

import android.graphics.RectF
import android.os.SystemClock
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A focus timer. Tapping the widget starts or pauses it; the seconds are counted by the system, and the marks
 * catch up every minute.
 */
val focusSpec = WidgetSpec(
    id = "focus", name = "Focus timer", category = Category.Personal,
    blurb = "One tap starts a focus session and counts it down right on the home screen.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ticks", "Dial"), StyleSpec("block", "Big digits")),
    options = listOf(OptionSpec.Slider("minutes", "Session length", 5, 90, 25, "min")),
    refresh = Refresh.Minute,
) {
    val f = focus()
    description = when { f.running -> "Focus timer running, ${f.clock} left"; f.paused -> "Focus timer paused at ${f.clock}"; else -> "Focus timer, ${f.minutes} minutes" }
    whole(f.main)
    when {
        w < 100 && h < 130 -> if (style == "block" || s < 74) cell(f) else dialCell(f)
        h < 120 -> strip(f)
        style == "block" -> block(f)
        else -> dial(f)
    }
}

private class Focus(val minutes: Int, val total: Long, val left: Long, val running: Boolean, val paused: Boolean, val end: Long, val done: Int) {
    val idle get() = !running && !paused
    /** Share of the session still to go. */
    val frac get() = (left.toFloat() / total).coerceIn(0f, 1f)
    val clock: String get() = (left / 1000).let { if (it >= 3600) "%d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) else "%d:%02d".format(it / 60, it % 60) }
    /** The widest thing the clock can show, for sizing. */
    val widest get() = if (total >= 3_600_000) "8:88:88" else "88:88"
    val icon get() = if (running) "pause" else "play_arrow"
    /** What the time alone does not say. Empty while it runs: moving digits need no caption. */
    val note: String get() = when { paused -> "Paused"; done > 0 -> "$done ${plural(done, "session")} done"; else -> "" }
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

/** The time: native and ticking while running, which only the system font can do, and in the user's font otherwise. */
private fun Scene.time(f: Focus, x: Float, base: Float, size: Float, align: Align) =
    chrono(f.end, countDown = true, running = f.running, idle = f.clock, x = if (f.running && !d.sample) x else optical(x, size, align), y = base, size = size, color = c.text, align = align, weight = 700, voice = Voice.Display)

/** A size at which the time fits both in the user's font and in the system font it switches to while running. */
private fun Scene.timeSize(f: Focus, maxW: Float, maxH: Float): Float =
    fit(f.widest, min(maxW, 1e6f), min(maxH, digitH(fit(f.widest, maxW, 1e6f, 700, font = Fonts.SYSTEM), 700)), 700)

private fun Scene.ink(f: Focus, size: Float) = max(ink(f.widest, size), measure(f.widest, size, 700, font = Fonts.SYSTEM))

/**
 * The dial counts minutes: one mark for each, or for every two or more in a long session, going out one by one. The
 * last one still lit has the colour.
 */
private fun Scene.gauge(f: Focus, x: Float, y: Float, dia: Float) {
    var per = 1
    while (f.minutes / per > 48 || PI * dia / ceil(f.minutes / per.toFloat()) < 6.5) per++
    // A short session gets several marks a minute, so that a dial is still a dial.
    val each = if (per == 1) ceil(20f / f.minutes).toInt().coerceAtLeast(1) else 1
    val n = if (per > 1) ceil(f.minutes / per.toFloat()).toInt() else f.minutes * each
    val lit = ceil(f.frac * n - 0.001f).toInt().coerceIn(if (f.frac > 0) 1 else 0, n)
    val pitch = (PI * dia / n).toFloat()
    if (grainy) {
        val m = (pitch * 0.62f).coerceIn(3f, dia * 0.085f)
        val r = dia / 2 - m / 2
        for (i in 0 until n) polar(x, y, r, i * 360f / n).let { (px, py) -> spot(px, py, m, when { i == lit - 1 -> c.pop; i < lit -> c.text; else -> c.track }) }
        return
    }
    val sw = (pitch * 0.42f).coerceIn(2.2f, 7f)
    val len = (dia * 0.095f).coerceAtLeast(sw)
    for (i in 0 until n) {
        val (x0, y0) = polar(x, y, dia / 2 - len + sw / 2, i * 360f / n)
        val (x1, y1) = polar(x, y, dia / 2 - sw / 2, i * 360f / n)
        line(x0, y0, x1, y1, sw, when { i == lit - 1 -> c.pop; i < lit -> c.text; else -> c.track })
    }
}

/** Pause or play, with a target larger than its picture. */
private fun Scene.button(name: String, x: Float, y: Float, size: Float, action: Action, color: Int = c.text) {
    icon(name, x, y, size, color, true)
    val r = max(size * 0.8f, 20f)
    tap(RectF(x - r, y - r, x + r, y + r), action, r)
}

private fun Scene.dial(f: Focus) {
    val a = area
    val side = wide && w >= 240
    if (side) {
        // The dial holds the button; the time stands beside it, larger than it could be inside.
        val dia = min(a.height(), a.width() * 0.5f)
        val x = a.left + dia / 2
        gauge(f, x, cy, dia)
        button(f.icon, x, cy, dia * 0.34f, f.main)
        val tx = a.left + dia + (w * 0.07f).coerceIn(14f, 28f)
        val ts = timeSize(f, a.right - tx, a.height() * 0.4f)
        val dh = digitH(ts, 700)
        val ls = (h * 0.085f).coerceIn(12.5f, 18f)
        time(f, tx, cy + dh / 2, ts, Align.Start)
        val room = a.right - tx - 30
        val note = if (measure(f.note, ls) <= room) f.note else f.note.removeSuffix(" done")
        if (note.isNotEmpty()) text(note, tx, a.bottom - ls * 0.3f, ls, c.dim, maxW = room)
        if (!f.idle) button("restart_alt", a.right - ls * 0.7f, a.bottom - ls * 0.7f, ls * 1.35f, f.reset, c.dim)
        return
    }
    // The square around a circle has free corners: that is where the controls go.
    val dia = min(a.width(), a.height() - 12f)
    val spare = a.height() - dia
    val y = a.top + dia / 2 + if (spare > 70f) (spare - 40f) / 2 else 0f
    gauge(f, cx, y, dia)
    val ts = timeSize(f, dia * 0.7f, dia * 0.3f)
    time(f, cx, y + digitH(ts, 700) / 2, ts, Align.Center)
    val ic = (s * 0.13f).coerceIn(18f, 28f)
    button(f.icon, a.left + ic * 0.45f, a.bottom - ic * 0.45f, ic, f.main)
    if (!f.idle) button("restart_alt", a.right - ic * 0.45f, a.bottom - ic * 0.45f, ic, f.reset, c.dim)
}

/** The digits as the hero, what is left as a bar of marks, and the controls along the floor. */
private fun Scene.block(f: Focus) {
    val a = area
    val ic = (s * 0.14f).coerceIn(20f, 30f)
    val bar = (s * 0.06f).coerceIn(7f, 14f)
    val ts = timeSize(f, a.width(), a.height() - ic - bar - (h * 0.17f).coerceIn(22f, 44f))
    val dh = digitH(ts, 700)
    time(f, a.left - if (grainy) 0f else ts * 0.03f, a.top + dh, ts, Align.Start)
    // The bar sits half way between the digits and the controls.
    val y = (a.top + dh + a.bottom - ic) / 2
    level(RectF(a.left, y - bar / 2, a.right, y + bar / 2), f.frac)
    button(f.icon, a.left + ic * 0.4f, a.bottom - ic * 0.45f, ic, f.main)
    if (!f.idle) button("restart_alt", a.left + ic * 1.95f, a.bottom - ic * 0.45f, ic * 0.92f, f.reset, c.dim)
    val ls = (s * 0.08f).coerceIn(12f, 17f)
    if (f.note.isNotEmpty() && a.width() - ic * 3 >= measure(f.note, ls)) textMid(f.note, optical(a.right, ls, Align.End, 500, Voice.Label), a.bottom - ic * 0.45f, ls, c.dim, Align.End)
}

/** A strip: the time, the button at the far end, and what is left along the floor. */
private fun Scene.strip(f: Focus) {
    val a = area
    val bar = if (h >= 80) 7f else 5f
    val gap = if (h >= 80) 11f else 8f
    val ic = min(a.height() * 0.42f, 30f)
    val two = !f.idle && w >= 230
    val ts = timeSize(f, a.width() - ic * (if (two) 2.6f else 1.2f) - 8, a.height() - bar - gap)
    val dh = digitH(ts, 700)
    val top = cy - (dh + gap + bar) / 2
    time(f, a.left - if (grainy) 0f else ts * 0.03f, top + dh, ts, Align.Start)
    val mid = top + dh / 2
    button(f.icon, a.right - ic * 0.42f, mid, ic, f.main)
    if (two) button("restart_alt", a.right - ic * 1.95f, mid, ic * 0.9f, f.reset, c.dim)
    level(RectF(a.left, top + dh + gap, a.right, top + dh + gap + bar), f.frac)
}

/** One cell with the dial: the marks round the button, no digits, because they would have to be tiny. */
private fun Scene.dialCell(f: Focus) {
    val a = area
    val dia = min(a.width(), a.height())
    gauge(f, cx, cy, dia)
    val ts = timeSize(f, dia * 0.66f, dia * 0.3f)
    if (ts >= 11f) time(f, cx, cy + digitH(ts, 700) / 2, ts, Align.Center) else icon(f.icon, cx, cy, dia * 0.4f, c.text, true)
}

/** One cell: the time over what is left. A tap anywhere starts or pauses it. */
private fun Scene.cell(f: Focus) {
    val a = area
    val ts = timeSize(f, a.width(), h * 0.4f)
    val dh = digitH(ts, 700)
    val ih = if (h >= 84) 26f else 0f
    val block = ih + dh + 9 + 5
    val top = cy - block / 2
    if (ih > 0) icon(f.icon, cx, top + 9, 20f, c.text, true)
    time(f, cx, top + ih + dh, ts, Align.Center)
    level(RectF(a.left, top + block - 5, a.right, top + block), f.frac)
}
