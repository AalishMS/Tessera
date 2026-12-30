package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.StepsInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.dial
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import java.text.NumberFormat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Today's steps against the goal. */
val stepsSpec = WidgetSpec(
    id = "steps", name = "Steps", category = Category.Health,
    blurb = "Today's steps against your goal, with the week or the day behind them.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ring", "Ring"), StyleSpec("number", "Number"), StyleSpec("week", "Week"), StyleSpec("day", "Today by hour")),
    options = listOf(OptionSpec.Choice("unit", "Distance in", listOf("km" to "Kilometres", "mi" to "Miles"), "km")),
    needs = setOf(Need.Steps), refresh = Refresh.Quarter,
) {
    val st = d.steps
    if (st == null) { needs("footprint", "Allow activity access", Action.Page("permissions/Steps")); return@WidgetSpec }
    val k = Walk(st, cfg.opt("unit", "km"))
    description = "${k.count} steps of ${k.goalText}. ${k.distance}"
    tapAll(Action.Edit)
    val a = box
    when {
        w < 110 && h < 150 || s < 64 -> stepsSmall(k)
        style == "week" && a.height() >= 64 && a.width() >= 90 -> stepsBars(k, week = true)
        style == "day" && a.height() >= 64 && a.width() >= 90 -> stepsBars(k, week = false)
        style == "ring" -> stepsRing(k)
        else -> stepsNumber(k)
    }
}

internal class Walk(val st: StepsInfo, unit: String) {
    private val nf = NumberFormat.getIntegerInstance()
    val goal = st.goal.coerceAtLeast(1)
    val f = (st.today.toFloat() / goal).coerceIn(0f, 1f)
    val done = st.today >= goal
    val count: String = nf.format(st.today)
    val goalText: String = nf.format(goal)
    val percent = (st.today * 100f / goal).roundToInt()
    val left: String = if (done) "Goal reached" else "${nf.format(goal - st.today)} to go"
    val distance: String = (st.today * 0.000762 * if (unit == "mi") 0.621371 else 1.0).let { "${"%.1f".format(it)} $unit" }
    fun short(n: Int): String = if (n >= 10_000) "${(n / 1000f).roundToInt()}k" else if (n >= 1000) "${"%.1f".format(n / 1000f)}k" else "$n"
}

private fun Scene.goalRing(k: Walk, x: Float, y: Float, r: Float): Float {
    val sw = (r * 0.17f).coerceIn(4.5f, 15f)
    dial(x, y, r - sw / 2, sw, k.f, tip = c.pop)
    return r - sw
}

// ---- ring --------------------------------------------------------------------------------------------------------

private fun Scene.stepsRing(k: Walk) {
    val a = box
    if (a.width() >= a.height() * 1.9f || (sideCard(a) && a.height() >= 100)) {
        val r = min(a.height() / 2, a.width() * 0.3f)
        val inner = goalRing(k, a.left + r, cy, r)
        icon(if (k.done) "check" else "footprint", a.left + r, cy, (inner * 0.95f).coerceAtMost(44f), c.text, !k.done)
        val x = a.left + r * 2 + min(22f, a.width() * 0.07f)
        val tw = a.right - x
        val roomy = a.height() >= 100
        val size = fit(k.count, tw, min(a.height() * if (roomy) 0.32f else 0.42f, 44f), 600)
        val dh = digitH(size, 600)
        if (roomy) {
            text("Steps", x, cy - dh / 2 - 12, 13.5f, c.dim, maxW = tw)
            text(k.count, x, cy + dh / 2 + 2, size, weight = 600, voice = show(size))
            val both = "${k.left}, ${k.distance}"
            val sub = if (measure(both, 12f) <= tw) both else k.left
            text(sub, x, cy + dh / 2 + 23, shrink(sub, tw, 13f), c.dim, maxW = tw)
        } else if (a.height() >= 52) {
            val top = cy - (dh + 19) / 2
            text(k.count, x, top + dh, size, weight = 600, voice = show(size))
            text("of ${k.goalText}", x, top + dh + 19, 12.5f, c.dim, maxW = tw)
        } else textMid(k.count, x, cy, size, weight = 600, voice = show(size))
        return
    }
    val foot = a.height() >= a.width() + 24
    val footH = if (foot) 24f else 0f
    val r = min(a.width(), a.height() - footH) / 2
    val y = a.top + (a.height() - footH) / 2
    val inner = goalRing(k, cx, y, r)
    val size = fit(k.count, inner * 1.56f, inner * 0.4f, 600)
    val dh = digitH(size, 600)
    val sub = inner >= 38
    val mid = y + if (sub) inner * 0.02f else 0f
    if (inner >= 34) icon(if (k.done) "check" else "footprint", cx, mid - dh / 2 - inner * 0.3f, (inner * 0.3f).coerceIn(14f, 26f), c.dim, !k.done)
    textMid(k.count, cx, mid, size, align = Align.Center, weight = 600, voice = show(size))
    if (sub) text("of ${k.goalText}", cx, mid + dh / 2 + 17, 12f, c.dim, Align.Center, maxW = inner * 1.5f)
    if (foot) text(k.distance, cx, a.bottom, 13f, c.dim, Align.Center, 600, maxW = a.width())
}

