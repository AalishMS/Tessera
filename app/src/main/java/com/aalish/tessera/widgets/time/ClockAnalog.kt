package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

/** Analog clock. The user's panel shape is the dial; the hands are native and tick by themselves. */
val clockAnalogSpec = WidgetSpec(
    id = "clock_analog", name = "Analog clock", category = Category.Time,
    blurb = "A dial in your panel shape, with nine sets of hands.",
    cols = 2, rows = 2,
    styles = listOf(
        StyleSpec("material", "Soft"), StyleSpec("minimal", "Minimal"), StyleSpec("dots", "Dots"), StyleSpec("railway", "Railway"),
        StyleSpec("numerals", "Numerals"), StyleSpec("bauhaus", "Bauhaus"), StyleSpec("ticks", "Date window"), StyleSpec("sector", "Sector"),
        StyleSpec("orbit", "Orbit"),
    ),
    options = listOf(
        OptionSpec.Toggle("seconds", "Second hand", true),
        OptionSpec.Choice("beside", "Next to the dial when there is room", listOf("date" to "Date", "time" to "Time", "none" to "Nothing"), "date"),
    ),
    refresh = Refresh.Daily,
    panel = PanelMode.Own,
    defaults = {
        when (it.style) {
            "material" -> it.copy(shape = PanelShape.Cookie, backdrop = Backdrop.Tonal)
            "dots", "numerals", "orbit" -> it
            else -> it.copy(shape = PanelShape.Circle)
        }
    },
) {
    description = "Analog clock"
    val sec = cfg.flag("seconds", true)
    val beside = cfg.opt("beside", "date")
    val side = wide && w >= 200 && beside != "none"
    val below = !side && h >= w * 1.4f && w >= 100 && beside != "none"
    val dial: RectF
    // How far inside the dial square a circle can reach without leaving the shape.
    val reach = when (cfg.shape) { PanelShape.Cookie -> 0.9f; PanelShape.Flower -> 0.84f; PanelShape.Clover -> 0.74f; else -> 1f }
    var r: Float
    if (side || below) {
        // The dial shares the widget with words, so it becomes a tile in the user's shape on a plain panel.
        panel(shape = if (roundShape) PanelShape.Squircle else cfg.shape)
        val inset = when { bare -> 1f; roundShape -> pad * 0.62f; else -> pad * 0.2f }
        // When tall, the dial and the words under it are centred as one group.
        val top = if (side) inset else max(inset, (h - (w - inset * 2) - 52f) / 2)
        dial = if (side) RectF(inset, inset, h - inset, h - inset) else RectF(inset, top, w - inset, top + w - inset * 2)
        if (roundShape && !bare) path(Shapes.panel(dial, cfg.shape, cfg.corner), c.tile)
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
        "minimal" -> minimal(x, y, r, sec)
        "dots" -> dots(x, y, r, sec)
        "railway" -> railway(x, y, r, sec)
        "numerals" -> numerals(x, y, r, sec)
        "bauhaus" -> bauhaus(x, y, r, sec)
        "ticks" -> dateWindow(x, y, r, sec)
        "sector" -> sector(x, y, r, sec)
        "orbit" -> orbit(x, y, r, sec)
        else -> soft(x, y, r, sec)
    }
    if (side || below) {
        val left = if (side) dial.right + (h * 0.1f).coerceIn(10f, 22f) else cx
        val maxW = if (side) w - pad - left else w - pad * 2
        val al = if (side) Align.Start else Align.Center
        val mid = if (side) cy else min(dial.bottom + 30f, (dial.bottom + h - pad * 0.5f) / 2)
        val room = if (side) h else 130f
        if (beside == "time") {
            val ds = (room * 0.085f).coerceIn(12.5f, 17f)
            val cap = digitH(ds, 500, Voice.Label)
            val size = fitClock(hourPattern("HH:mm", "h:mm"), maxW, room * 0.3f - (if (side) 0f else ds), 600)
            val dh = digitH(size, 600)
            val top = mid - (dh + ds * 0.9f + cap) / 2
            clock("HH:mm", "h:mm", left - (if (side) size * 0.03f else 0f), top + dh, size, c.text, al, 600)
            val p = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= maxW) "EEEE d MMMM" else "EEE d MMM"
            clock(p, p, left, top + dh + ds * 0.9f + cap, clockSize(p, maxW, ds, 500, Voice.Label), c.dim, al, 500, Voice.Label)
        } else {
            val big = (room * 0.19f).coerceIn(17f, 44f)
            val v = if (big >= 26f) Voice.Display else Voice.Label
            val s1 = clockSize("EEEE", maxW, big, 600, v)
            val s2 = clockSize("d MMMM", maxW, (room * 0.09f).coerceIn(13f, 20f), 500, Voice.Label)
            val c1 = digitH(s1, 600, v)
            val c2 = digitH(s2, 500, Voice.Label)
            val top = mid - (c1 + s2 * 0.75f + c2) / 2
            clock("EEEE", "EEEE", left, top + c1, s1, c.text, al, 600, v)
            clock("d MMMM", "d MMMM", left, top + c1 + s2 * 0.75f + c2, s2, c.dim, al, 500, Voice.Label)
        }
        tap(if (side) RectF(left - 6, 0f, w, h) else RectF(0f, dial.bottom, w, h), Action.CalendarAt(nowMs))
    }
}

