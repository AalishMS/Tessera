package com.aalish.tessera.widgets.world

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.data.WeatherInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private const val WHITE = 0xFFFFFFFF.toInt()

/** Stable pseudo-random number in 0..1, so the sky looks the same on every redraw. */
private fun rnd(i: Int, salt: Int): Float {
    val v = sin(i * 12.9898 + salt * 78.233) * 43758.5453
    return (v - Math.floor(v)).toFloat()
}

/** Night, twilight or day, and how far the sun or moon is along its path (0..1). */
internal class SkyClock(val phase: Int, val t: Float) {
    val night get() = phase == 0
    val twilight get() = phase == 1
}

internal fun Scene.skyClock(wx: WeatherInfo): SkyClock {
    val today = wx.days.firstOrNull() ?: return SkyClock(if (wx.day) 2 else 0, 0.4f)
    val now = d.now.toInstant().toEpochMilli()
    val sr = today.sunrise
    val ss = today.sunset
    val dayMs = 86_400_000L
    val edge = 35 * 60_000L
    val isDay = now in sr..ss
    val t = when {
        isDay -> (now - sr).toFloat() / (ss - sr).coerceAtLeast(1)
        now > ss -> (now - ss).toFloat() / (sr + dayMs - ss).coerceAtLeast(1)
        else -> (now - (ss - dayMs)).toFloat() / (sr - (ss - dayMs)).coerceAtLeast(1)
    }
    val phase = when { abs(now - sr) < edge || abs(now - ss) < edge -> 1; isDay -> 2; else -> 0 }
    return SkyClock(phase, t.coerceIn(0f, 1f))
}

private fun overcast(sky: Sky) = sky.ordinal >= Sky.Cloudy.ordinal

/** Sky gradient, zenith first. */
internal fun skyColors(sky: Sky, phase: Int): IntArray {
    fun of(a: Long, b: Long, c: Long) = intArrayOf(a.toInt(), b.toInt(), c.toInt())
    val grey = overcast(sky)
    return when (phase) {
        0 -> if (grey) of(0xFF0D101B, 0xFF1A2032, 0xFF2D354B) else of(0xFF050919, 0xFF0F173F, 0xFF29306C)
        1 -> if (grey) of(0xFF2E3450, 0xFF675F7C, 0xFFA98684) else of(0xFF242668, 0xFF87498C, 0xFFF29660)
        else -> when (sky) {
            Sky.Thunder, Sky.HeavyRain -> of(0xFF232A40, 0xFF3A445F, 0xFF566180)
            Sky.Fog -> of(0xFF667283, 0xFF8892A2, 0xFFA9B1BC)
            Sky.Snow, Sky.Sleet -> of(0xFF5F7393, 0xFF8799B6, 0xFFB1BFD3)
            Sky.Rain, Sky.Drizzle -> of(0xFF394861, 0xFF586B8B, 0xFF7E90AD)
            Sky.Cloudy -> of(0xFF4A6083, 0xFF748BAD, 0xFFA2B3CB)
            else -> of(0xFF155DCB, 0xFF3B8DEB, 0xFF82C2FF)
        }
    }
}

private fun cloudShape(x: Float, y: Float, k: Float) = Path().apply {
    addRoundRect(RectF(x - 0.5f * k, y - 0.04f * k, x + 0.5f * k, y + 0.31f * k), 0.175f * k, 0.175f * k, Path.Direction.CW)
    addCircle(x - 0.19f * k, y - 0.03f * k, 0.2f * k, Path.Direction.CW)
    addCircle(x + 0.11f * k, y - 0.06f * k, 0.25f * k, Path.Direction.CW)
}

/**
 * Paints the sky for [wx] and the time of day into the user's panel shape: gradient, stars, sun or the real
 * moon phase, clouds, weather and a line of hills. The sun, moon and bright clouds stay inside [art], so white
 * text anywhere else stays readable.
 */
