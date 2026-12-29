package com.aalish.tessera.core.work

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aalish.tessera.R
import com.aalish.tessera.core.data.Ambience
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.data.Weather
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.provider.ActionReceiver
import com.aalish.tessera.core.provider.Taps
import com.aalish.tessera.core.provider.Updater
import java.time.Duration
import java.util.concurrent.TimeUnit

class WeatherWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        if (Updater.placed(applicationContext).none { Need.Weather in it.spec.needs }) return Result.success()
        val r = Weather.refresh(applicationContext)
        Updater.update(applicationContext) { Need.Weather in it.spec.needs }
        return if (r.isSuccess) Result.success() else Result.retry()
    }
}

/** Woken by the system's theme setting, which most Android 12+ phones rewrite when the wallpaper changes. */
class PaletteWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        if (Ambience.fingerprint(Ambience.read(applicationContext)) != Store.get(applicationContext).lastSeeds) Updater.update(applicationContext)
        Jobs.watchPalette(applicationContext)
        return Result.success()
    }
}

object Jobs {
    fun ensure(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork("weather", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES).setConstraints(net).build())
        watchPalette(ctx, ExistingWorkPolicy.KEEP)
    }

    fun watchPalette(ctx: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
        val c = Constraints.Builder()
            .addContentUriTrigger(Settings.Secure.getUriFor("theme_customization_overlay_packages"), true)
            .setTriggerContentUpdateDelay(Duration.ofMillis(300)).setTriggerContentMaxDelay(Duration.ofSeconds(2)).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("palette", policy, OneTimeWorkRequestBuilder<PaletteWorker>().setConstraints(c).build())
    }

    /** Rings when a focus session ends, even if the phone sleeps. Pass null to cancel. */
    fun focusAlarm(ctx: Context, widget: Int, at: Long?) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val i = Intent(ctx, ActionReceiver::class.java).setAction("focus$widget").putExtra(Taps.EXTRA_ACTION, (Action.Timer("done") as Action).encode()).putExtra(Taps.EXTRA_WIDGET, widget)
        val pi = PendingIntent.getBroadcast(ctx, widget, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (at == null) am.cancel(pi)
        else if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
    }

    fun focusDone(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("focus", "Focus timer", NotificationManager.IMPORTANCE_HIGH))
        if (!nm.areNotificationsEnabled()) return
        nm.notify(41, NotificationCompat.Builder(ctx, "focus").setSmallIcon(R.drawable.ic_stat).setContentTitle("Focus session finished").setContentText("Time for a break.").setAutoCancel(true).build())
    }
}
