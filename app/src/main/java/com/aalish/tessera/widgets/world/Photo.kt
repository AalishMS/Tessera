package com.aalish.tessera.widgets.world

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.BuiltIn
import com.aalish.tessera.core.data.PhotoLibrary
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.draw.halftone
import com.aalish.tessera.core.draw.mono
import com.aalish.tessera.core.draw.pixelated
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min

private const val WHITE = -0x1
private const val BLACK = -0x1000000
private const val MAT = 0xFFF7F5F0.toInt()
private const val MAT_INK = 0xFF2B2A2E.toInt()

/** A picture to draw. [own] is set for one from the built-in collection. */
private class Shot(val b: Bitmap, val own: BuiltIn?)

/** The user's photos, or one from the built-in collection. The picture is the widget, so it paints no panel behind it. */
val photoSpec = WidgetSpec(
    id = "photo", name = "Photo", category = Category.Media,
    blurb = "A picture on your home screen, from your phone or from the collection that comes with the app.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("plain", "Photo"), StyleSpec("print", "Framed print"), StyleSpec("pair", "Pair")),
    options = listOf(
        OptionSpec.Photos("photos", "Pictures", 12),
        OptionSpec.Choice("finish", "Finish", listOf("auto" to "Match look", "original" to "Original", "dots" to "Dots", "pixels" to "Pixels", "mono" to "Black and white"), "auto"),
        OptionSpec.Choice("rotate", "Change every", listOf("hour" to "Hour", "day" to "Day"), "day"),
        OptionSpec.Choice("caption", "Caption", listOf("none" to "None", "date" to "Date", "time" to "Time", "both" to "Time and date"), "none"),
    ),
    refresh = Refresh.Hourly, panel = PanelMode.Own,
) {
    val refs = cfg.opt("photos").split('|').map { it.trim() }.filter { it.isNotEmpty() }
    val turn = if (cfg.opt("rotate", "day") == "hour") d.today.toEpochDay() * 24 + d.now.hour else d.today.toEpochDay()
    val at = if (refs.isEmpty()) 0 else (turn % refs.size).toInt()
    // The photo whose turn it is, then the one after it. Files that have gone missing are passed over.
    val order = if (refs.isEmpty()) listOf(PhotoLibrary.default.ref) else refs.indices.map { refs[(at + it) % refs.size] }
    val want = (max(w, h) * u).toInt()
    val shots = order.asSequence().mapNotNull { r -> PhotoStore.load(ctx, r, want)?.let { Shot(it, PhotoLibrary.find(r)) } }.take(if (style == "pair") 2 else 1).toList()
    if (shots.isEmpty()) { panel(); needs("add_photo_alternate", "Choose a photo", Action.Edit); return@WidgetSpec }
    description = shots[0].own?.title ?: if (refs.size > 1) "Photo ${at + 1} of ${refs.size}" else "Photo"
    tapAll(Action.Edit)
    when {
        style == "print" && s >= 64 -> photoPrint(shots[0])
        style == "pair" && s >= 64 && max(w, h) >= 120 -> photoPair(shots)
        else -> {
            val p = shapePath()
            if (dots) { panel(); picture(shots[0], aboveCaption(p, box), paper = 0); captionText(box, c.text) }
            else captionOver(picture(shots[0], p), box)
        }
    }
}

/** The chosen finish. "auto" draws the picture in the marks of the widget's look. */
private val Scene.finish get() = cfg.opt("finish", "auto").let { if (it != "auto") it else if (dotted) "dots" else if (blocky) "pixels" else "original" }
private val Scene.dots get() = finish == "dots"

