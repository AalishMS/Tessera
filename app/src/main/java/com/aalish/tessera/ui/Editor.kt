package com.aalish.tessera.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aalish.tessera.core.color.Palette
import com.aalish.tessera.core.color.toOklch
import com.aalish.tessera.core.color.toneColor
import com.aalish.tessera.core.data.SavedLook
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.model.Backdrop
import com.aalish.tessera.core.model.ColorSource
import com.aalish.tessera.core.model.Grain
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.PaletteStyle
import com.aalish.tessera.core.model.PanelMode
import com.aalish.tessera.core.model.PanelShape
import com.aalish.tessera.core.model.ThemeMode
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.widgets.Registry
import kotlin.math.min
import kotlin.math.roundToInt

/** The launcher's grid, close enough to preview honest proportions. */
class HomeGrid(val cols: Int, val cellW: Float, val cellH: Float, private val gapW: Float, private val gapH: Float) {
    fun w(c: Int) = c * cellW - gapW
    fun h(r: Int) = r * cellH - gapH
    fun colsOf(w: Float) = ((w + gapW) / cellW).roundToInt().coerceIn(1, cols)
    fun rowsOf(h: Float) = ((h + gapH) / cellH).roundToInt().coerceIn(1, 6)
}

@Composable
fun rememberHomeGrid(): HomeGrid {
    val sw = LocalConfiguration.current.screenWidthDp
    // The full screen including the bars, which is what launchers divide up.
    val ctx = LocalContext.current
    val sh = remember(sw) { ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds.let { maxOf(it.height(), it.width()) } / ctx.resources.displayMetrics.density }
    return remember(sw, sh) {
        val five = android.os.Build.MANUFACTURER.lowercase() in setOf("oneplus", "oppo", "realme")
        if (five) HomeGrid(5, (sw - 24) / 5f, sh * 0.1517f, 16f, 16f) else HomeGrid(4, (sw - 24) / 4f, 108f, 12f, 14f)
    }
}

