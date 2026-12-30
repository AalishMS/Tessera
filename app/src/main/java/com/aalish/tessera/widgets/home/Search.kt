package com.aalish.tessera.widgets.home

import android.graphics.RectF
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.SPRITES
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
import kotlin.math.roundToInt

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
    styles = listOf(StyleSpec("bar", "Bar"), StyleSpec("button", "Button")),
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
    val extras = listOfNotNull(if (voice) "mic" to Action.Screen("android.speech.action.WEB_SEARCH") else null, if (lens) "photo_camera" to Action.Url("googleapp://lens") else null)
    when {
        style == "button" || w < 120 -> button(go)
        h > 130 -> searchCard(hint, extras, go)
        else -> searchBar(hint, extras, go)
    }
}

/** The search icon with something found in it. */
private val LENS = Sprite(*SPRITES.getValue("search").rows.mapIndexed { y, r -> if (y in 3..4) r.replaceRange(3, 5, "oo") else r }.toTypedArray())

/** A lit magnifier on a display that runs to the edges, or a plain button in the smooth look. */
private fun Scene.button(go: Action) {
    if (grainy) {
        val all = RectF(0f, 0f, w, h)
        panel(all)
        val s0 = LENS
        val p = cellFor(s * 0.56f, s0.w)
        spriteField(s0, inset(all, p * 0.5f), panelOutline(inset(all, p * 0.5f)), p, c.text, c.pop)
        tap(all, go, cfg.corner)
        return
    }
    val r = square(cx, cy, s)
    panel(r)
    icon("search", cx, cy, s * 0.46f, c.accent)
    tap(r, go, s / 2)
}

/** The text cursor is the one live thing on a search field. [x] is its left edge, [mid] its middle. */
private fun Scene.cursor(x: Float, mid: Float, size: Float) {
    val cap = digitH(size, 600)
    val cell = textCell(size, 600)
    val bw = if (cell > 0f) max(cell, crisp(2f)) else max(2f, size * 0.07f)
    if (dotted) {
        // The same dots as the letters, one column of them, exactly as tall as a capital.
        val n = (cap / cell).roundToInt().coerceAtLeast(2)
        val xy = FloatArray(n * 2)
        for (i in 0 until n) { xy[i * 2] = crisp(x) + cell / 2; xy[i * 2 + 1] = crisp(mid + cap / 2) - cell * (i + 0.5f) }
        marks(xy, xy.size, cell * 0.9f, c.pop)
    } else rect(RectF(crisp(x), mid - cap * 0.6f, crisp(x) + bw, mid + cap * 0.6f), c.pop, if (blocky) 0f else bw / 2)
}

private fun Scene.searchBar(hint: String, extras: List<Pair<String, Action>>, go: Action) {
    val bh = min(h, 68f)
    val bar = RectF(0f, cy - bh / 2, w, cy + bh / 2)
    panel(bar, PanelShape.Pill)
    tap(bar, go, bh / 2)
    val ic = bh * 0.4f
    // On a very narrow bar the word alone says enough.
    val sign = w - bh * 1.06f - 22 >= measure(hint, 14f, 600, Voice.Display)
    val x = if (sign) bh * 0.86f else bh * 0.38f
    if (sign) icon("search", bh * 0.5f, cy, ic, c.text)
    val step = bh * 0.7f
    // Buttons give way before the word does.
    val least = 16f
    val keep = extras.takeLast(((w - x - measure(hint, least, 600, Voice.Display) - 22) / step).toInt().coerceIn(0, extras.size))
    val room = w - x - keep.size * step - 22 - if (keep.isEmpty()) bh * 0.2f else 0f
    val sz = fit(hint, room, bh * 0.24f, 600).coerceIn(11f, 26f)
    val tw = textMid(hint, x, cy, sz, c.dim, weight = 600, voice = Voice.Display, maxW = room)
    cursor(x + tw + max(3f, textCell(sz, 600)), cy, sz)
    keep.forEachIndexed { i, (name, act) ->
        val bx = w - bh * 0.5f - (keep.size - 1 - i) * step
        icon(name, bx, cy, ic * 0.92f, c.text)
        tap(RectF(bx - step / 2, bar.top, bx + step / 2, bar.bottom), act, bh / 2)
    }
}

