package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

private const val H24 = "HH"
private const val H12 = "hh"
private const val T24 = "HH:mm"
private const val T12 = "h:mm"

/** The flagship clock. Every digit is a native TextClock, so it ticks without the app waking up. */
val clockDigitalSpec = WidgetSpec(
    id = "clock_digital", name = "Digital clock", category = Category.Time,
    blurb = "The time, set large. Eight characters, from stacked and heavy to paper thin.",
    cols = 4, rows = 2,
    styles = listOf(
        StyleSpec("stack", "Stacked"), StyleSpec("line", "Classic"), StyleSpec("duo", "Two-tone"), StyleSpec("thin", "Thin"),
        StyleSpec("pill", "Capsule"), StyleSpec("crop", "Oversized"), StyleSpec("glance", "Glance"), StyleSpec("diagonal", "Diagonal"),
    ),
    options = listOf(OptionSpec.Toggle("date", "Show the date", true)),
    refresh = Refresh.Daily,
) {
    description = "Clock"
    val date = cfg.flag("date", true)
    whole(Action.Alarms)
    when {
        w < 100 || h < 60 || (s < 100 && !wide) -> mini()
        style == "line" -> classic(date)
        style == "duo" -> duo(date)
        style == "thin" -> thin(date)
        style == "pill" -> capsule(date)
        style == "crop" -> oversized(date)
        style == "glance" -> glance(date)
        style == "diagonal" -> diagonal(date)
        else -> stack(date)
    }
}

private val Scene.strip get() = wide && h < 112
private fun Scene.calendarTap(r: RectF) = tap(r, Action.CalendarAt(nowMs))

/** One cell: hours over minutes, or a single line when the cell is wide. */
private fun Scene.mini() {
    val a = area
    val wt = when (style) { "thin" -> 300; "line", "glance" -> 500; "duo" -> 900; else -> 700 }
    if (aspect > 1.5f) {
        val size = fitClock(hourPattern(T24, T12), a.width(), a.height() * 0.8f, wt)
        clockMid(T24, T12, cx, cy, size, c.text, Align.Center, wt)
        return
    }
    val lead = 0.22f
    val size = fitClock(H24, a.width(), a.height() / (2 + lead), wt)
    val dh = digitH(size, wt)
    val top = cy - dh * (2 + lead) / 2
    clock(H24, H12, cx, top + dh, size, if (style == "duo") c.accent else c.text, Align.Center, wt)
    clock("mm", "mm", cx, top + dh * (2 + lead), size, if (style == "duo") c.text else c.accent, Align.Center, if (style == "duo") 300 else wt)
}

/** Hours and minutes on one baseline with no colon, each with its own weight. */
private class Pair2(val size: Float, val wh: Float, val wm: Float, val gap: Float) { val width get() = wh + gap + wm }

private fun Scene.pairFit(maxW: Float, maxH: Float, wH: Int, wM: Int, gapEm: Float = 0.13f): Pair2 {
    val kh = clockWidth(H24, 100f, wH)
    val km = clockWidth("mm", 100f, wM)
    val size = min(maxW / (kh + km + gapEm * 100f), maxH / digitH(100f, wH)) * 100f
    return Pair2(size, kh * size / 100, km * size / 100, gapEm * size)
}

private fun Scene.pairDraw(p: Pair2, left: Float, mid: Float, wH: Int, wM: Int, cH: Int, cM: Int) {
    clockMid(H24, H12, left + p.wh, mid, p.size, cH, Align.End, wH)
    clockMid("mm", "mm", left + p.wh + p.gap, mid, p.size, cM, Align.Start, wM)
}

private class DateLines(val s1: Float, val s2: Float, val c1: Float, val c2: Float, val gap: Float, val voice: Voice) { val height get() = c1 + gap + c2 }

