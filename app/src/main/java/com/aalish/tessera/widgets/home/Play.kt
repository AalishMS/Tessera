package com.aalish.tessera.widgets.home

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
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min

/** Settles arguments. The widget itself is the die. */
val diceSpec = WidgetSpec(
    id = "dice", name = "Dice", category = Category.Personal,
    blurb = "Tap to roll, flip or let fate answer.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("die", "Die"), StyleSpec("pair", "Pair"), StyleSpec("coin", "Coin"), StyleSpec("fate", "Yes or no")),
    panel = PanelMode.Own,
    defaults = { it.copy(backdrop = Backdrop.Tonal) },
) {
    val thrown = stateInt("v_n")
    when (style) {
        "pair" -> {
            val v = stateInt("v", 27).coerceIn(1, 36) - 1
            val x = v / 6 + 1; val y = v % 6 + 1
            description = "Rolled $x and $y"
            val across = w >= h
            val gap = 8f
            val k = if (across) min(h, (w - gap) / 2) else min(w, (h - gap) / 2)
            val l = if (across) cx - k - gap / 2 else cx - k / 2; val t = if (across) cy - k / 2 else cy - k - gap / 2
            die(RectF(l, t, l + k, t + k), x)
            die(if (across) RectF(l + k + gap, t, l + k * 2 + gap, t + k) else RectF(l, t + k + gap, l + k, t + k * 2 + gap), y)
            tap(RectF(0f, 0f, w, h), Action.Roll("v", 36), cfg.corner)
        }
        "coin" -> {
            val heads = stateInt("v", 1) == 1
            description = if (heads) "Heads" else "Tails"
            val k = s
            val r = RectF(cx - k / 2, cy - k / 2, cx + k / 2, cy + k / 2)
            panel(r, PanelShape.Circle)
            // A milled edge, so it reads as a coin and not a button.
            for (i in 0 until 60) rotated(i * 6f, cx, cy) { line(cx, r.top + k * 0.035f, cx, r.top + k * 0.065f, k * 0.009f, c.faint) }
            ring(cx, cy, k * 0.4f, k * 0.012f, c.faint)
            icon(if (heads) "sentiment_satisfied" else "eco", cx, cy - if (k > 100) k * 0.06f else 0f, k * 0.42f, c.accent, true)
            if (k > 100) text(if (heads) "Heads" else "Tails", cx, cy + k * 0.26f, k * 0.1f, align = Align.Center, weight = 700, voice = Voice.Display)
            tap(r, Action.Roll("v", 2), k / 2)
        }
        "fate" -> {
            val said = listOf("Yes", "No", "Ask again", "Obviously", "Not today", "Do it", "Sleep on it", "Maybe")
            val t = if (thrown == 0 && !d.sample) "Ask, then tap" else said[(stateInt("v", 1) - 1).coerceIn(0, said.lastIndex)]
            description = t
            panel()
            val a = area
            val sz = fitParagraph(t, a.width() * 0.94f, a.height() * 0.8f, 13f, 72f, 700, Voice.Display, 1f)
            val hh = paragraph(t, 0f, 0f, a.width(), sz, weight = 700, voice = Voice.Display, lineHeight = 1f, measureOnly = true)
            paragraph(t, a.left, cy - hh / 2, a.width(), sz, align = Align.Center, weight = 700, voice = Voice.Display, lineHeight = 1f)
            tap(RectF(0f, 0f, w, h), Action.Roll("v", said.size), cfg.corner)
        }
        else -> {
            val v = stateInt("v", 5).coerceIn(1, 6)
            description = "Rolled $v"
            die(RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), v)
            tap(RectF(0f, 0f, w, h), Action.Roll("v", 6), cfg.corner)
        }
    }
}

