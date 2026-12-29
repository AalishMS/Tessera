package com.aalish.tessera.widgets.world

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import com.aalish.tessera.core.color.WColors
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.mix
import com.aalish.tessera.core.data.MediaInfo
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

private const val WHITE = -0x1
private const val BLACK = -0x1000000
private const val SHELLAC = 0xFF101013.toInt()

/** What is playing, with controls. There is no progress bar: the widget cannot tick, so it would lie. */
val musicSpec = WidgetSpec(
    id = "music", name = "Now playing", category = Category.Media,
    blurb = "The song that is playing, its artwork and the controls.",
    cols = 4, rows = 2,
    styles = listOf(StyleSpec("card", "Art card"), StyleSpec("cover", "Cover"), StyleSpec("vinyl", "Vinyl"), StyleSpec("strip", "Minimal"), StyleSpec("controls", "Controls")),
    options = listOf(
        OptionSpec.Toggle("tint", "Colours from album art", true),
        OptionSpec.Toggle("motion", "Animated equaliser", true),
    ),
    needs = setOf(Need.Media), refresh = Refresh.Quarter, panel = PanelMode.Own,
) {
    val m = d.media
    if (m == null) { panel(); needs("music_note", "Allow media access", Action.Page("permissions/Media")); return@WidgetSpec }
    val k = Deck(m)
    val seed = m.artSeed
    val colors = if (cfg.flag("tint", true) && seed != null && !k.idle) WColors.resolve(cfg, seed, c.dark, !c.dark) else c
    recolored(colors) {
        description = if (k.idle) "Nothing playing" else "${m.title} by ${m.artist}, ${if (m.playing) "playing" else "paused"}"
        tapAll(if (m.pkg.isNotBlank()) Action.App(m.pkg) else Action.Media("toggle"))
        when {
            s < 64 || (s < 100 && w < 150) -> musicMini(k)
            style == "cover" -> musicCover(k)
            style == "vinyl" -> { panel(); musicVinyl(k) }
            style == "strip" -> { panel(); musicStrip(k) }
            style == "controls" -> { panel(); musicControls(k) }
            else -> { panel(); musicCard(k) }
        }
    }
}

private class Deck(val m: MediaInfo) {
    val idle = m.title.isBlank()
    val title: String = if (idle) "Nothing playing" else m.title
    val artist: String = if (idle) m.app else m.artist.ifBlank { m.album.ifBlank { m.app } }
    val playing = m.playing && !idle
    val art = if (idle) null else m.art
    val length: String = if (m.durationMs > 0 && !idle) (m.durationMs / 1000).let { "%d:%02d".format(it / 60, it % 60) } else ""
}

/** Space inside the panel at [ip] from its edge, or the safe box when the panel is a blob. */
private fun Scene.inner(ip: Float): RectF = when (cfg.shape) {
    com.aalish.tessera.core.model.PanelShape.Rounded, com.aalish.tessera.core.model.PanelShape.Squircle, com.aalish.tessera.core.model.PanelShape.Ticket -> RectF(ip, ip, w - ip, h - ip)
    else -> box
}

private fun Scene.cover(k: Deck, r: RectF, radius: Float) {
    val b = k.art
    if (b != null) { image(b, r, radius); return }
    path(Shapes.squircle(r, radius), c.soft)
    icon(if (k.idle) "music_note" else "album", r.centerX(), r.centerY(), min(r.width(), r.height()) * 0.42f, c.onSoft, true)
}

/** Equaliser with its bottom-left at [x],[base]; nothing when paused. */
private fun Scene.eq(k: Deck, x: Float, base: Float, color: Int = c.accent, size: Float = 14f) {
    if (k.playing) motion(Anim.Equalizer, RectF(x, base - size, x + size * 1.15f, base), color)
}

