package com.aalish.tessera.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What happens when a tap zone is pressed. */
@Serializable
sealed class Action {
    @Serializable data object None : Action()
    /** Opens this widget in the editor. */
    @Serializable data object Edit : Action()
    @Serializable data object Alarms : Action()
    /** Opens the phone's weather app, or whatever the user chose instead. To set the place, use Page("weather"). */
    @Serializable data object Weather : Action()
    @Serializable data class CalendarAt(val millis: Long) : Action()
    @Serializable data class CalendarEvent(val eventId: Long, val begin: Long, val end: Long) : Action()
    @Serializable data class App(val pkg: String) : Action()
    @Serializable data class Url(val url: String) : Action()
    /** An activity intent action string, e.g. Settings.ACTION_WIFI_SETTINGS. */
    @Serializable data class Screen(val action: String) : Action()
    /** Opens a page inside Tessera: "weather", "weather/pick", "tasks", "note", "permissions/<Need>". */
    @Serializable data class Page(val route: String) : Action()

    // Handled in the background; the widget redraws right after.
    @Serializable data class Media(val op: String) : Action()            // toggle, next, prev
    @Serializable data class SetState(val key: String, val value: String) : Action()
    /** Adds [by] to an integer state value, keeping it inside [min]..[max]. */
    @Serializable data class Bump(val key: String, val by: Int, val min: Int = 0, val max: Int = Int.MAX_VALUE) : Action()
    /** Flips a "1"/"0" state value. */
    @Serializable data class Flip(val key: String) : Action()
    /** Stores a random number from 1 to [sides] and counts the throw in "[key]_n". */
    @Serializable data class Roll(val key: String, val sides: Int) : Action()
    @Serializable data class TaskToggle(val id: String) : Action()
    /** Phone toggles: "torch", "ringer". */
    @Serializable data class Toggle(val what: String) : Action()
    @Serializable data class Refresh(val what: String) : Action()        // weather, all
    /** Focus timer: "start", "pause", "reset". */
    @Serializable data class Timer(val op: String, val minutes: Int = 25) : Action()

    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun decode(s: String): Action = runCatching { Json.decodeFromString(serializer(), s) }.getOrDefault(None)
    }
}