// ---- number ------------------------------------------------------------------------------------------------------

private fun Scene.stepsNumber(k: Walk) {
    val a = box
    if (a.height() < 100) {
        val bar = a.height() >= 50
        val room = a.height() - if (bar) 15f else 0f
        val far = a.width() >= 200
        val size = fit(k.count, a.width() * (if (far) 0.62f else 1f), min(room, 52f), 600)
        val dh = digitH(size, 600)
        val base = a.top + room / 2 + dh / 2
        val nw = text(k.count, a.left, base, size, weight = 600, voice = show(size))
        if (far) text(k.left, a.right, base, shrink(k.left, a.width() - nw - 12, 13f, 600), c.dim, Align.End, 600, maxW = a.width() - nw - 12)
        if (bar) goalBar(k, a, size)
        return
    }
    val hw = text("Steps", a.left, a.top + 12, 13.5f, c.dim, weight = 600)
    if (a.width() - hw >= measure(k.distance, 13f) + 12) text(k.distance, a.right, a.top + 12, 13f, c.dim, Align.End)
    val size = fit(k.count, a.width(), a.height() * if (a.width() >= 200) 0.5f else 0.55f, 600)
    val dh = digitH(size, 600)
    val wide = a.width() >= 200
    if (wide || !grainy) {
        val base = a.bottom - 22
        val note = if (wide) "${k.percent}% of ${k.goalText}" else ""
        text(k.left, a.left, base, shrink(k.left, a.width(), 13.5f, 600), c.dim, weight = 600, maxW = a.width())
        if (wide) text(note, a.right, base, 13f, c.dim, Align.End)
        val low = base - 24
        text(k.count, a.left, if (wide) (a.top + 24 + low + dh) / 2 - size * 0.05f else low, size, weight = 600, voice = show(size))
        goalBar(k, a, size)
        return
    }
    // The number, and under it the way to the goal as a board in marks that keep to its grid.
    val base = a.top + 28 + dh
    text(k.count, a.left, base, size, weight = 600, voice = show(size))
    text(k.left, a.left, base + 22, shrink(k.left, a.width(), 13.5f, 600), c.dim, weight = 600, maxW = a.width())
    board(RectF(a.left, base + 36, a.right, a.bottom), k.f, textCell(size, 600).let { if (it < 5.5f) it * 2 else it }.coerceAtLeast(pitch))
}

/** The goal as a line of marks as large as the dots of the number set at [size]. */
private fun Scene.goalBar(k: Walk, a: RectF, size: Float) {
    val th = (textCell(size, 600) * MARK).coerceIn(5f, 9f)
    meter(RectF(a.left, a.bottom - th, a.right, a.bottom), k.f, tip = c.pop)
}

// ---- week and day bars ---------------------------------------------------------------------------------------------

