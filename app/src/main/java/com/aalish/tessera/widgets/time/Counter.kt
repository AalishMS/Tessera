package com.aalish.tessera.widgets.time

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.lattice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.marksIn
import com.aalish.tessera.widgets.world.pitchFor
import kotlin.math.max
import kotlin.math.min

/** A tally you keep by hand. A tap anywhere adds; the minus button takes one back. */
val counterSpec = WidgetSpec(
    id = "counter", name = "Counter", category = Category.Personal,
    blurb = "A tally for anything you count: cups, laps, pages, days without.",
    cols = 2, rows = 1,
    styles = listOf(StyleSpec("stepper", "Stepper"), StyleSpec("tally", "Tally marks")),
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

/**
 * The count like a mechanical counter: the last wheel, the one that moves, has the pop colour. In dots and pixels it is
 * padded to [wheels] with unlit zeros. [x] follows [align] and [base] is the baseline.
 */
private fun Scene.wheels(k: Counter, wheels: Int, x: Float, base: Float, size: Float, align: Align = Align.Start) {
    val t = padded(k, wheels)
    val off = t.length - k.big.length
    val tw = measure(t, size, 700, Voice.Display)
    val left = when (align) { Align.Start -> x; Align.Center -> x - tw / 2; Align.End -> x - tw }
    if (off > 0) text(t.take(off), left, base, size, c.track, weight = 700, voice = Voice.Display)
    // Measured with the zeros in place, so the digits keep their grid.
    val at = left + tw - measure(k.big, size, 700, Voice.Display)
    text(k.big, at, base, size, weight = 700, voice = Voice.Display) { s, i -> i == s.lastIndex }
}

private fun Scene.padded(k: Counter, wheels: Int) = if (grainy) k.big.padStart(wheels, '0') else k.big

/** How many wheels fit without making the count any smaller. */
private fun Scene.spare(k: Counter, maxW: Float, maxH: Float): Int {
    val own = fit(k.big, maxW, maxH, 700)
    return if (!grainy) 1 else (4 downTo 2).firstOrNull { fit(padded(k, it), maxW, maxH, 700) >= own - 0.01f } ?: 1
}

/** Minus and plus round the number when the widget is short, beside it when it is wide, under it when it is tall. */
private fun Scene.stepper(k: Counter) {
    val a = area
    val named = k.title.isNotEmpty()
    if (h < 130 && w < 150 && a.height() >= 60) {
        // Too narrow for a number between two buttons: they stack beside it instead.
        val br = min((a.height() - 6) / 4, 18f)
        val x = a.right - br
        round("add", x, cy + 3 + br, br, c.accent, c.onAccent, k.plus)
        round("remove", x, cy - 3 - br, br, c.tile, c.text, k.minus)
        val room = a.width() - br * 2 - 12
        val label = named && measure(k.title, 12.5f, 600) <= room
        val ns = fit(k.big, room, a.height() * 0.6f, 700)
        val dh = digitH(ns, 700)
        val top = cy - (dh + if (label) 19f else 0f) / 2
        wheels(k, 1, a.left, top + dh, ns)
        if (label) text(k.title, a.left, top + dh + 18, 12.5f, c.dim, weight = 600)
        return
    }
    if (h < 130) {
        val br = min(a.height() / 2, if (w >= 160) 23f else 18f)
        round("remove", a.left + br, cy, br, c.tile, c.text, k.minus)
        round("add", a.right - br, cy, br, c.accent, c.onAccent, k.plus)
        val room = a.width() - br * 4 - 16
        val label = named && a.height() >= 58 && room >= 34
        val tall = a.height() * if (label) 0.58f else 0.7f
        val pad = spare(k, room, tall)
        val ns = fit(padded(k, pad), room, tall, 700)
        val dh = digitH(ns, 700)
        val top = cy - (dh + if (label) 19f else 0f) / 2
        wheels(k, pad, cx, top + dh, ns, Align.Center)
        if (label) text(k.title, cx, top + dh + 18, 12.5f, c.dim, Align.Center, 600, maxW = room)
        return
    }
    if (w > h * 1.3f) {
        // Like a hand-held clicker: the wheels on the left, the buttons under the thumb.
        val br = min(a.height() * 0.2f, 32f)
        round("add", a.right - br, a.bottom - br, br, c.accent, c.onAccent, k.plus)
        round("remove", a.right - br, a.bottom - br * 3 - 10, br, c.tile, c.text, k.minus)
        val top = a.top + if (named) 26f else 0f
        if (named) text(k.title, a.left, a.top + 13, 15f, c.dim, weight = 600, maxW = a.width() - br * 2 - 16)
        val pad = spare(k, a.width() - br * 2 - 22, a.bottom - top)
        val ns = fit(padded(k, pad), a.width() - br * 2 - 22, a.bottom - top, 700)
        wheels(k, pad, a.left, a.bottom, ns)
        return
    }
    // Two buttons always fit side by side, even one column wide.
    val br = min((s * 0.14f).coerceIn(19f, 30f), (a.width() - 6) / 4)
    if (named) text(k.title, a.left, a.top + 12, 14.5f, c.dim, weight = 600, maxW = a.width())
    val top = a.top + if (named) 24f else 0f
    val low = a.bottom - br * 2 - 14
    val pad = spare(k, a.width(), low - top)
    val ns = fit(padded(k, pad), a.width(), low - top, 700)
    wheels(k, pad, a.left, top + (low - top + digitH(ns, 700)) / 2, ns)
    round("remove", a.left + br, a.bottom - br, br, c.tile, c.text, k.minus)
    round("add", a.right - br, a.bottom - br, br, c.accent, c.onAccent, k.plus)
}

/** Tally marks in fives, the way they are struck by hand: four strokes and a slash. */
private fun Scene.tally(k: Counter) {
    val a = area
    val br = if (h >= 130) 15f else 12f
    val ns = min(fit("88", 70f, if (h >= 130) 26f else 18f, 700), fit(k.big, a.width() - br * 2 - 10, 1e6f, 700))
    val dh = digitH(ns, 700)
    val mid = a.top + max(br, dh / 2)
    val nw = text(k.big, a.left, mid + dh / 2, ns, c.text, weight = 700, voice = Voice.Display)
    round("remove", a.right - br, mid, br, c.tile, c.text, k.minus)
    val room = a.width() - nw - br * 2 - 20
    // A name cut to its first letter says nothing.
    if (k.title.isNotEmpty() && (room >= 60 || measure(k.title, 13.5f, 600) <= room)) text(k.title, a.left + nw + 9, mid + dh / 2, 13.5f, c.dim, weight = 600, maxW = room)
    val r = RectF(a.left, mid + br + if (h >= 130) 14f else 9f, a.right, a.bottom)
    if (grainy) { tallyBoard(k, r); return }
    // A group is 1.17 of its height wide with 0.32 between two. Of all ways to break the count into rows,
    // take the one with the largest strokes.
    val between = 12f
    val groups = (max(k.n, 1) + 4) / 5
    var rows = 1
    var sh = 0f
    for (t in 1..max(1, ((r.height() + between) / (14f + between)).toInt())) {
        val across = (groups + t - 1) / t
        val fits = minOf((r.height() - between * (t - 1)) / t, r.width() / (across * 1.486f - 0.32f), 96f)
        if (fits > sh) { sh = fits; rows = t }
    }
    if (sh < 12f) {
        // More than any sheet can hold: strokes of a good size again, and the sheet starts over when it is full.
        sh = min(22f, r.height())
        rows = max(1, ((r.height() + between) / (sh + between)).toInt())
    }
    val gap = sh * 0.26f
    val pitch = sh * 1.486f
    val perRow = max(1, ((r.width() + sh * 0.32f) / pitch + 0.01f).toInt())
    val cap = perRow * rows * 5
    // When the sheet is full, a new one starts; the number above keeps the whole count.
    val shown = if (k.n == 0) 0 else (k.n - 1) % cap + 1
    val sw = (sh * 0.075f).coerceIn(2f, 5f)
    val used = min(rows, (shown + perRow * 5 - 1) / (perRow * 5)).coerceAtLeast(1)
    val top = r.bottom - sh * used - between * (used - 1)
    for (i in 0 until shown) {
        val g = i / 5
        val x0 = r.left + sw / 2 + gap * 0.6f + pitch * (g % perRow)
        val y0 = top + (sh + between) * (g / perRow)
        val ink = if (i == shown - 1) c.pop else c.text
        if (i % 5 < 4) {
            // A hand never draws two strokes alike: each leans and reaches a little differently.
            val lean = (noise(i, 3) - 0.5f) * sh * 0.08f
            val x = x0 + gap * (i % 5)
            line(x + lean, y0 + noise(i, 5) * sh * 0.07f + sw / 2, x - lean, y0 + sh - noise(i, 9) * sh * 0.06f - sw / 2, sw, ink)
        } else line(x0 - gap * 0.6f, y0 + sh * 0.74f, x0 + gap * 3.6f, y0 + sh * 0.24f, sw, ink)
    }
    if (shown == 0 && r.height() >= 20) textMid("Tap to count", r.left, r.centerY(), 13f, c.dim, maxW = r.width())
}

/** The tally in marks: two between strokes, or one when space is short, and a quieter slash that climbs one mark at a time. */
private fun Scene.tallyBoard(k: Counter, r: RectF) {
    var apart = 3
    // From marks of a good size down, one more mark across at a time, until there is room for enough of them.
    val fewest = marksIn(r.width(), pitchFor(r.width(), pitch * 1.5f))
    fun pitchWhere(enough: (Float) -> Boolean): Float {
        var n = fewest
        fun at() = r.width() / (n - 1 + MARK)
        while (at() > 2.9f && !enough(at())) n++
        return at()
    }
    // Four strokes, what the slash reaches past them on both sides, and the space to the next five.
    fun across(p: Float) = (marksIn(r.width(), p) + apart) / (apart * 4 + 2 + apart)
    fun down(p: Float) = (marksIn(r.height(), p) + 2) / 10
    var p = pitchWhere { down(it) >= 1 && across(it) * down(it) * 5 >= k.n }
    if (across(p) * down(p) * 5 < k.n) apart = 2
    if (across(p) * down(p) * 5 < k.n) {
        // More than the board can hold: marks of a good size again, and the board starts over when it is full.
        apart = 3
        p = pitchWhere { down(it) >= 1 && across(it) >= 2 }
    }
    val cols = marksIn(r.width(), p)
    val rows = marksIn(r.height(), p)
    val perRow = across(p).coerceAtLeast(1)
    val lines = down(p).coerceAtLeast(1)
    val cap = perRow * lines * 5
    val shown = if (k.n == 0) 0 else (k.n - 1) % cap + 1
    val used = ((shown + perRow * 5 - 1) / (perRow * 5)).coerceAtLeast(1)
    val tall = min((rows - 2 * (used - 1)) / used, 14)
    val lit = IntArray(cols * rows)
    fun put(x: Int, y: Int, color: Int) { if (x in 0 until cols && y in 0 until rows) lit[y * cols + x] = color }
    for (i in 0 until shown) {
        val g = i / 5
        val x0 = g % perRow * (apart * 5 + 2)
        val y0 = rows - used * tall - (used - 1) * 2 + g / perRow * (tall + 2)
        val ink = if (i == shown - 1) c.pop else c.text
        if (i % 5 < 4) {
            for (y in 0 until tall) put(x0 + 2 + i % 5 * apart, y0 + y, ink)
        } else {
            // In the ink of the strokes it would grow together with them.
            val slash = if (i == shown - 1) c.pop else c.dim
            val run = apart * 4 + 2
            // Too low for the climb, so the stroke goes straight across.
            for (n in 0 until run) put(x0 + n, if (tall < run) y0 + tall / 2 else y0 + (tall + run) / 2 - 1 - n, slash)
        }
    }
    lattice(RectF(r.left, r.bottom - (rows - 1 + MARK) * p - 0.02f, r.right + 0.02f, r.bottom), p) { i, j, _, _ -> lit[j * cols + i] }
}

/** One cell: the number, with a small minus underneath when there is room. */
private fun Scene.cell(k: Counter) {
    val a = area
    val minus = h >= 84
    val named = k.title.isNotEmpty() && h >= 70 && measure(k.title, 11.5f, 600) <= a.width()
    val ns = min(fit(k.big, a.width(), 1e6f, 700), h * 0.36f)
    val dh = digitH(ns, 700)
    val block = (if (named) 17f else 0f) + dh + if (minus) 30f else 0f
    val top = cy - block / 2
    if (named) text(k.title, cx, top + 9, 11.5f, c.dim, Align.Center, 600)
    wheels(k, 1, cx, top + (if (named) 17f else 0f) + dh, ns, Align.Center)
    if (minus) round("remove", cx, top + block - 11, 11f, c.tile, c.text, k.minus)
}