/** A hand along the 12 o'clock axis, from [from] to [to] units out (negative is a tail behind the pivot). */
private fun Scene.hand(from: Float, to: Float, width: Float, color: Int, round: Boolean = true) = line(0f, -from, 0f, -to, width, color, round)

/** A hand that narrows from [base] wide at the tail to [tip] wide at the point. */
private fun Scene.taper(tail: Float, len: Float, base: Float, tip: Float, color: Int) = path(Path().apply {
    moveTo(-base / 2, tail); lineTo(base / 2, tail); lineTo(tip / 2, -len); lineTo(-tip / 2, -len); close()
}, color)

private fun Scene.tick(x: Float, y: Float, deg: Float, r0: Float, r1: Float, width: Float, color: Int, round: Boolean = true) {
    val (ax, ay) = polar(x, y, r0, deg)
    val (bx, by) = polar(x, y, r1, deg)
    line(ax, ay, bx, by, width, color, round)
}

/** Fat rounded hands and nothing else: the dial shape does the talking. */
private fun Scene.soft(x: Float, y: Float, r: Float, sec: Boolean) {
    // With no panel there is no dial edge, so a ring of dots stands in for it.
    if (bare) for (i in 0 until 12) { val (px, py) = polar(x, y, r * 0.92f, i * 30f); circle(px, py, max(r * (if (i % 3 == 0) 0.032f else 0.02f), 1.2f), if (i % 3 == 0) c.dim else c.faint) }
    analog(x, y, r,
        second = if (sec) ({ circle(0f, -r * 0.82f, max(r * 0.05f, 2f), c.accent3) }) else null,
        minute = { hand(0f, r * 0.68f, r * 0.115f, c.accent) },
        hour = { hand(0f, r * 0.42f, r * 0.2f, c.text) },
    )
}

private fun Scene.minimal(x: Float, y: Float, r: Float, sec: Boolean) {
    circle(x, y - r * 0.86f, max(r * 0.028f, 1.5f), c.faint)
    val thin = max(r * 0.02f, 1.2f)
    analog(x, y, r,
        second = if (sec) ({
            hand(-r * 0.16f, r * 0.84f, thin, c.accent)
            circle(0f, 0f, r * 0.05f, c.accent)
        }) else null,
        minute = {
            hand(0f, r * 0.78f, max(r * 0.05f, 2.2f), c.text)
            if (!sec) circle(0f, 0f, r * 0.055f, c.accent)
        },
        hour = { hand(0f, r * 0.48f, max(r * 0.078f, 3f), c.text) },
    )
}

