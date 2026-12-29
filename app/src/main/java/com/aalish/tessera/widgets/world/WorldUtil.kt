package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.PanelShape
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** True when [a] is wide enough, and wider than tall enough, to put a picture and its words side by side. */
internal fun sideCard(a: RectF) = a.width() >= 170 && a.width() > a.height() * 1.25f

internal fun Scene.full() = RectF(0f, 0f, w, h)
internal fun Scene.tapAll(action: Action) = tap(full(), action, cfg.corner)

/** Outline of the user's panel, for faces that fill or clip to it. */
internal fun Scene.shapePath(r: RectF = full()): Path = Shapes.panel(r, cfg.shape, cfg.corner)

/** True for panel shapes that are a centred blob rather than the full rectangle. */
internal val Scene.round: Boolean
    get() = cfg.shape == PanelShape.Circle || cfg.shape == PanelShape.Cookie || cfg.shape == PanelShape.Clover || cfg.shape == PanelShape.Flower

/**
 * Content box that stays inside the user's panel shape. For rectangles this is [Scene.area]; for circles,
 * cookies and pills it is the largest comfortable box inside the curve, so nothing hangs off the edge.
 */
internal val Scene.box: RectF
    get() {
        val a = area
        return when (cfg.shape) {
            PanelShape.Rounded, PanelShape.Squircle, PanelShape.Ticket -> a
            PanelShape.Circle, PanelShape.Cookie, PanelShape.Flower, PanelShape.Clover -> {
                val k = s / 2 * when (cfg.shape) { PanelShape.Circle -> 0.68f; PanelShape.Cookie -> 0.66f; PanelShape.Flower -> 0.66f; else -> 0.6f }
                RectF(cx - k, cy - k, cx + k, cy + k)
            }
            PanelShape.Pill -> if (w >= h) RectF(a.left + h * 0.16f, a.top, a.right - h * 0.16f, a.bottom) else RectF(a.left, a.top + w * 0.16f, a.right, a.bottom - w * 0.16f)
            PanelShape.Arch -> RectF(a.left, a.top + min(w / 2, h) * 0.3f, a.right, a.bottom)
        }
    }

/** Whether the surface behind the content is light, whatever the backdrop is made of. */
internal val Scene.lightBehind: Boolean
    get() = if (c.clear || (c.bg ushr 24) < 140) !c.dark else c.bg.tone() > 86

/** A status colour, or [fallback] where it would sink into a vivid or gradient panel. */
internal fun Scene.status(tone: Int, fallback: Int = c.accent): Int {
    if (c.clear || (c.bg ushr 24) < 140) return tone
    val t = tone.tone()
    val near = abs(t - c.bg.tone()) < 26 || (c.bg2?.let { abs(t - it.tone()) < 26 } ?: false)
    return if (near) fallback else tone
}

internal fun deg(v: Double): String = "${v.roundToInt().let { if (it == 0) 0 else it }}°"

internal fun Scene.at(ms: Long, zone: String? = null): ZonedDateTime =
    Instant.ofEpochMilli(ms).atZone(zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: d.now.zone)

/** "14" or "2 pm". */
internal fun Scene.hourText(t: ZonedDateTime): String = if (d.use24h) format("HH", t) else format("h a", t).lowercase()
/** "14:05" or "2:05 pm". */
internal fun Scene.timeText(t: ZonedDateTime): String = if (d.use24h) format("HH:mm", t) else format("h:mm a", t).lowercase()

/** "3h 20m", "45m". */
internal fun span(minutes: Int): String {
    val m = minutes.coerceAtLeast(0)
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** The weather icon in the style the user picked. */
internal fun Scene.skyIcon(sky: Sky, day: Boolean, x: Float, y: Float, size: Float) =
    sky(sky, day, x, y, size, mono = cfg.opt("icons", "color") == "mono")

/**
 * The user's face at [size]. Ornamental families (dot matrix, the high-contrast serifs) stop reading below 18, so small
 * values borrow the label face there, as labels already do. Text families are untouched.
 */
internal fun Scene.show(size: Float): Voice =
    if (size < 18f && Fonts.labelFamily(cfg.font) !== Fonts.family(cfg.font)) Voice.Label else Voice.Display

/** [shrink] in the face [show] picks for the result. */
internal fun Scene.shrinkShow(t: String, maxW: Float, size: Float, weight: Int = 600, floor: Float = 11.5f): Pair<Float, Voice> {
    val big = shrink(t, maxW, size, weight, Voice.Display, floor)
    val v = show(big)
    return if (v == Voice.Display) big to v else shrink(t, maxW, minOf(size, 17.9f), weight, v, floor) to v
}

/** Number with a smaller unit hanging off its baseline. Returns the total width. [x] follows [align]. */
internal fun Scene.valueUnit(value: String, unit: String, x: Float, base: Float, size: Float, color: Int = c.text, unitColor: Int = c.dim, align: Align = Align.Start, weight: Int = 600, unitScale: Float = 0.42f): Float {
    val us = (size * unitScale).coerceAtLeast(11f)
    val vw = measure(value, size, weight, show(size))
    val gap = size * 0.07f
    val uw = if (unit.isEmpty()) 0f else measure(unit, us, 600) + gap
    val left = when (align) { Align.Start -> x; Align.Center -> x - (vw + uw) / 2; Align.End -> x - vw - uw }
    text(value, left, base, size, color, weight = weight, voice = show(size))
    if (unit.isNotEmpty()) text(unit, left + vw + gap, base, us, unitColor, weight = 600)
    return vw + uw
}

/** Largest size for [valueUnit] inside a box. */
internal fun Scene.fitValueUnit(value: String, unit: String, maxW: Float, maxH: Float, weight: Int = 600, unitScale: Float = 0.42f): Float {
    var size = fit(value, maxW, maxH, weight)
    repeat(4) {
        val us = (size * unitScale).coerceAtLeast(11f)
        val total = measure(value, size, weight, show(size)) + if (unit.isEmpty()) 0f else measure(unit, us, 600) + size * 0.07f
        if (total > maxW) size *= maxW / total
    }
    return size
}

/** Vertical bar with fully round ends, growing up from [bottom]. */
internal fun Scene.bar(x: Float, bottom: Float, width: Float, height: Float, color: Int) =
    rect(RectF(x, bottom - height.coerceAtLeast(width.coerceAtMost(4f)), x + width, bottom), color, width / 2)

/** [size], or smaller down to [floor] when [t] would not fit [maxW]. */
internal fun Scene.shrink(t: String, maxW: Float, size: Float, weight: Int = 500, voice: Voice = Voice.Label, floor: Float = 11.5f): Float {
    val tw = measure(t, size, weight, voice)
    return if (tw <= maxW) size else (size * maxW / tw).coerceAtLeast(floor)
}
