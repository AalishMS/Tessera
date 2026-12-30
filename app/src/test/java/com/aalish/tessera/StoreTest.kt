package com.aalish.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.WidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What an update does to widgets and files that are already on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class StoreTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val store = Store.get(ctx)

    @Test fun designsThatAreGoneTurnIntoTheClosestOne() {
        fun after(c: WidgetConfig): WidgetConfig { store.setConfig(7, c); return store.config(7)!! }
        assertEquals("grid", after(WidgetConfig("air", style = "bento")).style)
        assertEquals("stack", after(WidgetConfig("clock_digital", style = "duo")).style)
        assertEquals("dots", after(WidgetConfig("clock_analog", style = "minimal")).style)
        val words = after(WidgetConfig("words", style = "poster", backdrop = Backdrop.Clear))
        assertEquals("board", words.style); assertEquals(Backdrop.Black, words.backdrop)
        val chosen = WidgetConfig("words", style = "board", backdrop = Backdrop.Clear)
        assertEquals(chosen, after(chosen))
    }

    @Test fun onlyOldPhotosThatNothingUsesAreDeleted() {
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        fun photo(name: String, days: Int) = File(dir, name).apply { writeText("x"); setLastModified(System.currentTimeMillis() - days * 86_400_000L) }
        val used = photo("used.jpg", 30); val second = photo("second.jpg", 30); val left = photo("left.jpg", 30); val fresh = photo("fresh.jpg", 0)
        store.setConfig(8, WidgetConfig("photo", options = mapOf("photos" to "${used.path}|${second.path}")))
        store.sweepPhotos(ctx)
        assertTrue(used.exists()); assertTrue(second.exists()); assertTrue(fresh.exists()); assertFalse(left.exists())
    }
}