/** Draws a picture in the chosen finish, cropped to [shape] around its subject. [ink] and [paper] are for the dots. Returns the outline it really filled. */
private fun Scene.picture(shot: Shot, shape: Path, ink: Int = c.text, paper: Int = c.bg, pop: Int? = c.pop): Path {
    val r = RectF().also { shape.computeBounds(it, true) }
    val at = PhotoLibrary.place(shot.own, shot.b.width, shot.b.height, r)
    val short = min(r.width(), r.height())
    when (finish) {
        "dots" -> halftone(shot.b, at, shape, (short / 42).coerceIn(3.5f, 5.6f), ink, paper, pop)
        "pixels" -> return pixelated(shot.b, at, shape, (short / 32).coerceIn(4f, 7f), 14)
        "mono" -> mono(shot.b, at, shape)
        else -> image(shot.b, at, shape)
    }
    return shape
}

// ---- captions -------------------------------------------------------------------------------------------------------------

private fun Scene.wantsTime() = cfg.opt("caption", "none").let { it == "time" || it == "both" }
private fun Scene.wantsDate() = cfg.opt("caption", "none").let { it == "date" || it == "both" }

private fun Scene.timeSize(r: RectF) =
    min(fitClock(hourPattern("HH:mm", "h:mm"), r.width(), min(r.height() * 0.17f, 30f), 600), r.width() * 0.3f).coerceAtLeast(14f)

/** Height of the time and date at the foot of [r], or 0 when there is none or no room for it. */
private fun Scene.captionTall(r: RectF): Float {
    if ((!wantsTime() && !wantsDate()) || r.height() < 52 || r.width() < 64) return 0f
    return (if (wantsTime()) digitH(timeSize(r), 600) + 6 else 0f) + (if (wantsDate()) (if (wantsTime()) 12.5f else 15f) + 5 else 0f)
}

/** Time and date at the foot of [r]. */
private fun Scene.captionText(r: RectF, ink: Int) {
    if (captionTall(r) == 0f) return
    val time = wantsTime()
    var base = r.bottom
    if (wantsDate()) {
        val ds = if (time) 12.5f else 15f
        clock("EEE d MMM", "EEE d MMM", r.left, base, ds, if (time) ink.alpha(0.86f) else ink, Align.Start, 600, if (time) Voice.Label else Voice.Display)
        base -= ds + 6
    }
    if (time) timeSize(r).let { clock("HH:mm", "h:mm", r.left - it * 0.04f, base, it, ink, Align.Start, 600) }
}

/** The caption in white over a photo that fills [p]. A soft shade goes under it first, so it reads on any picture. */
private fun Scene.captionOver(p: Path, r: RectF) {
    val tall = captionTall(r)
    if (tall == 0f) return
    val b = RectF().also { p.computeBounds(it, true) }
    val top = max(b.top, r.bottom - tall * 2.1f)
    clipped(p) { rect(RectF(b.left, top, b.right, b.bottom), BLACK, shader = linear(0f, top, 0f, b.bottom, BLACK.alpha(0f), BLACK.alpha(0.2f), BLACK.alpha(0.5f), stops = floatArrayOf(0f, 0.5f, 1f))) }
    captionText(r, WHITE)
}

/** [p] without the strip the caption needs. Text cannot be read on top of dots, so they stop above it. */
private fun Scene.aboveCaption(p: Path, r: RectF): Path {
    val tall = captionTall(r)
    if (tall == 0f) return p
    val b = RectF().also { p.computeBounds(it, true) }
    return Path().apply { addRect(b.left, b.top, b.right, r.bottom - tall - 7, Path.Direction.CW); op(p, Path.Op.INTERSECT) }
}

// ---- framed print ---------------------------------------------------------------------------------------------------------

