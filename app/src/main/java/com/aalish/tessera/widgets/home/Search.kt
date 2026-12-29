package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

private val engines = listOf("google" to "Google", "duck" to "DuckDuckGo", "brave" to "Brave", "youtube" to "YouTube", "play" to "Play Store", "maps" to "Maps", "wiki" to "Wikipedia")

private fun open(engine: String): Action = when (engine) {
    "duck" -> Action.Url("https://duckduckgo.com/")
    "brave" -> Action.Url("https://search.brave.com/")
    "youtube" -> Action.Url("https://www.youtube.com/results?search_query=")
    "play" -> Action.Url("market://search?q=")
    "maps" -> Action.Url("geo:0,0?q=")
    "wiki" -> Action.Url("https://en.m.wikipedia.org/wiki/Special:Search")
    else -> Action.Screen("android.search.action.GLOBAL_SEARCH")
}

/** A search bar that finally matches everything around it. */
val searchSpec = WidgetSpec(
    id = "search", name = "Search", category = Category.Phone,
    blurb = "A search bar that matches everything around it.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("bar", "Bar"), StyleSpec("split", "Split"), StyleSpec("button", "Button")),
    options = listOf(
        OptionSpec.Choice("engine", "Search with", engines, "google"),
        OptionSpec.Text("hint", "Words in the bar", "Search"),
        OptionSpec.Toggle("voice", "Voice button", true),
        OptionSpec.Toggle("lens", "Camera button", true),
    ),
    panel = PanelMode.Own,
) {
    val go = open(cfg.opt("engine", "google"))
    val hint = cfg.opt("hint", "Search").ifBlank { "Search" }
    description = "Search"
    val voice = cfg.flag("voice", true); val lens = cfg.flag("lens", true)
    if (style == "button" || w < 120) {
        val k = min(w, h)
        val r = RectF(cx - k / 2, cy - k / 2, cx + k / 2, cy + k / 2)
        panel(r)
        icon("search", cx, cy, k * 0.42f, c.accent)
        tap(r, go, k / 2)
        return@WidgetSpec
    }
    val bh = min(h, 64f)
    val top = cy - bh / 2
    val split = style == "split"
    val gap = 8f
    val hintSize = min(18f, bh * 0.33f)
    // Buttons give way before the word does.
    val room = w - bh * 0.86f - 14 - measure(hint, hintSize, 500)
    val extras = listOfNotNull(if (voice) "mic" to Action.Screen("android.speech.action.WEB_SEARCH") else null, if (lens) "photo_camera" to Action.Url("googleapp://lens") else null)
        .take((room / (if (split) bh + gap else bh * 0.78f)).toInt().coerceIn(if (split) 1 else 0, 2))
    val word = !split || extras.isEmpty() || room > extras.size * (bh + gap)
    val barR = if (split) w - extras.size * (bh + gap) else w
    val bar = RectF(0f, top, barR, top + bh)
    panel(bar, PanelShape.Pill)
    val ic = bh * 0.4f
    icon("search", if (word) bh * 0.5f else barR / 2, cy, ic, c.accent)
    tap(bar, go, bh / 2)
    val inner = if (split) 0f else extras.size * bh * 0.78f + 4
    if (word) textMid(hint, bh * 0.86f, cy, hintSize, c.dim, weight = 500, maxW = barR - bh * 0.86f - inner - 14)
    extras.forEachIndexed { i, (name, act) ->
        if (split) {
            val r = RectF(w - (extras.size - i) * (bh + gap) + gap, top, w - (extras.size - i) * (bh + gap) + gap + bh, top + bh)
            if (i == 0 && !c.clear) path(Shapes.panel(r, PanelShape.Pill, bh / 2), c.accent) else panel(r, PanelShape.Pill)
            icon(name, r.centerX(), cy, ic, if (i == 0 && !c.clear) c.onAccent else c.accent, i == 0)
            tap(r, act, bh / 2)
        } else {
            val x = w - bh * 0.52f - (extras.size - 1 - i) * bh * 0.78f
            if (i == extras.lastIndex) circle(x, cy, bh * 0.35f, c.soft)
            icon(name, x, cy, ic * 0.92f, if (i == extras.lastIndex) c.onSoft else c.dim, i == extras.lastIndex)
            tap(RectF(x - bh * 0.4f, top, x + bh * 0.42f, top + bh), act, bh / 2)
        }
    }
}

// ---- toggles -------------------------------------------------------------------------------------------------

private class Knob(val icon: String, val name: String, val on: Boolean?, val state: String, val act: Action)

