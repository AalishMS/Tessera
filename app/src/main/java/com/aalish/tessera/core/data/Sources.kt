package com.aalish.tessera.core.data

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.provider.MediaListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.Locale
import kotlin.coroutines.resume

/** Builds the [Snapshot] for a set of widgets, touching only the sources they need. */
object Sources {
    suspend fun snapshot(ctx: Context, needs: Set<Need>, apps: Set<String> = emptySet()): Snapshot = withContext(Dispatchers.IO) {
        val store = Store.get(ctx)
        val now = ZonedDateTime.now()
        fun <T> safe(f: () -> T): T? = runCatching(f).getOrNull()
        Snapshot(
            now = now,
            use24h = DateFormat.is24HourFormat(ctx),
            weekStart = (Calendar.getInstance(Locale.getDefault()).firstDayOfWeek + 5) % 7 + 1,
            battery = if (Need.Battery in needs) safe { battery(ctx) } else null,
            weather = if (Need.Weather in needs) safe { store.weather?.trimmed(now.toInstant().toEpochMilli()) } else null,
            calendar = if (Need.Calendar in needs) safe { calendar(ctx) } else null,
            steps = if (Need.Steps in needs) Steps.read(ctx) else null,
            media = if (Need.Media in needs) safe { MediaListener.current(ctx) } else null,
            device = if (Need.Device in needs) device(ctx) else null,
            screenTime = if (Need.ScreenTime in needs) safe { screenTime(ctx) } else null,
            tasks = if (Need.Tasks in needs) store.tasks else emptyList(),
            apps = apps.mapNotNull { pkg -> safe { app(ctx, pkg) }?.let { pkg to it } }.toMap(),
            nextAlarm = if (Need.Alarm in needs) safe { ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime } else null,
        )
    }

    fun granted(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }

    fun battery(ctx: Context): BatteryInfo? {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val left = if (plugged && level < 100) ctx.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() else -1L
        return BatteryInfo(
            level = level, charging = plugged,
            tempC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f, volts = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f,
            health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Hot"; BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"; else -> "Fine"
            },
            minutesToFull = if (left > 0) (left / 60_000).toInt() else null,
            saver = ctx.getSystemService(PowerManager::class.java).isPowerSaveMode,
        )
    }

    private fun calendar(ctx: Context): List<CalEvent>? {
        if (!granted(ctx, Manifest.permission.READ_CALENDAR)) return null
        val zone = ZoneId.systemDefault()
        val first = LocalDate.now().withDayOfMonth(1).minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        val last = LocalDate.now().plusDays(45).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, first); ContentUris.appendId(it, last) }.build()
        val cols = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DISPLAY_COLOR)
        val out = ArrayList<CalEvent>()
        ctx.contentResolver.query(uri, cols, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < 300) {
                val allDay = c.getInt(4) == 1
                // All-day events are stored in UTC; move them to local midnight so they land on the right day.
                fun fix(ms: Long) = if (allDay) java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli() else ms
                out += CalEvent(c.getLong(0), c.getString(1)?.ifBlank { null } ?: "Untitled", fix(c.getLong(2)), fix(c.getLong(3)), allDay, c.getString(5).orEmpty(), c.getInt(6) or 0xFF000000.toInt())
            }
        }
        return out
    }

    private suspend fun device(ctx: Context): DeviceInfo {
        val mi = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val fs = StatFs(Environment.getDataDirectory().path)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val kind = when {
            caps == null -> "none"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
            else -> "wifi"
        }
        val am = ctx.getSystemService(AudioManager::class.java)
        // Marketing sizes count in thousands and include the system partition, so round up to the next real size.
        val gb = 1_000_000_000L
        val total = longArrayOf(16, 32, 64, 128, 256, 512, 1024).map { it * gb }.firstOrNull { it >= fs.totalBytes } ?: fs.totalBytes
        val ram = longArrayOf(2, 3, 4, 6, 8, 12, 16, 18, 24).map { it shl 30 }.firstOrNull { it >= mi.totalMem } ?: mi.totalMem
        return DeviceInfo(
            ramUsed = ram - mi.availMem, ramTotal = ram, storageUsed = total - fs.availableBytes, storageTotal = total,
            uptimeMs = SystemClock.elapsedRealtime(), network = when (kind) { "wifi" -> "Wi-Fi"; "cell" -> "Mobile data"; else -> "Offline" }, networkKind = kind,
            model = Build.MODEL, android = Build.VERSION.RELEASE, torch = torchOn(ctx),
            ringer = when (am.ringerMode) { AudioManager.RINGER_MODE_SILENT -> "silent"; AudioManager.RINGER_MODE_VIBRATE -> "vibrate"; else -> "normal" },
            brightness = (runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128) * 100 / 255).coerceIn(0, 100),
            volume = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
        )
    }

    /** Camera2 reports the torch only through a callback, which fires once on registration. */
    suspend fun torchOn(ctx: Context): Boolean = withTimeoutOrNull(400) {
        suspendCancellableCoroutine { k ->
            val cm = ctx.getSystemService(CameraManager::class.java)
            val main = torchCamera(cm)
            if (main == null) { k.resume(false); return@suspendCancellableCoroutine }
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(id: String, on: Boolean) { if (id == main && k.isActive) { cm.unregisterTorchCallback(this); k.resume(on) } }
                override fun onTorchModeUnavailable(id: String) { if (id == main && k.isActive) { cm.unregisterTorchCallback(this); k.resume(false) } }
            }
            k.invokeOnCancellation { cm.unregisterTorchCallback(cb) }
            cm.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
        }
    } ?: false

    fun torchCamera(cm: CameraManager): String? = runCatching {
        cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()

    private fun screenTime(ctx: Context): ScreenTimeInfo? {
        if (!hasUsageAccess(ctx)) return null
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val pm = ctx.packageManager
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val home = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.toSet()
        var unlocks = 0
        var top: Map<String, Long> = emptyMap()
        val week = (6 downTo 0).map { back ->
            val from = today.minusDays(back.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
            val to = if (back == 0) System.currentTimeMillis() else today.minusDays(back - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
            val per = HashMap<String, Long>()
            val open = HashMap<String, Long>()
            val ev = usm.queryEvents(from, to)
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                val pkg = e.packageName ?: continue
                val key = pkg + "/" + e.className
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> open[key] = e.timeStamp
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> open.remove(key)?.let { per.merge(pkg, e.timeStamp - it, Long::plus) }
                    UsageEvents.Event.KEYGUARD_HIDDEN -> if (back == 0) unlocks++
                }
            }
            open.forEach { (k, t) -> if (to - t < 3 * 3_600_000L) per.merge(k.substringBefore('/'), to - t, Long::plus) }
            per.keys.removeAll(home)
            if (back == 0) top = per
            (per.values.sum() / 60_000).toInt()
        }
        val apps = top.entries.sortedByDescending { it.value }.filter { it.value > 60_000 }.take(6).map { (pkg, ms) ->
            val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            AppUse(ai?.let { pm.getApplicationLabel(it).toString() } ?: pkg.substringAfterLast('.'), pkg, (ms / 60_000).toInt(), ai?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() })
        }
        return ScreenTimeInfo(week.last(), week, apps, unlocks)
    }

    fun app(ctx: Context, pkg: String): AppEntry? {
        val pm = ctx.packageManager
        val ai = pm.getApplicationInfo(pkg, 0)
        val icon = pm.getApplicationIcon(ai)
        val mono = if (Build.VERSION.SDK_INT >= 33) (icon as? AdaptiveIconDrawable)?.monochrome else null
        return AppEntry(pm.getApplicationLabel(ai).toString(), pkg, icon, mono)
    }

    /** The phone's own dialer, messages, browser, camera and so on, for a dock nobody has filled yet. */
    fun usualApps(ctx: Context): List<String> {
        val pm = ctx.packageManager
        fun main(cat: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat)
        return listOf(
            Intent(Intent.ACTION_DIAL), Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")), Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
            Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), main(Intent.CATEGORY_APP_GALLERY), main(Intent.CATEGORY_APP_MUSIC), main(Intent.CATEGORY_APP_CALENDAR), main(Intent.CATEGORY_APP_MAPS),
        ).mapNotNull { i -> runCatching { pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull() }
            .filter { it != "android" && pm.getLaunchIntentForPackage(it) != null }.distinct()
    }

    fun launchableApps(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm), null) }
            .sortedBy { it.label.lowercase() }
    }
}

