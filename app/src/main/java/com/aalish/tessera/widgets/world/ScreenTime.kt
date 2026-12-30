package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.AppUse
import com.aalish.tessera.core.data.ScreenTimeInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Time on the phone today, against your own average. */
val screenTimeSpec = WidgetSpec(
    id = "screen_time", name = "Screen time", category = Category.Health,
    blurb = "Today's screen time against your average, or the apps behind it.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("today", "Today"), StyleSpec("apps", "Top apps")),
    needs = setOf(Need.ScreenTime), refresh = Refresh.Quarter,
) {
    val st = d.screenTime
    if (st == null) { needs("hourglass_top", "Allow usage access", Action.Page("permissions/ScreenTime")); return@WidgetSpec }
    val k = Usage(st)
    description = "Screen time ${span(st.today)} today. ${k.deltaText}"
    tapAll(Action.App("com.google.android.apps.wellbeing"))
    val a = box
    when {
        w < 110 || s < 64 || a.height() < 44 -> usageSmall(k)
        a.height() < 100 -> usageRow(k)
        style == "apps" && st.top.isNotEmpty() -> usageApps(k)
        else -> usageToday(k)
    }
}

internal class Usage(val st: ScreenTimeInfo) {
    /** Average of the days before today, so today is compared with what is normal. */
    val average: Int = st.week.dropLast(1).ifEmpty { st.week }.let { if (it.isEmpty()) st.today else it.average().roundToInt() }
    val delta = st.today - average
    val deltaText: String = when {
        abs(delta) < 3 -> "Right on average"
        delta < 0 -> "${span(-delta)} below average"
        else -> "${span(delta)} above average"
    }
    val deltaShort: String = when { abs(delta) < 3 -> "On average"; delta < 0 -> "${span(-delta)} less"; else -> "${span(delta)} more" }
}

/** "3h 14m" with the letters set smaller than the digits. [x] is the left edge, or the centre when [center]. Returns the width. */
internal fun Scene.hm(mins: Int, x: Float, base: Float, size: Float, color: Int = c.text, unitColor: Int = c.dim, center: Boolean = false, weight: Int = 600): Float {
    val parts = if (mins >= 60) listOf("${mins / 60}" to "h", "${mins % 60}" to "m") else listOf("$mins" to "m")
    val us = (size * 0.5f).coerceAtLeast(11f)
    val gap = size * 0.16f
    val pad = size * 0.04f
    val total = parts.sumOf { (n, u) -> (measure(n, size, weight, show(size)) + pad + measure(u, us, 600)).toDouble() }.toFloat() + gap * (parts.size - 1)
    var l = if (center) x - total / 2 else x
    for ((n, u) in parts) {
        l += text(n, l, base, size, color, weight = weight, voice = show(size)) + pad
        l += text(u, l, base, us, unitColor, weight = 600) + gap
    }
    return total
}

internal fun Scene.fitHm(mins: Int, maxW: Float, maxH: Float): Float {
    var size = fit("8", maxW, maxH, 600)
    repeat(4) {
        val parts = if (mins >= 60) listOf("${mins / 60}" to "h", "${mins % 60}" to "m") else listOf("$mins" to "m")
        val us = (size * 0.5f).coerceAtLeast(11f)
        val total = parts.sumOf { (n, u) -> (measure(n, size, 600, show(size)) + size * 0.04f + measure(u, us, 600)).toDouble() }.toFloat() + size * 0.16f * (parts.size - 1)
        if (total > maxW) size *= maxW / total
    }
    return size
}

/** Better or worse has a colour in the smooth look. Dots and pixels keep theirs for today's bar. */
private fun Scene.deltaInk(k: Usage) = if (grainy || abs(k.delta) < 3) c.dim else status(if (k.delta < 0) c.good else c.warn, c.text)

