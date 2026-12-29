package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.data.StepsInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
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

/** Rounded bars on a shared baseline. [hot] is the highlighted index; [mark] draws a dashed reference line. */
/** Names for the last [n] days ending today: "Thu" when a bar has room for it, else "T". */
internal fun Scene.dayLabels(n: Int, width: Float): List<String> {
    val long = width / n.coerceAtLeast(1) >= 30
    return List(n) { i -> format("EEE", d.now.minusDays((n - 1 - i).toLong())).let { if (long) it else it.take(1) } }
}

internal fun Scene.barChart(r: RectF, values: List<Float>, labels: List<String>?, hot: Int, top: Float, mark: Float? = null, tone: Int = c.accent, quiet: Int = c.soft, maxBar: Float = 26f) {
    val n = values.size
    if (n == 0 || r.width() < 10) return
    val labelH = if (labels != null) 17f else 0f
    val plot = RectF(r.left, r.top, r.right, r.bottom - labelH)
    val slot = plot.width() / n
    val bw = min(slot * 0.62f, maxBar)
    val scale = max(top, 1f)
    if (mark != null && mark <= scale) {
        val y = plot.bottom - plot.height() * (mark / scale)
        strokePath(Path().apply { var x = plot.left; while (x < plot.right) { moveTo(x, y); lineTo(min(x + 3.5f, plot.right), y); x += 8f } }, 1.3f, c.faint, round = true)
    }
    for (i in 0 until n) {
        val x = plot.left + slot * (i + 0.5f)
        val bh = plot.height() * (values[i] / scale).coerceIn(0f, 1f)
        val rad = min(bw / 2, 7f)
        val col = if (i == hot) tone else quiet
        if (values[i] <= 0f) circle(x, plot.bottom - min(bw / 2, 2f), min(bw / 2, 2f), c.track)
        else rect(RectF(x - bw / 2, plot.bottom - max(bh, min(bw, 5f)), x + bw / 2, plot.bottom), col, rad)
        labels?.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let { text(it, x, r.bottom, 11.5f, if (i == hot) c.text else c.dim, Align.Center, if (i == hot) 700 else 500) }
    }
}

private fun Scene.goalRing(k: Walk, x: Float, y: Float, r: Float): Float {
    val sw = (r * 0.17f).coerceIn(4.5f, 15f)
    ring(x, y, r - sw / 2, sw, c.track)
    if (k.f > 0.004f) arc(x, y, r - sw / 2, 0f, 360f * k.f, sw, c.accent)
    return r - sw
}

// ---- ring --------------------------------------------------------------------------------------------------------

