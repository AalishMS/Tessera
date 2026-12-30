package com.aalish.tessera.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.contentOrNull

@Serializable enum class ColorSource(val label: String) { Wallpaper("Wallpaper"), System("System accent"), Custom("Custom") }

@Serializable enum class PaletteStyle(val label: String) {
    Tonal("Tonal"), Vibrant("Vibrant"), Expressive("Expressive"), Faithful("True"), Muted("Muted"), Mono("Mono")
}

@Serializable enum class ThemeMode(val label: String) { Auto("Auto"), Light("Light"), Dark("Dark") }

@OptIn(ExperimentalSerializationApi::class)
@Serializable enum class Backdrop(val label: String) {
    Solid("Solid"),
    /** Widgets saved with the old Vivid and Gradient materials come back as this. */
    @JsonNames("Vivid", "Gradient") Tonal("Tonal"),
    Glass("Glass"), Outline("Outline"), Clear("Transparent"), Black("Black")
}

/** What marks are made of. Dots and Pixels put text, rings, bars, icons and pictures on a grid. */
@Serializable enum class Grain(val label: String) { Smooth("Smooth"), Dots("Dots"), Pixels("Pixels") }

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
    val grain: Grain = Grain.Smooth,
    /** The colour of the one thing that stands out. Null uses the accent, [POP_WALLPAPER] the wallpaper's own colour, [POP_CONTRAST] its opposite. */
    val pop: Int? = null,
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
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        /** Not a colour anyone can pick, since it is fully transparent. */
        const val POP_WALLPAPER = 0
        const val POP_CONTRAST = 1
        const val POP_RED = 0xFFFF3B2F.toInt()
    }
}

/** Reads and writes saved configs. Ones from before [Grain] existed get the grain their font was standing in for. */
object ConfigFormat : JsonTransformingSerializer<WidgetConfig>(WidgetConfig.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement {
        if (element !is JsonObject || "grain" in element) return element
        fun str(k: String) = (element[k] as? JsonPrimitive)?.contentOrNull
        return when (str("font")) {
            "dot" -> JsonObject(element + ("grain" to JsonPrimitive("Dots")) + ("weight" to JsonPrimitive(0)) +
                if (str("palette") == "Mono") mapOf("pop" to JsonPrimitive(WidgetConfig.POP_RED)) else emptyMap())
            "pixel" -> JsonObject(element + ("grain" to JsonPrimitive("Pixels")) + ("weight" to JsonPrimitive(0)))
            else -> element
        }
    }
}
