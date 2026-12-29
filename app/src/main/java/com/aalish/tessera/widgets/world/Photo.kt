package com.aalish.tessera.widgets.world

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.Scene
import com.aalish.tessera.core.draw.Shapes
import com.aalish.tessera.core.draw.Voice
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.StyleSpec
import com.aalish.tessera.core.model.WidgetSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val WHITE = -0x1
private const val BLACK = -0x1000000
private const val PAPER = 0xFFFBF9F4.toInt()
private const val PAPER_INK = 0xFF2B2A2E.toInt()
private const val FILM = 0xFF17171A.toInt()

/** The user's own photos in a frame. The picture is the widget, so it paints no panel behind it. */
val photoSpec = WidgetSpec(
    id = "photo", name = "Photo", category = Category.Media,
    blurb = "Your photos in a frame, changing with the hour or the day.",
    cols = 2, rows = 2,
    styles = listOf(StyleSpec("plain", "Full"), StyleSpec("polaroid", "Polaroid"), StyleSpec("film", "Film strip"), StyleSpec("pair", "Pair"), StyleSpec("arch", "Arch")),
    options = listOf(
        OptionSpec.Photos("photos", "Photos", 12),
        OptionSpec.Choice("rotate", "Change every", listOf("hour" to "Hour", "day" to "Day"), "day"),
        OptionSpec.Choice("caption", "Caption", listOf("none" to "None", "date" to "Date", "time" to "Time", "both" to "Time and date"), "none"),
    ),
    refresh = Refresh.Hourly, panel = PanelMode.Own,
) {
    val paths = cfg.opt("photos").split('|').map { it.trim() }.filter { it.isNotEmpty() }
    val turn = if (cfg.opt("rotate", "day") == "hour") d.today.toEpochDay() * 24 + d.now.hour else d.today.toEpochDay()
    val want = (max(w, h) * u).toInt()
    // The photo whose turn it is, then the ones after it. Files that have gone missing are passed over.
    val shots: List<Bitmap> = when {
        paths.isNotEmpty() -> paths.indices.asSequence().mapNotNull { PhotoStore.load(paths[((turn + it) % paths.size).toInt()], want) }.take(3).toList()
        d.sample -> listOf(SampleData.art())
        else -> emptyList()
    }
    if (shots.isEmpty()) { panel(); needs("add_photo_alternate", "Choose a photo", Action.Edit); return@WidgetSpec }
    description = if (paths.size > 1) "Photo ${(turn % paths.size).toInt() + 1} of ${paths.size}" else "Photo"
    tapAll(Action.Edit)
    when {
        s < 64 || (style == "pair" && s < 90 && max(w, h) < 120) -> image(shots[0], full(), shapePath())
        style == "polaroid" -> photoPolaroid(shots)
        style == "film" -> photoFilm(shots)
        style == "pair" -> photoPair(shots)
        style == "arch" -> photoArch(shots)
        else -> { val p = shapePath(); image(shots[0], full(), p); captionOver(p, box) }
    }
}

// ---- captions -------------------------------------------------------------------------------------------------------------

private fun Scene.wantsTime() = cfg.opt("caption", "none").let { it == "time" || it == "both" }
private fun Scene.wantsDate() = cfg.opt("caption", "none").let { it == "date" || it == "both" }

/**
 * Time and date in white over the foot of a photo clipped to [p], staying inside [r].
 * A soft shade goes under them first, so they read on any picture.
 */
private fun Scene.captionOver(p: Path, r: RectF, align: Align = Align.Start, time: Boolean = wantsTime(), date: Boolean = wantsDate(), shade: Path = p) {
    if ((!time && !date) || r.height() < 52 || r.width() < 64) return
    val pattern = hourPattern("HH:mm", "h:mm")
    val ts = if (time) min(fitClock(pattern, r.width(), min(r.height() * 0.17f, 30f), 600), r.width() * 0.3f).coerceAtLeast(14f) else 0f
    val ds = if (time) 12.5f else 15f
    val tall = (if (time) digitH(ts, 600) + 6 else 0f) + (if (date) ds + 5 else 0f)
    val bounds = RectF().also { shade.computeBounds(it, true) }
    val top = max(bounds.top, r.bottom - tall * 2.1f)
    clipped(shade) { rect(RectF(bounds.left, top, bounds.right, bounds.bottom), BLACK, shader = linear(0f, top, 0f, bounds.bottom, BLACK.alpha(0f), BLACK.alpha(0.2f), BLACK.alpha(0.5f), stops = floatArrayOf(0f, 0.5f, 1f))) }
    val x = when (align) { Align.Start -> r.left; Align.Center -> r.centerX(); Align.End -> r.right }
    var base = r.bottom
    if (date) {
        clock("EEE d MMM", "EEE d MMM", x, base, ds, if (time) WHITE.alpha(0.86f) else WHITE, align, 600, if (time) Voice.Label else Voice.Display)
        base -= ds + 6
    }
    if (time) clock("HH:mm", "h:mm", x - if (align == Align.Start) ts * 0.04f else 0f, base, ts, WHITE, align, 600)
}

