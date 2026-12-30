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
import com.aalish.tessera.core.draw.SPRITES
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Sprite
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Apps of your choice, cut to one shape and, if you like, dyed in one colour. */
val dockSpec = WidgetSpec(
    id = "dock", name = "App dock", category = Category.Phone,
    blurb = "Your apps in one shape and one color.",
    cols = 4, rows = 1,
    styles = listOf(StyleSpec("tinted", "Tinted"), StyleSpec("names", "Names only")),
    options = listOf(
        OptionSpec.Apps("apps", "Apps", 12),
        OptionSpec.Choice("cut", "Icon shape", listOf("Squircle" to "Squircle", "Circle" to "Circle", "Clover" to "Clover", "Cookie" to "Cookie", "Flower" to "Flower"), "Squircle"),
        OptionSpec.Toggle("labels", "Show names", false),
    ),
    // Media only to mark the app that is playing.
    needs = setOf(Need.Apps, Need.Media),
) {
    val picked = cfg.opt("apps").split(',').filter { it.isNotBlank() }
    val apps: List<Pair<AppEntry?, Pair<String, String>>> = when {
        picked.isNotEmpty() -> picked.mapNotNull { d.apps[it] }.map { it to ("" to it.label) }
        d.apps.isNotEmpty() -> d.apps.values.map { it to ("" to it.label) }
        else -> listOf("call" to "Phone", "chat" to "Messages", "explore" to "Browser", "photo_camera" to "Camera", "music_note" to "Music", "location_on" to "Maps", "calendar_today" to "Calendar", "settings" to "Settings").map { null to it }
    }.let { l -> if (picked.isEmpty()) l.take(((w / 62f).toInt().coerceIn(1, 5) * (h / 84f).toInt().coerceIn(1, 3)).coerceIn(1, 8)) else l }
    if (apps.isEmpty()) { needs("apps", "Choose apps", Action.Edit); return@WidgetSpec }
    description = apps.joinToString { it.second.second }
    if (style == "names") names(apps) else icons(apps)
}

/** The app whose music is on right now is the one thing here that is live. */
private fun Scene.playing(app: AppEntry?, stand: String): Boolean = d.media?.let { it.playing && if (app != null) it.pkg == app.pkg else stand == "music_note" } == true

private fun Scene.icons(apps: List<Pair<AppEntry?, Pair<String, String>>>) {
    val inset = if (bare) 0f else pad * 0.55f
    val box = RectF(inset, inset, w - inset, h - inset)
    val n = apps.size
    val wantLabels = cfg.flag("labels", false)
    fun side(k: Int): Float { val rows = ceil(n / k.toFloat()); return min(box.width() / k, box.height() / rows - if (wantLabels) 15f else 0f) }
    // The column count that gives the largest icons; ties go to the fuller last row, and one row beats a ragged two.
    var cols = (1..n).maxBy { k -> side(k) * 100 - (ceil(n / k.toFloat()) * k - n) }
    if (n % cols != 0 && side(n) > side(cols) * 0.72f) cols = n
    val rows = ceil(n / cols.toFloat()).toInt()
    val cw = box.width() / cols
    val ch = box.height() / rows
    val label = wantLabels && ch > 58 && cw > 44
    val size = min(min(cw, ch - if (label) 17f else 0f) * if (grainy) 0.9f else 0.84f, 92f)
    val shape = PanelShape.entries.firstOrNull { it.name == cfg.opt("cut", "Squircle") } ?: PanelShape.Squircle
    // Rows keep a natural distance instead of drifting apart in a tall widget.
    val rh = min(ch, size * 1.22f + if (label) 17f else 0f)
    apps.forEachIndexed { i, (app, stand) ->
        val row = i / cols
        val inRow = if (row == rows - 1) n - row * cols else cols
        val x = box.left + (box.width() - inRow * cw) / 2 + (i % cols + 0.5f) * cw
        val y = box.centerY() + (row - (rows - 1) / 2f) * rh - if (label) 8.5f else 0f
        val r = square(x, y, size)
        val live = playing(app, stand.first)
        if (grainy) mark(app, stand, r, shape, if (live) c.pop else c.text)
        else {
            val p = Shapes.panel(r, shape, size * 0.32f)
            if (app?.icon != null) image(appBitmap(app, size * u), r, p)
            else { path(p, c.soft); icon(stand.first, x, y, size * 0.52f, if (live) popOn(c.onSoft) else c.onSoft, true) }
        }
        if (label) text(stand.second, x, r.bottom + 14, 11.5f, align = Align.Center, weight = 500, maxW = cw - 4)
        tap(RectF(x - cw / 2, y - size / 2 - 4, x + cw / 2, y + size / 2 + if (label) 20 else 4), app?.let { Action.App(it.pkg) } ?: Action.Edit, size * 0.4f)
    }
}

