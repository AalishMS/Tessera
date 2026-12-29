package com.aalish.tessera.core.model

/** What happens when a tap zone is pressed. */
sealed class Action {
    data object None : Action()
    /** Opens this widget in the editor. */
    data object Edit : Action()
    data object Alarms : Action()
    data class CalendarAt(val millis: Long) : Action()
    data class CalendarEvent(val eventId: Long, val begin: Long, val end: Long) : Action()
    data class App(val pkg: String) : Action()
    data class Url(val url: String) : Action()
    /** An activity intent action string, e.g. Settings.ACTION_WIFI_SETTINGS. */
    data class Screen(val action: String) : Action()
    /** Opens a page inside Tessera: "weather", "tasks", "note", "permissions/<Need>". */
    data class Page(val route: String) : Action()

    // Handled in the background; the widget redraws right after.
    data class Media(val op: String) : Action()            // toggle, next, prev
    data class SetState(val key: String, val value: String) : Action()
    /** Adds [by] to an integer state value, keeping it inside [min]..[max]. */
    data class Bump(val key: String, val by: Int, val min: Int = 0, val max: Int = Int.MAX_VALUE) : Action()
    /** Flips a "1"/"0" state value. */
    data class Flip(val key: String) : Action()
    data class TaskToggle(val id: String) : Action()
    /** Phone toggles: "torch", "ringer". */
    data class Toggle(val what: String) : Action()
    data class Refresh(val what: String) : Action()        // weather, all
    /** Focus timer: "start", "pause", "reset". */
    data class Timer(val op: String, val minutes: Int = 25) : Action()
}