/** Title over artist. [anchor] -1 puts the block's top at [y], 0 its middle, 1 its bottom. */
private fun Scene.titles(
    k: Deck, left: Float, y: Float, width: Float, size: Float = 15f, ink: Int = c.text, dim: Int = c.dim,
    lines: Int = 1, align: Align = Align.Start, anchor: Int = 0,
) {
    if (width < 20) return
    val sub = k.artist.isNotBlank()
    // A single line gives up a little size before it gives up letters.
    val (sz, face) = if (lines == 1) shrinkShow(k.title, width, size, 600, min(size, 13f)) else size to show(size)
    val th = paragraph(k.title, left, 0f, width, sz, ink, align, 600, face, lines, 1.12f, measureOnly = true)
    val block = th + if (sub) 17.5f else 0f
    val top = when (anchor) { -1 -> y; 1 -> y - block; else -> y - block / 2 }
    paragraph(k.title, left, top, width, sz, ink, align, 600, face, lines, 1.12f)
    val x = when (align) { Align.Start -> left; Align.Center -> left + width / 2; Align.End -> left + width }
    if (sub) text(k.artist, x, top + th + 14.5f, shrink(k.artist, width, 12.5f), dim, align, maxW = width)
}

/**
 * Previous, play or pause, and next across [r]. [n] is how many to show: 1 is play alone, 2 adds next.
 * Play sits on a disc when [disc] is a colour.
 */
private fun Scene.transport(
    k: Deck, r: RectF, n: Int, align: Align = Align.Center, big: Float = min(r.height(), 44f),
    ink: Int = c.text, disc: Int? = c.accent, onDisc: Int = c.onAccent,
) {
    val ops = when { k.idle || n <= 1 -> listOf("toggle"); n == 2 -> listOf("toggle", "next"); else -> listOf("prev", "toggle", "next") }
    val slot = min(r.width() / ops.size, big * 1.3f)
    val dia = min(big, slot - 2)
    val glyph = min(big * 0.64f, slot * 0.8f)
    fun edge(op: String) = (slot - if (op == "toggle") dia else glyph * 0.7f) / 2
    val total = slot * ops.size
    val x0 = when (align) { Align.Start -> r.left - edge(ops.first()); Align.End -> r.right - total + edge(ops.last()); Align.Center -> r.centerX() - total / 2 }
    val y = r.centerY()
    ops.forEachIndexed { i, op ->
        val x = x0 + slot * (i + 0.5f)
        if (op == "toggle") {
            if (disc != null) circle(x, y, dia / 2, disc)
            icon(if (k.playing) "pause" else "play_arrow", x, y, if (disc != null) dia * 0.6f else dia * 0.84f, if (disc != null) onDisc else ink, true)
        } else icon(if (op == "prev") "skip_previous" else "skip_next", x, y, glyph, ink, true)
        tap(RectF(x - slot / 2, min(r.top, y - 20), x + slot / 2, max(r.bottom, y + 20)), Action.Media(op), 20f)
    }
}

private fun buttons(width: Float) = when { width >= 290 -> 3; width >= 262 -> 2; else -> 1 }

/** The rest of a one-row face, right of whatever picture it starts with: titles, then the controls. */
private fun Scene.rowRest(k: Deck, tx: Float, a: RectF, ink: Int = c.text, dim: Int = c.dim, disc: Int? = c.accent, onDisc: Int = c.onAccent) {
    val n = buttons(a.width())
    val bw = (if (k.idle) 1 else n) * 44f
    transport(k, RectF(a.right - bw, a.top, a.right, a.bottom), n, Align.End, 38f, ink, disc, onDisc)
    titles(k, tx, a.centerY(), a.right - bw - 10 - tx, 15f, ink, dim)
}

/** A column beside a tall picture: equaliser on top, titles in the middle, controls at the foot. */
private fun Scene.sideColumn(k: Deck, tx: Float, a: RectF) {
    val tw = a.right - tx
    val timed = k.length.isNotEmpty() && tw >= 96
    val ctl = min(44f, a.height() * 0.3f)
    transport(k, RectF(tx, a.bottom - ctl, a.right, a.bottom), if (tw >= 118) 3 else 2, Align.Start, min(ctl, 42f))
    val bottom = a.bottom - ctl - 8
    val size = (tw * 0.14f).coerceIn(15f, 20f)
    fun two(top: Float) = bottom - top >= size * 2.2f + 17
    // The top line (length, equaliser) gives way when a long title needs its row to wrap.
    val head = (timed || k.playing) && !(measure(k.title, size, 600, show(size)) > tw && !two(a.top + 24) && two(a.top + 2))
    val top = a.top + if (head) 24f else 2f
    if (head) {
        eq(k, a.right - 16, a.top + 15)
        if (timed) text(k.length, tx, a.top + 13, 12.5f, c.dim)
    }
    titles(k, tx, (top + bottom) / 2, tw, size, lines = if (two(top)) 2 else 1)
}