private fun Scene.dateFit(maxW: Float, big: Float = 21f, small: Float = 14f): DateLines {
    // Decorative display fonts only carry a word once it is large.
    val v = if (big >= 26f) Voice.Display else Voice.Label
    val s1 = clockSize("EEEE", maxW, big, 600, v)
    val s2 = clockSize("d MMMM", maxW, small, 500, Voice.Label)
    return DateLines(s1, s2, digitH(s1, 600, v), digitH(s2, 500, Voice.Label), s2 * 0.72f, v)
}

/** Weekday over day and month, with [top] at the cap line of the weekday. */
private fun Scene.dateDraw(l: DateLines, x: Float, top: Float, align: Align, first: Int = c.text) {
    clock("EEEE", "EEEE", x, top + l.c1, l.s1, first, align, 600, l.voice)
    clock("d MMMM", "d MMMM", x, top + l.height, l.s2, c.dim, align, 500, Voice.Label)
}

/** The date at the right end of a strip, centred on the middle. */
private fun Scene.stripDate(left: Float) {
    val a = area
    val l = dateFit(a.right - left, 19f, 13.5f)
    dateDraw(l, a.right, cy - l.height / 2, Align.End)
    calendarTap(RectF(left, 0f, w, h))
}

private fun Scene.stack(date: Boolean) {
    val a = area
    val wt = 800
    if (strip) {
        val showDate = date && w > 250
        val p = pairFit(if (showDate) a.width() * 0.56f else a.width(), a.height() * 0.84f, wt, wt)
        val left = if (showDate) a.left else cx - p.width / 2
        pairDraw(p, left, cy, wt, wt, c.text, c.accent)
        if (showDate) stripDate(left + p.width + 14)
        return
    }
    val side = date && w >= 250 && w > h * 1.25f
    val below = !side && date && (h >= 240 || (h > w * 1.25f && h >= 180))
    val lead = 0.18f
    val dateH = if (below) 36f else 0f
    val size = fitClock(H24, if (side) a.width() * 0.5f else a.width(), (a.height() - dateH) / (2 + lead), wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dateH - dh * (2 + lead)) / 2
    val x = if (side) a.left - size * 0.03f else cx
    val al = if (side) Align.Start else Align.Center
    clock(H24, H12, x, top + dh, size, c.text, al, wt)
    clock("mm", "mm", x, top + dh * (2 + lead), size, c.accent, al, wt)
    if (side) {
        val tw = clockWidth(H24, size, wt)
        val l = dateFit(a.right - a.left - tw - 18, 24f, 15f)
        dateDraw(l, a.right, top + dh * (2 + lead) - l.height, Align.End)
        calendarTap(RectF(a.left + tw + 10, cy, w, h))
    } else if (below) {
        val ds = clockSize("EEE d MMM", a.width(), 15f, 500, Voice.Label)
        clock("EEE d MMM", "EEE d MMM", cx, a.bottom, ds, c.dim, Align.Center, 500, Voice.Label)
        calendarTap(RectF(0f, a.bottom - 30, w, h))
    }
}