private val TABS = listOf("Style", "Color", "Background", "Text", "Options")

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.Editor(
    scope: AnimatedVisibilityScope,
    start: WidgetConfig,
    /** Null while designing a widget that is not placed yet. */
    widgetId: Int?,
    startSize: Pair<Float, Float>?,
    onClose: () -> Unit,
    onCommit: (WidgetConfig) -> Unit,
    onApplyToAll: (WidgetConfig) -> Unit,
    onAccess: (Access) -> Unit,
    onPlace: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val world = LocalWorld.current
    val spec = Registry.get(start.kind)
    val grid = rememberHomeGrid()
    var cfg by remember { mutableStateOf(start) }
    var cols by remember { mutableIntStateOf(startSize?.let { grid.colsOf(it.first) } ?: min(spec.cols, grid.cols)) }
    var rows by remember { mutableIntStateOf(startSize?.let { grid.rowsOf(it.second) } ?: spec.rows) }
    var exact by remember { mutableStateOf(startSize) }
    // Choosing the picture is what a photo widget is for, and a placed note was opened to write in it.
    var tab by remember { mutableIntStateOf(if (spec.options.any { it is OptionSpec.Photos || (widgetId != null && it is OptionSpec.Text && it.lines > 1) }) TABS.lastIndex else 0) }
    val state = remember(world.version) { widgetId?.let { store.state(it) } }
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxSize().imePadding()) {
        // ---- stage: the widget on the real wallpaper, at its real size
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            RoundButton("arrow_back", "Back", onClick = onClose)
            Text(spec.name, style = wallText(MaterialTheme.typography.titleLarge), color = wallInk())
            Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).height(46.dp).padding(horizontal = 16.dp), Alignment.Center) {
                Text("$cols × $rows", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 26.dp), Alignment.Center) {
            val w = exact?.first ?: grid.w(cols)
            val h = exact?.second ?: grid.h(rows)
            val zoom = min(1f, min(maxWidth.value / w, (maxHeight.value - 30) / h))
            Stage(cfg, w, h, zoom, state, grid, cols, rows, Modifier.sharedElement(rememberSharedContentState(if (widgetId == null) "face/${start.kind}/${start.style}" else "placed/$widgetId"), scope)) { c, r ->
                exact = null; cols = c; rows = r
            }
        }

        // ---- controls
        val c = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.565f).clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(c.surface)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(0.dp)) {
                TABS.forEachIndexed { i, t ->
                    val on = tab == i
                    Box(Modifier.press(role = androidx.compose.ui.semantics.Role.Tab) { tab = i }.clip(CircleShape).background(if (on) c.secondaryContainer else Color.Transparent).height(40.dp).padding(horizontal = 12.5.dp), Alignment.Center) {
                        Text(t, style = MaterialTheme.typography.titleSmall, color = if (on) c.onSecondaryContainer else c.onSurfaceVariant)
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize().verticalScroll(remember(tab) { androidx.compose.foundation.ScrollState(0) }).padding(horizontal = 20.dp).padding(bottom = 18.dp)) {
                    val miss = remember(world.version) { Access.missing(ctx, spec.needs) }
                    if (miss != null) Notice(miss.icon, "Turn on ${miss.title.lowercase()} to replace the sample data.", "Allow") { onAccess(miss) }
                    else if (remember(world.version) { Access.needsPlace(ctx, spec.needs) }) Notice("location_on", "Choose a place to replace the sample weather.", "Choose", onPlace)
                    when (tab) {
                        0 -> StyleTab(cfg, state, { cfg = it }) {
                            Heading("Save this look")
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PillButton("Keep it", "bookmark", Modifier.weight(1f), quiet = true) {
                                    val n = store.looks.size + 1
                                    store.looks = store.looks + SavedLook("l${System.currentTimeMillis()}", "Mine $n", cfg.copy(kind = "", style = "", options = emptyMap(), tap = "", scale = 1f))
                                    android.widget.Toast.makeText(ctx, "Saved as Mine $n", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                PillButton("Use everywhere", "format_paint", Modifier.weight(1f), quiet = true) { onApplyToAll(cfg) }
                            }
                        }
                        1 -> ColorTab(cfg) { cfg = it }
                        2 -> BackgroundTab(cfg) { cfg = it }
                        3 -> TextTab(cfg) { cfg = it }
                        else -> OptionsTab(cfg, spec) { cfg = it }
                    }
                }
                Box(Modifier.fillMaxWidth().height(12.dp).background(Brush.verticalGradient(listOf(c.surface, c.surface.copy(alpha = 0f)))))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(c.surface.copy(alpha = 0f), c.surface))))
            }
            Row(Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
                PillButton(if (widgetId == null) "Add to home screen" else "Save", if (widgetId == null) "add" else "check", Modifier.fillMaxWidth()) { onCommit(cfg) }
            }
        }
    }
}

@Composable
private fun Notice(icon: String, text: String, action: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tertiaryContainer).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Sym(icon, 22.dp, c.onTertiaryContainer, true)
        Text(text, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = c.onTertiaryContainer)
        Box(Modifier.press(onClick = onClick).clip(CircleShape).background(c.tertiary).padding(horizontal = 16.dp, vertical = 10.dp)) { Text(action, style = MaterialTheme.typography.labelLarge, color = c.onTertiary) }
    }
}

