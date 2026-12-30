package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.StepsInfo
import com.aalish.tessera.core.draw.Align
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
    blurb = "Today's steps against your goal, as a ring or with the week behind them.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ring", "Ring"), StyleSpec("week", "Week")),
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
        style == "week" && a.height() >= 50 && a.width() >= 90 -> stepsWeek(k)
        else -> stepsRing(k)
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

// ---- week --------------------------------------------------------------------------------------------------------

private fun Scene.stepsWeek(k: Walk) {
    val a = box
    val r: RectF
    if (a.height() < 104) {
        // A row: the count on the left, the bars beside it.
        val lw = a.width() * if (a.width() < 200) 0.48f else 0.36f
        val sub = "of ${k.goalText}"
        val two = a.height() >= 52
        val size = fit(k.count, lw, min(a.height() * 0.5f, 34f), 600)
        val dh = digitH(size, 600)
        val top = cy - (dh + if (two) 20f else 0f) / 2
        text(k.count, a.left, top + dh, size, weight = 600, voice = show(size))
        if (two) text(sub, a.left, top + dh + 19, 12.5f, c.dim, maxW = lw)
        r = RectF(a.left + lw + if (a.width() < 200) 12f else 16f, a.top, a.right, a.bottom)
    } else {
        val side = "of ${k.goalText}"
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
    val named = a.height() >= 72 && r.width() >= 80
    weekBars(k, r, named)
}

private fun Scene.weekBars(k: Walk, r: RectF, named: Boolean) {
    val vals = k.st.week.takeLast(7).map { it.toFloat() }
    barChart(r, vals, if (named) dayLabels(vals.size, r.width()) else null, vals.size - 1, max(vals.maxOrNull() ?: 0f, k.goal * 1.05f), k.goal.toFloat())
}

// ---- small ---------------------------------------------------------------------------------------------------------

private fun Scene.stepsSmall(k: Walk) {
    val a = box
    val t = if (w < 76) k.short(k.st.today) else k.count
    if (s < 64) {
        val r = RectF(cx - s * 0.36f, a.top, cx + s * 0.36f, a.bottom)
        val size = fit(t, r.width(), min(s * 0.3f, 26f), 600)
        val dh = digitH(size, 600)
        val foot = if (a.height() >= 58) 24f else 0f
        val top = cy - (dh + 15 - foot) / 2
        if (foot > 0) icon(if (k.done) "check" else "footprint", cx, top - 14, 18f, c.dim, !k.done)
        text(t, cx, top + dh, size, align = Align.Center, weight = 600, voice = show(size), maxW = w - 8)
        meter(RectF(r.left, top + dh + 10, r.right, top + dh + 15), k.f, tip = c.pop)
        return
    }
    if (style == "week") {
        val size = fit(k.count, a.width(), a.height() * 0.26f, 600)
        val dh = digitH(size, 600)
        text(k.count, cx, a.top + dh, size, align = Align.Center, weight = 600, voice = show(size))
        weekBars(k, RectF(a.left, a.top + dh + 9, a.right, a.bottom), named = false)
        return
    }
    val r = min(a.width(), a.height() - 22) / 2
    val inner = goalRing(k, cx, a.top + r, r)
    icon(if (k.done) "check" else "footprint", cx, a.top + r, (inner * 1.0f).coerceAtMost(24f), c.text, !k.done)
    val size = fit(t, a.width(), 12f, 600)
    text(t, cx, a.bottom, size, align = Align.Center, weight = 600, voice = show(size), maxW = a.width())
}
