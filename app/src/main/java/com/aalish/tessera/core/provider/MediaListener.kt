package com.aalish.tessera.core.provider

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import com.aalish.tessera.core.color.toOklch
import com.aalish.tessera.core.data.MediaInfo
import com.aalish.tessera.core.data.enabledListener
import com.aalish.tessera.core.model.Need
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Exists only because Android ties media-session access to notification access. It never reads notifications.
 * While bound it also keeps the process warm, so the battery and minute faces can follow live events.
 */
class MediaListener : NotificationListenerService() {
    private var sessions: MediaSessionManager? = null
    private val tracked = HashMap<MediaController, MediaController.Callback>()
    private var pending: Job? = null

    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { list -> track(list.orEmpty()) }

    override fun onListenerConnected() {
        val m = getSystemService(MediaSessionManager::class.java)
        sessions = m
        val me = ComponentName(this, MediaListener::class.java)
        runCatching { m.addOnActiveSessionsChangedListener(onSessions, me, Handler(Looper.getMainLooper())); track(m.getActiveSessions(me)) }
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(onSessions)
        track(emptyList())
    }

    private fun track(list: List<MediaController>) {
        tracked.forEach { (c, cb) -> c.unregisterCallback(cb) }
        tracked.clear()
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = changed()
                override fun onPlaybackStateChanged(state: PlaybackState?) = changed()
                override fun onSessionDestroyed() = changed()
            }
            c.registerCallback(cb, Handler(Looper.getMainLooper())); tracked[c] = cb
        }
        changed()
    }

    /** Players send bursts of updates per track change; draw once when they settle. */
    private fun changed() {
        pending?.cancel()
        val app = applicationContext
        pending = Updater.scope.launch {
            delay(220)
            val now = current(app)
            // The cover often arrives after the title, and it is a new bitmap every time, so it counts by its colour.
            val key = now?.let { "${it.title}|${it.artist}|${it.album}|${it.playing}|${it.durationMs}|${it.artSeed}|${it.pkg}" }
            if (key == lastKey) return@launch
            lastKey = key
            Updater.update(app) { Need.Media in it.spec.needs }
        }
    }

    companion object {
        private var lastKey: String? = null
        fun component(ctx: Context) = ComponentName(ctx, MediaListener::class.java)
        fun allowed(ctx: Context) = component(ctx).enabledListener(ctx)

        private fun controller(ctx: Context): MediaController? {
            val l = runCatching { ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(component(ctx)) }.getOrNull().orEmpty()
            return l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull { it.metadata != null } ?: l.firstOrNull()
        }

        fun current(ctx: Context): MediaInfo? {
            if (!allowed(ctx)) return null
            val c = controller(ctx)
            val m = c?.metadata
            val st = c?.playbackState
            val art = m?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) }?.soft(640)
            val label = c?.packageName?.let { p -> runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull() }.orEmpty()
            fun s(vararg k: String) = k.firstNotNullOfOrNull { m?.getText(it)?.toString()?.takeIf(String::isNotBlank) }.orEmpty()
            return MediaInfo(
                title = s(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE), artist = s(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                album = s(MediaMetadata.METADATA_KEY_ALBUM), art = art, artSeed = art?.let(::seedOf), playing = st?.state == PlaybackState.STATE_PLAYING || st?.state == PlaybackState.STATE_BUFFERING,
                positionMs = st?.let(::positionNow) ?: 0, durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0, app = label, pkg = c?.packageName.orEmpty(),
            )
        }

        /** Players report a position now and then; while playing it has moved on since. */
        private fun positionNow(st: PlaybackState): Long {
            val at = st.position.coerceAtLeast(0)
            if (st.state != PlaybackState.STATE_PLAYING || st.lastPositionUpdateTime <= 0) return at
            return at + ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong().coerceAtLeast(0)
        }

        fun command(ctx: Context, op: String) {
            val t = controller(ctx)?.transportControls
            if (t != null) when (op) {
                "next" -> t.skipToNext()
                "prev" -> t.skipToPrevious()
                else -> if (controller(ctx)?.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
            } else {
                // No session: a media key still wakes the last player on most phones.
                val am = ctx.getSystemService(AudioManager::class.java)
                val k = when (op) { "next" -> KeyEvent.KEYCODE_MEDIA_NEXT; "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE }
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k))
            }
        }

        private fun Bitmap.soft(max: Int): Bitmap {
            val b = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
            val k = max.toFloat() / maxOf(b.width, b.height)
            return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
        }

        /** Most characteristic colour: hue buckets weighted by colourfulness, so a small vivid shape beats a big grey sky. */
        fun seedOf(b: Bitmap): Int {
            val s = Bitmap.createScaledBitmap(b, 36, 36, true)
            val px = IntArray(36 * 36).also { s.getPixels(it, 0, 36, 0, 0, 36, 36) }
            val score = DoubleArray(24); val best = IntArray(24); val top = DoubleArray(24)
            for (p in px) {
                val o = p.toOklch()
                if (o.c < 0.03 || o.l < 0.2 || o.l > 0.96) continue
                val i = (o.h / 15).toInt().coerceIn(0, 23)
                score[i] += o.c
                val v = o.c * (1 - kotlin.math.abs(o.l - 0.65))
                if (v > top[i]) { top[i] = v; best[i] = p }
            }
            val i = score.indices.maxBy { score[it] }
            return if (score[i] > 0) best[i] else 0xFF808080.toInt()
        }
    }
}

/** Listeners that work only while the process happens to be alive; cheap extra freshness. */
object LiveEvents {
    fun register(app: Context) {
        val r = object : BroadcastReceiver() {
            private var level = -1
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val now = i.getIntExtra("level", 0) * 10 + if (i.getIntExtra("plugged", 0) != 0) 1 else 0
                        if (level != -1 && now != level) Updater.scope.launch { Updater.update(app) { Need.Battery in it.spec.needs } }
                        level = now
                    }
                    Intent.ACTION_TIME_TICK -> async { Updater.onMinute(app) }
                    Intent.ACTION_WALLPAPER_CHANGED, Intent.ACTION_SCREEN_ON -> Updater.scope.launch { delay(if (i.action == Intent.ACTION_SCREEN_ON) 0 else 700); Updater.tick(app) }
                }
            }
        }
        @Suppress("DEPRECATION")
        val f = IntentFilter().apply { addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_WALLPAPER_CHANGED) }
        app.registerReceiver(r, f)
        runCatching {
            android.app.WallpaperManager.getInstance(app).addOnColorsChangedListener({ _, which ->
                if (which and android.app.WallpaperManager.FLAG_SYSTEM != 0) Updater.scope.launch { delay(150); Updater.update(app); com.aalish.tessera.core.data.Store.get(app).touch() }
            }, Handler(Looper.getMainLooper()))
        }
    }
}
