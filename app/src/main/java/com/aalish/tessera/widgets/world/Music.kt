package com.aalish.tessera.widgets.world

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.WColors
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.MediaInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.columns
import com.aalish.tessera.core.draw.dial
import com.aalish.tessera.core.draw.halftone
import com.aalish.tessera.core.draw.meter
import com.aalish.tessera.core.draw.pixelated
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WHITE = -0x1
private const val BLACK = -0x1000000

/**
 * What is playing, with controls. The position is only as fresh as the last redraw, so a playing track asks for one every
 * minute, and it is shown as a bar without a time that would be wrong seconds later.
 */
val musicSpec = WidgetSpec(
    id = "music", name = "Now playing", category = Category.Media,
    blurb = "The song that is playing, its artwork and the controls.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("cover", "Cover"), StyleSpec("card", "Art card"), StyleSpec("strip", "Words")),
    options = listOf(
        OptionSpec.Toggle("tint", "Colours from album art", true),
        OptionSpec.Toggle("motion", "Animated equaliser", true),
    ),
    needs = setOf(Need.Media), refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    val m = d.media
    if (m == null) { panel(); needs("music_note", "Allow media access", Action.Page("permissions/Media")); return@WidgetSpec }
    val k = Deck(m)
    if (k.playing && k.at != null) staleAfter(Refresh.Minute)
    val seed = m.artSeed
    val colors = if (cfg.flag("tint", true) && seed != null && !k.idle) WColors.resolve(cfg, seed, c.dark, !c.dark) else c
    recolored(colors) {
        description = if (k.idle) "Nothing playing" else "${m.title} by ${m.artist}, ${if (m.playing) "playing" else "paused"}"
        tapAll(if (m.pkg.isNotBlank()) Action.App(m.pkg) else Action.Media("toggle"))
        when {
            s < 64 || (s < 100 && w < 150) -> musicMini(k)
            style == "strip" -> { panel(); musicWords(k) }
            style == "card" -> { panel(); musicCard(k) }
            grainy -> { panel(); coverMarks(k) }
            else -> musicCover(k)
        }
    }
}

private class Deck(val m: MediaInfo) {
    val idle = m.title.isBlank()
    val title: String = if (idle) "Nothing playing" else m.title
    val artist: String = if (idle) m.app else m.artist.ifBlank { m.album.ifBlank { m.app } }
    val playing = m.playing && !idle
    val art = if (idle) null else m.art
    /** How far into the track, when the player says. */
    val at: Float? = if (!idle && m.durationMs > 0 && m.positionMs >= 0) (m.positionMs.toFloat() / m.durationMs).coerceIn(0f, 1f) else null
    val glyph get() = if (playing) "pause" else "play_arrow"
}

/** Space inside the panel at [ip] from its edge, or the safe box when the panel is a blob. */
private fun Scene.inner(ip: Float): RectF = when (cfg.shape) {
    PanelShape.Rounded, PanelShape.Squircle, PanelShape.Ticket -> RectF(ip, ip, w - ip, h - ip)
    else -> box
}

// ---- pieces ---------------------------------------------------------------------------------------------------------------

/** One mark of the picture. */
private fun Scene.artPitch(r: RectF) = crisp((min(r.width(), r.height()) / 34f).coerceIn(2.6f, 4.5f))

/** The album art inside [shape], in the marks of the look. Without art a silent or a busy equaliser stands in. */
private fun Scene.picture(k: Deck, r: RectF, shape: Path, bars: RectF = r) {
    val b = k.art
    when {
        b == null && grainy -> {
            val n = (bars.width() / (pitch * 3.3f)).roundToInt().coerceAtLeast(3)
            val seed = k.title.hashCode() % 97
            columns(bars, List(n) { if (k.idle) 0f else 0.5f + 0.24f * sin(it * 1.7f + seed) + 0.2f * sin(it * 0.61f + seed * 2) }, pitch * 1.3f) { if (k.idle) c.track else lit }
        }
        b == null -> { path(shape, c.soft); icon(if (k.idle) "music_note" else "album", bars.centerX(), bars.centerY(), min(bars.width(), bars.height()) * 0.42f, c.onSoft, true) }
        dotted -> halftone(b, r, shape, artPitch(r), c.text, 0, c.pop)
        blocky -> pixelated(b, r, shape, artPitch(r) * 1.1f, 14)
        else -> image(b, r, shape)
    }
}

