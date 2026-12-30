package com.aalish.tessera

import android.content.Context
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.PaletteStyle
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.ThemeMode
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.wearing
import java.time.ZoneId
import java.time.ZonedDateTime

/** Applies render.opts ("look=Dots;style=ring;key=value"). Keys that are not part of the look become widget options. */
fun WidgetConfig.overridden(opts: String?): WidgetConfig {
    var x = this
    opts?.split(';')?.filter { it.isNotBlank() }?.forEach { kv ->
        val (k, v) = kv.split('=', limit = 2)
        x = when (k) {
            "look" -> x.wearing(Looks.builtIn.find { it.name.equals(v, true) }?.config ?: error("No look '$v'. Known: ${Looks.builtIn.map { it.name }}"))
            "style" -> x.copy(style = v)
            "font" -> x.copy(font = v)
            "weight" -> x.copy(weight = v.toInt())
            "backdrop" -> x.copy(backdrop = Backdrop.valueOf(v))
            "opacity" -> x.copy(opacity = v.toFloat())
            "palette" -> x.copy(palette = PaletteStyle.valueOf(v))
            "grain" -> x.copy(grain = Grain.valueOf(v))
            "pop" -> x.copy(pop = if (v == "wallpaper") WidgetConfig.POP_WALLPAPER else if (v == "contrast") WidgetConfig.POP_CONTRAST else (0xFF shl 24) or v.toInt(16))
            "theme" -> x.copy(theme = ThemeMode.valueOf(v))
            "shape" -> x.copy(shape = PanelShape.valueOf(v))
            "corner" -> x.copy(corner = v.toFloat())
            "scale" -> x.copy(scale = v.toFloat())
            else -> x.with(k, v)
        }
    }
    return x
}

/** The moment the sheets show: 18 March 2026, at render.time ("23:58") if that is given. */
fun renderNow(): ZonedDateTime {
    val (h, m) = System.getProperty("render.time")?.takeIf { it.isNotBlank() }?.split(':')?.map { it.toInt() } ?: listOf(10, 9)
    return ZonedDateTime.of(2026, 3, 18, h, m, 36, 0, ZoneId.of("Europe/Lisbon"))
}

/**
 * The data on the sheets. render.clock=24 sets the 24-hour clock, render.alarm=none takes the alarm away and
 * render.alarm=30 sets it 30 hours from now.
 */
fun renderData(ctx: Context): Snapshot {
    fun prop(k: String) = System.getProperty("render.$k")?.takeIf { it.isNotBlank() }
    val now = renderNow()
    val use24h = prop("clock") == "24"
    return when (val a = prop("alarm")) {
        null -> SampleData.snapshot(ctx, now, use24h)
        "none" -> SampleData.snapshot(ctx, now, use24h, null)
        else -> SampleData.snapshot(ctx, now, use24h, now.withSecond(0).plusHours(a.toLong()).toInstant().toEpochMilli())
    }
}

/**
 * One pass per name in render.looks ("Clean;Dots;Dots, light"): the text to add to the file name and the overrides.
 * Several looks in one run are much quicker than one run each.
 */
fun renderPasses(): List<Pair<String, String?>> {
    val opts = System.getProperty("render.opts")?.takeIf { it.isNotBlank() }
    val looks = System.getProperty("render.looks")?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    if (looks.isEmpty()) return listOf("" to opts)
    return looks.map { "-" + it.lowercase().replace(Regex("[^a-z]+"), "-") to listOfNotNull("look=$it", opts).joinToString(";") }
}
