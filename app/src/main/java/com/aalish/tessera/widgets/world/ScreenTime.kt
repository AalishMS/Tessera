package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.AppUse
import com.aalish.tessera.core.data.ScreenTimeInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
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
    blurb = "Today's screen time against your average, the week, and the apps behind it.",
    cols = 3, rows = 2,
    styles = listOf(StyleSpec("today", "Today"), StyleSpec("apps", "Top apps"), StyleSpec("week", "Week")),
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
        style == "week" -> usageWeek(k)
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

internal fun Scene.hmWidth(mins: Int, size: Float, weight: Int = 600): Float {
    val parts = if (mins >= 60) listOf("${mins / 60}" to "h", "${mins % 60}" to "m") else listOf("$mins" to "m")
    val us = (size * 0.5f).coerceAtLeast(11f)
    return parts.sumOf { (n, u) -> (measure(n, size, weight, show(size)) + size * 0.04f + measure(u, us, 600)).toDouble() }.toFloat() + size * 0.16f * (parts.size - 1)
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

private fun Scene.deltaLine(k: Usage, x: Float, base: Float, maxW: Float, short: Boolean = false, end: Boolean = false) {
    val col = if (abs(k.delta) < 3) c.dim else status(if (k.delta < 0) c.good else c.warn, c.text)
    val t = if (short || measure(k.deltaText, 13f, 600) + 20 > maxW) k.deltaShort else k.deltaText
    val tw = measure(t, 13f, 600)
    val l = if (end) x - tw - 19 else x
    icon(if (k.delta <= 0) "trending_down" else "trending_up", l + 8, base - 4.5f, 16f, col)
    text(t, l + 19, base, 13f, col, weight = 600, maxW = maxW - 19)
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
        rect(RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), tint, size * 0.32f)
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
        hm(k.st.today, a.left - size * 0.03f, base, size)
        deltaLine(k, a.left, a.bottom, lw)
        weekChart(k, RectF(a.left + lw + 14, a.top + 4, a.right, a.bottom), true)
        return
    }
    val chart = a.height() >= 150
    val chartH = if (chart) min(a.height() * 0.36f, 74f) else 0f
    val bottom = a.bottom - if (chart) chartH + 14 else 0f
    deltaLine(k, a.left, bottom, a.width())
    val size = fitHm(k.st.today, a.width(), min(bottom - 22 - a.top - 26, a.width() * 0.3f).coerceAtLeast(14f))
    hm(k.st.today, a.left - size * 0.03f, bottom - 24, size)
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
    val most = max(k.st.top.maxOf { it.minutes }, 1)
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
        rect(RectF(x, by - 2f, a.right, by + 2f), c.track, 2f)
        rect(RectF(x, by - 2f, x + (a.right - x) * app.minutes / most, by + 2f), if (i == 0) c.accent else c.accent2, 2f)
    }
}

// ---- week -----------------------------------------------------------------------------------------------------------

private fun Scene.usageWeek(k: Usage) {
    val a = box
    val roomy = a.width() >= 200
    text(if (roomy) "Daily average" else "Average", a.left, a.top + 12, 13.5f, c.dim, weight = 600)
    val size = min(fitHm(k.average, a.width() * (if (roomy) 0.5f else 1f), 19f), 26f)
    hm(k.average, a.left - size * 0.03f, a.top + 22 + digitH(size, 600), size)
    if (roomy) {
        text("Today", a.right, a.top + 12, 13.5f, c.dim, Align.End, 600)
        val tw = fitHm(k.st.today, a.width() * 0.4f, 19f).coerceAtMost(26f)
        hm(k.st.today, a.right - hmWidth(k.st.today, tw), a.top + 22 + digitH(tw, 600), tw, c.accent, c.accent)
    }
    weekChart(k, RectF(a.left, a.top + 34 + digitH(size, 600), a.right, a.bottom), true)
}

// ---- row and tiny ---------------------------------------------------------------------------------------------------

private fun Scene.usageRow(k: Usage) {
    val a = box
    val roomy = a.width() >= 220
    val lw = if (roomy) a.width() * 0.46f else a.width()
    val two = a.height() >= 56
    val size = fitHm(k.st.today, lw, min(a.height() * 0.4f, 30f))
    val dh = digitH(size, 600)
    if (style == "apps" && roomy && k.st.top.isNotEmpty()) {
        hm(k.st.today, a.left, cy + dh / 2, size)
        val apps = k.st.top.take(((a.width() - lw) / 40f).toInt().coerceIn(1, 4))
        val isz = min(a.height() * 0.46f, 30f)
        apps.forEachIndexed { i, app ->
            val x = a.right - (apps.size - 1 - i) * (isz + 12) - isz / 2
            appIcon(app, x, cy - if (two) 7f else 0f, isz)
            if (two) text(span(app.minutes), x, cy + isz / 2 + 9, 11.5f, c.dim, Align.Center)
        }
        return
    }
    if (two) {
        hm(k.st.today, a.left - size * 0.03f, cy + 2, size)
        deltaLine(k, a.left, cy + 20, lw, short = !roomy)
    } else hm(k.st.today, a.left, cy + dh / 2, size)
    if (roomy) weekChart(k, RectF(a.left + lw + 12, a.top + 2, a.right, a.bottom), a.height() >= 66)
}

private fun Scene.usageSmall(k: Usage) {
    val a = box
    val wideOne = a.width() > a.height() * 1.6f
    val size = fitHm(k.st.today, a.width(), min(s * 0.22f, 20f))
    val dh = digitH(size, 600)
    if (wideOne || s < 64) { hm(k.st.today, cx, cy + dh / 2 + if (s < 64 && !wideOne) s * 0.14f else 0f, size, center = true); if (s < 64 && !wideOne) icon("hourglass_top", cx, cy - s * 0.18f, s * 0.34f, c.accent, true); return }
    icon("hourglass_top", cx, a.top + 12, 22f, c.accent, true)
    hm(k.st.today, cx, cy + 4 + dh / 2, size, center = true)
    val col = if (abs(k.delta) < 3) c.dim else status(if (k.delta < 0) c.good else c.warn, c.text)
    if (h >= 150) paragraph(k.deltaShort, a.left, a.bottom - 30, a.width(), 12.5f, col, Align.Center, 600, maxLines = 2)
    else icon(if (k.delta <= 0) "trending_down" else "trending_up", cx, a.bottom - 7, 17f, col)
}