private fun Scene.deltaLine(k: Usage, x: Float, base: Float, maxW: Float, short: Boolean = false, end: Boolean = false) {
    val col = deltaInk(k)
    // The hand-made arrow fills its square, so it needs more air than the font's.
    val lead = if (grainy) 24f else 19f
    val t = if (short || measure(k.deltaText, 13f, 600) + lead + 1 > maxW) k.deltaShort else k.deltaText
    val tw = measure(t, 13f, 600)
    val l = if (end) x - tw - lead else x
    icon(if (k.delta <= 0) "trending_down" else "trending_up", l + 8, base - 4.5f, 16f, col)
    text(t, l + lead, base, 13f, col, weight = 600, maxW = maxW - lead)
}

private fun Scene.weekChart(k: Usage, r: RectF, labels: Boolean) {
    val vals = k.st.week.takeLast(7).map { it.toFloat() }
    val n = vals.size
    barChart(r, vals, if (labels) dayLabels(n, r.width()) else null, n - 1, max(vals.maxOrNull() ?: 1f, k.average * 1.1f), k.average.toFloat())
}

internal fun Scene.appIcon(app: AppUse, x: Float, y: Float, size: Float, tint: Int = c.soft, onTint: Int = c.onSoft) {
    val ic = app.icon
    if (ic != null) {
        val n = canvas.save()
        canvas.translate(x - size / 2, y - size / 2)
        canvas.scale(size / 96f, size / 96f)
        ic.setBounds(0, 0, 96, 96)
        ic.draw(canvas)
        canvas.restoreToCount(n)
    } else {
        tile(RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), tint, size * 0.32f)
        textMid(app.label.take(1).uppercase(), x, y, size * 0.52f, onTint, Align.Center, 700)
    }
}

// ---- today ---------------------------------------------------------------------------------------------------------

private fun Scene.usageToday(k: Usage) {
    val a = box
    val side = a.width() >= 200 && a.width() > a.height() * 1.15f
    text("Screen time", a.left, a.top + 12, 13.5f, c.dim, weight = 600)
    if (side) {
        val lw = a.width() * 0.54f
        val size = fitHm(k.st.today, lw, min(a.height() * 0.28f, 44f))
        val dh = digitH(size, 600)
        val base = a.top + 26 + (a.bottom - 28 - a.top - 26 - dh) / 2 + dh
        hm(k.st.today, a.left, base, size)
        deltaLine(k, a.left, a.bottom, lw)
        weekChart(k, RectF(a.left + lw + 14, a.top + 4, a.right, a.bottom), true)
        return
    }
    val chart = a.height() >= 150
    val chartH = if (chart) min(a.height() * 0.36f, 74f) else 0f
    val bottom = a.bottom - if (chart) chartH + 14 else 0f
    deltaLine(k, a.left, bottom, a.width())
    val size = fitHm(k.st.today, a.width(), min(bottom - 22 - a.top - 26, a.width() * 0.3f).coerceAtLeast(14f))
    hm(k.st.today, a.left, bottom - 24, size)
    if (chart) weekChart(k, RectF(a.left, a.bottom - chartH, a.right, a.bottom), true)
}

// ---- top apps -------------------------------------------------------------------------------------------------------

