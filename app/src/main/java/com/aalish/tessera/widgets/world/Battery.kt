package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.BatteryInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val BATTERY_SCREEN = "android.intent.action.POWER_USAGE_SUMMARY"

/** Battery level, six ways. */
val batterySpec = WidgetSpec(
    id = "battery", name = "Battery", category = Category.Phone,
    blurb = "Charge as a ring, a liquid, a number, a cell, blocks or a field of dots.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("ring", "Ring"), StyleSpec("wave", "Liquid"), StyleSpec("number", "Number"), StyleSpec("pill", "Cell"), StyleSpec("segments", "Blocks"), StyleSpec("dots", "Dots")),
    options = listOf(OptionSpec.Toggle("status", "Show status line", true), OptionSpec.Toggle("motion", "Pulse while charging", true)),
    needs = setOf(Need.Battery), refresh = Refresh.Minute,
) {
    val b = d.battery
    if (b == null) { needs("battery_full", "Battery level unavailable", Action.Screen(BATTERY_SCREEN)); return@WidgetSpec }
    val low = !b.charging && b.level <= 20
    val bad = status(c.bad)
    val alarm = low && bad != c.accent
    val k = Bat(b, if (alarm) bad else c.accent, if (alarm) (if (bad.tone() > 58) 0xFF16110F.toInt() else 0xFFFFFFFF.toInt()) else c.onAccent, batteryStatus(b))
    description = "Battery ${b.level} percent. ${k.status}"
    tapAll(Action.Screen(BATTERY_SCREEN))
    when (style) {
        "wave" -> batWave(k)
        "number" -> batNumber(k)
        "pill" -> batPill(k)
        "segments" -> batBlocks(k)
        "dots" -> batDots(k)
        else -> batRing(k)
    }
}

internal class Bat(val b: BatteryInfo, val tone: Int, val onTone: Int, val status: String) {
    val level get() = b.level.coerceIn(0, 100)
    val f get() = level / 100f
}

internal fun batteryStatus(b: BatteryInfo): String = when {
    b.charging && b.level >= 100 -> "Full"
    b.charging -> b.minutesToFull?.takeIf { it > 0 }?.let { "Full in ${span(it)}" } ?: "Charging"
    b.level <= 20 -> "Low battery"
    b.saver -> "Battery saver"
    else -> "On battery"
}

private fun Scene.showStatus() = cfg.flag("status", true)

/** Bolt with a native pulse behind it while charging. */
private fun Scene.bolt(k: Bat, x: Float, y: Float, size: Float, color: Int = k.tone) {
    if (!k.b.charging) return
    motion(Anim.Pulse, RectF(x - size * 0.9f, y - size * 0.9f, x + size * 0.9f, y + size * 0.9f), color.alpha(0.5f))
    icon("bolt", x, y, size, color, true)
}

/** "76" with a small percent sign, drawn from its left edge. */
private fun Scene.pct(k: Bat, x: Float, base: Float, size: Float, color: Int = c.text, unitColor: Int = c.dim, align: Align = Align.Start) =
    valueUnit("${k.level}", "%", x, base, size, color, unitColor, align, 600, 0.36f)

private fun Scene.fitPct(k: Bat, maxW: Float, maxH: Float) = fitValueUnit("${k.level}", "%", maxW, maxH, 600, 0.36f)

/** Draws twice: in [inside] colours where [liquid] covers, in [outside] colours elsewhere. */
private inline fun Scene.duo(liquid: Path, inside: Ink, outside: Ink, draw: (Ink) -> Unit) {
    var n = canvas.save(); canvas.clipPath(liquid); draw(inside); canvas.restoreToCount(n)
    n = canvas.save(); canvas.clipOutPath(liquid); draw(outside); canvas.restoreToCount(n)
}

// ---- ring --------------------------------------------------------------------------------------------------------

