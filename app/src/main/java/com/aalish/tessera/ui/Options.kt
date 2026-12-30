package com.aalish.tessera.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.aalish.tessera.core.data.AppEntry
import com.aalish.tessera.core.data.PhotoLibrary
import com.aalish.tessera.core.data.Sources
import com.aalish.tessera.core.model.OptionSpec
import com.aalish.tessera.core.model.WidgetConfig
import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.world.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun OptionsTab(cfg: WidgetConfig, spec: WidgetSpec, onChange: (WidgetConfig) -> Unit) {
    val c = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    if (spec.options.isNotEmpty()) Spacer(Modifier.height(4.dp))
    spec.options.forEach { o ->
        when (o) {
            is OptionSpec.Toggle -> SwitchRow(o.label, cfg.flag(o.key, o.default)) { onChange(cfg.with(o.key, if (it) "1" else "0")) }
            is OptionSpec.Choice -> {
                Heading(o.label)
                val v = cfg.opt(o.key, o.default)
                val short = o.choices.size <= 3 && o.choices.all { it.second.length <= 11 }
                if (short) Segments(o.choices, v) { onChange(cfg.with(o.key, it)) }
                else Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
                    o.choices.forEach { (k, l) -> if (k in com.aalish.tessera.core.draw.ICON_CODEPOINTS && o.key.contains("icon")) RoundButton(k, l, bg = if (v == k) c.primary else c.surfaceContainerHigh, fg = if (v == k) c.onPrimary else c.onSurface, fill = v == k) { onChange(cfg.with(o.key, k)) } else Chip(l, v == k) { onChange(cfg.with(o.key, k)) } }
                }
            }
            is OptionSpec.Text -> { Heading(o.label); Field(cfg.opt(o.key, o.default), o.hint.ifBlank { o.label }, lines = o.lines) { onChange(cfg.with(o.key, it)) } }
            is OptionSpec.Slider -> {
                val v = cfg.num(o.key, o.default)
                Heading(o.label, Modifier, "$v${if (o.unit.isBlank()) "" else " " + o.unit}")
                BigSlider(v.toFloat(), o.min.toFloat()..o.max.toFloat(), o.label, steps = (o.max - o.min).takeIf { it <= 60 } ?: 0) { onChange(cfg.with(o.key, "${it.roundToInt()}")) }
            }
            is OptionSpec.Date -> DateRow(o, cfg.opt(o.key, o.default)) { onChange(cfg.with(o.key, it)) }
            is OptionSpec.Zones -> ZoneRow(o, cfg.opt(o.key, o.default)) { onChange(cfg.with(o.key, it)) }
            is OptionSpec.Photos -> PhotoPicker(o, cfg.opt(o.key)) { onChange(cfg.with(o.key, it)) }
            is OptionSpec.Apps -> AppsRow(o, cfg.opt(o.key)) { onChange(cfg.with(o.key, it)) }
            is OptionSpec.Pick -> {
                val on = cfg.opt(o.key, o.default).split(',').filter { it.isNotBlank() }
                Heading(o.label, Modifier, "${on.size} of ${o.max}")
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    o.choices.forEach { (id, label, icon) ->
                        Chip(label, id in on, icon) { onChange(cfg.with(o.key, (if (id in on) on - id else (on + id).takeLast(o.max)).joinToString(","))) }
                    }
                }
            }
            is OptionSpec.Tint -> { Heading(o.label); TintRow(cfg.opt(o.key).removePrefix("#").toLongOrNull(16)?.toInt()?.let { it or 0xFF000000.toInt() }) { v -> onChange(cfg.with(o.key, v?.let { "#%06X".format(it and 0xFFFFFF) } ?: "")) } }
        }
    }
    Heading("When tapped")
    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
        Chip("Automatic", cfg.tap.isBlank()) { onChange(cfg.copy(tap = "")) }
        Chip("Edit widget", cfg.tap == "edit") { onChange(cfg.copy(tap = "edit")) }
        Chip("Open an app", cfg.tap.startsWith("app:")) { picking = true }
        Chip("Nothing", cfg.tap == "none") { onChange(cfg.copy(tap = "none")) }
    }
    if (cfg.tap.startsWith("app:")) {
        val ctx = LocalContext.current
        val name = remember(cfg.tap) { runCatching { Sources.app(ctx, cfg.tap.removePrefix("app:"))?.label }.getOrNull() ?: "an app that is no longer installed" }
        Text("Opens $name", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
    Spacer(Modifier.height(10.dp))
    SwitchRow("Motion", cfg.flag("motion", true), "Small looping animations, such as rain or sound bars.") { onChange(cfg.with("motion", if (it) "1" else "0")) }
    if (picking) AppPicker(emptyList(), 1, onDismiss = { picking = false }) { picking = false; it.firstOrNull()?.let { p -> onChange(cfg.copy(tap = "app:$p")) } }
}

/** One line that opens a picker. */
@Composable
private fun PickRow(icon: String, text: String, sub: String? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().press(onClick = onClick).clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Sym(icon, 22.dp, c.primary, true)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Sym("chevron_right", 22.dp, c.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(o: OptionSpec.Date, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val d = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
    Heading(o.label)
    PickRow("event", d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))) { open = true }
    if (open) {
        val st = rememberDatePickerState(d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1920..2120)
        DatePickerDialog({ open = false }, { TextButton({ open = false; st.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) } }) { Text("Set date") } }, dismissButton = { TextButton({ open = false }) { Text("Cancel") } }) { DatePicker(st) }
    }
}

