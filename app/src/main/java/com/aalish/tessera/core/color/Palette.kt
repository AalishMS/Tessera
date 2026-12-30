package com.aalish.tessera.core.color

import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.PaletteStyle
import com.aalish.tessera.core.model.WidgetConfig

/** One hue/chroma pair that can be asked for any tone. */
class Ramp(val hue: Double, val chroma: Double) {
    private val cache = HashMap<Int, Int>()
    operator fun get(tone: Int): Int = cache.getOrPut(tone) { toneColor(hue, chroma, tone.toDouble()) }
}

/** Five tonal ramps grown from a single seed colour. */
class Palette(val seed: Int, val style: PaletteStyle) {
    val a1: Ramp
    val a2: Ramp
    val a3: Ramp
    val n1: Ramp
    val n2: Ramp
    /** Quieter accent for large tinted surfaces. */
    val deep: Ramp

    init {
        val s = seed.toOklch()
        // Greys have no meaningful hue; keep them grey instead of inventing one.
        val grey = s.c < 0.012
        val c = if (grey) s.c else s.c
        fun r(dh: Double, ch: Double) = Ramp((s.h + dh + 360) % 360, if (grey) minOf(ch, 0.012) else ch)
        when (style) {
            PaletteStyle.Tonal -> {
                a1 = r(0.0, c.coerceIn(0.085, 0.13)); a2 = r(8.0, 0.045); a3 = r(62.0, 0.085)
                n1 = r(0.0, 0.007); n2 = r(0.0, 0.016)
            }
            PaletteStyle.Vibrant -> {
                a1 = r(0.0, c.coerceAtLeast(0.2)); a2 = r(18.0, 0.12); a3 = r(48.0, 0.16)
                n1 = r(0.0, 0.014); n2 = r(0.0, 0.028)
            }
            PaletteStyle.Expressive -> {
                a1 = r(0.0, 0.16); a2 = r(110.0, 0.12); a3 = r(-75.0, 0.15)
                n1 = r(14.0, 0.014); n2 = r(14.0, 0.03)
            }
            PaletteStyle.Muted -> {
                a1 = r(0.0, 0.038); a2 = r(10.0, 0.022); a3 = r(50.0, 0.035)
                n1 = r(0.0, 0.004); n2 = r(0.0, 0.009)
            }
            PaletteStyle.Mono -> {
                a1 = Ramp(s.h, 0.0); a2 = Ramp(s.h, 0.0); a3 = Ramp(s.h, 0.0); n1 = Ramp(s.h, 0.0); n2 = Ramp(s.h, 0.0)
            }
            PaletteStyle.Faithful -> {
                a1 = r(0.0, c); a2 = r(0.0, c * 0.5); a3 = r(30.0, c * 0.8)
                n1 = r(0.0, minOf(c, 0.006)); n2 = r(0.0, minOf(c, 0.014))
            }
        }
        deep = Ramp(a1.hue, a1.chroma * 0.5)
    }
}

/**
 * Resolved colour roles for one widget. Widget faces use only these, so every face works on every
 * backdrop, in light and dark, with any seed.
 */
