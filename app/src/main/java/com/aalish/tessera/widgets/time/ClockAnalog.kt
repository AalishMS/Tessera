package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val nextAlarm = alarmOption()

/** Analog clock. The user's panel shape is the dial; the hands are native and tick by themselves. */
val clockAnalogSpec = WidgetSpec(
    id = "clock_analog", name = "Analog clock", category = Category.Time,
    blurb = "A dial in your panel shape: a ring of sixty dots, a station clock or numerals.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("dots", "Dots"), StyleSpec("railway", "Railway"), StyleSpec("numerals", "Numerals")),
    options = listOf(
        OptionSpec.Toggle("seconds", "Second hand, except in Pixel", true),
        OptionSpec.Choice("beside", "Next to the dial when there is room", listOf("date" to "Date", "time" to "Time", "none" to "Nothing"), "date"),
        nextAlarm,
    ),
    needs = setOf(Need.Alarm), refresh = Refresh.Daily,
    panel = PanelMode.Own,
    defaults = { if (it.style == "dots" || it.style == "numerals") it else it.copy(shape = PanelShape.Circle) },
) {
    description = "Analog clock"
    val sec = cfg.flag("seconds", true)
    val beside = cfg.opt("beside", "date")
    val side = wide && w >= 200 && beside != "none"
    val below = !side && h >= w * 1.4f && w >= 100 && beside != "none"
    // Words under a dial need one more line for the alarm; words beside it always have the height.
    val alarm = (if (side || below) alarmText(nextAlarm) else null)?.takeIf { side || h - w >= 68f }
    val words = if (alarm != null) 72f else 52f
    val dial: RectF
    // How far inside the dial square a circle can reach without leaving the shape.
    val reach = when (cfg.shape) { PanelShape.Cookie -> 0.9f; PanelShape.Flower -> 0.84f; PanelShape.Clover -> 0.74f; else -> 1f }
    var r: Float
    if (side || below) {
        // The dial shares the widget with words, so it becomes a tile in the user's shape on a plain panel.
        panel(shape = if (roundShape) PanelShape.Squircle else cfg.shape)
        val inset = when { bare -> 1f; roundShape -> pad * 0.62f; else -> pad * 0.2f }
        // When tall, the dial and the words under it are centred as one group.
        val top = if (side) inset else max(inset, (h - (w - inset * 2) - words) / 2)
        dial = if (side) RectF(inset, inset, h - inset, h - inset) else RectF(inset, top, w - inset, top + w - inset * 2)
        if (roundShape && !bare) path(panelOutline(dial), c.tile)
        r = dial.width() / 2 * (if (roundShape) reach else 1f) - if (roundShape) 0f else pad * 0.3f
    } else if (roundShape) {
        dial = RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2)
        panel(dial)
        r = s / 2 * reach
    } else {
        panel()
        dial = RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2)
        r = s / 2 - if (bare) 1f else pad * 0.3f
    }
    if (cfg.shape == PanelShape.Circle && c.border != null) r -= 2f
    whole(Action.Alarms)
    val x = dial.centerX()
    val y = dial.centerY()
    when (style) {
        "railway" -> railway(x, y, r, sec)
        "numerals" -> numerals(x, y, r, sec)
        else -> dots(x, y, r, sec)
    }
    if (side || below) {
        val left = if (side) dial.right + (h * 0.1f).coerceIn(10f, 22f) else cx
        val maxW = if (side) w - pad - left else w - pad * 2
        val al = if (side) Align.Start else Align.Center
        val mid = if (side) cy else min(dial.bottom + if (alarm != null) 40f else 30f, (dial.bottom + h - pad * 0.5f) / 2)
        val room = if (side) h else 130f
        // The alarm is the last line of the words, in the size of the one above it.
        fun more(size: Float) = if (alarm != null && alarmWidth(alarm, size) <= maxW) size * 0.75f + digitH(size, 500, Voice.Label) else 0f
        var foot = h
        fun last(base: Float, size: Float, add: Float) { if (add > 0f) { alarmLine(alarm!!, left, base + add, size, al); foot = base + size * 0.36f } }
        if (beside == "time") {
            val ds = (room * 0.085f).coerceIn(12.5f, 17f)
            val cap = digitH(ds, 500, Voice.Label)
            val size = fitClock(hourPattern("HH:mm", "h:mm"), maxW, room * 0.3f - (if (side) 0f else ds), 600)
            val dh = digitH(size, 600)
            val p = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= maxW) "EEEE d MMMM" else "EEE d MMM"
            val ps = clockSize(p, maxW, ds, 500, Voice.Label)
            val add = more(ps)
            val top = mid - (dh + ds * 0.9f + cap + add) / 2
            clock("HH:mm", "h:mm", left - (if (side) size * 0.03f else 0f), top + dh, size, c.text, al, 600)
            clock(p, p, left, top + dh + ds * 0.9f + cap, ps, c.dim, al, 500, Voice.Label)
            last(top + dh + ds * 0.9f + cap, ps, add)
        } else {
            val big = (room * if (side && h < 112) 0.3f else 0.22f).coerceIn(19f, 44f)
            val v = if (big >= 26f) Voice.Display else Voice.Label
            val s1 = clockSize("EEEE", maxW, big, 600, v)
            val s2 = clockSize("d MMMM", maxW, (room * 0.09f).coerceIn(13f, 20f), 500, Voice.Label)
            val c1 = digitH(s1, 600, v)
            val c2 = digitH(s2, 500, Voice.Label)
            val add = more(s2)
            val top = mid - (c1 + s2 * 0.75f + c2 + add) / 2
            clock("EEEE", "EEEE", left, top + c1, s1, c.text, al, 600, v)
            clock("d MMMM", "d MMMM", left, top + c1 + s2 * 0.75f + c2, s2, c.dim, al, 500, Voice.Label)
            last(top + c1 + s2 * 0.75f + c2, s2, add)
        }
        tap(if (side) RectF(left - 6, 0f, w, foot) else RectF(0f, dial.bottom, w, foot), Action.CalendarAt(nowMs))
    }
}