// ---- tiny: the cover and one button ---------------------------------------------------------------------------------------

private fun Scene.musicMini(k: Deck) {
    val b = k.art
    val pictured = b != null && style != "strip" && style != "controls"
    if (b != null && pictured) {
        val p = shapePath()
        image(b, full(), p)
        path(p, BLACK.alpha(0.16f))
        val r = min(s * 0.27f, 20f)
        circle(cx, cy, r, BLACK.alpha(0.46f))
        icon(if (k.playing) "pause" else "play_arrow", cx, cy, r * 1.25f, WHITE, true)
    } else {
        panel()
        val r = min(s * 0.3f, 24f)
        circle(cx, cy, r, c.accent)
        icon(if (k.playing) "pause" else "play_arrow", cx, cy, r * 1.2f, c.onAccent, true)
    }
    tapAll(Action.Media("toggle"))
}

// ---- art card -------------------------------------------------------------------------------------------------------------

private fun Scene.musicCard(k: Deck) {
    if (h < 100) {
        val ip = 10f
        val a = inner(ip)
        val side = a.height()
        val art = RectF(a.left, a.top, a.left + side, a.bottom)
        cover(k, art, innerRadius(ip))
        val tx = art.right + 12
        if (a.right - tx - 52 >= 56) { rowRest(k, tx, a); return }
        // No room for a button column: the cover is the button.
        val r = min(side * 0.22f, 16f)
        if (k.art == null) {
            path(Shapes.squircle(art, innerRadius(ip)), c.soft)
            icon("play_arrow", art.centerX(), art.centerY(), r * 2f, c.onSoft, true)
        } else {
            circle(art.centerX(), art.centerY(), r, BLACK.alpha(0.46f))
            icon(if (k.playing) "pause" else "play_arrow", art.centerX(), art.centerY(), r * 1.25f, WHITE, true)
        }
        tap(art, Action.Media("toggle"))
        titles(k, tx, a.centerY(), a.right - tx, 13.5f, lines = 2)
        return
    }
    if (w >= h * 1.3f) {
        val ip = if (h >= 150) 14f else 12f
        val a = inner(ip)
        val side = min(a.height(), a.width() * 0.46f)
        val below = a.height() - side
        val tx = a.left + side + 16
        if (below < 46) {
            cover(k, RectF(a.left, a.top + below / 2, a.left + side, a.top + below / 2 + side), innerRadius(ip))
            sideColumn(k, tx, a)
            return
        }
        // The cover cannot reach the full height, so the controls take the strip underneath it.
        cover(k, RectF(a.left, a.top, a.left + side, a.top + side), innerRadius(ip))
        val tw = a.right - tx
        eq(k, a.right - 16, a.top + 15)
        titles(k, tx, a.top + side - 1, tw, 16f, lines = ((side - 40) / 19f).toInt().coerceIn(1, 3), anchor = 1)
        transport(k, RectF(a.left, a.top + side + 8, a.right, a.bottom), 3, Align.Center, min(below - 10, 42f))
        return
    }
    val ip = if (w >= 150) 12f else 10f
    val a = inner(ip)
    if (a.width() >= 132 && a.height() < a.width() * 1.45f && a.height() < 240) {
        // Roughly square: cover with play and next stacked beside it, titles along the bottom.
        val side = min(a.height() - 44, a.width() - 52)
        if (side < 56) { musicMini(k); return }
        val art = RectF(a.left, a.top, a.left + side, a.top + side)
        cover(k, art, innerRadius(ip))
        val bx = (art.right + a.right) / 2 + 2
        val disc = min(a.right - art.right - 8, 42f)
        circle(bx, art.top + disc / 2, disc / 2, c.accent)
        icon(if (k.playing) "pause" else "play_arrow", bx, art.top + disc / 2, disc * 0.6f, c.onAccent, true)
        tap(RectF(art.right, a.top - ip, w, art.top + disc + 6), Action.Media("toggle"), 20f)
        if (!k.idle) {
            icon("skip_next", bx, art.bottom - 15, 26f, c.text, true)
            tap(RectF(art.right, art.bottom - 40, w, art.bottom + 6), Action.Media("next"), 20f)
        }
        titles(k, a.left, a.bottom, a.width(), 15f, lines = if (a.bottom - art.bottom >= 62) 2 else 1, anchor = 1)
        return
    }
    // Tall or narrow: a centred stack, like the player it stands in for.
    val ctl = 42f
    val side = min(a.width(), a.height() - 44 - ctl - 6)
    if (side < 56) { musicMini(k); return }
    val big = a.width() >= 200
    val art = RectF(cx - side / 2, a.top, cx + side / 2, a.top + side)
    cover(k, art, innerRadius(ip))
    val mid = (art.bottom + a.bottom - ctl) / 2
    titles(k, a.left, mid, a.width(), if (big) 18f else 15f, align = Align.Center)
    transport(k, RectF(if (big) cx - 84 else a.left, a.bottom - ctl, if (big) cx + 84 else a.right, a.bottom), if (a.width() >= 96) 3 else 1, Align.Center, min(ctl, 40f))
}

