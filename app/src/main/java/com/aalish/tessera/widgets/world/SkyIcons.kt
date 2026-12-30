package com.aalish.tessera.widgets.world

import android.graphics.Color.WHITE
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.draw.SKY_LARGE
import com.aalish.tessera.core.draw.SKY_SMALL
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.drawSprite
import com.aalish.tessera.core.model.WidgetConfig
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max

/**
 * Tessera's own weather icons. Every [Sky] has a day and a night drawing.
 *
 * Flat shapes with a clean gap where one passes in front of another. The colour set picks deeper tones on light surfaces, so
 * a cloud never disappears into a white panel. The mono set is built from colour roles: clouds in the text colour, sun,
 * moon and rain in the accent.
 *
 * [size] is the side of the square the icon sits in, centred on [cx],[cy]. [onLight] overrides the guess about
 * what is behind the icon, for faces that paint their own backdrop.
 *
 * In dots and pixels it is a hand-made sprite in the text colour. [pop] colours its sun, moon, bolt or one drop: leave it
 * out for a single big sky ([skyPop]), and pass c.text (or c.dim) where something else on the widget pops.
 */
fun Scene.sky(sky: Sky, day: Boolean, cx: Float, cy: Float, size: Float, mono: Boolean = false, onLight: Boolean? = null, pop: Int? = null) {
    if (size <= 0f) return
    if (grainy) {
        sprite(inked(art(sky, day, size >= 44f)), cx, cy, size * 0.96f, pop = pop ?: skyPop(sky), inside = cloudInside)
        return
    }
    val n = canvas.save()
    canvas.translate(cx, cy)
    canvas.scale(size, size)
    try {
        SkyPainter(this, size, mono, onLight ?: lightBehind).draw(sky, day)
    } finally {
        canvas.restoreToCount(n)
    }
}

private val WET = setOf(Sky.Drizzle, Sky.Rain, Sky.HeavyRain, Sky.Sleet, Sky.Snow)

/**
 * What pops in a sky. The automatic contrast colour could make the sun teal, so there pixel art gets a yellow sun and blue
 * rain. A colour the user picked always wins.
 */
internal fun Scene.skyPop(sky: Sky = Sky.Clear): Int = when {
    !blocky || cfg.pop != WidgetConfig.POP_CONTRAST -> c.pop
    sky in WET -> rgb(if (lightBehind) 0xFF2F7DE6 else 0xFF57A8FF)
    else -> rgb(if (lightBehind) 0xFFFF9F0A else 0xFFFFC233)
}

/** On paper a cloud is an outline with a light body; filled with ink it would look like a rock. */
private val Scene.cloudInside get() = if (!lightBehind) c.text else if (blocky) WHITE else mix(c.text, c.bg, 0.72f)

private val outlined = ConcurrentHashMap<Sprite, Sprite>()

private fun Scene.inked(s: Sprite): Sprite = if (!lightBehind) s else outlined.getOrPut(s) {
    fun cloud(i: Int, j: Int) = (s.rows.getOrNull(j)?.getOrNull(i) ?: '.').let { it == '#' || it == '+' }
    Sprite(*s.rows.mapIndexed { j, r ->
        String(CharArray(r.length) { i -> if (r[i] == '#' && cloud(i - 1, j) && cloud(i + 1, j) && cloud(i, j - 1) && cloud(i, j + 1)) 'w' else r[i] })
    }.toTypedArray())
}

private val lit = ConcurrentHashMap<Sprite, Sprite>()

/** The hand-made sprite. Snow and fog are drawn without a loud part, so one flake or one bank of fog is picked for it. */
private fun art(sky: Sky, day: Boolean, large: Boolean): Sprite {
    val s = (if (large) SKY_LARGE else SKY_SMALL).getValue(if (day) sky.name else "${sky.name}_night")
    if (sky != Sky.Snow && sky != Sky.Fog || s.rows.any { 'o' in it }) return s
    return lit.getOrPut(s) {
        val seen = HashSet<Pair<Int, Int>>()
        val parts = ArrayList<List<Pair<Int, Int>>>()
        for (j in s.rows.indices) for (i in s.rows[j].indices) {
            if (s.rows[j][i] == '.' || !seen.add(i to j)) continue
            val part = arrayListOf(i to j)
            var k = 0
            while (k < part.size) {
                val (x, y) = part[k++]
                for (dy in -1..1) for (dx in -1..1) {
                    val at = x + dx to y + dy
                    if ((s.rows.getOrNull(at.second)?.getOrNull(at.first) ?: '.') != '.' && seen.add(at)) part += at
                }
            }
            parts += part
        }
        // What falls below the cloud: the largest part, nearest the middle.
        val small = parts.filter { p -> p.minOf { it.second } > s.h * 0.4f }
        val pick = small.maxByOrNull { p -> p.size * 100 - abs(p.map { it.first }.average() - (s.w - 1) / 2.0) }?.toSet() ?: return@getOrPut s
        Sprite(*s.rows.mapIndexed { j, r -> String(CharArray(r.length) { i -> if (i to j in pick) 'o' else r[i] }) }.toTypedArray())
    }
}

