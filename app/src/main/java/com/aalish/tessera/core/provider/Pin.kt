package com.aalish.tessera.core.provider

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.WidgetConfig

/** Asks the launcher to place a widget that already wears [WidgetConfig]. */
object Pin {
    fun supported(ctx: Context) = AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported

    fun request(ctx: Context, cfg: WidgetConfig): Boolean {
        val c = Updater.component(ctx, cfg.kind) ?: return false
        Store.get(ctx).setPending(cfg)
        val done = PendingIntent.getBroadcast(ctx, 9, Intent(ctx, PinnedReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(c, null, done) }.getOrDefault(false)
    }
}
