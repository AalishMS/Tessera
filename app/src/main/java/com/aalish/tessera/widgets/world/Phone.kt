package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.BatteryInfo
import com.aalish.tessera.core.data.DeviceInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.min
import kotlin.math.roundToInt

private val PHONE_METRICS = listOf("storage" to "Storage", "memory" to "Memory", "battery" to "Battery", "network" to "Network", "uptime" to "Uptime")

/** The phone's own vitals, like a system monitor. */
val phoneSpec = WidgetSpec(
    id = "phone", name = "Phone", category = Category.Phone,
    blurb = "Storage, memory, battery, network and uptime in one glance.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("monitor", "Monitor"), StyleSpec("list", "List")),
    options = listOf(OptionSpec.Choice("metric", "Main reading", PHONE_METRICS, "storage")),
    needs = setOf(Need.Device, Need.Battery), refresh = Refresh.Quarter,
) {
    val dev = d.device
    if (dev == null) { needs("smartphone", "Phone details unavailable", Action.Edit); return@WidgetSpec }
    val stats = phoneStats(dev, d.battery)
    val chosen = stats.firstOrNull { it.id == cfg.opt("metric", "storage") } ?: stats.first()
    description = stats.joinToString(". ") { "${it.label} ${it.value} ${it.unit} ${it.sub}".trim() }
    tapAll(Action.Screen("android.settings.DEVICE_INFO_SETTINGS"))
    // The main reading leads, and it is the one whose last mark pops.
    val gauges = stats.filter { it.frac != null }.sortedByDescending { it === chosen }
    val a = box
    when {
        w < 110 || (h < 112 && w < 190 && style != "list") -> { phoneSingle(chosen, a); tapAll(chosen.action) }
        h < 112 && style == "list" -> phoneLines(gauges, a)
        h < 112 -> phoneRow(gauges, a)
        style == "list" -> phoneList(dev, stats, gauges)
        a.width() >= 220 -> phoneTanks(stats, gauges, a)
        else -> phoneStack(stats, gauges, a)
    }
}

internal class Stat(val id: String, val label: String, val value: String, val unit: String, val sub: String, val frac: Float?, val icon: String, val action: Action, val tone: Int)

private fun gb(bytes: Long): String {
    val g = bytes / 1e9
    return if (g >= 10) "${g.roundToInt()}" else "%.1f".format(g)
}

private fun upFor(ms: Long): String {
    val m = ms / 60_000
    val dd = m / 1440
    val hh = (m % 1440) / 60
    return when { dd > 0 -> "${dd}d ${hh}h"; hh > 0 -> "${hh}h ${m % 60}m"; else -> "${m}m" }
}

internal fun Scene.phoneStats(dev: DeviceInfo, b: BatteryInfo?): List<Stat> {
    fun frac(a: Long, t: Long) = if (t > 0) (a.toFloat() / t).coerceIn(0f, 1f) else 0f
    val sf = frac(dev.storageUsed, dev.storageTotal)
    val net = when (dev.networkKind) { "wifi" -> Triple("wifi", "Wi-Fi", "android.settings.WIFI_SETTINGS"); "cell" -> Triple("signal_cellular_alt", "Mobile data", "android.settings.DATA_USAGE_SETTINGS"); else -> Triple("public", "Offline", "android.settings.WIRELESS_SETTINGS") }
    return listOf(
        Stat("storage", "Storage", gb(dev.storageUsed), "GB", "of ${gb(dev.storageTotal)} GB", sf, "hard_drive", Action.Screen("android.settings.INTERNAL_STORAGE_SETTINGS"), if (sf > 0.92f) status(c.bad) else c.accent),
        Stat("memory", "Memory", gb(dev.ramUsed), "GB", "of ${gb(dev.ramTotal)} GB", frac(dev.ramUsed, dev.ramTotal), "memory", Action.Screen("android.settings.DEVICE_INFO_SETTINGS"), c.accent),
        Stat("battery", "Battery", b?.level?.toString() ?: "–", if (b != null) "%" else "", b?.let { batteryStatus(it) } ?: "", b?.let { it.level / 100f }, if (b?.charging == true) "bolt" else "battery_full",
            Action.Screen(BATTERY_SCREEN), if (b != null && !b.charging && b.level <= 20) status(c.bad) else c.accent),
        Stat("network", "Network", if (dev.networkKind == "none" || dev.network.isBlank()) net.second else dev.network, "", if (dev.networkKind == "none" || dev.network.isBlank()) "" else net.second, null, net.first, Action.Screen(net.third), c.accent),
        Stat("uptime", "Uptime", upFor(dev.uptimeMs), "", "", null, "schedule", Action.Screen("android.settings.DEVICE_INFO_SETTINGS"), c.accent),
    )
}

