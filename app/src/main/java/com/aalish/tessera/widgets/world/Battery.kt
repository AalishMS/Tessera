package com.aalish.tessera.widgets.world

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.BatteryInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.MARK
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.dial
import com.aalish.tessera.core.draw.lattice
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

internal const val BATTERY_SCREEN = "android.intent.action.POWER_USAGE_SUMMARY"

/** Battery level, four ways. */
val batterySpec = WidgetSpec(
    id = "battery", name = "Battery", category = Category.Phone,
    blurb = "Charge as a ring, a big number, ten blocks or a board of dots.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ring", "Ring"), StyleSpec("number", "Number"), StyleSpec("segments", "Blocks"), StyleSpec("dots", "Board")),
    options = listOf(OptionSpec.Toggle("status", "Show status line", true), OptionSpec.Toggle("motion", "Pulse while charging", true)),
    needs = setOf(Need.Battery), refresh = Refresh.Minute,
) {
    val b = d.battery
    if (b == null) { needs("battery_full", "Battery level unavailable", Action.Screen(BATTERY_SCREEN)); return@WidgetSpec }
    val low = !b.charging && b.level <= 20
    val bad = status(c.bad)
    val k = Bat(b, if (low && bad != c.accent) bad else c.accent, batteryStatus(b))
    description = "Battery ${b.level} percent. ${k.status}".trim()
    tapAll(Action.Screen(BATTERY_SCREEN))
    when (style) {
        "number" -> batNumber(k)
        "segments" -> batBlocks(k)
        "dots" -> batDots(k)
        else -> batRing(k)
    }
}

internal class Bat(val b: BatteryInfo, val tone: Int, val status: String) {
    val level get() = b.level.coerceIn(0, 100)
    val f get() = level / 100f
    /** What is going on, or simply what this is. */
    val head get() = status.ifEmpty { "Battery" }
    val temp get() = "${b.tempC.roundToInt()}°C"
    val detail get() = "$temp, ${"%.1f".format(b.volts)} V"
}

/** Empty when there is nothing to say beyond the level. */
internal fun batteryStatus(b: BatteryInfo): String = when {
    b.charging && b.level >= 100 -> "Full"
    b.charging -> b.minutesToFull?.takeIf { it > 0 }?.let { "Full in ${span(it)}" } ?: "Charging"
    b.level <= 20 -> "Low battery"
    b.saver -> "Battery saver"
    else -> ""
}

private fun Scene.showStatus() = cfg.flag("status", true)

/** Bolt with a native pulse behind it while charging. The pulse is a soft disc, so it stays out of dots and pixels. */
private fun Scene.bolt(k: Bat, x: Float, y: Float, size: Float, color: Int = k.tone) {
    if (!k.b.charging) return
    if (!grainy) motion(Anim.Pulse, RectF(x - size * 0.9f, y - size * 0.9f, x + size * 0.9f, y + size * 0.9f), color.alpha(0.5f))
    icon("bolt", x, y, size, color, true)
}

/** "76" with a small percent sign, drawn from its left edge. */
private fun Scene.pct(k: Bat, x: Float, base: Float, size: Float, align: Align = Align.Start) =
    valueUnit("${k.level}", "%", x, base, size, align = align, weight = 600, unitScale = 0.36f)

private fun Scene.fitPct(k: Bat, maxW: Float, maxH: Float) = fitValueUnit("${k.level}", "%", maxW, maxH, 600, 0.36f)

/** What this is on the left; the bolt or the temperature on the right. */
private fun Scene.batHead(k: Bat, a: RectF) {
    val on = showStatus()
    val side = if (k.b.charging) 24f else if (on && a.width() >= 110) text(k.temp, a.right, a.top + 12, 13f, c.dim, Align.End) + 10 else 0f
    bolt(k, a.right - 9, a.top + 8, 20f)
    val t = if (on) k.head else "Battery"
    text(t, a.left, a.top + 12, shrink(t, a.width() - side, 13.5f, 600), c.dim, weight = 600, maxW = a.width() - side)
}

// ---- ring --------------------------------------------------------------------------------------------------------