private val knobs = listOf(
    Triple("torch", "Flashlight", "flashlight_on"), Triple("ringer", "Ringer", "vibration"), Triple("internet", "Internet", "wifi"), Triple("bluetooth", "Bluetooth", "bluetooth"),
    Triple("volume", "Volume", "volume_up"), Triple("location", "Location", "location_on"), Triple("airplane", "Airplane mode", "airplanemode_active"), Triple("nfc", "NFC", "nfc"),
    Triple("saver", "Battery saver", "save"), Triple("display", "Display", "brightness_6"), Triple("alarm", "Alarms", "alarm"), Triple("timer", "Timer", "timer"), Triple("camera", "Camera", "photo_camera"), Triple("settings", "Settings", "settings"),
)

private fun Scene.knob(id: String): Knob? {
    val (_, name, ic) = knobs.firstOrNull { it.first == id } ?: return null
    fun go(a: String) = Action.Screen(a)
    val v = d.device
    return when (id) {
        "torch" -> Knob(if (v?.torch == true) "flashlight_on" else "flashlight_off", name, v?.torch == true, if (v?.torch == true) "On" else "Off", Action.Toggle("torch"))
        "ringer" -> Knob(when (v?.ringer) { "vibrate" -> "vibration"; "silent" -> "volume_off"; else -> "notifications" }, name, v?.ringer == "normal", when (v?.ringer) { "vibrate" -> "Vibrate"; "silent" -> "Silent"; else -> "Sound on" }, Action.Toggle("ringer"))
        "internet" -> Knob(ic, name, v?.networkKind != "none", when (v?.networkKind) { "wifi" -> "Wi-Fi"; "cell" -> "Mobile data"; else -> "Offline" }, go("android.settings.panel.action.INTERNET_CONNECTIVITY"))
        "bluetooth" -> Knob(ic, name, null, "Open", go("android.settings.BLUETOOTH_SETTINGS"))
        "volume" -> Knob(ic, name, null, "${v?.volume ?: 0}%", go("android.settings.panel.action.VOLUME"))
        "location" -> Knob(ic, name, null, "Open", go("android.settings.LOCATION_SOURCE_SETTINGS"))
        "airplane" -> Knob(ic, name, null, "Open", go("android.settings.AIRPLANE_MODE_SETTINGS"))
        "nfc" -> Knob(ic, name, null, "Open", go("android.settings.panel.action.NFC"))
        "saver" -> Knob("battery_horiz_075", name, null, "Open", go("android.settings.BATTERY_SAVER_SETTINGS"))
        "display" -> Knob(ic, name, null, "Open", go("android.settings.DISPLAY_SETTINGS"))
        "alarm" -> Knob(ic, name, null, "Open", Action.Alarms)
        "timer" -> Knob(ic, name, null, "Set", go("android.intent.action.SET_TIMER"))
        "camera" -> Knob(ic, name, null, "Open", go("android.media.action.STILL_IMAGE_CAMERA"))
        else -> Knob(ic, name, null, "Open", go("android.settings.SETTINGS"))
    }
}

/** Flashlight, ringer and shortcuts to the panels Android keeps for itself. */
val togglesSpec = WidgetSpec(
    id = "toggles", name = "Quick toggles", category = Category.Phone,
    blurb = "Flashlight, ringer and one-tap shortcuts to settings.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("round", "Round"), StyleSpec("tiles", "Tiles"), StyleSpec("bar", "Bar")),
    options = listOf(OptionSpec.Pick("knobs", "Buttons", knobs.map { Triple(it.first, it.second, it.third) }, 8, "torch,ringer,internet,bluetooth")),
    needs = setOf(com.aalish.tessera.core.model.Need.Device),
    usesFont = false,
) {
    val list = cfg.opt("knobs", "torch,ringer,internet,bluetooth").split(',').mapNotNull { knob(it) }
    if (list.isEmpty()) { needs("toggle_on", "Choose buttons", Action.Edit); return@WidgetSpec }
    description = "Quick toggles"
    when (style) { "tiles" -> knobTiles(list); "bar" -> knobBar(list); else -> knobRound(list) }
}

private fun bestCols(n: Int, w: Float, h: Float) = (1..n).maxBy { k -> val r = (n + k - 1) / k; min(w / k, h / r) * 100 - (r * k - n) }

