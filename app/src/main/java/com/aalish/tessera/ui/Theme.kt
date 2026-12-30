package com.aalish.tessera.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aalish.tessera.R
import com.aalish.tessera.core.color.Palette
import com.aalish.tessera.core.model.PaletteStyle

val Flex = FontFamily(
    Font(R.font.f_flex_300, FontWeight.Light), Font(R.font.f_flex_500, FontWeight.Medium),
    Font(R.font.f_flex_500, FontWeight.Normal), Font(R.font.f_flex_700, FontWeight.Bold), Font(R.font.f_flex_700, FontWeight.SemiBold), Font(R.font.f_flex_900, FontWeight.Black),
)

private fun type(): Typography {
    fun s(size: Int, line: Int, w: FontWeight = FontWeight.Medium, track: Double = 0.0) = TextStyle(fontFamily = Flex, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.em)
    return Typography(
        displayLarge = s(56, 58, FontWeight.Bold, -0.035), displayMedium = s(44, 46, FontWeight.Bold, -0.035), displaySmall = s(34, 38, FontWeight.Bold, -0.03),
        headlineLarge = s(30, 34, FontWeight.Bold, -0.025), headlineMedium = s(25, 30, FontWeight.Bold, -0.02), headlineSmall = s(21, 26, FontWeight.Bold, -0.015),
        titleLarge = s(19, 24, FontWeight.Bold, -0.01), titleMedium = s(16, 21, FontWeight.Bold), titleSmall = s(14, 19, FontWeight.Bold),
        bodyLarge = s(16, 23), bodyMedium = s(14, 20), bodySmall = s(13, 18),
        labelLarge = s(14, 18, FontWeight.Bold), labelMedium = s(13, 16), labelSmall = s(12, 15),
    )
}

/** The app wears the same wallpaper-grown palette as the widgets. */
@Composable
fun TesseraTheme(world: World, content: @Composable () -> Unit) {
    val a = world.ambient
    val scheme: ColorScheme = remember(a) {
        val p = Palette(a.seed, PaletteStyle.Tonal)
        fun c(v: Int) = Color(v)
        if (a.dark) darkColorScheme(
            primary = c(p.a1[80]), onPrimary = c(p.a1[16]), primaryContainer = c(p.deep[30]), onPrimaryContainer = c(p.a1[92]),
            secondary = c(p.a2[80]), onSecondary = c(p.a2[16]), secondaryContainer = c(p.deep[24]), onSecondaryContainer = c(p.a2[92]),
            tertiary = c(p.a3[80]), onTertiary = c(p.a3[16]), tertiaryContainer = c(p.a3[30]), onTertiaryContainer = c(p.a3[92]),
            background = c(p.n1[7]), onBackground = c(p.n1[95]), surface = c(p.n1[10]), onSurface = c(p.n1[95]), onSurfaceVariant = c(p.n2[74]),
            surfaceContainerLowest = c(p.n1[6]), surfaceContainerLow = c(p.n1[12]), surfaceContainer = c(p.n2[14]), surfaceContainerHigh = c(p.n2[19]), surfaceContainerHighest = c(p.n2[24]),
            outline = c(p.n2[48]), outlineVariant = c(p.n2[26]), error = Color(0xFFFFB4A8), onError = Color(0xFF5F150C),
        ) else lightColorScheme(
            primary = c(p.a1[42]), onPrimary = Color.White, primaryContainer = c(p.a1[89]), onPrimaryContainer = c(p.a1[16]),
            secondary = c(p.a2[42]), onSecondary = Color.White, secondaryContainer = c(p.a2[91]), onSecondaryContainer = c(p.a2[16]),
            tertiary = c(p.a3[42]), onTertiary = Color.White, tertiaryContainer = c(p.a3[90]), onTertiaryContainer = c(p.a3[16]),
            background = c(p.n1[96]), onBackground = c(p.n1[10]), surface = c(p.n1[99]), onSurface = c(p.n1[10]), onSurfaceVariant = c(p.n2[40]),
            surfaceContainerLowest = Color.White, surfaceContainerLow = c(p.n1[97]), surfaceContainer = c(p.n2[95]), surfaceContainerHigh = c(p.n2[92]), surfaceContainerHighest = c(p.n2[88]),
            outline = c(p.n2[56]), outlineVariant = c(p.n2[86]), error = Color(0xFFB3261E), onError = Color.White,
        )
    }
    val t = remember { type() }
    CompositionLocalProvider(LocalWorld provides world) {
        // Text without a colour of its own is black unless a Surface says otherwise, and these screens have none.
        MaterialTheme(colorScheme = scheme, typography = t) { CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content) }
    }
}

/** The clock and battery follow the wallpaper on see-through screens, and the theme on solid ones. */
@Composable
fun StatusInk(solid: Boolean) {
    val a = LocalWorld.current.ambient
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val w = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = if (solid) !a.dark else a.wallpaperIsLight
    }
}