private fun cityOf(zone: String) = zone.substringAfterLast('/').replace('_', ' ')

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoneRow(o: OptionSpec.Zones, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val list = value.split(',').filter { it.isNotBlank() }
    Heading(o.label, Modifier, "${list.size} of ${o.max}")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { z -> RemovableRow("public", cityOf(z)) { onChange((list - z).joinToString(",")) } }
        if (list.size < o.max) PickRow("add_location", "Add a city") { open = true }
    }
    if (open) {
        var q by remember { mutableStateOf("") }
        val all = remember { ZoneId.getAvailableZoneIds().filter { it.contains('/') && !it.startsWith("Etc") && !it.startsWith("SystemV") }.sortedBy { cityOf(it) } }
        PickerSheet("Add a city", { open = false }) {
            Field(q, "Search cities", Modifier.padding(horizontal = 20.dp), icon = "search") { q = it }
            LazyColumn(Modifier.padding(top = 8.dp)) {
                items(all.filter { q.isBlank() || cityOf(it).contains(q.trim(), true) || it.contains(q.trim(), true) }, key = { it }) { z ->
                    Row(Modifier.fillMaxWidth().press { onChange((list + z).distinct().joinToString(",")); open = false }.padding(horizontal = 24.dp, vertical = 13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(cityOf(z), style = MaterialTheme.typography.bodyLarge)
                        Text(z.substringBefore('/').replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovableRow(icon: String, text: String, onRemove: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceContainer).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Sym(icon, 21.dp, c.onSurfaceVariant)
        Text(text, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        RoundButton("close", "Remove $text", size = 38.dp, bg = c.surfaceContainer, fg = c.onSurfaceVariant, onClick = onRemove)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickerSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxHeight(0.88f)) {
            Text(title, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp), style = MaterialTheme.typography.headlineSmall)
            content()
        }
    }
}

// ---- photos ----------------------------------------------------------------------------------------------------

/** Copies a picked photo into the app at a sensible size, so it survives the original being moved or deleted. */
private fun importPhoto(ctx: Context, uri: Uri): String? = runCatching {
    val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = 1600f / maxOf(info.size.width, info.size.height)
        if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    }
    val f = File(File(ctx.filesDir, "photos").apply { mkdirs() }, UUID.randomUUID().toString() + ".jpg")
    f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    f.absolutePath
}.getOrNull()

/** A photo or built-in picture cut square around its subject. Decoded small and off the main thread. */
@Composable
private fun PhotoThumb(ref: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, ref) { value = withContext(Dispatchers.IO) { PhotoStore.load(ctx, ref, 320)?.asImageBitmap() } }
    val b = img
    if (b == null) { Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)); return }
    val at = remember(b) {
        val n = minOf(b.width, b.height).toFloat()
        val r = PhotoLibrary.place(PhotoLibrary.find(ref), b.width, b.height, android.graphics.RectF(0f, 0f, n, n))
        fun bias(start: Float, spare: Float) = if (spare < 1f) 0f else -start / spare * 2 - 1
        BiasAlignment(bias(r.left, r.width() - n), bias(r.top, r.height() - n))
    }
    Image(b, null, modifier, alignment = at, contentScale = ContentScale.Crop)
}