/** "84 of 128 GB" as a large number with the rest hanging off it, or just the unit when space is short. */
private fun Scene.reading(st: Stat, x: Float, base: Float, maxW: Float, maxH: Float): Float {
    if (st.frac == null) {
        val (size, face) = shrinkShow(st.value, maxW, min(maxH * 1.4f, 24f), 600, 11.5f)
        return text(st.value, x, base, size, weight = 600, voice = face, maxW = maxW)
    }
    val long = "${st.unit} ${st.sub}".takeIf { st.sub.startsWith("of") && maxW >= 110 }?.removePrefix("${st.unit} ")
    val size = fitValueUnit(st.value, st.unit, maxW, maxH, 600, 0.42f)
    val roomy = long != null && measure(st.value, size, 600, show(size)) + measure(long, 12.5f, 600) + size * 0.07f + 2 <= maxW
    if (roomy) {
        val vw = text(st.value, x, base, size, weight = 600, voice = show(size))
        return vw + 4 + text(long!!, x + vw + 4, base, 12.5f, c.dim, weight = 600)
    }
    return valueUnit(st.value, st.unit, x, base, size, unitScale = 0.42f)
}

private fun Scene.gauge(st: Stat, r: RectF, main: Boolean) = meter(r, st.frac ?: 0f, st.tone, tip = if (main) tipOf(st.tone) else null)

/** One reading on its own. */
private fun Scene.phoneSingle(st: Stat, a: RectF) {
    val textual = st.frac == null
    if (a.width() < 100) {
        val bar = !textual && a.height() >= 50
        val foot = if (bar) 14f else 0f
        val iconOn = a.height() - foot >= 42
        val top = a.top + if (iconOn) 24f else 0f
        if (iconOn) icon(st.icon, cx, a.top + 9, 20f, c.dim, true)
        val mid = (top + a.bottom - foot) / 2
        if (textual) {
            // A network name that will not fit gives way to its kind ("Wi-Fi").
            val v = if (st.id == "network" && st.sub.isNotEmpty() && measure(st.value, 11.5f, 600) > a.width()) st.sub else st.value
            if (!iconOn && st.id == "network") { icon(st.icon, cx, cy, min(a.width(), a.height()) * 0.7f, c.text, true); return }
            textMid(v, cx, mid, shrink(v, a.width(), 15f, 600, floor = 11f), align = Align.Center, weight = 600, maxW = a.width())
        } else {
            val unit = if (a.width() >= 44) st.unit else ""
            val size = fitValueUnit(st.value, unit, a.width(), min((a.bottom - foot - top) * 0.8f, 34f), 600, 0.42f)
            valueUnit(st.value, unit, cx, mid + digitH(size, 600) / 2, size, align = Align.Center, unitScale = 0.42f)
        }
        if (bar) gauge(st, RectF(a.left, a.bottom - 5, a.right, a.bottom), true)
        return
    }
    text(st.label, a.left, a.top + 11, 12.5f, c.dim, weight = 600)
    val foot = if (textual) 0f else 15f
    val zone = a.bottom - foot - a.top - 21
    reading(st, a.left, a.bottom - foot, a.width(), zone.coerceAtLeast(12f))
    if (!textual) gauge(st, RectF(a.left, a.bottom - 6, a.right, a.bottom), true)
}

