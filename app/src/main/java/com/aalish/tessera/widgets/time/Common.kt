package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.PanelShape
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Helpers shared by the time, date and habit faces.

internal val Scene.nowMs: Long get() = d.now.toInstant().toEpochMilli()
internal fun Scene.dayMs(day: LocalDate): Long = day.atTime(12, 0).atZone(d.now.zone).toInstant().toEpochMilli()

/** True when nothing at all is painted behind the content. */
internal val Scene.bare: Boolean get() = cfg.backdrop == Backdrop.Clear

/** The whole widget as one tap target. Call it first so that controls added later sit on top. */
internal fun Scene.whole(action: Action) = tap(RectF(0f, 0f, w, h), action, cfg.corner)

/** Outline of the user's panel, for colour blocks that must follow its curve. */
internal fun Scene.panelPath(): Path = Shapes.panel(RectF(0f, 0f, w, h), cfg.shape, cfg.corner)

/** Shapes that are drawn inside a square, whatever the widget's proportions. */
internal val Scene.roundShape: Boolean get() = cfg.shape == PanelShape.Circle || cfg.shape == PanelShape.Cookie || cfg.shape == PanelShape.Clover || cfg.shape == PanelShape.Flower

/** Width of the widest value [pattern] can show at [size]. */
internal fun Scene.clockWidth(pattern: String, size: Float, weight: Int = 500, voice: Voice = Voice.Display): Float =
    100f * size / fitClock(pattern, 100f, 1e6f, weight, voice)

/** Largest size at which [pattern] is never wider than [maxW], capped at [maxSize]. */
internal fun Scene.clockSize(pattern: String, maxW: Float, maxSize: Float, weight: Int = 500, voice: Voice = Voice.Display): Float =
    fitClock(pattern, maxW, 1e6f, weight, voice).coerceAtMost(maxSize)

/** [Scene.clock] placed by the vertical middle of its digits. */
internal fun Scene.clockMid(
    p24: String, p12: String, x: Float, mid: Float, size: Float, color: Int = c.text, align: Align = Align.Start,
    weight: Int = 500, voice: Voice = Voice.Display, zone: ZoneId? = null,
) = clock(p24, p12, x, mid + digitH(size, weight, voice) / 2, size, color, align, weight, voice, zone)

/** Point on a circle; degrees, 0 at 12 o'clock, clockwise. */
internal fun polar(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
    val a = (deg - 90) * PI / 180
    return (cx + r * cos(a).toFloat()) to (cy + r * sin(a).toFloat())
}

internal fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) one else many

/** Stable pseudo-random 0..1 from an integer, for believable sample data and filler. */
internal fun noise(i: Int, salt: Int = 0): Float {
    var x = i * 374761393 + salt * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}