/** The widget with a corner you can pull. Snaps to launcher cells, with the grid showing while you drag. */
@Composable
private fun Stage(cfg: WidgetConfig, w: Float, h: Float, zoom: Float, state: Map<String, String>?, grid: HomeGrid, cols: Int, rows: Int, shared: Modifier, onResize: (Int, Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    var dragging by remember { mutableStateOf(false) }
    var heldZoom by remember { mutableFloatStateOf(zoom) }
    if (!dragging) heldZoom = zoom
    val z by animateFloatAsState(if (dragging) heldZoom.coerceAtMost(1f) else zoom, spring(dampingRatio = 0.85f, stiffness = 420f), label = "zoom")
    val aw by animateDpAsState((w * z).dp, spring(dampingRatio = 0.72f, stiffness = 520f), label = "w")
    val ah by animateDpAsState((h * z).dp, spring(dampingRatio = 0.72f, stiffness = 520f), label = "h")
    val ink = wallInk()
    // Plain arrays: the drag gesture outlives recompositions and must see current values.
    val colsNow = remember { IntArray(2) }
    val sizeAt = remember { IntArray(2) }
    colsNow[0] = cols; colsNow[1] = rows
    Box(contentAlignment = Alignment.TopStart) {
        Box(shared.size(aw, ah)) {
            Face(cfg, w.dp, h.dp, Modifier.requiredSize(aw, ah), state = state, seconds = true)
        }
        AnimatedVisibility(dragging, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(ink.copy(alpha = 0.85f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 12f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()))
                for (x in 1 until cols) for (y in 0..rows) drawCircle(ink, 1.8.dp.toPx(), Offset(size.width * x / cols, size.height * y / rows))
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).offset(18.dp, 18.dp).size(44.dp).semantics { contentDescription = "Drag to resize" }
                .pointerInput(grid) {
                    var ax = 0f; var ay = 0f
                    detectDragGestures(onDragStart = { dragging = true; ax = 0f; ay = 0f; sizeAt[0] = colsNow[0]; sizeAt[1] = colsNow[1] }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { ch, d ->
                        ch.consume()
                        // The widget is centred, so it grows both ways and the corner moves half as fast.
                        ax += d.x / density / heldZoom * 1.5f; ay += d.y / density / heldZoom * 1.5f
                        val nc = (sizeAt[0] + (ax / grid.cellW).roundToInt()).coerceIn(1, grid.cols)
                        val nr = (sizeAt[1] + (ay / grid.cellH).roundToInt()).coerceIn(1, 5)
                        if (nc != colsNow[0] || nr != colsNow[1]) { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); colsNow[0] = nc; colsNow[1] = nr; onResize(nc, nr) }
                    }
                }, Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) { Sym("open_in_full", 17.dp, MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

// ---- tabs ------------------------------------------------------------------------------------------------------

@Composable
private fun StyleTab(cfg: WidgetConfig, state: Map<String, String>?, onChange: (WidgetConfig) -> Unit, footer: @Composable ColumnScope.() -> Unit) {
    val spec = Registry.get(cfg.kind)
    val c = MaterialTheme.colorScheme
    val store = Store.get(LocalContext.current)
    val grid = rememberHomeGrid()
    Column {
        if (spec.styles.size > 1) {
            Heading("Face", end = "${spec.styles.size} to choose from")
            val w = grid.w(min(spec.cols, grid.cols)); val h = grid.h(spec.rows)
            val zoom = 104f / h * if (spec.rows == 1) 0.62f else 1f
            // Five empty frames say nothing about five styles, so those borrow the sample picture.
            val shown = if (spec.options.any { it is OptionSpec.Photos && cfg.opt(it.key).isBlank() }) null else state
            LazyRow(Modifier.bleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(spec.styles) { s ->
                    val on = s.id == cfg.style
                    Column(Modifier.press("Use ${s.label}") { onChange(cfg.copy(style = s.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(if (on) c.secondaryContainer else c.surfaceContainer).then(if (on) Modifier.border(2.5.dp, c.primary, RoundedCornerShape(24.dp)) else Modifier).padding(11.dp)) {
                            Face(cfg.copy(style = s.id), w.dp, h.dp, zoom = zoom, state = shown, ambient = LocalWorld.current.ambient.let { com.aalish.tessera.core.render.Ambient(it.seed, it.dark, !it.dark, it.seeds, it.systemSeed) })
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(s.label, style = MaterialTheme.typography.labelMedium, color = if (on) c.onSurface else c.onSurfaceVariant)
                    }
                }
            }
        }
        Heading("Look")
        LazyRow(Modifier.bleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Looks.builtIn.map { it.name to it.config } + store.looks.map { it.name to it.config }) { (n, l) ->
                LookTile(n, l, cfg.wearing(l) == cfg, onWall = false) { onChange(cfg.wearing(l)) }
            }
        }
        Heading("Drawn in")
        Segments(Grain.entries.map { it to it.label }, cfg.grain) { onChange(cfg.drawnIn(it)) }
        footer()
    }
}

/** Changes the grain and, unless the lettering was chosen on purpose, the font that goes with it. */
private fun WidgetConfig.drawnIn(g: Grain): WidgetConfig {
    val own = mapOf(Grain.Smooth to "flex", Grain.Dots to "dot", Grain.Pixels to "pixel")
    return if (font == own[grain]) copy(grain = g, font = own.getValue(g), weight = 0) else copy(grain = g)
}

@Composable
private fun ColorTab(cfg: WidgetConfig, onChange: (WidgetConfig) -> Unit) {
    val amb = LocalWorld.current.ambient
    val dark = amb.dark
    fun trio(seed: Int, st: PaletteStyle) = Palette(seed, st).let { p -> listOf(Color(p.a1[if (dark) 78 else 48]), Color(p.a2[if (dark) 62 else 72]), Color(p.a3[if (dark) 70 else 62])) }
    Heading("Take color from")
    Segments(listOf(ColorSource.Wallpaper to "Wallpaper", ColorSource.System to "Phone theme", ColorSource.Custom to "My pick"), cfg.colors) { onChange(cfg.copy(colors = it)) }
    when (cfg.colors) {
        ColorSource.Wallpaper -> {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                amb.seeds.forEachIndexed { i, s -> Swatch(trio(s, cfg.palette), cfg.slot == i || (i == 0 && cfg.slot >= amb.seeds.size), "Wallpaper color ${i + 1}") { onChange(cfg.copy(slot = i)) } }
            }
            Text("Changes by itself when you change your wallpaper.", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ColorSource.System -> Text("Follows the accent color set in your phone's personalization settings.", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ColorSource.Custom -> {
            val o = remember(cfg.seed) { cfg.seed.toOklch() }
            var hue by remember { mutableFloatStateOf(o.h.toFloat()) }
            var chroma by remember { mutableFloatStateOf(o.c.toFloat().coerceIn(0f, 0.22f)) }
            fun set(h: Float, ch: Float) { hue = h; chroma = ch; onChange(cfg.copy(seed = toneColor(h.toDouble(), ch.toDouble(), 58.0))) }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
                PRESETS.forEach { (n, v) -> Swatch(trio(v, cfg.palette), cfg.seed == v, n) { v.toOklch().let { hue = it.h.toFloat(); chroma = it.c.toFloat().coerceAtMost(0.22f) }; onChange(cfg.copy(seed = v)) } }
            }
            Heading("Hue")
            BigSlider(hue, 0f..360f, "Hue", track = remember { Brush.horizontalGradient((0..12).map { Color(toneColor(it * 30.0, 0.16, 66.0)) }) }, thumb = Color(toneColor(hue.toDouble(), 0.16, 60.0))) { set(it, chroma.coerceAtLeast(0.04f)) }
            Heading("Intensity")
            BigSlider(chroma, 0f..0.22f, "Intensity", track = Brush.horizontalGradient(listOf(Color(toneColor(hue.toDouble(), 0.0, 62.0)), Color(toneColor(hue.toDouble(), 0.22, 62.0)))), thumb = Color(cfg.seed)) { set(hue, it) }
            var hex by remember(cfg.seed) { mutableStateOf("%06X".format(cfg.seed and 0xFFFFFF)) }
            Heading("Hex code")
            Field(hex, "4F7CFF", icon = "colorize") { v -> hex = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6); if (hex.length == 6) onChange(cfg.copy(seed = (0xFF shl 24) or hex.toInt(16))) }
        }
    }
    Heading("Mix")
    val seed = when (cfg.colors) { ColorSource.Custom -> cfg.seed; ColorSource.System -> amb.systemSeed; else -> amb.seeds.getOrElse(cfg.slot) { amb.seed } }
    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
        PaletteStyle.entries.forEach { st ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Swatch(trio(seed, st), cfg.palette == st, st.label, 54.dp) { onChange(cfg.copy(palette = st)) }
                Text(st.label, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Heading("Pop color")
    Text("For the one thing that should stand out: today, a digit, the end of a bar.", Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    PopRow(cfg.pop) { onChange(cfg.copy(pop = it)) }
    Heading("Light or dark")
    Segments(ThemeMode.entries.map { it to it.label }, cfg.theme) { onChange(cfg.copy(theme = it)) }
    Heading("Text color")
    TintRow(cfg.textColor) { onChange(cfg.copy(textColor = it)) }
    if (cfg.backdrop != Backdrop.Clear && cfg.backdrop != Backdrop.Outline) {
        Heading("Background color")
        TintRow(cfg.backColor) { onChange(cfg.copy(backColor = it)) }
    }
}

val PRESETS = listOf("Blue" to 0xFF4F7CFF, "Teal" to 0xFF149C9C, "Green" to 0xFF3E9B4F, "Lime" to 0xFF9BB523, "Yellow" to 0xFFE3B21C, "Orange" to 0xFFE8752E, "Red" to 0xFFDD4B42, "Pink" to 0xFFE0588F, "Purple" to 0xFF9A5BE0, "Indigo" to 0xFF5B57D6, "Sand" to 0xFFB79A72, "Slate" to 0xFF6B7A90, "Gray" to 0xFF808080).map { it.first to it.second.toInt() }

private val POPS = listOf("Red" to WidgetConfig.POP_RED, "Orange" to 0xFFFF7A1A.toInt(), "Yellow" to 0xFFFFC91F.toInt(), "Green" to 0xFF35C75A.toInt(), "Mint" to 0xFF2FD3B5.toInt(), "Blue" to 0xFF3D8BFF.toInt(), "Purple" to 0xFF9B6BFF.toInt(), "Pink" to 0xFFFF5C9D.toInt())

@Composable
private fun PopRow(value: Int?, onChange: (Int?) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Chip("None", value == null) { onChange(null) }
        Chip("Wallpaper", value == WidgetConfig.POP_WALLPAPER) { onChange(WidgetConfig.POP_WALLPAPER) }
        Chip("Contrast", value == WidgetConfig.POP_CONTRAST) { onChange(WidgetConfig.POP_CONTRAST) }
        POPS.forEach { (n, v) -> Box(Modifier.clip(CircleShape).background(c.outlineVariant).padding(1.dp)) { Swatch(listOf(Color(v)), value == v, n, 38.dp) { onChange(v) } } }
    }
}

/** "Auto" plus fixed overrides. Also used for per-widget tint options. */
@Composable
fun TintRow(value: Int?, onChange: (Int?) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Chip("Auto", value == null) { onChange(null) }
        (listOf("White" to 0xFFFFFFFF.toInt(), "Black" to 0xFF000000.toInt()) + PRESETS).forEach { (n, v) ->
            Box(Modifier.clip(CircleShape).background(c.outlineVariant).padding(1.dp)) { Swatch(listOf(Color(v)), value == v, n, 38.dp) { onChange(v) } }
        }
    }
}

@Composable
private fun BackgroundTab(cfg: WidgetConfig, onChange: (WidgetConfig) -> Unit) {
    val c = MaterialTheme.colorScheme
    Heading("Material")
    Backdrop.entries.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
            row.forEach { b ->
                val on = cfg.backdrop == b
                Column(Modifier.weight(1f).press("Use ${b.label}") { onChange(cfg.copy(backdrop = b, opacity = if (b == Backdrop.Glass && cfg.opacity > 0.9f) 0.32f else if (cfg.backdrop == Backdrop.Glass && b != Backdrop.Glass && cfg.opacity < 0.5f) 1f else cfg.opacity)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val amb = LocalWorld.current.ambient
                    // A slice of "wallpaper" behind each sample shows what see-through really means.
                    val p = remember(amb) { Palette(amb.seed, PaletteStyle.Tonal) }
                    val bg = if (amb.wallpaperIsLight) listOf(Color(p.a1[86]), Color(p.a3[80])) else listOf(Color(p.a1[34]), Color(p.a3[26]))
                    Box(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(bg)).then(if (on) Modifier.border(3.dp, c.primary, RoundedCornerShape(20.dp)) else Modifier).padding(9.dp)) {
                        PanelSwatch(cfg.copy(backdrop = b, opacity = if (b == Backdrop.Glass) 0.32f else 1f, shape = PanelShape.Squircle, corner = 18f, backColor = null), Modifier.fillMaxSize(), "24")
                    }
                    Text(b.label, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelMedium, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
    if (cfg.backdrop != Backdrop.Clear && cfg.backdrop != Backdrop.Outline) {
        Heading("Opacity", Modifier, "${(cfg.opacity * 100).roundToInt()}%")
        BigSlider(cfg.opacity, 0f..1f, "Opacity", steps = 20) { onChange(cfg.copy(opacity = it)) }
    }
    if (cfg.backdrop != Backdrop.Clear || Registry.get(cfg.kind).panel == PanelMode.Own) {
        Heading("Shape", Modifier, cfg.shape.label)
        Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            PanelShape.entries.forEach { s ->
                val on = cfg.shape == s
                Box(Modifier.press(s.label) { onChange(cfg.copy(shape = s)) }.semantics { contentDescription = s.label }.size(58.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.secondaryContainer else c.surfaceContainer), Alignment.Center) {
                    val fg = if (on) c.primary else c.onSurfaceVariant
                    Canvas(Modifier.size(30.dp)) {
                        val r = android.graphics.RectF(0f, if (s == PanelShape.Pill) size.height * 0.22f else 0f, size.width, if (s == PanelShape.Pill) size.height * 0.78f else size.height)
                        drawPath(com.aalish.tessera.core.draw.Shapes.panel(r, s, size.width * 0.28f).asComposePath(), fg)
                    }
                }
            }
        }
        if (cfg.shape in setOf(PanelShape.Rounded, PanelShape.Squircle, PanelShape.Ticket, PanelShape.Arch)) {
            Heading("Corners", Modifier, "${cfg.corner.roundToInt()}")
            BigSlider(cfg.corner, 0f..72f, "Corners") { onChange(cfg.copy(corner = it.roundToInt().toFloat())) }
        }
    }
    Heading("Space around", Modifier, "${cfg.margin.roundToInt()}")
    BigSlider(cfg.margin, 0f..16f, "Space around", steps = 16) { onChange(cfg.copy(margin = it)) }
}

@Composable
private fun TextTab(cfg: WidgetConfig, onChange: (WidgetConfig) -> Unit) {
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    Heading("Typeface", Modifier, if (cfg.font == Fonts.SYSTEM) "Ticks without waking the app" else null)
    Fonts.all.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
            row.forEach { f ->
                val on = cfg.font == f.id
                val face = Fonts.face(f, if (cfg.weight != 0) cfg.weight else 500)
                val fam = remember(face.font) { if (face.font > 0) FontFamily(Font(face.font)) else FontFamily(Fonts.typeface(ctx, face.font)) }
                Column(Modifier.weight(1f).press("Use ${f.label}") { onChange(cfg.copy(font = f.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.primary else c.surfaceContainer), Alignment.Center) {
                        Text("24", style = MaterialTheme.typography.bodyLarge.copy(fontFamily = fam, fontSize = if (f.id == "wide") 21.sp else 27.sp, lineHeight = 30.sp, letterSpacing = f.tracking.em), color = if (on) c.onPrimary else c.onSurface, maxLines = 1)
                    }
                    Text(f.label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val faces = Fonts.family(cfg.font).faces
    if (faces.size > 1) {
        Heading("Weight")
        Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
            Chip("Auto", cfg.weight == 0) { onChange(cfg.copy(weight = 0)) }
            faces.forEach { f -> Chip(when { f.weight <= 300 -> "Light"; f.weight <= 500 -> "Regular"; f.weight <= 700 -> "Bold"; else -> "Black" }, cfg.weight == f.weight) { onChange(cfg.copy(weight = f.weight)) } }
        }
    }
    Heading("Content size", Modifier, "${(cfg.scale * 100).roundToInt()}%")
    BigSlider(cfg.scale, 0.7f..1.5f, "Content size", steps = 16) { onChange(cfg.copy(scale = it)) }
    Spacer(Modifier.height(8.dp))
    SwitchRow("Shadow on transparent widgets", cfg.textShadow, "Keeps white text readable on busy wallpapers.") { onChange(cfg.copy(textShadow = it)) }
}