internal fun Scene.paintSky(wx: WeatherInfo, art: RectF) {
    val k = skyClock(wx)
    val sky = wx.sky
    val cols = skyColors(sky, k.phase)
    val grey = overcast(sky)
    val o = cfg.opacity.coerceIn(0.35f, 1f)
    clipped(shapePath()) {
        rect(full(), 0, shader = linear(0f, 0f, 0f, h * 0.82f, cols[0].alpha(o), cols[1].alpha(o), cols[2].alpha(o)))
        val horizon = h * 0.7f

        // Stars.
        if (k.night && !grey) {
            val n = (w * h / 900f).toInt().coerceIn(8, 70)
            for (i in 0 until n) {
                val sx = rnd(i, 1) * w
                val sy = rnd(i, 2) * horizon * 0.95f
                circle(sx, sy, 0.45f + rnd(i, 3) * 0.75f, WHITE.alpha(0.3f + rnd(i, 4) * 0.6f))
            }
        }

        // Sun or moon travels an arc inside the art area.
        val r = (min(s, art.height() * 2.2f) * 0.095f).coerceIn(6f, 26f)
        val x0 = art.left + r * 1.6f
        val x1 = art.right - r * 2.2f
        val base = min(art.bottom, horizon)
        val topY = art.top + r + 9
        val ox = lerp(x0, x1, k.t)
        val oy = base - sin(k.t * PI).toFloat() * (base - topY)
        val orbShown = !grey || sky == Sky.Cloudy || sky == Sky.Fog
        if (orbShown) {
            if (k.night) {
                circle(ox, oy, r * 3.2f, 0, radial(ox, oy, r * 3.2f, WHITE.alpha(0.2f), WHITE.alpha(0.06f), WHITE.alpha(0f), stops = floatArrayOf(0.2f, 0.55f, 1f)))
                moonDisc(ox, oy, r * 0.92f, if (d.sample) 128.0 else moonElongation(d.now), cfg.flag("south", wx.lat < 0), halo = false)
            } else {
                val warm = if (k.twilight) 0xFFFFC48A.toInt() else 0xFFFFF1B8.toInt()
                val dim = if (grey) 0.45f else 1f
                circle(ox, oy, r * 4.6f, 0, radial(ox, oy, r * 4.6f, warm.alpha(0.5f * dim), warm.alpha(0.16f * dim), warm.alpha(0f), stops = floatArrayOf(0.12f, 0.5f, 1f)))
                circle(ox, oy, r, 0, radial(ox - r * 0.2f, oy - r * 0.25f, r * 1.4f, WHITE.alpha(dim), (if (k.twilight) 0xFFFFB35C.toInt() else 0xFFFFD86B.toInt()).alpha(dim)))
            }
        }

        // Clouds.
        val tint = when { k.night -> 0xFF98A4CC.toInt(); k.twilight -> 0xFFFFDCCB.toInt(); grey -> 0xFFE6ECF5.toInt(); else -> WHITE }
        fun cloud(x: Float, y: Float, kw: Float, a: Float, keepIn: Boolean = false) {
            var cw = min(kw * w, h * 1.5f * kw + 30f)
            var px = x
            var py = y
            if (keepIn) {
                cw = minOf(cw, art.width() * 0.8f, art.height() * 1.25f)
                px = x.coerceIn(art.left + cw * 0.5f, maxOf(art.left + cw * 0.5f, art.right - cw * 0.42f))
                py = y.coerceIn(art.top + cw * 0.32f, maxOf(art.top + cw * 0.32f, art.bottom - cw * 0.33f))
            }
            path(cloudShape(px, py, cw), 0, linear(0f, py - cw * 0.3f, 0f, py + cw * 0.31f, tint.alpha(a), tint.alpha(a * 0.62f)))
        }
        val night = if (k.night) 0.5f else 1f
        when (sky) {
            Sky.Clear -> Unit
            Sky.MostlyClear -> cloud(ox + r * 3.4f, oy + r * 2.4f, 0.24f, 0.8f * night, true)
            Sky.PartlyCloudy -> {
                cloud(ox - r * 3.2f, oy + r * 2.9f, 0.22f, 0.5f * night, true)
                cloud(ox + r * 2.6f, oy + r * 1.5f, 0.34f, 0.92f * night, true)
            }
            else -> {
                cloud(w * 0.97f, h * 0.14f, 0.3f, 0.16f * night)
                cloud(w * 0.34f, h * 0.2f, 0.34f, 0.2f * night)
                cloud(w * 0.72f, h * 0.32f, 0.44f, 0.36f * night)
            }
        }

        // Falling weather.
        when (sky) {
            Sky.Drizzle, Sky.Rain, Sky.HeavyRain, Sky.Thunder, Sky.Sleet -> {
                val heavy = sky == Sky.HeavyRain || sky == Sky.Thunder
                val n = (w * h / (if (heavy) 520f else if (sky == Sky.Drizzle) 1300f else 800f)).toInt().coerceIn(6, 110)
                val len = if (sky == Sky.Drizzle) 5f else if (heavy) 12f else 9f
                for (i in 0 until n) {
                    val rx = rnd(i, 5) * (w + 20)
                    val ry = rnd(i, 6) * h * 0.92f
                    line(rx, ry, rx - len * 0.3f, ry + len, 1.1f, WHITE.alpha(0.14f + rnd(i, 7) * 0.2f))
                }
            }
            Sky.Snow -> {
                val n = (w * h / 800f).toInt().coerceIn(6, 100)
                for (i in 0 until n) circle(rnd(i, 5) * w, rnd(i, 6) * h * 0.95f, 0.8f + rnd(i, 7) * 1.3f, WHITE.alpha(0.35f + rnd(i, 8) * 0.5f))
            }
            Sky.Fog -> for (i in 0 until 4) {
                val fy = h * (0.3f + i * 0.13f)
                rect(RectF(-10f, fy, w + 10, fy + h * 0.07f), 0, shader = linear(0f, 0f, w, 0f, WHITE.alpha(0f), WHITE.alpha(0.2f), WHITE.alpha(0.08f), WHITE.alpha(0.22f), WHITE.alpha(0f)))
            }
            else -> Unit
        }

        // Hills close the scene and give the text something dark to sit on.
        val deep = 0xFF0A1424.toInt()
        fun hill(pts: List<Pair<Float, Float>>, color: Int) {
            val p = Shapes.smooth(pts.map { (fx, fy) -> fx * w to horizon + fy * h })
            p.lineTo(w + 2, h + 2); p.lineTo(-2f, h + 2); p.close()
            path(p, color.alpha(o))
        }
        hill(listOf(-0.02f to 0.06f, 0.18f to 0.0f, 0.42f to 0.07f, 0.68f to 0.01f, 0.86f to 0.05f, 1.02f to 0.02f), mix(cols[2], deep, if (k.phase == 2) 0.42f else 0.6f))
        hill(listOf(-0.02f to 0.13f, 0.24f to 0.17f, 0.52f to 0.1f, 0.8f to 0.15f, 1.02f to 0.09f), mix(cols[2], deep, if (k.phase == 2) 0.62f else 0.8f))
        rect(RectF(0f, h * 0.45f, w, h), 0, shader = linear(0f, h * 0.45f, 0f, h, 0, 0x47000000))
    }
    val whole = full()
    val rr = (min(s, art.height() * 2.2f) * 0.095f).coerceIn(6f, 26f)
    val sx = lerp(art.left + rr * 1.6f, art.right - rr * 2.2f, k.t)
    val sy = min(art.bottom, h * 0.7f).let { it - sin(k.t * PI).toFloat() * (it - art.top - rr - 9) }
    when {
        sky == Sky.Snow -> motion(Anim.Snow, whole, WHITE.alpha(0.8f))
        sky in setOf(Sky.Rain, Sky.HeavyRain, Sky.Thunder, Sky.Drizzle, Sky.Sleet) -> motion(Anim.Rain, whole, WHITE.alpha(0.5f))
        sky == Sky.Clear && k.phase == 2 && rr >= 10 -> motion(Anim.Rays, RectF(sx - rr * 1.7f, sy - rr * 1.7f, sx + rr * 1.7f, sy + rr * 1.7f), 0xFFFFF1B8.toInt().alpha(0.7f))
    }
}