/** A hand along the 12 o'clock axis, from [from] to [to] units out (negative is a tail behind the pivot). */
private fun Scene.hand(from: Float, to: Float, width: Float, color: Int, round: Boolean = true) = line(0f, -from, 0f, -to, width, color, round)

/** A hand made of [lanes] rows of dots, or a rounded bar in the smooth look. It turns as a picture, so it is only ever straight. */
private fun Scene.dotHand(from: Float, to: Float, width: Float, color: Int, lanes: Int = 1) {
    if (!dotted) { hand(from, to, width, color); return }
    val dot = width / lanes
    val n = max(1, ((to - from) / (dot * 1.24f)).roundToInt())
    val xy = FloatArray((n + 1) * lanes * 2)
    var i = 0
    for (k in 0..n) for (l in 0 until lanes) { xy[i++] = (l - (lanes - 1) / 2f) * dot * 1.24f; xy[i++] = -(from + (to - from) * k / n) }
    marks(xy, i, dot, color)
}

/** A hand that narrows from [base] wide at the tail to [tip] wide at the point. */
private fun Scene.taper(tail: Float, len: Float, base: Float, tip: Float, color: Int) = path(Path().apply {
    moveTo(-base / 2, tail); lineTo(base / 2, tail); lineTo(tip / 2, -len); lineTo(-tip / 2, -len); close()
}, color)

private fun Scene.tick(x: Float, y: Float, deg: Float, r0: Float, r1: Float, width: Float, color: Int) {
    val (ax, ay) = polar(x, y, r0, deg)
    val (bx, by) = polar(x, y, r1, deg)
    line(ax, ay, bx, by, width, color, false)
}

/**
 * An hour bar in pixels: three blocks of two cells. The slanted ones step one cell across for two along, which is the
 * even staircase pixel art uses, where a rasterised bar at 30° comes out ragged.
 */
private fun Scene.blockTick(x: Float, y: Float, hour: Int, out: Float, cell: Float, color: Int) {
    val (px, py) = polar(0f, 0f, out - cell, hour * 30f)
    val cx = (px / cell).roundToInt()
    val cy = (py / cell).roundToInt()
    val upright = abs(cy) > abs(cx)
    val sx = if (cx == 0) 0 else (if (upright) 1 else 2) * if (cx > 0) 1 else -1
    val sy = if (cy == 0) 0 else (if (upright) 2 else 1) * if (cy > 0) 1 else -1
    marks(FloatArray(6) { if (it % 2 == 0) x + (cx - sx * (it / 2)) * cell else y + (cy - sy * (it / 2)) * cell }, 6, cell * 2, color)
}

