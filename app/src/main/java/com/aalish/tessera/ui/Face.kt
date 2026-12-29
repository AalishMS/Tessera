package com.aalish.tessera.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.widgets.Registry
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class FaceKey(val cfg: WidgetConfig, val w: Int, val h: Int, val state: Map<String, String>?, val fp: String, val v: Int)

/**
 * A widget preview drawn by the same code as the home screen.
 * [state] null means shop-window mode with sample data; pass the widget's own state to show it exactly as placed.
 * [zoom] scales the picture without changing what is drawn, for thumbnails.
 * The previous picture stays up while a new one renders, so dragging a slider never flickers.
 */
@Composable
fun Face(cfg: WidgetConfig, width: Dp, height: Dp, modifier: Modifier = Modifier, state: Map<String, String>? = null, ambient: Ambient? = null, seconds: Boolean = false, zoom: Float = 1f) {
    val world = LocalWorld.current
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val amb = ambient ?: world.ambient
    val w = (width.value * density).toInt().coerceAtLeast(1)
    val h = (height.value * density).toInt().coerceAtLeast(1)
    var sec by remember { mutableIntStateOf(0) }
    var ticking by remember(cfg.style) { mutableStateOf(false) }
    if (seconds && ticking) LaunchedEffect(Unit) { while (true) { delay(1000 - System.currentTimeMillis() % 1000); sec++ } }
    val key = FaceKey(cfg, w, h, state, "${amb.seed}${amb.dark}${amb.wallpaperIsLight}", world.version * 100_000 + sec % 100_000)
    var shown by remember { mutableStateOf<ImageBitmap?>(world.cache.get(key)) }
    LaunchedEffect(key) {
        world.cache.get(key)?.let { shown = it; return@LaunchedEffect }
        val snap = if (state == null) world.shop else world.real
        shown = withContext(RenderPool) {
            val live = if (seconds) snap.at(java.time.ZonedDateTime.now()) else snap
            val apps = if (com.aalish.tessera.core.model.Need.Apps in Registry.get(cfg.kind).needs) live.withApps(ctx, cfg) else live
            val (b, scene) = FaceRenderer.bitmap(ctx, w, h, density, cfg, apps, state ?: emptyMap(), amb)
            if (seconds) ticking = scene.hasSeconds
            b.asImageBitmap().also { it.prepareToDraw(); if (!seconds) world.cache.put(key, it) }
        }
    }
    val m = modifier.size(width * zoom, height * zoom)
    shown?.let { Image(it, Registry.get(cfg.kind).name, m, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium) }
        ?: androidx.compose.foundation.layout.Box(m)
}
