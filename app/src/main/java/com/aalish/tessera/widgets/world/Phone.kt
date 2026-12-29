package com.aalish.tessera.widgets.world

import android.graphics.RectF
import com.aalish.tessera.core.data.BatteryInfo
import com.aalish.tessera.core.data.DeviceInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val PHONE_METRICS = listOf("storage" to "Storage", "memory" to "Memory", "battery" to "Battery", "network" to "Network", "uptime" to "Uptime")

/** The phone's own vitals. */
val phoneSpec = WidgetSpec(
    id = "phone", name = "Phone", category = Category.Phone,
    blurb = "Storage, memory, battery, network and uptime in one glance.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("bento", "Bento"), StyleSpec("rings", "Rings"), StyleSpec("list", "List")),
    options = listOf(OptionSpec.Choice("metric", "When small, show", PHONE_METRICS, "storage")),
    needs = setOf(Need.Device, Need.Battery), refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    val dev = d.device
    if (dev == null) { panel(); needs("smartphone", "Phone details unavailable", Action.Edit); return@WidgetSpec }
    val stats = phoneStats(dev, d.battery)
    val chosen = stats.firstOrNull { it.id == cfg.opt("metric", "storage") } ?: stats.first()
    description = stats.joinToString(". ") { "${it.label} ${it.value} ${it.unit} ${it.sub}".trim() }
    tapAll(Action.Screen("android.settings.DEVICE_INFO_SETTINGS"))
    val single = w < 110 || (h < 112 && w < 190)
    when {
        single -> { panel(); phoneSingle(chosen, box, hero = true); tapAll(chosen.action) }
        style == "rings" -> { panel(); phoneRings(stats, chosen) }
        style == "list" && h >= 112 -> { panel(); phoneList(dev, stats) }
        else -> phoneBento(stats)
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
        Stat("memory", "Memory", gb(dev.ramUsed), "GB", "of ${gb(dev.ramTotal)} GB", frac(dev.ramUsed, dev.ramTotal), "memory", Action.Screen("android.settings.DEVICE_INFO_SETTINGS"), c.accent2),
        Stat("battery", "Battery", b?.level?.toString() ?: "–", if (b != null) "%" else "", b?.let { batteryStatus(it) } ?: "", b?.let { it.level / 100f }, if (b?.charging == true) "bolt" else "battery_full",
            Action.Screen(BATTERY_SCREEN), if (b != null && !b.charging && b.level <= 20) status(c.bad) else c.accent3),
        Stat("network", "Network", if (dev.networkKind == "none" || dev.network.isBlank()) net.second else dev.network, "", if (dev.networkKind == "none" || dev.network.isBlank()) "" else net.second, null, net.first, Action.Screen(net.third), c.accent),
        Stat("uptime", "Uptime", upFor(dev.uptimeMs), "", "since restart", null, "schedule", Action.Screen("android.settings.DEVICE_INFO_SETTINGS"), c.accent),
    )
}

private fun Scene.statRing(st: Stat, x: Float, y: Float, r: Float, width: Float = (r * 0.2f).coerceIn(4f, 12f)) {
    ring(x, y, r - width / 2, width, c.track)
    val f = st.frac ?: return
    if (f > 0.005f) arc(x, y, r - width / 2, 0f, 360f * f, width, st.tone)
}