/** Twelve dots; the second hand is one more dot travelling round the same ring. */
private fun Scene.dots(x: Float, y: Float, r: Float, sec: Boolean) {
    val ring = r * 0.84f
    for (i in 0 until 12) {
        val (px, py) = polar(x, y, ring, i * 30f)
        if (i % 3 == 0) circle(px, py, max(r * 0.045f, 2f), c.text) else if (r > 30) circle(px, py, max(r * 0.026f, 1.3f), c.faint)
    }
    analog(x, y, r,
        second = if (sec) ({ circle(0f, -ring, max(r * 0.06f, 2.4f), c.accent) }) else null,
        minute = {
            hand(0f, r * 0.68f, max(r * 0.06f, 2.4f), c.text)
            circle(0f, 0f, r * 0.05f, c.text)
        },
        hour = { hand(0f, r * 0.42f, max(r * 0.095f, 3.4f), c.accent) },
    )
}

/** The station clock: blunt black ticks and bars, and a second hand carrying a disc. */
private fun Scene.railway(x: Float, y: Float, r: Float, sec: Boolean) {
    val out = r * 0.93f
    for (i in 0 until 60) {
        if (i % 5 == 0) tick(x, y, i * 6f, out - r * 0.2f, out, max(r * 0.062f, 2.2f), c.text, false)
        else if (r >= 52) tick(x, y, i * 6f, out - r * 0.062f, out, max(r * 0.024f, 1f), c.text, false)
    }
    analog(x, y, r,
        second = if (sec) ({
            hand(-r * 0.26f, r * 0.6f, max(r * 0.026f, 1.3f), c.accent, false)
            circle(0f, -r * 0.6f, r * 0.088f, c.accent)
            circle(0f, 0f, r * 0.032f, c.accent)
        }) else null,
        minute = { taper(r * 0.2f, r * 0.86f, r * 0.09f, r * 0.07f, c.text) },
        hour = { taper(r * 0.2f, r * 0.56f, r * 0.12f, r * 0.1f, c.text) },
    )
}

private fun Scene.numerals(x: Float, y: Float, r: Float, sec: Boolean) {
    val size = max(r * 0.3f, 11f)
    val at = r * 0.9f - digitH(size, 600) * 0.62f
    for (i in 0 until 12) {
        if (i % 3 == 0) {
            val (px, py) = polar(x, y, at - if (i == 0) 0f else size * 0.04f, i * 30f)
            textMid(if (i == 0) "12" else "${i}", px, py, size, c.text, Align.Center, 600, Voice.Display)
        } else if (r > 34) tick(x, y, i * 30f, r * 0.8f, r * 0.88f, max(r * 0.024f, 1.2f), c.faint)
    }
    analog(x, y, r,
        second = if (sec) ({
            hand(-r * 0.14f, r * 0.7f, max(r * 0.018f, 1.2f), c.accent)
            circle(0f, 0f, r * 0.045f, c.accent)
        }) else null,
        minute = {
            hand(0f, r * 0.62f, max(r * 0.052f, 2.2f), c.text)
            if (!sec) circle(0f, 0f, r * 0.05f, c.accent)
        },
        hour = { hand(0f, r * 0.38f, max(r * 0.08f, 3f), c.text) },
    )
}

/** Circle, triangle and rectangle: one of each, and nothing that is not one of them. */
private fun Scene.bauhaus(x: Float, y: Float, r: Float, sec: Boolean) {
    val out = r * 0.92f
    val tri = r * 0.17f
    path(Path().apply { moveTo(x - tri * 0.62f, y - out); lineTo(x + tri * 0.62f, y - out); lineTo(x, y - out + tri); close() }, c.accent)
    for (i in 1 until 12) {
        if (i % 3 == 0) tick(x, y, i * 30f, out - r * 0.15f, out, max(r * 0.05f, 2f), c.text, false)
        else if (r > 34) tick(x, y, i * 30f, out - r * 0.06f, out, max(r * 0.022f, 1.1f), c.faint, false)
    }
    analog(x, y, r,
        second = if (sec) ({
            hand(0f, r * 0.84f, max(r * 0.016f, 1.1f), c.accent, false)
            circle(0f, 0f, r * 0.05f, c.accent)
        }) else null,
        minute = {
            hand(0f, r * 0.8f, max(r * 0.045f, 2f), c.text, false)
            circle(0f, 0f, r * 0.12f, c.text)
        },
        hour = { hand(0f, r * 0.5f, max(r * 0.15f, 5f), c.text, false) },
    )
}

