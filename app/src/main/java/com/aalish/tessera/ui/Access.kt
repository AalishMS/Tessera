package com.aalish.tessera.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.aalish.tessera.core.data.Sources
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.provider.MediaListener

/** One switch in the phone that a group of widgets depends on. */
class Access(
    val need: Need?, val icon: String, val title: String, val why: String,
    /** Runtime permission, when a normal dialog can grant it. */
    val permission: String? = null,
    /** Settings screen, when only the user can grant it there. */
    val screen: ((Context) -> Intent)? = null,
    val granted: (Context) -> Boolean,
) {
    companion object {
        private fun Context.self() = Uri.parse("package:$packageName")
        val all = listOf(
            Access(Need.Calendar, "calendar_month", "Calendar", "Shows events in Agenda, Month and At a glance.", Manifest.permission.READ_CALENDAR) { Sources.granted(it, Manifest.permission.READ_CALENDAR) },
            Access(Need.Steps, "footprint", "Steps", "Reads the phone's own step counter.", Manifest.permission.ACTIVITY_RECOGNITION) { Sources.granted(it, Manifest.permission.ACTIVITY_RECOGNITION) },
            Access(Need.Media, "music_note", "Now playing", "Android files music controls under notification access. Tessera never reads your notifications.",
                screen = { Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MediaListener.component(it).flattenToString()) }) { MediaListener.allowed(it) },
            Access(Need.ScreenTime, "hourglass_top", "Screen time", "Adds up how long apps were open today.", screen = { Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, it.self()) }) { Sources.hasUsageAccess(it) },
        )
        val upkeep = buildList {
            add(Access(null, "bolt", "Stay fresh in the background", "Some phones freeze apps you have not opened lately, which leaves clocks behind. This exempts Tessera.",
                screen = { Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, it.self()) }) { it.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(it.packageName) })
            if (Build.VERSION.SDK_INT < 33) add(Access(null, "schedule", "Turn over on the minute", "Lets clocks change exactly on time.",
                screen = { Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, it.self()) }) { it.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() })
            else add(Access(null, "notifications", "Focus timer alerts", "Tells you when a focus session ends.", "android.permission.POST_NOTIFICATIONS") { it.getSystemService(NotificationManager::class.java).areNotificationsEnabled() })
        }

        /** What still stands between [needs] and real data. */
        fun missing(ctx: Context, needs: Set<Need>): Access? = all.firstOrNull { it.need in needs && !it.granted(ctx) }
        fun needsPlace(ctx: Context, needs: Set<Need>) = Need.Weather in needs && Store.get(ctx).place == null
    }
}