/** One stat inside [r]: label, value and a gauge when it has one. */
private fun Scene.phoneSingle(st: Stat, r: RectF, hero: Boolean) {
    val wd = r.width()
    val ht = r.height()
    val textual = st.frac == null
    if (hero && !textual && ht < 64 && ht >= 40 && wd >= 130) {
        // A short, wide hero: name on the left, value on the right, bar underneath.
        val mid = r.top + (ht - 11) / 2
        icon(st.icon, r.left + 9, mid, 18f, st.tone, true)
        val size = min((ht - 11) * 0.62f, 26f)
        val vw = valueUnit(st.value, st.unit, r.right, mid + digitH(size, 600) / 2, size, align = Align.End, unitScale = 0.5f)
        textMid(st.label, r.left + 25, mid, 13.5f, c.dim, weight = 600, maxW = wd - 25 - vw - 10)
        gaugeBar(st, r)
        return
    }
    if (ht < 64 || wd < 64) {
        // Just the value, with its icon when there is room.
        val iconOn = ht >= 50
        val unit = if (wd >= 44) st.unit else ""
        if (iconOn) icon(st.icon, r.centerX(), r.top + ht * 0.24f, min(20f, ht * 0.34f), st.tone, true)
        if (textual) {
            if (!iconOn) { icon(st.icon, r.centerX(), r.centerY(), min(wd, ht) * 0.6f, st.tone, true); return }
            // A network name that will not fit gives way to its kind ("Wi-Fi").
            val v = if (st.sub.isNotEmpty() && st.id == "network" && measure(st.value, 11f, 600, show(11f)) > wd) st.sub else st.value
            val size = shrink(v, wd, 14f, 600, show(14f), 11f)
            textMid(v, r.centerX(), r.top + ht * 0.7f, size, align = Align.Center, weight = 600, voice = show(14f), maxW = wd)
            return
        }
        val size = fitValueUnit(st.value, unit, wd, min(ht * (if (iconOn) 0.34f else 0.42f), 24f), 600, 0.5f)
        valueUnit(st.value, unit, r.centerX(), (if (iconOn) r.top + ht * 0.7f else r.centerY()) + digitH(size, 600) / 2, size, align = Align.Center, unitScale = 0.5f)
        return
    }
    val label = wd >= 84
    icon(st.icon, r.left + 8, r.top + 8, 17f, st.tone, true)
    if (label) text(st.label, r.left + 22, r.top + 12.5f, 12.5f, c.dim, weight = 600, maxW = wd - 22)
    val ringOn = hero && !textual && ht >= 120 && wd >= 90
    if (ringOn) {
        val subOn = st.sub.isNotEmpty() && ht >= 150
        val rr = min(wd / 2, (ht - 26 - if (subOn) 22f else 0f) / 2)
        val y = r.top + 26 + (ht - 26 - (if (subOn) 22f else 0f)) / 2
        statRing(st, r.centerX(), y, rr)
        val inner = rr * 0.8f
        val size = fitValueUnit(st.value, st.unit, inner * 1.5f, inner * 0.5f, 600, 0.4f)
        valueUnit(st.value, st.unit, r.centerX() + size * 0.03f, y + digitH(size, 600) / 2, size, align = Align.Center, unitScale = 0.4f)
        if (subOn) text(st.sub, r.centerX(), r.bottom, 12.5f, c.dim, Align.Center, maxW = wd)
        return
    }
    val bar = !textual
    val subOn = st.sub.isNotEmpty() && ht >= 96 && wd >= 84
    val base = r.bottom - (if (bar) 12f else 0f) - (if (subOn) 17f else 0f)
    if (subOn) text(st.sub, r.left, r.bottom - if (bar) 12f else 0f, shrink(st.sub, wd, 12.5f), c.dim, maxW = wd)
    if (textual) {
        val (size, face) = shrinkShow(st.value, wd, min(20f, ht * 0.2f).coerceAtLeast(14f), 600, 12f)
        text(st.value, r.left, base, size, weight = 600, voice = face, maxW = wd)
    } else {
        val size = fitValueUnit(st.value, st.unit, wd, min((base - r.top - 26) * 0.9f, if (hero) wd * 0.34f else 20f).coerceAtLeast(11f), 600, 0.44f)
        valueUnit(st.value, st.unit, r.left - size * 0.03f, base, size, unitScale = 0.44f)
    }
    if (bar) gaugeBar(st, r)
}