/** Keeps a day-by-day ledger on top of the phone's since-boot step counter. */
object Steps {
    private val ser = MapSerializer(String.serializer(), Int.serializer())

    fun available(ctx: Context) = ctx.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    suspend fun read(ctx: Context): StepsInfo? {
        if (!Sources.granted(ctx, Manifest.permission.ACTIVITY_RECOGNITION)) return null
        val store = Store.get(ctx)
        counter(ctx)?.let { record(store, it) }
        val m = ledger(store)
        val today = LocalDate.now()
        return StepsInfo(m["$today"] ?: 0, store.stepGoal, (6 downTo 0).map { m["${today.minusDays(it.toLong())}"] ?: 0 }, List(24) { m["$today/$it"] ?: 0 })
    }

    private fun ledger(store: Store): Map<String, Int> = store.raw.getString("steps", null)?.let { runCatching { Json.decodeFromString(ser, it) }.getOrNull() } ?: emptyMap()

    @Synchronized private fun record(store: Store, count: Int) {
        val last = store.raw.getInt("stepsLast", -1)
        store.raw.edit().putInt("stepsLast", count).apply()
        // A lower count means the phone restarted; everything since boot is new.
        val add = if (last < 0) 0 else if (count >= last) count - last else count
        if (add == 0) return
        val today = LocalDate.now()
        val hour = ZonedDateTime.now().hour
        val m = ledger(store).filterKeys { it.length > 10 && it.startsWith("$today") || it.length == 10 && it >= "${today.minusDays(400)}" }.toMutableMap()
        m.merge("$today", add, Int::plus)
        m.merge("$today/$hour", add, Int::plus)
        store.raw.edit().putString("steps", Json.encodeToString(ser, m)).apply()
    }

    private suspend fun counter(ctx: Context): Int? = withTimeoutOrNull(1500) {
        suspendCancellableCoroutine { k ->
            val sm = ctx.getSystemService(SensorManager::class.java)
            val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (s == null) { k.resume(null); return@suspendCancellableCoroutine }
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { if (k.isActive) { sm.unregisterListener(this); k.resume(e.values[0].toInt()) } }
                override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            }
            k.invokeOnCancellation { sm.unregisterListener(l) }
            sm.registerListener(l, s, SensorManager.SENSOR_DELAY_FASTEST, Handler(Looper.getMainLooper()))
        }
    }
}

fun ComponentName.enabledListener(ctx: Context): Boolean =
    Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it) == this }
