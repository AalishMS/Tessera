package com.aalish.tessera

import android.app.WallpaperColors
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.color.WColors
import com.aalish.tessera.core.data.Ambience
import com.aalish.tessera.core.data.PhotoLibrary
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.widgets.Registry
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Draws every picture on the website and writes site/faces.js, which says where each face is and which colours the app
 * picks for each wallpaper. Run with tools/render.sh site, which then packs the pictures into site/faces/.
 *
 * A folder is one look: a grain on a wallpaper, or dots, which are the same on every wallpaper. In it are
 * home (the tiles at the top of the page), size-<id> (one widget at every size), <id> (its designs side by side) and
 * big-moon. render.only redraws some of it and leaves the rest: folders, sheets or both, as in pixel-fuji,big-moon.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SiteFaces {
    /** A wallpaper, and whether the phone is in dark mode on the page that shows it. */
    private class Wall(val id: String, val dark: Boolean)
    private class Skin(val id: String, val look: String, val ambient: Ambient)
    private class Put(val key: String, val id: String, val style: String, val w: Int, val h: Int, val opts: String = "")
    /** A face on a sheet, in cells. */
    private class At(val x: Int, val y: Int, val w: Int, val h: Int, val cfg: WidgetConfig)

    private val walls = listOf(Wall("leaves", false), Wall("fuji", true), Wall("birds", false), Wall("deer", true))

    /** The tiles at the top of the page. The digital clock there is drawn by the page itself, because it runs. */
    private val home = listOf(
        Put("moon", "moon", "disc", 2, 2), Put("analog", "clock_analog", "dots", 2, 2), Put("battery", "battery", "ring", 2, 2),
        Put("weather", "weather", "icon", 2, 2), Put("forecast", "forecast", "curve", 4, 2), Put("month", "month", "dots", 3, 3),
        Put("music", "music", "cover", 3, 3), Put("month-s", "month", "dots", 2, 2), Put("music-s", "music", "cover", 4, 2),
    )
    /** Widgets the visitor can resize, at 1x1 to 4x4. */
    private val sized = listOf("weather", "month", "music", "steps")

    private val cw = 89; private val ch = 102; private val gap = 8

    private lateinit var ctx: Context
    private val only = System.getProperty("render.only")?.split(',')?.map { it.trim() }
    private val pool = Executors.newFixedThreadPool(4)
    private val writes = ArrayList<Future<*>>()
    private val data by lazy { SampleData.snapshot(ctx, renderNow()) }

    private fun sheet(file: File, skin: Skin, faces: List<At>, k: Float = 2f) {
        if (only != null && skin.id !in only && file.nameWithoutExtension !in only) return
        fun px(cells: Int, one: Int) = (cells * one * k).toInt()
        val b = Bitmap.createBitmap(px(faces.maxOf { it.x + it.w }, cw), px(faces.maxOf { it.y + it.h }, ch), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        for (f in faces) {
            val n = cv.save()
            cv.translate(px(f.x, cw).toFloat(), px(f.y, ch).toFloat())
            FaceRenderer.draw(ctx, cv, (f.w * cw - gap) * k, (f.h * ch - gap) * k, k, f.cfg, data, emptyMap(), skin.ambient)
            cv.restoreToCount(n)
        }
        writes += pool.submit { file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
        // A few finished sheets may wait to be written, not all of them.
        writes.getOrNull(writes.size - 9)?.get()
    }

    /** Puts faces on shelves [across] cells wide. */
    private fun <T> pack(items: List<T>, across: Int, size: (T) -> Pair<Int, Int>): List<Pair<Int, Int>> {
        var x = 0; var y = 0; var tall = 0
        return items.map { i ->
            val (w, h) = size(i)
            if (x + w > across) { x = 0; y += tall; tall = 0 }
            (x to y).also { x += w; tall = maxOf(tall, h) }
        }
    }

    private fun WidgetConfig.dressed(skin: Skin, opts: String = "") = wearing(Looks.builtIn.first { it.name == skin.look }.config).overridden(opts)

    /** The page's colours in one look, all from the palette the widgets use. The page itself is a step away from the panels on it. */
    private fun colors(skin: Skin): Map<String, Int> {
        val cfg = Registry.get("battery").newConfig().dressed(skin)
        val c: WColors = FaceRenderer.colors(cfg, skin.ambient)
        val p = c.palette
        val page = when (cfg.grain) {
            Grain.Pixels -> if (c.dark) p.deep[12] else p.a1[84]
            Grain.Dots -> if (c.dark) p.n1[14] else p.n1[91]
            else -> if (c.dark) p.n2[19] else p.n2[91]
        }
        return linkedMapOf(
            "page" to page, "panel" to c.bg, "ink" to c.text, "dim" to c.dim, "track" to c.track, "tile" to c.tile, "faint" to c.faint,
            "accent" to c.accent, "on-accent" to c.onAccent, "pop" to c.pop, "on-pop" to c.onPop,
        )
    }

    @Test
    fun site() {
        assumeTrue(System.getProperty("render.mode") == "site")
        ctx = ApplicationProvider.getApplicationContext()
        val out = File("../renders/site").apply { deleteRecursively(); mkdirs() }
        val site = File("../site").apply { File(this, "faces").mkdirs() }
        // The app's own reading of a wallpaper, so the page wears what the phone would.
        val rank = Ambience::class.java.getDeclaredMethod("rank", WallpaperColors::class.java).apply { isAccessible = true }
        val seeds = walls.associate { w ->
            val photo = PhotoLibrary.byId(w.id)!!
            val full = PhotoLibrary.open(ctx, photo).use(BitmapFactory::decodeStream)
            File(site, "faces/${w.id}.webp").outputStream().use { o -> PhotoLibrary.open(ctx, photo).use { it.copyTo(o) } }
            @Suppress("UNCHECKED_CAST")
            w.id to rank.invoke(Ambience, WallpaperColors.fromBitmap(Bitmap.createScaledBitmap(full, 112, 112 * full.height / full.width, true))) as List<Int>
        }
        val skins = walls.flatMap { w ->
            val a = Ambient(seeds.getValue(w.id).first(), w.dark, !w.dark, seeds.getValue(w.id))
            listOf(Skin("smooth-${w.id}", "Clean", a), Skin("pixel-${w.id}", "Pixel", a))
        } + listOf(true, false).map { dk -> Skin(if (dk) "dots-dark" else "dots-light", if (dk) "Dots" else "Dots, light", Ambient(0xFF8A8A8A.toInt(), dk, !dk)) }

        val homeAt = pack(home, 12) { it.w to it.h }
        // 1, 2, 3 and 4 cells side by side start at 0, 1, 3 and 6.
        val steps = listOf(0, 1, 3, 6)
        for (skin in skins) {
            val dir = File(out, skin.id).apply { mkdirs() }
            sheet(File(dir, "home.png"), skin, home.mapIndexed { i, p ->
                At(homeAt[i].first, homeAt[i].second, p.w, p.h, Registry.get(p.id).newConfig(p.style).dressed(skin, p.opts))
            }, 2.5f)
            for (id in sized) sheet(File(dir, "size-$id.png"), skin, (1..4).flatMap { h -> (1..4).map { w ->
                At(steps[w - 1], steps[h - 1], w, h, Registry.get(id).newConfig().dressed(skin))
            } })
            sheet(File(dir, "big-moon.png"), skin, listOf(At(0, 0, 4, 4, Registry.get("moon").newConfig("disc").dressed(skin))), 5f)
            for (sp in Registry.all) sheet(File(dir, "${sp.id}.png"), skin, sp.styles.mapIndexed { i, st -> At(i * sp.cols, 0, sp.cols, sp.rows, sp.newConfig(st.id).dressed(skin)) })
        }

        writes.forEach { it.get() }
        pool.shutdown()

        fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        fun hex(v: Int) = q("#%06x".format(v and 0xFFFFFF))
        File(site, "faces.js").writeText(buildString {
            append("// Written by tools/render.sh site. Do not edit.\nexport const CW = $cw, CH = $ch, GAP = $gap;\n")
            append("export const WALLS = [\n")
            for (w in walls) PhotoLibrary.byId(w.id)!!.let { append("  { id: ${q(it.id)}, title: ${q(it.title)}, author: ${q(it.author)}, fx: ${it.fx}, fy: ${it.fy}, dark: ${w.dark} },\n") }
            append("];\nexport const SKINS = {\n")
            for (s in skins) append("  ${q(s.id)}: { ${colors(s).entries.joinToString(", ") { (n, v) -> "${q(n)}: ${hex(v)}" }} },\n")
            append("};\nexport const HOME = {\n")
            home.forEachIndexed { i, p -> append("  ${q(p.key)}: { x: ${homeAt[i].first}, y: ${homeAt[i].second}, w: ${p.w}, h: ${p.h} },\n") }
            append("};\nexport const SIZED = [${sized.joinToString(", ") { id -> "{ id: ${q(id)}, name: ${q(Registry.get(id).name)} }" }}];\n")
            append("export const WIDGETS = [\n")
            for (sp in Registry.all) append("  { id: ${q(sp.id)}, name: ${q(sp.name)}, group: ${q(sp.category.label)}, blurb: ${q(sp.blurb)}, w: ${sp.cols}, h: ${sp.rows}, styles: [${sp.styles.joinToString(", ") { q(it.label) }}] },\n")
            append("];\n")
        })
    }
}