private fun Scene.knobRound(list: List<Knob>) {
    val inset = if (c.clear) 2f else pad * 0.7f
    val bw = w - inset * 2; val bh = h - inset * 2
    val n = list.size
    val cols = bestCols(n, bw, bh); val rows = (n + cols - 1) / cols
    val cw = bw / cols; val ch = bh / rows
    val label = ch > 74 && cw > 58
    val r = min(min(cw, ch - if (label) 20f else 0f) * 0.42f, 34f)
    list.forEachIndexed { i, k ->
        val row = i / cols
        val inRow = if (row == rows - 1) n - row * cols else cols
        val x = inset + (bw - inRow * cw) / 2 + (i % cols + 0.5f) * cw
        val y = inset + (row + 0.5f) * ch - if (label) 10f else 0f
        circle(x, y, r, if (k.on == true) c.accent else c.tile)
        icon(k.icon, x, y, r * 0.95f, if (k.on == true) c.onAccent else c.text, k.on == true)
        if (label) text(k.name, x, y + r + 16, 11.5f, c.dim, Align.Center, 500, maxW = cw - 4)
        tap(RectF(x - r - 3, y - r - 3, x + r + 3, y + r + if (label) 20 else 3), k.act, r + 3)
    }
}

private fun Scene.knobTiles(list: List<Knob>) {
    val inset = if (c.clear) 0f else pad * 0.7f
    val gap = 7f
    val bw = w - inset * 2; val bh = h - inset * 2
    val n = list.size
    // Wide tiles need room for a word; otherwise fall back to square ones.
    val cols = (1..n).filter { k -> bw / k > 104 && (bh - gap * ((n + k - 1) / k - 1)) / ((n + k - 1) / k) > 32 }.maxByOrNull { k -> val r = (n + k - 1) / k; min((bh - gap * (r - 1)) / r, 62f) * 10 - (r * k - n) * 4 + k * 0.1f } ?: bestCols(n, bw, bh)
    val rows = (n + cols - 1) / cols
    val tw = (bw - gap * (cols - 1)) / cols; val th = (bh - gap * (rows - 1)) / rows
    val word = tw > 100 && th > 34
    list.forEachIndexed { i, k ->
        val row = i / cols
        val last = row == rows - 1
        val inRow = if (last) n - row * cols else cols
        val rw = (bw - gap * (inRow - 1)) / inRow
        val l = inset + (i - row * cols) * (rw + gap); val t = inset + row * (th + gap)
        val r = RectF(l, t, l + rw, t + th)
        val on = k.on == true
        tile(r, if (on) c.accent else c.tile, min(innerRadius(inset), th / 2))
        val fg = if (on) c.onAccent else c.text
        if (word) {
            if (th > 84) {
                icon(k.icon, l + 24, t + 25, 24f, fg, on)
                text(k.name, l + 14, r.bottom - 30, 14f, fg, weight = 600, maxW = rw - 24)
                text(k.state, l + 14, r.bottom - 13, 12.5f, if (on) fg else c.dim, maxW = rw - 24)
            } else {
                icon(k.icon, l + min(th * 0.5f, 27f), r.centerY(), min(24f, th * 0.5f), fg, on)
                val x = l + min(th * 0.5f, 27f) * 2 - 1
                if (th > 46) { text(k.name, x, r.centerY() - 2, 13.5f, fg, weight = 600, maxW = r.right - x - 8); text(k.state, x, r.centerY() + 14, 12f, if (on) fg else c.dim, maxW = r.right - x - 8) }
                else textMid(k.name, x, r.centerY(), 13.5f, fg, weight = 600, maxW = r.right - x - 8)
            }
        } else icon(k.icon, r.centerX(), r.centerY(), min(rw, th) * 0.42f, fg, on)
        tap(r, k.act, min(innerRadius(inset), th / 2))
    }
}

private fun Scene.knobBar(list: List<Knob>) {
    val across = w >= h
    val n = list.size
    if (max(w, h) / n < 38f) { knobRound(list); return }
    val inset = 0f
    list.forEachIndexed { i, k ->
        val r = if (across) RectF(w / n * i, inset, w / n * (i + 1), h - inset) else RectF(inset, h / n * i, w - inset, h / n * (i + 1))
        val m = min(r.width(), r.height())
        if (k.on == true) circle(r.centerX(), r.centerY(), m * 0.36f, c.soft)
        icon(k.icon, r.centerX(), r.centerY(), min(m * 0.42f, 34f), if (k.on == true) c.onSoft else c.dim, k.on == true)
        if (i > 0) { if (across) line(r.left, h * 0.32f, r.left, h * 0.68f, 1.2f, c.track) else line(w * 0.32f, r.top, w * 0.68f, r.top, 1.2f, c.track) }
        tap(r, k.act, m / 2)
    }
}