/** With room to spare the word itself becomes the design, waiting for the rest to be typed. */
private fun Scene.searchCard(hint: String, extras: List<Pair<String, Action>>, go: Action) {
    panel()
    tap(RectF(0f, 0f, w, h), go, cfg.corner)
    val a = area
    val k = min(34f, a.width() * 0.2f)
    icon("search", a.left + k / 2, a.top + k / 2, k, c.text)
    extras.forEachIndexed { i, (name, act) ->
        val x = a.right - k / 2 - (extras.size - 1 - i) * k * 1.45f
        icon(name, x, a.top + k / 2, k * 0.86f, c.dim)
        tap(square(x, a.top + k / 2, k * 1.45f), act, k / 2)
    }
    val sz = fit(hint, a.width() - 16, min(a.height() * 0.42f, 74f), 600)
    val mid = a.bottom - digitH(sz, 600) / 2 - 3
    val tw = textMid(hint, a.left, mid, sz, c.text, weight = 600, voice = Voice.Display, maxW = a.width() - 12)
    cursor(min(a.left + tw + max(4f, textCell(sz, 600)), a.right - 4), mid, sz)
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
    styles = listOf(StyleSpec("round", "Round"), StyleSpec("tiles", "Tiles")),
    options = listOf(OptionSpec.Pick("knobs", "Buttons", knobs.map { Triple(it.first, it.second, it.third) }, 8, "torch,ringer,internet,bluetooth")),
    needs = setOf(com.aalish.tessera.core.model.Need.Device),
    usesFont = false,
) {
    val list = cfg.opt("knobs", "torch,ringer,internet,bluetooth").split(',').mapNotNull { knob(it) }
    if (list.isEmpty()) { needs("toggle_on", "Choose buttons", Action.Edit); return@WidgetSpec }
    description = "Quick toggles"
    if (style == "tiles") knobTiles(list) else knobRound(list)
}

private fun bestCols(n: Int, w: Float, h: Float) = (1..n).maxBy { k -> val r = (n + k - 1) / k; min(w / k, h / r) * 100 - (r * k - n) }

/** The switch whose icon may pop: a burning flashlight first, since that is the one people forget, then the connection. */
private fun Scene.hot(list: List<Knob>): Knob? = list.firstOrNull { it.on == true && it.icon == "flashlight_on" } ?: list.firstOrNull { it.on == true && it.icon == "wifi" } ?: list.firstOrNull { it.on == true }

/** Round switches. With height to spare they become sliders: up is on, down is off. */
private fun Scene.knobRound(list: List<Knob>) {
    val inset = if (bare) 2f else pad * 0.8f
    val bw = w - inset * 2; val bh = h - inset * 2
    val n = list.size
    fun side(k: Int) = min(bw / k, bh / ((n + k - 1) / k))
    val best = bestCols(n, bw, bh)
    // A single row wins as long as it costs little size: that is what leaves height for sliders.
    val cols = (best..n).last { side(it) >= side(best) * (if (w > h) 0.66f else 0.82f) && (it == best || it == n) }
    val rows = (n + cols - 1) / cols
    val cw = bw / cols; val ch = bh / rows
    val label = ch > 74 && cw > 58 && list.all { measure(it.name, 11.5f, 500) <= cw - 2 || cw > 74 }
    val foot = if (label) 20f else 0f
    val r = min(min(cw, ch - foot) * 0.44f, 42f)
    val hot = hot(list)
    val room = ch - foot - if (rows > 1) 8f else 0f
    val slide = room > r * 2.9f
    val rh = if (slide) min(room, r * 4.4f) else r * 2
    list.forEachIndexed { i, k ->
        val row = i / cols
        val inRow = if (row == rows - 1) n - row * cols else cols
        val x = inset + (bw - inRow * cw) / 2 + (i % cols + 0.5f) * cw
        val y = inset + (row + 0.5f) * ch - foot / 2
        val on = k.on == true
        val body = RectF(x - r, y - rh / 2, x + r, y + rh / 2)
        val ink = if (on) (if (k === hot) popOn(c.onAccent) else c.onAccent) else c.text
        if (slide) {
            path(panelOutline(body, PanelShape.Pill), c.tile)
            val g = r * 0.12f
            // A shortcut has no state to show, so it gets no knob.
            val ky = when (k.on) { true -> body.top + r; false -> body.bottom - r; null -> y }
            if (k.on != null) circle(x, ky, r - g, if (on) c.accent else c.track)
            icon(k.icon, x, ky, r * 0.98f, ink, on)
        } else {
            circle(x, y, r, if (on) c.accent else c.tile)
            icon(k.icon, x, y, r * 1.04f, ink, on)
        }
        if (label) text(k.name, x, y + rh / 2 + 16, 12f, if (on) c.text else c.dim, Align.Center, 500, maxW = cw - 2)
        tap(RectF(body.left - 3, body.top - 3, body.right + 3, body.bottom + if (label) 20 else 3), k.act, r + 3)
    }
}

