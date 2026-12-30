package com.aalish.tessera.core.render

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.aalish.tessera.BuildConfig
import com.aalish.tessera.R
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.draw.Align
import com.aalish.tessera.core.draw.Anim
import com.aalish.tessera.core.draw.LiveSink
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Refresh
import com.aalish.tessera.core.model.ThemeMode
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.provider.Taps
import com.aalish.tessera.widgets.Registry
import kotlin.math.sqrt

/** Turns a face into RemoteViews: one bitmap plus native views for everything that ticks, scrolls or can be pressed. */
object RemoteRenderer {
    private const val MAX_PX = 2_300_000

    private class Pass(val bitmap: Bitmap, val sink: LiveSink, val description: String, val pace: Refresh)
    class Output(val views: RemoteViews, val pace: Refresh)

    fun build(ctx: Context, id: Int, saved: WidgetConfig, options: Bundle, d: Snapshot, state: Map<String, String>, ambient: Ambient): Output {
        val cfg = SizeProbe.stepsInset(ctx, saved)
        val reported = sizesOf(ctx, cfg, options)
        if (reported.size == 1) {
            val claim = reported[0]
            if (SizeProbe.edgeToEdge(ctx, claim)) {
                val out = one(ctx, id, cfg, SizeProbe.guess(ctx, claim), d, state, ambient)
                val m = (8 * ctx.resources.displayMetrics.density).toInt()
                out.views.setViewPadding(android.R.id.background, m, m, m, m)
                return out
            }
            val size = SizeProbe.resolve(ctx, id, claim)
            if (BuildConfig.DEBUG) android.util.Log.d("Tessera", "#$id ${cfg.kind} reported $claim, real $size")
            if (size != null) return one(ctx, id, cfg, size, d, state, ambient, SizeProbe.measured(ctx, claim))
            // First time at this size: show the face straight away and measure the real box behind it.
            val guess = SizeProbe.guess(ctx, claim)
            val density = ctx.resources.displayMetrics.density
            val p = pass(ctx, guess.width * density, guess.height * density, density, cfg, d, state, ambient)
            return Output(SizeProbe.views(ctx, id, claim, p.bitmap), p.pace)
        }
        val each = reported.associateWith { one(ctx, id, cfg, it, d, state, ambient) }
        return Output(RemoteViews(each.mapValues { it.value.views }), each.values.maxOf { it.pace })
    }

