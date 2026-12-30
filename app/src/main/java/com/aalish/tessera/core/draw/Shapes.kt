package com.aalish.tessera.core.draw

import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.model.PanelShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

object Shapes {
    /** Builds the outline of a panel. [corner] only matters for rounded, squircle and ticket. */
    fun panel(r: RectF, shape: PanelShape, corner: Float): Path = when (shape) {
        PanelShape.Rounded -> Path().apply { addRoundRect(r, corner, corner, Path.Direction.CW) }
        PanelShape.Squircle -> squircle(r, corner)
        PanelShape.Pill -> min(r.width(), r.height()).let { m -> Path().apply { addRoundRect(r, m / 2, m / 2, Path.Direction.CW) } }
        PanelShape.Circle -> Path().apply { min(r.width(), r.height()).let { addCircle(r.centerX(), r.centerY(), it / 2, Path.Direction.CW) } }
        PanelShape.Cookie -> polar(r, 12, 0.055f)
        PanelShape.Clover -> polar(r, 4, 0.16f)
        PanelShape.Flower -> polar(r, 8, 0.09f)
        PanelShape.Arch -> Path().apply {
            val top = min(r.width() / 2, r.height())
            val b = min(corner, r.width() / 2)
            addRoundRect(r, floatArrayOf(top, top, top, top, b, b, b, b), Path.Direction.CW)
        }
        PanelShape.Ticket -> Path().apply {
            addPath(squircle(r, corner))
            val n = min(r.width(), r.height()) * 0.09f
            val cut = Path().apply {
                if (r.width() >= r.height()) {
                    addCircle(r.left + r.width() * 0.3f, r.top, n, Path.Direction.CW)
                    addCircle(r.left + r.width() * 0.3f, r.bottom, n, Path.Direction.CW)
                } else {
                    addCircle(r.left, r.top + r.height() * 0.3f, n, Path.Direction.CW)
                    addCircle(r.right, r.top + r.height() * 0.3f, n, Path.Direction.CW)
                }
            }
            op(cut, Path.Op.DIFFERENCE)
        }
    }

    /** Rounded rectangle with continuous curvature, so corners ease into the edges instead of starting abruptly. */
    fun squircle(r: RectF, radius: Float): Path {
        val w = r.width()
        val h = r.height()
        val maxR = min(w, h) / 2
        val rad = radius.coerceIn(0f, maxR)
        if (rad < 0.5f) return Path().apply { addRect(r, Path.Direction.CW) }
        // The curve starts further along the edge than a circular corner would.
        val ext = min(rad * 1.55f, maxR)
        val n = 2.0 + 2.6 * (1 - rad / maxR * 0.55)
        val p = Path()
        val steps = 18
        fun corner(cx: Float, cy: Float, from: Double, first: Boolean) {
            for (i in 0..steps) {
                val a = from + (PI / 2) * i / steps
                val ca = cos(a)
                val sa = sin(a)
                val x = cx + ext * (abs(ca).pow(2 / n) * sign(ca)).toFloat()
                val y = cy + ext * (abs(sa).pow(2 / n) * sign(sa)).toFloat()
                if (first && i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
        }
        corner(r.right - ext, r.top + ext, -PI / 2, true)
        corner(r.right - ext, r.bottom - ext, 0.0, false)
        corner(r.left + ext, r.bottom - ext, PI / 2, false)
        corner(r.left + ext, r.top + ext, PI, false)
        p.close()
        return p
    }

    /** Rectangle whose corners climb in square steps of [cell], the way a rounded corner is drawn in pixel art. */
    fun stepped(r: RectF, radius: Float, cell: Float): Path {
        val n = (min(radius, min(r.width(), r.height()) / 2) / cell).roundToInt()
        if (n < 1) return Path().apply { addRect(r, Path.Direction.CW) }
        // How far each row of the corner starts from the edge, top row first.
        val inset = IntArray(n) { j -> val y = n - j - 0.5f; (n - sqrt((n * n - y * y).toDouble())).roundToInt() }
        if (n == 1) inset[0] = 1
        val p = Path()
        p.moveTo(r.left + inset[0] * cell, r.top)
        p.lineTo(r.right - inset[0] * cell, r.top)
        for (j in 0 until n) { p.lineTo(r.right - inset[j] * cell, r.top + (j + 1) * cell); p.lineTo(r.right - (if (j + 1 < n) inset[j + 1] else 0) * cell, r.top + (j + 1) * cell) }
        for (j in n - 1 downTo 0) { p.lineTo(r.right - (if (j + 1 < n) inset[j + 1] else 0) * cell, r.bottom - (j + 1) * cell); p.lineTo(r.right - inset[j] * cell, r.bottom - (j + 1) * cell) }
        p.lineTo(r.right - inset[0] * cell, r.bottom)
        p.lineTo(r.left + inset[0] * cell, r.bottom)
        for (j in 0 until n) { p.lineTo(r.left + inset[j] * cell, r.bottom - (j + 1) * cell); p.lineTo(r.left + (if (j + 1 < n) inset[j + 1] else 0) * cell, r.bottom - (j + 1) * cell) }
        for (j in n - 1 downTo 0) { p.lineTo(r.left + (if (j + 1 < n) inset[j + 1] else 0) * cell, r.top + (j + 1) * cell); p.lineTo(r.left + inset[j] * cell, r.top + (j + 1) * cell) }
        p.close()
        return p
    }

    /** A circle in square steps of [cell]. */
    fun disc(x: Float, y: Float, radius: Float, cell: Float): Path = stepped(RectF(x - radius, y - radius, x + radius, y + radius), radius, cell)

    /** Wavy circle fitted inside [r]: [lobes] bumps with relative depth [depth]. */
    fun polar(r: RectF, lobes: Int, depth: Float, rotate: Float = 0f): Path {
        val rad = min(r.width(), r.height()) / 2
        val base = rad / (1 + depth)
        val p = Path()
        val n = 240
        for (i in 0..n) {
            val a = 2 * PI * i / n
            val rr = base * (1 + depth * cos(lobes * a)).toFloat()
            val x = r.centerX() + rr * cos(a + rotate).toFloat()
            val y = r.centerY() + rr * sin(a + rotate).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    /** Circular sector (pie slice). Angles in degrees, 0 at 3 o'clock, clockwise. */
    fun sector(cx: Float, cy: Float, r: Float, start: Float, sweep: Float): Path = Path().apply {
        moveTo(cx, cy)
        arcTo(RectF(cx - r, cy - r, cx + r, cy + r), start, sweep)
        close()
    }

    /** Smooth curve through points (monotone in x, never overshoots). */
    fun smooth(pts: List<Pair<Float, Float>>): Path {
        val p = Path()
        if (pts.isEmpty()) return p
        p.moveTo(pts[0].first, pts[0].second)
        if (pts.size == 1) return p
        val n = pts.size
        val d = FloatArray(n - 1) { (pts[it + 1].second - pts[it].second) / (pts[it + 1].first - pts[it].first).coerceAtLeast(1e-3f) }
        val m = FloatArray(n)
        m[0] = d[0]; m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0f else 2 * d[i - 1] * d[i] / (d[i - 1] + d[i])
        for (i in 0 until n - 1) {
            val dx = (pts[i + 1].first - pts[i].first) / 3
            p.cubicTo(pts[i].first + dx, pts[i].second + m[i] * dx, pts[i + 1].first - dx, pts[i + 1].second - m[i + 1] * dx, pts[i + 1].first, pts[i + 1].second)
        }
        return p
    }
}
