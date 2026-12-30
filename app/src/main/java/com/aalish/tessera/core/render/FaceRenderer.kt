package com.aalish.tessera.core.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.aalish.tessera.core.color.WColors
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.draw.LiveSink
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.model.ColorSource
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.ThemeMode
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.widgets.Registry
import kotlin.math.round

/** Wallpaper facts every render needs. */
class Ambient(
    val seed: Int, val dark: Boolean, val wallpaperIsLight: Boolean,
    /** The wallpaper's distinct colours, strongest first. */
    val seeds: List<Int> = listOf(seed),
    val systemSeed: Int = seed,
) {
    fun with(dark: Boolean) = Ambient(seed, dark, wallpaperIsLight, seeds, systemSeed)
}

/** Runs a widget face against a canvas. Shared by the launcher, the in-app previews and the render harness. */
object FaceRenderer {
    fun colors(cfg: WidgetConfig, ambient: Ambient): WColors {
        val seed = when (cfg.colors) {
            ColorSource.Custom -> cfg.seed
            ColorSource.System -> ambient.systemSeed
            ColorSource.Wallpaper -> ambient.seeds.getOrElse(cfg.slot) { ambient.seed }
        }
        val dark = when (cfg.theme) {
            ThemeMode.Auto -> ambient.dark
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
        }
        return WColors.resolve(cfg, seed, dark, ambient.wallpaperIsLight)
    }

    /** Draws at [pxPerDp] into a [widthPx] x [heightPx] area of [canvas]. Returns the scene for its description. */
    fun draw(
        ctx: Context, canvas: Canvas, widthPx: Float, heightPx: Float, pxPerDp: Float,
        cfg: WidgetConfig, d: Snapshot, state: Map<String, String>, ambient: Ambient, sink: LiveSink? = null,
    ): Scene {
        val spec = Registry.get(cfg.kind)
        // Whole pixels, so a face that snaps to its own origin also lands on the screen's grid.
        val m = round(cfg.margin * pxPerDp)
        val u = pxPerDp * cfg.scale
        val n = canvas.save()
        canvas.translate(m, m)
        canvas.scale(u, u)
        val scene = Scene(ctx, canvas, (widthPx - 2 * m) / u, (heightPx - 2 * m) / u, u, m, m, cfg, colors(cfg, ambient), d, state, sink)
        try {
            if (spec.panel == PanelMode.Full && spec.styles.none { it.id == scene.style && it.bare }) scene.panel()
            spec.draw(scene)
        } finally {
            canvas.restoreToCount(n)
        }
        return scene
    }

    fun bitmap(ctx: Context, widthPx: Int, heightPx: Int, pxPerDp: Float, cfg: WidgetConfig, d: Snapshot, state: Map<String, String>, ambient: Ambient, sink: LiveSink? = null): Pair<Bitmap, Scene> {
        val b = Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        b.density = Bitmap.DENSITY_NONE
        return b to draw(ctx, Canvas(b), widthPx.toFloat(), heightPx.toFloat(), pxPerDp, cfg, d, state, ambient, sink)
    }
}
