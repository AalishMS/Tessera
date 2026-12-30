package com.aalish.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.PhotoLibrary
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.model.Looks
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

/** Draws docs/hero.webp, the README picture: a few widgets on home screens, one per look. Run with tools/render.sh hero. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreens {
    /** A widget at launcher cell [x],[y], [w] x [h] cells large. */
    private class Put(val x: Int, val y: Int, val w: Int, val h: Int, val id: String, val opts: String)
    private class Home(val look: String, val wallpaper: String, val seed: Int, val dark: Boolean, val puts: List<Put>)

    private val homes = listOf(
        Home("Dots", "concrete", 0xFF8A8A8A.toInt(), true, listOf(
            Put(0, 0, 4, 2, "clock_digital", "style=board"),
            Put(0, 2, 2, 2, "weather", "style=icon"), Put(2, 2, 2, 2, "moon", "style=disc"),
            Put(0, 4, 2, 2, "photo", "photos=builtin:umbrella"), Put(2, 4, 2, 2, "clock_analog", "style=dots"),
            Put(0, 6, 4, 1, "dock", "style=tinted"),
        )),
        Home("Pixel", "peak", 0xFF4F6FD8.toInt(), true, listOf(
            Put(0, 0, 4, 2, "clock_digital", "style=line"),
            Put(0, 2, 2, 2, "month", "style=dots"), Put(2, 2, 2, 2, "battery", "style=ring"),
            Put(0, 4, 2, 2, "weather", "style=icon"), Put(2, 4, 2, 2, "photo", "photos=builtin:fuji"),
            Put(0, 6, 4, 1, "music", "style=strip"),
        )),
        Home("Dots, light", "sea", 0xFF7A8290.toInt(), false, listOf(
            Put(0, 0, 2, 2, "date", "style=numeral"), Put(2, 0, 2, 2, "steps", "style=ring"),
            Put(0, 2, 4, 2, "forecast", "style=curve"),
            Put(0, 4, 4, 2, "progress", "style=grid"),
            Put(0, 6, 4, 1, "search", "style=bar"),
        )),
        Home("Clean", "dune", 0xFFB4532A.toInt(), true, listOf(
            Put(0, 0, 2, 2, "clock_flip", "style=pair"), Put(2, 0, 2, 2, "weather", "style=icon"),
            Put(0, 2, 4, 2, "music", "style=cover"),
            Put(0, 4, 2, 2, "life", "style=years"), Put(2, 4, 2, 2, "countdown", "style=ticket"),
            Put(0, 6, 4, 1, "toggles", "style=round"),
        )),
    )

    @Test
    fun hero() {
        assumeTrue(System.getProperty("render.mode") == "hero")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val data = SampleData.snapshot(ctx, renderNow())
        val k = 2f
        val cell = 89f; val tall = 102f; val side = 20f; val gap = 24f
        val pw = cell * 4 - 8 + side * 2
        val ph = tall * 7 - 8 + side * 2
        val b = Bitmap.createBitmap(((pw + gap) * homes.size * k - gap * k).toInt(), (ph * k).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        homes.forEachIndexed { i, home ->
            val x0 = i * (pw + gap)
            val n = cv.save()
            cv.scale(k, k)
            cv.clipPath(Path().apply { addRoundRect(RectF(x0, 0f, x0 + pw, ph), 34f, 34f, Path.Direction.CW) })
            val photo = PhotoLibrary.byId(home.wallpaper)!!
            val wall = PhotoLibrary.open(ctx, photo).use(BitmapFactory::decodeStream)
            cv.drawBitmap(wall, null, PhotoLibrary.place(photo, wall.width, wall.height, RectF(x0, 0f, x0 + pw, ph)), Paint(Paint.FILTER_BITMAP_FLAG))
            cv.restoreToCount(n)
            val look = Looks.builtIn.first { it.name == home.look }.config
            for (p in home.puts) {
                val m = cv.save()
                cv.translate((x0 + side + p.x * cell) * k, (side + p.y * tall) * k)
                val cfg = Registry.get(p.id).newConfig().wearing(look).overridden(p.opts)
                FaceRenderer.draw(ctx, cv, (p.w * cell - 8) * k, (p.h * tall - 8) * k, k, cfg, data, emptyMap(), Ambient(home.seed, home.dark, !home.dark))
                cv.restoreToCount(m)
            }
        }
        File("../docs/hero.webp").outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
    }
}