/** Equaliser with its bottom-left at [x],[base]; nothing when paused. It moves smoothly, so only the smooth look has it. */
private fun Scene.eq(k: Deck, x: Float, base: Float, color: Int = c.accent, size: Float = 14f) {
    if (k.playing && !grainy) motion(Anim.Equalizer, RectF(x, base - size, x + size * 1.15f, base), color)
}

/** The position in the track from [l] to [r], centred on [y]. */
private fun Scene.track(k: Deck, l: Float, r: Float, y: Float, color: Int = c.accent, track: Int = c.track, tip: Int = c.pop) {
    val at = k.at ?: return
    val t = if (grainy) 2.6f else 2f
    meter(RectF(l, y - t, r, y + t), at, color, track, tip)
}

/** Title over artist. [anchor] -1 puts the block's top at [y], 0 its middle, 1 its bottom. */
private fun Scene.titles(
    k: Deck, left: Float, y: Float, width: Float, size: Float = 15f, ink: Int = c.text, dim: Int = c.dim,
    lines: Int = 1, align: Align = Align.Start, anchor: Int = 0, floor: Float = Float.MAX_VALUE,
) {
    if (width < 20) return
    val sub = k.artist.isNotBlank()
    // One line gives up some size before it wraps, and wraps before it gives up letters.
    val (one, oneFace) = snugShow(k.title, width, size, 600, min(size, if (lines > 1) size * 0.8f else 12f))
    // A word too long for the line would be broken in the middle, so then one shortened line does better.
    val single = measure(k.title, one, 600, oneFace) <= width + 0.5f || lines == 1 || k.title.split(' ').any { measure(it, 12f, 600) > width }
    val sz = if (single) one else fitParagraph(k.title, width, size * 0.8f * 1.12f * lines + 2, 12f, size * 0.86f, 600, show(size * 0.8f), 1.12f)
    val face = if (single) oneFace else show(sz)
    val n = if (single) 1 else lines
    val th = paragraph(k.title, left, 0f, width, sz, ink, align, 600, face, n, 1.12f, measureOnly = true)
    val block = th + if (sub) 17.5f else 0f
    val top = min(when (anchor) { -1 -> y; 1 -> y - block; else -> y - block / 2 }, floor - block)
    paragraph(k.title, left, top, width, sz, ink, align, 600, face, n, 1.12f)
    val x = when (align) { Align.Start -> left; Align.Center -> left + width / 2; Align.End -> left + width }
    if (sub) text(k.artist, x, top + th + 14.5f, snug(k.artist, width, 13f), dim, align, maxW = width)
}

/** Play or pause on its disc: the one solid shape on the widget. */
private fun Scene.play(k: Deck, x: Float, y: Float, dia: Float, disc: Int = c.accent, onDisc: Int = c.onAccent) {
    circle(x, y, dia / 2, disc)
    icon(k.glyph, x, y, dia * 0.56f, onDisc, true)
    val r = max(dia / 2 + 4, 20f)
    tap(RectF(x - r, y - r, x + r, y + r), Action.Media("toggle"), r)
}

/** Previous, play or pause, and next across [r]. [n] is how many to show: 1 is play alone, 2 adds next. */
private fun Scene.transport(k: Deck, r: RectF, n: Int, align: Align = Align.Center, big: Float = min(r.height(), 44f), ink: Int = c.text, disc: Int = c.accent, onDisc: Int = c.onAccent) {
    val ops = when { k.idle || n <= 1 -> listOf("toggle"); n == 2 -> listOf("toggle", "next"); else -> listOf("prev", "toggle", "next") }
    val slot = min(r.width() / ops.size, big * 1.3f)
    val dia = min(big, slot - 2)
    val glyph = min(big * 0.6f, slot * 0.8f)
    fun edge(op: String) = (slot - if (op == "toggle") dia else glyph * if (grainy) 0.9f else 0.7f) / 2
    val total = slot * ops.size
    val x0 = when (align) { Align.Start -> r.left - edge(ops.first()); Align.End -> r.right - total + edge(ops.last()); Align.Center -> r.centerX() - total / 2 }
    val y = r.centerY()
    ops.forEachIndexed { i, op ->
        val x = x0 + slot * (i + 0.5f)
        if (op == "toggle") play(k, x, y, dia, disc, onDisc)
        else {
            icon(if (op == "prev") "skip_previous" else "skip_next", x, y, glyph, ink, true)
            tap(RectF(x - slot / 2, min(r.top, y - 20), x + slot / 2, max(r.bottom, y + 20)), Action.Media(op), 20f)
        }
    }
}