/** Name, number and a board of marks that fills like a tank. In the smooth look the tank is a stack of bars, or a row of them when it is low and wide. */
private fun Scene.tank(st: Stat, r: RectF, main: Boolean, numberH: Float = 30f) {
    text(st.label, r.left, r.top + 11, 12.5f, c.dim, weight = 600, maxW = r.width())
    val base = r.top + 20 + numberH
    reading(st, r.left, base, r.width(), numberH)
    val b = RectF(r.left, base + 12, r.right, r.bottom)
    if (grainy) board(b, st.frac ?: 0f, pitch, st.tone, if (main) tipOf(st.tone) else st.tone, up = true)
    else {
        val across = b.width() > b.height() * 2.5f
        val n = ((if (across) b.width() else b.height()) / 9f).toInt().coerceIn(3, 20)
        val step = ((if (across) b.width() else b.height()) + 4f) / n
        val on = lights(n, st.frac ?: 0f)
        for (i in 0 until n) {
            val at = i * step
            val slab = if (across) RectF(b.left + at, b.top, b.left + at + step - 4f, b.bottom) else RectF(b.left, b.bottom - at - step + 4f, b.right, b.bottom - at)
            rect(slab, if (i < on) st.tone else c.track, 2.5f)
        }
    }
    tap(r, st.action)
}

/** Three tanks side by side over a line with the network and the uptime. */
private fun Scene.phoneTanks(stats: List<Stat>, gauges: List<Stat>, a: RectF) {
    val gap = if (a.width() >= 280) 20f else 14f
    val cw = (a.width() - gap * (gauges.size - 1)) / gauges.size
    val foot = if (a.height() >= 128) 25f else 0f
    val nh = if (a.height() >= 240) 40f else 28f
    gauges.forEachIndexed { i, st -> (a.left + i * (cw + gap)).let { tank(st, RectF(it, a.top, it + cw, a.bottom - foot), i == 0, nh) } }
    if (foot > 0) phoneFoot(a, stats)
}

/** The main reading on top, the other two side by side below it. */
private fun Scene.phoneStack(stats: List<Stat>, gauges: List<Stat>, a: RectF) {
    val foot = if (a.height() >= 230) 26f else 0f
    val low = 48f
    tank(gauges[0], RectF(a.left, a.top, a.right, a.bottom - foot - low - 16), true, if (a.height() >= 230) 44f else 30f)
    val gap = 16f
    val rest = gauges.drop(1)
    val cw = (a.width() - gap * (rest.size - 1)) / rest.size.coerceAtLeast(1)
    // Half of a narrow column is too little for a word, so then every reading goes by its icon.
    val named = rest.all { measure(it.label, 12f, 600) <= cw }
    rest.forEachIndexed { i, st ->
        val r = RectF(a.left + i * (cw + gap), a.bottom - foot - low, a.left + i * (cw + gap) + cw, a.bottom - foot)
        if (named) text(st.label, r.left, r.top + 9, 12f, c.dim, weight = 600, maxW = cw) else icon(st.icon, r.left + 7, r.top + 5, 16f, c.dim, true)
        reading(st, r.left, r.bottom - 13, cw, 18f)
        gauge(st, RectF(r.left, r.bottom - 5, r.right, r.bottom), false)
        tap(r, st.action)
    }
    if (foot > 0) phoneFoot(a, stats)
}

/** One row high: each reading in its own column. */
private fun Scene.phoneRow(gauges: List<Stat>, a: RectF) {
    val n = min(gauges.size, if (a.width() < 230) 2 else 3)
    val gap = 20f
    val cw = (a.width() - gap * (n - 1)) / n
    gauges.take(n).forEachIndexed { i, st ->
        val r = RectF(a.left + i * (cw + gap), a.top, a.left + i * (cw + gap) + cw, a.bottom)
        val label = a.height() >= 58
        if (label) text(st.label, r.left, r.top + 11, 12.5f, c.dim, weight = 600, maxW = cw)
        reading(st, r.left, r.bottom - 15, cw, a.height() - 15 - if (label) 20f else 0f)
        gauge(st, RectF(r.left, r.bottom - 6, r.right, r.bottom), i == 0)
        tap(r, st.action)
    }
}