private fun Scene.gaugeBar(st: Stat, r: RectF) {
    val f = st.frac ?: 0f
    val y = r.bottom - 2.5f
    rect(RectF(r.left, y - 2.5f, r.right, y + 2.5f), c.track, 2.5f)
    if (f > 0.005f) rect(RectF(r.left, y - 2.5f, (r.left + r.width() * f).coerceAtLeast(r.left + 5), y + 2.5f), st.tone, 2.5f)
}

/** Network on the left and uptime on the right; uptime gives way when both do not fit. */
private fun Scene.phoneFoot(a: RectF, network: Stat, uptime: Stat) {
    val up = "Up ${uptime.value}"
    val both = 21 + measure(network.value, 12.5f, 500) + 12 + measure(up, 12.5f) <= a.width()
    icon(network.icon, a.left + 8, a.bottom - 5, 16f, c.accent, true)
    text(network.value, a.left + 21, a.bottom, 12.5f, c.dim, weight = 500, maxW = a.width() - 21)
    if (both) text(up, a.right, a.bottom, 12.5f, c.dim, Align.End)
}

// ---- bento: every stat its own panel ----------------------------------------------------------------------------------

private fun Scene.phoneBento(stats: List<Stat>) {
    val gap = 6f
    val shape = if (cfg.shape == PanelShape.Rounded) PanelShape.Rounded else PanelShape.Squircle
    fun tile(r: RectF, st: Stat, hero: Boolean = false) {
        panel(r, shape, min(cfg.corner, 26f))
        val p = (min(r.width(), r.height()) * 0.13f).coerceIn(8f, 14f)
        phoneSingle(st, RectF(r.left + p, r.top + p, r.right - p, r.bottom - p), hero)
        tap(r, st.action, 20f)
    }
    val (storage, memory, battery, network, uptime) = stats
    when {
        h < 112 -> {
            val n = (w / 84f).toInt().coerceIn(2, 5)
            val tw = (w - gap * (n - 1)) / n
            listOf(storage, memory, battery, uptime, network).take(n).forEachIndexed { i, st -> tile(RectF(i * (tw + gap), 0f, i * (tw + gap) + tw, h), st) }
        }
        w >= 240 && w > h * 1.15f -> {
            val hw = max((w - gap) * 0.4f, min(126f, (w - gap) * 0.5f))
            tile(RectF(0f, 0f, hw, h), storage, hero = true)
            val tw = (w - hw - gap * 2) / 2
            val th = (h - gap) / 2
            listOf(memory, battery, network, uptime).forEachIndexed { i, st ->
                val l = hw + gap + (i % 2) * (tw + gap)
                val t = (i / 2) * (th + gap)
                tile(RectF(l, t, l + tw, t + th), st)
            }
        }
        else -> {
            val rows = if (h >= 300) 3 else 2
            val heroH = (h - gap * (rows - 1)) * (if (rows == 3) 0.4f else 0.5f)
            tile(RectF(0f, 0f, w, heroH), storage, hero = true)
            val th = (h - heroH - gap * (rows - 1)) / (rows - 1)
            val tw = (w - gap) / 2
            listOf(memory, battery, network, uptime).take((rows - 1) * 2).forEachIndexed { i, st ->
                val l = (i % 2) * (tw + gap)
                val t = heroH + gap + (i / 2) * (th + gap)
                tile(RectF(l, t, l + tw, t + th), st)
            }
        }
    }
}

// ---- rings ----------------------------------------------------------------------------------------------------------

