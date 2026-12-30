package com.aalish.tessera.widgets.time

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.dial
import com.aalish.tessera.core.draw.drawSprite
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.skyPop
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Glasses of water today. A tap anywhere adds one; the count starts again each morning. */
val waterSpec = WidgetSpec(
    id = "water", name = "Water", category = Category.Health,
    blurb = "Count today's glasses with a tap and fill them up to your goal.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("glasses", "Glasses"), StyleSpec("ring", "Ring")),
    options = listOf(OptionSpec.Slider("goal", "Daily goal", 4, 16, 8, "glasses")),
    refresh = Refresh.Daily,
) {
    val wt = water()
    description = "Water, ${wt.n} of ${wt.goal} glasses today"
    whole(wt.plus)
    when {
        w < 100 && h < 130 -> cell(wt)
        h < 120 -> strip(wt)
        style == "ring" -> ringFace(wt)
        else -> glasses(wt)
    }
}

private class Water(val n: Int, val goal: Int, val key: String) {
    val frac get() = (n.toFloat() / goal).coerceIn(0f, 1f)
    val plus: Action get() = Action.Bump(key, 1, 0, 99)
    val minus: Action get() = Action.Bump(key, -1, 0, 99)
    val done get() = n >= goal
    val of get() = "of $goal"
}

private fun Scene.water(): Water {
    val key = "w:${d.today}"
    // A preview has no state: a day that is going well.
    return Water(if (d.sample && state.isEmpty()) 5 else stateInt(key), cfg.num("goal", 8).coerceIn(1, 30), key)
}

