package com.aalish.tessera

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.AppEntry
import com.aalish.tessera.core.data.SampleData
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.data.live
import com.aalish.tessera.core.draw.LiveSink
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.provider.RowActivity
import com.aalish.tessera.core.provider.Taps
import com.aalish.tessera.core.provider.WeatherApp
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.ui.MainActivity
import com.aalish.tessera.widgets.Registry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.time.ZoneId
import java.time.ZonedDateTime

/** Which app a tap on the weather opens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherAppTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val store = Store.get(ctx).also { it.weatherApp = "" }
    private val phone = shadowOf(ctx.packageManager)

    private fun install(pkg: String, weather: Boolean = false) {
        val name = ComponentName(pkg, "$pkg.Main")
        phone.addActivityIfNotPresent(name)
        phone.addIntentFilterForActivity(name, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        if (weather) phone.addIntentFilterForActivity(name, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_WEATHER); addCategory(Intent.CATEGORY_DEFAULT) })
    }

    private fun uninstall(pkg: String) { phone.removeActivity(ComponentName(pkg, "$pkg.Main")) }

    private fun opens() = WeatherApp.intent(ctx)?.let { it.component?.packageName ?: it.selector?.categories?.single() }

    @After fun reset() { ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 35) }

    @Test fun nothingKnownMeansTheUserIsAsked() {
        install("com.example.notes")
        assertNull(opens())
        val i = Taps.activity(ctx, 5, Action.Weather)!!
        assertEquals(MainActivity::class.java.name, i.component!!.className)
        assertEquals("weather/pick", i.getStringExtra("route"))
    }

    @Test fun olderPhonesUseTheKnownApps() {
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 31)
        install("com.example.sky", weather = true)
        assertNull(opens())
        install("net.oneplus.weather")
        assertEquals("net.oneplus.weather", opens())
    }

    @Test fun newerPhonesSayWhichAppItIs() {
        install("net.oneplus.weather")
        install("com.example.sky", weather = true)
        assertEquals("com.example.sky", opens())
    }

    @Test fun aChoiceWinsUntilThatAppIsGone() {
        install("net.oneplus.weather")
        install("com.example.mine")
        store.weatherApp = "com.example.mine"
        assertEquals("com.example.mine", opens())
        uninstall("com.example.mine")
        assertFalse(WeatherApp.installed(ctx, "com.example.mine"))
        assertEquals("net.oneplus.weather", opens())
        uninstall("net.oneplus.weather")
        assertNull(opens())
    }

    @Test fun tesserasOwnPageCanBeChosen() {
        install("net.oneplus.weather")
        store.weatherApp = WeatherApp.OWN
        assertEquals("weather", WeatherApp.intent(ctx)!!.getStringExtra("route"))
    }

    @Test fun aWidgetLooksTheAppUpWhenTapped() {
        val sent = shadowOf(Taps.pending(ctx, 5, Action.Weather)).savedIntent
        assertEquals(RowActivity::class.java.name, sent.component!!.className)
        assertEquals(Action.Weather, Action.decode(sent.getStringExtra(Taps.EXTRA_ACTION)!!))
    }

    @Test fun widgetsOpenTheAppOnlyOnceTheyShowWeather() {
        val now = ZonedDateTime.of(2026, 3, 18, 10, 9, 0, 0, ZoneId.of("Europe/London"))
        val full = SampleData.live(SampleData.snapshot(ctx, now))
        val none = Snapshot(now, true)
        fun taps(kind: String, d: Snapshot, tap: String = ""): List<Action> {
            val sink = LiveSink()
            FaceRenderer.draw(ctx, Canvas(Bitmap.createBitmap(700, 600, Bitmap.Config.ARGB_8888)), 696f, 596f, 2f, Registry.get(kind).newConfig().copy(tap = tap), d, emptyMap(), Ambient(0xFF5B74E8.toInt(), true, false), sink)
            return sink.taps.map { it.action }
        }
        for (kind in listOf("weather", "forecast", "air", "sun", "glance", "bento")) {
            assertTrue(kind, Action.Weather in taps(kind, full))
            assertFalse(kind, Action.Page("weather") in taps(kind, full))
            assertFalse(kind, Action.Weather in taps(kind, none))
            if (kind != "glance") assertTrue(kind, Action.Page("weather") in taps(kind, none))
        }
        // A tap chosen for the widget replaces its whole zone, so the small ones on top must step aside.
        for (kind in listOf("glance", "bento")) assertFalse(kind, Action.Weather in taps(kind, full, "edit"))
    }

    @Test fun likelyAppsAreRecognised() {
        fun entry(label: String, pkg: String) = AppEntry(label, pkg, ColorDrawable(), null)
        install("com.example.rain", weather = true)
        val likely = WeatherApp.likely(ctx)
        assertTrue(likely(entry("Weather", "org.example.a")))
        assertTrue(likely(entry("Sky", "com.example.weather")))
        assertTrue(likely(entry("Rainy", "com.example.rain")))
        assertFalse(likely(entry("Clock", "com.oneplus.deskclock")))
    }
}