private fun Scene.stepsBars(k: Walk, week: Boolean) {
    val a = box
    val r: RectF
    if (a.height() < 104) {
        // A row: the count on the left, the bars beside it.
        if (a.width() < 200) { stepsNumber(k); return }
        val lw = a.width() * 0.36f
        val sub = if (week) "of ${k.goalText}" else k.distance
        val two = a.height() >= 52
        val size = fit(k.count, lw, min(a.height() * 0.5f, 34f), 600)
        val dh = digitH(size, 600)
        val top = cy - (dh + if (two) 20f else 0f) / 2
        text(k.count, a.left, top + dh, size, weight = 600, voice = show(size))
        if (two) text(sub, a.left, top + dh + 19, 12.5f, c.dim, maxW = lw)
        r = RectF(a.left + lw + 16, a.top, a.right, a.bottom)
    } else {
        val side = if (week) "of ${k.goalText}" else k.distance
        val beside = a.width() >= 200
        val size = fit(k.count, a.width() * (if (beside) 0.6f else 1f), min(a.height() * 0.2f, 40f), 600)
        val dh = digitH(size, 600)
        text(k.count, a.left, a.top + dh, size, weight = 600, voice = show(size))
        val sw = measure(k.count, size, 600, show(size))
        if (beside) text(side, a.right, a.top + dh, 13f, c.dim, Align.End)
        else if (a.height() >= 140) text(side, a.left, a.top + dh + 18, 12.5f, c.dim, maxW = a.width())
        else if (a.width() - sw > measure(side, 12.5f) + 8) text(side, a.right, a.top + dh, 12.5f, c.dim, Align.End)
        r = RectF(a.left, a.top + dh + if (!beside && a.height() >= 140) 30f else 16f, a.right, a.bottom)
    }
    val named = a.height() >= 72
    if (week) {
        val vals = k.st.week.takeLast(7).map { it.toFloat() }
        barChart(r, vals, if (named) dayLabels(vals.size, r.width()) else null, vals.size - 1, max(vals.maxOrNull() ?: 0f, k.goal * 1.05f), k.goal.toFloat())
    } else {
        val hrs = List(24) { k.st.hours.getOrElse(it) { 0 }.toFloat() }
        val labels = List(24) { i -> if (i % 6 == 0 && i > 0 && r.width() >= 110) (if (d.use24h) "%02d".format(i) else "${if (i % 12 == 0) 12 else i % 12}${if (i < 12) "am" else "pm"}") else "" }
        barChart(r, hrs, if (named) labels else null, d.now.hour, max(hrs.maxOrNull() ?: 0f, 200f))
    }
}

// ---- small ---------------------------------------------------------------------------------------------------------

private fun Scene.stepsSmall(k: Walk) {
    val a = box
    val t = if (w < 76) k.short(k.st.today) else k.count
    if (style == "number" || s < 64) {
        val roomy = s >= 64
        val r = if (roomy) a else RectF(cx - s * 0.36f, a.top, cx + s * 0.36f, a.bottom)
        val size = fit(t, r.width(), min(s * 0.3f, 26f), 600)
        val dh = digitH(size, 600)
        val block = dh + 15 + if (roomy) 30f else 0f
        val top = cy - block / 2
        if (roomy) icon("footprint", cx, top + 10, 20f, c.dim, true)
        text(t, cx, top + block - 15, size, align = Align.Center, weight = 600, voice = show(size), maxW = w - 8)
        meter(RectF(r.left, top + block - 5, r.right, top + block), k.f, tip = c.pop)
        return
    }
    val r = min(a.width(), a.height() - 22) / 2
    val inner = goalRing(k, cx, a.top + r, r)
    icon(if (k.done) "check" else "footprint", cx, a.top + r, (inner * 1.0f).coerceAtMost(24f), c.text, !k.done)
    val size = fit(t, a.width(), 12f, 600)
    text(t, cx, a.bottom, size, align = Align.Center, weight = 600, voice = show(size), maxW = a.width())
}