/** A round button with its own tap. */
private fun Scene.button(icon: String, x: Float, y: Float, r: Float, bg: Int, fg: Int, action: Action) {
    circle(x, y, r, bg)
    icon(icon, x, y, r * 1.15f, fg)
    tap(RectF(x - r - 4, y - r - 4, x + r + 4, y + r + 4), action, r + 4)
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

private val DROP = listOf("..o..", ".ooo.", "ooooo", "ooooo", ".ooo.")
private val DRIP = listOf(".o.", "ooo", "ooo")

/**
 * A tumbler drawn cell by cell, [wide] cells across: the water stands at [level], and [drop] hangs a drop in the empty
 * part. '+' is glass, '#' water and 'o' the drop.
 */
private fun pixelGlass(wide: Int, level: Float, drop: Boolean): Sprite {
    val tall = (wide * 1.2f).roundToInt()
    val inside = tall - 2
    val water = (inside * level.coerceIn(0f, 1f)).roundToInt().coerceIn(if (level > 0f) 1 else 0, inside)
    val mid = wide / 2
    return Sprite(*Array(tall) { j ->
        // Straight walls on a rounded foot: a slope would be one ugly step at this size.
        val lean = if (j == tall - 1) 1 else 0
        CharArray(wide) { i ->
            when {
                i < lean || i >= wide - lean -> '.'
                i == lean || i == wide - 1 - lean || j == tall - 1 -> '+'
                j >= tall - 1 - water -> '#'
                else -> '.'
            }
        }.also { row ->
            if (drop) {
                // A pointed top and a heavy foot; a small one when the glass is nearly full.
                val air = tall - 1 - water
                val shape = if (air >= 6) DROP else if (air >= 4) DRIP else return@also
                shape.getOrNull(j - (air - shape.size + 1) / 2)?.forEachIndexed { x, m -> if (m == 'o') row[mid - shape[0].length / 2 + x] = 'o' }
            }
        }.concatToString()
    })
}

/** A glass centred on [x], its rim at [y]: full, still empty, or the next one to drink, which a drop is falling into. */
private fun Scene.glass(x: Float, y: Float, gw: Float, gh: Float, full: Boolean, next: Boolean) {
    if (grainy) {
        val sp = pixelGlass(9, if (full) 0.8f else 0f, next && gw >= 13)
        drawSprite(sp, RectF(x - gw / 2 - 0.02f, y - 0.02f, x + gw / 2 + 0.02f, y + gh + 0.02f), c.accent, if (full) mix(c.accent, c.track, if (dotted) 0.35f else 0.5f) else c.track, skyPop(Sky.Rain), dotted)
        return
    }
    path(tumbler(x, y, gw, gh), c.track)
    if (full) {
        val e = (gw * 0.09f).coerceAtLeast(1f)
        val rim = gh * 0.2f
        // The same walls, moved in: what is left of the tumbler under the waterline.
        clipped(Path().apply { addRect(x - gw, y + rim, x + gw, y + gh, Path.Direction.CW) }) { path(tumbler(x, y + e * 0.4f, gw - e * 2, gh - e * 1.4f), c.accent) }
    } else if (next && gw >= 13) icon("water_drop", x, y + gh * 0.48f, gw * 0.5f, c.pop, true)
}

/** Columns and glass width that fill [r] best with [n] glasses. */
private fun rack(n: Int, r: RectF, most: Float): Pair<Int, Float> {
    var cols = 1
    var best = 0f
    for (k in 1..n) {
        val rows = ceil(n / k.toFloat()).toInt()
        val gw = min(r.width() / k * 0.84f, r.height() / rows * 0.86f * 0.8f)
        // Leaning towards full rows keeps the last one from holding a lone glass.
        val sc = gw * (1f - 0.35f * (k * rows - n) / k)
        if (sc > best) { best = sc; cols = k }
    }
    val rows = ceil(n / cols.toFloat()).toInt()
    return cols to min(r.width() / cols * 0.84f, r.height() / rows * 0.86f * 0.8f).coerceAtMost(most)
}

/** The rack of glasses inside [r]. Tapping one sets the count to it; tapping the last full one empties it. */
private fun Scene.glassRack(wt: Water, r: RectF, most: Float = 60f) {
    val n = wt.goal
    val (cols, fitted) = rack(n, r, most)
    val rows = ceil(n / cols.toFloat()).toInt()
    // Whole cells, so the rim of the first glass lines up with the text above it.
    val gw = if (grainy) ((fitted * u / 9).toInt().coerceAtLeast(1)) * 9 / u else fitted
    val gh = if (grainy) gw * 11 / 9 else gw / 0.84f
    val stepX = if (cols > 1) (r.width() - gw) / (cols - 1) else 0f
    val stepY = if (rows > 1) min((r.height() - gh) / (rows - 1), gh * 1.7f) else 0f
    val y0 = r.top + (r.height() - gh - stepY * (rows - 1)) / 2
    for (i in 0 until n) {
        val x = r.left + gw / 2 + stepX * (i % cols)
        val y = y0 + stepY * (i / cols)
        glass(x, y, gw, gh, i < wt.n, i == wt.n)
        tap(RectF(x - gw / 2 - 2, y - 2, x + gw / 2 + 2, y + gh + 2), Action.SetState(wt.key, if (i + 1 == wt.n) "$i" else "${i + 1}"), 8f)
    }
}

/** The count. It takes the pop colour once the goal is met, when there is no next glass to carry it. */
private fun Scene.count(wt: Water, x: Float, base: Float, size: Float, align: Align = Align.Start) =
    text("${wt.n}", x, base, size, if (wt.done) c.pop else c.text, align, 700, Voice.Display)

/** One glass for each in the goal. */
private fun Scene.glasses(wt: Water) {
    val a = area
    if (a.width() >= a.height() * 1.5f && a.width() >= 200) {
        // Wide: the count and its buttons stand beside a rack that takes the full height.
        val br = min(21f, a.height() * 0.2f)
        val side = br * 4 + 10
        val ns = fit("88", side, (a.height() - br * 2 - 36).coerceIn(22f, 56f), 700)
        val dh = digitH(ns, 700)
        count(wt, a.left, a.top + dh, ns)
        text(wt.of, a.left, a.top + dh + 20, 13.5f, c.dim, maxW = side)
        button("remove", a.left + br, a.bottom - br, br, c.tile, c.text, wt.minus)
        button("add", a.left + br * 3 + 10, a.bottom - br, br, c.accent, c.onAccent, wt.plus)
        glassRack(wt, RectF(a.left + side + 26, a.top, a.right, a.bottom))
        return
    }
    val ns = fit("88", a.width() * 0.4f, (a.height() * 0.24f).coerceIn(22f, 46f), 700)
    val dh = digitH(ns, 700)
    val nw = count(wt, a.left, a.top + dh, ns)
    val long = "${wt.of} ${plural(wt.goal, "glass", "glasses")}"
    text(if (measure(long, 13.5f) <= a.width() - nw - 8) long else wt.of, a.left + nw + 8, a.top + dh, 13.5f, c.dim)
    glassRack(wt, RectF(a.left, a.top + dh + 16, a.right, a.bottom))
}

/** A ring to the goal with the count inside, and the two buttons under it. */
private fun Scene.ringFace(wt: Water) {
    val a = area
    val side = w >= h * 1.25f && a.width() >= 210
    val br = if (s >= 190) 20f else 18f
    val dia = if (side) min(a.height(), a.width() - 128) else min(a.width(), a.height() - br * 2 - 10)
    val x = if (side) a.left + dia / 2 else cx
    val top = if (side) cy - dia / 2 else a.top + (a.height() - dia - br * 2 - 10) / 2
    val y = top + dia / 2
    val sw = (dia * 0.085f).coerceIn(5f, 16f)
    dial(x, y, dia / 2 - sw / 2, sw, wt.frac, tip = c.pop)
    val under = dia >= 80
    val ns = fit("88", dia * 0.52f, dia * 0.34f, 700)
    val dh = digitH(ns, 700)
    val mid = if (under) y - 8 else y
    text("${wt.n}", x, mid + dh / 2, ns, c.text, Align.Center, 700, Voice.Display)
    if (under) text(wt.of, x, mid + dh / 2 + 18, 12.5f, c.dim, Align.Center)
    if (side) {
        val tx = a.left + dia + min(28f, a.width() * 0.08f)
        val left = wt.goal - wt.n
        val big = br + 4
        val ts = fit("Water", a.right - tx, 18f, 600)
        val hh = digitH(ts, 600)
        val t0 = cy - (hh + 20 + 20 + big * 2) / 2
        text("Water", tx, t0 + hh, ts, c.text, weight = 600, voice = Voice.Display)
        text(if (left > 0) "$left more to go" else "Goal reached", tx, t0 + hh + 20, 13f, c.dim, maxW = a.right - tx)
        button("remove", tx + big, t0 + hh + 40 + big, big, c.tile, c.text, wt.minus)
        button("add", tx + big * 3 + 10, t0 + hh + 40 + big, big, c.accent, c.onAccent, wt.plus)
    } else {
        val by = top + dia + 10 + br
        val spread = min(dia / 2 - br, br + 26f)
        button("remove", cx - spread, by, br, c.tile, c.text, wt.minus)
        button("add", cx + spread, by, br, c.accent, c.onAccent, wt.plus)
    }
}

private fun Scene.strip(wt: Water) {
    val a = area
    val br = min(a.height() / 2, if (a.width() < 140) 18f else 21f)
    button("add", a.right - br, cy, br, c.accent, c.onAccent, wt.plus)
    var right = a.right - br * 2 - if (a.width() < 140) 8 else 16
    if (w >= 220) {
        button("remove", a.right - br * 3 - 8, cy, br, c.tile, c.text, wt.minus)
        right -= br * 2 + 8
    }
    val racked = style != "ring"
    if (racked && w >= 300 && a.height() >= 50) {
        // The count, then the glasses in the rest of the row.
        val ns = fit("88", (right - a.left) * 0.3f, a.height() * 0.5f, 700)
        val dh = digitH(ns, 700)
        val top = cy - (dh + 18) / 2
        val nw = count(wt, a.left, top + dh, ns)
        val tw = text(wt.of, a.left, top + dh + 18, 12.5f, c.dim)
        glassRack(wt, RectF(a.left + max(nw, tw) + 18, a.top + 3, right, a.bottom - 3), 34f)
        return
    }
    if (racked && a.height() >= 40) {
        // One glass that stands for the day, and the count beside it.
        val tight = a.width() < 140
        // The count always gets its place; the glass takes what is left.
        val gh = minOf(a.height() - 4, if (tight && a.width() >= 115) 44f else 56f, (right - a.left - 9 - 27) / 0.84f)
        val gw = gh * 0.84f
        oneGlass(wt, RectF(a.left, cy - gh / 2, a.left + gw, cy + gh / 2))
        val tx = a.left + gw + if (tight) 9 else 14
        val ns = fit("88", right - tx, a.height() * 0.42f, 700)
        val dh = digitH(ns, 700)
        val top = cy - (dh + 18) / 2
        count(wt, tx, top + dh, ns)
        text(wt.of, tx, top + dh + 18, 12.5f, c.dim, maxW = right - tx)
        return
    }
    val low = 6f
    val ns = fit("88", (right - a.left) * 0.5f, min(a.height() - low - 10, 40f), 700)
    val dh = digitH(ns, 700)
    val top = cy - (dh + 11 + low) / 2
    val nw = count(wt, a.left, top + dh, ns)
    if (right - a.left - nw - 7 >= measure(wt.of, 12.5f)) text(wt.of, a.left + nw + 7, top + dh, 12.5f, c.dim)
    val r = RectF(a.left, top + dh + 11, right, top + dh + 11 + low)
    meter(r, wt.frac, tip = if (wt.done && racked) null else c.pop)
}

/** A single glass in the middle of [r], as full as the day is. */
private fun Scene.oneGlass(wt: Water, r: RectF) {
    if (grainy) { drawSprite(pixelGlass(11, wt.frac * 0.9f, !wt.done), r, c.accent, mix(c.accent, c.track, 0.5f), skyPop(Sky.Rain), dotted); return }
    val gh = r.height()
    val gw = min(gh * 0.84f, r.width())
    val x = r.centerX()
    path(tumbler(x, r.top, gw, gh), c.track)
    if (wt.n > 0) clipped(Path().apply { addRect(r.left, r.bottom - gh * 0.9f * wt.frac, r.right, r.bottom, Path.Direction.CW) }) { path(tumbler(x, r.top + 1.5f, gw - 6, gh - 4.5f), c.accent) }
}

/** One cell: a single glass that fills up over the day, or the count over a bar. */
private fun Scene.cell(wt: Water) {
    val a = area
    if (style == "ring" && s >= 50) {
        val r = min(a.width(), a.height()) / 2
        val sw = (r * 0.17f).coerceIn(4f, 8f)
        dial(cx, cy, r - sw / 2, sw, wt.frac, tip = c.pop)
        val ns = fit("88", r * 1.05f, r * 0.7f, 700)
        text("${wt.n}", cx, cy + digitH(ns, 700) / 2, ns, c.text, Align.Center, 700, Voice.Display)
        return
    }
    val worded = a.height() >= 58
    val ns = if (worded) fit("88", a.width() * 0.5f, a.height() * 0.24f, 700) else 0f
    val dh = if (worded) digitH(ns, 700) else 0f
    val room = RectF(a.left, a.top, a.right, a.bottom - if (worded) dh + 8 else 0f)
    oneGlass(wt, room)
    if (worded) {
        val nw = measure("${wt.n}", ns, 700, Voice.Display)
        val of = "/${wt.goal}"
        val tw = measure(of, 12f, 600)
        count(wt, cx - (nw + tw + 3) / 2, a.bottom, ns)
        text(of, cx - (nw + tw + 3) / 2 + nw + 3, a.bottom, 12f, c.dim, weight = 600)
    }
}
