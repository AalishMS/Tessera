package com.aalish.tessera.core.provider

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.aalish.tessera.core.data.AppEntry
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.ui.MainActivity

/** The app that a tap on the weather opens. The forecast on the widgets never comes from it. */
object WeatherApp {
    /** Value of [Store.weatherApp] for Tessera's own page. */
    const val OWN = "tessera"

    /** Weather apps that come with phones. Each name was seen on a phone or in its store listing; do not add guesses. */
    private val KNOWN = listOf(
        "net.oneplus.weather", "com.google.android.apps.weather", "com.miui.weather2", "com.coloros.weather2", "com.asus.weathertime", "com.nothing.weather",
    )
    private val WORDS = listOf("weather", "forecast", "meteo", "météo", "wetter", "tiempo", "clima")

    /** What a tap opens: the user's choice while it is installed, or else the phone's own weather app. Null when only the user can tell. */
    fun intent(ctx: Context): Intent? {
        val chosen = Store.get(ctx).weatherApp
        if (chosen == OWN) return MainActivity.page(ctx, "weather")
        return launch(ctx, chosen) ?: asked(ctx) ?: KNOWN.firstNotNullOfOrNull { launch(ctx, it) }
    }

    /** The answer of the phone itself, which knows its weather app since Android 13. */
    private fun asked(ctx: Context): Intent? {
        if (Build.VERSION.SDK_INT < 33) return null
        val pm = ctx.packageManager
        val main = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_WEATHER)
        // The part of it that Android goes by when it looks for the app.
        val which = main.selector ?: main
        val pkg = runCatching {
            // With several weather apps and no favourite the answer is the system's own chooser, which is not among them.
            val all = pm.queryIntentActivities(which, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
            pm.resolveActivity(which, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it in all }
        }.getOrNull() ?: return null
        // Some have no icon of their own in the app list, but still open this way.
        return launch(ctx, pkg) ?: main
    }

    private fun launch(ctx: Context, pkg: String): Intent? = if (pkg.isEmpty()) null else ctx.packageManager.getLaunchIntentForPackage(pkg)

    fun installed(ctx: Context, pkg: String) = launch(ctx, pkg) != null

    /** Name of the app that [i] opens. */
    fun name(ctx: Context, i: Intent): String? = ctx.packageManager.let { pm -> pm.resolveActivity(i, 0)?.activityInfo?.applicationInfo?.let { pm.getApplicationLabel(it).toString() } }

    /** Tells which apps look like weather apps, to list them before the others. */
    fun likely(ctx: Context): (AppEntry) -> Boolean {
        val say = Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_WEATHER")
        val known = KNOWN + ctx.packageManager.queryIntentActivities(say, 0).map { it.activityInfo.packageName }
        return { a -> a.pkg in known || WORDS.any { a.pkg.contains(it, true) || a.label.contains(it, true) } }
    }
}
