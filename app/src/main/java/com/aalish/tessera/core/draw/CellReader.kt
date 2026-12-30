package com.aalish.tessera.core.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.roundToInt

/** Reads text off one of the grid fonts as cells, for faces that light words up in a grid of their own. */
class CellReader(scene: Scene, family: String, weight: Int) {
    private val k = 6
    private val paint = Paint().apply {
        val f = Fonts.face(Fonts.family(family), weight)
        typeface = Fonts.typeface(scene.ctx, f.font); textSize = k / f.cell; isLinearText = true; isSubpixelText = true
    }

    /**
     * Whether [t] can be read in cells. Letters the font lacks come from the system font: Greek and Cyrillic survive that
     * on a grid this coarse, other scripts and their digits do not.
     */
    fun knows(t: String) = t.all { it.isWhitespace() || (it.code < 0x530 || it.code in 0x2000..0x22FF) && paint.hasGlyph(it.toString()) }

    /** Cells from the start of [t] to where the next letter would begin. */
    fun advance(t: String): Int = (paint.measureText(t) / k).roundToInt()

    /** One flag per cell, by row: [up] rows above the baseline, then [down] below it, each [cols] wide. */
    fun read(t: String, up: Int, down: Int, cols: Int = advance(t).coerceAtLeast(1)): List<BooleanArray> {
        val b = Bitmap.createBitmap(cols * k, (up + down) * k, Bitmap.Config.ARGB_8888)
        Canvas(b).drawText(t, 0f, (up * k).toFloat(), paint)
        return List(up + down) { y -> BooleanArray(cols) { x -> b.getPixel(x * k + k / 2, y * k + k / 2) ushr 24 > 127 } }.also { b.recycle() }
    }
}
