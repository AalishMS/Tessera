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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val PHONE_METRICS = listOf("storage" to "Storage", "memory" to "Memory", "battery" to "Battery", "network" to "Network", "uptime" to "Uptime")

/** The phone's own vitals, like a system monitor. */
val phoneSpec = WidgetSpec(
    id = "phone", name = "Phone", category = Category.Phone,
    blurb = "Storage, memory, battery, network and uptime in one glance.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("monitor", "Monitor")),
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
        w < 110 || (h < 112 && w < 190) -> { phoneSingle(chosen, a); tapAll(chosen.action) }
        h < 112 -> phoneRow(gauges, a)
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

/** Name, a number as large as the column allows, and under it a few rows of marks (or slim blocks) that fill from the left. */
private fun Scene.tank(st: Stat, r: RectF, main: Boolean, tall: Float = tankNumber(st, r)) {
    text(st.label, r.left, r.top + 11, 12.5f, c.dim, weight = 600, maxW = r.width())
    // The marks take what the number leaves, up to nearly half of the height.
    val deep = min(r.height() - 22 - tall - 12, max(if (grainy) pitch * 6 else 32f, r.height() * 0.46f))
    val b = RectF(r.left, r.bottom - deep, r.right, r.bottom)
    reading(st, r.left, b.top - 12, r.width(), tall + 0.3f)
    if (grainy) board(b, st.frac ?: 0f, pitch, st.tone, if (main) tipOf(st.tone) else st.tone)
    else {
        val n = (b.width() / 7f).toInt().coerceIn(12, 30)
        val step = (b.width() + 3f) / n
        val on = lights(n, st.frac ?: 0f)
        for (i in 0 until n) rect(RectF(b.left + i * step, b.top, b.left + (i + 1) * step - 3f, b.bottom), if (i < on) st.tone else c.track, 2f)
    }
    tap(r, st.action)
}

/** Height of the number in a tank: as large as the column allows, with at least three rows of marks under it. */
private fun Scene.tankNumber(st: Stat, r: RectF) =
    digitH(fitValueUnit(st.value, st.unit, r.width(), (r.height() - 34 - if (grainy) pitch * 3.4f else 18f).coerceIn(12f, 60f), 600, 0.42f), 600)

/** Three tanks side by side over a line with the network and the uptime. */
private fun Scene.phoneTanks(stats: List<Stat>, gauges: List<Stat>, a: RectF) {
    val gap = if (a.width() >= 280) 20f else 14f
    val cw = (a.width() - gap * (gauges.size - 1)) / gauges.size
    val foot = if (a.height() >= 128) 25f else 0f
    val cells = List(gauges.size) { i -> (a.left + i * (cw + gap)).let { RectF(it, a.top, it + cw, a.bottom - foot) } }
    // Side by side the three numbers are one size, set by the longest.
    val tall = gauges.indices.minOf { tankNumber(gauges[it], cells[it]) }
    gauges.forEachIndexed { i, st -> tank(st, cells[i], i == 0, tall) }
    if (foot > 0) phoneFoot(a, stats)
}

/** The main reading on top, the other two side by side below it. */
private fun Scene.phoneStack(stats: List<Stat>, gauges: List<Stat>, a: RectF) {
    val foot = if (a.height() >= 230) 26f else 0f
    val low = 48f
    tank(gauges[0], RectF(a.left, a.top, a.right, a.bottom - foot - low - 16), true)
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

/** Network on the left and uptime on the right; uptime gives way when both do not fit. */
private fun Scene.phoneFoot(a: RectF, stats: List<Stat>) {
    val network = stats.first { it.id == "network" }
    val up = "Up ${stats.first { it.id == "uptime" }.value}"
    val both = 21 + measure(network.value, 12.5f, 500) + 12 + measure(up, 12.5f) <= a.width()
    icon(network.icon, a.left + 8, a.bottom - 4.5f, 16f, c.dim, true)
    text(network.value, a.left + 21, a.bottom, 12.5f, c.dim, weight = 500, maxW = a.width() - 21)
    if (both) text(up, a.right, a.bottom, 12.5f, c.dim, Align.End)
}