/** An app as a small display of its own: unlit cells in the chosen shape, the app's mark lit on the same grid. */
private fun Scene.mark(app: AppEntry?, stand: Pair<String, String>, r: RectF, shape: PanelShape, ink: Int) {
    val n = if (app == null) 15 else 17
    val p = cellFor(r.width(), n)
    val box = square(crisp(r.centerX()), crisp(r.centerY()), n * p)
    val art = if (app != null) glyph(app) ?: if (dotted) letter(stand.second) else null else SPRITES[stand.first]
    // Dots only count when they lie wholly inside, so their outline gets half a cell more.
    val outline = panelOutline(if (dotted) inset(box, -p * 0.5f) else box, if (shape == PanelShape.Squircle) PanelShape.Rounded else shape, box.width() * 0.3f)
    if (blocky) {
        path(outline, c.tile)
        if (art != null) sprite(art, box.centerX(), box.centerY(), p * max(art.w, art.h), ink, ink, ink)
    } else if (art != null) spriteField(art, box, outline, p, ink)
    if (art == null) {
        // Nothing to go by in the picture, so the first letter stands for the app.
        val t = stand.second.take(1).uppercase()
        textMid(t, box.centerX(), box.centerY(), fit("M", box.width() * 0.6f, box.height() * 0.5f, 700), ink, Align.Center, 700, Voice.Display)
    }
}

private const val GLYPH = 13

/**
 * The app's icon as a one-colour picture of 13 x 13 cells, or null when it does not survive that. The themed layer comes
 * first; without one, whatever stands out from the icon's own ground is lit.
 */
private fun Scene.glyph(app: AppEntry): Sprite? {
    val n = 128
    val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val cv = Canvas(b)
    fun draw(dr: Drawable, grow: Float) { val g = (n * grow).toInt(); dr.setBounds(-g, -g, n + g, n + g); dr.draw(cv) }
    val ic = app.icon
    val mono = app.mono
    // Adaptive layers keep their art in the middle 66 of 108, so this crop leaves out the empty margin.
    val ground = when {
        mono != null -> { val m = mono.mutate(); m.colorFilter = null; draw(m, 0.36f); null }
        ic is AdaptiveIconDrawable -> { ic.background?.let { draw(it, 0.36f) }; val under = b.getPixel(n / 2, 1); ic.foreground?.let { draw(it, 0.36f) }; under }
        ic != null -> { draw(ic, 0f); b.getPixel(n / 2, n / 10) }
        else -> return null
    }
    val px = IntArray(n * n).also { b.getPixels(it, 0, n, 0, 0, n, n) }
    b.recycle()
    val lit = BooleanArray(n * n) { i -> Color.alpha(px[i]) > 128 && (ground == null || apart(px[i], ground) > 0.2f) }
    // Zoom in on what is lit, or a small mark in a roomy icon would come out as crumbs.
    val xs = (0 until n).filter { x -> (0 until n).any { lit[it * n + x] } }
    val ys = (0 until n).filter { y -> (0 until n).any { lit[y * n + it] } }
    if (xs.isEmpty()) return null
    val side = max(xs.last() - xs.first(), ys.last() - ys.first()) + 1f
    val x0 = (xs.first() + xs.last() + 1 - side) / 2; val y0 = (ys.first() + ys.last() + 1 - side) / 2
    val step = side / GLYPH
    val on = BooleanArray(GLYPH * GLYPH) { i ->
        var hit = 0
        for (v in 0 until 4) for (h in 0 until 4) {
            val x = (x0 + (i % GLYPH + (h + 0.5f) / 4) * step).toInt(); val y = (y0 + (i / GLYPH + (v + 0.5f) / 4) * step).toInt()
            if (x in 0 until n && y in 0 until n && lit[y * n + x]) hit++
        }
        hit >= 8
    }
    if (on.count { it } !in 14..GLYPH * GLYPH * 9 / 10) return null
    return Sprite(*Array(GLYPH) { y -> String(CharArray(GLYPH) { x -> if (on[y * GLYPH + x]) '#' else '.' }) })
}

