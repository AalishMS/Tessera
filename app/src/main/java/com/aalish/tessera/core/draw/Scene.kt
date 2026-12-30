package com.aalish.tessera.core.draw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.aalish.tessera.core.color.WColors
import com.aalish.tessera.core.color.alpha
import com.aalish.tessera.core.color.tone
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.WidgetConfig
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * The drawing surface handed to every widget face.
 *
 * One unit is one dp (scaled by the user's content zoom), the origin is the top left of the widget and
 * [w] x [h] is the real size on the home screen, from about 60x60 up to a full page. A face must look
 * intentional at every size in between, so branch on [w], [h] and [aspect] and drop content rather than
 * shrink it below 11 units.
 *
 * The same code runs for in-app previews and for the home screen. On the home screen [sink] is set and
 * the "live" calls ([analog], [chrono], [motion], [list], [tap], and [clock] with the system font) become
 * native views on top of the bitmap; in previews they are simply drawn. Live items sit above everything drawn.
 */
class Scene(
    val ctx: Context,
    canvas: Canvas,
    val w: Float,
    val h: Float,
    /** Pixels per unit. */
    val u: Float,
    /** Pixel offset of this scene inside the widget. */
    private val ox: Float,
    private val oy: Float,
    val cfg: WidgetConfig,
    val c: WColors,
    val d: Snapshot,
    val state: Map<String, String> = emptyMap(),
    val sink: LiveSink? = null,
) {
    var canvas: Canvas = canvas
        private set

    val cx get() = w / 2
    val cy get() = h / 2
    /** Shorter side. */
    val s get() = min(w, h)
    val aspect get() = w / h
    /** Wide enough for side-by-side content. */
    val wide get() = w > h * 1.45f
    val tall get() = h > w * 1.45f
    val style get() = cfg.style

    /** Recommended inset from the panel edge. Shrinks on tiny widgets and when nothing is painted behind. */
    val pad: Float get() = when {
        cfg.backdrop == Backdrop.Clear -> min(6f, s * 0.05f)
        else -> (s * 0.105f).coerceIn(9f, 20f)
    }
    /** True when nothing at all is painted behind the content, so it may run to the edges. */
    val bare get() = cfg.backdrop == Backdrop.Clear
    /** The whole widget inset by [pad]. */
    val area: RectF get() = RectF(pad, pad, w - pad, h - pad)

    /** Set once a face draws a second hand, so the editor knows to keep its preview moving. */
    var hasSeconds = false
        private set

    /** Spoken description for accessibility. */
    var description: String = ""

    fun rectOf(l: Float, t: Float, width: Float, height: Float) = RectF(l, t, l + width, t + height)

    fun stateInt(key: String, default: Int = 0): Int = state[key]?.toIntOrNull() ?: default
    fun stateFlag(key: String): Boolean = state[key] == "1"

    // ---- paint -------------------------------------------------------------------------------------------------

    private val shadowOn get() = c.clear && cfg.textShadow && c.dark
    /** Only light ink needs lifting off the wallpaper; behind dark ink on a filled shape a shadow is just dirt. */
    private fun lifted(color: Int) = shadowOn && color ushr 24 > 60 && color.tone() > 55
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.DITHER_FLAG)

    private fun fill(color: Int, shader: Shader? = null) = fillPaint.also { it.color = if (shader != null) Color.BLACK or (color and 0xFF000000.toInt()) else color; it.shader = shader }
    private fun stroke(color: Int, width: Float, round: Boolean, shader: Shader? = null) = strokePaint.also {
        it.color = if (shader != null) color or (255 shl 24) else color; it.shader = shader; it.strokeWidth = width; it.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
    }

    fun linear(x0: Float, y0: Float, x1: Float, y1: Float, vararg colors: Int, stops: FloatArray? = null): Shader =
        LinearGradient(x0, y0, x1, y1, colors, stops, Shader.TileMode.CLAMP)
    fun radial(x: Float, y: Float, r: Float, vararg colors: Int, stops: FloatArray? = null): Shader =
        RadialGradient(x, y, r.coerceAtLeast(0.1f), colors, stops, Shader.TileMode.CLAMP)

    // ---- shapes ------------------------------------------------------------------------------------------------

    fun rect(r: RectF, color: Int, radius: Float = 0f, shader: Shader? = null) {
        if (r.width() <= 0 || r.height() <= 0) return
        val thin = min(r.width(), r.height())
        if (shader == null && grainy && radius > 0 && thin in (if (dotted) 0f else 3f)..11f && max(r.width(), r.height()) > thin * 1.6f) { beads(r, color); return }
        if (blocky && radius > 0) { path(Shapes.stepped(r, radius, min(block, thin / 4)), color, shader); return }
        val m = min(radius, thin / 2)
        canvas.drawRoundRect(r, m, m, fill(color, shader))
    }
    /** Filled tile with the same soft corner curve as the main panel. */
    fun tile(r: RectF, color: Int = c.tile, radius: Float = innerRadius()) = path(outline(r, radius), color)
    /** The corner curve of the current look: a squircle, or steps when drawing in pixels. */
    fun outline(r: RectF, radius: Float): Path = if (blocky) Shapes.stepped(r, radius, block) else Shapes.squircle(r, radius)
    fun circle(x: Float, y: Float, r: Float, color: Int, shader: Shader? = null) {
        if (blocky && shader == null) { if (r < 4) rect(RectF(x - r, y - r, x + r, y + r), color) else path(Shapes.disc(x, y, r, min(block, r / 4)), color) }
        else canvas.drawCircle(x, y, r, fill(color, shader))
    }
    fun ring(x: Float, y: Float, r: Float, width: Float, color: Int) {
        if (grainy) grainArc(x, y, r, 0f, 360f, width, color) else canvas.drawCircle(x, y, r, stroke(color, width, false))
    }
    /** Arc centred on the stroke. Degrees, 0 at 12 o'clock, clockwise. */
    fun arc(x: Float, y: Float, r: Float, start: Float, sweep: Float, width: Float, color: Int, round: Boolean = true, shader: Shader? = null) {
        if (sweep == 0f) return
        if (grainy) { grainArc(x, y, r, start, sweep, width, color); return }
        canvas.drawArc(RectF(x - r, y - r, x + r, y + r), start - 90, sweep, false, stroke(color, width, round, shader))
    }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int, round: Boolean = true) {
        if (dotted) { beadLine(x0, y0, x1, y1, width, color); return }
        canvas.drawLine(x0, y0, x1, y1, stroke(color, width, round && !blocky))
    }
    fun path(p: Path, color: Int, shader: Shader? = null) = canvas.drawPath(p, fill(color, shader))
    fun strokePath(p: Path, width: Float, color: Int, round: Boolean = true, shader: Shader? = null) = canvas.drawPath(p, stroke(color, width, round, shader))

    // ---- grain -------------------------------------------------------------------------------------------------

    /** Marks are round dots. */
    val dotted get() = cfg.grain == Grain.Dots
    /** Marks are square pixels. */
    val blocky get() = cfg.grain == Grain.Pixels
    /** Marks sit on a grid at all. */
    val grainy get() = cfg.grain != Grain.Smooth

    /** [v] moved to the nearest whole device pixel, so squares have clean edges. */
    fun crisp(v: Float) = round(v * u) / u
    /** One stair of a pixel corner, and the side of a pixel in big shapes. */
    val block: Float get() = crisp((s * 0.024f).coerceIn(2.6f, 4.6f)).coerceAtLeast(1 / u)
    /** Distance between marks in a grid that fills space: a picture, a board, a chart. */
    val pitch: Float get() = crisp((s * 0.034f).coerceIn(4f, 6.2f)).coerceAtLeast(1 / u)

    /** Runs [block] with everything drawn onto [target] instead. */
    fun onto(target: Canvas, block: Scene.() -> Unit) {
        val old = canvas
        canvas = target
        try { block() } finally { canvas = old }
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    /** Marks of [size] centred on the first [count] numbers of [xy] (x, y, x, y...): dots, or squares when drawing in pixels. */
    fun marks(xy: FloatArray, count: Int, size: Float, color: Int, square: Boolean = blocky) {
        if (count < 2) return
        dotPaint.color = color; dotPaint.strokeWidth = size; dotPaint.strokeCap = if (square) Paint.Cap.SQUARE else Paint.Cap.ROUND
        canvas.drawPoints(xy, 0, count, dotPaint)
    }

    /** How many marks go round a ring of radius [r]. A multiple of four keeps it symmetrical. */
    fun ringMarks(r: Float, width: Float): Int = (2 * Math.PI.toFloat() * r / (width.coerceIn(1.4f, 9f) * 1.32f) / 4).toInt().coerceAtLeast(2) * 4

    /** An arc as marks. Every arc of the same radius and width shares one set of positions, so a value lies exactly on its track. */
    private fun grainArc(x: Float, y: Float, r: Float, start: Float, sweep: Float, width: Float, color: Int) {
        if (r <= 0.5f) return
        val from = if (sweep < 0) start + sweep else start
        val span = abs(sweep).coerceAtMost(360f)
        if (blocky) {
            // Square cells around the centre: the ring a pixel artist would draw.
            val k = crisp((width / 2).coerceIn(1.6f, 5f)).coerceAtLeast(1 / u)
            // Whole cells for both edges, or single cells poke out at the top, bottom and sides.
            val outer = round((r + width / 2) / k) * k
            val inner = outer - max(1f, round(width / k)) * k
            val n = (outer / k).toInt() + 1
            val out = FloatArray((2 * n + 1) * (2 * n + 1) * 2)
            var i = 0
            for (gy in -n until n) for (gx in -n until n) {
                val px = (gx + 0.5f) * k; val py = (gy + 0.5f) * k
                val d = hypot(px, py)
                if (d < inner || d > outer) continue
                if (span < 360f && ((Math.toDegrees(kotlin.math.atan2(px, -py).toDouble()).toFloat() - from) % 360 + 360) % 360 > span) continue
                out[i++] = crisp(x) + px; out[i++] = crisp(y) + py
            }
            marks(out, i, k, color)
            return
        }
        val n = ringMarks(r, width)
        val step = 360f / n
        val first = round(from / step).toInt()
        val lit = if (span >= 360f) n else round(span / step).toInt().coerceAtLeast(1)
        val out = FloatArray(lit * 2)
        for (j in 0 until lit) {
            val a = Math.toRadians(((first + j) * step - 90).toDouble())
            out[j * 2] = x + r * kotlin.math.cos(a).toFloat(); out[j * 2 + 1] = y + r * kotlin.math.sin(a).toFloat()
        }
        marks(out, out.size, width.coerceIn(1.4f, 9f), color)
    }

    /** A thin bar as a string of dots or blocks, counted from the left or from the bottom so that a value lies on its track. */
    private fun beads(r: RectF, color: Int) {
        val across = r.width() >= r.height()
        val size = min(r.width(), r.height())
        val len = max(r.width(), r.height())
        val step = if (blocky) (size + crisp(size * 0.3f).coerceAtLeast(1 / u)) else size * 1.38f
        val n = floor((len - size) / step + 0.55f).toInt().coerceAtLeast(0) + 1
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            out[i * 2] = if (across) r.left + size / 2 + i * step else r.centerX()
            out[i * 2 + 1] = if (across) r.centerY() else r.bottom - size / 2 - i * step
        }
        marks(out, out.size, size, color)
    }

    private fun beadLine(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int) {
        val size = width.coerceAtLeast(1.3f)
        val len = hypot(x1 - x0, y1 - y0)
        // Hairlines become a fine perforation; anything thicker keeps its weight as touching dots.
        val n = (len / (size * if (width < 2.4f) 2.8f else 1.3f)).toInt().coerceAtLeast(1)
        val out = FloatArray((n + 1) * 2)
        for (i in 0..n) { out[i * 2] = x0 + (x1 - x0) * i / n; out[i * 2 + 1] = y0 + (y1 - y0) * i / n }
        marks(out, out.size, size, color)
    }

    inline fun rotated(deg: Float, px: Float, py: Float, block: () -> Unit) {
        val n = canvas.save(); canvas.rotate(deg, px, py)
        try { block() } finally { canvas.restoreToCount(n) }
    }
    inline fun clipped(p: Path, block: () -> Unit) {
        val n = canvas.save(); canvas.clipPath(p)
        try { block() } finally { canvas.restoreToCount(n) }
    }

    /** Corner radius for a tile sitting [inset] units inside the panel, so curves stay concentric. */
    fun innerRadius(inset: Float = pad): Float = max(cfg.corner - inset * 0.8f, 8f).coerceAtMost(40f)

    /** Paints the user's chosen backdrop. Draws nothing for transparent widgets. */
    fun panel(r: RectF = RectF(0f, 0f, w, h), shape: PanelShape = cfg.shape, corner: Float = cfg.corner) {
        val half = if (c.border != null) 0.75f else 0f
        val rr = RectF(r.left + half, r.top + half, r.right - half, r.bottom - half)
        val p = panelOutline(rr, shape, corner)
        if (c.bg ushr 24 > 0) canvas.drawPath(p, fill(c.bg))
        if (cfg.backdrop == Backdrop.Glass) {
            // A light sheen from the top edge is what sells the material.
            canvas.drawPath(p, fill(Color.BLACK, linear(r.left, r.top, r.left + r.width() * 0.25f, r.bottom, Color.WHITE.alpha(if (c.dark) 0.14f else 0.4f), Color.WHITE.alpha(0.02f), Color.WHITE.alpha(0f), stops = floatArrayOf(0f, 0.55f, 1f))))
            strokePath(p, 1.1f, Color.WHITE, shader = linear(r.left, r.top, r.right, r.bottom, Color.WHITE.alpha(if (c.dark) 0.42f else 0.85f), Color.WHITE.alpha(0.08f), Color.WHITE.alpha(if (c.dark) 0.2f else 0.5f)))
        } else c.border?.let { strokePath(p, 1.5f, it) }
    }

    /** Outline of a panel in the current look. Use it to clip or fill something that must follow the widget's edge. */
    fun panelOutline(r: RectF = RectF(0f, 0f, w, h), shape: PanelShape = cfg.shape, corner: Float = cfg.corner): Path = when {
        !blocky -> Shapes.panel(r, shape, corner)
        shape == PanelShape.Rounded || shape == PanelShape.Squircle -> Shapes.stepped(r, corner, block)
        shape == PanelShape.Pill -> Shapes.stepped(r, min(r.width(), r.height()) / 2, block)
        shape == PanelShape.Circle -> Shapes.disc(r.centerX(), r.centerY(), min(r.width(), r.height()) / 2, block)
        else -> Shapes.panel(r, shape, corner)
    }

    // ---- text --------------------------------------------------------------------------------------------------

    private fun face(voice: Voice, weight: Int, font: String?): Pair<FontFace, Float> {
        val fam = if (font != null) Fonts.family(font) else if (voice == Voice.Display) Fonts.family(cfg.font) else Fonts.labelFamily(cfg.font)
        val wt = when {
            voice == Voice.Display && cfg.weight != 0 && font == null -> cfg.weight
            fam.faces[0].cell > 0 -> Fonts.gridWeight(fam, voice)
            else -> weight
        }
        return Fonts.face(fam, wt) to fam.tracking
    }

    /**
     * The nearest size at which one cell of a grid font covers whole device pixels, or half ones when it is tiny.
     * [down] never rounds up, for text that has to fit a box.
     */
    private fun onGrid(size: Float, cell: Float, down: Boolean = false): Float {
        if (cell <= 0f || size <= 0f) return size
        val px = size * u * cell
        if (px < 1.4f) return size
        val unit = if (px < 3.2f) 0.5f else 1f
        val n = if (down) floor(px / unit + 0.02f) else round(px / unit)
        return n * unit / (u * cell)
    }

    /** [k] enlarges the result after snapping, for layouts done in a scaled space. [exact] skips snapping, for measuring. */
    private fun setText(size: Float, color: Int, weight: Int, voice: Voice, font: String?, tracking: Float?, k: Float = 1f, exact: Boolean = false): TextPaint {
        val (f, tr) = face(voice, weight, font)
        return textPaint.also {
            it.typeface = Fonts.typeface(ctx, f.font)
            it.textSize = (if (exact) size else onGrid(size, f.cell)) * k
            it.color = color
            it.shader = null
            it.letterSpacing = if (f.cell > 0) 0f else tracking ?: if (voice == Voice.Display) tr else 0f
            it.fontFeatureSettings = null
            if (lifted(color)) it.setShadowLayer(max(2f, size * k * 0.12f), 0f, 0.6f, 0x66000000) else it.clearShadowLayer()
        }
    }

    /** Side of one dot or pixel of display text at [size]; 0 for ordinary fonts. Lets other marks match the lettering. */
    fun textCell(size: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null): Float =
        face(voice, weight, font).first.cell.let { if (it > 0) onGrid(size, it) * it else 0f }

    fun measure(t: String, size: Float, weight: Int = 500, voice: Voice = Voice.Label, font: String? = null, tracking: Float? = null): Float =
        setText(size, 0, weight, voice, font, tracking).measureText(t)

    /** Height of a digit "0" at [size]; use it to centre numbers optically. */
    fun digitH(size: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null): Float {
        val b = Rect()
        val cell = face(voice, weight, font).first.cell
        setText(100f, 0, weight, voice, font, null, exact = true).getTextBounds("0", 0, 1, b)
        return b.height() / 100f * onGrid(size, cell)
    }

    /** Largest size at which [t] is at most [maxW] wide with digits at most [maxH] tall. */
    fun fit(t: String, maxW: Float, maxH: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null, tracking: Float? = null): Float {
        val p = setText(100f, 0, weight, voice, font, tracking, exact = true)
        val wAt100 = p.measureText(t).coerceAtLeast(1f)
        val hAt100 = Rect().also { p.getTextBounds("0", 0, 1, it) }.height().toFloat().coerceAtLeast(1f)
        return onGrid((min(maxW / wAt100, maxH / hAt100) * 100f).coerceAtLeast(1f), face(voice, weight, font).first.cell, down = true)
    }

    /**
     * Draws one line with its baseline at [y]; cuts with an ellipsis past [maxW]. Returns the drawn width.
     * Characters for which [pop] is true are drawn in [popColor].
     */
    fun text(
        t: String, x: Float, y: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500,
        voice: Voice = Voice.Label, maxW: Float = Float.MAX_VALUE, font: String? = null, tracking: Float? = null, shader: Shader? = null,
        popColor: Int = c.pop, pop: ((String, Int) -> Boolean)? = null,
    ): Float {
        val p = setText(size, color, weight, voice, font, tracking)
        var str = t
        var tw = p.measureText(str)
        if (tw > maxW + 0.5f) {
            str = TextUtils.ellipsize(t, p, maxW, TextUtils.TruncateAt.END).toString().trimEnd()
            tw = p.measureText(str)
        }
        if (shader != null) p.shader = shader
        var left = when (align) { Align.Start -> x; Align.Center -> x - tw / 2; Align.End -> x - tw }
        var base = y
        if (face(voice, weight, font).first.cell > 0) { left = crisp(left); base = crisp(y) }
        if (pop == null) canvas.drawText(str, left, base, p)
        else {
            var i = 0
            while (i < str.length) {
                val on = pop(str, i)
                var e = i + 1
                while (e < str.length && pop(str, e) == on) e++
                p.color = if (on) popColor else color
                canvas.drawText(str, i, e, left + if (i == 0) 0f else p.measureText(str, 0, i), base, p)
                i = e
            }
        }
        p.shader = null
        return tw
    }

    /** Like [text], but [mid] is the vertical middle of the digits/capitals instead of the baseline. */
    fun textMid(
        t: String, x: Float, mid: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500,
        voice: Voice = Voice.Label, maxW: Float = Float.MAX_VALUE, font: String? = null, tracking: Float? = null, shader: Shader? = null,
        popColor: Int = c.pop, pop: ((String, Int) -> Boolean)? = null,
    ): Float = text(t, x, mid + digitH(size, weight, voice, font) / 2, size, color, align, weight, voice, maxW, font, tracking, shader, popColor, pop)

    /** Wrapped text. [y] is the top. Returns the height used. */
    fun paragraph(
        t: String, x: Float, y: Float, width: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 400,
        voice: Voice = Voice.Label, maxLines: Int = 99, lineHeight: Float = 1.18f, font: String? = null, measureOnly: Boolean = false,
    ): Float {
        if (width <= 1f || maxLines < 1 || t.isEmpty()) return 0f
        // StaticLayout works in whole pixels, so lay out in a scaled space to keep wrapping identical everywhere.
        val k = 8f
        val p = TextPaint(setText(size, color, weight, voice, font, null, k))
        if (lifted(color)) p.setShadowLayer(size * 0.12f * k, 0f, 0.6f * k, 0x66000000)
        val l = StaticLayout.Builder.obtain(t, 0, t.length, p, (width * k).toInt())
            .setAlignment(when (align) { Align.Start -> Layout.Alignment.ALIGN_NORMAL; Align.Center -> Layout.Alignment.ALIGN_CENTER; Align.End -> Layout.Alignment.ALIGN_OPPOSITE })
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(0f, lineHeight)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        if (!measureOnly) {
            val n = canvas.save()
            canvas.translate(x, y); canvas.scale(1 / k, 1 / k)
            l.draw(canvas)
            canvas.restoreToCount(n)
        }
        return l.height / k
    }

    /**
     * A sentence whose facts stand out from the words between them. [parts] pairs text with "is a fact".
     * Fits itself between [minSize] and [maxSize] and returns the height used.
     */
    fun sentence(parts: List<Pair<String, Boolean>>, r: RectF, minSize: Float, maxSize: Float, voice: Voice = Voice.Display, lineHeight: Float = 1.12f, bottom: Boolean = false, fact: Int = c.text, rest: Int = c.dim, weight: Int = 600): Float {
        val k = 8f
        val str = android.text.SpannableStringBuilder()
        for ((t, on) in parts) { val from = str.length; str.append(t); str.setSpan(android.text.style.ForegroundColorSpan(if (on) fact else rest), from, str.length, 0) }
        fun lay(sz: Float): StaticLayout {
            val p = TextPaint(setText(sz, fact, weight, voice, null, null, k))
            if (lifted(fact)) p.setShadowLayer(sz * 0.12f * k, 0f, 0.6f * k, 0x66000000)
            return StaticLayout.Builder.obtain(str, 0, str.length, p, (r.width() * k).toInt().coerceAtLeast(1)).setIncludePad(false).setLineSpacing(0f, lineHeight)
                .setMaxLines((r.height() / (sz * lineHeight)).toInt().coerceAtLeast(1)).setEllipsize(TextUtils.TruncateAt.END).setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).build()
        }
        val sz = fitParagraph(str.toString(), r.width(), r.height(), minSize, maxSize, weight, voice, lineHeight)
        val l = lay(sz)
        val hh = l.height / k
        val n = canvas.save()
        canvas.translate(r.left, if (bottom) r.bottom - hh else r.top); canvas.scale(1 / k, 1 / k)
        l.draw(canvas)
        canvas.restoreToCount(n)
        return hh
    }

    /** Text running clockwise around a circle, starting at [start] degrees from 12 o'clock and centred there. */
    fun textAround(t: String, x: Float, y: Float, r: Float, start: Float, size: Float, color: Int = c.text, weight: Int = 600, voice: Voice = Voice.Display, tracking: Float = 0.04f) {
        val p = setText(size, color, weight, voice, null, tracking)
        val len = p.measureText(t)
        val arc = Path().apply { addArc(RectF(x - r, y - r, x + r, y + r), start - 90 - Math.toDegrees((len / 2 / r).toDouble()).toFloat(), 359.9f) }
        canvas.drawTextOnPath(t, arc, 0f, 0f, p)
    }

    /** Largest size in [minSize]..[maxSize] at which the wrapped text fits the box. */
    fun fitParagraph(t: String, width: Float, height: Float, minSize: Float, maxSize: Float, weight: Int = 400, voice: Voice = Voice.Label, lineHeight: Float = 1.18f, font: String? = null): Float {
        var lo = minSize
        var hi = maxSize
        fun ok(sz: Float): Boolean = paragraph(t, 0f, 0f, width, sz, 0, weight = weight, voice = voice, lineHeight = lineHeight, font = font, measureOnly = true) <= height &&
            t.split(' ', '\n').all { measure(it, sz, weight, voice, font) <= width }
        if (ok(hi)) return hi
        repeat(9) { val m = (lo + hi) / 2; if (ok(m)) lo = m else hi = m }
        return lo
    }

    /**
     * Material Symbol by name (see IconTable.kt), centred on [x],[y]. In dots and pixels it is the hand-made sprite of that
     * name, and [pop] colours the part of it that may stand out. Leave [pop] alone unless this icon is the one thing that pops.
     */
    fun icon(name: String, x: Float, y: Float, size: Float, color: Int = c.text, fill: Boolean = false, pop: Int = color) {
        if (grainy) SPRITES[name]?.let { sprite(it, x, y, size * 0.94f, color, color.alpha(0.45f), pop); return }
        val cp = ICON_CODEPOINTS[name] ?: error("Icon '$name' is not bundled; add it to tools/build_fonts.py")
        val p = textPaint
        p.typeface = Fonts.icons(ctx, fill)
        p.textSize = size
        p.color = color
        p.letterSpacing = 0f
        p.shader = null
        if (lifted(color)) p.setShadowLayer(max(2f, size * 0.12f), 0f, 0.6f, 0x59000000) else p.clearShadowLayer()
        // Glyphs fill a 1em box whose bottom sits on the baseline.
        canvas.drawText(String(Character.toChars(cp)), x - size / 2, y + size / 2, p)
    }

    /** [s] about [size] on its longer side, centred on [x],[y], in the marks of the current look. */
    fun sprite(s: Sprite, x: Float, y: Float, size: Float, ink: Int = c.text, dim: Int = c.dim, pop: Int = c.pop) {
        val cell = max(1f, round(size * u / max(s.w, s.h))) / u + 0.001f
        drawSprite(s, rectOf(x - s.w * cell / 2, y - s.h * cell / 2, s.w * cell, s.h * cell), ink, dim, pop, dotted)
    }

    // ---- images ------------------------------------------------------------------------------------------------

    /** Centre-cropped image inside [shape]. */
    fun image(b: Bitmap, r: RectF, shape: Path, alpha: Float = 1f) {
        val k = max(r.width() / b.width, r.height() / b.height)
        val m = Matrix().apply { setScale(k, k); postTranslate(r.centerX() - b.width * k / 2, r.centerY() - b.height * k / 2) }
        val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        p.shader = sh
        p.alpha = (alpha * 255).toInt()
        canvas.drawPath(shape, p)
    }
    fun image(b: Bitmap, r: RectF, radius: Float, alpha: Float = 1f) = image(b, r, outline(r, radius), alpha)

    // ---- live pieces ------------------------------------------------------------------------------------------

    private fun widestDigit(weight: Int, voice: Voice, font: String?): Char = ('0'..'9').maxBy { measure(it.toString(), 100f, weight, voice, font) }

    /** The pattern the user's 12/24 hour setting selects. */
    fun hourPattern(p24: String, p12: String) = if (d.use24h) p24 else p12

    fun format(pattern: String, at: ZonedDateTime = d.now): String =
        SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(at.zone) }.format(Date.from(at.toInstant()))

    /** Like [fit], but for the widest value [pattern] can ever show, so a ticking clock never outgrows its box. */
    fun fitClock(pattern: String, maxW: Float, maxH: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null): Float {
        val wd = widestDigit(weight, voice, font)
        val named = pattern.contains("EEE") || pattern.contains("MMM")
        val samples = if (named) (1..12).flatMap { m -> (20..26).map { ZonedDateTime.of(LocalDate.of(2025, m, it), LocalTime.of(22, 58), ZoneId.of("UTC")) } }
        else listOf(ZonedDateTime.of(LocalDate.of(2025, 12, 28), LocalTime.of(22, 58), ZoneId.of("UTC")))
        val widest = samples.map { t -> format(pattern, t).map { if (it.isDigit()) wd else it }.joinToString("") }.maxBy { measure(it, 100f, weight, voice, font) }
        return fit(widest, maxW, maxH, weight, voice, font)
    }

    /** How soon time text drawn by this scene goes stale. The updater reads it to plan the next redraw. */
    var pace: Refresh = Refresh.Daily
        private set

    /** Says that something drawn here goes stale after [r]. Use when a face shows the time without [clock]. */
    fun staleAfter(r: Refresh) { if (r > pace) pace = r }

    /**
     * Current time or date text. Patterns follow SimpleDateFormat ("HH:mm", "h:mm", "EEEE", "d MMMM").
     * Position it like [text]: [y] is the baseline and [x] the start, centre or end. Size it with [fitClock].
     * The widget is redrawn when the text changes, so a face needs no [Refresh] of its own for it. With the
     * system font it becomes a native ticking view instead, which ignores canvas rotation, clipping and [pop].
     */
    fun clock(
        p24: String, p12: String, x: Float, y: Float, size: Float, color: Int = c.text, align: Align = Align.Start,
        weight: Int = 500, voice: Voice = Voice.Display, zone: ZoneId? = null, font: String? = null,
        popColor: Int = c.pop, pop: ((String, Int) -> Boolean)? = null,
    ) {
        val k = sink
        val native = (font ?: cfg.font) == Fonts.SYSTEM
        if (k == null || d.sample || !native) {
            val at = if (zone != null) d.now.withZoneSameInstant(zone) else d.now
            val pattern = hourPattern(p24, p12)
            val need = when { pattern.contains('m') || pattern.contains('s') -> Refresh.Minute; pattern.any { it in "HhKka" } -> Refresh.Hourly; else -> Refresh.Daily }
            if (need > pace) pace = need
            text(format(pattern, at), x, y, size, color, align, weight, voice, font = font, popColor = popColor, pop = pop)
            return
        }
        k.texts += liveText(p24, p12, zone?.id, x, y, size, color, align, weight, false, 0, false)
    }

    private fun liveText(p24: String?, p12: String?, zone: String?, x: Float, y: Float, size: Float, color: Int, align: Align, weight: Int, chrono: Boolean, base: Long, down: Boolean): LiveSink.Text {
        val fam = Fonts.family(Fonts.SYSTEM)
        val f = Fonts.face(fam, if (cfg.weight != 0) cfg.weight else weight)
        val p = setText(size, color, f.weight, Voice.Label, Fonts.SYSTEM, fam.tracking)
        val top = y + p.fontMetrics.ascent
        val half = min(x, w - x)
        val (l, r) = when (align) { Align.Start -> x to w; Align.End -> 0f to x; Align.Center -> (x - half) to (x + half) }
        return LiveSink.Text(p24, p12, zone, ox + l * u, ox + r * u, oy + top * u, size * u, color, align, Fonts.liveLayout(f.weight, chrono, lifted(color)), base, down)
    }

    /**
     * Running mm:ss timer in the system font (the only kind that can count seconds natively).
     * [endOrStart] is SystemClock.elapsedRealtime() at zero. When not [running], draws [idle] in the user's font.
     */
    fun chrono(endOrStart: Long, countDown: Boolean, running: Boolean, idle: String, x: Float, y: Float, size: Float, color: Int = c.text, align: Align = Align.Center, weight: Int = 500, voice: Voice = Voice.Display) {
        val k = sink
        if (k == null || !running || d.sample) { text(idle, x, y, size, color, align, weight, voice); return }
        k.texts += liveText(null, null, null, x, y, size, color, align, weight, true, endOrStart, countDown)
    }

    /**
     * Analog hands that tick natively. Each lambda draws one hand pointing at 12 o'clock, with the origin at the
     * clock centre and up being negative y. Stay within [r] of the centre.
     */
    fun analog(x: Float, y: Float, r: Float, zone: ZoneId? = null, second: (Scene.() -> Unit)? = null, minute: Scene.() -> Unit, hour: Scene.() -> Unit) {
        val k = sink
        if (second != null) hasSeconds = true
        if (k == null || d.sample) {
            val t = if (zone != null) d.now.withZoneSameInstant(zone) else d.now
            fun hand(deg: Float, block: Scene.() -> Unit) {
                val n = canvas.save(); canvas.translate(x, y); canvas.rotate(deg)
                block(); canvas.restoreToCount(n)
            }
            hand((t.hour % 12 + t.minute / 60f) * 30f, hour)
            hand((t.minute + t.second / 60f) * 6f, minute)
            if (second != null) hand(t.second * 6f, second)
            return
        }
        val px = (r * 2 * u).toInt().coerceAtLeast(2)
        fun bmp(block: Scene.() -> Unit): Bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val old = canvas
            canvas = Canvas(b).apply { translate(px / 2f, px / 2f); scale(u, u) }
            try { block() } finally { canvas = old }
        }
        k.analogs += LiveSink.Analog(ox + (x - r) * u, oy + (y - r) * u, px, zone?.id, bmp(hour), bmp(minute), second?.let { bmp(it) })
    }

    /** Looping native animation; previews draw a still frame. Skipped when the widget's motion setting is off. */
    fun motion(anim: Anim, r: RectF, color: Int) {
        val k = sink
        if (k == null || d.sample || !cfg.flag("motion", true)) {
            if (anim == Anim.Equalizer) {
                val bars = floatArrayOf(0.45f, 0.9f, 0.6f, 0.75f)
                val bw = r.width() / 7
                bars.forEachIndexed { i, f -> rect(RectF(r.left + bw * i * 2, r.bottom - r.height() * f, r.left + bw * (i * 2 + 1), r.bottom), color, bw / 2) }
            }
            return
        }
        k.motions += LiveSink.Motion(px(r), anim, color)
    }

    private fun px(r: RectF) = RectF(ox + r.left * u, oy + r.top * u, ox + r.right * u, oy + r.bottom * u)

    /** Makes an area pressable. Zones added later sit on top. Keep targets at least 40 units where space allows. */
    fun tap(r: RectF, action: Action, radius: Float = 16f) { sink?.taps?.add(LiveSink.Tap(px(r), action, radius * u)) }

    /** Vertically scrolling rows. At most one per widget. Set [launches] when row actions open a screen. */
    fun list(r: RectF, rows: List<Row>, gap: Float = 6f, launches: Boolean = false) {
        val k = sink
        if (k == null || d.sample) {
            var y = r.top
            val n = canvas.save(); canvas.clipRect(r)
            for (row in rows) {
                // A sliver of a row reads as a glitch in a still picture, so only show rows that are mostly there.
                if (y > r.top && y + row.height * 0.62f > r.bottom) break
                val m = canvas.save(); canvas.translate(r.left, y)
                child(canvas, r.width(), row.height).apply(row.draw)
                canvas.restoreToCount(m)
                y += row.height + gap
            }
            canvas.restoreToCount(n)
            return
        }
        // Every row is a bitmap held by the system, so stop at a sensible number.
        val pxW = (r.width() * u).toInt().coerceAtLeast(1)
        var budget = 1_800_000
        val out = ArrayList<LiveSink.ListRow>()
        for (row in rows) {
            val pxH = (row.height * u).toInt().coerceAtLeast(1)
            budget -= pxW * pxH
            if (budget < 0 || out.size >= 40) break
            val b = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            child(Canvas(b).apply { scale(u, u) }, r.width(), row.height).apply(row.draw)
            out += LiveSink.ListRow(b, row.action)
        }
        k.list = LiveSink.ListArea(px(r), (gap * u).toInt(), out, launches)
    }

    private fun child(cv: Canvas, cw: Float, ch: Float) = Scene(ctx, cv, cw, ch, u, 0f, 0f, cfg, c, d, state, null)

    /** Runs [block] on this same surface with other colour roles, e.g. ones grown from album art. */
    fun recolored(colors: WColors, block: Scene.() -> Unit) {
        val other = Scene(ctx, canvas, w, h, u, ox, oy, cfg, colors, d, state, sink)
        other.description = description
        other.block()
        description = other.description
    }

    // ---- shared states ---------------------------------------------------------------------------------------

    /** Quiet full-widget prompt for missing data or permission. Tapping it runs [action]. */
    fun needs(icon: String, title: String, action: Action) {
        description = title
        if (h < 74 || w < 92) {
            icon(icon, cx, cy, min(28f, s * 0.42f), c.accent, true)
        } else {
            val row = wide && h < 110
            if (row) {
                circle(pad + 21, cy, 21f, c.soft); icon(icon, pad + 21, cy, 22f, c.onSoft, true)
                val hh = paragraph(title, pad + 54, 0f, w - pad * 2 - 54, 14f, weight = 500, maxLines = 2, measureOnly = true)
                paragraph(title, pad + 54, cy - hh / 2, w - pad * 2 - 54, 14f, weight = 500, maxLines = 2)
            } else {
                val hh = paragraph(title, pad, 0f, w - pad * 2, 14f, align = Align.Center, weight = 500, maxLines = 3, measureOnly = true)
                val top = cy - (46 + 10 + hh) / 2
                circle(cx, top + 23, 23f, c.soft); icon(icon, cx, top + 23, 24f, c.onSoft, true)
                paragraph(title, pad, top + 56, w - pad * 2, 14f, align = Align.Center, weight = 500, maxLines = 3)
            }
        }
        tap(RectF(0f, 0f, w, h), action, cfg.corner)
    }
}
