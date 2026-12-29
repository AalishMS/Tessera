package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Glasses of water today. A tap anywhere adds one; the count starts again each morning. */
val waterSpec = WidgetSpec(
    id = "water", name = "Water", category = Category.Health,
    blurb = "Count today's glasses with a tap and watch the level rise towards your goal.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("wave", "Wave"), StyleSpec("glasses", "Glasses"), StyleSpec("ring", "Ring")),
    options = listOf(OptionSpec.Slider("goal", "Daily goal", 4, 16, 8, "glasses")),
    refresh = Refresh.Daily,
) {
    val wt = water()
    description = "Water, ${wt.n} of ${wt.goal} glasses today"
    whole(wt.plus)
    when {
        w < 100 && h < 130 -> cell(wt)
        h < 120 -> strip(wt)
        style == "glasses" -> glasses(wt)
        style == "ring" -> ringFace(wt)
        else -> wave(wt)
    }
}

private class Water(val n: Int, val goal: Int, val key: String) {
    val frac get() = (n.toFloat() / goal).coerceIn(0f, 1f)
    val plus: Action get() = Action.Bump(key, 1, 0, 99)
    val minus: Action get() = Action.Bump(key, -1, 0, 99)
    val of get() = "of $goal"
}

private fun Scene.water(): Water {
    val key = "w:${d.today}"
    // A preview has no state: a day that is going well.
    return Water(if (d.sample && state.isEmpty()) 5 else stateInt(key), cfg.num("goal", 8).coerceIn(1, 30), key)
}

/** A round button with its own tap. [fg] and [bg] let it be drawn above and below the waterline. */
private fun Scene.button(icon: String, x: Float, y: Float, r: Float, bg: Int, fg: Int, action: Action) {
    circle(x, y, r, bg)
    icon(icon, x, y, r * 1.15f, fg)
    tap(RectF(x - r - 4, y - r - 4, x + r + 4, y + r + 4), action, r + 4)
}

/** The tile as a glass: the water stands at today's share of the goal, and everything is redrawn in its colour below the surface. */
private fun Scene.wave(wt: Water) {
    val a = area
    val amp = (s * 0.022f).coerceIn(2.5f, 5f)
    val level = if (wt.n <= 0) h + amp * 3 else h - h * (0.1f + 0.84f * wt.frac)
    fun surface(phase: Float, lift: Float, len: Float) = Path().apply {
        moveTo(0f, h)
        var x = 0f
        while (x <= w + 3) {
            lineTo(x, level - lift + amp * sin(2 * PI * x / len + phase).toFloat())
            x += 3f
        }
        lineTo(w, h)
        close()
    }
    val body = surface(0.6f, 0f, max(w / 1.6f, 90f))
    clipped(panelPath()) {
        path(surface(2.9f, amp * 1.5f, max(w / 1.25f, 110f)), c.accent.alpha(0.34f))
        path(body, c.accent)
    }
    val br = min(if (s >= 190) 19f else 16.5f, (a.width() - 6) / 4)
    val named = a.height() >= 130
    val big = "${wt.n}"
    val room = a.height() - (if (named) 24f else 0f) - br * 2 - 16
    val ns = fit(big, a.width() * 0.5f, room * 0.78f, 700)
    val dh = digitH(ns, 700)
    val mid = a.top + (if (named) 24f else 0f) + (a.bottom - br * 2 - 8 - a.top - (if (named) 24f else 0f)) / 2
    fun content(on: Int, quiet: Int, bg: Int) {
        if (named) {
            icon("water_drop", a.left + 8, a.top + 9, 18f, on, true)
            textMid("Water", a.left + 21, a.top + 9, 14f, on, weight = 600)
        }
        val nw = text(big, a.left - ns * 0.04f, mid + dh / 2, ns, on, Align.Start, 700, Voice.Display)
        val label = "${wt.of} ${plural(wt.goal, "glass", "glasses")}"
        text(if (measure(label, 13f) <= a.width() - nw - 8) label else wt.of, a.left + nw + 7, mid + dh / 2, 13f, quiet)
        circle(a.left + br, a.bottom - br, br, bg)
        icon("remove", a.left + br, a.bottom - br, br * 1.15f, on)
        circle(a.right - br, a.bottom - br, br, bg)
        icon("add", a.right - br, a.bottom - br, br * 1.15f, on)
    }
    val reach = min(4f, (a.width() - br * 4) / 2)
    tap(RectF(a.left - 4, a.bottom - br * 2 - 4, a.left + br * 2 + reach, a.bottom + 4), wt.minus, br + 4)
    tap(RectF(a.right - br * 2 - reach, a.bottom - br * 2 - 4, a.right + 4, a.bottom + 4), wt.plus, br + 4)
    val n = canvas.save()
    canvas.clipOutPath(body)
    content(c.text, c.dim, c.tile)
    canvas.restoreToCount(n)
    clipped(body) { content(c.onAccent, c.onAccent.alpha(0.8f), c.onAccent.alpha(0.16f)) }
}

