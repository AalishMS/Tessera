package com.aalish.tessera.core.render

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.aalish.tessera.R
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.provider.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds the true size of a widget on launchers that report it wrong, such as OxygenOS and ColorOS.
 *
 * Android lets us send one RemoteViews per size, and the launcher applies the one that fits the real view. Each candidate
 * here carries a list bound to [ProbeService] under its own address, so the address that gets a visitor names the real
 * size. Two rounds of 16 candidates land within about a dp. Results are cached per reported size, so it happens once.
 */
object SizeProbe {
    private const val N = 16
    private const val MAX_TRIES = 6
    private const val TAG = "Tessera"

    private fun key(claim: SizeF) = "true:${claim.width.roundToInt()}x${claim.height.roundToInt()}"

    /** The verified size, the claim itself when probing cannot work here, or null when a probe is due. */
    fun resolve(ctx: Context, id: Int, claim: SizeF): SizeF? {
        val p = Store.get(ctx).raw
        p.getString(key(claim), null)?.let { v -> return v.split('x').let { SizeF(it[0].toFloat(), it[1].toFloat()) } }
        if (p.getBoolean("probeOff", false) || p.getInt("tries:${key(claim)}", 0) >= MAX_TRIES) return guess(ctx, claim)
        return null
    }

    /** Whether the size for [claim] was measured, so it is right to within a pixel or two. */
    fun measured(ctx: Context, claim: SizeF) = Store.get(ctx).raw.contains(key(claim))

    /** Measured size if there is one, else the best estimate. Never starts a probe. */
    fun known(ctx: Context, claim: SizeF): SizeF =
        Store.get(ctx).raw.getString(key(claim), null)?.split('x')?.let { SizeF(it[0].toFloat(), it[1].toFloat()) } ?: guess(ctx, claim)

    /** Best estimate before measuring: the height error is nearly constant per launcher. */
    fun guess(ctx: Context, claim: SizeF): SizeF {
        val p = Store.get(ctx).raw
        val ratios = p.all.filterKeys { it.startsWith("true:") }.mapNotNull { (k, v) ->
            val c = k.removePrefix("true:").split('x').map { it.toFloat() }
            val r = (v as? String)?.split('x')?.map { it.toFloat() } ?: return@mapNotNull null
            r[1] / c[1]
        }
        return SizeF(claim.width, claim.height * (if (ratios.isEmpty()) 1f else ratios.average().toFloat()))
    }

    /** OxygenOS and ColorOS strip the margin from single-cell widgets, so those have to bring their own. */
    fun edgeToEdge(ctx: Context, claim: SizeF) = claim.width <= 80 && claim.height <= 136 && oplus(ctx)

    /** Their launcher also cuts every widget to a rounded shape, which takes the steps off a pixel corner that touches the edge. */
    fun stepsInset(ctx: Context, cfg: WidgetConfig): WidgetConfig =
        if (cfg.grain == Grain.Pixels && cfg.backdrop != Backdrop.Clear && cfg.margin < STEPS_DP && oplus(ctx)) cfg.copy(margin = STEPS_DP) else cfg

    /** The least that keeps the largest steps of a 16 dp corner inside a 15 dp curve. */
    private const val STEPS_DP = 2.5f

    private fun oplus(ctx: Context): Boolean {
        if (Build.MANUFACTURER.lowercase() !in setOf("oneplus", "oppo", "realme")) return false
        val home = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        return home in setOf("com.android.launcher", "com.oppo.launcher", "net.oneplus.launcher")
    }

    private fun range(ctx: Context, claim: SizeF): Pair<Float, Float> {
        val p = Store.get(ctx).raw
        val lo = p.getFloat("lo:${key(claim)}", claim.height * 0.55f)
        return lo to p.getFloat("hi:${key(claim)}", claim.height * 1.12f)
    }

    fun views(ctx: Context, id: Int, claim: SizeF, face: Bitmap): RemoteViews {
        val p = Store.get(ctx).raw
        val tries = "tries:${key(claim)}"
        p.edit().putInt(tries, p.getInt(tries, 0) + 1).apply()
        val (lo, hi) = range(ctx, claim)
        val token = System.nanoTime().toString(36)
        val step = (hi - lo) / (N - 1)
        // Candidates must be a hair narrower than the view or none of them "fits".
        return RemoteViews((0 until N).associate { i ->
            val h = lo + step * i
            val rv = RemoteViews(ctx.packageName, R.layout.widget_probe)
            rv.setImageViewBitmap(R.id.face, face)
            rv.setRemoteAdapter(R.id.probe, Intent(ctx, ProbeService::class.java).setData(
                Uri.parse("tessera://size/$id/${claim.width}/${claim.height}/$h/$step/$token")))
            SizeF(claim.width - 6f, h) to rv
        })
    }

    private var settle: Job? = null
    private val seen = LinkedHashMap<String, MutableSet<String>>()

    /** Called when the launcher visits a candidate's address. */
    @Synchronized fun visited(ctx: Context, uri: Uri) {
        val s = uri.pathSegments
        if (s.size < 6) return
        val hits = seen.getOrPut(s[5]) { linkedSetOf() }
        hits.remove(s[3]); hits += s[3]
        settle?.cancel()
        settle = Updater.scope.launch {
            delay(350)
            val store = Store.get(ctx)
            val claim = SizeF(s[1].toFloat(), s[2].toFloat())
            val all = synchronized(this@SizeProbe) { seen.remove(s[5]) ?: return@launch }
            if (all.size > 5) {
                // Newer systems resolve every candidate inside our own process. They also report honest sizes, so just stop.
                store.raw.edit().putBoolean("probeOff", true).apply()
            } else {
                val h = all.last().toFloat()
                val step = s[4].toFloat()
                Log.d(TAG, "probe ${key(claim)}: $h..${h + step}")
                val e = store.raw.edit().remove("tries:${key(claim)}")
                if (step > 1.2f) e.putFloat("lo:${key(claim)}", h - 0.4f).putFloat("hi:${key(claim)}", h + step + 0.4f)
                else e.putString(key(claim), "${claim.width}x${if (abs(h - claim.height) < 2f) claim.height else h - 0.4f}").remove("lo:${key(claim)}").remove("hi:${key(claim)}")
                e.apply()
            }
            // A settled size is news for every widget of that size, and sharpens the guess for all others.
            if (resolve(ctx, 0, claim) != null) Updater.update(ctx) { true } else Updater.update(ctx, listOf(s[0].toInt()))
        }
    }
}

/** Never shows anything; being connected to is the message. */
class ProbeService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        intent.data?.let { SizeProbe.visited(applicationContext, it) }
        return object : RemoteViewsFactory {
            override fun onCreate() = Unit
            override fun onDataSetChanged() = Unit
            override fun onDestroy() = Unit
            override fun getCount() = 0
            override fun getViewAt(position: Int): RemoteViews? = null
            override fun getLoadingView(): RemoteViews? = null
            override fun getViewTypeCount() = 1
            override fun getItemId(position: Int) = position.toLong()
            override fun hasStableIds() = true
        }
    }
}
