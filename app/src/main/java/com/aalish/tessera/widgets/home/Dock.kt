package com.aalish.tessera.widgets.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import com.aalish.tessera.core.data.AppEntry
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.ceil
import kotlin.math.min

/** Apps of your choice, cut to one shape and, if you like, dyed in one colour. */
val dockSpec = WidgetSpec(
    id = "dock", name = "App dock", category = Category.Phone,
    blurb = "Your apps in one shape and one color.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("tinted", "Tinted"), StyleSpec("color", "Full color"), StyleSpec("names", "Names only")),
    options = listOf(
        OptionSpec.Apps("apps", "Apps", 12),
        OptionSpec.Choice("cut", "Icon shape", listOf("Squircle" to "Squircle", "Circle" to "Circle", "Clover" to "Clover", "Cookie" to "Cookie", "Flower" to "Flower"), "Squircle"),
        OptionSpec.Toggle("labels", "Show names", false),
    ),
    needs = setOf(Need.Apps),
) {
    val picked = cfg.opt("apps").split(',').filter { it.isNotBlank() }
    val apps: List<Pair<AppEntry?, Pair<String, String>>> = when {
        picked.isNotEmpty() -> picked.mapNotNull { d.apps[it] }.map { it to ("" to it.label) }
        d.apps.isNotEmpty() -> d.apps.values.map { it to ("" to it.label) }
        else -> listOf("call" to "Phone", "chat" to "Messages", "explore" to "Browser", "photo_camera" to "Camera", "music_note" to "Music").map { null to it }
    }.let { l -> if (picked.isEmpty()) l.take(((w / 62f).toInt().coerceIn(1, 5) * (h / 84f).toInt().coerceIn(1, 3)).coerceIn(1, 8)) else l }
    if (apps.isEmpty()) { needs("apps", "Choose apps", Action.Edit); return@WidgetSpec }
    description = apps.joinToString { it.second.second }
    if (style == "names") names(apps) else icons(apps)
}

private fun Scene.icons(apps: List<Pair<AppEntry?, Pair<String, String>>>) {
    val inset = if (c.clear) 0f else pad * 0.55f
    val box = RectF(inset, inset, w - inset, h - inset)
    val n = apps.size
    val wantLabels = cfg.flag("labels", false)
    // The column count that gives the largest icons; ties go to the fuller last row.
    val cols = (1..n).maxBy { k ->
        val rows = ceil(n / k.toFloat())
        min(box.width() / k, box.height() / rows - if (wantLabels) 15f else 0f) * 100 - (rows * k - n)
    }
    val rows = ceil(n / cols.toFloat()).toInt()
    val cw = box.width() / cols
    val ch = box.height() / rows
    val label = wantLabels && ch > 58 && cw > 44
    val size = min(min(cw, ch - if (label) 17f else 0f) * 0.82f, 76f)
    val shape = PanelShape.entries.firstOrNull { it.name == cfg.opt("cut", "Squircle") } ?: PanelShape.Squircle
    apps.forEachIndexed { i, (app, stand) ->
        val row = i / cols
        val inRow = if (row == rows - 1) n - row * cols else cols
        val x = box.left + (box.width() - inRow * cw) / 2 + (i % cols + 0.5f) * cw
        val y = box.top + (row + 0.5f) * ch - if (label) 8.5f else 0f
        val r = RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        val p = Shapes.panel(r, shape, size * 0.32f)
        if (app?.icon != null) image(appBitmap(app, size * u, style == "tinted"), r, p)
        else { path(p, if (style == "tinted") c.soft else listOf(c.accent, c.accent3, c.accent2)[i % 3]); icon(stand.first, x, y, size * 0.5f, if (style == "tinted") c.onSoft else listOf(c.onAccent, c.onAccent3, c.onAccent2)[i % 3], true) }
        if (label) text(stand.second, x, r.bottom + 14, 11.5f, align = Align.Center, weight = 500, maxW = cw - 4)
        tap(RectF(x - cw / 2, y - size / 2 - 4, x + cw / 2, y + size / 2 + if (label) 20 else 4), app?.let { Action.App(it.pkg) } ?: Action.Edit, size * 0.4f)
    }
}

/** Edge-to-edge icon art, so any phone's icons can be recut to our shape. */
private fun Scene.appBitmap(app: AppEntry, px: Float, tint: Boolean): Bitmap {
    val n = px.toInt().coerceIn(16, 480)
    val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val cv = Canvas(out)
    fun draw(dr: Drawable, grow: Float) { val g = (n * grow).toInt(); dr.setBounds(-g, -g, n + g, n + g); dr.draw(cv) }
    val mono = app.mono
    if (tint && mono != null) {
        cv.drawColor(c.soft or (0xFF shl 24))
        val m = mono.mutate(); m.colorFilter = PorterDuffColorFilter(c.onSoft, PorterDuff.Mode.SRC_IN); draw(m, 0.25f)
        return out
    }
    val ic = app.icon!!
    if (ic is AdaptiveIconDrawable) { ic.background?.let { draw(it, 0.25f) }; ic.foreground?.let { draw(it, 0.25f) } }
    else { cv.drawColor(c.tile or (0xFF shl 24)); draw(ic, -0.13f) }
    if (!tint) return out
    // Duotone: the icon's own light and shade, mapped between two tones of the palette.
    val corner = lum(out.getPixel(n / 2, 1).takeIf { Color.alpha(it) > 128 } ?: Color.WHITE)
    val lightGround = corner > 0.62f
    val a = c.onSoft; val b = c.soft
    val lo = if (lightGround) a else b; val hi = if (lightGround) b else a
    val dyed = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val k = 1.25f
    fun row(l: Int, h: Int): FloatArray { val s = (h - l) / 255f * k; val o = l - (h - l) * (k - 1) / 2; return floatArrayOf(s * 0.3f, s * 0.59f, s * 0.11f, 0f, o) }
    val m = ColorMatrix(row(Color.red(lo), Color.red(hi)) + row(Color.green(lo), Color.green(hi)) + row(Color.blue(lo), Color.blue(hi)) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    Canvas(dyed).drawBitmap(out, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(m) })
    return dyed
}

private fun lum(v: Int) = (0.3f * Color.red(v) + 0.59f * Color.green(v) + 0.11f * Color.blue(v)) / 255f

private fun Scene.names(apps: List<Pair<AppEntry?, Pair<String, String>>>) {
    val a = area.apply { left += pad * 0.35f }
    val cols = if (w > 210 && apps.size > (a.height() / 34).toInt()) 2 else 1
    val fits = (a.height() / 26f).toInt().coerceAtLeast(1) * cols
    val shown = apps.take(fits)
    val rows = ceil(shown.size / cols.toFloat()).toInt()
    val rh = a.height() / rows
    val cw = a.width() / cols - if (cols > 1) 8f else 0f
    val sz = min(shown.minOf { fit(it.second.second, cw, rh * 0.4f, 600) }, 38f).coerceAtLeast(12f)
    shown.forEachIndexed { i, (app, stand) ->
        val x = a.left + (i / rows) * (a.width() / cols)
        val y = a.top + (i % rows + 0.5f) * rh
        textMid(stand.second, x, y, sz, weight = 600, voice = Voice.Display, maxW = cw)
        tap(RectF(x - pad * 0.6f, y - rh / 2, x + cw, y + rh / 2), app?.let { Action.App(it.pkg) } ?: Action.Edit, 14f)
    }
}