private fun Scene.pivot(r: Float, color: Int) = marks(floatArrayOf(0f, 0f), 2, r * 2, color)

/**
 * Hands in pixels, set on one grid and moved once a minute. Turned as a picture they would have slanted edges, which no
 * pixel has. [minute], [hour] and [tail] are lengths, [hub] is the colour of the pivot.
 */
internal fun Scene.stepHands(x: Float, y: Float, r: Float, at: ZonedDateTime, minute: Float, hour: Float, tail: Float = 0f, ink: Int = c.text, hub: Int = c.pop, share: Float = 0.034f) {
    staleAfter(Refresh.Minute)
    val cell = crisp(r * share).coerceAtLeast(1 / u)
    val x0 = crisp(x)
    val y0 = crisp(y)
    fun hand(turn: Float, length: Float, n: Int) {
        val dx = sin(turn * 2 * PI).toFloat()
        val dy = -cos(turn * 2 * PI).toFloat()
        val steep = abs(dy) >= abs(dx)
        val main = if (steep) dy else dx
        val slope = (if (steep) dx else dy) / abs(main)
        val way = if (main > 0) 1 else -1
        // One slice of [n] cells for each step along the longer side.
        for (k in -(tail * abs(main) / cell).roundToInt() until (length * abs(main) / cell).roundToInt()) {
            val from = ((k + 0.5f) * slope - n / 2f).roundToInt() * cell
            val near = min(k * way, (k + 1) * way) * cell
            rect(if (steep) RectF(x0 + from, y0 + near, x0 + from + n * cell, y0 + near + cell) else RectF(x0 + near, y0 + from, x0 + near + cell, y0 + from + n * cell), ink)
        }
    }
    hand((at.hour % 12 + at.minute / 60f) / 12, hour, 4)
    hand(at.minute / 60f, minute, 2)
    rect(RectF(x0 - cell, y0 - cell, x0 + cell, y0 + cell), hub)
}

/**
 * Sixty dots, lit up to the minute. The second hand is one more dot that lands on each of them in turn, so nothing on
 * the dial is ever between two marks.
 */
private fun Scene.dots(x: Float, y: Float, r: Float, sec: Boolean) {
    staleAfter(Refresh.Minute)
    // A ring too small for sixty dots gets one for every five minutes.
    val n = if (r >= 30f) 60 else 12
    val ring = r * 0.9f
    val gap = 2 * PI.toFloat() * ring / n
    val dot = if (n == 60) min(gap * 0.7f, 7f) else min(gap * 0.36f, 4f)
    val lit = d.now.minute * n / 60
    val on = FloatArray(n * 2)
    val off = FloatArray(n * 2)
    var a = 0
    var b = 0
    for (i in 0 until n) {
        val (px, py) = polar(x, y, ring, i * 360f / n)
        val qx = if (blocky) crisp(px) else px
        val qy = if (blocky) crisp(py) else py
        if (i <= lit) { on[a++] = qx; on[a++] = qy } else { off[b++] = qx; off[b++] = qy }
    }
    val size = if (blocky) crisp(dot).coerceAtLeast(1 / u) else dot
    marks(off, b, size, c.track)
    marks(on, a, size, c.text)
    // The hours, just inside the ring.
    if (r >= 36f) {
        val hours = FloatArray(24)
        for (i in 0 until 12) { val (px, py) = polar(x, y, ring - gap * 1.55f, i * 30f); hours[i * 2] = if (blocky) crisp(px) else px; hours[i * 2 + 1] = if (blocky) crisp(py) else py }
        marks(hours, 24, if (blocky) crisp(size * 0.7f) else size * 0.7f, c.dim)
    }
    if (blocky) { stepHands(x, y, r, d.now, r * 0.64f, r * 0.4f); return }
    analog(x, y, r,
        second = if (sec) ({ marks(floatArrayOf(0f, -ring), 2, min(size * 1.45f, (r - ring) * 1.9f), c.pop) }) else null,
        minute = {
            dotHand(0f, r * 0.62f, max(size * 0.9f, 2.4f), c.text)
            if (!sec) pivot(max(size * 0.7f, 2f), c.pop)
        },
        hour = { dotHand(0f, r * 0.38f, max(size * 1.35f, 3.4f), c.text) },
    )
}