private fun Scene.batRing(k: Bat) {
    val a = box
    val side = sideCard(a) && a.height() >= 100
    val row = side || (a.height() < 100 && a.width() >= a.height() * 1.7f)
    val status = showStatus() && !row && a.height() >= a.width() + 20 && a.width() >= 80
    val subH = if (status) 24f else 0f
    val r = if (side) min(a.height() / 2, a.width() * 0.29f) else if (row) a.height() / 2 else min(a.width(), a.height() - subH) / 2
    val x = if (row) a.left + r else cx
    val y = if (row) cy else a.top + (a.height() - subH) / 2
    val sw = (r * 0.17f).coerceIn(4.5f, 16f)
    dial(x, y, r - sw / 2, sw, k.f, k.tone, tip = tipOf(k.tone))
    val inner = r - sw
    val tiny = r < 30
    val size = if (tiny) fit("${k.level}", inner * 1.5f, inner * 0.62f, 600) else fitPct(k, inner * 1.5f, inner * 0.62f)
    val dh = digitH(size, 600)
    val up = if (k.b.charging && !tiny) inner * 0.14f else 0f
    if (tiny) textMid("${k.level}", x, y, size, align = Align.Center, weight = 600, voice = show(size))
    else pct(k, x + size * 0.04f, y + dh / 2 + up, size, align = Align.Center)
    if (!tiny) bolt(k, x, y - dh / 2 + up - inner * 0.3f, (inner * 0.32f).coerceIn(12f, 28f))
    val warn = if (k.tone == c.bad) c.bad else c.text
    if (status) (k.status.ifEmpty { k.temp }).let { text(it, cx, a.bottom, shrink(it, a.width(), 13f, 600), if (k.tone == c.bad) c.bad else c.dim, Align.Center, 600, maxW = a.width()) }
    if (!row) return
    val tx = a.left + r * 2 + if (side) min(26f, a.width() * 0.08f) else 14f
    val tw = a.right - tx
    // A status too long for one line, such as "Low battery", takes the second one as well.
    val cut = if (measure(k.head, 12f, 600) > tw && ' ' in k.head) k.head.lastIndexOf(' ') else -1
    val head = if (cut > 0) k.head.take(cut) else k.head
    val sub = if (cut > 0) k.head.drop(cut + 1) else if (measure(k.detail, if (side) 13.5f else 12.5f) <= tw) k.detail else k.temp
    val (sz, face) = snugShow(head, tw, if (side) 26f else if (tw >= 120) 20f else 15f, 600, 12f)
    val hh = digitH(sz, 600, face)
    val lead = if (side) 22f else 18f
    val top = cy - (hh + if (showStatus()) lead else 0f) / 2
    text(head, tx, top + hh, sz, warn, weight = 600, voice = face, maxW = tw)
    if (showStatus()) text(sub, tx, top + hh + lead, if (side) 13.5f else 12.5f, c.dim, maxW = tw)
}

// ---- number ------------------------------------------------------------------------------------------------------

/** The level under a number set at [size], in marks as large as the dots of the number itself. */
private fun Scene.under(k: Bat, a: RectF, size: Float) {
    val th = (textCell(size, 600) * MARK).coerceIn(5f, 9f)
    meter(RectF(a.left, a.bottom - th, a.right, a.bottom), k.f, k.tone, tip = tipOf(k.tone))
}

private fun Scene.batNumber(k: Bat) {
    val a = box
    if (a.height() < 100 || a.width() < 80) {
        val wideRow = a.width() >= 140
        val bar = a.height() >= 50
        val room = a.height() - if (bar) 15f else 0f
        val size = fitPct(k, if (wideRow) a.width() * 0.62f else a.width(), min(room, 56f))
        val dh = digitH(size, 600)
        val base = a.top + room / 2 + dh / 2
        val nw = pct(k, if (wideRow) a.left else cx, base, size, align = if (wideRow) Align.Start else Align.Center)
        if (wideRow) {
            val left = a.right - a.left - nw - 14
            if (k.b.charging) bolt(k, a.right - 9, base - dh + 9, 20f)
            else if (showStatus()) (if (k.status.isNotEmpty() && measure(k.status, 13f, 600) <= left) k.status else k.temp).let { if (measure(it, 13f, 600) <= left) text(it, a.right, base, 13f, if (k.tone == c.bad) c.bad else c.dim, Align.End, 600) }
        }
        if (bar) under(k, a, size)
        return
    }
    batHead(k, a)
    val zoneBot = a.bottom - 9 - 13
    val size = fitPct(k, a.width(), min(zoneBot - a.top - 28, a.width() * 0.66f).coerceAtLeast(14f))
    pct(k, a.left, zoneBot, size)
    under(k, a, size)
}

// ---- blocks ------------------------------------------------------------------------------------------------------

/** The charge as [n] blocks. In dots and pixels each block is a cluster of marks, and the level is exact to one mark. */
private fun Scene.blocks(k: Bat, r: RectF, n: Int) {
    if (!grainy) {
        val gap = (r.width() * 0.026f).coerceIn(2.5f, 6f)
        val bw = (r.width() - gap * (n - 1)) / n
        val lit = ceil(k.level * n / 100f).toInt()
        for (i in 0 until n) {
            val l = r.left + i * (bw + gap)
            rect(RectF(l, r.top, l + bw, r.bottom), if (i < lit) k.tone else c.track, min(bw * 0.38f, 7f))
        }
        return
    }
    val want = pitch * 1.15f
    val g = (1..4).minBy { kotlin.math.abs(r.width() / (n * (it + 1) - 2 + MARK) - want) }
    val p = r.width() / (n * (g + 1) - 2 + MARK)
    val rows = marksIn(r.height(), p)
    val lit = lights(n * g * rows, k.f)
    lattice(RectF(r.left, r.bottom - (rows - 1 + MARK) * p - 0.02f, r.right + 0.02f, r.bottom), p) { i, j, _, _ ->
        if (i % (g + 1) == g) 0
        else ((i / (g + 1) * g + i % (g + 1)) * rows + rows - 1 - j).let { if (it == lit - 1) tipOf(k.tone) else if (it < lit) k.tone else c.track }
    }
}