// ---- cover: the art is the widget -----------------------------------------------------------------------------------------

private fun Scene.musicCover(k: Deck) {
    val p = shapePath()
    val b = k.art
    if (b != null) image(b, full(), p)
    else path(p, BLACK, linear(0f, 0f, w, h, mix(c.accent, BLACK, 0.3f), mix(c.accent2, BLACK, 0.62f)))
    // Dark enough at the foot for white type, barely there at the top.
    path(p, BLACK, linear(0f, 0f, 0f, h, BLACK.alpha(0.2f), BLACK.alpha(0.1f), BLACK.alpha(0.74f), stops = floatArrayOf(0f, 0.38f, 1f)))
    val a = box
    val dim = WHITE.alpha(0.8f)
    val ink = SHELLAC
    when {
        h < 100 -> {
            path(p, BLACK.alpha(0.2f))
            rowRest(k, a.left, a, WHITE, dim, WHITE, ink)
        }
        a.width() >= 226 -> {
            if (b == null) icon("music_note", a.right - 22, a.top + 22, 40f, WHITE.alpha(0.5f), true)
            eq(k, a.left, a.top + 15, WHITE)
            val bw = if (k.idle) 44f else 132f
            transport(k, RectF(a.right - bw, a.bottom - 44, a.right, a.bottom), 3, Align.End, 42f, WHITE, WHITE, ink)
            titles(k, a.left, a.bottom, a.width() - bw - 14, 19f, WHITE, dim, lines = 2, anchor = 1)
        }
        a.height() >= 230 -> {
            if (b == null) icon("music_note", cx, a.top + (a.height() - 110) / 2, min(s * 0.3f, 72f), WHITE.alpha(0.5f), true)
            eq(k, a.left, a.top + 15, WHITE)
            transport(k, RectF(a.left, a.bottom - 44, a.right, a.bottom), 3, Align.Start, 42f, WHITE, WHITE, ink)
            titles(k, a.left, a.bottom - 56, a.width(), 19f, WHITE, dim, lines = 2, anchor = 1)
        }
        else -> {
            eq(k, a.left, a.top + 15, WHITE)
            val disc = 38f
            circle(a.right - disc / 2, a.top + disc / 2, disc / 2, WHITE)
            icon(if (k.playing) "pause" else "play_arrow", a.right - disc / 2, a.top + disc / 2, disc * 0.6f, ink, true)
            tap(RectF(a.right - disc - 8, 0f, w, a.top + disc + 8), Action.Media("toggle"), 20f)
            titles(k, a.left, a.bottom, a.width(), 16f, WHITE, dim, lines = 2, anchor = 1)
        }
    }
}

// ---- vinyl ----------------------------------------------------------------------------------------------------------------

