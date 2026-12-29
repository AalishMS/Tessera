package com.aalish.tessera.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aalish.tessera.core.data.Store
import com.aalish.tessera.core.model.Category
import com.aalish.tessera.core.model.Looks
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.core.model.wearing
import com.aalish.tessera.widgets.Registry

/** Ink for text that sits straight on the wallpaper, like a launcher label. */
@Composable
fun wallInk(): Color = if (LocalWorld.current.ambient.wallpaperIsLight) Color(0xFF16171B) else Color.White

@Composable
fun wallText(style: TextStyle): TextStyle =
    if (LocalWorld.current.ambient.wallpaperIsLight) style else style.copy(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1.5f), 10f))

/** Keeps wallpaper text readable at the screen edges without hiding the picture. */
@Composable
fun Scrims() {
    val c = if (LocalWorld.current.ambient.wallpaperIsLight) Color.White else Color.Black
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.copy(alpha = 0.16f)))
        Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.verticalGradient(listOf(c.copy(alpha = 0.5f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(170.dp).background(Brush.verticalGradient(listOf(Color.Transparent, c.copy(alpha = 0.5f)))))
    }
}

/** How a widget is hung in the mosaic: half or full width, and how tall. */
fun hang(spec: WidgetSpec, half: Dp, full: Dp): Triple<Boolean, Dp, Dp> {
    val wide = spec.cols > 2
    val w = if (wide) full else half
    val h = when { spec.rows <= 1 -> 84.dp; spec.rows == 2 -> half; else -> if (wide) half * 1.55f else half * 1.5f }
    return Triple(wide, w, h)
}

private class Tile(val spec: WidgetSpec, val style: String, val label: String)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.Gallery(scope: AnimatedVisibilityScope, grid: LazyStaggeredGridState, onOpen: (WidgetConfig) -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    var cat by rememberSaveable { mutableStateOf<Category?>(null) }
    var house by remember { mutableStateOf(store.house) }
    val looks = remember(LocalWorld.current.version) { Looks.builtIn.map { it.name to it.config } + store.looks.map { it.name to it.config } }
    val tiles = remember(cat) {
        if (cat == null) Registry.all.map { Tile(it, it.styles.first().id, it.name) }
        else Registry.all.filter { it.category == cat }.flatMap { sp -> sp.styles.map { Tile(sp, it.id, if (sp.styles.size == 1) sp.name else "${sp.name}, ${it.label.lowercase()}") } }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 14.dp
        val side = 18.dp
        val full = maxWidth - side * 2
        val half = (full - gap) / 2
        LazyVerticalStaggeredGrid(
            StaggeredGridCells.Fixed(2), Modifier.fillMaxSize().fadeUnderStatusBar(), grid,
            contentPadding = PaddingValues(start = side, end = side, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 14.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 110.dp),
            verticalItemSpacing = 16.dp, horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Column {
                    Text("Tessera", style = wallText(MaterialTheme.typography.displaySmall), color = wallInk())
                    Text("Pick a look, then a widget.", style = wallText(MaterialTheme.typography.bodyLarge), color = wallInk().copy(alpha = 0.86f))
                }
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                LazyRow(Modifier.bleed(side), contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(looks) { (name, cfg) ->
                        val on = (house ?: Looks.builtIn[0].config) == cfg
                        LookTile(name, cfg, on) { house = if (cfg == Looks.builtIn[0].config) null else cfg; store.house = house }
                    }
                }
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                Row(Modifier.bleed(side).horizontalScroll(rememberScrollState()).padding(horizontal = side), Arrangement.spacedBy(8.dp)) {
                    Chip("All", cat == null) { cat = null }
                    Category.entries.filter { c -> Registry.all.any { it.category == c } }.forEach { c -> Chip(c.label, cat == c) { cat = c } }
                }
            }
            items(tiles, key = { it.spec.id + "/" + it.style }, span = { if (it.spec.cols > 2) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }) { t ->
                val (_, w, h) = hang(t.spec, half, full)
                val cfg = remember(house, t) { t.spec.newConfig(t.style).let { b -> house?.let { b.wearing(it) } ?: b } }
                Column(Modifier.animateItem().press("Customize ${t.label}") { onOpen(cfg) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    // The caption below names it; the face would only repeat that to a screen reader.
                    Box(Modifier.clearAndSetSemantics {}) {
                        Face(cfg, w, h, Modifier.sharedElement(rememberSharedContentState("face/${t.spec.id}/${t.style}"), scope))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(t.label, style = wallText(MaterialTheme.typography.labelLarge), color = wallInk(), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Scrolled content dissolves before it reaches the clock and battery. */
@Composable
fun Modifier.fadeUnderStatusBar(): Modifier {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val e = (top + 14.dp).toPx()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.12f), 1f to Color.Black, startY = 0f, endY = e), size = androidx.compose.ui.geometry.Size(size.width, e), blendMode = BlendMode.DstIn)
    }
}

/** Lets a horizontal strip run to the screen edges inside a padded column. */
fun Modifier.bleed(by: Dp): Modifier = this.layout { m, c ->
    val p = by.roundToPx()
    val pl = m.measure(c.copy(maxWidth = c.maxWidth + p * 2, minWidth = 0))
    layout(c.maxWidth, pl.height) { pl.place(-p, 0) }
}

/** A swatch of cloth: the look's own panel, colours and lettering, painted by the widget engine. */
@Composable
fun LookTile(name: String, cfg: WidgetConfig, on: Boolean, onWall: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.press("Use $name", onClick = onClick).width(74.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val ring = if (onWall) wallInk() else MaterialTheme.colorScheme.primary
        Box(Modifier.size(74.dp).then(if (on) Modifier.border(2.5.dp, ring, RoundedCornerShape(26.dp)) else Modifier).padding(5.dp), Alignment.Center) { PanelSwatch(cfg, Modifier.fillMaxSize(), "24") }
        Spacer(Modifier.height(5.dp))
        Text(name, style = if (onWall) wallText(MaterialTheme.typography.labelMedium) else MaterialTheme.typography.labelMedium, color = if (onWall) wallInk() else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
    }
}

@Composable
fun NavPill(at: Int, onGo: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.shadow(14.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.5f), ambientColor = Color.Black.copy(alpha = 0.3f)).background(c.surface).padding(6.dp), Arrangement.spacedBy(4.dp)) {
        listOf(Triple("widgets", "Widgets", 0), Triple("home", "Placed", 1), Triple("tune", "Setup", 2)).forEach { (ic, label, i) ->
            val on = at == i
            Row(Modifier.press(role = androidx.compose.ui.semantics.Role.Tab) { onGo(i) }.clip(CircleShape).background(if (on) c.primary else Color.Transparent).height(48.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Sym(ic, 22.dp, if (on) c.onPrimary else c.onSurfaceVariant, on)
                Spacer(Modifier.width(7.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurfaceVariant)
            }
        }
    }
}
