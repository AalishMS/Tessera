package com.aalish.tessera.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Open-Meteo client: free, no key, no account. Only rounded coordinates leave the phone. */
object Weather {
    private const val STALE_MS = 25 * 60_000L

    private fun fetch(url: String): JsonObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 12_000
        try {
            if (c.responseCode != 200) error("Weather service answered ${c.responseCode}")
            return Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        } finally { c.disconnect() }
    }

    suspend fun search(q: String): List<Place> = withContext(Dispatchers.IO) {
        if (q.trim().length < 2) return@withContext emptyList()
        val lang = Locale.getDefault().language
        val r = fetch("https://geocoding-api.open-meteo.com/v1/search?count=8&language=$lang&name=" + URLEncoder.encode(q.trim(), "UTF-8"))
        (r["results"] as? JsonArray).orEmpty().map { it.jsonObject }.map { o ->
            fun s(k: String) = (o[k] as? JsonPrimitive)?.content
            val region = listOfNotNull(s("admin1").takeIf { it != s("name") }, s("country")).joinToString(", ")
            Place(s("name").orEmpty() + if (region.isBlank()) "" else ", $region", o["latitude"]!!.jsonPrimitive.content.toDouble(), o["longitude"]!!.jsonPrimitive.content.toDouble())
        }
    }

    fun hasLocation(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun here(ctx: Context): Place? = withContext(Dispatchers.IO) {
        if (!hasLocation(ctx)) return@withContext null
        val lm = ctx.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val last = lm.allProviders.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val fresh: Location? = if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000) last else provider?.let { pr ->
            withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine { k ->
                    val cs = CancellationSignal()
                    k.invokeOnCancellation { cs.cancel() }
                    runCatching { lm.getCurrentLocation(pr, cs, ctx.mainExecutor) { if (k.isActive) k.resume(it) } }.onFailure { if (k.isActive) k.resume(null) }
                }
            }
        }
        val loc = fresh ?: last ?: return@withContext null
        val lat = (loc.latitude * 100).roundToInt() / 100.0
        val lon = (loc.longitude * 100).roundToInt() / 100.0
        @Suppress("DEPRECATION")
        val name = runCatching { Geocoder(ctx).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea } }.getOrNull()
        Place(name ?: "Here", lat, lon, auto = true)
    }

    /** Refreshes the cache when it is old. Returns what to show, even if it could not refresh. */
    suspend fun refresh(ctx: Context, force: Boolean = false): Result<WeatherInfo?> = withContext(Dispatchers.IO) {
        val store = Store.get(ctx)
        val saved = store.place ?: return@withContext Result.success(null)
        val old = store.weather
        val fits = old != null && (old.unit == "F") == store.fahrenheit
        if (!force && old != null && fits && System.currentTimeMillis() - old.updated < STALE_MS) return@withContext Result.success(old)
        runCatching {
            val place = if (saved.auto) here(ctx)?.also { store.place = it } ?: saved else saved
            val w = load(place, store.fahrenheit)
            store.weather = w
            w
        }
    }

    private fun load(p: Place, f: Boolean): WeatherInfo {
        val unit = if (f) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else ""
        val at = String.format(Locale.US, "latitude=%.2f&longitude=%.2f", p.lat, p.lon)
        val r = fetch("https://api.open-meteo.com/v1/forecast?$at&timezone=auto&timeformat=unixtime&forecast_days=7" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day,wind_speed_10m,uv_index" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max$unit")
        val air = runCatching { fetch("https://air-quality-api.open-meteo.com/v1/air-quality?$at&current=us_aqi,pm2_5").getValue("current").jsonObject }.getOrNull()
        val cur = r.getValue("current").jsonObject
        val hr = r.getValue("hourly").jsonObject
        val dy = r.getValue("daily").jsonObject
        fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        fun JsonObject.list(k: String): List<Double> = getValue(k).jsonArray.map { (it as? JsonPrimitive)?.doubleOrNull ?: 0.0 }
        val zone = ZoneId.of(r.getValue("timezone").jsonPrimitive.content)
        val t = hr.list("time"); val temp = hr.list("temperature_2m"); val pr = hr.list("precipitation_probability"); val wc = hr.list("weather_code")
        val isDay = hr.list("is_day"); val wind = hr.list("wind_speed_10m"); val uv = hr.list("uv_index")
        val nowS = System.currentTimeMillis() / 1000
        val from = t.indexOfLast { it <= nowS }.coerceAtLeast(0)
        val hours = (from until minOf(t.size, from + 48)).map { HourPoint((t[it] * 1000).toLong(), temp[it], sky(wc[it].toInt()), pr[it].toInt(), isDay[it] > 0, wind[it], uv[it]) }
            .toMutableList().apply { if (isNotEmpty()) this[0] = this[0].copy(temp = cur.d("temperature_2m"), sky = sky(cur.d("weather_code").toInt())) }
        val dt = dy.list("time"); val hi = dy.list("temperature_2m_max"); val lo = dy.list("temperature_2m_min"); val dc = dy.list("weather_code")
        val sr = dy.list("sunrise"); val ss = dy.list("sunset"); val du = dy.list("uv_index_max"); val dp = dy.list("precipitation_probability_max")
        val days = dt.indices.map { DayPoint(Instant.ofEpochSecond(dt[it].toLong()).atZone(zone).toLocalDate().toString(), hi[it], lo[it], sky(dc[it].toInt()), dp[it].toInt(), (sr[it] * 1000).toLong(), (ss[it] * 1000).toLong(), du[it]) }
        return WeatherInfo(
            place = p.name.substringBefore(","), unit = if (f) "F" else "C", temp = cur.d("temperature_2m"), feels = cur.d("apparent_temperature"),
            humidity = cur.d("relative_humidity_2m").toInt(), wind = cur.d("wind_speed_10m"), windUnit = if (f) "mph" else "km/h", windDir = cur.d("wind_direction_10m").toInt(),
            pressure = cur.d("pressure_msl"), sky = sky(cur.d("weather_code").toInt()), day = cur.d("is_day") > 0, uv = hours.firstOrNull()?.uv ?: 0.0,
            aqi = (air?.get("us_aqi") as? JsonPrimitive)?.doubleOrNull?.toInt(), pm25 = (air?.get("pm2_5") as? JsonPrimitive)?.doubleOrNull,
            rainNow = cur.d("precipitation"), hours = hours, days = days, lat = p.lat, lon = p.lon, updated = System.currentTimeMillis(), zone = zone.id,
        )
    }

    /** WMO weather codes. */
    private fun sky(c: Int): Sky = when (c) {
        0 -> Sky.Clear; 1 -> Sky.MostlyClear; 2 -> Sky.PartlyCloudy; 3 -> Sky.Cloudy; 45, 48 -> Sky.Fog
        51, 53, 55 -> Sky.Drizzle; 56, 57, 66, 67 -> Sky.Sleet
        61, 63, 80, 81 -> Sky.Rain; 65, 82 -> Sky.HeavyRain
        71, 73, 75, 77, 85, 86 -> Sky.Snow; 95, 96, 99 -> Sky.Thunder
        else -> Sky.Cloudy
    }
}

/** Drops hours that have passed since the forecast was fetched, so a cached forecast still starts at "now". */
fun WeatherInfo.trimmed(nowMs: Long): WeatherInfo {
    val i = hours.indexOfLast { it.time <= nowMs }.coerceAtLeast(0)
    val today = Instant.ofEpochMilli(nowMs).atZone(ZoneId.of(zone)).toLocalDate().toString()
    val k = days.indexOfFirst { it.date >= today }.coerceAtLeast(0)
    if (i == 0 && k == 0) return this
    // Once an hour old, the forecast for this hour is a better guess than the old reading.
    val h = hours[i]
    return WeatherInfo(place, unit, if (i > 0) h.temp else temp, if (i > 0) h.temp + (feels - temp) else feels, humidity, wind, windUnit, windDir, pressure, if (i > 0) h.sky else sky, h.day, h.uv, aqi, pm25, rainNow,
        hours.drop(i), days.drop(k), lat, lon, updated, zone)
}