private fun Scene.batRing(k: Bat) {
    val a = box
    val side = sideCard(a) && a.height() >= 100
    val row = side || (a.height() < 100 && a.width() >= a.height() * 1.7f)
    val status = showStatus() && !row && a.height() >= a.width() + 26 && a.width() >= 80
    val subH = if (status) 26f else 0f
    val r = if (side) min(a.height() / 2, a.width() * 0.29f) else if (row) a.height() / 2 else min(a.width(), a.height() - subH) / 2
    val x = if (row) a.left + r else cx
    val y = if (row) cy else a.top + (a.height() - subH) / 2
    val sw = (r * 0.17f).coerceIn(4.5f, 16f)
    ring(x, y, r - sw / 2, sw, c.track)
    if (k.level > 0) arc(x, y, r - sw / 2, 0f, 360f * k.f, sw, k.tone)
    val inner = r - sw
    val tiny = r < 30
    val size = if (tiny) fit("${k.level}", inner * 1.5f, inner * 0.62f, 600) else fitPct(k, inner * 1.5f, inner * 0.56f)
    val dh = digitH(size, 600)
    val up = if (k.b.charging && !tiny) inner * 0.14f else 0f
    if (tiny) textMid("${k.level}", x, y, size, align = Align.Center, weight = 600, voice = show(size))
    else pct(k, x + size * 0.04f, y + dh / 2 + up, size, align = Align.Center)
    if (!tiny) bolt(k, x, y - dh / 2 + up - inner * 0.3f, (inner * 0.32f).coerceIn(12f, 28f))
    if (status) text(k.status, cx, a.bottom, 13f, if (k.tone == c.bad) c.bad else c.dim, Align.Center, 600, maxW = a.width())
    if (side) {
        val tx = a.left + r * 2 + min(26f, a.width() * 0.08f)
        val tw = a.right - tx
        text("Battery", tx, cy - 18, 13.5f, c.dim, maxW = tw)
        shrinkShow(k.status, tw, 24f, 600, 15f).let { (sz, face) -> text(k.status, tx, cy + 9, sz, if (k.tone == c.bad) c.bad else c.text, weight = 600, voice = face, maxW = tw) }
        text("${k.b.tempC.roundToInt()}°C, ${"%.1f".format(k.b.volts)} V", tx, cy + 30, 13f, c.dim, maxW = tw)
    } else if (row) {
        val tx = a.left + r * 2 + 14
        text("Battery", tx, cy - 3, 12.5f, c.dim, maxW = a.right - tx)
        text(k.status, tx, cy + 15, shrink(k.status, a.right - tx, 15f, 600), if (k.tone == c.bad) c.bad else c.text, weight = 600, maxW = a.right - tx)
    }
}

// ---- liquid ------------------------------------------------------------------------------------------------------

private fun Scene.batWave(k: Bat) {
    val shape = shapePath()
    if (c.clear) path(shape, c.tile)
    val top = if (round) cy - s / 2 else 0f
    val bot = if (round) cy + s / 2 else h
    val level = bot - (bot - top) * k.f
    val amp = if (k.level in 3..97) min(5f, (bot - top) * 0.028f) else 0f
    fun wave(phase: Float, lift: Float) = Path().apply {
        moveTo(-4f, bot + 4)
        var x = -4f
        while (x <= w + 4) { lineTo(x, level - lift + amp * sin(x / w * 2 * PI * 1.25 + phase).toFloat()); x += 3f }
        lineTo(w + 4, bot + 4); close()
    }
    val front = wave(0.6f, 0f)
    val liquid = Path(front).apply { op(shape, Path.Op.INTERSECT) }
    clipped(shape) {
        if (k.level > 0) {
            path(wave(3.4f, amp * 0.9f), k.tone.alpha(0.38f))
            path(front, 0, linear(0f, level, 0f, bot, k.tone, mix(k.tone, k.onTone, 0.14f)))
        }
    }
    val a = box
    val inside = Ink(k.onTone, k.onTone.alpha(0.84f), k.onTone)
    val outside = Ink(c.text, c.dim, k.tone)
    val card = a.height() >= 110 && a.width() >= 80
    val size = fitPct(k, a.width() * (if (card) 0.92f else 0.8f), min(a.height() * (if (card) 0.3f else 0.44f), a.width() * 0.44f))
    val dh = digitH(size, 600)
    duo(liquid, inside, outside) { ink ->
        if (card) {
            pct(k, a.left - size * 0.03f, a.bottom, size, ink.text, ink.dim)
            if (showStatus()) text(k.status, a.left, a.top + 12, 13.5f, ink.dim, weight = 600, maxW = a.width() - if (k.b.charging) 24f else 0f)
            if (k.b.charging) icon("bolt", a.right - 9, a.top + 8, 20f, ink.faint, true)
        } else {
            pct(k, cx + size * 0.04f, cy + dh / 2, size, ink.text, ink.dim, Align.Center)
        }
    }
    if (k.b.charging && card) motion(Anim.Pulse, RectF(a.right - 26, a.top - 9, a.right + 8, a.top + 25), k.tone.alpha(0.5f))
}

