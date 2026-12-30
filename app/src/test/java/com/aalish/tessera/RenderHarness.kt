package com.aalish.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.data.live
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.draw.LiveSink
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.Look
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.widgets.Registry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZonedDateTime

/**
 * Renders widget faces to PNG contact sheets on the JVM. Run it through tools/render.sh:
 *   render.only=clock_analog,date   widgets to draw (default all)
 *   render.mode=styles|looks|sizes  every style / every backdrop / a size sweep (default styles)
 *   render.mode=grains              every style in the default, Dots and Pixel looks, side by side
 *   render.sizes=2x2,4x2            launcher cells for the columns
 *   render.opts=look=Dots;style=ring;backdrop=Clear;key=value   overrides applied to every config
 *   render.looks=Clean;Dots;Pixel   one sheet per look in a single run, named <id>-<look>.png
 *   render.time=23:58               the time on the clocks (default 10:09)
 *   render.clock=24                 the 24-hour clock
 *   render.alarm=none|30            no alarm / one 30 hours from now (default a quarter to seven)
 *   render.out=<dir>                output folder
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderHarness {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now: ZonedDateTime = renderNow()
    private val data: Snapshot by lazy { renderData(ctx) }
    private fun prop(k: String) = System.getProperty("render.$k")?.takeIf { it.isNotBlank() }

    private fun cells(c: Int, r: Int) = (c * 89f - 8) to (r * 102f - 8)
    private fun specs(): List<WidgetSpec> = prop("only")?.split(',')?.map { id -> Registry.find(id.trim()) ?: error("No widget '$id'. Known: ${Registry.all.map { it.id }}") } ?: Registry.all

    private var opts: String? = null
    private fun WidgetConfig.overridden() = overridden(opts)

    private fun wallpaper(cv: Canvas, w: Float, h: Float, light: Boolean) {
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, w, h, if (light) intArrayOf(0xFFF3DCC8.toInt(), 0xFFE7B9A2.toInt(), 0xFFB9C7DD.toInt()) else intArrayOf(0xFF16223F.toInt(), 0xFF3B3A63.toInt(), 0xFF7A4B5E.toInt(), 0xFF1B1D33.toInt()), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.7f, h * 0.3f, w * 0.4f, if (light) 0x88FFFFFF.toInt() else 0x66E0A070, 0, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
    }

    private class Tile(val cfg: WidgetConfig, val w: Float, val h: Float, val dark: Boolean, val label: String)

    private fun sheet(name: String, rows: List<List<Tile>>, lightWall: (Tile) -> Boolean) {
        val k = 2f
        val gap = 18f
        val top = 20f
        val width = rows.maxOf { r -> r.sumOf { (it.w + gap).toDouble() } }.toFloat() + gap
        val height = rows.sumOf { r -> (r.maxOf { it.h } + gap + top).toDouble() }.toFloat() + gap
        val b = Bitmap.createBitmap((width * k).toInt(), (height * k).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.scale(k, k)
        wallpaper(cv, width, height, false)
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 10f }
        var y = gap
        for (r in rows) {
            var x = gap
            for (t in r) {
                val light = lightWall(t)
                if (light) {
                    val n = cv.save(); cv.translate(x - gap / 2, y - 2); cv.clipRect(0f, 0f, t.w + gap, t.h + top + gap / 2)
                    wallpaper(cv, t.w + gap, t.h + top + gap / 2, true); cv.restoreToCount(n)
                }
                lp.color = if (light) 0xCC000000.toInt() else 0xCCFFFFFF.toInt()
                cv.drawText(t.label, x, y + 9, lp)
                // At the sheet's own density, so grid fonts snap to real pixels as they do on a phone.
                val n = cv.save(); cv.translate(x, y + top - 5); cv.scale(1 / k, 1 / k)
                val seed = if (light) 0xFFB4532A.toInt() else 0xFF5B74E8.toInt()
                FaceRenderer.draw(ctx, cv, t.w * k, t.h * k, k, t.cfg, data, emptyMap(), Ambient(seed, t.dark, light))
                cv.restoreToCount(n)
                x += t.w + gap
            }
            y += r.maxOf { it.h } + gap + top
        }
        val dir = File(prop("out") ?: "../renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("render: ${File(dir, "$name.png").canonicalPath} ${b.width}x${b.height}")
    }

    @Test
    fun render() {
        val mode = prop("mode") ?: "styles"
        for ((suffix, o) in renderPasses()) for (sp in specs()) {
            opts = o
            val sizes = prop("sizes")?.split(',')?.map { it.split('x').let { (a, b) -> a.toInt() to b.toInt() } }
            when (mode) {
                "styles" -> {
                    val use = sizes ?: listOf(sp.cols to sp.rows, 2 to 2, 4 to 2, 4 to 1, 2 to 1, 1 to 1).distinct()
                    sheet(sp.id + suffix, sp.styles.mapIndexed { i, st ->
                        use.map { (a, b) -> cells(a, b).let { (w, h) -> Tile(sp.newConfig(st.id).overridden(), w, h, i % 2 == 0, "${st.id} ${a}x$b") } }
                    }) { !it.dark }
                }
                "looks" -> {
                    val (a, b) = sizes?.first() ?: (sp.cols to sp.rows)
                    val (w, h) = cells(a, b)
                    val tiles = listOf(true, false).flatMap { dk -> Backdrop.entries.map { bd -> Tile(sp.newConfig().overridden().copy(backdrop = bd, opacity = if (bd == Backdrop.Glass) 0.4f else 1f), w, h, dk, "$bd ${if (dk) "dark" else "light"}") } }
                    sheet("${sp.id}-looks$suffix", tiles.chunked(4)) { !it.dark }
                }
                "grains" -> {
                    val worn = listOf(null) + listOf("Dots", "Dots, light", "Pixel, dark", "Pixel").map { n -> Looks.builtIn.first { it.name == n } }
                    val use = sizes ?: listOf(sp.cols to sp.rows)
                    sheet("${sp.id}-grains$suffix", sp.styles.flatMap { st ->
                        use.map { (a, b) ->
                            val (w, h) = cells(a, b)
                            worn.mapIndexed { i, look ->
                                val cfg = sp.newConfig(st.id).let { if (look == null) it else it.wearing(look.config) }.overridden()
                                Tile(cfg, w, h, i % 2 == 1 || i == 0, "${st.id} ${a}x$b ${look?.name ?: "default"}")
                            }
                        }
                    }) { !it.dark }
                }
                "sizes" -> {
                    val all = sizes ?: (1..4).flatMap { r -> (1..5).map { c -> c to r } }
                    sheet("${sp.id}-sizes$suffix", all.groupBy { it.second }.values.map { r -> r.map { (a, b) -> cells(a, b).let { (w, h) -> Tile(sp.newConfig().overridden(), w, h, b % 2 == 1, "${a}x$b") } } }) { !it.dark }
                }
                else -> error("Unknown render.mode $mode")
            }
        }
    }

    /** Every style must survive every size, and live elements must match between the light and dark passes. */
    @Test
    fun allFacesDrawEverywhere() {
        val live = SampleData.live(data)
        val b = Bitmap.createBitmap(1200, 1400, Bitmap.Config.ARGB_8888)
        val sizes = listOf(52f to 52f, 81f to 94f, 170f to 60f, 57f to 190f, 170f to 196f, 348f to 94f, 348f to 196f, 259f to 298f, 348f to 502f)
        val empty = Snapshot(now, true)
        val looks = listOf(null, "Dots", "Pixel").map { n -> Looks.builtIn.find { it.name == n } }
        // A count worth drawing: with an empty state most counters show nothing.
        val used = mapOf("count" to "37")
        // Dots drawn by hand beside lettering that has none: anyone can pick that font.
        fun mixed(look: Look?, w: Float) = look?.name == "Dots" && w >= 170f
        for (sp in specs()) for (st in sp.styles) for (look in looks) for ((w, h) in sizes) for (snap in listOf(live, empty)) for (font in if (mixed(look, w) && snap === live) listOf(null, "swiss") else listOf(null)) {
            val cfg = sp.newConfig(st.id).let { if (look == null) it else it.wearing(look.config) }.let { if (font == null) it else it.copy(font = font) }
            val counts = listOf(true, false).map { dk ->
                val sink = LiveSink()
                try {
                    FaceRenderer.draw(ctx, Canvas(b), w * 2, h * 2, 2f, cfg, snap, if (snap === live) used else emptyMap(), Ambient(0xFF5B74E8.toInt(), dk, !dk), sink)
                } catch (e: Throwable) {
                    throw AssertionError("${sp.id}/${st.id} in ${look?.name ?: "the default look"} failed at ${w}x$h (empty data: ${snap === empty})", e)
                }
                listOf(sink.texts.size, sink.taps.size, sink.analogs.size, sink.motions.size)
            }
            assertTrue("${sp.id}/${st.id} in ${look?.name ?: "the default look"}: live items differ between themes", counts[0] == counts[1])
        }
    }
}