private fun Scene.stepsRing(k: Walk) {
    val a = box
    if (a.width() >= a.height() * 1.9f || (wideCard(a) && a.height() >= 100)) {
        val r = min(a.height() / 2, a.width() * 0.3f)
        val inner = goalRing(k, a.left + r, cy, r)
        icon(if (k.done) "check" else "footprint", a.left + r, cy, (inner * 0.95f).coerceAtMost(34f), c.accent, !k.done)
        val x = a.left + r * 2 + min(22f, a.width() * 0.07f)
        val tw = a.right - x
        val roomy = a.height() >= 100
        val size = fit(k.count, tw, min(a.height() * 0.3f, 34f), 600)
        val dh = digitH(size, 600)
        if (roomy) {
            text("Steps", x, cy - dh / 2 - 12, 13.5f, c.dim, maxW = tw)
            text(k.count, x - size * 0.03f, cy + dh / 2 + 2, size, weight = 600, voice = Voice.Display)
            val both = "${k.left}, ${k.distance}"
            val sub = if (measure(both, 12f) <= tw) both else k.left
            text(sub, x, cy + dh / 2 + 23, shrink(sub, tw, 13f), c.dim, maxW = tw)
        } else if (a.height() >= 52) {
            text(k.count, x - size * 0.03f, cy + 1, size, weight = 600, voice = Voice.Display)
            text("of ${k.goalText}", x, cy + 17, 12.5f, c.dim, maxW = tw)
        } else textMid(k.count, x, cy, size, weight = 600, voice = Voice.Display)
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
    if (inner >= 34) icon(if (k.done) "check" else "footprint", cx, mid - dh / 2 - inner * 0.3f, (inner * 0.3f).coerceIn(14f, 26f), c.accent, !k.done)
    textMid(k.count, cx, mid, size, align = Align.Center, weight = 600, voice = Voice.Display)
    if (sub) text("of ${k.goalText}", cx, mid + dh / 2 + 17, 12f, c.dim, Align.Center, maxW = inner * 1.5f)
    if (foot) text(k.distance, cx, a.bottom, 13f, c.dim, Align.Center, 600, maxW = a.width())
}

// ---- number ------------------------------------------------------------------------------------------------------

private fun Scene.stepsNumber(k: Walk) {
    val a = box
    if (a.height() < 100) {
        val size = fit(k.count, a.width() * (if (a.width() >= 200) 0.5f else 1f), min(a.height() * 0.44f, 34f), 600)
        val dh = digitH(size, 600)
        val bar = a.height() >= 56
        val mid = if (bar) cy - 6 else cy
        val nw = textMid(k.count, a.left - size * 0.03f, mid, size, weight = 600, voice = Voice.Display)
        if (a.width() >= 200) textMid(k.left, a.left + nw + 12, mid + dh * 0.1f, 13.5f, c.dim, maxW = a.right - a.left - nw - 12)
        if (bar) { rect(RectF(a.left, a.bottom - 5, a.right, a.bottom), c.track, 2.5f); if (k.f > 0) rect(RectF(a.left, a.bottom - 5, (a.left + a.width() * k.f).coerceAtLeast(a.left + 5), a.bottom), c.accent, 2.5f) }
        return
    }
    icon("footprint", a.left + 8, a.top + 9, 18f, c.accent, true)
    text("Steps", a.left + 23, a.top + 13.5f, 13.5f, c.dim, weight = 600)
    if (a.width() >= 150) text(k.distance, a.right, a.top + 13.5f, 13f, c.dim, Align.End)
    val barY = a.bottom - 2.5f
    val base = barY - 14
    text(k.left, a.left, base, shrink(k.left, a.width(), 14.5f, 600), if (k.done) c.accent else c.text, weight = 600, maxW = a.width())
    if (a.width() >= 200) text("${k.percent}% of ${k.goalText}", a.right, base, 13f, c.dim, Align.End)
    val zoneBot = base - 27
    val size = fit(k.count, a.width(), min(zoneBot - a.top - 28, a.width() * 0.34f).coerceAtLeast(14f), 600)
    text(k.count, a.left - size * 0.04f, zoneBot, size, weight = 600, voice = Voice.Display)
    rect(RectF(a.left, barY - 2.5f, a.right, barY + 2.5f), c.track, 2.5f)
    if (k.f > 0) rect(RectF(a.left, barY - 2.5f, (a.left + a.width() * k.f).coerceAtLeast(a.left + 5), barY + 2.5f), c.accent, 2.5f)
}

// ---- week and day bars ---------------------------------------------------------------------------------------------

private fun Scene.stepsBars(k: Walk, week: Boolean) {
    val a = box
    val head = a.height() >= 104
    var top = a.top
    var left = a.left
    if (!head) {
        // A row: the count on the left, the bars beside it.
        if (a.width() < 200) { stepsNumber(k); return }
        val lw = a.width() * 0.34f
        val size = fit(k.count, lw, min(a.height() * 0.36f, 30f), 600)
        val two = a.height() >= 52
        if (two) {
            text(k.count, a.left - size * 0.03f, cy + 2, size, weight = 600, voice = Voice.Display)
            text(if (week) "of ${k.goalText}" else k.distance, a.left, cy + 19, 12.5f, c.dim, maxW = lw)
        } else textMid(k.count, a.left - size * 0.03f, cy, size, weight = 600, voice = Voice.Display)
        left = a.left + lw + 14
    }
    if (head) {
        val size = fit(k.count, a.width() * 0.62f, min(22f, a.height() * 0.15f), 600)
        val nw = text(k.count, a.left - size * 0.03f, a.top + digitH(size, 600), size, weight = 600, voice = Voice.Display)
        val sub = if (week) "today" else "steps"
        if (a.width() - nw > measure(sub, 13f) + 10) text(sub, a.left + nw + 7, a.top + digitH(size, 600), 13f, c.dim)
        if (a.width() >= 210) text(if (week) "Goal ${k.goalText}" else k.distance, a.right, a.top + digitH(size, 600), 13f, c.dim, Align.End)
        top = a.top + digitH(size, 600) + 16
    }
    val r = RectF(left, top, a.right, a.bottom)
    if (week) {
        val vals = k.st.week.takeLast(7).map { it.toFloat() }
        val n = vals.size
        val labels = dayLabels(n, r.width())
        barChart(r, vals, if (a.height() >= 76) labels else null, n - 1, max(vals.maxOrNull() ?: 0f, k.goal * 1.05f), k.goal.toFloat(), quiet = c.soft)
    } else {
        val hrs = k.st.hours.take(24).map { it.toFloat() }
        val labels = List(hrs.size) { i -> if (i % 6 == 0 && i > 0 && r.width() >= 110) (if (d.use24h) "%02d".format(i) else "${if (i % 12 == 0) 12 else i % 12}${if (i < 12) "am" else "pm"}") else "" }
        barChart(r, hrs, if (a.height() >= 76) labels else null, d.now.hour, max(hrs.maxOrNull() ?: 0f, 200f), quiet = c.soft, maxBar = 9f)
    }
}

// ---- small ---------------------------------------------------------------------------------------------------------

private fun Scene.stepsSmall(k: Walk) {
    val a = box
    val t = if (w < 76) k.short(k.st.today) else k.count
    if (style == "number" || s < 64) {
        val size = fit(t, w - (if (s < 64) 14f else pad * 2), min(s * 0.24f, 22f), 600)
        if (s >= 64) icon("footprint", cx, a.top + 11, 20f, c.accent, true)
        textMid(t, cx, if (s >= 64) cy + 3 else cy - 3, size, align = Align.Center, weight = 600, voice = Voice.Display)
        val by = if (s >= 64) a.bottom - 3 else cy + s * 0.26f
        val l = if (s >= 64) a.left else cx - s * 0.28f
        val r = if (s >= 64) a.right else cx + s * 0.28f
        rect(RectF(l, by - 2.2f, r, by + 2.2f), c.track, 2.2f)
        if (k.f > 0) rect(RectF(l, by - 2.2f, (l + (r - l) * k.f).coerceAtLeast(l + 4.4f), by + 2.2f), c.accent, 2.2f)
        return
    }
    val r = min(a.width(), a.height() - 22) / 2
    val inner = goalRing(k, cx, a.top + r, r)
    icon(if (k.done) "check" else "footprint", cx, a.top + r, (inner * 1.0f).coerceAtMost(24f), c.accent, !k.done)
    text(t, cx, a.bottom, fit(t, a.width(), 11.5f, 600).coerceAtMost(16f), align = Align.Center, weight = 600, voice = Voice.Display)
}
