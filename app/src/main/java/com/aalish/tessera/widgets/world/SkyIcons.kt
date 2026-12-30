package com.aalish.tessera.widgets.world

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.data.Sky
import com.aalish.tessera.core.draw.SKY_LARGE
import com.aalish.tessera.core.draw.SKY_SMALL
import com.aalish.tessera.core.draw.Scene
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Tessera's own weather icons. Every [Sky] has a day and a night drawing.
 *
 * The colour set uses soft gradients and layered clouds and picks slightly deeper tones on light surfaces, so
 * a cloud never disappears into a white panel. The mono set is flat and built from colour roles: clouds in
 * the text colour, sun, moon and rain in the accent, with a clean gap where shapes overlap.
 *
 * [size] is the side of the square the icon sits in, centred on [cx],[cy]. [onLight] overrides the guess about
 * what is behind the icon, for faces that paint their own backdrop.
 *
 * In dots and pixels it is a hand-made sprite in the text colour. [pop] colours its sun, moon, bolt or one drop: keep the
 * default for a single big sky, and pass c.text (or c.dim) where several skies stand in a row.
 */
fun Scene.sky(sky: Sky, day: Boolean, cx: Float, cy: Float, size: Float, mono: Boolean = false, onLight: Boolean? = null, pop: Int = c.pop) {
    if (size <= 0f) return
    if (grainy) {
        val key = if (day) sky.name else "${sky.name}_night"
        sprite((if (size >= 44f) SKY_LARGE else SKY_SMALL).getValue(key), cx, cy, size * 0.96f, pop = pop)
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

private fun rgb(v: Long) = v.toInt()

/** Draws in a unit square centred on the origin: x and y run from -0.5 to 0.5. */
private class SkyPainter(val s: Scene, val px: Float, val mono: Boolean, light: Boolean) {
    private val c = s.c

    private val sunA = rgb(if (light) 0xFFFFC42E else 0xFFFFE169)
    private val sunB = rgb(if (light) 0xFFFF8A00 else 0xFFFFA51F)
    private val moonA = rgb(if (light) 0xFFFFD257 else 0xFFFFF3C4)
    private val moonB = rgb(if (light) 0xFFEE9B1E else 0xFFF6C960)
    private val cloudA = rgb(if (light) 0xFFE2E9F6 else 0xFFFFFFFF)
    private val cloudB = rgb(if (light) 0xFFA6B7D9 else 0xFFC3D0EA)
    private val backA = rgb(if (light) 0xFFB5C3DF else 0xFFB4C3E2)
    private val backB = rgb(if (light) 0xFF8494BC else 0xFF8596C2)
    private val stormA = rgb(if (light) 0xFF8D99B7 else 0xFFA3AFCB)
    private val stormB = rgb(if (light) 0xFF56627F else 0xFF66728F)
    private val rainA = rgb(0xFF62BBFF)
    private val rainB = rgb(0xFF2B7DEB)
    private val snowA = rgb(if (light) 0xFF9CC3F7 else 0xFFFFFFFF)
    private val snowB = rgb(if (light) 0xFF6A9FEA else 0xFFD3E4FF)
    private val boltA = rgb(if (light) 0xFFFFC62E else 0xFFFFE566)
    private val boltB = rgb(if (light) 0xFFFF8F00 else 0xFFFFA51F)
    private val mist = rgb(if (light) 0xFF9FB0D3 else 0xFFC9D5EC)

    /** Gap left around a shape that sits in front of another in the mono set. */
    private val gap = max(0.045f, 1.3f / px)
    /** Small sizes get fewer, heavier marks. */
    private val small = px < 30f

    // ---- shapes ----------------------------------------------------------------------------------------------

    /** Cloud [k] wide centred on [x],[y]; its height is 0.62 of the width. [grow] inflates the outline. */
    private fun cloud(x: Float, y: Float, k: Float, grow: Float = 0f) = Path().apply {
        addRoundRect(RectF(x - 0.5f * k - grow, y - 0.04f * k - grow, x + 0.5f * k + grow, y + 0.31f * k + grow), 0.175f * k + grow, 0.175f * k + grow, Path.Direction.CW)
        addCircle(x - 0.19f * k, y - 0.03f * k, 0.2f * k + grow, Path.Direction.CW)
        addCircle(x + 0.11f * k, y - 0.06f * k, 0.25f * k + grow, Path.Direction.CW)
    }

    /** Whether a point is inside [cloud] grown by [grow]. */
    private fun inCloud(px: Float, py: Float, x: Float, y: Float, k: Float, grow: Float): Boolean {
        fun disc(cx: Float, cy: Float, r: Float) = hypot(px - cx, py - cy) < r + grow
        return disc(x - 0.19f * k, y - 0.03f * k, 0.2f * k) || disc(x + 0.11f * k, y - 0.06f * k, 0.25f * k) ||
            (px > x - 0.5f * k - grow && px < x + 0.5f * k + grow && py > y - 0.04f * k - grow && py < y + 0.31f * k + grow)
    }

    /** Disc with eight rays. [keep] can drop single rays, so none is left as a sliver behind a cloud. */
    private fun sun(x: Float, y: Float, r: Float, keep: (Float, Float) -> Boolean = { _, _ -> true }) = Path().apply {
        addCircle(x, y, r, Path.Direction.CW)
        val n = 8
        val inner = r * 1.36f
        val outer = r * (if (small) 1.82f else 1.86f)
        val half = r * (if (small) 0.19f else 0.15f)
        val m = Matrix()
        for (i in 0 until n) {
            val a = 2 * PI / n * i
            val mid = (inner + outer) / 2
            if (!keep(x + (sin(a) * mid).toFloat(), y - (cos(a) * mid).toFloat())) continue
            val ray = Path().apply { addRoundRect(RectF(x - half, y - outer, x + half, y - inner), half, half, Path.Direction.CW) }
            m.setRotate(360f / n * i, x, y)
            ray.transform(m)
            addPath(ray)
        }
    }

    /** [p] with its outline pushed out by [by]. */
    private fun grown(p: Path, by: Float): Path {
        val out = Path()
        Paint().apply { style = Paint.Style.STROKE; strokeWidth = by * 2; strokeJoin = Paint.Join.ROUND }.getFillPath(p, out)
        out.op(p, Path.Op.UNION)
        return out
    }

    private fun crescent(x: Float, y: Float, r: Float): Path {
        val p = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
        val cut = Path().apply { addCircle(x + r * 0.46f, y - r * 0.36f, r * 0.86f, Path.Direction.CW) }
        p.op(cut, Path.Op.DIFFERENCE)
        return p
    }

    /** Four-pointed sparkle. */
    private fun star(x: Float, y: Float, r: Float) = Path().apply {
        val k = r * 0.22f
        moveTo(x, y - r)
        quadTo(x + k, y - k, x + r, y); quadTo(x + k, y + k, x, y + r)
        quadTo(x - k, y + k, x - r, y); quadTo(x - k, y - k, x, y - r)
        close()
    }

    private fun bolt(x: Float, y: Float, k: Float) = Path().apply {
        moveTo(x + 0.09f * k, y - 0.5f * k); lineTo(x - 0.3f * k, y + 0.08f * k); lineTo(x - 0.04f * k, y + 0.08f * k)
        lineTo(x - 0.14f * k, y + 0.5f * k); lineTo(x + 0.3f * k, y - 0.13f * k); lineTo(x + 0.03f * k, y - 0.13f * k)
        lineTo(x + 0.2f * k, y - 0.5f * k); close()
    }

    private fun minus(a: Path, b: Path): Path = Path(a).apply { op(b, Path.Op.DIFFERENCE) }

    // ---- fills -----------------------------------------------------------------------------------------------

    private fun fillSun(p: Path, x: Float, y: Float, r: Float, glow: Boolean = true) {
        if (mono) { s.path(p, c.accent); return }
        if (glow && px >= 40f) s.circle(x, y, r * 2.5f, 0, s.radial(x, y, r * 2.5f, sunA.alpha(0.34f), sunA.alpha(0.1f), sunA.alpha(0f), stops = floatArrayOf(0.38f, 0.7f, 1f)))
        s.path(p, 0, s.linear(x - r, y - r * 1.3f, x + r, y + r * 1.3f, sunA, sunB))
    }

    private fun fillMoon(p: Path, x: Float, y: Float, r: Float) {
        if (mono) s.path(p, c.accent)
        else s.path(p, 0, s.linear(x - r, y - r, x + r * 0.4f, y + r, moonA, moonB))
    }

    /** [tier]: 0 front, 1 behind, 2 storm. */
    private fun fillCloud(p: Path, y: Float, k: Float, tier: Int = 0) {
        if (mono) { s.path(p, if (tier == 1) c.faint else c.text); return }
        val (a, b) = when (tier) { 1 -> backA to backB; 2 -> stormA to stormB; else -> cloudA to cloudB }
        s.path(p, 0, s.linear(0f, y - 0.3f * k, 0f, y + 0.31f * k, a, b, stops = floatArrayOf(0.15f, 1f)))
    }

    /** Soft shadow of [front] falling on [back], which is what makes the layers feel stacked. */
    private fun shade(back: Path, front: Path, color: Int) {
        if (mono) return
        s.clipped(back) {
            val n = s.canvas.save()
            s.canvas.translate(-0.012f, 0.03f)
            s.path(front, color)
            s.canvas.restoreToCount(n)
        }
    }

    private fun drop(x: Float, y: Float, len: Float, width: Float = 0.075f) {
        val w = if (small) width * 1.2f else width
        val x1 = x - len * 0.34f
        if (mono) s.line(x, y, x1, y + len, w, c.accent)
        else s.strokePath(Path().apply { moveTo(x, y); lineTo(x1, y + len) }, w, -0x1000000, shader = s.linear(x, y, x1, y + len + 0.01f, rainA, rainB))
    }

    private fun flake(x: Float, y: Float, r: Float) {
        val col = if (mono) c.accent else snowA
        if (px < 64f) {
            if (mono) s.circle(x, y, r * 0.78f, col) else s.circle(x, y, r * 0.78f, 0, s.linear(x, y - r, x, y + r, snowA, snowB))
            return
        }
        for (i in 0 until 3) {
            val a = PI / 3 * i + PI / 2
            val dx = (cos(a) * r).toFloat()
            val dy = (sin(a) * r).toFloat()
            s.line(x - dx, y - dy, x + dx, y + dy, r * 0.34f, if (mono) col else snowB)
        }
        s.circle(x, y, r * 0.3f, col)
    }

    // ---- icons -----------------------------------------------------------------------------------------------

    fun draw(sky: Sky, day: Boolean) = when (sky) {
        Sky.Clear -> if (day) clearDay() else clearNight()
        Sky.MostlyClear -> if (day) orbAndCloud(true, -0.06f, -0.07f, 0.19f, 0.21f, 0.27f, 0.5f) else orbAndCloud(false, -0.07f, -0.06f, 0.3f, 0.21f, 0.27f, 0.5f)
        Sky.PartlyCloudy -> if (day) orbAndCloud(true, -0.15f, -0.15f, 0.175f, 0.07f, 0.15f, 0.82f) else orbAndCloud(false, -0.15f, -0.17f, 0.26f, 0.07f, 0.15f, 0.82f)
        Sky.Cloudy -> cloudy()
        Sky.Fog -> fog()
        Sky.Drizzle -> wet(storm = false) { drop(-0.2f, 0.25f, 0.09f); drop(0.05f, 0.34f, 0.09f); drop(0.29f, 0.25f, 0.09f) }
        Sky.Rain -> wet(storm = false) { drop(-0.17f, 0.24f, 0.2f); drop(0.07f, 0.24f, 0.2f); drop(0.31f, 0.24f, 0.2f) }
        Sky.HeavyRain -> wet(storm = true) {
            if (small) { drop(-0.17f, 0.24f, 0.23f, 0.085f); drop(0.07f, 0.24f, 0.23f, 0.085f); drop(0.31f, 0.24f, 0.23f, 0.085f) }
            else { drop(-0.24f, 0.24f, 0.17f, 0.066f); drop(-0.05f, 0.24f, 0.25f, 0.066f); drop(0.15f, 0.24f, 0.17f, 0.066f); drop(0.35f, 0.24f, 0.25f, 0.066f) }
        }
        Sky.Snow -> wet(storm = false) { flake(-0.22f, 0.29f, 0.07f); flake(0.02f, 0.4f, 0.07f); flake(0.25f, 0.29f, 0.07f) }
        Sky.Sleet -> wet(storm = false) { drop(-0.17f, 0.24f, 0.19f); flake(0.05f, 0.35f, 0.07f); drop(0.33f, 0.24f, 0.19f) }
        Sky.Thunder -> thunder()
    }

    private fun clearDay() {
        val r = if (small) 0.25f else 0.235f
        fillSun(sun(0f, 0f, r), 0f, 0f, r)
    }

    private fun clearNight() {
        val r = 0.37f
        fillMoon(crescent(-0.05f, 0.04f, r), -0.05f, 0.04f, r)
        val starCol = if (mono) c.accent else moonA
        s.path(star(0.27f, -0.24f, if (small) 0.13f else 0.11f), starCol)
        if (!small) s.path(star(0.38f, 0.04f, 0.065f), starCol)
    }

    /** Sun or moon tucked behind a cloud. */
    private fun orbAndCloud(day: Boolean, ox: Float, oy: Float, r: Float, x: Float, y: Float, k: Float) {
        val front = cloud(x, y, k)
        var orb = if (day) sun(ox, oy, r) { px, py -> !mono || !inCloud(px, py, x, y, k, gap + r * 0.3f) } else crescent(ox, oy, r)
        if (mono) orb = minus(orb, cloud(x, y, k, gap))
        if (day) fillSun(orb, ox, oy, r) else fillMoon(orb, ox, oy, r)
        if (!day && !mono && !small && k < 0.7f) s.path(star(0.3f, -0.27f, 0.09f), moonA)
        shade(orb, front, rgb(if (day) 0x55C25400 else 0x55A06A00))
        fillCloud(front, y, k)
    }

    private fun cloudy() {
        val front = cloud(-0.07f, 0.1f, 0.84f)
        var back = cloud(0.2f, -0.15f, 0.58f)
        if (mono) back = minus(back, cloud(-0.07f, 0.1f, 0.84f, gap))
        fillCloud(back, -0.15f, 0.58f, 1)
        shade(back, front, 0x33203050)
        fillCloud(front, 0.1f, 0.84f)
    }

    private fun fog() {
        fillCloud(cloud(0f, -0.15f, 0.8f), -0.15f, 0.8f)
        val col = if (mono) c.accent else mist
        val wd = if (small) 0.085f else 0.07f
        s.line(-0.33f, 0.24f, 0.2f, 0.24f, wd, col)
        s.line(-0.17f, 0.4f, 0.34f, 0.4f, wd, col)
    }

    private fun wet(storm: Boolean, below: () -> Unit) {
        below()
        fillCloud(cloud(0f, -0.14f, 0.86f), -0.14f, 0.86f, if (storm) 2 else 0)
    }

    private fun thunder() {
        val b = bolt(0.02f, 0.19f, 0.56f)
        var cl = cloud(0f, -0.14f, 0.86f)
        if (mono) {
            cl = minus(cl, grown(b, gap))
        }
        if (!small) { drop(-0.24f, 0.24f, 0.17f, 0.066f); drop(0.37f, 0.24f, 0.17f, 0.066f) }
        fillCloud(cl, -0.14f, 0.86f, 2)
        if (mono) s.path(b, c.accent) else s.path(b, 0, s.linear(0f, -0.09f, 0f, 0.47f, boltA, boltB))
    }
}