// ---- number ------------------------------------------------------------------------------------------------------

private fun Scene.levelBar(k: Bat, l: Float, r: Float, y: Float, th: Float = 5f) {
    rect(RectF(l, y - th / 2, r, y + th / 2), c.track, th / 2)
    if (k.level > 0) rect(RectF(l, y - th / 2, (l + (r - l) * k.f).coerceAtLeast(l + th), y + th / 2), k.tone, th / 2)
}

private fun Scene.batNumber(k: Bat) {
    val a = box
    if (a.height() < 100 || a.width() < 80) {
        val wideRow = a.width() >= 140
        val size = fitPct(k, if (wideRow) a.width() * 0.5f else a.width(), min(a.height() * 0.5f, 40f))
        val dh = digitH(size, 600)
        val bar = a.height() >= 56
        val mid = if (bar) cy - 5 else cy
        val nw = pct(k, if (wideRow) a.left - size * 0.03f else cx + size * 0.03f, mid + dh / 2, size, align = if (wideRow) Align.Start else Align.Center)
        if (wideRow && showStatus()) {
            val tx = a.left + nw + 12
            if (k.b.charging) bolt(k, tx + 7, mid, 17f)
            val room = a.right - tx - if (k.b.charging) 18f else 0f
            if (measure(k.status, 12f, 600) <= room) textMid(k.status, tx + if (k.b.charging) 18f else 0f, mid, shrink(k.status, room, 13.5f, 600, floor = 12f), if (k.tone == c.bad) c.bad else c.dim, weight = 600)
        }
        if (bar) levelBar(k, a.left, a.right, a.bottom - 3, 4.5f)
        return
    }
    text("Battery", a.left, a.top + 12, 13.5f, c.dim, weight = 600)
    bolt(k, a.right - 9, a.top + 8, 20f)
    val statusOn = showStatus()
    val barY = a.bottom - 3
    val statusBase = barY - 14
    if (statusOn) text(k.status, a.left, statusBase, shrink(k.status, a.width(), 14.5f, 600), if (k.tone == c.bad) c.bad else c.text, weight = 600, maxW = a.width())
    val zoneBot = if (statusOn) statusBase - 22 else barY - 16
    val size = fitPct(k, a.width(), min(zoneBot - a.top - 28, a.width() * 0.5f).coerceAtLeast(14f))
    pct(k, a.left - size * 0.04f, zoneBot, size)
    levelBar(k, a.left, a.right, barY)
}

// ---- cell --------------------------------------------------------------------------------------------------------

/** A chunky battery cell filled to the level. Returns the fill path, for two-tone text on top. */
private fun Scene.cell(k: Bat, r: RectF): Path {
    val nub = min(6f, r.width() * 0.05f)
    val body = RectF(r.left, r.top, r.right - nub - 2, r.bottom)
    val rad = min(body.height() * 0.3f, 18f)
    rect(body, c.track, rad)
    rect(RectF(body.right + 2, body.centerY() - body.height() * 0.17f, body.right + 2 + nub, body.centerY() + body.height() * 0.17f), c.track, nub / 2)
    val inset = min(4f, body.height() * 0.1f)
    val inner = RectF(body.left + inset, body.top + inset, body.right - inset, body.bottom - inset)
    val fillW = (inner.width() * k.f).coerceAtLeast(if (k.level > 0) min(inner.height() * 0.5f, inner.width()) else 0f)
    val fill = Path()
    if (fillW > 0) {
        val fr = RectF(inner.left, inner.top, inner.left + fillW, inner.bottom)
        fill.addRoundRect(fr, (rad - inset).coerceAtLeast(2f), (rad - inset).coerceAtLeast(2f), Path.Direction.CW)
        path(fill, 0, linear(fr.left, 0f, inner.right, 0f, k.tone, mix(k.tone, k.onTone, 0.16f)))
    }
    return fill
}

