package com.aalish.tessera.core.data

import android.content.Context
import android.content.SharedPreferences
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.ConfigFormat
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.widgets.Registry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

@Serializable
data class Place(val name: String, val lat: Double, val lon: Double, val auto: Boolean = false)

/** A saved look the user can apply to any widget. */
@Serializable
data class SavedLook(val id: String, val name: String, @Serializable(with = ConfigFormat::class) val config: WidgetConfig)

/** Everything the app remembers. Small, synchronous and safe to call from receivers. */
class Store private constructor(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("tessera", Context.MODE_PRIVATE)
    private val json = WidgetConfig.json
    private val strMap = MapSerializer(String.serializer(), String.serializer())

    /** Bumped on every write so screens can observe changes made from the home screen. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version
    fun touch() { _version.value++ }

    // Placed widgets
    fun config(id: Int): WidgetConfig? = p.getString("cfg:$id", null)?.let { runCatching { json.decodeFromString(ConfigFormat, it) }.getOrNull() }?.let { c ->
        // A design that no longer exists turns into the one that took its place, or else into the widget's first one.
        val styles = Registry.find(c.kind)?.styles.orEmpty()
        when {
            styles.isEmpty() || styles.any { it.id == c.style } -> c
            c.kind == "air" && c.style == "bento" -> c.copy(style = "grid")
            // Two-tone had its hours over the minutes too.
            c.kind == "clock_digital" && c.style == "duo" -> c.copy(style = "stack")
            // Loose lettering became a sign, which needs a panel.
            c.kind == "words" && c.backdrop == Backdrop.Clear -> c.copy(style = styles.first().id, backdrop = Backdrop.Black)
            else -> c.copy(style = styles.first().id)
        }
    }
    fun setConfig(id: Int, c: WidgetConfig) {
        // Dates left at their default are pinned now, or "42 days to go" would stay 42 forever.
        val dates = Registry.find(c.kind)?.options.orEmpty().filterIsInstance<OptionSpec.Date>().filter { it.key !in c.options }.associate { it.key to it.default }
        edit { putString("cfg:$id", json.encodeToString(ConfigFormat, if (dates.isEmpty()) c else c.copy(options = c.options + dates))) }
    }
    /**
     * Deletes imported photos that nothing saved mentions any more. Files younger than a day stay, because they may belong
     * to an edit that is still open.
     */
    fun sweepPhotos(ctx: Context) {
        val saved = p.all.values.joinToString("\n")
        val old = System.currentTimeMillis() - 86_400_000
        File(ctx.filesDir, "photos").listFiles()?.forEach { if (it.name !in saved && it.lastModified() < old) it.delete() }
    }
    fun forget(id: Int) = edit { remove("cfg:$id"); remove("st:$id"); remove("pace:$id") }
    fun moveWidget(from: Int, to: Int) {
        val c = p.getString("cfg:$from", null); val s = p.getString("st:$from", null)
        edit { c?.let { putString("cfg:$to", it) }; s?.let { putString("st:$to", it) }; remove("cfg:$from"); remove("st:$from") }
    }

    fun state(id: Int): Map<String, String> = p.getString("st:$id", null)?.let { runCatching { json.decodeFromString(strMap, it) }.getOrNull() } ?: emptyMap()
    @Synchronized fun updateState(id: Int, f: (MutableMap<String, String>) -> Unit) {
        val m = state(id).toMutableMap(); f(m)
        edit { putString("st:$id", json.encodeToString(strMap, m)) }
    }

    fun pace(id: Int): Refresh = Refresh.entries.getOrElse(p.getInt("pace:$id", 0)) { Refresh.Daily }
    fun setPace(id: Int, r: Refresh) { if (pace(id) != r) p.edit().putInt("pace:$id", r.ordinal).apply() }

    /** Config chosen in the app and waiting for the launcher to create its widget. */
    fun setPending(c: WidgetConfig) = edit { putString("pending", json.encodeToString(ConfigFormat, c)); putLong("pendingAt", System.currentTimeMillis()) }
    fun takePending(kind: String): WidgetConfig? {
        if (System.currentTimeMillis() - p.getLong("pendingAt", 0) > 180_000) return null
        val c = p.getString("pending", null)?.let { runCatching { json.decodeFromString(ConfigFormat, it) }.getOrNull() } ?: return null
        if (c.kind != kind) return null
        edit { remove("pending"); remove("pendingAt") }
        return c
    }

    // House style: the look new widgets start with
    var house: WidgetConfig?
        get() = p.getString("house", null)?.let { runCatching { json.decodeFromString(ConfigFormat, it) }.getOrNull() }
        set(v) = edit { if (v == null) remove("house") else putString("house", json.encodeToString(ConfigFormat, v)) }

    var looks: List<SavedLook>
        get() = p.getString("looks", null)?.let { runCatching { json.decodeFromString(ListSerializer(SavedLook.serializer()), it) }.getOrNull() } ?: emptyList()
        set(v) = edit { putString("looks", json.encodeToString(ListSerializer(SavedLook.serializer()), v)) }

    // Tasks
    var tasks: List<Task>
        get() = p.getString("tasks", null)?.let { runCatching { json.decodeFromString(ListSerializer(Task.serializer()), it) }.getOrNull() } ?: emptyList()
        set(v) = edit { putString("tasks", json.encodeToString(ListSerializer(Task.serializer()), v)) }
    fun addTask(text: String) { tasks = listOf(Task(UUID.randomUUID().toString().take(8), text.trim())) + tasks }
    fun toggleTask(id: String) { tasks = tasks.map { if (it.id == id) it.copy(done = !it.done, doneAt = System.currentTimeMillis()) else it } }

    // Weather
    var place: Place?
        get() = p.getString("place", null)?.let { runCatching { json.decodeFromString(Place.serializer(), it) }.getOrNull() }
        set(v) = edit { if (v == null) remove("place") else putString("place", json.encodeToString(Place.serializer(), v)) }
    var weather: WeatherInfo?
        get() = p.getString("weather", null)?.let { runCatching { json.decodeFromString(WeatherInfo.serializer(), it) }.getOrNull() }
        set(v) = edit { if (v == null) remove("weather") else putString("weather", json.encodeToString(WeatherInfo.serializer(), v)) }
    var fahrenheit: Boolean
        get() = p.getBoolean("fahrenheit", java.util.Locale.getDefault().country in setOf("US", "BS", "BZ", "KY", "PW", "LR") &&
            // Plenty of phones outside America run in US English.
            java.util.TimeZone.getDefault().id.let { it.startsWith("America/") || it.startsWith("US/") || it.startsWith("Pacific/") || it.startsWith("Africa/Monrovia") })
        set(v) = edit { putBoolean("fahrenheit", v) }

    /** What a tap on the weather opens: "" to find out which app the phone has, "tessera" for our own page, or a package name. */
    var weatherApp: String
        get() = p.getString("weatherApp", "") ?: ""
        set(v) = edit { putString("weatherApp", v) }

    var stepGoal: Int
        get() = p.getInt("stepGoal", 8000)
        set(v) = edit { putInt("stepGoal", v) }
    var lastSeeds: String
        get() = p.getString("lastSeeds", "") ?: ""
        set(v) = p.edit().putString("lastSeeds", v).apply()

    // Raw access for the step ledger
    internal val raw get() = p

    private inline fun edit(f: SharedPreferences.Editor.() -> Unit) { p.edit().apply(f).apply(); _version.value++ }

    companion object {
        @Volatile private var it: Store? = null
        fun get(ctx: Context): Store = it ?: synchronized(this) { it ?: Store(ctx.applicationContext).also { s -> it = s } }
    }
}