/** One row high: a line per reading, the way a terminal shows them. */
private fun Scene.phoneLines(gauges: List<Stat>, a: RectF) {
    val n = min(gauges.size, (a.height() / 19f).toInt().coerceAtLeast(1))
    val rh = a.height() / n
    val names = a.width() >= 200
    fun value(st: Stat) = if (a.width() >= 280) "${st.value} ${st.sub}".takeIf { st.sub.startsWith("of") } ?: "${st.value}${st.unit}" else if (st.unit == "%") "${st.value}%" else "${st.value} ${st.unit}"
    val lw = if (names) gauges.take(n).maxOf { measure(it.label, 13f, 500) } + 12 else 26f
    val vw = gauges.take(n).maxOf { measure(value(it), 13f, 600) } + 12
    gauges.take(n).forEachIndexed { i, st ->
        val y = a.top + rh * (i + 0.5f)
        if (names) textMid(st.label, a.left, y, 13f, c.dim, weight = 500) else icon(st.icon, a.left + 8, y, 16f, c.dim, true)
        textMid(value(st), a.right, y, 13f, align = Align.End, weight = 600)
        gauge(st, RectF(a.left + lw, y - 3, a.right - vw, y + 3), i == 0)
        tap(RectF(0f, y - rh / 2, w, y + rh / 2), st.action)
    }
}

/** Network on the left and uptime on the right; uptime gives way when both do not fit. */
private fun Scene.phoneFoot(a: RectF, stats: List<Stat>) {
    val network = stats.first { it.id == "network" }
    val up = "Up ${stats.first { it.id == "uptime" }.value}"
    val both = 21 + measure(network.value, 12.5f, 500) + 12 + measure(up, 12.5f) <= a.width()
    icon(network.icon, a.left + 8, a.bottom - 4.5f, 16f, c.dim, true)
    text(network.value, a.left + 21, a.bottom, 12.5f, c.dim, weight = 500, maxW = a.width() - 21)
    if (both) text(up, a.right, a.bottom, 12.5f, c.dim, Align.End)
}

// ---- list -----------------------------------------------------------------------------------------------------------

private fun Scene.phoneList(dev: DeviceInfo, stats: List<Stat>, gauges: List<Stat>) {
    val a = box
    val head = a.height() >= 150
    val foot = a.height() >= 128
    var top = a.top
    if (head) {
        val os = "Android ${dev.android}"
        val ow = if (a.width() >= 170) text(os, a.right, a.top + 13, 12.5f, c.dim, Align.End) else 0f
        text(dev.model.ifBlank { "This phone" }, a.left, a.top + 13, 18f, weight = 600, voice = show(18f), maxW = a.width() - ow - 10)
        top += 24
    }
    val bottom = a.bottom - if (foot) 22f else 0f
    val rh = min((bottom - top) / gauges.size, 56f)
    val y0 = top + ((bottom - top) - rh * gauges.size) / 2
    gauges.forEachIndexed { i, st ->
        val t = y0 + rh * i
        // Text and bar as one block in the middle of its row.
        val base = t + rh / 2 + 1
        text(st.label, a.left, base, 13f, c.dim, weight = 500)
        val v = if (st.id == "battery") "${st.value}%" else if (a.width() >= 170) "${st.value} ${st.sub}" else "${st.value} ${st.unit}"
        text(v, a.right, base, 13f, c.text, Align.End, 600, maxW = a.width() * 0.66f)
        gauge(st, RectF(a.left, base + 7, a.right, base + 13), i == 0)
        tap(RectF(0f, t, w, t + rh), st.action)
    }
    if (foot) phoneFoot(a, stats)
}