// ---- polaroid -------------------------------------------------------------------------------------------------------------

private fun Scene.photoPolaroid(shots: List<Bitmap>) {
    val captioned = wantsTime() || wantsDate()
    // System-font clocks are native views that cannot turn with the paper, so that paper stays square-on.
    val straight = captioned && cfg.font == Fonts.SYSTEM
    val pw = min((w - 8) / 1.08f, (h - 10) / 1.215f)
    val count = if (w > h * 1.7f) min(shots.size, ((w - pw * 0.3f) / (pw * 0.8f)).toInt()).coerceIn(1, 3) else 1
    val spread = if (count > 1) min(pw * 0.9f, (w - pw * 1.1f - 8) / (count - 1)) else 0f
    val tilts = if (count == 1) floatArrayOf(-3.5f) else floatArrayOf(-5f, 4f, -2.5f)
    for (i in 0 until count) {
        val x = cx + (i - (count - 1) / 2f) * spread
        // Only the front print carries the caption.
        polaroid(shots[i], x, cy - 1, pw, if (straight) 0f else tilts[i], captioned && i == count - 1)
    }
}

private fun Scene.polaroid(b: Bitmap, x: Float, y: Float, pw: Float, tilt: Float, captioned: Boolean) {
    val m = pw * 0.065f
    val side = pw - 2 * m
    val foot = pw * 0.2f
    val ph = m + side + foot
    rotated(tilt, x, y) {
        val paper = RectF(x - pw / 2, y - ph / 2, x + pw / 2, y + ph / 2)
        for (i in 4 downTo 1) rect(RectF(paper.left - i * 0.7f, paper.top - i * 0.7f + 2.2f, paper.right + i * 0.7f, paper.bottom + i * 0.7f + 2.2f), BLACK.alpha(0.055f), 2.5f + i)
        rect(paper, PAPER, 2.5f)
        val pr = RectF(paper.left + m, paper.top + m, paper.right - m, paper.top + m + side)
        image(b, pr, Path().apply { addRoundRect(pr, 1.2f, 1.2f, Path.Direction.CW) })
        // A hairline of shade where the print sinks into the paper.
        strokePath(Path().apply { addRoundRect(pr, 1.2f, 1.2f, Path.Direction.CW) }, 0.7f, BLACK.alpha(0.1f))
        if (captioned && foot >= 20) {
            val size = (foot * 0.44f).coerceIn(11f, 16f)
            val base = pr.bottom + (foot + digitH(size, 500)) / 2
            when {
                wantsTime() && wantsDate() && side >= 104 -> {
                    clock("d MMM", "d MMM", pr.left + 1, base, size, PAPER_INK, Align.Start, 500)
                    clock("HH:mm", "h:mm", pr.right - 1, base, size, PAPER_INK, Align.End, 500)
                }
                wantsTime() -> clock("HH:mm", "h:mm", x, base, size, PAPER_INK, Align.Center, 500)
                else -> clock("d MMM", "d MMM", x, base, size, PAPER_INK, Align.Center, 500)
            }
        }
    }
}

// ---- film strip -----------------------------------------------------------------------------------------------------------

private fun Scene.photoFilm(shots: List<Bitmap>) {
    val across = w >= h
    val long = if (across) w else h
    val short = if (across) h else w
    val edge = (short * 0.115f).coerceIn(9f, 17f)
    val gap = (short * 0.035f).coerceIn(4f, 7f)
    val fs = short - 2 * edge
    val count = (long / (fs * 1.28f)).roundToInt().coerceAtLeast(1)
    val fl = (long - gap * (count + 1)) / count
    val shape = shapePath()
    fun along(a0: Float, a1: Float, b0: Float, b1: Float) = if (across) RectF(a0, b0, a1, b1) else RectF(b0, a0, b1, a1)

    // The strip, with real holes: the wallpaper shows through the perforations.
    val holes = Path()
    val pitch = edge * 1.12f
    val hl = edge * 0.5f
    val hs = edge * 0.46f
    val n = (long / pitch).toInt().coerceAtLeast(1)
    val start = (long - n * pitch) / 2 + pitch / 2
    for (i in 0 until n) {
        val at = start + i * pitch
        for (side in 0..1) {
            val mid = if (side == 0) edge / 2 else short - edge / 2
            holes.addRoundRect(along(at - hl / 2, at + hl / 2, mid - hs / 2, mid + hs / 2), 1.6f, 1.6f, Path.Direction.CW)
        }
    }
    path(Path(shape).apply { op(holes, Path.Op.DIFFERENCE) }, FILM)

    val frames = List(count) { i -> along(gap + i * (fl + gap), gap + i * (fl + gap) + fl, edge, short - edge) }
    fun window(r: RectF) = Path().apply { addRoundRect(r, 2.5f, 2.5f, Path.Direction.CW); op(shape, Path.Op.INTERSECT) }
    val all = Path().apply { frames.forEach { addPath(window(it)) } }
    if (shots.size >= count) frames.forEachIndexed { i, r -> image(shots[i], r, window(r)) }
    // Fewer photos than frames: one picture runs the length of the strip, cut by the frame lines.
    else image(shots[0], RectF(frames.first().left, frames.first().top, frames.last().right, frames.last().bottom), all)
    val last = if (across) frames.first() else frames.last()
    captionOver(window(last), RectF(last.left + 9, last.top + 8, last.right - 9, last.bottom - 8), shade = all)
}

