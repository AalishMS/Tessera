package com.aalish.tessera.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable enum class ColorSource(val label: String) { Wallpaper("Wallpaper"), System("System accent"), Custom("Custom") }

@Serializable enum class PaletteStyle(val label: String) {
    Tonal("Tonal"), Vibrant("Vibrant"), Expressive("Expressive"), Faithful("True"), Muted("Muted"), Mono("Mono")
}

@Serializable enum class ThemeMode(val label: String) { Auto("Auto"), Light("Light"), Dark("Dark") }

@Serializable enum class Backdrop(val label: String) {
    Solid("Solid"), Tonal("Tonal"), Vivid("Vivid"), Gradient("Gradient"), Glass("Glass"), Outline("Outline"), Clear("Transparent"), Black("Black")
}

@Serializable enum class PanelShape(val label: String) {
    Rounded("Rounded"), Squircle("Squircle"), Pill("Pill"), Circle("Circle"), Cookie("Cookie"), Clover("Clover"), Flower("Flower"), Arch("Arch"), Ticket("Ticket")
}

/** Everything that defines how one placed widget looks and behaves. */
@Serializable
data class WidgetConfig(
    val kind: String,
    val style: String = "",
    val colors: ColorSource = ColorSource.Wallpaper,
    val seed: Int = 0xFF4F7CFF.toInt(),
    /** Which of the wallpaper's colours to follow, strongest first. */
    val slot: Int = 0,
    val palette: PaletteStyle = PaletteStyle.Tonal,
    val theme: ThemeMode = ThemeMode.Auto,
    val backdrop: Backdrop = Backdrop.Solid,
    /** Backdrop opacity, 0-1. */
    val opacity: Float = 1f,
    val shape: PanelShape = PanelShape.Squircle,
    /** Corner radius in dp for [PanelShape.Rounded] and [PanelShape.Squircle]. */
    val corner: Float = 28f,
    val font: String = "flex",
    /** 0 lets the face choose; otherwise a 100-900 weight for display text. */
    val weight: Int = 0,
    /** Content zoom, 0.7-1.5. */
    val scale: Float = 1f,
    /** Extra inset around the panel in dp, for people who want air between widgets. */
    val margin: Float = 0f,
    val textShadow: Boolean = true,
    val textColor: Int? = null,
    val backColor: Int? = null,
    /** "" = the face's own tap behaviour, "none", "edit", or "app:<package>". */
    val tap: String = "",
    val options: Map<String, String> = emptyMap(),
) {
    fun opt(key: String, default: String = ""): String = options[key] ?: default
    fun flag(key: String, default: Boolean = false): Boolean = options[key]?.let { it == "1" } ?: default
    fun num(key: String, default: Int = 0): Int = options[key]?.toIntOrNull() ?: default
    fun with(key: String, value: String): WidgetConfig = copy(options = options + (key to value))

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
