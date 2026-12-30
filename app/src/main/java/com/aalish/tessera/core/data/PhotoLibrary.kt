package com.aalish.tessera.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import java.io.InputStream
import kotlin.math.max

/** A picture that ships with the app. [fx],[fy] is the point, as fractions, that stays in view when a widget has to crop. */
class BuiltIn(val id: String, val title: String, val author: String, val source: String, val licence: String, val fx: Float, val fy: Float) {
    /** How a widget's `photos` option names this picture, next to absolute paths. */
    val ref get() = PhotoLibrary.PREFIX + id
}

/** The built-in photo collection. Pictures, credits and licences come from tools/fetch_photos.py; see docs/PHOTOS.md. */
object PhotoLibrary {
    const val PREFIX = "builtin:"

    val all: List<BuiltIn> get() = PHOTO_TABLE

    /** What a photo widget shows before anything is chosen, and what shop-window previews use. */
    val default: BuiltIn = PHOTO_TABLE.first()

    fun byId(id: String): BuiltIn? = PHOTO_TABLE.firstOrNull { it.id == id }

    /** The built-in picture a stored reference names, or null for a path to one of the user's own. */
    fun find(ref: String): BuiltIn? = if (ref.startsWith(PREFIX)) byId(ref.removePrefix(PREFIX)) else null

    fun open(ctx: Context, p: BuiltIn): InputStream = ctx.assets.open("photos/${p.id}.webp")

    /** Where a [bw] x [bh] picture lands when it fills [r] with its focus as near the middle as it can be. Passing the result to Scene.image keeps the subject in view. */
    fun place(p: BuiltIn?, bw: Int, bh: Int, r: RectF): RectF {
        val k = max(r.width() / bw, r.height() / bh)
        val pw = bw * k
        val ph = bh * k
        val left = (r.centerX() - pw * (p?.fx ?: 0.5f)).coerceIn(minOf(r.right - pw, r.left), r.left)
        val top = (r.centerY() - ph * (p?.fy ?: 0.5f)).coerceIn(minOf(r.bottom - ph, r.top), r.top)
        return RectF(left, top, left + pw, top + ph)
    }

    /** A square cut around the focus, about [side] pixels across. For album covers and other fixed squares. */
    fun square(ctx: Context, p: BuiltIn, side: Int): Bitmap {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(ctx, p).use { BitmapFactory.decodeStream(it, null, size) }
        var sample = 1
        while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
        val b = open(ctx, p).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: error("Built-in photo ${p.id} is missing")
        val n = minOf(b.width, b.height)
        val at = place(p, b.width, b.height, RectF(0f, 0f, n.toFloat(), n.toFloat()))
        return Bitmap.createBitmap(b, (-at.left).toInt().coerceIn(0, b.width - n), (-at.top).toInt().coerceIn(0, b.height - n), n, n)
    }
}
