package com.aalish.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.aalish.tessera.core.data.Snapshot
import com.aalish.tessera.core.draw.LiveSink
import com.aalish.tessera.core.model.Action
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.render.Ambient
import com.aalish.tessera.core.render.FaceRenderer
import com.aalish.tessera.widgets.Registry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the clocks say about the next alarm. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rGB-w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlarmTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    /** A Wednesday. */
    private val now = ZonedDateTime.of(2026, 3, 18, 10, 9, 0, 0, ZoneId.of("Europe/London"))
    private val canvas = Canvas(Bitmap.createBitmap(1100, 700, Bitmap.Config.ARGB_8888))

    private fun draw(at: ZonedDateTime?, use24h: Boolean = true, cfg: WidgetConfig = Registry.get("clock_digital").newConfig(), w: Float = 348f, h: Float = 196f, sink: LiveSink? = null) =
        FaceRenderer.draw(ctx, canvas, w * 3, h * 3, 3f, cfg, Snapshot(now, use24h, nextAlarm = at?.toInstant()?.toEpochMilli()), emptyMap(), Ambient(0xFF5B74E8.toInt(), true, false), sink).description

    private fun said(at: ZonedDateTime?, use24h: Boolean = true) = draw(at, use24h).substringAfter("Next alarm ", "")

    @Test fun onlyTheTimeWithinADay() {
        assertEquals("06:45", said(now.plusDays(1).withHour(6).withMinute(45)))
        assertEquals("10:09", said(now.plusDays(1)))
    }

    @Test fun theWeekdayWhenItIsFurtherAway() {
        assertEquals("Thu 10:10", said(now.plusDays(1).plusMinutes(1)))
        assertEquals("Mon 06:45", said(now.plusDays(5).withHour(6).withMinute(45)))
    }

    @Test fun theTimeFormatOfThePhone() = assertTrue(said(now.withHour(18).withMinute(45), false).matches(Regex("6:45\\spm")))

    @Test fun nothingWithoutAnAlarmOrAfterIt() {
        assertEquals("", said(null))
        assertEquals("", said(now.minusMinutes(1)))
    }

    @Test fun theSwitchTurnsItOffAndOn() {
        val at = now.plusHours(2)
        for ((kind, style, on) in listOf(Triple("clock_digital", "line", true), Triple("clock_flip", "board", true), Triple("clock_flip", "pair", false), Triple("clock_words", "grid", false), Triple("clock_world", "list", false))) {
            val cfg = Registry.get(kind).newConfig(style)
            assertEquals("$kind/$style", on, "Next alarm" in draw(at, cfg = cfg))
            assertFalse("$kind/$style", "Next alarm" in draw(at, cfg = cfg.with("alarm", "0")))
            assertTrue("$kind/$style", "Next alarm" in draw(at, cfg = cfg.with("alarm", "1")))
        }
    }

    @Test fun aTapOnItOpensTheAlarms() {
        // The date's own zone must end before the alarm, at the right end of the same line.
        val sink = LiveSink()
        draw(now.plusHours(2), sink = sink)
        val (whole, parts) = sink.taps.partition { it.rect.width() >= 348 * 3 * 0.88f && it.rect.height() >= 196 * 3 * 0.88f }
        assertEquals(Action.Alarms, whole.last().action)
        assertTrue(parts.isNotEmpty() && parts.all { it.rect.right < 348 * 3 * 0.8f })
    }

    @Test fun smallClocksLeaveItOut() = assertFalse("Next alarm" in draw(now.plusHours(2), w = 81f, h = 94f))
}
