package com.aalish.tessera.core.provider

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.aalish.tessera.core.data.Ambience
import com.aalish.tessera.core.data.Sources
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.ColorSource
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.core.render.RemoteRenderer
import com.aalish.tessera.widgets.Registry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class Placed(val id: Int, val spec: WidgetSpec, val config: WidgetConfig, val pace: Refresh)

/** Redraws placed widgets and keeps the schedule for the next redraw. */
object Updater {
    private const val TAG = "Tessera"
    private val lock = Mutex()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun component(ctx: Context, kind: String): ComponentName? = PROVIDERS[kind]?.let { ComponentName(ctx, it.java) }

    fun placed(ctx: Context): List<Placed> {
        val m = AppWidgetManager.getInstance(ctx)
        val store = Store.get(ctx)
        return Registry.all.flatMap { sp ->
            val c = component(ctx, sp.id) ?: return@flatMap emptyList()
            m.getAppWidgetIds(c).map { Placed(it, sp, store.config(it) ?: sp.newConfig(), maxOf(sp.refresh, store.pace(it))) }
        }
    }

    /** Gives a brand-new widget its look: the one designed in the app, or the house style. */
    fun adopt(ctx: Context, id: Int, kind: String) {
        val store = Store.get(ctx)
        if (store.config(id) != null) return
        store.setConfig(id, store.takePending(kind) ?: styled(ctx, Registry.get(kind)))
    }

    /** A fresh config for [spec] wearing the user's saved house style. */
    fun styled(ctx: Context, spec: WidgetSpec, style: String? = null): WidgetConfig {
        val base = spec.newConfig(style)
        return Store.get(ctx).house?.let { base.wearing(it) } ?: base
    }

    fun launchUpdate(ctx: Context, ids: Collection<Int>? = null, then: () -> Unit = {}) {
        val app = ctx.applicationContext
        scope.launch { try { update(app, ids) } finally { then() } }
    }

    suspend fun update(ctx: Context, ids: Collection<Int>? = null, filter: (Placed) -> Boolean = { true }) = lock.withLock {
        val all = placed(ctx)
        val work = all.filter { (ids == null || it.id in ids) && filter(it) }
        if (work.isNotEmpty()) {
            val store = Store.get(ctx)
            val m = AppWidgetManager.getInstance(ctx)
            val ambient = Ambience.read(ctx)
            val needs = work.flatMap { it.spec.needs }.toSet()
            val apps = work.filter { Need.Apps in it.spec.needs }.flatMap { p -> p.config.opt("apps").split(',').filter { it.isNotBlank() } }.toSet()
            val snap = Sources.snapshot(ctx, needs, apps)
            for (p in work) {
                try {
                    val out = RemoteRenderer.build(ctx, p.id, p.config, m.getAppWidgetOptions(p.id), snap, store.state(p.id), ambient)
                    m.updateAppWidget(p.id, out.views)
                    store.setPace(p.id, out.pace)
                } catch (e: Throwable) {
                    Log.e(TAG, "Could not draw ${p.spec.id}/${p.config.style} #${p.id}", e)
                }
            }
            if (ids == null) store.lastSeeds = Ambience.fingerprint(ambient)
        }
        schedule(ctx)
    }

    /** When the next tick is owed, or 0 if this process has not worked that out yet. */
    @Volatile private var due = 0L

    /**
     * Ticks if one is owed. The alarm from [schedule] and Android's own minute broadcast both come here. OxygenOS lets
     * even an exact alarm run up to 45 seconds late, which leaves a clock a minute behind. The broadcast is on time but
     * only reaches a running app, so the alarm is what starts it.
     */
    suspend fun onMinute(ctx: Context) {
        val early = synchronized(this) {
            val now = System.currentTimeMillis()
            if (now < due - 500) return
            (due - now).also { due = now + CLAIM }
        }
        delay(early) // never draw the minute that is about to end
        tick(ctx)
    }

    /** Long enough to finish a tick, short enough that the next minute runs even if this one failed. */
    private const val CLAIM = 10_000L

    /** Redraws what went stale, or everything if the wallpaper colours moved. */
    suspend fun tick(ctx: Context) {
        due = System.currentTimeMillis() + CLAIM
        val store = Store.get(ctx)
        val now = ZonedDateTime.now()
        val recolour = Ambience.fingerprint(Ambience.read(ctx)) != store.lastSeeds
        val missed = now.toLocalDate().toString() != store.raw.getString("lastDay", "") || Duration.between(java.time.Instant.ofEpochMilli(store.raw.getLong("lastTick", 0)), now.toInstant()).toMinutes() > 20
        store.raw.edit().putString("lastDay", now.toLocalDate().toString()).putLong("lastTick", System.currentTimeMillis()).apply()
        if (recolour || missed) { update(ctx); return }
        update(ctx) { p ->
            when (p.pace) {
                Refresh.Minute -> true
                Refresh.Quarter -> now.minute % 15 == 0
                Refresh.Hourly -> now.minute == 0
                Refresh.Daily -> now.hour == 0 && now.minute == 0
            }
        }
    }

    /**
     * Uses a non-waking alarm: it never wakes a sleeping phone, and fires the moment the screen comes back,
     * which is exactly when a stale widget would be noticed.
     */
    fun schedule(ctx: Context, all: List<Placed> = placed(ctx)) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, TickReceiver::class.java).setAction("tick"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (all.isEmpty()) { am.cancel(pi); due = Long.MAX_VALUE; return }
        var pace = all.maxOf { it.pace }
        // Following the wallpaper needs a regular look at it, as Android does not tell sleeping apps it changed.
        if (pace < Refresh.Quarter && all.any { it.config.colors != ColorSource.Custom }) pace = Refresh.Quarter
        val now = ZonedDateTime.now()
        val next = when (pace) {
            Refresh.Minute -> now.plusMinutes(1).withSecond(0).withNano(0)
            Refresh.Quarter -> now.withSecond(0).withNano(0).let { it.plusMinutes(15L - it.minute % 15) }
            Refresh.Hourly -> now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
            Refresh.Daily -> LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
        }
        // Another redraw can get here while a late tick is still owed. Keep that one, or its minute is skipped.
        val at = synchronized(this) {
            if (due !in 1..System.currentTimeMillis()) due = next.toInstant().toEpochMilli()
            due
        }
        if (am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, at, pi) else am.set(AlarmManager.RTC, at, pi)
    }
}