private fun Scene.batBlocks(k: Bat) {
    val a = box
    if (a.height() < 100 || a.width() < 80) {
        if (a.width() >= 140) {
            val size = fitPct(k, a.width() * 0.4f, min(a.height() * 0.62f, 46f))
            val nw = pct(k, a.left, cy + digitH(size, 600) / 2, size)
            val l = a.left + nw + 14
            val inset = if (grainy) (a.height() - digitH(size, 600)) / 2 else a.height() * 0.12f
            blocks(k, RectF(l, a.top + inset, a.right, a.bottom - inset), if (a.right - l < 120) 5 else 10)
        } else {
            val bh = (a.height() * 0.34f).coerceIn(10f, 28f)
            val size = fitPct(k, a.width(), min((a.height() - bh - 8) * 0.8f, 34f))
            pct(k, cx, a.top + (a.height() - bh - 8) / 2 + digitH(size, 600) / 2, size, align = Align.Center)
            blocks(k, RectF(a.left, a.bottom - bh, a.right, a.bottom), 5)
        }
        return
    }
    batHead(k, a)
    val bh = (a.height() * 0.4f).coerceIn(34f, 110f)
    blocks(k, RectF(a.left, a.bottom - bh, a.right, a.bottom), if (grainy && a.width() < 160) 5 else 10)
    val zoneTop = a.top + 26
    val zoneBot = a.bottom - bh - 14
    val size = fitPct(k, a.width(), min(zoneBot - zoneTop, a.width() * 0.5f).coerceAtLeast(14f))
    pct(k, a.left, (zoneTop + zoneBot) / 2 + digitH(size, 600) / 2, size)
}

// ---- board -------------------------------------------------------------------------------------------------------

/** One lattice over the whole widget: the lit share is the charge, filling up from the bottom, and the number is written in the same marks. */
private fun Scene.batDots(k: Bat) {
    val edge = if (c.clear) 2f else if (round) pad * 0.72f else pad
    val field = RectF(edge, edge, w - edge, h - edge)
    val q = 4f
    val shape = panelOutline()
    val region = Region().apply { setPath(Path(shape).apply { transform(Matrix().apply { setScale(q, q) }) }, Region(0, 0, (w * q).toInt() + 1, (h * q).toInt() + 1)) }
    fun inside(x: Float, y: Float) = region.contains((x * q).toInt(), (y * q).toInt())

    val t = "${k.level}"
    val written = s >= 60 && !round
    var want = (s * 0.052f).coerceIn(4.4f, 9f)
    // Room for the number, a margin on both sides and a few columns of charge beside it.
    while (written && marksIn(field.width(), want) < digitCols(t) + 4 && want > 3f) want *= 0.95f
    val p = pitchFor(field.width(), want)
    val cols = marksIn(field.width(), p)
    val rows = marksIn(field.height(), p)
    val x0 = field.centerX() - (cols - 1) * p / 2
    val y0 = field.centerY() - (rows - 1) * p / 2
    // On a long strip the number is written twice as large and takes the full height.
    val big = if (cols >= 48 && rows in 15..22) 2 else 1
    val nw = digitCols(t) * big
    val nh = 7 * big
    val ny = if (rows - nh <= 6) (rows - nh) / 2 else rows - nh
    val clearTop = if (rows - nh <= 6) 0 else ny - 1

    fun on(i: Int, j: Int): Boolean {
        val x = x0 + i * p; val y = y0 + j * p; val m = p * MARK / 2 + if (c.clear) 0f else min(3f, edge * 0.3f)
        return inside(x - m, y) && inside(x + m, y) && inside(x, y - m) && inside(x, y + m) && inside(x - m * 0.7f, y - m * 0.7f) && inside(x + m * 0.7f, y - m * 0.7f) && inside(x - m * 0.7f, y + m * 0.7f) && inside(x + m * 0.7f, y + m * 0.7f)
    }
    // Where something else pops the field steps back, so that the number and the last mark carry the picture.
    val fill = if (c.pop != c.accent && k.tone == c.accent) half else k.tone
    val order = IntArray(cols * rows) { -1 }
    var n = 0
    for (j in rows - 1 downTo 0) for (i in 0 until cols) if (!(written && i <= nw && j >= clearTop) && on(i, j)) order[j * cols + i] = n++
    val lit = lights(n, k.f)
    lattice(RectF(field.left - 0.02f, y0 - p * MARK / 2 - 0.02f, field.right + 0.02f, y0 + (rows - 1 + MARK / 2) * p + 0.02f), p) { i, j, _, _ ->
        val o = order[j * cols + i]
        when {
            o < 0 -> if (written && j >= ny && digitAt(t, i / big, (j - ny) / big)) c.text else 0
            o == lit - 1 -> tipOf(k.tone)
            o < lit -> fill
            else -> c.track
        }
    }
}
