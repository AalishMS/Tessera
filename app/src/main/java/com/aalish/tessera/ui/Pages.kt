package com.aalish.tessera.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.aalish.tessera.core.data.Place
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.data.Weather
import com.aalish.tessera.core.model.Need
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.provider.Placed
import com.aalish.tessera.core.provider.Updater
import com.aalish.tessera.core.provider.WeatherApp
import com.aalish.tessera.core.render.RemoteRenderer
import com.aalish.tessera.core.render.SizeProbe
import com.aalish.tessera.core.work.Jobs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** Real size in dp of a placed widget, measured if possible. */
fun sizeOf(ctx: android.content.Context, p: Placed): Pair<Float, Float> {
    val claim = RemoteRenderer.sizesOf(ctx, p.config, AppWidgetManager.getInstance(ctx).getAppWidgetOptions(p.id)).first()
    val s = SizeProbe.known(ctx, claim)
    return s.width to s.height
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.PlacedPage(scope: AnimatedVisibilityScope, onEdit: (Int, WidgetConfig) -> Unit, onBrowse: () -> Unit) {
    val ctx = LocalContext.current
    val world = LocalWorld.current
    val store = remember { Store.get(ctx) }
    val placed = remember(world.version) { Updater.placed(ctx) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val max = maxWidth.value - 36
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(18.dp, 14.dp, 18.dp, 130.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                Text("On your home screen", style = wallText(MaterialTheme.typography.displaySmall), color = wallInk())
                if (placed.isNotEmpty()) Text("Tap one to change it.", style = wallText(MaterialTheme.typography.bodyLarge), color = wallInk().copy(alpha = 0.86f))
            }
            if (placed.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nothing here yet. Add a widget and it will show up on this page, ready to edit.", Modifier.padding(horizontal = 30.dp), style = wallText(MaterialTheme.typography.bodyLarge), color = wallInk(), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(22.dp)); PillButton("Browse widgets", "widgets", onClick = onBrowse)
                }
            }
            items(placed, key = { it.id }) { p ->
                val (w, h) = remember(world.version, p.id) { sizeOf(ctx, p) }
                val z = min(1f, max / w)
                Column(Modifier.animateItem().fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.press("Edit ${p.spec.name}") { onEdit(p.id, p.config) }) {
                        Face(p.config, w.dp, h.dp, Modifier.sharedElement(rememberSharedContentState("placed/${p.id}"), scope), state = remember(world.version) { store.state(p.id) }, zoom = z)
                    }
                    Text(p.spec.name, Modifier.padding(top = 7.dp), style = wallText(MaterialTheme.typography.labelLarge), color = wallInk())
                }
            }
        }
    }
}

@Composable
fun SheetPage(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    if (onBack != null) BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 12.dp else 22.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) { RoundButton("arrow_back", "Back", bg = c.background, onClick = onBack); Spacer(Modifier.width(4.dp)) }
            Text(title, style = if (onBack == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium, color = c.onBackground)
        }
        content()
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 6.dp), content = content)
}

@Composable
private fun AccessRow(a: Access, onGrant: (Access) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val ok = remember(LocalWorld.current.version) { a.granted(ctx) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (ok) c.primary else c.surfaceContainerHigh), Alignment.Center) { Sym(a.icon, 23.dp, if (ok) c.onPrimary else c.onSurfaceVariant, ok) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text(a.why, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        if (ok) Sym("check_circle", 24.dp, c.primary, true)
        else Box(Modifier.press("Allow ${a.title}") { onGrant(a) }.clip(CircleShape).background(c.primaryContainer).padding(horizontal = 16.dp, vertical = 10.dp)) { Text("Allow", style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer) }
    }
}

