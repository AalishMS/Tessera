package com.aalish.tessera.core.model

import com.aalish.tessera.widgets.Registry

/** A one-tap outfit: colour, backdrop, shape and type, without touching what the widget says. */
class Look(val name: String, val config: WidgetConfig)

object Looks {
    private val base = WidgetConfig(kind = "")
    val builtIn: List<Look> = listOf(
        Look("Clean", base),
        Look("Tonal", base.copy(backdrop = Backdrop.Tonal)),
        Look("Glass", base.copy(backdrop = Backdrop.Glass, opacity = 0.32f)),
        Look("Transparent", base.copy(backdrop = Backdrop.Clear)),
        Look("Vivid", base.copy(backdrop = Backdrop.Vivid, palette = PaletteStyle.Vibrant)),
        Look("Sunset", base.copy(backdrop = Backdrop.Gradient, palette = PaletteStyle.Vibrant)),
        Look("Dots", base.copy(backdrop = Backdrop.Black, palette = PaletteStyle.Mono, font = "dot", weight = 900)),
        Look("Editorial", base.copy(font = "serif", palette = PaletteStyle.Muted, shape = PanelShape.Rounded, corner = 6f)),
        Look("Candy", base.copy(backdrop = Backdrop.Tonal, palette = PaletteStyle.Expressive, font = "round", weight = 900, corner = 40f)),
        Look("Outline", base.copy(backdrop = Backdrop.Outline, font = "swiss", corner = 22f)),
        Look("Night", base.copy(backdrop = Backdrop.Black, palette = PaletteStyle.Vibrant)),
        Look("Poster", base.copy(backdrop = Backdrop.Vivid, font = "condensed", weight = 900, shape = PanelShape.Rounded, corner = 0f)),
    )
}

/** Copies the outfit of [o] and keeps this widget's own content and options. */
fun WidgetConfig.wearing(o: WidgetConfig): WidgetConfig {
    // On faces that paint their own panel the shape is part of the design, e.g. a cookie clock.
    val ownShape = Registry.find(kind)?.panel == PanelMode.Own && o.shape == PanelShape.Squircle
    return copy(
        colors = o.colors, seed = o.seed, slot = o.slot, palette = o.palette, theme = o.theme, backdrop = o.backdrop, opacity = o.opacity,
        shape = if (ownShape) shape else o.shape, corner = o.corner, font = if (o.font == "flex") font else o.font, weight = o.weight,
        margin = o.margin, textShadow = o.textShadow, textColor = o.textColor, backColor = o.backColor,
    )
}