private fun Scene.classic(date: Boolean) {
    val a = area
    val wt = 500
    val tp = hourPattern(T24, T12)
    if (strip) {
        val showDate = date && w > 250
        val size = fitClock(tp, if (showDate) a.width() * 0.56f else a.width(), a.height() * 0.76f, wt)
        if (showDate) {
            clockMid(T24, T12, a.left - size * 0.03f, cy, size, c.text, Align.Start, wt)
            stripDate(a.left + clockWidth(tp, size, wt) + 14)
        } else clockMid(T24, T12, cx, cy, size, c.text, Align.Center, wt)
        return
    }
    if (date && !wide && h > 150) {
        // Too narrow for the time to fill the height, so the date takes the top and the time the bottom.
        val size = fitClock(tp, a.width(), a.height() * 0.5f, wt)
        val dh = digitH(size, wt)
        clock(T24, T12, a.left - size * 0.03f, a.bottom, size, c.text, Align.Start, wt)
        val l = dateFit(a.width() - 2, (s * 0.13f).coerceIn(18f, 30f), (s * 0.085f).coerceIn(13.5f, 18f))
        dateDraw(l, a.left + 1, a.top + 2, Align.Start, c.accent)
        if (!d.use24h && a.bottom - dh - 14 > a.top + l.height + 20) clock("", "a", a.left + 1, a.bottom - dh - 9, 13f, c.dim, Align.Start, 600, Voice.Label)
        calendarTap(RectF(0f, 0f, w, a.top + l.height + 12))
        return
    }
    val ds = (s * 0.085f).coerceIn(13f, 17f)
    val dateH = if (date) digitH(ds, 500, Voice.Label) + ds * 1.05f else 0f
    val size = fitClock(tp, a.width(), a.height() - dateH, wt)
    val dh = digitH(size, wt)
    val top = a.top + (a.height() - dh - dateH) / 2
    clock(T24, T12, a.left - size * 0.03f, top + dh, size, c.text, Align.Start, wt)
    if (!date) return
    val y = top + dh + dateH
    val ampm = if (d.use24h) 0f else measure("AM", ds, 600) + 10
    val long = clockWidth("EEEE, d MMMM", ds, 500, Voice.Label) <= a.width() - ampm - 2
    val p = if (long) "EEEE, d MMMM" else "EEE d MMM"
    clock(p, p, a.left + 1, y, min(ds, clockSize(p, a.width() - ampm - 2, ds, 500, Voice.Label)), c.dim, Align.Start, 500, Voice.Label)
    if (!d.use24h) clock("", "a", a.right, y, ds, c.accent, Align.End, 600, Voice.Label)
    calendarTap(RectF(0f, top + dh + 4, w, h))
}

private fun Scene.duo(date: Boolean) {
    val a = area
    if (strip) {
        val showDate = date && w > 250
        val p = pairFit(if (showDate) a.width() * 0.56f else a.width(), a.height() * 0.84f, 900, 300)
        val left = if (showDate) a.left else cx - p.width / 2
        pairDraw(p, left, cy, 900, 300, c.accent, c.text)
        if (showDate) stripDate(left + p.width + 14)
        return
    }
    val showDate = date && h >= 150
    val ds = 14f
    val dateH = if (showDate) digitH(ds, 500, Voice.Label) + ds * 1.2f else 0f
    if (aspect < 1.3f) {
        val lead = 0.2f
        val size = fitClock(H24, a.width(), (a.height() - dateH) / (2 + lead), 900)
        val dh = digitH(size, 900)
        val top = a.top + (a.height() - dateH - dh * (2 + lead)) / 2
        clock(H24, H12, cx, top + dh, size, c.accent, Align.Center, 900)
        clock("mm", "mm", cx, top + dh * (2 + lead), size, c.text, Align.Center, 300)
        if (showDate) {
            clock("EEE d MMM", "EEE d MMM", cx, a.bottom, ds, c.dim, Align.Center, 500, Voice.Label)
            calendarTap(RectF(0f, a.bottom - 26, w, h))
        }
        return
    }
    val p = pairFit(a.width(), a.height() - dateH, 900, 300)
    val dh = digitH(p.size, 900)
    val top = a.top + (a.height() - dateH - dh) / 2
    pairDraw(p, cx - p.width / 2, top + dh / 2, 900, 300, c.accent, c.text)
    if (showDate) {
        val pt = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= a.width()) "EEEE d MMMM" else "EEE d MMM"
        clock(pt, pt, cx, top + dh + dateH, ds, c.dim, Align.Center, 500, Voice.Label)
        calendarTap(RectF(0f, top + dh + 4, w, h))
    }
}

