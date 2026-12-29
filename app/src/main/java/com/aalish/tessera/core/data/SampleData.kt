package com.aalish.tessera.core.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos

/** Believable stand-in data for gallery previews and the render harness. */
object SampleData {
    fun snapshot(now: ZonedDateTime = ZonedDateTime.now(), use24h: Boolean = false): Snapshot {
        val hour = now.withMinute(0).withSecond(0).withNano(0)
        val mid = now.toLocalDate().atStartOfDay(now.zone)
        fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()
        val skies = listOf(Sky.PartlyCloudy, Sky.MostlyClear, Sky.Rain, Sky.Drizzle, Sky.Clear, Sky.Thunder, Sky.Cloudy)
        val sunrise = mid.plusHours(6).plusMinutes(12)
        val sunset = mid.plusHours(18).plusMinutes(34)
        return Snapshot(
            now = now, use24h = use24h, sample = true,
            battery = BatteryInfo(76, false, 29.4f, 4.1f, "Good", null),
            weather = WeatherInfo(
                place = "Lisbon", unit = "C", temp = 21.0, feels = 22.0, humidity = 58, wind = 14.0, windUnit = "km/h", windDir = 310,
                pressure = 1016.0, sky = Sky.PartlyCloudy, day = now.hour in 6..18, uv = 5.2, aqi = 38, pm25 = 8.4, rainNow = 0.0,
                hours = List(48) { i ->
                    val t = hour.plusHours(i.toLong())
                    val x = 18.5 + 4.6 * cos((t.hour - 15) / 24.0 * 2 * PI) + if (i % 5 == 0) 0.4 else 0.0
                    HourPoint(ms(t), if (i == 0) 21.0 else x, if (i == 0) Sky.PartlyCloudy else if (i in 6..9) Sky.Rain else if (i % 4 == 0) Sky.Cloudy else Sky.PartlyCloudy, if (i in 5..10) 70 - (i - 7) * (i - 7) * 8 else 5, t.hour in 7..18, 10.0 + i % 7, maxOf(0.0, 6 - kotlin.math.abs(t.hour - 13) * 1.0))
                },
                days = List(7) { i ->
                    DayPoint(mid.plusDays(i.toLong()).toLocalDate().toString(), 23.0 - i % 3 * 1.7 + i * 0.2, 14.0 + i % 4 * 0.9, skies[i], listOf(10, 5, 80, 45, 0, 90, 20)[i],
                        ms(sunrise.plusDays(i.toLong())), ms(sunset.plusDays(i.toLong())), 5.0)
                },
                lat = 38.72, lon = -9.14, updated = ms(now), zone = now.zone.id,
            ),
            calendar = listOf(
                CalEvent(1, "Design review", ms(hour.plusHours(1)), ms(hour.plusHours(2)), false, "Studio B", 0xFF4F7CFF.toInt()),
                CalEvent(2, "Lunch with Mira", ms(hour.plusHours(3).plusMinutes(30)), ms(hour.plusHours(4).plusMinutes(30)), false, "Café Janis", 0xFFE4572E.toInt()),
                CalEvent(3, "Climbing", ms(hour.plusHours(8)), ms(hour.plusHours(10)), false, "", 0xFF2E9E6B.toInt()),
                CalEvent(4, "Ana's birthday", ms(mid.plusDays(1)), ms(mid.plusDays(2)), true, "", 0xFFB14FD8.toInt()),
                CalEvent(5, "Train to Porto", ms(mid.plusDays(1).plusHours(9)), ms(mid.plusDays(1).plusHours(12)), false, "Santa Apolónia", 0xFF4F7CFF.toInt()),
                CalEvent(6, "Dentist", ms(mid.plusDays(3).plusHours(15)), ms(mid.plusDays(3).plusHours(16)), false, "", 0xFFE4572E.toInt()),
                CalEvent(7, "Band practice", ms(mid.plusDays(4).plusHours(19)), ms(mid.plusDays(4).plusHours(21)), false, "Garage", 0xFF2E9E6B.toInt()),
            ),
            steps = StepsInfo(6842, 8000, listOf(5210, 8420, 7610, 9874, 4020, 11230, 6842), List(24) { if (it in 7..now.hour.coerceAtLeast(9)) listOf(120, 640, 980, 210, 330, 760, 540)[it % 7] else 0 }),
            media = MediaInfo("Midnight Ferry", "The Slow Parade", "Harbour Lights", art(), 0xFFE8674A.toInt(), true, 84_000, 217_000, "Music", ""),
            device = DeviceInfo(5_400_000_000, 8_000_000_000, 84_000_000_000, 128_000_000_000, 183_600_000, "Home Wi-Fi", "wifi", "Nord", "12", false, "normal", 62, 45),
            screenTime = ScreenTimeInfo(194, listOf(221, 178, 246, 190, 312, 265, 194), listOf(
                AppUse("Browser", "a", 62, null), AppUse("Messages", "b", 41, null), AppUse("Music", "c", 33, null), AppUse("Maps", "d", 18, null)), 47),
            tasks = listOf(Task("1", "Book train tickets"), Task("2", "Send Mira the sketches"), Task("3", "Water the fern", true), Task("4", "Fix the kitchen tap"),
                Task("5", "Call the bank"), Task("6", "Return library books", true), Task("7", "Plan Saturday dinner")),
        )
    }

    private var cached: Bitmap? = null

    /** A drawn album cover, so previews never depend on real artwork. */
    fun art(): Bitmap = cached ?: Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 480f, intArrayOf(0xFF1D1B4B.toInt(), 0xFF8C3B6B.toInt(), 0xFFF08A5D.toInt(), 0xFFF9D28B.toInt()), floatArrayOf(0f, 0.45f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 480f, 480f, p)
        p.shader = RadialGradient(240f, 300f, 110f, intArrayOf(0xFFFFF0C9.toInt(), 0xFFFFC27A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawCircle(240f, 300f, 92f, p)
        p.shader = null
        for (i in 0..7) {
            p.color = 0xFF1D1B4B.toInt() and 0xFFFFFF or ((60 + i * 24) shl 24)
            c.drawRect(0f, 318f + i * 22f, 480f, 318f + i * 22f + 5f + i * 2.4f, p)
        }
        cached = b
    }
}

/** The same data flagged as real, so tests exercise the native "live" path. */
fun SampleData.live(d: Snapshot) = Snapshot(d.now, d.use24h, d.weekStart, d.battery, d.weather, d.calendar, d.steps, d.media, d.device, d.screenTime, d.tasks, d.apps, sample = false)
