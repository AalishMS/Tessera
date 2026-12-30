package com.aalish.tessera.core.data

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZonedDateTime

class BatteryInfo(
    val level: Int,
    val charging: Boolean,
    val tempC: Float,
    val volts: Float,
    val health: String,
    /** Minutes until full, or null when unknown or not charging. */
    val minutesToFull: Int?,
    val saver: Boolean = false,
)

/** Condition groups that the weather icons understand. */
enum class Sky(val label: String) {
    Clear("Clear"), MostlyClear("Mostly clear"), PartlyCloudy("Partly cloudy"), Cloudy("Cloudy"), Fog("Fog"), Drizzle("Drizzle"),
    Rain("Rain"), HeavyRain("Heavy rain"), Snow("Snow"), Sleet("Sleet"), Thunder("Thunderstorm")
}

@Serializable data class HourPoint(val time: Long, val temp: Double, val sky: Sky, val rainChance: Int, val day: Boolean, val wind: Double = 0.0, val uv: Double = 0.0)
@Serializable class DayPoint(val date: String, val hi: Double, val lo: Double, val sky: Sky, val rainChance: Int, val sunrise: Long, val sunset: Long, val uv: Double)

/** Temperatures are already in the user's unit; [unit] is "C" or "F". Times are epoch millis. */
@Serializable class WeatherInfo(
    val place: String,
    val unit: String,
    val temp: Double,
    val feels: Double,
    val humidity: Int,
    val wind: Double,
    val windUnit: String,
    val windDir: Int,
    val pressure: Double,
    val sky: Sky,
    val day: Boolean,
    val uv: Double,
    val aqi: Int?,
    val pm25: Double?,
    val rainNow: Double,
    /** Starts at the current hour, 48 entries. */
    val hours: List<HourPoint>,
    /** Starts today, 7 entries. */
    val days: List<DayPoint>,
    val lat: Double,
    val lon: Double,
    val updated: Long,
    val zone: String,
)

class CalEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String, val color: Int)

/** [week] is the last seven days ending today. [hours] is today's steps per hour, 24 entries. */
class StepsInfo(val today: Int, val goal: Int, val week: List<Int>, val hours: List<Int>)

class MediaInfo(
    val title: String,
    val artist: String,
    val album: String,
    val art: Bitmap?,
    /** Dominant colour of the art, if any. */
    val artSeed: Int?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val app: String,
    val pkg: String,
)

class DeviceInfo(
    val ramUsed: Long, val ramTotal: Long,
    val storageUsed: Long, val storageTotal: Long,
    val uptimeMs: Long,
    val network: String,
    val networkKind: String, // wifi, cell, none
    val model: String,
    val android: String,
    val torch: Boolean,
    /** normal, vibrate, silent */
    val ringer: String,
    val brightness: Int,
    val volume: Int,
)

class AppUse(val label: String, val pkg: String, val minutes: Int, val icon: Drawable?)

/** Minutes. [week] is the last seven days ending today. */
class ScreenTimeInfo(val today: Int, val week: List<Int>, val top: List<AppUse>, val unlocks: Int)

@Serializable data class Task(val id: String, val text: String, val done: Boolean = false, val doneAt: Long = 0)

/** An installed app chosen for a dock. [mono] is its monochrome or simplified glyph layer, when it has one. */
class AppEntry(val label: String, val pkg: String, val icon: Drawable?, val mono: Drawable?)

/**
 * One consistent picture of the world handed to a face. A null section means "not available";
 * faces should then call [com.aalish.tessera.core.draw.Scene.needs].
 */
class Snapshot(
    val now: ZonedDateTime,
    val use24h: Boolean,
    /** 1 = Monday ... 7 = Sunday. */
    val weekStart: Int = 1,
    val battery: BatteryInfo? = null,
    val weather: WeatherInfo? = null,
    val calendar: List<CalEvent>? = null,
    val steps: StepsInfo? = null,
    /** Null means no notification access; [MediaInfo.title] is blank when nothing is playing. */
    val media: MediaInfo? = null,
    val device: DeviceInfo? = null,
    val screenTime: ScreenTimeInfo? = null,
    val tasks: List<Task> = emptyList(),
    val apps: Map<String, AppEntry> = emptyMap(),
    /** When the next alarm rings, in epoch millis. Null when none is set. Any app can have set it. */
    val nextAlarm: Long? = null,
    /** True for gallery previews and the render harness. */
    val sample: Boolean = false,
) {
    val today: LocalDate get() = now.toLocalDate()

    /** Posed for a picture on a made-up date (picker images, contact sheets), so the sky may be posed too. */
    val posed: Boolean get() = sample && now.toLocalDate() != java.time.LocalDate.now(now.zone)

    fun at(t: ZonedDateTime) = Snapshot(t, use24h, weekStart, battery, weather, calendar, steps, media, device, screenTime, tasks, apps, nextAlarm, sample)

    /** Adds the apps a dock config names. */
    fun withApps(ctx: android.content.Context, cfg: com.aalish.tessera.core.model.WidgetConfig): Snapshot {
        val names = cfg.opt("apps").split(',').filter { it.isNotBlank() }.ifEmpty { Sources.usualApps(ctx) }
        val m = names.mapNotNull { p -> runCatching { Sources.app(ctx, p) }.getOrNull()?.let { p to it } }.toMap()
        return Snapshot(now, use24h, weekStart, battery, weather, calendar, steps, media, device, screenTime, tasks, apps + m, nextAlarm, sample)
    }
}