private fun Scene.batPill(k: Bat) {
    val a = box
    if (a.width() < 80) {
        // Too narrow to print inside the cell: cell above, number below.
        val ch = min(a.width() * 0.5f, a.height() * 0.42f)
        val size = fitPct(k, a.width(), min(a.height() * 0.24f, 22f))
        val dh = digitH(size, 600)
        val top = a.top + (a.height() - ch - 9 - dh) / 2
        cell(k, RectF(a.left, top, a.right, top + ch))
        pct(k, cx + size * 0.03f, top + ch + 9 + dh, size, align = Align.Center)
        return
    }
    if (a.height() < 100) {
        // The whole widget becomes the cell.
        val fill = cell(k, a)
        val bodyW = a.width() - min(6f, a.width() * 0.05f) - 2
        val size = fitPct(k, bodyW * 0.6f, min(a.height() * 0.4f, 30f))
        val dh = digitH(size, 600)
        duo(fill, Ink(k.onTone, k.onTone.alpha(0.85f), k.onTone), Ink(c.text, c.dim, k.tone)) { ink ->
            val nw = measure("${k.level}", size, 600, show(size))
            pct(k, a.left + bodyW / 2 + size * 0.03f, cy + dh / 2, size, ink.text, ink.dim, Align.Center)
            if (k.b.charging && bodyW > nw + 90) icon("bolt", a.left + bodyW / 2 - nw / 2 - size * 0.5f - 8, cy, min(22f, a.height() * 0.4f), ink.faint, true)
        }
        return
    }
    val ph = (a.height() * 0.3f).coerceIn(30f, 60f)
    val pill = RectF(a.left, a.bottom - ph, a.right, a.bottom)
    val fill = cell(k, pill)
    if (k.b.charging) duo(fill, Ink(k.onTone, k.onTone, k.onTone), Ink(k.tone, k.tone, k.tone)) { ink -> icon("bolt", pill.left + ph * 0.5f, pill.centerY(), ph * 0.5f, ink.text, true) }
    if (k.b.charging) motion(Anim.Pulse, RectF(pill.left + ph * 0.1f, pill.top + ph * 0.1f, pill.left + ph * 0.9f, pill.bottom - ph * 0.1f), k.onTone.alpha(0.5f))
    val statusOn = showStatus()
    if (statusOn) text(k.status, a.left, a.top + 12, shrink(k.status, a.width(), 13.5f, 600), if (k.tone == c.bad) c.bad else c.dim, weight = 600, maxW = a.width())
    val zoneTop = a.top + if (statusOn) 26f else 2f
    val zoneBot = pill.top - 14
    val size = fitPct(k, a.width(), min(zoneBot - zoneTop, a.width() * 0.46f).coerceAtLeast(14f))
    pct(k, a.left - size * 0.04f, zoneBot, size)
}

// ---- blocks ------------------------------------------------------------------------------------------------------

private fun Scene.blocks(k: Bat, r: RectF, n: Int) {
    val gap = (r.width() * 0.026f).coerceIn(2.5f, 6f)
    val bw = (r.width() - gap * (n - 1)) / n
    val lit = ceil(k.level * n / 100f).toInt()
    for (i in 0 until n) {
        val l = r.left + i * (bw + gap)
        rect(RectF(l, r.top, l + bw, r.bottom), if (i < lit) k.tone else c.track, min(bw * 0.38f, 7f))
    }
}