private fun Scene.usageApps(k: Usage) {
    val a = box
    val head = a.height() >= 120
    var top = a.top
    if (head) {
        val nw = hm(k.st.today, a.left, a.top + 16, 22f)
        if (a.width() - nw > 60) text("today", a.left + nw + 7, a.top + 16, 13f, c.dim)
        if (a.width() >= 200) deltaLine(k, a.right, a.top + 16, a.width() - nw - 60, short = true, end = true)
        top += 30
    }
    val n = min(k.st.top.size, ((a.bottom - top) / 29f).toInt()).coerceAtLeast(1)
    val rh = min((a.bottom - top) / n, 40f)
    val y0 = top + ((a.bottom - top) - rh * n) / 2
    // Each bar is the app's share of today, so the first one says something too.
    val all = max(k.st.today, k.st.top.maxOf { it.minutes }).coerceAtLeast(1)
    val isz = min(rh * 0.74f, 26f)
    // Narrow: there is room for the icon or the name, not both. Real icons say more than a clipped name.
    val narrow = a.width() < 128
    val drawn = k.st.top.take(n).all { it.icon != null }
    k.st.top.take(n).forEachIndexed { i, app ->
        val y = y0 + rh * (i + 0.5f)
        val iconOn = !narrow || drawn
        if (iconOn) appIcon(app, a.left + isz / 2, y, isz)
        val x = if (iconOn) a.left + isz + 10 else a.left
        val tw = text(span(app.minutes), a.right, y - 1.5f, 12.5f, if (narrow && drawn) c.text else c.dim, Align.End, 600)
        if (!narrow || !drawn) text(app.label, x, y - 1.5f, 13.5f, c.text, weight = 500, maxW = a.right - x - tw - 8)
        val by = y + 7.5f
        meter(RectF(x, by - 2.2f, a.right, by + 2.2f), app.minutes / all.toFloat(), tip = if (i == 0) c.pop else null)
    }
}

// ---- row and tiny ---------------------------------------------------------------------------------------------------

/** Today as a share of an ordinary day. */
private fun Scene.shareBar(k: Usage, l: Float, r: Float, bottom: Float) =
    meter(RectF(l, bottom - 5f, r, bottom), if (k.average > 0) k.st.today / k.average.toFloat() else 0f, tip = c.pop)

private fun Scene.usageRow(k: Usage) {
    val a = box
    val roomy = a.width() >= 220
    val lw = if (roomy) a.width() * 0.46f else a.width()
    val two = a.height() >= 56
    val bar = !roomy && a.height() >= 66
    val size = fitHm(k.st.today, lw, min(a.height() * (if (bar) 0.42f else 0.48f), 38f))
    val dh = digitH(size, 600)
    if (style == "apps" && roomy && k.st.top.isNotEmpty()) {
        hm(k.st.today, a.left, cy + dh / 2, size)
        val apps = k.st.top.take(((a.width() - lw) / 40f).toInt().coerceIn(1, 4))
        val isz = min(a.height() * 0.46f, 30f)
        apps.forEachIndexed { i, app ->
            val x = a.right - (apps.size - 1 - i) * (isz + 12) - isz / 2
            appIcon(app, x, cy - if (two) 7f else 0f, isz)
            if (two) text(span(app.minutes), x, cy + isz / 2 + 9, 11.5f, if (i == 0) c.pop else c.dim, Align.Center, if (i == 0) 600 else 500)
        }
        return
    }
    val block = dh + (if (two) 20f else 0f) + if (bar) 15f else 0f
    val top = cy - block / 2
    hm(k.st.today, a.left, top + dh, size)
    val first = k.st.top.firstOrNull()
    if (two && style == "apps" && first != null) "${first.label} ${span(first.minutes)}".let { text(it, a.left, top + dh + 19, shrink(it, lw, 13f, 600), c.dim, weight = 600, maxW = lw) }
    else if (two) deltaLine(k, a.left, top + dh + 19, lw, short = !roomy)
    if (bar) shareBar(k, a.left, a.right, top + block)
    if (roomy) weekChart(k, RectF(a.left + lw + 14, a.top, a.right, a.bottom), a.height() >= 66)
}

private fun Scene.usageSmall(k: Usage) {
    val a = box
    val iconOn = a.height() >= 62
    val bar = a.height() >= 44
    val size = fitHm(k.st.today, a.width(), min(a.height() * 0.4f, 30f))
    val dh = digitH(size, 600)
    val block = dh + (if (iconOn) 29f else 0f) + if (bar) 15f else 0f
    val top = cy - block / 2
    if (iconOn) icon("hourglass_top", cx, top + 10, 20f, c.dim, true)
    hm(k.st.today, cx, top + (if (iconOn) 29f else 0f) + dh, size, center = true)
    if (bar) shareBar(k, a.left, a.right, top + block)
}