class WColors(
    val dark: Boolean,
    /** True when the wallpaper shows through and nothing opaque sits behind the content. */
    val clear: Boolean,
    /** Backdrop fill (already includes opacity). */
    val bg: Int,
    val border: Int?,
    val text: Int,
    /** Secondary text, still readable at 11dp. */
    val dim: Int,
    /** Tertiary marks: inactive ticks, disabled glyphs. Not for text people must read. */
    val faint: Int,
    /** Unfilled part of rings and bars. */
    val track: Int,
    /** Raised inner tile on top of the backdrop. */
    val tile: Int,
    val accent: Int,
    val onAccent: Int,
    val soft: Int,
    val onSoft: Int,
    val accent2: Int,
    val onAccent2: Int,
    val soft2: Int,
    val onSoft2: Int,
    val accent3: Int,
    val onAccent3: Int,
    val soft3: Int,
    val onSoft3: Int,
    /** The one thing on the widget that should catch the eye: today, the live end of a bar, one digit. Use it once. */
    val pop: Int,
    val onPop: Int,
    val good: Int,
    val warn: Int,
    val bad: Int,
    val palette: Palette,
) {
    companion object {
        private fun shift(color: Int, tone: Double) = color.toOklch().let { toneColor(it.h, it.c, tone) }

        fun resolve(cfg: WidgetConfig, seed: Int, dark: Boolean, wallpaperIsLight: Boolean): WColors {
            val p = Palette(seed, cfg.palette)
            val see = cfg.backdrop == Backdrop.Clear || cfg.backdrop == Backdrop.Outline ||
                (cfg.backdrop == Backdrop.Glass && cfg.opacity < 0.55f)
            // On see-through backdrops the wallpaper decides legibility unless the user forced a mode.
            val d = when {
                cfg.backdrop == Backdrop.Black -> true
                see && cfg.theme == com.aalish.tessera.core.model.ThemeMode.Auto -> !wallpaperIsLight
                else -> dark
            }
            val o = cfg.opacity
            var text = if (d) p.n1[95] else p.n1[10]
            var dim = if (d) p.n2[78] else p.n2[36]
            var track = if (d) p.n2[30] else p.n2[86]
            var tile = if (d) p.n2[20] else p.n2[91]
            var faint = if (d) p.n2[42] else p.n2[72]
            var accent = if (d) p.a1[80] else p.a1[44]
            var onAccent = if (d) p.a1[16] else p.a1[99]
            var soft = if (d) p.a1[30] else p.a1[88]
            var onSoft = if (d) p.a1[92] else p.a1[18]
            var accent2 = if (d) p.a2[80] else p.a2[42]
            var soft2 = if (d) p.a2[28] else p.a2[90]
            var accent3 = if (d) p.a3[80] else p.a3[44]
            var soft3 = if (d) p.a3[30] else p.a3[89]
            val bg: Int
            var border: Int? = null
            when (cfg.backdrop) {
                Backdrop.Solid -> bg = (if (d) p.n1[11] else p.n1[98]).alpha(o)
                Backdrop.Black -> {
                    bg = 0xFF000000.toInt().alpha(o)
                    track = p.n2[20]; tile = p.n2[12]
                }
                Backdrop.Tonal -> {
                    bg = (if (d) p.deep[19] else p.a1[91]).alpha(o)
                    track = if (d) p.deep[33] else p.a1[80]
                    tile = if (d) p.deep[27] else p.a1[96]
                    faint = if (d) p.deep[48] else p.a1[66]
                    text = if (d) p.a1[95] else p.a1[12]
                    dim = if (d) p.deep[80] else p.deep[34]
                    soft = if (d) p.a1[36] else p.a1[80]
                    onSoft = if (d) p.a1[95] else p.a1[14]
                    soft2 = if (d) p.a2[36] else p.a2[82]
                    soft3 = if (d) p.a3[36] else p.a3[82]
                }
                Backdrop.Glass -> {
                    bg = (if (d) p.n2[14] else p.n1[98]).alpha(o)
                    border = (if (d) 0xFFFFFFFF.toInt() else 0xFFFFFFFF.toInt()).alpha(if (d) 0.16f else 0.55f)
                }
                Backdrop.Outline -> {
                    bg = 0
                    border = (if (d) p.a1[86] else p.a1[30]).alpha(0.85f)
                }
                Backdrop.Clear -> bg = 0
            }
            if (cfg.backdrop == Backdrop.Glass || see) {
                val ink = if (d) 0xFFFFFFFF.toInt() else p.n1[8]
                text = ink
                dim = ink.alpha(0.78f)
                faint = ink.alpha(0.42f)
                track = ink.alpha(if (d) 0.22f else 0.16f)
                tile = ink.alpha(if (d) 0.13f else 0.09f)
                accent = if (d) p.a1[86] else p.a1[34]
                accent2 = if (d) p.a2[86] else p.a2[34]
                accent3 = if (d) p.a3[86] else p.a3[34]
                onAccent = if (d) p.a1[14] else p.a1[98]
                soft = accent.alpha(0.26f)
                soft2 = accent2.alpha(0.26f)
                soft3 = accent3.alpha(0.26f)
                onSoft = ink
            }
            if (cfg.grain != Grain.Smooth && cfg.palette == PaletteStyle.Mono) {
                // A lit cell is simply lit; greys are for what is off.
                accent = text; onAccent = if (d) p.n1[8] else p.n1[98]
                // Dots cover only part of the letter, so dim text needs more light to read the same.
                if (!see && cfg.grain == Grain.Dots) dim = if (d) p.n1[82] else p.n1[32]
                if (!see) { faint = if (d) p.n1[34] else p.n1[76]; track = if (d) p.n1[if (cfg.backdrop == Backdrop.Black) 19 else 24] else p.n1[87] }
            }
            val pop = when (val want = cfg.pop) {
                null -> accent
                WidgetConfig.POP_WALLPAPER -> seed.toOklch().let { toneColor(it.h, if (it.c < 0.012) it.c else it.c.coerceIn(0.16, 0.22), if (d) 66.0 else 50.0) }
                // Across the colour wheel: yellow on navy, blue on peach. Without a colour to oppose, a warm red.
                WidgetConfig.POP_CONTRAST -> seed.toOklch().let { toneColor(if (it.c < 0.012) 28.0 else (it.h + 180) % 360, 0.18, if (d) 80.0 else 50.0) }
                // The picked colour itself, moved only as far as it takes to stand off the panel.
                else -> want.tone().let { t -> if (d && t < 50) shift(want, 58.0) else if (!d && t > 62) shift(want, 54.0) else want }
            }
            cfg.textColor?.let { t ->
                text = t; dim = t.alpha(0.76f); faint = t.alpha(0.4f)
            }
            var fill = bg
            cfg.backColor?.takeIf { cfg.backdrop != Backdrop.Clear && cfg.backdrop != Backdrop.Outline }?.let { fill = it.alpha(o) }
            fun on(c: Int, r: Ramp) = if (c.tone() > 58) r[14] else r[98]
            return WColors(
                dark = d, clear = see, bg = fill, border = border,
                text = text, dim = dim, faint = faint, track = track, tile = tile,
                accent = accent, onAccent = onAccent, soft = soft, onSoft = onSoft,
                accent2 = accent2, onAccent2 = on(accent2, p.a2), soft2 = soft2, onSoft2 = if (see || cfg.backdrop == Backdrop.Glass) text else on(soft2, p.a2),
                accent3 = accent3, onAccent3 = on(accent3, p.a3), soft3 = soft3, onSoft3 = if (see || cfg.backdrop == Backdrop.Glass) text else on(soft3, p.a3),
                pop = pop, onPop = if (pop.tone() > 62) 0xFF0B0B0C.toInt() else 0xFFFFFFFF.toInt(),
                good = toneColor(150.0, 0.13, if (d) 78.0 else 46.0),
                warn = toneColor(72.0, 0.14, if (d) 80.0 else 52.0),
                bad = toneColor(25.0, 0.17, if (d) 72.0 else 48.0),
                palette = p,
            )
        }
    }
}