/**
 * The loud part of one of several skies in a row. It stays quiet, because something else on the widget pops; only natural
 * colours in pixel art may show. A dim bolt under a cloud would read as a whirlwind.
 */
internal fun Scene.quietPop(sky: Sky): Int = when {
    skyPop(sky) != c.pop && cfg.opt("icons", "color") != "mono" -> skyPop(sky)
    // Dimmed on paper, a sun would run into the grey body of the cloud.
    sky == Sky.Thunder || (dotted && lightBehind) -> c.text
    else -> c.dim
}

internal fun Scene.skyQuiet(sky: Sky, day: Boolean, x: Float, y: Float, size: Float) =
    sky(sky, day, x, y, size, mono = cfg.opt("icons", "color") == "mono", pop = quietPop(sky))

private val trimmed = ConcurrentHashMap<Sprite, Sprite>()

/** The weather sprite without its empty border, so it can line up with an edge or with big digits. */
internal fun skySprite(sky: Sky, day: Boolean, large: Boolean): Sprite {
    val s = art(sky, day, large)
    return trimmed.getOrPut(s) {
        val rows = s.rows.toList().dropWhile { r -> r.all { it == '.' } }.dropLastWhile { r -> r.all { it == '.' } }
        val l = rows.minOf { r -> r.indexOfFirst { it != '.' }.let { if (it < 0) s.w else it } }
        val e = rows.maxOf { r -> r.indexOfLast { it != '.' } }
        Sprite(*rows.map { it.substring(l, e + 1) }.toTypedArray())
    }
}

/** [s] with its top left corner at [x],[y] and cells of exactly [cell]. */
internal fun Scene.spriteAt(s: Sprite, x: Float, y: Float, cell: Float, pop: Int) =
    drawSprite(inked(s), RectF(x, y, x + s.w * cell + 0.01f, y + s.h * cell + 0.01f), c.text, c.dim, pop, dotted, cloudInside)

private fun rgb(v: Long) = v.toInt()

/** Draws in a unit square centred on the origin: x and y run from -0.5 to 0.5. */
private class SkyPainter(val s: Scene, px: Float, mono: Boolean, light: Boolean) {
    private val c = s.c

    private val sun = if (mono) c.accent else rgb(if (light) 0xFFFFA800 else 0xFFFFC233)
    private val moon = if (mono) c.accent else rgb(if (light) 0xFFE9A820 else 0xFFFFE3A0)
    private val cloud = if (mono) c.text else rgb(if (light) 0xFFAFBCD3 else 0xFFEEF1F7)
    private val behind = if (mono) c.faint else rgb(if (light) 0xFF8190AE else 0xFF8E9AB3)
    private val storm = if (mono) c.text else rgb(if (light) 0xFF65718C else 0xFF97A2B8)
    private val rain = if (mono) c.accent else rgb(if (light) 0xFF2F7DE6 else 0xFF57A8FF)
    private val snow = if (mono) c.accent else rgb(if (light) 0xFF72A5EC else 0xFFFFFFFF)
    private val bolt = if (mono) c.accent else sun

    /** Gap left around a shape that sits in front of another. */
    private val gap = max(0.04f, 1.4f / px)
    /** Small sizes get fewer, heavier marks. */
    private val small = px < 30f

    // ---- shapes ----------------------------------------------------------------------------------------------

    /** Cloud [k] wide standing on [base]: one big dome, one small one, a flat foot. [grow] inflates the outline. */
    private fun cloud(x: Float, base: Float, k: Float, grow: Float = 0f) = Path().apply {
        val foot = 0.17f * k
        addRoundRect(RectF(x - 0.5f * k - grow, base - foot * 2 - grow, x + 0.5f * k + grow, base + grow), foot + grow, foot + grow, Path.Direction.CW)
        addCircle(x + 0.09f * k, base - 0.33f * k, 0.27f * k + grow, Path.Direction.CW)
        addCircle(x - 0.21f * k, base - 0.27f * k, 0.17f * k + grow, Path.Direction.CW)
    }