private fun Scene.thin(date: Boolean) {
    val wt = 300
    val tp = hourPattern(T24, T12)
    val inset = min(pad, 13f)
    if (strip) {
        val a = area
        val showDate = date && w > 250
        val size = fitClock(tp, if (showDate) a.width() * 0.56f else w - inset * 2, a.height() * 0.84f, wt)
        if (showDate) {
            clockMid(T24, T12, a.left - size * 0.03f, cy, size, c.text, Align.Start, wt)
            stripDate(a.left + clockWidth(tp, size, wt) + 14)
        } else clockMid(T24, T12, cx, cy, size, c.text, Align.Center, wt)
        return
    }
    val showDate = date && h >= 130
    val ds = 13.5f
    val cap = digitH(ds, 500, Voice.Label)
    val dateH = if (showDate) cap + ds * 1.15f else 0f
    if (aspect < 1.3f) {
        val lead = 0.22f
        val size = fitClock(H24, w - pad * 2, (h - pad * 2 - dateH) / (2 + lead), wt)
        val dh = digitH(size, wt)
        val top = (h - dateH - dh * (2 + lead)) / 2
        if (showDate) {
            clock("EEE d MMM", "EEE d MMM", cx, top + cap, ds, c.accent, Align.Center, 500, Voice.Label)
            calendarTap(RectF(0f, 0f, w, top + dateH - 2))
        }
        clock(H24, H12, cx, top + dateH + dh, size, c.text, Align.Center, wt)
        clock("mm", "mm", cx, top + dateH + dh * (2 + lead), size, c.text, Align.Center, wt)
        return
    }
    val size = fitClock(tp, w - inset * 2, h - pad * 2 - dateH, wt)
    val dh = digitH(size, wt)
    val top = (h - dh - dateH) / 2
    if (showDate) {
        val pt = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= w - pad * 2) "EEEE d MMMM" else "EEE d MMM"
        clock(pt, pt, cx, top + cap, ds, c.accent, Align.Center, 500, Voice.Label)
        calendarTap(RectF(0f, 0f, w, top + dateH - 2))
    }
    clock(T24, T12, cx, top + dateH + dh, size, c.text, Align.Center, wt)
}