private fun Scene.batBlocks(k: Bat) {
    val a = box
    val n = if (a.width() < 110) 5 else 10
    if (a.height() < 100 || a.width() < 80) {
        if (a.width() >= 140) {
            val size = fitPct(k, a.width() * 0.36f, min(a.height() * 0.44f, 32f))
            val nw = pct(k, a.left - size * 0.03f, cy + digitH(size, 600) / 2, size)
            blocks(k, RectF(a.left + nw + 14, a.top + a.height() * 0.12f, a.right, a.bottom - a.height() * 0.12f), if (a.right - a.left - nw - 14 < 120) 5 else 10)
        } else {
            val bh = (a.height() * 0.3f).coerceIn(10f, 26f)
            val size = fitPct(k, a.width(), min((a.height() - bh - 8) * 0.8f, 30f))
            pct(k, cx + size * 0.03f, a.top + (a.height() - bh - 8) / 2 + digitH(size, 600) / 2, size, align = Align.Center)
            blocks(k, RectF(a.left, a.bottom - bh, a.right, a.bottom), 5)
        }
        return
    }
    val bh = (a.height() * 0.36f).coerceIn(34f, 84f)
    blocks(k, RectF(a.left, a.bottom - bh, a.right, a.bottom), n)
    val statusOn = showStatus()
    if (statusOn) text(k.status, a.left, a.top + 12, shrink(k.status, a.width() - 22, 13.5f, 600), if (k.tone == c.bad) c.bad else c.dim, weight = 600, maxW = a.width() - if (k.b.charging) 22f else 0f)
    bolt(k, a.right - 9, a.top + 8, 20f)
    val zoneTop = a.top + if (statusOn) 26f else 2f
    val zoneBot = a.bottom - bh - 14
    val size = fitPct(k, a.width(), min(zoneBot - zoneTop, a.width() * 0.46f).coerceAtLeast(14f))
    pct(k, a.left - size * 0.04f, zoneBot, size)
}

// ---- dots --------------------------------------------------------------------------------------------------------

/** A field of dots across the whole shape; the lit share is the charge, filling up from the bottom. */
private fun Scene.batDots(k: Bat) {
    val edge = if (c.clear) 2f else (pad * 0.72f)
    val field = RectF(edge, edge, w - edge, h - edge)
    val shape = Shapes.panel(field, cfg.shape, (cfg.corner - edge * 0.5f).coerceAtLeast(6f))
    val q = 4
    val region = Region().apply { setPath(Path(shape).apply { transform(android.graphics.Matrix().apply { setScale(q.toFloat(), q.toFloat()) }) }, Region(0, 0, (w * q).toInt() + 1, (h * q).toInt() + 1)) }
    val cols = (field.width() / (s * 0.085f).coerceIn(8.5f, 15f)).roundToInt().coerceAtLeast(3)
    val pitch = field.width() / cols
    val rows = (field.height() / pitch).toInt().coerceAtLeast(2)
    val oy = field.top + (field.height() - rows * pitch) / 2
    val dr = pitch * 0.3f

    // Room for the number in the bottom left, snapped to whole cells.
    val a = box
    val showNum = s >= 76
    val size = if (showNum) fitPct(k, field.width() * 0.56f, min(pitch * 2.1f, field.height() * 0.3f)) else 0f
    val nw = if (showNum) measure("${k.level}", size, 600, show(size)) + measure("%", (size * 0.36f).coerceAtLeast(11f), 600) + size * 0.07f else 0f
    val nx = maxOf(a.left, field.left + pitch * 0.5f)
    val nBase = minOf(a.bottom, field.bottom - pitch * 0.45f)
    val keepOut = RectF(0f, nBase - digitH(size, 600) - pitch * 0.6f, nx + nw + pitch * 0.55f, h)

    val cells = ArrayList<Pair<Float, Float>>()
    for (row in rows - 1 downTo 0) for (col in 0 until cols) {
        val x = field.left + pitch * (col + 0.5f)
        val y = oy + pitch * (row + 0.5f)
        if (showNum && keepOut.contains(x, y)) continue
        val m = dr + 1.5f
        val inside = region.contains((x * q).toInt(), (y * q).toInt()) && region.contains(((x - m) * q).toInt(), (y * q).toInt()) && region.contains(((x + m) * q).toInt(), (y * q).toInt()) &&
            region.contains((x * q).toInt(), ((y - m) * q).toInt()) && region.contains((x * q).toInt(), ((y + m) * q).toInt())
        if (inside) cells += x to y
    }
    val lit = (cells.size * k.f).roundToInt().let { if (k.level > 0) it.coerceAtLeast(1) else 0 }
    cells.forEachIndexed { i, (x, y) -> circle(x, y, dr, if (i < lit) k.tone else c.track) }
    if (showNum) {
        pct(k, nx, nBase, size)
        if (k.b.charging) bolt(k, nx + nw + 12, nBase - digitH(size, 600) / 2, min(20f, size * 0.5f))
    }
}