    /** Exact sizes when the launcher reports them, otherwise the portrait box from the old min/max pair. */
    fun sizesOf(ctx: Context, cfg: WidgetConfig, o: Bundle): List<SizeF> {
        @Suppress("DEPRECATION")
        val exact = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 20 && it.height > 20 }?.distinct().orEmpty()
        val phone = ctx.resources.configuration.smallestScreenWidthDp < 600
        val minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        if (exact.isNotEmpty()) {
            // Phone launchers stay in portrait; skip the landscape twin and spend the memory on sharpness instead.
            return if (phone) listOf(exact.minBy { it.width }) else exact.take(4)
        }
        if (minW > 20 && maxH > 20) return listOf(SizeF(minW.toFloat(), maxH.toFloat()))
        val sp = Registry.get(cfg.kind)
        return listOf(SizeF(sp.cols * 89f - 8, sp.rows * 102f - 8))
    }

    private fun one(ctx: Context, id: Int, cfg: WidgetConfig, size: SizeF, d: Snapshot, state: Map<String, String>, ambient: Ambient, measured: Boolean = false): Output {
        val density = ctx.resources.displayMetrics.density
        val w = size.width * density
        val h = size.height * density
        val day = FaceRenderer.colors(cfg, ambient.with(dark = false))
        val dual = cfg.theme == ThemeMode.Auto && !day.clear && cfg.backdrop != Backdrop.Black
        val light = pass(ctx, w, h, density, cfg, d, state, if (dual) ambient.with(dark = false) else ambient)
        val night = if (dual) pass(ctx, w, h, density, cfg, d, state, ambient.with(dark = true)) else null
        val same = night != null && night.sink.texts.size == light.sink.texts.size && night.sink.analogs.size == light.sink.analogs.size
        val dark = if (same) night else null

        val rv = RemoteViews(ctx.packageName, R.layout.widget_root)
        // At the screen's own density nothing rescales it on the way.
        fun icon(b: Bitmap) = Icon.createWithBitmap(b.apply { this.density = ctx.resources.displayMetrics.densityDpi })
        val face = if (measured && light.bitmap.width == w.toInt()) R.id.face_exact else R.id.face
        rv.setViewVisibility(R.id.face, if (face == R.id.face) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.face_exact, if (face == R.id.face_exact) View.VISIBLE else View.GONE)
        if (dark != null) rv.setIcon(face, "setImageIcon", icon(light.bitmap), icon(dark.bitmap))
        else rv.setImageViewIcon(face, icon(light.bitmap))
        rv.setContentDescription(face, light.description.ifBlank { Registry.get(cfg.kind).name })
        rv.removeAllViews(R.id.live)
        rv.removeAllViews(R.id.over)
        rv.setViewVisibility(R.id.list_box, if (light.sink.list == null) View.GONE else View.VISIBLE)

        fun holder(layout: Int, l: Float, t: Float, r: Float, b: Float) = RemoteViews(ctx.packageName, layout).apply {
            setViewPadding(R.id.holder, l.toInt().coerceAtLeast(0), t.toInt().coerceAtLeast(0), (w - r).toInt().coerceAtLeast(0), (h - b).toInt().coerceAtLeast(0))
        }

        light.sink.motions.forEachIndexed { i, m ->
            val layout = when (m.anim) { Anim.Equalizer -> R.layout.live_equalizer; Anim.Pulse -> R.layout.live_pulse }
            val v = holder(layout, m.rect.left, m.rect.top, m.rect.right, m.rect.bottom)
            v.setColorStateList(R.id.motion, "setIndeterminateTintList", ColorStateList.valueOf(m.color), ColorStateList.valueOf(dark?.sink?.motions?.getOrNull(i)?.color ?: m.color))
            rv.addView(R.id.live, v)
        }

        light.sink.analogs.forEachIndexed { i, a ->
            val n = dark?.sink?.analogs?.get(i) ?: a
            val v = holder(R.layout.live_analog, a.left, a.top, a.left + a.size, a.top + a.size)
            val dial = icon(Bitmap.createBitmap(a.size, a.size, Bitmap.Config.ALPHA_8))
            v.setIcon(R.id.analog, "setDial", dial)
            v.setIcon(R.id.analog, "setHourHand", icon(a.hour), icon(n.hour))
            v.setIcon(R.id.analog, "setMinuteHand", icon(a.minute), icon(n.minute))
            if (a.second != null) v.setIcon(R.id.analog, "setSecondHand", icon(a.second), icon(n.second ?: a.second))
            a.zone?.let { v.setString(R.id.analog, "setTimeZone", it) }
            rv.addView(R.id.live, v)
        }

        light.sink.texts.forEachIndexed { i, t ->
            val n = dark?.sink?.texts?.get(i) ?: t
            val v = holder(when (t.align) { Align.Start -> R.layout.live_start; Align.Center -> R.layout.live_center; Align.End -> R.layout.live_end }, t.left, t.top, t.right, h)
            val txt = RemoteViews(ctx.packageName, t.layout)
            txt.setTextViewTextSize(R.id.live_text, TypedValue.COMPLEX_UNIT_PX, t.sizePx)
            txt.setColorInt(R.id.live_text, "setTextColor", t.color, n.color)
            if (t.p24 != null) {
                txt.setCharSequence(R.id.live_text, "setFormat24Hour", t.p24)
                txt.setCharSequence(R.id.live_text, "setFormat12Hour", t.p12)
                t.zone?.let { txt.setString(R.id.live_text, "setTimeZone", it) }
            } else {
                txt.setChronometer(R.id.live_text, t.chronoBase, null, true)
                txt.setChronometerCountDown(R.id.live_text, t.countDown)
            }
            v.addView(R.id.holder, txt)
            rv.addView(R.id.live, v)
        }

        // Presses: whole-widget zones go under the list, everything else above it.
        val (whole, parts) = light.sink.taps.partition { it.rect.width() >= w * 0.88f && it.rect.height() >= h * 0.88f }
        val override = when {
            cfg.tap.isBlank() -> null
            cfg.tap == "none" -> Action.None
            cfg.tap == "edit" -> Action.Edit
            cfg.tap.startsWith("app:") -> Action.App(cfg.tap.removePrefix("app:"))
            else -> null
        }
        val base = override ?: whole.lastOrNull()?.action
        fun zone(host: Int, l: Float, t: Float, r: Float, b: Float, radiusPx: Float, a: Action) {
            val pi = Taps.pending(ctx, id, a) ?: return
            val dp = radiusPx / density
            val layout = when { dp < 12 -> R.layout.live_tap_8; dp < 22 -> R.layout.live_tap_16; dp < 40 -> R.layout.live_tap_28; else -> R.layout.live_tap_99 }
            val v = holder(layout, l, t, r, b)
            v.setOnClickPendingIntent(R.id.tap, pi)
            rv.addView(host, v)
        }
        if (base != null) zone(R.id.live, 0f, 0f, w, h, cfg.corner * density, base)
        light.sink.list?.let { ls ->
            rv.setViewPadding(R.id.list_box, ls.rect.left.toInt(), ls.rect.top.toInt(), (w - ls.rect.right).toInt().coerceAtLeast(0), (h - ls.rect.bottom).toInt().coerceAtLeast(0))
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(1)
            val nightRows = dark?.sink?.list?.rows
            ls.rows.forEachIndexed { i, row ->
                val r = RemoteViews(ctx.packageName, R.layout.live_row)
                val nb = nightRows?.getOrNull(i)?.bitmap ?: row.bitmap
                r.setIcon(R.id.row_face, "setImageIcon", icon(row.bitmap), icon(nb))
                r.setViewPadding(R.id.row, 0, 0, 0, ls.gapPx)
                if (row.action != Action.None) r.setOnClickFillInIntent(R.id.row, Taps.fillIn(id, row.action))
                items.addItem(i.toLong(), r)
            }
            rv.setRemoteAdapter(R.id.list, items.build())
            rv.setPendingIntentTemplate(R.id.list, Taps.template(ctx, id, ls.launches))
        }
        for (t in parts) zone(R.id.over, t.rect.left, t.rect.top, t.rect.right, t.rect.bottom, t.radius, t.action)
        return Output(rv, light.pace)
    }

    private fun pass(ctx: Context, w: Float, h: Float, density: Float, cfg: WidgetConfig, d: Snapshot, state: Map<String, String>, ambient: Ambient): Pass {
        val k = if (w * h > MAX_PX) sqrt(MAX_PX / (w * h)) else 1f
        val b = Bitmap.createBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.scale(k, k)
        val sink = LiveSink()
        val scene = FaceRenderer.draw(ctx, cv, w, h, density, cfg, d, state, ambient, sink)
        return Pass(b, sink, scene.description, scene.pace)
    }
}