private fun Scene.record(k: Deck, x: Float, y: Float, r: Float) {
    circle(x, y, r, SHELLAC)
    val step = max(r * 0.05f, 2.4f)
    var g = r * 0.95f
    while (g > r * 0.44f) { ring(x, y, g, 0.6f, WHITE.alpha(0.075f)); g -= step }
    // Two soft highlights opposite each other, the way light falls across grooves.
    val t = 0x00FFFFFF
    val sheen = SweepGradient(x, y, intArrayOf(t, WHITE.alpha(0.17f), t, t, WHITE.alpha(0.12f), t, t), floatArrayOf(0f, 0.09f, 0.18f, 0.5f, 0.59f, 0.68f, 1f))
    sheen.setLocalMatrix(Matrix().apply { setRotate(-62f, x, y) })
    circle(x, y, r, BLACK, sheen)
    ring(x, y, r - 0.6f, 1.2f, WHITE.alpha(0.1f))
    val lr = r * 0.39f
    val b = k.art
    if (b != null) image(b, RectF(x - lr, y - lr, x + lr, y + lr), Path().apply { addCircle(x, y, lr, Path.Direction.CW) })
    else { circle(x, y, lr, c.accent); if (lr >= 16) icon("music_note", x, y - lr * 0.48f, lr * 0.5f, c.onAccent, true) }
    ring(x, y, lr, 1f, BLACK.alpha(0.4f))
    circle(x, y, max(r * 0.04f, 2.2f), 0xFFECE8E1.toInt())
}

private fun Scene.musicVinyl(k: Deck) {
    val a = box
    // Let the record run off the panel's edge, except where there is no edge to run off.
    val crop = !c.clear && !round
    // A blob panel is as wide as it is tall, whatever the cell is: it always takes the stacked layout.
    if (h < 100 && !round) {
        val r = if (crop) h * 0.6f else a.height() / 2
        val dx = if (crop) r * 0.46f else a.left + r
        clipped(shapePath()) { record(k, dx, cy, r) }
        tap(RectF(0f, 0f, dx + r, h), Action.Media("toggle"))
        rowRest(k, dx + r + 12, a)
        return
    }
    if (w >= h * 1.3f && !round) {
        val r = if (crop) min(h * 0.62f, w * 0.31f) else min(a.height() / 2, w * 0.24f)
        val dx = if (crop) r * 0.68f else a.left + r
        clipped(shapePath()) { record(k, dx, cy, r) }
        tap(RectF(0f, 0f, dx + r, h), Action.Media("toggle"))
        sideColumn(k, dx + r + 16, a)
        return
    }
    // Tall: the record hangs from the top, titles and controls underneath.
    val row = a.height() >= 190 && a.width() >= 96
    val foot = 40f + if (row) 46f else 0f
    val edge = a.bottom - foot - 10
    val r = if (crop) min(w * 0.46f, edge * 0.62f) else min(a.width() / 2, (edge - a.top) / 2)
    if (r < 30) { musicMini(k); return }
    val dy = if (crop) edge - r else a.top + r
    clipped(shapePath()) { record(k, cx, dy, r) }
    tap(RectF(0f, 0f, w, edge), Action.Media("toggle"))
    if (row) {
        titles(k, a.left, edge + 10, a.width(), 15f, align = Align.Center, anchor = -1)
        transport(k, RectF(a.left, a.bottom - 40, a.right, a.bottom), 3, Align.Center, 38f)
    } else {
        // No room for a row of controls: play rides on the record's edge and the titles keep the full width.
        val disc = 40f
        val bx = min(cx + r * 0.72f, a.right - disc / 2)
        val by = min(dy + r * 0.72f, edge - disc / 2 + 6)
        circle(bx, by, disc / 2 + 3, if (c.bg ushr 24 > 200) c.bg else SHELLAC)
        circle(bx, by, disc / 2, c.accent)
        icon(if (k.playing) "pause" else "play_arrow", bx, by, disc * 0.6f, c.onAccent, true)
        tap(RectF(bx - 26, by - 26, bx + 26, by + 26), Action.Media("toggle"), 26f)
        titles(k, a.left, a.bottom + 2, a.width(), 15f, anchor = 1)
    }
}

// ---- minimal: the words ---------------------------------------------------------------------------------------------------

