package com.aalish.tessera.core.data

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import com.aalish.tessera.core.color.luminance
import com.aalish.tessera.core.color.toOklch
import com.aalish.tessera.core.render.Ambient
import kotlin.math.abs
import kotlin.math.min

/** Reads the wallpaper's colours. Works on every launcher and OEM skin, no permission needed. */
object Ambience {
    private const val FALLBACK = 0xFF4F7CFF.toInt()

    fun read(ctx: Context): Ambient {
        val night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val colors = runCatching { WallpaperManager.getInstance(ctx).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
        val system = runCatching { ctx.getColor(android.R.color.system_accent1_500) }.getOrDefault(FALLBACK)
        val seeds = colors?.let(::rank).orEmpty().ifEmpty { listOf(system) }
        val light = colors?.let { it.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0 || it.primaryColor.toArgb().luminance() > 0.52 } ?: false
        return Ambient(seeds.first(), night, light, seeds, system)
    }

    /** Orders colours by how much they look like "the colour of this wallpaper": colourful first, near-duplicates dropped. */
    private fun rank(c: WallpaperColors): List<Int> {
        val raw = ArrayList<Int>()
        // mainColors carries more than three on some versions; fall back to the public trio.
        listOfNotNull(c.primaryColor, c.secondaryColor, c.tertiaryColor).forEach { raw += it.toArgb() }
        runCatching {
            @Suppress("UNCHECKED_CAST")
            (WallpaperColors::class.java.getMethod("getMainColors").invoke(c) as? List<android.graphics.Color>)?.forEach { raw += it.toArgb() }
        }
        val scored = raw.distinct().mapIndexed { i, v ->
            val o = v.toOklch()
            val midTone = 1 - abs(o.l - 0.62) * 0.9
            v to (min(o.c, 0.2) * 5 * midTone + 0.35 / (i + 1))
        }.sortedByDescending { it.second }.map { it.first }
        val out = ArrayList<Int>()
        for (v in scored) {
            val o = v.toOklch()
            val dup = out.any { e ->
                val x = e.toOklch()
                val dh = abs(x.h - o.h).let { min(it, 360 - it) }
                (dh < 22 && abs(x.c - o.c) < 0.06) || (x.c < 0.015 && o.c < 0.015)
            }
            if (!dup) out += v
            if (out.size == 5) break
        }
        return out
    }

    fun fingerprint(a: Ambient) = a.seeds.joinToString(",") + "/${a.wallpaperIsLight}/${a.systemSeed}"
}
