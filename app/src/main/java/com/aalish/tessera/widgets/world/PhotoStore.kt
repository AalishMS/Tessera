package com.aalish.tessera.widgets.world

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.LruCache
import com.aalish.tessera.core.data.PhotoLibrary
import java.io.File
import java.io.InputStream
import kotlin.math.min

/**
 * The user's photos and the built-in ones, decoded once at the size a widget needs and kept while they are in use.
 * A camera picture is tens of megabytes as a bitmap; a widget needs a few hundred pixels of it.
 */
internal object PhotoStore {
    private val cache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /**
     * [ref] is an absolute path or a built-in picture's `builtin:<id>`. [want] is the longest side the caller will fill,
     * in pixels. Null when the file is gone or is not a picture.
     */
    fun load(ctx: Context, ref: String, want: Int): Bitmap? {
        val side = when { want <= 320 -> 320; want <= 640 -> 640; else -> 1080 }
        val own = PhotoLibrary.find(ref)
        val key = if (own != null) "$side|$ref" else "$side|$ref|${File(ref).lastModified()}"
        cache.get(key)?.let { return it }
        return runCatching {
            if (own != null) decode(side, ExifInterface.ORIENTATION_NORMAL) { PhotoLibrary.open(ctx, own) }
            else decode(side, turnOf(ref)) { File(ref).inputStream() }
        }.getOrNull()?.also { cache.put(key, it) }
    }

    private fun turnOf(path: String) =
        runCatching { ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun decode(side: Int, turn: Int, open: () -> InputStream): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // Photos are cropped to fill, so it is the short side that has to reach the size asked for.
        var sample = 1
        while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val m = Matrix()
        val k = side.toFloat() / min(raw.width, raw.height)
        if (k < 1f) m.postScale(k, k)
        when (turn) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        if (m.isIdentity) return raw
        val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (out !== raw) raw.recycle()
        return out
    }
}