/** Scene: the sky itself is the icon, with the numbers set in white on top. */
internal fun Scene.sceneFace(wx: WeatherInfo) {
    val ink = Ink(WHITE, WHITE.alpha(0.86f), WHITE.alpha(0.6f))
    val a = box
    val place = cfg.flag("place", true)
    val t = deg(wx.temp)
    when {
        w < 110 -> {
            paintSky(wx, RectF(0f, 0f, w, h * (if (h >= 150) 0.5f else 0.52f)))
            if (h >= 150) wxSmall(wx, ink, icon = false)
            else temp(wx.temp, cx, h * 0.72f, fit(t, w - 18, min(s * 0.24f, 22f), 600), ink.text, Align.Center, 600)
        }
        h < 112 -> {
            val roomy = a.width() >= 240
            val size = fit(t, a.width() * (if (roomy) 0.3f else 0.4f), min(a.height() * 0.58f, 44f), 500)
            paintSky(wx, RectF(if (roomy) w * 0.6f else a.left + measure(t, size, 500, show(size)) + 8, 0f, w, h))
            val tw = temp(wx.temp, a.left + 2 - size * 0.04f, cy, size, ink.text)
            if (roomy) {
                val x = a.left + tw + 16
                text(wx.sky.label, x, cy - 3, shrink(wx.sky.label, w * 0.58f - x, 15.5f, 600, floor = 12.5f), ink.text, weight = 600, maxW = w * 0.58f - x)
                if (place) text(wx.place, x, cy + 15, 12.5f, ink.dim, maxW = w * 0.58f - x) else hiLo(wx, x, cy + 15, 12.5f, color = ink.dim)
            }
        }
        wideCard(a) -> {
            paintSky(wx, RectF(w * 0.46f, 0f, w, h * 0.7f))
            if (place) placeRow(wx, a.left, a.top + 11, a.width() * 0.5f, refresh = true, ink = ink)
            val size = fit(t, a.width() * 0.42f, min(a.height() * 0.38f, 84f), 500)
            val dh = digitH(size, 500)
            val tw = temp(wx.temp, a.left - size * 0.045f, a.bottom - dh / 2, size, ink.text)
            val x = a.left + tw + 12
            text(wx.sky.label, x, a.bottom - 19, 16f, ink.text, weight = 600, maxW = a.right - x)
            hiLo(wx, x, a.bottom, 13f, color = ink.dim)
            if (a.height() >= 250) text("Feels like ${deg(wx.feels)}", a.left, a.bottom - dh - 14, 13.5f, ink.dim, weight = 500)
        }
        else -> {
            val size = fit(t, a.width() * 0.8f, min(a.height() * 0.3f, 64f), 500)
            val dh = digitH(size, 500)
            val textTop = a.bottom - 24 - dh - 26
            paintSky(wx, RectF(w * 0.12f, if (place) a.top + 16 else 0f, w, textTop))
            if (place) placeRow(wx, a.left, a.top + 11, a.width() * 0.7f, refresh = a.width() >= 180, ink = ink)
            hiLo(wx, a.left, a.bottom, 12.5f, color = ink.dim)
            temp(wx.temp, a.left - size * 0.045f, a.bottom - 24 - dh / 2, size, ink.text)
            text(wx.sky.label, a.left, a.bottom - 24 - dh - 10, 14f, ink.text, weight = 600, maxW = a.width())
        }
    }
}
