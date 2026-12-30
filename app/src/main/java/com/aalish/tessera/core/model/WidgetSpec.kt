package com.aalish.tessera.core.model

import com.aalish.tessera.core.draw.Scene

enum class Category(val label: String) {
    Time("Clocks"), Calendar("Dates"), Weather("Weather"), Health("Body"), Phone("Phone"), Media("Media"), Personal("Personal"), Mix("Mixes")
}

/** Data a face reads. The updater loads only what the placed widgets need. */
enum class Need { Battery, Weather, Calendar, Steps, Media, Device, ScreenTime, Tasks, Apps, Alarm }

/** How often the bitmap must be redrawn. Text drawn with [Scene.clock] ticks by itself and needs none. */
enum class Refresh { Daily, Hourly, Quarter, Minute }

/** [bare] styles paint the whole widget themselves, so the usual panel is left out. */
class StyleSpec(val id: String, val label: String, val bare: Boolean = false)

/** A setting that only this widget has. Values are stored as strings in [WidgetConfig.options]. */
sealed class OptionSpec(val key: String, val label: String) {
    /** Styles named in [except] start the other way round. */
    class Toggle(key: String, label: String, val default: Boolean, private val except: Set<String> = emptySet()) : OptionSpec(key, label) {
        fun startsOn(style: String) = default != (style in except)
    }
    class Choice(key: String, label: String, val choices: List<Pair<String, String>>, val default: String) : OptionSpec(key, label)
    class Text(key: String, label: String, val default: String, val hint: String = "", val lines: Int = 1) : OptionSpec(key, label)
    class Slider(key: String, label: String, val min: Int, val max: Int, val default: Int, val unit: String = "") : OptionSpec(key, label)
    /** Stored as yyyy-MM-dd. */
    class Date(key: String, label: String, val default: String) : OptionSpec(key, label)
    /** Stored as comma-separated IANA zone ids. */
    class Zones(key: String, label: String, val max: Int, val default: String) : OptionSpec(key, label)
    /** Stored as an absolute path, or several joined with '|'. */
    class Photos(key: String, label: String, val max: Int) : OptionSpec(key, label)
    /** Stored as comma-separated package names. */
    class Apps(key: String, label: String, val max: Int) : OptionSpec(key, label)
    /** Several of [choices] (id, label, icon), in the order they were picked. Stored as comma-separated ids. */
    class Pick(key: String, label: String, val choices: List<Triple<String, String, String>>, val max: Int, val default: String) : OptionSpec(key, label)
}

/** Who paints the backdrop. */
enum class PanelMode {
    /** The engine paints one panel over the whole widget before [WidgetSpec.draw]. */
    Full,
    /** The face paints its own panels with [Scene.panel], e.g. bento tiles or a round clock. */
    Own,
}

class WidgetSpec(
    val id: String,
    val name: String,
    val category: Category,
    /** One plain sentence shown in the gallery. */
    val blurb: String,
    /** Default size in launcher cells. */
    val cols: Int,
    val rows: Int,
    val minCols: Int = 1,
    val minRows: Int = 1,
    val styles: List<StyleSpec>,
    val options: List<OptionSpec> = emptyList(),
    val needs: Set<Need> = emptySet(),
    val refresh: Refresh = Refresh.Daily,
    val panel: PanelMode = PanelMode.Full,
    /** Whether the display font choice changes this face. */
    val usesFont: Boolean = true,
    val defaults: (WidgetConfig) -> WidgetConfig = { it },
    val draw: Scene.() -> Unit,
) {
    fun newConfig(style: String? = null): WidgetConfig = defaults(WidgetConfig(kind = id, style = style ?: styles.first().id))
}