private fun Scene.capsule(date: Boolean) {
    val a = area
    val wt = 700
    val tp = hourPattern(T24, T12)
    if (strip || !date) {
        val showDate = date && w > 250
        val r = RectF(a.left, a.top, if (showDate) a.left + a.width() * 0.54f else a.right, a.bottom)
        val rad = min(r.height(), r.width()) / 2
        rect(r, c.accent, rad)
        val stacked = r.height() > r.width() * 0.9f
        if (stacked) {
            val size = fitClock(H24, r.width() * 0.62f, r.height() * 0.56f / 2.2f, wt)
            val dh = digitH(size, wt)
            clock(H24, H12, r.centerX(), cy - dh * 0.1f, size, c.onAccent, Align.Center, wt)
            clock("mm", "mm", r.centerX(), cy + dh * 1.1f, size, c.onAccent, Align.Center, wt)
        } else {
            val size = fitClock(tp, r.width() - rad * 0.9f, r.height() * 0.5f, wt)
            clockMid(T24, T12, r.centerX(), cy, size, c.onAccent, Align.Center, wt)
        }
        if (showDate) {
            val x = r.right + 16
            val l = dateFit(a.right - x, 19f, 13.5f)
            dateDraw(l, x, cy - l.height / 2, Align.Start)
            calendarTap(RectF(x - 8, 0f, w, h))
        }
        return
    }
    if (wide) {
        // A tall capsule holds the stacked time; the date reads beside it.
        val pw = min(a.height() * 0.7f, a.width() * 0.42f)
        val r = RectF(a.left, a.top, a.left + pw, a.bottom)
        rect(r, c.accent, pw / 2)
        val lead = 0.24f
        val size = fitClock(H24, pw * 0.6f, r.height() * 0.56f / (2 + lead), wt)
        val dh = digitH(size, wt)
        val top = cy - dh * (2 + lead) / 2
        clock(H24, H12, r.centerX(), top + dh, size, c.onAccent, Align.Center, wt)
        clock("mm", "mm", r.centerX(), top + dh * (2 + lead), size, c.onAccent, Align.Center, wt)
        val x = r.right + (a.width() * 0.07f).coerceIn(14f, 26f)
        val l = dateFit(a.right - x, (h * 0.18f).coerceIn(22f, 40f), (h * 0.085f).coerceIn(14f, 19f))
        dateDraw(l, x, cy - l.height / 2, Align.Start)
        calendarTap(RectF(x - 8, 0f, w, h))
    } else {
        val narrow = a.width() < 124 && h > w * 1.3f
        val ph = if (narrow) a.height() * 0.6f else (a.height() * 0.5f).coerceAtMost(a.width() * 0.62f)
        val l = dateFit(a.width() - 4, (s * 0.14f).coerceIn(17f, 34f), (s * 0.08f).coerceIn(13f, 18f))
        if (narrow) {
            val r = RectF(a.left, a.top, a.right, a.top + ph)
            rect(r, c.accent, r.width() / 2)
            val lead = 0.24f
            val size = fitClock(H24, r.width() * 0.62f, ph * 0.58f / (2 + lead), wt)
            val dh = digitH(size, wt)
            val top = r.centerY() - dh * (2 + lead) / 2
            clock(H24, H12, cx, top + dh, size, c.onAccent, Align.Center, wt)
            clock("mm", "mm", cx, top + dh * (2 + lead), size, c.onAccent, Align.Center, wt)
            dateDraw(l, cx, r.bottom + (a.bottom - r.bottom - l.height) / 2 + 1, Align.Center)
            calendarTap(RectF(0f, r.bottom + 4, w, h))
            return
        }
        val gap = (a.height() - ph - l.height) * 0.42f
        val top = a.top + (a.height() - ph - gap - l.height) / 2
        val r = RectF(a.left, top, a.right, top + ph)
        rect(r, c.accent, ph / 2)
        val size = fitClock(tp, r.width() - ph * 0.7f, ph * 0.46f, wt)
        clockMid(T24, T12, cx, r.centerY(), size, c.onAccent, Align.Center, wt)
        dateDraw(l, cx, r.bottom + gap, Align.Center)
        calendarTap(RectF(0f, r.bottom + 4, w, h))
    }
}

/**
 * Hours so large that the panel's bottom edge cuts them. Drawn text is clipped to the panel. With the system
 * font the digits are a native view that cannot be clipped, so the crop is then only used where the widget's
 * own straight edge does it: a full-bleed rounded panel. On bare wallpaper the hours sit whole.
 */
