package com.aalish.tessera.ui

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.aalish.tessera.core.data.Ambience
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.data.Sources
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.provider.Updater
import com.aalish.tessera.core.render.Ambient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Wallpaper colours and live data shared by every preview on screen. */
@Stable
class World(private val ctx: Context, ambient: Ambient) {
    var ambient by mutableStateOf(ambient)
    /** Real readings, exactly what a placed widget gets. */
    var real by mutableStateOf(Snapshot(java.time.ZonedDateTime.now(), android.text.format.DateFormat.is24HourFormat(ctx)))
    /** Real readings with believable stand-ins wherever something is missing. */
    var shop by mutableStateOf(SampleData.snapshot(ctx, use24h = android.text.format.DateFormat.is24HourFormat(ctx)))
    /** Changes whenever previews must be redrawn. */
    var version by mutableIntStateOf(0)

    val cache = object : LruCache<Any, ImageBitmap>(72 * 1024 * 1024) {
        override fun sizeOf(key: Any, v: ImageBitmap) = v.width * v.height * 4
    }

    suspend fun reload() {
        val r = Sources.snapshot(ctx, Need.entries.toSet())
        val s = SampleData.snapshot(ctx, r.now, r.use24h)
        val m = r.media?.takeIf { it.title.isNotBlank() }
        ambient = Ambience.read(ctx)
        real = r
        shop = Snapshot(r.now, r.use24h, r.weekStart, r.battery ?: s.battery, r.weather ?: s.weather, r.calendar?.takeIf { c -> c.any { it.end > System.currentTimeMillis() } } ?: s.calendar,
            r.steps?.takeIf { it.today > 200 } ?: s.steps, m ?: s.media, r.device ?: s.device, r.screenTime?.takeIf { it.today > 5 } ?: s.screenTime, r.tasks.ifEmpty { s.tasks }, r.apps, r.nextAlarm ?: s.nextAlarm, sample = true)
        version++
    }

    fun recolor() { ambient = Ambience.read(ctx); version++ }
}

val LocalWorld = staticCompositionLocalOf<World> { error("No World") }

/** Off-main renderer for previews; two threads keep scrolling smooth without heating the phone. */
val RenderPool = Executors.newFixedThreadPool(2) { r -> Thread(r, "faces").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()

@Composable
fun rememberWorld(): World {
    val ctx = LocalContext.current
    val night = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val world = remember { World(ctx.applicationContext, Ambience.read(ctx)) }
    LaunchedEffect(night) { world.recolor() }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { world.reload() }
        Store.get(ctx).version.drop(1).collect { withContext(Dispatchers.Default) { delay(60); world.reload() } }
    }
    LifecycleResumeEffect(Unit) {
        val h = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() { Updater.scope.launch { world.reload() }; h.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000 + 40) }
        }
        h.postDelayed(tick, 250)
        onPauseOrDispose { h.removeCallbacks(tick) }
    }
    DisposableEffect(Unit) {
        val wm = WallpaperManager.getInstance(ctx)
        val l = WallpaperManager.OnColorsChangedListener { _, _ -> world.recolor() }
        runCatching { wm.addOnColorsChangedListener(l, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { wm.removeOnColorsChangedListener(l) } }
    }
    return world
}
