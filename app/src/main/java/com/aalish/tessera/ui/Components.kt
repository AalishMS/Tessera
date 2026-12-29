package com.aalish.tessera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aalish.tessera.core.draw.Fonts
import com.aalish.tessera.core.draw.ICON_CODEPOINTS
import kotlin.math.roundToInt

/** Material Symbol drawn from the same icon font the widgets use. */
@Composable
fun Sym(name: String, size: Dp = 24.dp, color: Color = MaterialTheme.colorScheme.onSurface, fill: Boolean = false, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val glyph = remember(name) { String(Character.toChars(ICON_CODEPOINTS[name] ?: ICON_CODEPOINTS.getValue("widgets"))) }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG) }
    // Drawn straight onto the canvas: a text layout would add line spacing and push the glyph off centre.
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        paint.typeface = Fonts.icons(ctx, fill); paint.textSize = this.size.minDimension; paint.color = color.toArgb()
        drawContext.canvas.nativeCanvas.drawText(glyph, (this.size.width - paint.textSize) / 2, (this.size.height + paint.textSize) / 2, paint)
    }
}

/** Press feedback used everywhere: the thing under your finger gives a little. */
@Composable
fun Modifier.press(label: String? = null, role: Role = Role.Button, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) 0.965f else 1f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "press")
    return this.scale(k).clickable(src, null, enabled, onClickLabel = label, role = role, onClick = onClick)
}