/** Chosen pictures on top, then the phone's own photos, then the built-in collection. */
@Composable
private fun PhotoPicker(o: OptionSpec.Photos, value: String, onChange: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val list = value.split('|').filter { it.isNotBlank() }
    // Importing takes a moment, and the choice may have changed by the time it is done.
    val now by rememberUpdatedState(list)
    val change by rememberUpdatedState(onChange)
    fun set(l: List<String>) = change(l.distinct().takeLast(o.max).joinToString("|"))
    fun add(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val n = withContext(Dispatchers.IO) { uris.mapNotNull { importPhoto(ctx, it) } }
            if (n.isEmpty()) android.widget.Toast.makeText(ctx, "That picture could not be opened", android.widget.Toast.LENGTH_SHORT).show() else set(now + n)
        }
    }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, o.max))) { add(it) }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { add(listOfNotNull(it)) }

    Heading(o.label, Modifier, if (o.max > 1) "${list.size} of ${o.max}" else null)
    if (list.isNotEmpty()) Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
        list.forEach { p ->
            Box(Modifier.size(84.dp)) {
                PhotoThumb(p, Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)))
                RoundButton("close", "Remove ${PhotoLibrary.find(p)?.title ?: "photo"}", Modifier.align(Alignment.TopEnd).padding(5.dp), 28.dp) { set(list - p) }
            }
        }
    }
    val shown = list.lastOrNull { PhotoLibrary.find(it) != null }?.let { PhotoLibrary.find(it) }
    val note = when {
        list.isEmpty() -> "Shows ${PhotoLibrary.default.title} by ${PhotoLibrary.default.author} until you choose"
        shown != null -> "${shown.title} by ${shown.author}"
        else -> null
    }
    if (note != null) Text(note, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    PillButton("From your phone", "add_photo_alternate", Modifier.fillMaxWidth(), quiet = true) {
        val r = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (o.max > 1) many.launch(r) else single.launch(r)
    }

    Heading("Collection")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PhotoLibrary.all.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { p ->
                    val at = list.indexOf(p.ref)
                    val on = at >= 0
                    Box(Modifier.weight(1f).aspectRatio(1f).press(if (on) "Remove" else "Choose", Role.Checkbox) { set(if (on) list - p.ref else if (o.max == 1) listOf(p.ref) else list + p.ref) }
                        .semantics { contentDescription = "${p.title} by ${p.author}"; selected = on }) {
                        PhotoThumb(p.ref, Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).then(if (on) Modifier.border(3.dp, c.primary, RoundedCornerShape(20.dp)) else Modifier))
                        if (on) Row(Modifier.align(Alignment.TopEnd).padding(8.dp).height(26.dp).clip(CircleShape).background(c.primary).padding(horizontal = if (o.max > 1) 7.dp else 5.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
                            Sym("check", 16.dp, c.onPrimary)
                            if (o.max > 1) Text("${at + 1}", style = MaterialTheme.typography.labelMedium, color = c.onPrimary)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---- apps ------------------------------------------------------------------------------------------------------

@Composable
fun AppIcon(e: AppEntry, size: Dp) {
    val b = remember(e.pkg) { runCatching { e.icon?.toBitmap(120, 120)?.asImageBitmap() }.getOrNull() }
    if (b != null) Image(b, null, Modifier.size(size)) else Box(Modifier.size(size))
}

@Composable
private fun AppsRow(o: OptionSpec.Apps, value: String, onChange: (String) -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val list = value.split(',').filter { it.isNotBlank() }
    Heading(o.label, Modifier, "${list.size} of ${o.max}")
    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        RoundButton("edit", "Choose apps", size = 52.dp, bg = MaterialTheme.colorScheme.primaryContainer, fg = MaterialTheme.colorScheme.onPrimaryContainer) { open = true }
        list.forEach { p -> remember(p) { runCatching { Sources.app(ctx, p) }.getOrNull() }?.let { AppIcon(it, 48.dp) } }
        if (list.isEmpty()) Text("Choose up to ${o.max} apps", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) AppPicker(list, o.max, { open = false }) { onChange(it.joinToString(",")); if (it.size >= o.max && list.size < o.max) open = false }
}

@Composable
fun AppPicker(chosen: List<String>, max: Int, onDismiss: () -> Unit, onChange: (List<String>) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val apps by produceState<List<AppEntry>>(emptyList()) { value = withContext(Dispatchers.IO) { Sources.launchableApps(ctx) } }
    var q by remember { mutableStateOf("") }
    PickerSheet(if (max == 1) "Open which app?" else "Choose up to $max apps", onDismiss) {
        Field(q, "Search apps", Modifier.padding(horizontal = 20.dp), icon = "search") { q = it }
        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(apps.filter { q.isBlank() || it.label.contains(q.trim(), true) }, key = { it.pkg }) { a ->
                val on = a.pkg in chosen
                Row(Modifier.fillMaxWidth().press { onChange(if (on) chosen - a.pkg else if (max == 1) listOf(a.pkg) else (chosen + a.pkg).takeLast(max)) }.padding(horizontal = 24.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a, 42.dp); Spacer(Modifier.width(16.dp))
                    Text(a.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (max > 1) Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest), Alignment.Center) { if (on) Sym("check", 17.dp, c.onPrimary) }
                }
            }
        }
    }
}