private fun apart(a: Int, b: Int) = max(abs(lum(a) - lum(b)), (abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))) / 765f)

/** Edge-to-edge icon art, so any phone's icons can be recut to our shape and dyed in the palette. */
private fun Scene.appBitmap(app: AppEntry, px: Float): Bitmap {
    val n = px.toInt().coerceIn(16, 480)
    val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val cv = Canvas(out)
    fun draw(dr: Drawable, grow: Float) { val g = (n * grow).toInt(); dr.setBounds(-g, -g, n + g, n + g); dr.draw(cv) }
    val mono = app.mono
    if (mono != null) {
        cv.drawColor(c.soft or (0xFF shl 24))
        val m = mono.mutate(); m.colorFilter = PorterDuffColorFilter(c.onSoft, PorterDuff.Mode.SRC_IN); draw(m, 0.25f)
        return out
    }
    val ic = app.icon!!
    if (ic is AdaptiveIconDrawable) { ic.background?.let { draw(it, 0.25f) }; ic.foreground?.let { draw(it, 0.25f) } }
    else { cv.drawColor(c.tile or (0xFF shl 24)); draw(ic, -0.13f) }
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
    val a = area.apply { left += pad * 0.2f }
    val perCol = (a.height() / 27f).toInt().coerceAtLeast(1)
    val gap = 16f
    val most = (a.width() / 88f).toInt().coerceIn(1, 3)
    val full = min(apps.size, perCol * most)
    val widest = apps.take(full).maxBy { measure(it.second.second, 100f, 600, Voice.Display) }.second.second
    val room = if (apps.take(full).any { playing(it.first, it.second.first) }) 12f else 0f
    fun wide(k: Int) = (a.width() - gap * (k - 1)) / k
    fun size(k: Int) = min(fit(widest, wide(k) - room, a.height() / ceil(min(apps.size, perCol * k) / k.toFloat()) * 0.52f, 600), 44f)
    // Show as many names as possible, then in the columns that make them largest.
    val cols = (1..most).filter { min(apps.size, perCol * it) == full }.maxBy { size(it) - it * 0.1f }
    val shown = apps.take(full)
    val rows = ceil(shown.size / cols.toFloat()).toInt()
    val cw = wide(cols)
    val sz = size(cols).coerceAtLeast(12f)
    val rh = a.height() / rows
    shown.forEachIndexed { i, (app, stand) ->
        val x = a.left + (i / rows) * (cw + gap)
        val y = a.top + (i % rows + 0.5f) * rh
        val tw = textMid(stand.second, x, y, sz, weight = 600, voice = Voice.Display, maxW = cw)
        if (playing(app, stand.first)) { val q = max(textCell(sz, 600) * 2, 5f); if (blocky) rect(square(x + tw + q, y, q), c.pop) else circle(x + tw + q, y, q / 2, c.pop) }
        tap(RectF(x - pad * 0.6f, y - rh / 2, x + cw, y + rh / 2), app?.let { Action.App(it.pkg) } ?: Action.Edit, 14f)
    }
}
