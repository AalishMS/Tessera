package com.aalish.tessera.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.core.provider.Pin
import com.aalish.tessera.core.provider.Updater
import com.aalish.tessera.core.work.Jobs
import kotlinx.coroutines.launch

sealed class Dest {
    data class Home(val tab: Int) : Dest()
    data class New(val cfg: WidgetConfig) : Dest()
    data class Edit(val id: Int, val cfg: WidgetConfig, val size: Pair<Float, Float>) : Dest()
    /** [ask] is new for every tap that has to ask which weather app to open, and 0 otherwise. */
    data class WeatherSetup(val ask: Long = 0) : Dest()
    data class Tasks(val add: Boolean) : Dest()
}

class MainActivity : ComponentActivity() {
    private var route by mutableStateOf<Pair<String, Int>?>(null)

    /** Opening the app always brings placed widgets back to life, e.g. after a force stop cut an update short. */
    override fun onStart() {
        super.onStart()
        Updater.launchUpdate(this)
        val app = applicationContext
        Updater.scope.launch { Store.get(app).sweepPhotos(app) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) route = read(intent)
        setContent { val w = rememberWorld(); TesseraTheme(w) { Root(route, onRouteTaken = { route = null }, startEdit = null, onFinishEdit = null) } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); route = read(intent) }
    private fun read(i: Intent?): Pair<String, Int>? = i?.getStringExtra("route")?.let { it to i.getIntExtra("widget", 0) }

    companion object {
        fun page(ctx: Context, route: String, widget: Int = 0): Intent = Intent(ctx, MainActivity::class.java).putExtra("route", route).putExtra("widget", widget)
    }
}

/** Opened by the launcher, or by tapping a widget, to edit one placed widget. */
class EditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val kind = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.let { p -> com.aalish.tessera.core.provider.PROVIDERS.entries.firstOrNull { it.value.java.name == p.className }?.key }
        if (kind == null) { finish(); return }
        Updater.adopt(this, id, kind)
        // Leaving without saving still keeps the widget, wearing its default look.
        setResult(RESULT_OK, result)
        val cfg = Store.get(this).config(id)!!
        val placed = Updater.placed(this).firstOrNull { it.id == id }
        val size = placed?.let { sizeOf(this, it) } ?: (270f to 200f)
        setContent { val w = rememberWorld(); TesseraTheme(w) { Root(null, {}, Dest.Edit(id, cfg, size)) { finish() } } }
    }

    companion object {
        fun edit(ctx: Context, id: Int): Intent = Intent(ctx, EditorActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Root(route: Pair<String, Int>?, onRouteTaken: () -> Unit, startEdit: Dest.Edit?, onFinishEdit: (() -> Unit)?) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val world = LocalWorld.current
    var dest by remember { mutableStateOf<Dest>(startEdit ?: Dest.Home(0)) }
    var back by remember { mutableStateOf<Dest>(Dest.Home(0)) }
    val grid = rememberLazyStaggeredGridState()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { store.touch(); Updater.launchUpdate(ctx) }
    fun grant(a: Access) {
        if (a.permission != null) ask.launch(a.permission)
        else a.screen?.let { s -> runCatching { ctx.startActivity(s(ctx)) }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } } }
    }
    fun leave() { if (dest is Dest.Edit && onFinishEdit != null) onFinishEdit() else dest = back }

    if (route != null) androidx.compose.runtime.LaunchedEffect(route) {
        val r = route.first
        dest = when {
            r == "weather" -> Dest.WeatherSetup()
            r == "weather/pick" -> Dest.WeatherSetup(System.nanoTime())
            r.startsWith("tasks") -> Dest.Tasks(r.endsWith("add"))
            r.startsWith("permissions/") -> { Access.all.firstOrNull { it.need?.name == r.substringAfter('/') }?.takeIf { !it.granted(ctx) }?.let(::grant); Dest.Home(2) }
            else -> Dest.Home(0)
        }
        back = Dest.Home(if (dest == Dest.Home(2)) 2 else 0)
        onRouteTaken()
    }

    StatusInk(solid = dest == Dest.Home(2) || dest is Dest.WeatherSetup || dest is Dest.Tasks)
    Box(Modifier.fillMaxSize()) {
        Scrims()
        SharedTransitionLayout {
            AnimatedContent(dest, transitionSpec = { fadeIn(tween(240, 60)) togetherWith fadeOut(tween(160)) }, label = "dest", contentKey = { it::class.simpleName + (it as? Dest.Home)?.tab }) { d ->
                when (d) {
                    is Dest.Home -> when (d.tab) {
                        0 -> Gallery(this, grid) { back = Dest.Home(0); dest = Dest.New(it) }
                        1 -> PlacedPage(this, { id, cfg -> back = Dest.Home(1); dest = Dest.Edit(id, cfg, Updater.placed(ctx).first { it.id == id }.let { sizeOf(ctx, it) }) }) { dest = Dest.Home(0) }
                        else -> SetupPage(::grant, { back = Dest.Home(2); dest = Dest.WeatherSetup() }, { back = Dest.Home(2); dest = Dest.Tasks(false) })
                    }
                    is Dest.New -> Editor(this, d.cfg, null, null, ::leave, { cfg ->
                        if (!Pin.request(ctx, cfg)) Toast.makeText(ctx, "Your launcher cannot add widgets from apps. Add Tessera from its widget list instead.", Toast.LENGTH_LONG).show()
                    }, { everywhere(ctx, world, it) }, ::grant) { back = dest; dest = Dest.WeatherSetup() }
                    is Dest.Edit -> Editor(this, d.cfg, d.id, d.size, ::leave, { cfg ->
                        store.setConfig(d.id, cfg); Updater.launchUpdate(ctx, listOf(d.id)); Jobs.ensure(ctx)
                        leave()
                    }, { everywhere(ctx, world, it) }, ::grant) { back = dest; dest = Dest.WeatherSetup() }
                    is Dest.WeatherSetup -> WeatherPage(d.ask, ::leave)
                    is Dest.Tasks -> TasksPage(d.add, ::leave)
                }
            }
        }
        AnimatedVisibility(dest is Dest.Home, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            NavPill((dest as? Dest.Home)?.tab ?: 0, { dest = Dest.Home(it) }, Modifier.navigationBarsPadding().padding(bottom = 14.dp))
        }
    }
    androidx.activity.compose.BackHandler(dest is Dest.Home && (dest as Dest.Home).tab != 0) { dest = Dest.Home(0) }
}

/** Dresses every placed widget, and all future ones, in the look of [cfg]. */
private fun everywhere(ctx: Context, world: World, cfg: WidgetConfig) {
    val store = Store.get(ctx)
    val look = cfg.copy(kind = "", style = "", options = emptyMap(), tap = "", scale = 1f)
    store.house = look
    val all = Updater.placed(ctx)
    all.forEach { store.setConfig(it.id, it.config.wearing(look)) }
    Updater.launchUpdate(ctx)
    world.version++
    Toast.makeText(ctx, if (all.isEmpty()) "New widgets will wear this look" else "All ${all.size} widgets now wear this look", Toast.LENGTH_SHORT).show()
}