private fun Scene.oversized(date: Boolean) {
    val a = area
    val wt = 800
    val strict = cfg.margin == 0f && !c.clear && (cfg.shape == PanelShape.Squircle || cfg.shape == PanelShape.Rounded)
    val canCrop = !bare && (cfg.font != Fonts.SYSTEM || strict)
    val bleed = if (canCrop) 0.17f else 0f
    val native = cfg.font == Fonts.SYSTEM
    val x0 = if (native) max(a.left, cfg.corner * 0.72f) else a.left
    val draw = {
        if (strip) {
            val showDate = date && w > 250
            val size = fitClock(H24, if (showDate) w * 0.4f else w * 0.56f, (h - pad * 0.7f) / (1 - bleed), wt)
            val dh = digitH(size, wt)
            val base = if (canCrop) h + dh * bleed else cy + dh / 2
            clock(H24, H12, x0 - size * 0.03f, base, size, c.text, Align.Start, wt)
            val mx = x0 + clockWidth(H24, size, wt) + size * 0.08f
            val ms = fitClock("mm", if (showDate) w * 0.16f else a.right - mx, dh * 0.4f, 600)
            clock("mm", "mm", mx, base - dh + digitH(ms, 600), ms, c.accent, Align.Start, 600)
            if (showDate) stripDate(mx + clockWidth("mm", ms, 600) + 12)
        } else if (wide) {
            val ds = 14f
            val cap = digitH(ds, 500, Voice.Label)
            val top0 = a.top + if (date) cap + 14 else 0f
            val size = fitClock(H24, w * 0.66f - x0, (h - top0) / (1 - bleed), wt)
            val dh = digitH(size, wt)
            val base = if (canCrop) h + dh * bleed else a.bottom
            clock(H24, H12, x0 - size * 0.03f, base, size, c.text, Align.Start, wt)
            val mx = x0 + clockWidth(H24, size, wt) + size * 0.07f
            val ms = fitClock("mm", a.right - mx, dh * 0.4f, 600)
            clock("mm", "mm", mx, base - dh + digitH(ms, 600), ms, c.accent, Align.Start, 600)
            if (date) {
                val p = if (clockWidth("EEEE d MMMM", ds, 500, Voice.Label) <= a.right - x0) "EEEE d MMMM" else "EEE d MMM"
                clock(p, p, x0 + 1, a.top + cap, ds, c.dim, Align.Start, 500, Voice.Label)
                calendarTap(RectF(0f, 0f, w, a.top + cap + 12))
            }
        } else {
            // Tall and narrow: let the panel's sides take a sliver of the hours as well.
            val over = canCrop && !native && h > w * 1.3f
            val size = fitClock(H24, if (over) w * 1.1f else w - x0 * 2, (h * 0.6f) / (1 - bleed), wt)
            val dh = digitH(size, wt)
            val base = if (canCrop) h + dh * bleed else a.bottom
            clock(H24, H12, cx, base, size, c.text, Align.Center, wt)
            val topOfHours = base - dh
            val ms = fitClock("mm", a.width() * 0.5f, min((topOfHours - a.top) * 0.46f, dh * 0.6f), 600)
            clock("mm", "mm", w - x0, topOfHours - dh * 0.13f, ms, c.accent, Align.End, 600)
            if (date && a.width() > 84 && topOfHours - dh * 0.13f - digitH(ms, 600) > a.top + 40) {
                val ds = 13.5f
                val cap = digitH(ds, 600, Voice.Label)
                clock("EEE", "EEE", x0 + 1, a.top + cap, ds, c.text, Align.Start, 600, Voice.Label)
                clock("d MMM", "d MMM", x0 + 1, a.top + cap + ds * 1.3f, ds, c.dim, Align.Start, 500, Voice.Label)
                calendarTap(RectF(0f, 0f, cx, topOfHours))
            }
        }
    }
    if (canCrop) clipped(panelPath()) { draw() } else draw()
}