// ---- pair -----------------------------------------------------------------------------------------------------------------

private fun Scene.photoPair(shots: List<Bitmap>) {
    val shape = shapePath()
    val gap = 5f
    val across = w >= h
    // Not half and half: the first photo leads.
    val cut = (if (across) w else h) * 0.58f
    val first = if (across) RectF(0f, 0f, cut - gap / 2, h) else RectF(0f, 0f, w, cut - gap / 2)
    val second = if (across) RectF(cut + gap / 2, 0f, w, h) else RectF(0f, cut + gap / 2, w, h)
    fun tile(r: RectF) = Path().apply { addRoundRect(r, 9f, 9f, Path.Direction.CW); op(shape, Path.Op.INTERSECT) }
    val p1 = tile(first)
    val p2 = tile(second)
    image(shots[0], first, p1)
    val inset = min(pad, 14f)
    val two = shots.size >= 2
    captionOver(p1, RectF(first.left + inset, first.top + inset, first.right - inset, first.bottom - inset), date = wantsDate() && two)
    if (two) { image(shots[1], second, p2); return }
    // One photo: the second tile keeps the date beside it.
    path(p2, c.soft.alpha(1f))
    val r = if (round) RectF(second.left + second.width() * 0.12f, second.top + second.height() * 0.22f, second.right - second.width() * 0.3f, second.bottom - second.height() * 0.22f)
        else RectF(second.left + inset, second.top + inset, second.right - inset, second.bottom - inset)
    if (r.width() < 30 || r.height() < 30) return
    val stacked = r.height() >= 74
    if (!stacked) {
        val size = fitClock("d", r.width(), min(r.height() * 0.7f, 34f), 600)
        clock("d", "d", r.centerX(), r.centerY() + digitH(size, 600) / 2, size, c.onSoft, Align.Center, 600)
        return
    }
    val size = fitClock("d", r.width(), min(r.height() - 44, r.width() * 0.62f).coerceAtLeast(16f), 600)
    val dh = digitH(size, 600)
    val mid = r.centerY()
    clock("EEE", "EEE", r.centerX(), mid - dh / 2 - 10, 13f, c.onSoft.alpha(0.8f), Align.Center, 600, Voice.Label)
    clock("d", "d", r.centerX(), mid + dh / 2, size, c.onSoft, Align.Center, 600)
    clock("MMM", "MMM", r.centerX(), mid + dh / 2 + 19, 13f, c.onSoft.alpha(0.8f), Align.Center, 600, Voice.Label)
}

// ---- arch -----------------------------------------------------------------------------------------------------------------

private fun Scene.photoArch(shots: List<Bitmap>) {
    val gap = 6f
    // A wide widget becomes an arcade: a row of windows rather than one squashed dome.
    val count = if (w > h * 1.4f) (w / (h * 0.74f)).roundToInt().coerceAtLeast(2) else 1
    val aw = (w - gap * (count - 1)) / count
    val arches = List(count) { i -> RectF(i * (aw + gap), 0f, i * (aw + gap) + aw, h) }
    fun arch(r: RectF) = Shapes.panel(r, PanelShape.Arch, min(cfg.corner, 18f))
    val all = Path().apply { arches.forEach { addPath(arch(it)) } }
    if (count == 1 || shots.size >= count) arches.forEachIndexed { i, r -> image(shots[i], r, arch(r)) }
    else image(shots[0], full(), all)
    val r = arches.first()
    val inset = min(pad, 14f)
    captionOver(arch(r), RectF(r.left + inset, r.top + r.width() * 0.3f, r.right - inset, r.bottom - inset), if (count == 1) Align.Center else Align.Start, shade = all)
}