private fun Scene.knobTiles(list: List<Knob>) {
    val inset = if (bare) 0f else pad * 0.7f
    val gap = 7f
    val bw = w - inset * 2; val bh = h - inset * 2
    val n = list.size
    // Wide tiles need room for a word; otherwise fall back to square ones.
    val broad = (1..n).filter { k -> bw / k > 104 && (bh - gap * ((n + k - 1) / k - 1)) / ((n + k - 1) / k) > 32 }.maxByOrNull { k -> val r = (n + k - 1) / k; min((bh - gap * (r - 1)) / r, 62f) * 10 - (r * k - n) * 4 + k * 0.1f }
    // A name that would be cut is worth less than a larger icon.
    val named = broad != null && ((n + broad - 1) / broad).let { r ->
        val th = (bh - gap * (r - 1)) / r; val tw = (bw - gap * (broad - 1)) / broad
        list.all { measure(it.name, if (th > 72) 16f else 15f, 600) <= tw - if (th > 72) 20f else 26f + min(26f, th * 0.58f) }
    }
    val cols = if (named) broad!! else bestCols(n, bw, bh)
    val rows = (n + cols - 1) / cols
    val th = (bh - gap * (rows - 1)) / rows
    val word = named
    val hot = hot(list)
    list.forEachIndexed { i, k ->
        val row = i / cols
        val inRow = if (row == rows - 1) n - row * cols else cols
        val rw = (bw - gap * (inRow - 1)) / inRow
        val l = inset + (i - row * cols) * (rw + gap); val t = inset + row * (th + gap)
        val r = RectF(l, t, l + rw, t + th)
        val on = k.on == true
        val rad = min(innerRadius(inset), th / 2)
        tile(r, if (on) c.accent else c.tile, rad)
        val fg = if (on) c.onAccent else c.text
        val ink = if (k === hot) popOn(fg) else fg
        val sub = if (on) c.onAccent else c.dim
        if (!word) icon(k.icon, r.centerX(), r.centerY(), min(min(rw, th) * 0.56f, 56f), ink, on)
        else if (th > 72) {
            val ic = min(34f, th * 0.31f)
            icon(k.icon, l + 13 + ic / 2, t + 12 + ic / 2, ic, ink, on)
            firm(k.name, l + 13, r.bottom - 27, 16f, fg, maxW = rw - 20)
            firm(k.state, l + 13, r.bottom - 11, 12.5f, sub, weight = 500, maxW = rw - 20)
        } else {
            val ic = min(26f, th * 0.58f)
            icon(k.icon, l + 11 + ic / 2, r.centerY(), ic, ink, on)
            val x = l + 11 + ic + 9
            if (th > 46) { firm(k.name, x, r.centerY() - 2, 14.5f, fg, maxW = r.right - x - 6); firm(k.state, x, r.centerY() + 15, 12f, sub, weight = 500, maxW = r.right - x - 6) }
            else firm(k.name, x, r.centerY() + digitH(15f, 600, Voice.Label) / 2, 15f, fg, maxW = r.right - x - 6)
        }
        tap(r, k.act, rad)
    }
}
