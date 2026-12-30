package com.aalish.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.widgets.Registry
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZonedDateTime

/**
 * Contact sheets at the cell sizes of a 5-column launcher (a 2x2 is about 125x200 units), which the main
 * harness does not cover. Same properties as RenderHarness: render.only, render.opts, render.looks,
 * render.time, render.sizes, render.out.
 *   flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest --tests "*PhoneSheet*" -Prender.only=date
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneSheet {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now: ZonedDateTime = renderNow()
    private fun prop(k: String) = System.getProperty("render.$k")?.takeIf { it.isNotBlank() }
    private val widths = mapOf(1 to 57f, 2 to 125f, 3 to 198f, 4 to 271f, 5 to 344f)
    private fun cells(c: Int, r: Int) = widths.getValue(c) to (r * 106f - 12)

    private var opts: String? = null
    private fun WidgetConfig.overridden() = overridden(opts)

    private fun wallpaper(cv: Canvas, w: Float, h: Float, light: Boolean) {
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, w, h, if (light) intArrayOf(0xFFF3DCC8.toInt(), 0xFFE7B9A2.toInt(), 0xFFB9C7DD.toInt()) else intArrayOf(0xFF16223F.toInt(), 0xFF3B3A63.toInt(), 0xFF7A4B5E.toInt(), 0xFF1B1D33.toInt()), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
    }

    @Test
    fun render() {
        val data = SampleData.snapshot(ctx, now)
        val k = 2f
        val gap = 16f
        val top = 18f
        val ids = prop("only")?.split(',') ?: Registry.all.map { it.id }
        val sizes = prop("sizes")?.split(',')?.map { it.split('x').let { (a, b) -> a.toInt() to b.toInt() } }
            ?: listOf(2 to 2, 3 to 2, 4 to 2, 5 to 2, 2 to 1, 1 to 1, 3 to 3)
        for ((suffix, o) in renderPasses()) for (id in ids) {
            opts = o
            val sp = Registry.find(id.trim()) ?: error("No widget '$id'")
            val dims = sizes.map { (a, b) -> cells(a, b) }
            val width = dims.sumOf { (it.first + gap).toDouble() }.toFloat() + gap
            val rowH = dims.maxOf { it.second } + gap + top
            val b = Bitmap.createBitmap((width * k).toInt(), ((rowH * sp.styles.size + gap) * k).toInt(), Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            cv.scale(k, k)
            wallpaper(cv, width, rowH * sp.styles.size + gap, false)
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
            sp.styles.forEachIndexed { i, st ->
                val light = i % 2 == 1
                val y = gap + i * rowH
                if (light) { val n = cv.save(); cv.translate(0f, y - 4); cv.clipRect(0f, 0f, width, rowH); wallpaper(cv, width, rowH, true); cv.restoreToCount(n) }
                var x = gap
                sizes.forEachIndexed { j, (a, r) ->
                    val (w, h) = dims[j]
                    lp.color = if (light) 0xCC000000.toInt() else 0xCCFFFFFF.toInt()
                    cv.drawText("${st.id} ${a}x$r", x, y + 8, lp)
                    val n = cv.save(); cv.translate(x, y + top - 5); cv.scale(1 / k, 1 / k)
                    FaceRenderer.draw(ctx, cv, w * k, h * k, k, sp.newConfig(st.id).overridden(), data, emptyMap(), Ambient(if (light) 0xFFB4532A.toInt() else 0xFF5B74E8.toInt(), !light, light))
                    cv.restoreToCount(n)
                    x += w + gap
                }
            }
            val dir = File(prop("out") ?: "../renders").apply { mkdirs() }
            File(dir, "$id-phone$suffix.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