private fun buttons(width: Float) = when { width >= 290 -> 3; width >= 240 -> 2; else -> 1 }

/** The rest of a one-row face, right of whatever picture it starts with: titles and controls, over the position. */
private fun Scene.rowRest(k: Deck, a: RectF, across: Float = a.width(), size: Float = 16f) {
    val foot = if (k.at != null && a.height() >= 60) 13f else 0f
    val n = buttons(across)
    val bw = (if (k.idle) 1 else n) * 42f
    val top = RectF(a.left, a.top, a.right, a.bottom - foot)
    transport(k, RectF(a.right - bw, top.top, a.right, top.bottom), n, Align.End, 38f)
    titles(k, a.left, top.centerY(), a.width() - bw - 10, size, lines = if (top.height() >= 56 && a.width() - bw < 110) 2 else 1)
    if (foot > 0) track(k, a.left, a.right, a.bottom - 3)
}

// ---- tiny: the cover and one button ---------------------------------------------------------------------------------------

private fun Scene.musicMini(k: Deck) {
    tapAll(Action.Media("toggle"))
    if (k.art != null && style != "strip") {
        val r = min(s * 0.27f, 20f)
        val p = panelOutline()
        if (grainy) {
            panel()
            // The marks keep clear of the button instead of running under it.
            picture(k, full(), Path(p).apply { op(ringOf(cx, cy, r + 3), Path.Op.DIFFERENCE) })
        } else picture(k, full(), p)
        play(k, cx, cy, r * 2, if (grainy) c.accent else WHITE, if (grainy) c.onAccent else 0xFF101013.toInt())
        return
    }
    panel()
    val r = min(min(box.width(), box.height()) / 2, 34f)
    val at = k.at
    if (at != null) dial(cx, cy, r - 2.5f, 5f, at, tip = c.pop)
    play(k, cx, cy, if (at != null) min(r * 1.36f, (r - 9) * 2) else r * 1.7f)
}

