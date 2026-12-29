package com.aalish.tessera.widgets.time

import android.graphics.RectF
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

/** A tally you keep by hand. A tap anywhere adds; the minus button takes one back. */
val counterSpec = WidgetSpec(
    id = "counter", name = "Counter", category = Category.Personal,
    blurb = "A tally for anything you count: cups, laps, pages, days without.",
    cols = 2, rows = 1,
    styles = listOf(StyleSpec("stepper", "Stepper"), StyleSpec("big", "Big number"), StyleSpec("tally", "Tally marks")),
    options = listOf(
        OptionSpec.Text("title", "Title", "Count", "What are you counting?"),
        OptionSpec.Slider("step", "Count by", 1, 10, 1),
    ),
    refresh = Refresh.Daily,
) {
    val k = counter()
    description = "${k.title}, ${k.n}"
    whole(k.plus)
    when {
        w < 100 && h < 130 -> cell(k)
        style == "big" -> bigFace(k)
        style == "tally" -> tally(k)
        else -> stepper(k)
    }
}

private class Counter(val title: String, val n: Int, step: Int) {
    val plus: Action = Action.Bump("count", step, 0, 999_999)
    val minus: Action = Action.Bump("count", -step, 0, 999_999)
    val big get() = "%,d".format(n)
}

private fun Scene.counter(): Counter =
    // A preview has no state: a dozen of something.
    Counter(cfg.opt("title", "Count").trim(), if (d.sample && state.isEmpty()) 12 else stateInt("count"), cfg.num("step", 1).coerceIn(1, 1000))

private fun Scene.round(icon: String, x: Float, y: Float, r: Float, bg: Int, fg: Int, action: Action) {
    circle(x, y, r, bg)
    icon(icon, x, y, r * 1.15f, fg)
    tap(RectF(x - r - 5, y - r - 5, x + r + 5, y + r + 5), action, r + 5)
}

/** Minus, the number, plus: across when the widget is short, with the buttons underneath when it is tall. */
private fun Scene.stepper(k: Counter) {
    val a = area
    val named = k.title.isNotEmpty()
    if (h < 130 || w > h * 1.6f) {
        val br = min(a.height() / 2, if (w >= 160) 23f else 18f)
        round("remove", a.left + br, cy, br, c.tile, c.text, k.minus)
        round("add", a.right - br, cy, br, c.accent, c.onAccent, k.plus)
        val room = a.width() - br * 4 - 14
        val label = named && a.height() >= 58 && room >= 34
        val ns = fit(k.big, room, a.height() * (if (label) 0.48f else 0.6f), 700)
        val dh = digitH(ns, 700)
        val top = cy - (dh + if (label) 16f else 0f) / 2
        text(k.big, cx, top + dh, ns, c.text, Align.Center, 700, Voice.Display)
        if (label) text(k.title, cx, top + dh + 16, 12f, c.dim, Align.Center, maxW = room)
        return
    }
    // Two buttons always fit side by side, even one column wide.
    val br = min((s * 0.13f).coerceIn(19f, 28f), (a.width() - 6) / 4)
    if (named) text(k.title, cx, a.top + 12, 14.5f, c.dim, Align.Center, 600, maxW = a.width())
    val top = a.top + if (named) 22f else 0f
    val ns = fit(k.big, a.width(), (a.bottom - br * 2 - 12 - top) * 0.72f, 700)
    textMid(k.big, cx, top + (a.bottom - br * 2 - 12 - top) / 2, ns, c.text, Align.Center, 700, Voice.Display)
    val spread = min(a.width() / 2 - br, br * 2.1f)
    round("remove", cx - spread, a.bottom - br, br, c.tile, c.text, k.minus)
    round("add", cx + spread, a.bottom - br, br, c.accent, c.onAccent, k.plus)
}

