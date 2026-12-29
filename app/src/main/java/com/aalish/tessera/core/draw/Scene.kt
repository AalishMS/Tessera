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
import kotlin.math.max
import kotlin.math.min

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
        val m = min(radius, min(r.width(), r.height()) / 2)
        canvas.drawRoundRect(r, m, m, fill(color, shader))
    }
    /** Filled tile with the same soft corner curve as the main panel. */
    fun tile(r: RectF, color: Int = c.tile, radius: Float = innerRadius()) = path(Shapes.squircle(r, radius), color)
    fun circle(x: Float, y: Float, r: Float, color: Int, shader: Shader? = null) = canvas.drawCircle(x, y, r, fill(color, shader))
    fun ring(x: Float, y: Float, r: Float, width: Float, color: Int) = canvas.drawCircle(x, y, r, stroke(color, width, false))
    /** Arc centred on the stroke. Degrees, 0 at 12 o'clock, clockwise. */
    fun arc(x: Float, y: Float, r: Float, start: Float, sweep: Float, width: Float, color: Int, round: Boolean = true, shader: Shader? = null) {
        if (sweep == 0f) return
        canvas.drawArc(RectF(x - r, y - r, x + r, y + r), start - 90, sweep, false, stroke(color, width, round, shader))
    }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int, round: Boolean = true) =
        canvas.drawLine(x0, y0, x1, y1, stroke(color, width, round))
    fun path(p: Path, color: Int, shader: Shader? = null) = canvas.drawPath(p, fill(color, shader))
    fun strokePath(p: Path, width: Float, color: Int, round: Boolean = true, shader: Shader? = null) = canvas.drawPath(p, stroke(color, width, round, shader))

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
        val p = Shapes.panel(rr, shape, corner)
        if (c.bg ushr 24 > 0) {
            val b2 = c.bg2
            if (b2 != null) canvas.drawPath(p, fill(Color.BLACK, linear(r.left, r.top, r.right, r.bottom, c.bg, b2)))
            else canvas.drawPath(p, fill(c.bg))
        }
        if (cfg.backdrop == Backdrop.Glass) {
            // A light sheen from the top edge is what sells the material.
            canvas.drawPath(p, fill(Color.BLACK, linear(r.left, r.top, r.left + r.width() * 0.25f, r.bottom, Color.WHITE.alpha(if (c.dark) 0.14f else 0.4f), Color.WHITE.alpha(0.02f), Color.WHITE.alpha(0f), stops = floatArrayOf(0f, 0.55f, 1f))))
            strokePath(p, 1.1f, Color.WHITE, shader = linear(r.left, r.top, r.right, r.bottom, Color.WHITE.alpha(if (c.dark) 0.42f else 0.85f), Color.WHITE.alpha(0.08f), Color.WHITE.alpha(if (c.dark) 0.2f else 0.5f)))
        } else c.border?.let { strokePath(p, 1.5f, it) }
    }

    // ---- text --------------------------------------------------------------------------------------------------

    private fun face(voice: Voice, weight: Int, font: String?): Pair<FontFace, Float> {
        val fam = if (font != null) Fonts.family(font) else if (voice == Voice.Display) Fonts.family(cfg.font) else Fonts.labelFamily(cfg.font)
        val wt = if (voice == Voice.Display && cfg.weight != 0 && font == null) cfg.weight else weight
        return Fonts.face(fam, wt) to fam.tracking
    }

    private fun setText(size: Float, color: Int, weight: Int, voice: Voice, font: String?, tracking: Float?): TextPaint {
        val (f, tr) = face(voice, weight, font)
        return textPaint.also {
            it.typeface = Fonts.typeface(ctx, f.font)
            it.textSize = size
            it.color = color
            it.shader = null
            it.letterSpacing = tracking ?: if (voice == Voice.Display) tr else 0f
            it.fontFeatureSettings = null
            if (lifted(color)) it.setShadowLayer(max(2f, size * 0.12f), 0f, 0.6f, 0x66000000) else it.clearShadowLayer()
        }
    }

    fun measure(t: String, size: Float, weight: Int = 500, voice: Voice = Voice.Label, font: String? = null, tracking: Float? = null): Float =
        setText(size, 0, weight, voice, font, tracking).measureText(t)

    /** Height of a digit "0" at [size]; use it to centre numbers optically. */
    fun digitH(size: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null): Float {
        val b = Rect()
        setText(100f, 0, weight, voice, font, null).getTextBounds("0", 0, 1, b)
        return b.height() / 100f * size
    }

    /** Largest size at which [t] is at most [maxW] wide with digits at most [maxH] tall. */
    fun fit(t: String, maxW: Float, maxH: Float, weight: Int = 500, voice: Voice = Voice.Display, font: String? = null, tracking: Float? = null): Float {
        val wAt100 = measure(t, 100f, weight, voice, font, tracking).coerceAtLeast(1f)
        val hAt100 = digitH(100f, weight, voice, font).coerceAtLeast(1f)
        return (min(maxW / wAt100, maxH / hAt100) * 100f).coerceAtLeast(1f)
    }

    /** Draws one line with its baseline at [y]; cuts with an ellipsis past [maxW]. Returns the drawn width. */
    fun text(
        t: String, x: Float, y: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500,
        voice: Voice = Voice.Label, maxW: Float = Float.MAX_VALUE, font: String? = null, tracking: Float? = null, shader: Shader? = null,
    ): Float {
        val p = setText(size, color, weight, voice, font, tracking)
        var str = t
        var tw = p.measureText(str)
        if (tw > maxW + 0.5f) {
            str = TextUtils.ellipsize(t, p, maxW, TextUtils.TruncateAt.END).toString().trimEnd()
            tw = p.measureText(str)
        }
        if (shader != null) p.shader = shader
        val left = when (align) { Align.Start -> x; Align.Center -> x - tw / 2; Align.End -> x - tw }
        canvas.drawText(str, left, y, p)
        p.shader = null
        return tw
    }

    /** Like [text], but [mid] is the vertical middle of the digits/capitals instead of the baseline. */
    fun textMid(
        t: String, x: Float, mid: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 500,
        voice: Voice = Voice.Label, maxW: Float = Float.MAX_VALUE, font: String? = null, tracking: Float? = null, shader: Shader? = null,
    ): Float = text(t, x, mid + digitH(size, weight, voice, font) / 2, size, color, align, weight, voice, maxW, font, tracking, shader)

    /** Wrapped text. [y] is the top. Returns the height used. */
    fun paragraph(
        t: String, x: Float, y: Float, width: Float, size: Float, color: Int = c.text, align: Align = Align.Start, weight: Int = 400,
        voice: Voice = Voice.Label, maxLines: Int = 99, lineHeight: Float = 1.18f, font: String? = null, measureOnly: Boolean = false,
    ): Float {
        if (width <= 1f || maxLines < 1 || t.isEmpty()) return 0f
        // StaticLayout works in whole pixels, so lay out in a scaled space to keep wrapping identical everywhere.
        val k = 8f
        val p = TextPaint(setText(size * k, color, weight, voice, font, null))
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
            val p = TextPaint(setText(sz * k, fact, weight, voice, null, null))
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

    /** Material Symbol by name (see IconTable.kt), centred on [x],[y]. */
    fun icon(name: String, x: Float, y: Float, size: Float, color: Int = c.text, fill: Boolean = false) {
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
    fun image(b: Bitmap, r: RectF, radius: Float, alpha: Float = 1f) = image(b, r, Shapes.squircle(r, radius), alpha)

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
     * system font it becomes a native ticking view instead, which ignores canvas rotation and clipping.
     */
    fun clock(
        p24: String, p12: String, x: Float, y: Float, size: Float, color: Int = c.text, align: Align = Align.Start,
        weight: Int = 500, voice: Voice = Voice.Display, zone: ZoneId? = null, font: String? = null,
    ) {
        val k = sink
        val native = (font ?: cfg.font) == Fonts.SYSTEM
        if (k == null || d.sample || !native) {
            val at = if (zone != null) d.now.withZoneSameInstant(zone) else d.now
            val pattern = hourPattern(p24, p12)
            val need = when { pattern.contains('m') || pattern.contains('s') -> Refresh.Minute; pattern.any { it in "HhKka" } -> Refresh.Hourly; else -> Refresh.Daily }
            if (need > pace) pace = need
            text(format(pattern, at), x, y, size, color, align, weight, voice, font = font)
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
