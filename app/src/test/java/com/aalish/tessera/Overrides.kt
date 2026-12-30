package com.aalish.tessera

import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.PaletteStyle
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.ThemeMode
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.wearing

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
            "pop" -> x.copy(pop = if (v == "wallpaper") WidgetConfig.POP_WALLPAPER else (0xFF shl 24) or v.toInt(16))
            "theme" -> x.copy(theme = ThemeMode.valueOf(v))
            "shape" -> x.copy(shape = PanelShape.valueOf(v))
            "corner" -> x.copy(corner = v.toFloat())
            "scale" -> x.copy(scale = v.toFloat())
            else -> x.with(k, v)
        }
    }
    return x
}
