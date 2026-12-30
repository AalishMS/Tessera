package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Settles arguments. The widget itself is the die. */
val diceSpec = WidgetSpec(
    id = "dice", name = "Dice", category = Category.Personal,
    blurb = "Tap to roll one die or two.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("die", "Die"), StyleSpec("pair", "Pair")),
    panel = PanelMode.Own, usesFont = false,
    defaults = { it.copy(backdrop = Backdrop.Tonal) },
) {
    if (style == "pair") {
        val v = stateInt("v", 27).coerceIn(1, 36) - 1
        val x = v / 6 + 1; val y = v % 6 + 1
        description = "Rolled $x and $y"
        val gap = 8f
        val across = w >= h
        val k = if (across) min(h, (w - gap) / 2) else min(w, (h - gap) / 2)
        // Spare room pushes the two apart along the diagonal, as if they had just been thrown.
        val dx = if (across) 0f else min(w - k, k * 0.7f) / 2
        val dy = if (across) min(h - k, k * 0.3f) / 2 else 0f
        val ax = if (across) cx - (k + gap) / 2 else cx - dx; val ay = if (across) cy - dy else cy - (k + gap) / 2
        val bx = if (across) cx + (k + gap) / 2 else cx + dx; val by = if (across) cy + dy else cy + (k + gap) / 2
        // Only the higher die gets the coloured pip, so there is one on the widget.
        die(square(ax, ay, k), x, x >= y)
        die(square(bx, by, k), y, y > x)
        tap(RectF(0f, 0f, w, h), Action.Roll("v", 36), cfg.corner)
    } else {
        val v = stateInt("v", 5).coerceIn(1, 6)
        description = "Rolled $v"
        die(square(cx, cy, s), v, true)
        tap(RectF(0f, 0f, w, h), Action.Roll("v", 6), cfg.corner)
    }
}

/** Places in a 3 x 3 grid, counted row by row. The one that pops comes first. */
private val pips = listOf(intArrayOf(4), intArrayOf(2, 6), intArrayOf(4, 2, 6), intArrayOf(2, 0, 6, 8), intArrayOf(4, 0, 2, 6, 8), intArrayOf(2, 0, 3, 5, 6, 8))

private fun Scene.die(r: RectF, v: Int, pop: Boolean) {
    val on = pips[v - 1]
    fun ink(i: Int) = when { i !in on -> c.track; pop && i == on[0] -> c.pop; else -> c.text }
    val k = r.width()
    if (blocky) {
        // Pixel art on one grid of 17: a stepped body, a shaded underside and pips of 3 x 3.
        val p = max(1f, floor(k * u / 17)) / u
        val l = crisp(r.centerX() - p * 8.5f); val t = crisp(r.centerY() - p * 8.5f)
        fun box(x: Int, y: Int, bw: Int, bh: Int, color: Int) = rect(RectF(l + x * p, t + y * p, l + (x + bw) * p, t + (y + bh) * p), color)
        if (c.bg ushr 24 > 0) {
            val edge = if (c.dark) c.track else c.faint
            box(2, 0, 13, 17, c.bg); box(1, 1, 15, 15, c.bg); box(0, 2, 17, 13, c.bg)
            box(2, 16, 13, 1, edge); box(1, 15, 1, 1, edge); box(15, 15, 1, 1, edge); box(16, 2, 1, 13, edge)
        } else panel(r, corner = min(cfg.corner, k * 0.3f))
        for (i in 0 until 9) if (i in on) box(3 + i % 3 * 4, 3 + i / 3 * 4, 3, 3, ink(i))
        return
    }
    panel(r, corner = min(cfg.corner, k * 0.3f))
    val o = k * 0.255f
    val pr = k * 0.1f
    for (i in 0 until 9) if (i in on || dotted) circle(r.centerX() + (i % 3 - 1) * o, r.centerY() + (i / 3 - 1) * o, pr, ink(i))
}
