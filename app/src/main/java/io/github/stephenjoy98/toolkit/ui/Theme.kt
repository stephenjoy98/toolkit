package io.github.stephenjoy98.toolkit.ui

import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.data.ThemeMode

// The default theme is heat-map's: neutral near-black with a near-white accent, no brand colour.
private val darkColors = darkColorScheme(
    primary = Color(0xFFE3E3E3),
    onPrimary = Color(0xFF1B1B1B),
    primaryContainer = Color(0xFF474747),
    onPrimaryContainer = Color(0xFFE3E3E3),
    inversePrimary = Color(0xFF5E5E5E),
    secondary = Color(0xFFC7C7C7),
    onSecondary = Color(0xFF2F2F2F),
    secondaryContainer = Color(0xFF474747),
    onSecondaryContainer = Color(0xFFE3E3E3),
    tertiary = Color(0xFFC7C7C7),
    onTertiary = Color(0xFF2F2F2F),
    tertiaryContainer = Color(0xFF474747),
    onTertiaryContainer = Color(0xFFE3E3E3),
    background = Color(0xFF121212),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFE3E3E3),
    onSurfaceVariant = Color(0xFFC4C7C5),
    surfaceVariant = Color(0xFF2A2A2A),
    surfaceContainerLowest = Color(0xFF0E0E0E),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF1E1F20),
    surfaceContainerHigh = Color(0xFF282A2C),
    surfaceContainerHighest = Color(0xFF333537),
    outline = Color(0xFF8E918F),
    outlineVariant = Color(0xFF444746),
)

// Light counterpart: the same neutral idea, near-black accent on light grey.
private val lightColors = lightColorScheme(
    primary = Color(0xFF2B2B2D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCDCDF),
    onPrimaryContainer = Color(0xFF1C1C1E),
    inversePrimary = Color(0xFFC7C7C7),
    secondary = Color(0xFF4A4A4F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E2E6),
    onSecondaryContainer = Color(0xFF1C1C1E),
    tertiary = Color(0xFF4A4A4F),
    tertiaryContainer = Color(0xFFE2E2E6),
    onTertiaryContainer = Color(0xFF1C1C1E),
    background = Color(0xFFF7F7F7),
    surface = Color(0xFFF7F7F7),
    surfaceVariant = Color(0xFFEFEFEF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F9),
    surfaceContainer = Color(0xFFF4F4F6),
    surfaceContainerHigh = Color(0xFFEDEDEF),
    surfaceContainerHighest = Color(0xFFE6E6E9),
    onSurface = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF6B6B70),
    outline = Color(0xFF8A8A8F),
    outlineVariant = Color(0xFFD0D0D4),
)

/**
 * Light themes put cards on a background only a shade or two lighter, which washes out (especially with Monet
 * colours from a mostly white or grey wallpaper). This gives a light-grey page with crisp white cards.
 */
private fun ColorScheme.withLightContrast(): ColorScheme {
    val page = surfaceContainerHigh
    val card = surfaceContainerLowest
    return copy(
        background = page,
        surface = page,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = surfaceContainer,
        onSurfaceVariant = lerp(onSurfaceVariant, onSurface, 0.35f),
        outlineVariant = lerp(outlineVariant, outline, 0.3f),
    )
}

@Composable
fun isDarkTheme(): Boolean {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    return when (theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

/** Whether Material expressive is on: rounder shapes, bolder headings and springier motion. */
val LocalExpressive = staticCompositionLocalOf { false }

/** Colours from the wallpaper need Android 12's Monet colour engine. */
val dynamicColorSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val expressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

// Type a size up from Material's defaults, without the extra letter spacing (as in heat-map).
private val baseTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontSize = 23.sp, lineHeight = 30.sp),
        titleMedium = titleMedium.copy(fontSize = 18.sp, lineHeight = 25.sp, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
        labelMedium = labelMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp, letterSpacing = 0.1.sp),
    )
}

private val expressiveTypography = baseTypography.run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Spatial motion: a gentle bouncy spring with Material expressive, a quick settle otherwise. */
@Composable
fun <T> spatialSpring(): FiniteAnimationSpec<T> =
    if (LocalExpressive.current) spring(dampingRatio = 0.72f, stiffness = 380f) else spring(dampingRatio = 1f, stiffness = 600f)

/**
 * Material 3 theme: light, dark or following the system. "Colours from wallpaper" (Android 12+) takes the colours
 * from Monet; otherwise the neutral default. Material expressive adds rounder shapes, bolder headings and springs.
 */
@Composable
fun ToolkitTheme(dark: Boolean = isDarkTheme(), content: @Composable () -> Unit) {
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColors
        else -> lightColors
    }.let { if (dark) it else it.withLightContrast() }
    CompositionLocalProvider(LocalExpressive provides expressive) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = if (expressive) expressiveShapes else Shapes(),
            typography = if (expressive) expressiveTypography else baseTypography,
            content = content,
        )
    }
}