/** The station clock: blunt black ticks and bars, and a second hand carrying a disc. */
private fun Scene.railway(x: Float, y: Float, r: Float, sec: Boolean) {
    val out = r * 0.93f
    if (dotted) {
        // Three dots for an hour and one for a minute, all of one size.
        val m = max(r * 0.036f, 1.5f)
        for (i in 0 until 60) {
            if (i % 5 != 0 && r < 52) continue
            for (k in 0 until if (i % 5 == 0) 4 else 1) { val (px, py) = polar(x, y, out - m / 2 - k * m * 1.5f, i * 6f); marks(floatArrayOf(px, py), 2, m, if (i % 5 == 0) c.text else c.dim) }
        }
    } else {
        val cell = crisp((r * 0.031f).coerceIn(1.2f, 4f)).coerceAtLeast(1 / u)
        for (i in 0 until 60 step 5) if (blocky) blockTick(crisp(x), crisp(y), i / 5, out, cell, c.text)
        else tick(x, y, i * 6f, out - r * 0.2f, out, max(r * 0.062f, 2.2f), c.text)
        if (r >= 52) for (i in 0 until 60) if (i % 5 != 0) {
            if (blocky) { val (px, py) = polar(x, y, out - cell, i * 6f); marks(floatArrayOf(crisp(px), crisp(py)), 2, crisp(cell * 1.2f), c.dim) }
            else tick(x, y, i * 6f, out - r * 0.062f, out, max(r * 0.024f, 1f), c.text)
        }
    }
    if (blocky) { stepHands(x, y, r, d.now, r * 0.84f, r * 0.54f, r * 0.18f, share = 0.04f); return }
    analog(x, y, r,
        second = if (sec) ({
            if (dotted) dotHand(-r * 0.26f, r * 0.6f, max(r * 0.036f, 1.6f), c.pop) else hand(-r * 0.26f, r * 0.6f, max(r * 0.026f, 1.3f), c.pop, false)
            marks(floatArrayOf(0f, -r * 0.6f), 2, r * 0.176f, c.pop)
            pivot(r * 0.04f, c.pop)
        }) else null,
        minute = { if (dotted) dotHand(-r * 0.18f, r * 0.84f, max(r * 0.09f, 3f), c.text, 2) else taper(r * 0.2f, r * 0.86f, r * 0.09f, r * 0.07f, c.text) },
        hour = { if (dotted) dotHand(-r * 0.18f, r * 0.54f, max(r * 0.135f, 4f), c.text, 3) else taper(r * 0.2f, r * 0.56f, r * 0.12f, r * 0.1f, c.text) },
    )
}

private fun Scene.numerals(x: Float, y: Float, r: Float, sec: Boolean) {
    val size = max(r * 0.34f, 11f)
    val at = r * 0.9f - digitH(size, 600) * 0.62f
    val m = max(r * 0.045f, 1.8f)
    // Hands stop short of the numbers, whatever font they are in.
    val free = at - digitH(size, 600) / 2 - r * 0.07f
    for (i in 0 until 12) {
        val (px, py) = polar(x, y, if (i % 3 == 0) at - (if (i == 0) 0f else size * 0.04f) else r * 0.84f, i * 30f)
        if (i % 3 == 0) textMid(if (i == 0) "12" else "$i", px, py, size, c.text, Align.Center, 600, Voice.Display)
        else if (r > 34) {
            if (grainy) marks(floatArrayOf(if (blocky) crisp(px) else px, if (blocky) crisp(py) else py), 2, if (blocky) crisp(m).coerceAtLeast(1 / u) else m, c.faint)
            else tick(x, y, i * 30f, r * 0.8f, r * 0.88f, max(r * 0.024f, 1.2f), c.faint)
        }
    }
    if (blocky) { stepHands(x, y, r, d.now, free, free * 0.62f); return }
    analog(x, y, r,
        second = if (sec) ({
            if (dotted) dotHand(-r * 0.14f, free, max(r * 0.03f, 1.6f), c.pop) else hand(-r * 0.14f, free, max(r * 0.018f, 1.2f), c.pop)
            pivot(r * 0.045f, c.pop)
        }) else null,
        minute = {
            dotHand(0f, free, max(r * 0.058f, 2.4f), c.text)
            if (!sec) pivot(r * 0.05f, c.pop)
        },
        hour = { dotHand(0f, free * 0.62f, max(r * 0.09f, 3.4f), c.text) },
    )
}