@Composable
fun SetupPage(onGrant: (Access) -> Unit, onWeather: () -> Unit, onTasks: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val store = remember { Store.get(ctx) }
    val v = LocalWorld.current.version
    val place = remember(v) { store.place }
    var goal by remember { mutableStateOf(store.stepGoal) }
    SheetPage("Setup") {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 130.dp)) {
            Heading("What widgets may show", Modifier.padding(horizontal = 8.dp))
            Group { Access.all.forEach { AccessRow(it, onGrant) } }
            Heading("Your things", Modifier.padding(horizontal = 8.dp))
            Group {
                LinkRow("partly_cloudy_day", "Weather", place?.let { it.name + if (store.fahrenheit) ", °F" else ", °C" } ?: "No place chosen yet", onWeather)
                LinkRow("checklist", "Tasks", remember(v) { store.tasks.count { !it.done } }.let { if (it == 0) "Nothing to do" else "$it to do" }, onTasks)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Daily step goal", style = MaterialTheme.typography.titleMedium); Text("%,d".format(goal), style = MaterialTheme.typography.titleMedium, color = c.primary) }
                    BigSlider(goal.toFloat(), 2000f..20000f, "Daily step goal", steps = 36) { goal = (it / 500).roundToInt() * 500; store.stepGoal = goal; Updater.launchUpdate(ctx) }
                }
            }
            Heading("Keeping up", Modifier.padding(horizontal = 8.dp))
            Group { Access.upkeep.forEach { AccessRow(it, onGrant) } }
            Text("Everything stays on this phone. The only thing sent out is a rounded location for the weather, to open-meteo.com.", Modifier.padding(horizontal = 24.dp, vertical = 22.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun LinkRow(icon: String, title: String, sub: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().press(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.surfaceContainerHigh), Alignment.Center) { Sym(icon, 23.dp, c.onSurface) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
        Sym("chevron_right", 24.dp, c.onSurfaceVariant)
    }
}

/** Where the weather is for, and what a tap on it opens. With [ask] set it starts by asking which app that should be. */
@Composable
fun WeatherPage(ask: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val store = remember { Store.get(ctx) }
    val run = rememberCoroutineScope()
    val v = LocalWorld.current.version
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Place>>(emptyList()) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var f by remember { mutableStateOf(store.fahrenheit) }
    fun choose(p: Place?) {
        if (p == null) { note = "Could not find your location. Check that location is on, or search for a city."; busy = false; return }
        store.place = p; q = ""; hits = emptyList(); note = null; busy = true
        run.launch {
            val r = Weather.refresh(ctx, force = true); busy = false
            if (r.isFailure) note = "Could not reach the weather service. It will try again by itself."
            Jobs.ensure(ctx); Updater.launchUpdate(ctx)
        }
    }
    val locate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { busy = true; run.launch { choose(Weather.here(ctx)) } } else note = "Location is off for Tessera. Search for a city instead." }
    LaunchedEffect(q) {
        if (q.trim().length < 2) { hits = emptyList(); return@LaunchedEffect }
        delay(280)
        runCatching { Weather.search(q) }.onSuccess { hits = it; note = if (it.isEmpty()) "No city called \"${q.trim()}\"." else null }.onFailure { if (it !is kotlinx.coroutines.CancellationException) note = "Search needs an internet connection." }
    }
    SheetPage("Weather", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()) {
            Field(q, "Search for a city", icon = "search", trailing = { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp) }) { q = it }
            Spacer(Modifier.height(10.dp))
            hits.forEach { p ->
                Row(Modifier.fillMaxWidth().press { choose(p) }.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { Sym("location_on", 22.dp, c.onSurfaceVariant); Spacer(Modifier.width(14.dp)); Text(p.name, style = MaterialTheme.typography.bodyLarge) }
            }
            if (hits.isEmpty()) {
                PillButton("Use my location", "my_location", Modifier.fillMaxWidth(), quiet = true) { if (Weather.hasLocation(ctx)) { busy = true; run.launch { choose(Weather.here(ctx)) } } else locate.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                // The time zone already names a likely city, which saves both typing and a permission.
                val guess = remember { java.util.TimeZone.getDefault().id.substringAfterLast('/').replace('_', ' ').replace("Katmandu", "Kathmandu").replace("Calcutta", "Kolkata") }
                if (store.place == null && !guess.contains("GMT") && !guess.contains("UTC")) {
                    Spacer(Modifier.height(10.dp))
                    PillButton("Use $guess", "location_on", Modifier.fillMaxWidth(), quiet = true) { busy = true; run.launch { runCatching { Weather.search(guess).firstOrNull() }.getOrNull().let { if (it != null) choose(it) else { busy = false; note = "Search needs an internet connection." } } } }
                }
                note?.let { Text(it, Modifier.padding(top = 12.dp, start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
                Heading("Units")
                Segments(listOf(false to "Celsius", true to "Fahrenheit"), f) { x -> f = x; store.fahrenheit = x; if (store.place != null) choose(store.place) }
                WeatherAppRow(ask)
                val place = remember(v) { store.place }
                if (place != null) {
                    Heading(place.name.substringBefore(","), end = if (place.auto) "Follows you" else null)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val w = maxWidth
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("weather" to 176.dp, "forecast" to 190.dp, "sun" to 150.dp).forEach { (k, h) -> com.aalish.tessera.widgets.Registry.find(k)?.let { Face(it.newConfig(), w, h) } }
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The app behind the weather widgets. */
@Composable
private fun WeatherAppRow(ask: Long) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val v = LocalWorld.current.version
    var picking by remember { mutableStateOf(false) }
    // Set while a tap on a widget is waiting for the answer.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(ask) { if (ask != 0L) { waiting = true; picking = true } }
    val chosen = remember(v) { store.weatherApp }
    val app = chosen.isNotEmpty() && chosen != WeatherApp.OWN
    val note = remember(v) {
        val name = WeatherApp.intent(ctx)?.let { WeatherApp.name(ctx, it) }
        when {
            chosen == WeatherApp.OWN -> "A tap on a weather widget opens this page."
            name == null -> "A tap on a weather widget asks which app to open."
            else -> "A tap on a weather widget opens $name."
        }.let { if (app && !WeatherApp.installed(ctx, chosen)) "The app you chose is no longer installed. $it" else it }
    }
    Heading("Weather app")
    Row(Modifier.bleed(18.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp)) {
        Chip("Automatic", chosen.isEmpty()) { store.weatherApp = "" }
        Chip("Choose an app", app) { picking = true }
        Chip("Tessera", chosen == WeatherApp.OWN) { store.weatherApp = WeatherApp.OWN }
    }
    Text(note, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (picking) AppPicker(emptyList(), 1, { picking = false; waiting = false }, "Which app shows your weather?", remember { WeatherApp.likely(ctx) }) { l ->
        picking = false
        store.weatherApp = l.first()
        if (waiting) { waiting = false; WeatherApp.intent(ctx)?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
    }
}

@Composable
fun TasksPage(focusNew: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val store = remember { Store.get(ctx) }
    val version = LocalWorld.current.version
    var list by remember(version) { mutableStateOf(store.tasks) }
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    if (focusNew) LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }
    fun save(l: List<com.aalish.tessera.core.data.Task>) { list = l; store.tasks = l; Updater.scope.launch { Updater.update(ctx) { Need.Tasks in it.spec.needs } } }
    fun add() { if (text.isNotBlank()) { store.addTask(text); text = ""; save(store.tasks) } }
    SheetPage("Tasks", onBack) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            Field(text, "Add a task", Modifier.focusRequester(focus), icon = "add", onDone = ::add, trailing = { if (text.isNotBlank()) RoundButton("arrow_upward", "Add task", size = 32.dp, bg = c.primary, fg = c.onPrimary, onClick = ::add) }) { text = it }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(18.dp, 12.dp, 18.dp, 40.dp)) {
            if (list.isEmpty()) item { Text("Nothing to do. Tasks you add here show up in the Tasks widget.", Modifier.padding(8.dp), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant) }
            items(list.filter { !it.done } + list.filter { it.done }, key = { it.id }) { t ->
                Row(Modifier.animateItem().fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(20.dp)).background(c.surface).press { save(list.map { if (it.id == t.id) it.copy(done = !it.done, doneAt = System.currentTimeMillis()) else it }) }.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (t.done) "check_circle" else "radio_button_unchecked", 25.dp, if (t.done) c.primary else c.outline, t.done)
                    Text(t.text, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (t.done) TextDecoration.LineThrough else null), color = if (t.done) c.onSurfaceVariant else c.onSurface)
                    RoundButton("delete", "Delete task", size = 42.dp, bg = c.surface, fg = c.onSurfaceVariant) { save(list.filter { it.id != t.id }) }
                }
            }
            if (list.any { it.done }) item { Box(Modifier.fillMaxWidth().padding(top = 12.dp), Alignment.Center) { PillButton("Clear finished", quiet = true) { save(list.filter { !it.done }) } } }
        }
    }
}