private fun Scene.musicStrip(k: Deck) {
    val a = box
    if (h < 100) {
        var tx = a.left
        if (k.playing && a.width() >= 190) { eq(k, a.left, cy + 8, size = 16f); tx += 30 }
        rowRest(k, tx, a, disc = c.soft, onDisc = c.onSoft)
        return
    }
    var lx = a.left
    if (k.playing) { eq(k, a.left, a.top + 14); lx += 24 }
    val timed = k.length.isNotEmpty() && a.width() >= 150
    text(if (k.idle) "Music" else k.m.app.ifBlank { "Now playing" }, lx, a.top + 12.5f, 13f, c.dim, weight = 600, maxW = a.right - lx - if (timed) 44f else 0f)
    if (timed) text(k.length, a.right, a.top + 12.5f, 12.5f, c.dim, Align.End)
    val ctl = 40f
    transport(k, RectF(a.left, a.bottom - ctl, a.right, a.bottom), if (a.width() >= 100) 3 else 2, Align.Start, 38f)
    val top = a.top + 26
    val bottom = a.bottom - ctl - 10
    val zone = bottom - top
    val sub = k.artist.isNotBlank()
    val size = fitParagraph(k.title, a.width(), zone - if (sub) 20f else 0f, 14f, min(34f, a.width() * 0.16f), 600, Voice.Display, 1.08f)
    val th = paragraph(k.title, a.left, 0f, a.width(), size, weight = 600, voice = Voice.Display, lineHeight = 1.08f, measureOnly = true)
    val y = top + (zone - th - if (sub) 20f else 0f) / 2
    paragraph(k.title, a.left - size * 0.03f, y, a.width(), size, weight = 600, voice = Voice.Display, lineHeight = 1.08f)
    if (sub) text(k.artist, a.left, y + th + 16, shrink(k.artist, a.width(), 13.5f), c.dim, maxW = a.width())
}

// ---- controls first -------------------------------------------------------------------------------------------------------

private fun Scene.musicControls(k: Deck) {
    val a = box
    val gap = 6f
    fun button(r: RectF, op: String) {
        val hero = op == "toggle"
        val m = min(r.width(), r.height())
        // Play is a pill; while playing it squares up, so the state reads from the shape as well as the glyph.
        val rad = if (hero && k.playing) m * 0.3f else m / 2
        rect(r, if (hero) c.accent else c.soft, rad)
        val name = when (op) { "prev" -> "skip_previous"; "next" -> "skip_next"; else -> if (k.playing) "pause" else "play_arrow" }
        icon(name, r.centerX(), r.centerY(), min(m * 0.56f, if (hero) 38f else 30f), if (hero) c.onAccent else c.onSoft, true)
        tap(r, Action.Media(op), rad)
    }
    fun across(r: RectF) {
        val n = if (k.idle) 1 else if (r.width() >= 150) 3 else if (r.width() >= 92) 2 else 1
        val ops = when (n) { 3 -> listOf("prev" to 1f, "toggle" to 1.5f, "next" to 1f); 2 -> listOf("toggle" to 1.4f, "next" to 1f); else -> listOf("toggle" to 1f) }
        val unit = (r.width() - gap * (n - 1)) / ops.sumOf { it.second.toDouble() }.toFloat()
        var x = r.left
        for ((op, wt) in ops) { button(RectF(x, r.top, x + unit * wt, r.bottom), op); x += unit * wt + gap }
    }
    if (h < 100) {
        val words = a.width() >= 250
        val bl = if (words) a.left + a.width() * 0.42f else a.left
        if (words) titles(k, a.left, cy, bl - a.left - 12)
        across(RectF(bl, a.top, a.right, a.bottom))
        return
    }
    if (w >= h * 1.3f) {
        val th = 32f
        cover(k, RectF(a.left, a.top, a.left + th, a.top + th), 9f)
        val tx = a.left + th + 10
        eq(k, a.right - 16, a.top + th / 2 + 7)
        text(k.title, tx, a.top + 13, 14.5f, weight = 600, voice = show(14.5f), maxW = a.right - tx - 26)
        if (k.artist.isNotBlank()) text(k.artist, tx, a.top + 29, 12.5f, c.dim, maxW = a.right - tx - 26)
        across(RectF(a.left, a.top + th + 12, a.right, a.bottom))
        return
    }
    titles(k, a.left, a.top, a.width(), 14.5f, anchor = -1)
    val top = a.top + 44
    if (k.idle || a.bottom - top < 96) { across(RectF(a.left, top, a.right, a.bottom)); return }
    val ph = (a.bottom - top - gap) * 0.58f
    button(RectF(a.left, top, a.right, top + ph), "toggle")
    val half = (a.width() - gap) / 2
    button(RectF(a.left, top + ph + gap, a.left + half, a.bottom), "prev")
    button(RectF(a.right - half, top + ph + gap, a.right, a.bottom), "next")
}