private fun ringOf(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

// ---- cover: the art is the widget -----------------------------------------------------------------------------------------

private fun Scene.musicCover(k: Deck) {
    val p = panelOutline()
    val b = k.art
    if (b != null) image(b, full(), p) else path(p, mix(c.accent, BLACK, 0.62f))
    val a = box
    val dim = WHITE.alpha(0.86f)
    val ink = 0xFF101013.toInt()
    val off = WHITE.alpha(0.3f)
    if (h < 100) {
        path(p, BLACK, linear(0f, 0f, w, 0f, BLACK.alpha(0.78f), BLACK.alpha(0.66f), BLACK.alpha(0.34f), stops = floatArrayOf(0f, 0.55f, 1f)))
        val n = buttons(a.width())
        val bw = (if (k.idle) 1 else n) * 42f
        transport(k, RectF(a.right - bw, a.top, a.right, a.bottom), n, Align.End, 38f, WHITE, WHITE, ink)
        titles(k, a.left, cy, a.width() - bw - 12, 17f, WHITE, dim, lines = 2)
        return
    }
    val wideOne = a.width() >= 226
    val tallOne = !wideOne && a.height() >= 230
    val foot = (if (k.at != null) 14f else 0f) + if (tallOne) 54f else 0f
    val words = 58f + foot
    // Black from just above the words down, whatever the picture does there.
    path(p, BLACK, linear(0f, 0f, 0f, h, BLACK.alpha(0f), BLACK.alpha(0.06f), BLACK.alpha(0.7f), BLACK.alpha(0.86f), stops = floatArrayOf(0f, ((h - words - 60) / h).coerceIn(0.05f, 0.7f), ((h - words) / h).coerceIn(0.2f, 0.85f), 1f)))
    if (b == null) icon("music_note", cx, a.top + (a.height() - words) / 2, min(s * 0.3f, 64f), WHITE.alpha(0.7f), true)
    eq(k, a.left, a.top + 15, WHITE)
    track(k, a.left, a.right, a.bottom - 2.5f, WHITE, off, WHITE)
    val base = a.bottom - if (k.at != null) 14f else 0f
    when {
        wideOne -> {
            val n = if (a.width() >= 270) 3 else 2
            val bw = if (k.idle) 42f else if (n == 3) 126f else 86f
            transport(k, RectF(a.right - bw, base - 42, a.right, base), n, Align.End, 42f, WHITE, WHITE, ink)
            titles(k, a.left, base - 21, a.width() - bw - 14, 20f, WHITE, dim, lines = 2, floor = base)
        }
        tallOne -> {
            transport(k, RectF(a.left, base - 44, a.right, base), 3, Align.Start, 42f, WHITE, WHITE, ink)
            titles(k, a.left, base - 56, a.width(), 20f, WHITE, dim, lines = 2, anchor = 1)
        }
        else -> {
            play(k, a.right - 19, a.top + 19, 38f, WHITE, ink)
            titles(k, a.left, base, a.width(), 17f, WHITE, dim, lines = 2, anchor = 1)
        }
    }
}

/**
 * The cover in dots and pixels: the picture runs to three edges of the panel and breaks up towards the words, which sit
 * on the bare panel and so always read.
 */
private fun Scene.coverMarks(k: Deck) {
    val a = box
    if (h < 100) {
        // Side by side, breaking up to the right.
        val small = w < 220
        val aw = if (small) h * 0.66f else min(w * 0.34f, h * 1.7f)
        val r = 19f
        val hole = if (small) RectF(aw * 0.5f - r, cy - r, aw * 0.5f + r, cy + r) else null
        bleed(k, RectF(0f, 0f, aw, h), hole, right = true)
        val rest = RectF(aw + if (small) 8f else 12f, a.top, a.right, a.bottom)
        if (!small) { rowRest(k, rest, if (rest.width() >= 250) 300f else 250f, 18f); return }
        play(k, aw * 0.5f, cy, r * 2 - 4)
        val foot = if (k.at != null) 13f else 0f
        titles(k, rest.left, (a.top + a.bottom - foot) / 2, rest.width(), 15f, lines = 2)
        if (foot > 0) track(k, rest.left, rest.right, a.bottom - 3)
        return
    }
    val foot = if (k.at != null) 17f else 0f
    if (a.width() >= 226) {
        val split = a.bottom - 40 - foot - 8
        bleed(k, RectF(0f, 0f, w, split))
        track(k, a.left, a.right, split + 9)
        val n = if (a.width() >= 270) 3 else 2
        val bw = if (k.idle) 40f else if (n == 3) 122f else 82f
        transport(k, RectF(a.right - bw, a.bottom - 38, a.right, a.bottom + 2), n, Align.End, 40f)
        titles(k, a.left, a.bottom - 18, a.width() - bw - 14, 22f)
        return
    }
    val tallOne = a.height() >= 230
    val ctl = if (tallOne) 54f else 0f
    val two = tallOne && a.width() < 160
    val words = if (two) 58f else 40f
    val split = a.bottom - ctl - foot - words - 6
    val dia = 40f
    val bx = a.right - dia / 2
    val by = split - dia / 2
    bleed(k, RectF(0f, 0f, w, split), if (tallOne) null else RectF(bx - dia / 2 - 4, by - dia / 2 - 4, bx + dia / 2 + 4, by + dia / 2 + 4))
    track(k, a.left, a.right, split + 9)
    titles(k, a.left, a.bottom - ctl + 2, a.width(), if (tallOne) 20f else 18f, lines = if (two) 2 else 1, anchor = 1)
    if (tallOne) transport(k, RectF(a.left, a.bottom - 42, a.right, a.bottom), 3, Align.Start, 42f)
    else play(k, bx, by, dia)
}

/** The picture filling [r] to the edges of the panel, breaking up over its last rows (or columns), clear of [hole]. */
private fun Scene.bleed(k: Deck, r: RectF, hole: RectF? = null, right: Boolean = false) {
    val b = k.art
    val shape = Path().apply { addRect(r, Path.Direction.CW); op(panelOutline(), Path.Op.INTERSECT) }
    val gap = hole?.let { ringOf(it.centerX(), it.centerY(), it.width() / 2) }
    if (b == null) {
        val edge = pad
        gap?.let { shape.op(it, Path.Op.DIFFERENCE) }
        clipped(shape) { picture(k, r, shape, RectF(r.left + edge, r.top + edge, r.right - if (right) 0f else edge, r.bottom - if (right) edge else 4f)) }
        return
    }
    if (dotted) {
        // Dimmed towards the words before it becomes dots, so the dots shrink away.
        val q = 2f
        val lost = if (c.text.tone() > 50) BLACK else WHITE
        val copy = Bitmap.createBitmap((r.width() * q).toInt().coerceAtLeast(1), (r.height() * q).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        onto(Canvas(copy).apply { scale(q, q); translate(-r.left, -r.top) }) {
            image(b, r, Path().apply { addRect(r, Path.Direction.CW) })
            val from = if (right) r.left + r.width() * 0.6f else r.top + r.height() * 0.66f
            rect(r, BLACK, shader = if (right) linear(from, 0f, r.right, 0f, lost.alpha(0f), lost) else linear(0f, from, 0f, r.bottom, lost.alpha(0f), lost))
        }
        gap?.let { shape.op(it, Path.Op.DIFFERENCE) }
        halftone(copy, r, shape, artPitch(r), c.text, 0, c.pop)
        return
    }
    // Pixels drop out in an ordered pattern: a quarter, a half, then three quarters of them.
    val cell = artPitch(r) * 1.1f
    val cols = (r.width() / cell).roundToInt().coerceAtLeast(1)
    val rows = (r.height() / cell).roundToInt().coerceAtLeast(1)
    val cw = r.width() / cols
    val ch = r.height() / rows
    val n = 4
    val keep = Path()
    for (j in 0 until rows) for (i in 0 until cols) {
        val deep = if (right) i - (cols - n) else j - (rows - n)
        val x = if (right) j else i
        val on = when (deep) { 0 -> x % 4 != 1; 1 -> (x + 1) % 2 == 0; 2 -> x % 2 == 0; 3 -> x % 4 == 2; else -> true }
        if (deep >= 0 && on) keep.addRect(r.left + i * cw, r.top + j * ch, r.left + (i + 1) * cw, r.top + (j + 1) * ch, Path.Direction.CW)
    }
    keep.addRect(r.left, r.top, if (right) r.right - n * cw else r.right, if (right) r.bottom else r.bottom - n * ch, Path.Direction.CW)
    keep.op(panelOutline(), Path.Op.INTERSECT)
    gap?.let { keep.op(it, Path.Op.DIFFERENCE) }
    pixelated(b, r, keep, cell, 14)
}

// ---- art card -------------------------------------------------------------------------------------------------------------

private fun Scene.cover(k: Deck, r: RectF, radius: Float) = picture(k, r, outline(r, radius))

private fun Scene.musicCard(k: Deck) {
    if (h < 100) {
        val ip = 10f
        val a = inner(ip)
        val side = a.height()
        // Next to a square there would be too little left for the words, so there the cover is cropped upright.
        val art = RectF(a.left, a.top, a.left + if (a.width() - side - 12 < 128) min(side, a.width() * 0.35f) else side, a.bottom)
        cover(k, art, innerRadius(ip))
        tap(art, Action.Media("toggle"))
        val rest = RectF(art.right + 11, a.top + 2, a.right, a.bottom - 2)
        if (rest.width() >= 128) { rowRest(k, rest, a.width()); return }
        // No room for a button: the cover is the button, and the words get the rest.
        val foot = if (k.at != null) 13f else 0f
        titles(k, rest.left, (rest.top + rest.bottom - foot) / 2, rest.width(), 15f, lines = 2)
        if (foot > 0) track(k, rest.left, rest.right, rest.bottom - 3)
        return
    }
    if (w >= h * 1.3f) {
        val ip = if (h >= 150) 16f else 12f
        val a = inner(ip)
        val side = min(a.height(), a.width() * 0.48f)
        val tx = a.left + side + 18
        val tw = a.right - tx
        cover(k, RectF(a.left, cy - side / 2, a.left + side, cy + side / 2), innerRadius(ip))
        val top = cy - side / 2
        val bottom = cy + side / 2
        val ctl = min(42f, side * 0.32f)
        eq(k, a.right - 16, top + 15)
        transport(k, RectF(tx, bottom - ctl, a.right, bottom), if (tw >= 112) 3 else 2, Align.Start, ctl)
        val bar = k.at != null && side >= 110
        val low = bottom - ctl - if (bar) 26f else 10f
        if (bar) track(k, tx, a.right, bottom - ctl - 16)
        val head = if (k.playing && !grainy) 20f else 0f
        titles(k, tx, (top + head + low) / 2, tw, (tw * 0.16f).coerceIn(16f, 24f), lines = if (low - top - head >= 56) 2 else 1)
        return
    }
    val ip = if (w >= 150) 14f else 11f
    val a = inner(ip)
    val bar = k.at != null
    if (a.width() >= 132 && a.height() < a.width() * 1.45f && a.height() < 240) {
        // Roughly square: cover with play and next stacked beside it, titles along the bottom.
        val side = min(a.height() - 44 - if (bar) 16f else 0f, a.width() - 52)
        if (side < 56) { musicMini(k); return }
        val art = RectF(a.left, a.top, a.left + side, a.top + side)
        cover(k, art, innerRadius(ip))
        val disc = min(a.right - art.right - 10, 40f)
        val bx = a.right - disc / 2
        play(k, bx, art.top + disc / 2, disc)
        if (!k.idle) {
            icon("skip_next", bx, art.bottom - 13, 24f, c.text, true)
            tap(RectF(art.right, art.bottom - 40, w, art.bottom + 6), Action.Media("next"), 20f)
        }
        if (bar) track(k, a.left, a.right, a.bottom - 3)
        titles(k, a.left, (art.bottom + a.bottom - if (bar) 10f else 0f) / 2 + 1, a.width(), 18f)
        return
    }
    // Tall or narrow: a stack, like the player it stands in for.
    val ctl = 40f
    val most = a.height() - 44 - ctl - 4
    val fits = bar && min(a.width(), most - 16) >= a.width() * 0.9f
    val side = min(a.width(), most - if (fits) 16f else 0f)
    if (side < 56) { musicMini(k); return }
    val big = a.width() >= 200
    val art = RectF(cx - side / 2, a.top, cx + side / 2, a.top + side)
    picture(k, art, outline(art, innerRadius(ip)))
    val low = a.bottom - ctl - if (fits) 18f else 0f
    titles(k, a.left, (art.bottom + low) / 2, a.width(), if (big) 22f else 16f, align = if (big) Align.Start else Align.Center)
    if (fits) track(k, a.left, a.right, a.bottom - ctl - 12)
    transport(k, RectF(if (big) cx - 84 else a.left, a.bottom - ctl, if (big) cx + 84 else a.right, a.bottom), if (a.width() >= 96) 3 else 1, Align.Center, ctl)
}

// ---- words: the title as large as it goes ---------------------------------------------------------------------------------

private fun Scene.musicWords(k: Deck) {
    val a = box
    if (h < 100) { rowRest(k, a, size = 24f); return }
    val ctl = 40f
    val beside = a.width() >= 220
    val bar = k.at != null
    val bw = if (k.idle) ctl else 124f
    transport(k, RectF(a.left, a.bottom - ctl, if (beside) a.left + bw else a.right, a.bottom), if (a.width() >= 96) 3 else 2, Align.Start, ctl)
    if (bar) { if (beside) track(k, a.left + bw + 20, a.right, a.bottom - ctl / 2) else track(k, a.left, a.right, a.bottom - ctl - 13) }
    val bottom = a.bottom - ctl - if (bar && !beside) 26f else 14f
    val sub = if (k.artist.isNotBlank()) 24f else 0f
    val zone = bottom - a.top - sub
    // Three lines of a long title still read; more than that and the size gives way.
    val size = fitParagraph(k.title, a.width(), zone, 15f, min(64f, zone * 0.9f), 600, Voice.Display, 1.08f)
    val line = paragraph("0", 0f, 0f, a.width(), size, weight = 600, voice = Voice.Display, lineHeight = 1.08f, measureOnly = true)
    val th = paragraph(k.title, a.left, a.top - size * 0.1f, a.width(), size, weight = 600, voice = Voice.Display, maxLines = max(1, ((zone + size * 0.1f) / line + 0.05f).toInt()), lineHeight = 1.08f)
    if (sub > 0) text(k.artist, a.left, a.top - size * 0.1f + th + 16, snug(k.artist, a.width(), 15f), c.dim, maxW = a.width())
}