private fun Scene.die(r: RectF, v: Int) {
    val k = r.width()
    panel(r, corner = min(cfg.corner, k * 0.3f))
    val o = k * 0.25f; val pr = k * 0.083f
    fun pip(x: Int, y: Int) = circle(r.centerX() + x * o, r.centerY() + y * o, pr, if (v == 1) c.accent else c.text)
    if (v % 2 == 1) { if (v == 1) circle(r.centerX(), r.centerY(), pr * 1.7f, c.accent) else pip(0, 0) }
    if (v >= 2) { pip(-1, -1); pip(1, 1) }
    if (v >= 4) { pip(1, -1); pip(-1, 1) }
    if (v == 6) { pip(-1, 0); pip(1, 0) }
}

/** The colours your wallpaper gives you, as decoration. */
val swatchSpec = WidgetSpec(
    id = "swatch", name = "Palette", category = Category.Personal,
    blurb = "The colors in your wallpaper, as decoration.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("petals", "Petals"), StyleSpec("strips", "Strips"), StyleSpec("arches", "Arches"), StyleSpec("dots", "Dots")),
    panel = PanelMode.Own, usesFont = false,
    defaults = { it.copy(backdrop = Backdrop.Clear) },
) {
    description = "Wallpaper colors"
    val p = c.palette
    val row = listOf(p.a1[84], p.a1[66], p.a1[46], p.a3[78], p.a3[56], p.a2[82], p.a2[60], p.a1[32])
    panel()
    val a = if (c.clear) RectF(0f, 0f, w, h) else area
    when (style) {
        "strips" -> {
            val across = w >= h
            val n = (((if (across) a.width() else a.height()) + 6) / 34f).toInt().coerceIn(3, 8)
            val each = ((if (across) a.width() else a.height()) - 6f * (n - 1)) / n
            for (i in 0 until n) {
                val at = i * (each + 6)
                // Ends step in like piano keys, which keeps the block from reading as a chart.
                val inset = (if (across) a.height() else a.width()) * listOf(0f, 0.12f, 0.04f, 0.18f)[i % 4]
                rect(if (across) RectF(a.left + at, a.top + inset, a.left + at + each, a.bottom - inset * 0.4f) else RectF(a.left + inset, a.top + at, a.right - inset * 0.4f, a.top + at + each), row[i], each / 2)
            }
        }
        "arches" -> {
            val n = 5
            val r0 = min(a.width() / 2, a.height())
            val sw = r0 / (n + 0.6f)
            val y = a.centerY() + r0 / 2
            for (i in 0 until n) {
                val r = r0 - sw * i
                val pth = android.graphics.Path().apply { addArc(RectF(cx - r, y - r, cx + r, y + r), 180f, 180f); close() }
                path(pth, row[listOf(7, 2, 1, 4, 3)[i]])
            }
        }
        "dots" -> {
            val step = 26f
            val nx = (a.width() / step).toInt().coerceAtLeast(2); val ny = (a.height() / step).toInt().coerceAtLeast(2)
            val sx = a.width() / nx; val sy = a.height() / ny
            for (j in 0 until ny) for (i in 0 until nx) {
                val t = (i / (nx - 1f) + j / (ny - 1f)) / 2
                circle(a.left + (i + 0.5f) * sx, a.top + (j + 0.5f) * sy, min(sx, sy) * (0.46f - 0.3f * t), row[((i * 2 + j * 3) % row.size)])
            }
        }
        else -> {
            val n = 8
            val r = min(a.width(), a.height()) / 2
            for (i in 0 until n) rotated(i * 360f / n, cx, cy) {
                path(Shapes.squircle(RectF(cx - r * 0.27f, cy - r, cx + r * 0.27f, cy - r * 0.2f), r * 0.27f), row[i] and 0xFFFFFF or (0xF0 shl 24))
            }
            circle(cx, cy, r * 0.17f, row[0])
        }
    }
    tap(RectF(0f, 0f, w, h), Action.Screen("android.intent.action.SET_WALLPAPER"), cfg.corner)
}