/** A tumbler: wider at the rim, with soft corners. */
private fun tumbler(x: Float, top: Float, wd: Float, ht: Float) = Path().apply {
    val foot = wd * 0.7f
    val r = min(wd, ht) * 0.16f
    val l0 = x - wd / 2; val r0 = x + wd / 2; val l1 = x - foot / 2; val r1 = x + foot / 2
    val bottom = top + ht
    moveTo(l0 + r, top)
    lineTo(r0 - r, top)
    quadTo(r0, top, r0 - (r0 - r1) * r / ht, top + r)
    lineTo(r1 + (r0 - r1) * r / ht, bottom - r)
    quadTo(r1, bottom, r1 - r, bottom)
    lineTo(l1 + r, bottom)
    quadTo(l1, bottom, l1 - (l1 - l0) * r / ht, bottom - r)
    lineTo(l0 + (l1 - l0) * r / ht, top + r)
    quadTo(l0, top, l0 + r, top)
    close()
}

/** One glass for each in the goal. Tapping a glass sets the count to it; tapping the last full one empties it. */
private fun Scene.glasses(wt: Water) {
    val a = area
    val ns = (s * 0.17f).coerceIn(24f, 40f)
    val dh = digitH(ns, 700)
    val nw = text("${wt.n}", a.left - ns * 0.04f, a.top + dh, ns, c.text, Align.Start, 700, Voice.Display)
    text(wt.of, a.left + nw + 6, a.top + dh, 13.5f, c.dim)
    if (a.width() >= 110) icon("water_drop", a.right - 9, a.top + dh / 2, 19f, c.accent, true)
    val r = RectF(a.left, a.top + dh + 14, a.right, a.bottom)
    val n = wt.goal
    var cols = 1
    var best = 0f
    for (k in 1..n) {
        val rows = ceil(n / k.toFloat()).toInt()
        val gw = min(r.width() / k * 0.78f, r.height() / rows * 0.84f * 0.8f)
        // Leaning towards full rows keeps the last one from holding a lone glass.
        val sc = gw * (1f - 0.1f * (k * rows - n) / k)
        if (sc > best) { best = sc; cols = k }
    }
    val rows = ceil(n / cols.toFloat()).toInt()
    val gw = min(r.width() / cols * 0.78f, r.height() / rows * 0.84f * 0.8f).coerceAtMost(46f)
    val gh = gw / 0.8f
    val stepX = if (cols > 1) min((r.width() - gw) / (cols - 1), gw * 2.6f) else 0f
    val stepY = if (rows > 1) min((r.height() - gh) / (rows - 1), gh * 1.4f) else 0f
    val x0 = r.left + gw / 2
    val y0 = r.top + (r.height() - gh - stepY * (rows - 1)) / 2
    for (i in 0 until n) {
        val x = x0 + stepX * (i % cols)
        val y = y0 + stepY * (i / cols)
        path(tumbler(x, y, gw, gh), if (i < wt.n) c.accent else c.track)
        tap(RectF(x - gw / 2 - 2, y - 2, x + gw / 2 + 2, y + gh + 2), Action.SetState(wt.key, if (i + 1 == wt.n) "$i" else "${i + 1}"), 8f)
    }
}

