package com.aalish.tessera.core.provider

import android.app.Activity
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import com.aalish.tessera.core.data.Sources
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.data.Weather
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.work.Jobs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Runs [block] off the main thread while keeping the broadcast alive. */
internal fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val r = goAsync()
    Updater.scope.launch { try { block() } catch (e: Throwable) { android.util.Log.e("Tessera", "receiver", e) } finally { runCatching { r?.finish() } } }
}

abstract class FaceProvider(private val kind: String) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { Updater.adopt(ctx, it, kind) }
        Jobs.ensure(ctx)
        async { Updater.update(ctx.applicationContext, ids.toList()) }
    }
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: Bundle) {
        Updater.adopt(ctx, id, kind)
        async { Updater.update(ctx.applicationContext, listOf(id)) }
    }
    override fun onDeleted(ctx: Context, ids: IntArray) { val s = Store.get(ctx); ids.forEach { s.forget(it) } }
    override fun onRestored(ctx: Context, old: IntArray, new: IntArray) {
        val s = Store.get(ctx)
        old.zip(new).forEach { (a, b) -> s.moveWidget(a, b) }
        async { Updater.update(ctx.applicationContext, new.toList()) }
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) = async { Updater.onMinute(ctx.applicationContext) }
}

/** Boot, app update, clock and language changes: everything on screen may be wrong, so redraw it all. An alarm only concerns the clocks. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext
        if (i.action == AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) { async { Updater.update(app) { Need.Alarm in it.spec.needs } }; return }
        Jobs.ensure(ctx)
        async { Updater.update(app) }
    }
}

/** The launcher reports the id of a widget pinned from inside the app. */
class PinnedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (id > 0) Toast.makeText(ctx, "Added to your home screen", Toast.LENGTH_SHORT).show()
        if (id > 0) async { Updater.update(ctx.applicationContext, listOf(id)); Store.get(ctx).touch() }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val a = Action.decode(i.getStringExtra(Taps.EXTRA_ACTION) ?: return)
        val id = i.getIntExtra(Taps.EXTRA_WIDGET, 0)
        val app = ctx.applicationContext
        async { run(app, id, a) }
    }

    companion object {
        suspend fun run(ctx: Context, id: Int, a: Action) {
            val store = Store.get(ctx)
            when (a) {
                is Action.SetState -> store.updateState(id) { it[a.key] = a.value }
                is Action.Bump -> store.updateState(id) { it[a.key] = ((it[a.key]?.toIntOrNull() ?: 0) + a.by).coerceIn(a.min, a.max).toString() }
                is Action.Flip -> store.updateState(id) { if (it[a.key] == "1") it.remove(a.key) else it[a.key] = "1" }
                is Action.Roll -> store.updateState(id) { it[a.key] = "${(1..a.sides).random()}"; it["${a.key}_n"] = "${(it["${a.key}_n"]?.toIntOrNull() ?: 0) + 1}" }
                is Action.TaskToggle -> { store.toggleTask(a.id); Updater.update(ctx) { Need.Tasks in it.spec.needs }; return }
                is Action.Media -> { MediaListener.command(ctx, a.op); return }
                is Action.Refresh -> { Weather.refresh(ctx, force = true); Updater.update(ctx) { a.what == "all" || Need.Weather in it.spec.needs }; return }
                is Action.Timer -> timer(ctx, store, id, a)
                is Action.Toggle -> { toggle(ctx, a.what); Updater.update(ctx) { Need.Device in it.spec.needs }; return }
                else -> return
            }
            Updater.update(ctx, listOf(id))
        }

        private fun timer(ctx: Context, store: Store, id: Int, a: Action.Timer) {
            val now = SystemClock.elapsedRealtime()
            store.updateState(id) { s ->
                when (a.op) {
                    "start" -> {
                        val left = s["left"]?.toLongOrNull()?.takeIf { it > 0 } ?: (a.minutes * 60_000L)
                        s["running"] = "1"; s["end"] = "${now + left}"; s.remove("left")
                        Jobs.focusAlarm(ctx, id, now + left)
                    }
                    "pause" -> { s["left"] = "${((s["end"]?.toLongOrNull() ?: now) - now).coerceAtLeast(0)}"; s["running"] = "0"; Jobs.focusAlarm(ctx, id, null) }
                    "done" -> { s["running"] = "0"; s.remove("end"); s.remove("left"); s["done"] = "${(s["done"]?.toIntOrNull() ?: 0) + 1}" }
                    else -> { s["running"] = "0"; s.remove("end"); s.remove("left"); Jobs.focusAlarm(ctx, id, null) }
                }
            }
            if (a.op == "done") Jobs.focusDone(ctx)
        }

        private suspend fun toggle(ctx: Context, what: String) {
            when (what) {
                "torch" -> {
                    val cm = ctx.getSystemService(CameraManager::class.java)
                    val cam = Sources.torchCamera(cm) ?: return
                    val on = Sources.torchOn(ctx)
                    runCatching { cm.setTorchMode(cam, !on) }
                    delay(120)
                }
                "ringer" -> {
                    val am = ctx.getSystemService(AudioManager::class.java)
                    runCatching { am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }
                    delay(80)
                }
            }
        }
    }
}

/** Invisible hop for list rows that open a screen: launchers may start activities, background receivers may not. */
class RowActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val a = Action.decode(intent.getStringExtra(Taps.EXTRA_ACTION).orEmpty())
        val i = Taps.activity(this, intent.getIntExtra(Taps.EXTRA_WIDGET, 0), a)
        if (i != null) runCatching { startActivity(i) }.onFailure { Toast.makeText(this, "No app can open this", Toast.LENGTH_SHORT).show() }
        finish()
    }
}