private fun Scene.glance(date: Boolean) {
    if (strip || !date) { classic(date); return }
    val a = area
    val wt = 600
    val tp = hourPattern(T24, T12)
    val barH = (h * 0.21f).coerceIn(36f, 46f)
    val bar = RectF(a.left, a.bottom - barH, a.right, a.bottom)
    val gap = (h * 0.07f).coerceIn(10f, 18f)
    tile(bar, c.tile, min(innerRadius(), barH / 2))
    val ic = barH / 2
    val ds = 14f
    // The alarm shortcut goes before the date gets abbreviated beyond recognition.
    val short = clockWidth("EEE d MMM", ds, 500, Voice.Label)
    val button = short <= bar.width() - barH * 2 - 4
    val glyph = short <= bar.width() - barH - 8
    val room = bar.width() - barH * (if (button) 2 else 1) - 8
    if (glyph) {
        icon("calendar_today", bar.left + ic + 2, bar.centerY(), 17f, c.accent)
        val p = listOf("EEEE d MMMM", "EEE d MMM").first { clockWidth(it, ds, 500, Voice.Label) <= room }
        clockMid(p, p, bar.left + barH, bar.centerY(), ds, c.text, Align.Start, 500, Voice.Label)
    } else {
        val p = "EEE d MMM"
        clockMid(p, p, bar.centerX(), bar.centerY(), clockSize(p, bar.width() - 16, ds, 500, Voice.Label), c.text, Align.Center, 500, Voice.Label)
    }
    if (button) {
        circle(bar.right - ic, bar.centerY(), ic - 6, c.accent)
        icon("alarm", bar.right - ic, bar.centerY(), (ic - 6) * 1.25f, c.onAccent)
    }
    calendarTap(RectF(0f, bar.top - gap / 2, if (button) bar.right - barH - 4 else w, h))

    if (h > w * 1.3f) {
        // Narrow and tall: stack the time so it keeps its presence.
        val lead = 0.2f
        val size = fitClock(H24, a.width(), (bar.top - gap - a.top) / (2 + lead), wt)
        val dh = digitH(size, wt)
        clock(H24, H12, a.left - size * 0.03f, a.top + 2 + dh, size, c.text, Align.Start, wt)
        clock("mm", "mm", a.left - size * 0.03f, a.top + 2 + dh * (2 + lead), size, c.accent, Align.Start, wt)
        return
    }
    val ampmSize = 14f
    val ampm = if (d.use24h) 0f else measure("AM", ampmSize, 600) + 8
    val size = fitClock(tp, a.width() - ampm, bar.top - gap - a.top, wt)
    val dh = digitH(size, wt)
    val base = if (wide) a.top + (bar.top - gap - a.top - dh) / 2 + dh else a.top + 2 + dh
    clock(T24, T12, a.left - size * 0.03f, base, size, c.text, Align.Start, wt)
    if (!d.use24h) clock("", "a", a.right, base - dh + digitH(ampmSize, 600, Voice.Label), ampmSize, c.dim, Align.End, 600, Voice.Label)
}

private fun Scene.diagonal(date: Boolean) {
    val a = area
    val wt = 700
    if (strip) {
        val showDate = date && w > 250
        val tw = if (showDate) a.width() * 0.6f else a.width()
        val p = pairFit(tw, a.height() * 0.8f, wt, wt, 0.42f)
        val left = if (showDate) a.left else cx - p.width / 2
        pairDraw(p, left, cy, wt, wt, c.text, c.accent)
        val sx = left + p.wh + p.gap / 2
        val dh = digitH(p.size, wt)
        line(sx + dh * 0.2f, cy - dh * 0.62f, sx - dh * 0.2f, cy + dh * 0.62f, 1.6f, c.faint)
        if (showDate) stripDate(left + p.width + 14)
        return
    }
    val size = fitClock(H24, a.width() * (if (wide) 0.42f else 0.7f), a.height() * 0.45f, wt)
    val dh = digitH(size, wt)
    val tw = clockWidth(H24, size, wt)
    clock(H24, H12, a.left - size * 0.03f, a.top + dh, size, c.text, Align.Start, wt)
    clock("mm", "mm", a.right + size * 0.02f, a.bottom, size, c.accent, Align.End, wt)
    if (wide) {
        val k = a.height() * 0.2f
        line(cx + k, a.top + 2, cx - k, a.bottom - 2, 1.6f, c.faint)
        if (date && a.width() - tw > 150) {
            val ds = 14f
            val cap = digitH(ds, 600, Voice.Label)
            val room = a.width() / 2 - k - 16
            clock("EEEE", "EEEE", a.right, a.top + cap + 1, clockSize("EEEE", room, ds, 600, Voice.Label), c.text, Align.End, 600, Voice.Label)
            clock("d MMMM", "d MMMM", a.left + 1, a.bottom - 1, clockSize("d MMMM", room, ds, 500, Voice.Label), c.dim, Align.Start, 500, Voice.Label)
            calendarTap(RectF(cx, 0f, w, a.top + cap + 14))
            calendarTap(RectF(0f, a.bottom - cap - 14, cx, h))
        }
    } else {
        // Staggered: the rule runs through the gap the two numbers leave.
        val y = cy
        line(a.left + 2, y, a.right - 2, y, 1.6f, c.faint)
    }
}