/** A fine minute track with a date window at three, like a dress watch. */
private fun Scene.dateWindow(x: Float, y: Float, r: Float, sec: Boolean) {
    val out = r * 0.93f
    val window = r >= 50
    for (i in 0 until 60) {
        if (i in 14..16 && window) continue
        if (i % 5 == 0) tick(x, y, i * 6f, out - r * 0.11f, out, max(r * 0.026f, 1.4f), c.text)
        else if (r >= 52) tick(x, y, i * 6f, out - r * 0.035f, out, max(r * 0.012f, 0.9f), c.faint)
    }
    if (window) {
        val ww = r * 0.34f
        val wh = r * 0.25f
        val box = RectF(x + out - ww - r * 0.02f, y - wh / 2, x + out - r * 0.02f, y + wh / 2)
        rect(box, c.track, wh * 0.28f)
        textMid(format("d"), box.centerX(), box.centerY(), max(r * 0.17f, 11f), c.text, Align.Center, 600, Voice.Label)
    }
    analog(x, y, r,
        second = if (sec) ({
            hand(-r * 0.2f, r * 0.86f, max(r * 0.014f, 1f), c.accent)
            circle(0f, 0f, r * 0.04f, c.accent)
        }) else null,
        minute = {
            taper(0f, r * 0.8f, r * 0.07f, r * 0.024f, c.text)
            circle(0f, 0f, r * 0.058f, c.text)
        },
        hour = { taper(0f, r * 0.52f, r * 0.095f, r * 0.034f, c.text) },
    )
}

/** The hour is a slice of the dial rather than a hand. */
private fun Scene.sector(x: Float, y: Float, r: Float, sec: Boolean) {
    val out = r * 0.94f
    for (i in 0 until 12) tick(x, y, i * 30f, out - r * (if (i % 3 == 0) 0.1f else 0.05f), out, max(r * 0.02f, 1.2f), if (i % 3 == 0) c.dim else c.faint)
    val wedge = r * 0.76f
    analog(x, y, r,
        second = if (sec) ({ circle(0f, -out + r * 0.03f, max(r * 0.04f, 2f), c.accent) }) else null,
        minute = {
            hand(0f, r * 0.78f, max(r * 0.036f, 1.8f), c.text)
            circle(0f, 0f, r * 0.05f, c.text)
        },
        hour = { path(Shapes.sector(0f, 0f, wedge, -105f, 30f), c.accent) },
    )
}

/** No hands: the hour and the minute each ride their own orbit around the time. */
private fun Scene.orbit(x: Float, y: Float, r: Float, sec: Boolean) {
    val inner = r * 0.56f
    val outer = r * 0.86f
    val w0 = max(r * 0.014f, 1f)
    ring(x, y, inner, w0, c.track)
    ring(x, y, outer, w0, c.track)
    tick(x, y, 0f, outer - r * 0.05f, outer + r * 0.05f, max(r * 0.02f, 1.2f), c.dim)
    if (r >= 52) {
        val size = fitClock(hourPattern("HH:mm", "h:mm"), inner * 1.3f, inner * 0.36f, 600)
        if (size >= 11f) clockMid("HH:mm", "h:mm", x, y, size, c.text, Align.Center, 600)
    }
    analog(x, y, r,
        second = if (sec) ({ circle(0f, -outer, max(r * 0.03f, 1.6f), c.text) }) else null,
        minute = { circle(0f, -outer, max(r * 0.085f, 3.4f), c.accent) },
        hour = { circle(0f, -inner, max(r * 0.115f, 4.4f), c.text) },
    )
}