private fun Scene.phoneRings(stats: List<Stat>, chosen: Stat) {
    val a = box
    val gauges = stats.filter { it.frac != null }
    val network = stats.first { it.id == "network" }
    val uptime = stats.first { it.id == "uptime" }
    if (sideCard(a) || h < 112) {
        // Side by side.
        val foot = a.height() >= 120
        val label = a.height() >= 84
        val n = if (a.width() < 200) 2 else 3
        val cw = a.width() / n
        val ringH = a.height() - (if (foot) 30f else 0f) - (if (label) 20f else 0f)
        val r = min(cw / 2 - 5, ringH / 2)
        val y = a.top + ringH / 2
        val inner = r * 0.8f
        // The rings are one set: one number size for all of them.
        val size = gauges.take(n).minOf { fitValueUnit(it.value, it.unit, inner * 1.45f, inner * 0.46f, 600, 0.5f) }
        gauges.take(n).forEachIndexed { i, st ->
            val x = a.left + cw * (i + 0.5f)
            statRing(st, x, y, r)
            valueUnit(st.value, st.unit, x + size * 0.03f, y + digitH(size, 600) / 2, size, align = Align.Center, unitScale = 0.5f)
            if (label) text(st.label, x, y + ringH / 2 + 15, 12.5f, c.dim, Align.Center, 600)
            tap(RectF(x - cw / 2, a.top - pad, x + cw / 2, y + ringH / 2 + 22), st.action)
        }
        if (foot) phoneFoot(a, network, uptime)
        return
    }
    // Stacked: three rings inside each other, with a legend.
    val rowsOn = a.height() >= 140
    val legendH = if (rowsOn) 60f else 0f
    val r = min(a.width(), a.height() - legendH - if (rowsOn) 8f else 0f) / 2
    val y = a.top + r
    val sw = (r * 0.17f).coerceIn(5f, 13f)
    gauges.forEachIndexed { i, st -> statRing(st, cx, y, r - i * (sw + 3.5f), sw) }
    val inner = r - 3 * (sw + 3.5f)
    if (inner >= 16) icon("smartphone", cx, y, min(inner * 1.1f, 30f), c.dim, true)
    if (rowsOn) gauges.forEachIndexed { i, st ->
        val by = a.bottom - legendH + 15 + i * 20f
        circle(a.left + 5, by - 4.5f, 4.5f, st.tone)
        text(st.label, a.left + 17, by, 12.5f, c.dim, maxW = a.width() * 0.6f)
        text("${((st.frac ?: 0f) * 100).roundToInt()}%", a.right, by, 12.5f, c.text, Align.End, 600)
    }
    tapAll(chosen.action)
}

// ---- list -----------------------------------------------------------------------------------------------------------

private fun Scene.phoneList(dev: DeviceInfo, stats: List<Stat>) {
    val a = box
    val gauges = stats.filter { it.frac != null }
    val network = stats.first { it.id == "network" }
    val uptime = stats.first { it.id == "uptime" }
    val head = a.height() >= 150
    val foot = a.height() >= 128
    var top = a.top
    if (head) {
        val os = "Android ${dev.android}"
        val ow = if (a.width() >= 170) text(os, a.right, a.top + 13, 12.5f, c.dim, Align.End) else 0f
        text(dev.model.ifBlank { "This phone" }, a.left, a.top + 14, 16.5f, weight = 600, voice = show(16.5f), maxW = a.width() - ow - 10)
        top += 28
    }
    val bottom = a.bottom - if (foot) 24f else 0f
    val n = gauges.size
    val rh = min((bottom - top) / n, 44f)
    val y0 = top + ((bottom - top) - rh * n) / 2
    gauges.forEachIndexed { i, st ->
        val t = y0 + rh * i
        val base = t + rh / 2 - 2
        text(st.label, a.left, base, 13f, c.dim, weight = 500)
        val v = if (st.id == "battery") "${st.value}%" else if (a.width() >= 170) "${st.value} ${st.sub}" else "${st.value} ${st.unit}"
        text(v, a.right, base, 13f, c.text, Align.End, 600, maxW = a.width() * 0.66f)
        val by = base + 9
        rect(RectF(a.left, by - 2.5f, a.right, by + 2.5f), c.track, 2.5f)
        val f = st.frac ?: 0f
        if (f > 0.005f) rect(RectF(a.left, by - 2.5f, (a.left + a.width() * f).coerceAtLeast(a.left + 5), by + 2.5f), st.tone, 2.5f)
        tap(RectF(0f, t, w, t + rh), st.action)
    }
    if (foot) phoneFoot(a, network, uptime)
}
