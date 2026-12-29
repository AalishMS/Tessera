package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.model.*

/** Temporary: exercises every live primitive on a real launcher. */
val probeSpec = WidgetSpec("probe", "Probe", Category.Mix, "Probe", 4, 3, styles = listOf(StyleSpec("a", "A")), refresh = Refresh.Minute) {
    val sz = fitClock(hourPattern("HH:mm", "h:mm"), w * 0.5f, h * 0.3f, 700)
    // The painted bar marks where the live digits must sit.
    rect(RectF(pad, h * 0.4f - digitH(sz, 700), pad + 3, h * 0.4f), c.bad)
    line(pad, h * 0.4f, w * 0.55f, h * 0.4f, 0.5f, c.bad)
    clock("HH:mm", "h:mm", pad + 5, h * 0.4f, sz, c.text, weight = 700)
    clock("EEEE", "EEEE", w * 0.3f, h * 0.55f, 16f, c.accent, Align.Center)
    line(w * 0.3f, h * 0.5f, w * 0.3f, h * 0.6f, 0.5f, c.bad)
    text("painted", w * 0.3f, h * 0.65f, 16f, c.dim, Align.Center)
    val r = h * 0.24f
    circle(w - pad - r, pad + r, r, c.soft)
    analog(w - pad - r, pad + r, r, second = { line(0f, r * 0.15f, 0f, -r * 0.85f, 1.5f, c.bad) }, minute = { line(0f, 0f, 0f, -r * 0.75f, 4f, c.text) }, hour = { line(0f, 0f, 0f, -r * 0.5f, 6f, c.accent) })
    ring(w - pad - r, pad + r, r, 0.8f, c.bad)
    val y = h * 0.72f
    listOf(Anim.Equalizer, Anim.Pulse, Anim.Rays, Anim.Rain, Anim.Snow).forEachIndexed { i, a -> RectF(pad + i * 48f, y, pad + i * 48f + 40, y + 40).let { rect(it, c.tile, 8f); motion(a, it, c.accent) } }
    chrono(android.os.SystemClock.elapsedRealtime() + 90_000, true, true, "1:30", w - pad, h - pad, 22f, c.accent2, Align.End)
    tap(RectF(0f, 0f, w, h), Action.Edit)
    tap(RectF(w - 90, h - 50, w, h), Action.Bump("n", 1), 24f)
    text("${stateInt("n")}", w - pad - 80, h - pad, 18f)
}