    private fun disc(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

    /** [p] with its outline pushed out by [by]. */
    private fun grown(p: Path, by: Float): Path {
        val out = Path()
        Paint().apply { style = Paint.Style.STROKE; strokeWidth = by * 2; strokeJoin = Paint.Join.ROUND }.getFillPath(p, out)
        out.op(p, Path.Op.UNION)
        return out
    }

    private fun crescent(x: Float, y: Float, r: Float) = minus(disc(x, y, r), disc(x + r * 0.5f, y - r * 0.36f, r * 0.84f))

    private fun bolt(x: Float, y: Float, k: Float) = Path().apply {
        moveTo(x + 0.12f * k, y - 0.5f * k); lineTo(x - 0.3f * k, y + 0.1f * k); lineTo(x - 0.02f * k, y + 0.1f * k)
        lineTo(x - 0.12f * k, y + 0.5f * k); lineTo(x + 0.3f * k, y - 0.12f * k); lineTo(x + 0.02f * k, y - 0.12f * k); close()
    }

    private fun minus(a: Path, b: Path): Path = Path(a).apply { op(b, Path.Op.DIFFERENCE) }

    private fun drop(x: Float, y: Float, len: Float) {
        val w = if (small) 0.085f else 0.066f
        s.line(x, y, x - len * 0.36f, y + len, w, rain)
    }

    private fun flake(x: Float, y: Float) = s.circle(x, y, if (small) 0.062f else 0.052f, snow)

    // ---- icons -----------------------------------------------------------------------------------------------

    fun draw(sky: Sky, day: Boolean) = when (sky) {
        Sky.Clear -> if (day) clearDay() else s.path(crescent(-0.03f, 0.03f, 0.4f), moon)
        Sky.MostlyClear -> orbAndCloud(day, -0.05f, -0.06f, 0.34f, 0.2f, 0.4f, 0.56f)
        Sky.PartlyCloudy -> orbAndCloud(day, 0.17f, -0.16f, 0.25f, -0.06f, 0.36f, 0.82f)
        Sky.Cloudy -> cloudy()
        Sky.Fog -> fog()
        Sky.Drizzle -> wet(cloud) { drop(-0.19f, 0.27f, 0.07f); drop(0.05f, 0.36f, 0.07f); drop(0.28f, 0.27f, 0.07f) }
        Sky.Rain -> wet(cloud) { for (x in floatArrayOf(-0.17f, 0.07f, 0.31f)) drop(x, 0.26f, 0.18f) }
        Sky.HeavyRain -> wet(storm) {
            if (small) for (x in floatArrayOf(-0.17f, 0.07f, 0.31f)) drop(x, 0.26f, 0.2f)
            else { drop(-0.22f, 0.26f, 0.12f); drop(-0.03f, 0.26f, 0.21f); drop(0.16f, 0.26f, 0.12f); drop(0.35f, 0.26f, 0.21f) }
        }
        Sky.Snow -> wet(cloud) { flake(-0.23f, 0.3f); flake(0.01f, 0.42f); flake(0.25f, 0.3f) }
        Sky.Sleet -> wet(cloud) { drop(-0.17f, 0.26f, 0.17f); flake(0.04f, 0.38f); drop(0.32f, 0.26f, 0.17f) }
        Sky.Thunder -> thunder()
    }

    /** A disc and eight round marks. */
    private fun clearDay() {
        s.circle(0f, 0f, 0.27f, sun)
        val p = Path()
        val m = Matrix()
        for (i in 0 until 8) { val one = disc(0f, -0.42f, if (small) 0.052f else 0.042f); m.setRotate(45f * i); one.transform(m); p.addPath(one) }
        s.path(p, sun)
    }

    /** Sun or moon tucked behind a cloud. */
    private fun orbAndCloud(day: Boolean, ox: Float, oy: Float, r: Float, x: Float, base: Float, k: Float) {
        val orb = if (day) disc(ox, oy, r) else crescent(ox, oy, r * 1.12f)
        // The low horn of the moon would show as a stray splinter beside the cloud.
        val horn = Path().apply { if (!day && k > 0.7f) addRect(ox + 0.03f, oy + 0.04f, 1f, 1f, Path.Direction.CW) }
        s.path(minus(minus(orb, cloud(x, base, k, gap)), horn), if (day) sun else moon)
        s.path(cloud(x, base, k), cloud)
    }

    private fun cloudy() {
        s.path(minus(cloud(0.18f, 0.12f, 0.6f), cloud(-0.06f, 0.36f, 0.86f, gap)), behind)
        s.path(cloud(-0.06f, 0.36f, 0.86f), cloud)
    }

    private fun fog() {
        s.path(cloud(0f, 0.12f, 0.84f), cloud)
        val wd = if (small) 0.085f else 0.066f
        s.line(-0.36f, 0.26f, 0.2f, 0.26f, wd, behind)
        s.line(-0.18f, 0.41f, 0.36f, 0.41f, wd, behind)
    }

    private fun wet(color: Int, below: () -> Unit) {
        s.path(cloud(0f, 0.15f, 0.9f), color)
        below()
    }

    private fun thunder() {
        val b = bolt(0.02f, 0.2f, 0.58f)
        s.path(minus(cloud(0f, 0.15f, 0.9f), grown(b, gap)), storm)
        s.path(b, bolt)
    }
}
