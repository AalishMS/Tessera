package com.aalish.tessera.core.provider

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.ui.EditorActivity
import com.aalish.tessera.ui.MainActivity

/** Maps [Action]s to PendingIntents. Screens open directly; everything else goes through [ActionReceiver]. */
object Taps {
    const val EXTRA_ACTION = "action"
    const val EXTRA_WIDGET = "widget"

    fun activity(ctx: Context, id: Int, a: Action): Intent? = when (a) {
        Action.Edit -> EditorActivity.edit(ctx, id)
        Action.Alarms -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        Action.Weather -> WeatherApp.intent(ctx) ?: MainActivity.page(ctx, "weather/pick", id)
        is Action.CalendarAt -> Intent(Intent.ACTION_VIEW, ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), a.millis).build())
        is Action.CalendarEvent -> Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, a.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, a.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, a.end)
        is Action.App -> ctx.packageManager.getLaunchIntentForPackage(a.pkg)
        is Action.Url -> Intent(Intent.ACTION_VIEW, Uri.parse(a.url))
        is Action.Screen -> Intent(a.action)
        is Action.Page -> MainActivity.page(ctx, a.route, id)
        else -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun isBackground(a: Action) = a is Action.Media || a is Action.SetState || a is Action.Bump || a is Action.Flip || a is Action.Roll || a is Action.TaskToggle ||
        a is Action.Toggle || a is Action.Refresh || a is Action.Timer

    private fun uri(id: Int, a: Action): Uri = Uri.Builder().scheme("tessera").authority("act").appendPath("$id").appendQueryParameter("a", a.encode()).build()

    fun pending(ctx: Context, id: Int, a: Action): PendingIntent? {
        if (a == Action.None) return null
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        if (isBackground(a)) {
            val i = Intent(ctx, ActionReceiver::class.java).setData(uri(id, a)).putExtra(EXTRA_ACTION, a.encode()).putExtra(EXTRA_WIDGET, id).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            return PendingIntent.getBroadcast(ctx, 0, i, flags)
        }
        // The weather app is looked up at the tap: by then the one there is now may be gone, or another one chosen.
        val i = if (a == Action.Weather) fillIn(id, a).setClass(ctx, RowActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else activity(ctx, id, a) ?: return null
        // External intents already carry data, so uniqueness comes from the request code instead.
        return PendingIntent.getActivity(ctx, (id.toString() + a.encode()).hashCode(), i, flags)
    }

    fun template(ctx: Context, id: Int, launches: Boolean): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        return if (launches) PendingIntent.getActivity(ctx, id, Intent(ctx, RowActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        else PendingIntent.getBroadcast(ctx, id, Intent(ctx, ActionReceiver::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), flags)
    }

    fun fillIn(id: Int, a: Action): Intent = Intent().putExtra(EXTRA_ACTION, a.encode()).putExtra(EXTRA_WIDGET, id)
}