@Composable
fun PillButton(text: String, icon: String? = null, modifier: Modifier = Modifier, quiet: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg = if (quiet) c.surfaceContainerHigh else c.primary
    val fg = if (quiet) c.onSurface else c.onPrimary
    Row(
        modifier.press(enabled = enabled, onClick = onClick).clip(CircleShape).background(if (enabled) bg else bg.copy(alpha = 0.4f)).defaultMinSize(minHeight = 52.dp).padding(horizontal = 22.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Sym(icon, 21.dp, fg); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
fun RoundButton(icon: String, label: String, modifier: Modifier = Modifier, size: Dp = 46.dp, bg: Color = MaterialTheme.colorScheme.surface, fg: Color = MaterialTheme.colorScheme.onSurface, fill: Boolean = false, onClick: () -> Unit) {
    Box(modifier.press(label, onClick = onClick).semantics { contentDescription = label }.size(size).clip(CircleShape).background(bg), Alignment.Center) { Sym(icon, size * 0.5f, fg, fill) }
}

@Composable
fun Chip(text: String, selected: Boolean, icon: String? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primary else c.surfaceContainerHigh, label = "chip")
    val fg by animateColorAsState(if (selected) c.onPrimary else c.onSurface, label = "chipText")
    Row(Modifier.press(role = Role.RadioButton, onClick = onClick).clip(CircleShape).background(bg).height(38.dp).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Sym(icon, 18.dp, fg, selected); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Equal-width choices with a sliding thumb. */
@Composable
fun <T> Segments(items: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, onChange: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(c.surfaceContainerHigh)) {
        val each = maxWidth / items.size
        val at by animateDpAsState(each * items.indexOfFirst { it.first == value }.coerceAtLeast(0), spring(dampingRatio = 0.8f, stiffness = 500f), label = "seg")
        Box(Modifier.offset(x = at).width(each).fillMaxHeight().padding(4.dp).clip(CircleShape).background(c.primary))
        Row(Modifier.fillMaxWidth()) {
            items.forEach { (v, l) ->
                val fg by animateColorAsState(if (v == value) c.onPrimary else c.onSurface, label = "segText")
                Box(Modifier.width(each).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onChange(v) }, Alignment.Center) {
                    Text(l, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, end: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        if (end != null) Text(end, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Chunky slider whose track can show what it controls, e.g. a hue rainbow. */
@Composable
fun BigSlider(value: Float, range: ClosedFloatingPointRange<Float>, label: String, modifier: Modifier = Modifier, steps: Int = 0, track: Brush? = null, thumb: Color? = null, onChange: (Float) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    val now by rememberUpdatedState(value)
    BoxWithConstraints(modifier.fillMaxWidth().height(40.dp).semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(value, range, steps)
        setProgress { change(it.coerceIn(range)); true }
    }) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }
        val pad = with(LocalDensity.current) { 20.dp.toPx() }
        fun at(x: Float) {
            var f = ((x - pad) / (px - 2 * pad)).coerceIn(0f, 1f)
            if (steps > 0) f = (f * steps).roundToInt() / steps.toFloat()
            val v = range.start + (range.endInclusive - range.start) * f
            if (v != now) { if (steps in 1..40) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); change(v) }
        }
        val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        val fillC = c.primary; val restC = c.surfaceContainerHighest; val thumbC = thumb ?: c.primary; val ringC = c.surface
        Box(Modifier.fillMaxWidth().height(40.dp)
            .pointerInput(range, px) { detectTapGestures { at(it.x) } }
            .pointerInput(range, px) { detectHorizontalDragGestures(onDragStart = { at(it.x) }) { ch, _ -> ch.consume(); at(ch.position.x) } }
            .drawBehind {
                val hTrack = 14.dp.toPx(); val y = (size.height - hTrack) / 2
                val x = pad + (size.width - 2 * pad) * f
                val r = CornerRadius(hTrack / 2)
                if (track != null) drawRoundRect(track, Offset(pad - hTrack / 2, y), androidx.compose.ui.geometry.Size(size.width - 2 * pad + hTrack, hTrack), r)
                else {
                    drawRoundRect(restC, Offset(pad - hTrack / 2, y), androidx.compose.ui.geometry.Size(size.width - 2 * pad + hTrack, hTrack), r)
                    drawRoundRect(fillC, Offset(pad - hTrack / 2, y), androidx.compose.ui.geometry.Size(x - pad + hTrack, hTrack), r)
                }
                drawCircle(ringC, 14.dp.toPx(), Offset(x, size.height / 2)); drawCircle(thumbC, 10.5.dp.toPx(), Offset(x, size.height / 2))
            })
    }
}

@Composable
fun SwitchRow(title: String, on: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(uncheckedTrackColor = c.surfaceContainerHighest, uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = c.outline))
    }
}

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, lines: Int = 1, icon: String? = null, onDone: (() -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null, onChange: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically) {
        if (icon != null) { Sym(icon, 21.dp, c.onSurfaceVariant); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
            BasicTextField(value, onChange, Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), singleLine = lines == 1, minLines = lines, maxLines = maxOf(lines, 1) + if (lines > 1) 3 else 0,
                cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(imeAction = if (lines > 1) ImeAction.Default else ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }))
        }
        if (trailing != null) trailing()
    }
}

/** Colour dot. Shows the palette the colour would grow, not just the flat colour. */
@Composable
fun Swatch(colors: List<Color>, selected: Boolean, label: String, size: Dp = 46.dp, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primary
    val gap by animateDpAsState(if (selected) 4.dp else 0.dp, spring(dampingRatio = 0.6f), label = "swatch")
    Box(Modifier.press(label, Role.RadioButton, onClick = onClick).semantics { contentDescription = label }.size(size).then(if (selected) Modifier.border(2.5.dp, ring, CircleShape) else Modifier).padding(gap + if (selected) 1.dp else 0.dp).clip(CircleShape).drawBehind {
        val s = this.size
        drawRect(colors[0])
        if (colors.size > 1) drawRect(colors[1], Offset(0f, s.height / 2), androidx.compose.ui.geometry.Size(s.width / 2, s.height / 2))
        if (colors.size > 2) drawRect(colors[2], Offset(s.width / 2, s.height / 2), androidx.compose.ui.geometry.Size(s.width / 2, s.height / 2))
    })
}