/** The picture behind a wide mat, a little heavier at the foot, the way a print is framed. It keeps close to its own proportions. */
private fun Scene.photoPrint(shot: Shot) {
    // With no panel to act as the mat, it is paper white.
    val paper = cfg.backdrop == Backdrop.Clear || cfg.backdrop == Backdrop.Outline
    if (paper) path(shapePath(), MAT) else panel()
    val ink = if (paper) MAT_INK else c.text
    val edge = if (ink.tone() > 50) WHITE.alpha(0.12f) else BLACK.alpha(0.12f)
    fun hang(p: Path) {
        // The pop colour is picked for the wallpaper there, not for paper.
        picture(shot, p, ink, 0, if (paper) null else c.pop)
        // A hairline where the mat is cut, so a pale sky does not melt into it.
        if (!dots) strokePath(p, 0.7f, edge)
    }
    if (round || cfg.shape == PanelShape.Pill || cfg.shape == PanelShape.Arch) {
        // A curved frame gets an opening of the same curve.
        val m = s * 0.12f
        val r = RectF(m, m, w - m, h - m)
        hang(Shapes.panel(r, cfg.shape, innerRadius(m)))
        return
    }
    val m = (s * 0.13f).coerceIn(9f, 34f)
    val captioned = (wantsTime() || wantsDate()) && s >= 110
    val foot = if (captioned) max(m * 1.2f, 30f) else m * 1.2f
    val room = RectF(m, m, w - m, h - foot)
    // Shape the opening after the picture, but never so far that the mat swallows it.
    val box = room.width() / room.height()
    val own = shot.b.width / shot.b.height.toFloat()
    val ratio = own.coerceIn(box / 1.16f, box * 1.16f)
    val ow = min(room.width(), room.height() * ratio)
    val oh = min(room.height(), room.width() / ratio)
    val r = rectOf(room.centerX() - ow / 2, room.centerY() - oh / 2, ow, oh)
    hang(Path().apply { addRect(r, Path.Direction.CW) })
    if (!captioned) return
    val y = r.bottom + (h - r.bottom) / 2 + 4.2f
    when {
        wantsTime() && wantsDate() && r.width() >= 110 -> {
            clock("d MMMM", "d MMMM", r.left, y, 12f, ink.alpha(0.75f), Align.Start, 500, Voice.Label)
            clock("HH:mm", "h:mm", r.right, y, 12f, ink.alpha(0.75f), Align.End, 500, Voice.Label)
        }
        wantsTime() -> clock("HH:mm", "h:mm", r.centerX(), y, 12f, ink.alpha(0.75f), Align.Center, 500, Voice.Label)
        else -> clock("d MMMM", "d MMMM", r.centerX(), y, 12f, ink.alpha(0.75f), Align.Center, 500, Voice.Label)
    }
}

// ---- pair -----------------------------------------------------------------------------------------------------------------

/** Two pictures side by side, the first a little larger. A single picture runs across both halves instead. */
private fun Scene.photoPair(shots: List<Shot>) {
    val gap = 5f
    val shape = shapePath()
    val across = w >= h
    val two = shots.size > 1
    val cut = (if (across) w else h) * if (two) 0.58f else 0.5f
    val first = if (across) RectF(0f, 0f, cut - gap / 2, h) else RectF(0f, 0f, w, cut - gap / 2)
    val second = if (across) RectF(cut + gap / 2, 0f, w, h) else RectF(0f, cut + gap / 2, w, h)
    fun tile(r: RectF) = Path().apply { addRoundRect(r, 7f, 7f, Path.Direction.CW); op(shape, Path.Op.INTERSECT) }
    val p1 = tile(first)
    val p2 = tile(second)
    val inset = min(pad, 14f)
    val foot = RectF(first.left + inset, first.top + inset, first.right - inset, first.bottom - inset)
    fun whole(a: Path) = Path().apply { addPath(a); addPath(p2) }
    if (dots) {
        path(p1, c.bg); path(p2, c.bg)
        val q = aboveCaption(p1, foot)
        picture(shots[0], if (two) q else whole(q), paper = 0)
        if (two) picture(shots[1], p2, paper = 0)
        captionText(foot, c.text)
        return
    }
    val filled = picture(shots[0], if (two) p1 else whole(p1))
    if (two) picture(shots[1], p2)
    captionOver(Path().apply { op(filled, p1, Path.Op.INTERSECT) }, foot)
}