/** Nothing but the number, as large as it goes. The whole tile adds; a small minus sits in the corner. */
private fun Scene.bigFace(k: Counter) {
    val a = area
    val named = k.title.isNotEmpty() && h >= 80
    val br = if (s >= 150) 16f else 13f
    val top = a.top + if (named) 19f else 0f
    val ns = fit(k.big, a.width() - br * 2 - 8, a.bottom - top, 700)
    if (named) text(k.title, a.left + 0.5f, a.top + 11, 13.5f, c.dim, weight = 600, maxW = a.width())
    text(k.big, a.left - ns * 0.04f, a.bottom, ns, c.text, Align.Start, 700, Voice.Display)
    round("remove", a.right - br, a.bottom - br, br, c.tile, c.text, k.minus)
}

/** Tally marks in fives, the way they are drawn by hand: four strokes and a slash. */
private fun Scene.tally(k: Counter) {
    val a = area
    val head = h >= 80
    val br = 13f
    if (head) {
        if (k.title.isNotEmpty()) text(k.title, a.left + 0.5f, a.top + 11, 13.5f, c.dim, weight = 600, maxW = a.width() * 0.6f)
        text(k.big, a.right, a.top + 12, 17f, c.text, Align.End, 700, Voice.Label)
    }
    val r = RectF(a.left, a.top + if (head) 24f else 0f, a.right - br * 2 - 8, a.bottom)
    round("remove", a.right - br, a.bottom - br, br, c.tile, c.text, k.minus)
    // The strokes are as tall as they can be while the sheet still holds the count: one row of large marks
    // first, then more rows of smaller ones as the tally grows.
    fun reach(sh: Float) = sh * 0.26f * 3 + sh * 0.16f + sh * 0.26f * 2.1f
    fun perRow(sh: Float) = max(1, ((r.width() + sh * 0.26f * 2.1f) / reach(sh)).toInt())
    var rows = 1
    var sh = min(r.height(), 64f)
    while (perRow(sh) * rows * 5 < k.n && (r.height() - 8f * rows) / (rows + 1) >= 14f) {
        rows++
        sh = min((r.height() - 8f * (rows - 1)) / rows, 64f)
    }
    val gap = sh * 0.26f
    val pitch = reach(sh)
    val perRow = perRow(sh)
    val cap = perRow * rows * 5
    // When the sheet is full, a new one starts; the number above keeps the whole count.
    val shown = if (k.n == 0) 0 else (k.n - 1) % cap + 1
    val sw = (sh * 0.085f).coerceIn(2f, 3.4f)
    val top = r.top + (r.height() - sh * rows - 8f * (rows - 1)) / 2
    for (i in 0 until shown) {
        val g = i / 5
        val x0 = r.left + sw / 2 + pitch * (g % perRow)
        val y0 = top + (sh + 8f) * (g / perRow)
        val last = i == shown - 1
        if (i % 5 < 4) {
            // A hand never draws two strokes alike: each leans and reaches a little differently.
            val lean = (noise(i, 3) - 0.5f) * sh * 0.08f
            val reach = noise(i, 5) * sh * 0.07f
            val x = x0 + gap * (i % 5)
            line(x + lean, y0 + reach, x - lean, y0 + sh - noise(i, 9) * sh * 0.06f, sw, if (last) c.accent else c.text)
        } else {
            line(x0 - gap * 0.6f, y0 + sh * 0.74f, x0 + gap * 3.6f, y0 + sh * 0.24f, sw, if (last) c.accent else c.text)
        }
    }
    if (shown == 0 && r.height() >= 30) textMid("Tap to count", r.left, r.centerY(), 13f, c.dim, maxW = r.width())
}

/** One cell: the number, with a small minus underneath when there is room. */
private fun Scene.cell(k: Counter) {
    val a = area
    val minus = h >= 84
    val named = k.title.isNotEmpty() && h >= 70 && measure(k.title, 11.5f, 600) <= a.width()
    val ns = min(fit(k.big, a.width(), 1e6f, 700), h * 0.34f)
    val dh = digitH(ns, 700)
    val block = (if (named) 17f else 0f) + dh + if (minus) 30f else 0f
    val top = cy - block / 2
    if (named) text(k.title, cx, top + 9, 11.5f, c.dim, Align.Center, 600)
    text(k.big, cx, top + (if (named) 17f else 0f) + dh, ns, c.text, Align.Center, 700, Voice.Display)
    if (minus) round("remove", cx, top + block - 11, 11f, c.tile, c.text, k.minus)
}