/** A ring to the goal with the count inside, and the two buttons under it. */
private fun Scene.ringFace(wt: Water) {
    val a = area
    val side = w >= h * 1.25f && a.width() - a.height() - 20 >= 110
    val br = if (s >= 190) 19f else 16.5f
    val dia = if (side) a.height() else min(a.width(), a.height() - br * 2 - 10)
    val x = if (side) a.left + dia / 2 else cx
    val top = if (side) a.top else cy - (dia + br * 2 + 10) / 2
    val y = top + dia / 2
    val sw = (dia * 0.095f).coerceIn(5f, 14f)
    ring(x, y, dia / 2 - sw / 2, sw, c.track)
    if (wt.n > 0) arc(x, y, dia / 2 - sw / 2, 0f, 360f * wt.frac, sw, c.accent)
    val under = dia >= 80
    val ns = fit("${wt.n}", dia * 0.46f, dia * 0.3f, 700)
    val dh = digitH(ns, 700)
    val mid = if (under) y - 7 else y
    textMid("${wt.n}", x, mid, ns, c.text, Align.Center, 700, Voice.Display)
    if (under) text(wt.of, x, mid + dh / 2 + 17, 12.5f, c.dim, Align.Center)
    if (side) {
        val tx = a.left + dia + 20
        val t0 = cy - (13 + 20 + 18 + br * 2) / 2
        icon("water_drop", tx + 8, t0 + 7, 18f, c.accent, true)
        text("Water", tx + 21, t0 + 13, 17f, c.text, weight = 600)
        val left = wt.goal - wt.n
        text(if (left > 0) "$left more to go" else "Goal reached", tx, t0 + 33, 12.5f, c.dim, maxW = a.right - tx)
        button("remove", tx + br, t0 + 51 + br, br, c.tile, c.text, wt.minus)
        button("add", tx + br * 3 + 10, t0 + 51 + br, br, c.accent, c.onAccent, wt.plus)
    } else {
        val by = top + dia + 10 + br
        val spread = min(dia / 2 - br, br + 26f)
        button("remove", cx - spread, by, br, c.tile, c.text, wt.minus)
        button("add", cx + spread, by, br, c.accent, c.onAccent, wt.plus)
    }
}

private fun Scene.strip(wt: Water) {
    val a = area
    val br = min(a.height() / 2, 21f)
    button("add", a.right - br, cy, br, c.accent, c.onAccent, wt.plus)
    var right = a.right - br * 2 - 12
    if (w >= 220) {
        button("remove", right - br, cy, br, c.tile, c.text, wt.minus)
        right -= br * 2 + 12
    }
    val ns = min(fit("88", (right - a.left) * 0.5f, 1e6f, 700), a.height() * 0.6f)
    val dh = digitH(ns, 700)
    val lineH = 5f
    val top = cy - (dh + 10 + lineH) / 2
    val nw = text("${wt.n}", a.left - ns * 0.04f, top + dh, ns, c.text, Align.Start, 700, Voice.Display)
    if (right - a.left - nw - 7 >= measure(wt.of, 12.5f)) text(wt.of, a.left + nw + 6, top + dh, 12.5f, c.dim)
    val bw = min(right - a.left, 150f)
    if (style == "glasses" && bw / wt.goal >= 7) {
        // The goal as a row of small glasses.
        val gw = min(bw / wt.goal * 0.74f, 9f)
        for (i in 0 until wt.goal) path(tumbler(a.left + gw / 2 + (bw - gw) / (wt.goal - 1).coerceAtLeast(1) * i, top + dh + 8, gw, 9f), if (i < wt.n) c.accent else c.track)
    } else {
        rect(RectF(a.left, top + dh + 10, a.left + bw, top + dh + 10 + lineH), c.track, lineH / 2)
        if (wt.n > 0) rect(RectF(a.left, top + dh + 10, a.left + max(lineH, bw * wt.frac), top + dh + 10 + lineH), c.accent, lineH / 2)
    }
}

private fun Scene.cell(wt: Water) {
    val a = area
    val ns = min(fit("88", a.width() * 0.8f, 1e6f, 700), h * 0.34f)
    val dh = digitH(ns, 700)
    val drop = h >= 84
    val gh = if (h >= 64) 5f else 0f
    val block = (if (drop) 22f else 0f) + dh + if (gh > 0) 10 + gh else 0f
    val top = cy - block / 2
    if (drop) icon("water_drop", cx, top + 8, 18f, c.accent, true)
    text("${wt.n}", cx, top + (if (drop) 22f else 0f) + dh, ns, c.text, Align.Center, 700, Voice.Display)
    if (gh > 0) {
        rect(RectF(a.left, top + block - gh, a.right, top + block), c.track, gh / 2)
        if (wt.n > 0) rect(RectF(a.left, top + block - gh, a.left + max(gh, a.width() * wt.frac), top + block), c.accent, gh / 2)
    }
}
