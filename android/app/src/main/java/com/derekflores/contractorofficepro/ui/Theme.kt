package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.derekflores.contractorofficepro.R

/** Warm olive palette, same tokens as the iPhone app's Theme. */
@Immutable
data class Palette(
    val canvas: Color, val surface: Color, val border: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val accentSoft: Color,
    val success: Color, val warning: Color, val danger: Color, val info: Color, val violet: Color,
)

val LightPalette = Palette(
    canvas = Color(0xFFF4F1E6), surface = Color(0xFFFFFDF6), border = Color(0xFFE0DBC8), muted = Color(0xFF66644F),
    accent = Color(0xFF556B2F), onAccent = Color.White, accentSoft = Color(0xFFE5EAD2),
    success = Color(0xFF2F7D4F), warning = Color(0xFFA35A08), danger = Color(0xFFC0392B), info = Color(0xFF2C6A8F),
    violet = Color(0xFF7A4FB5),
)

val DarkPalette = Palette(
    canvas = Color(0xFF13160F), surface = Color(0xFF1D2118), border = Color(0xFF30362A), muted = Color(0xFFA6AA94),
    accent = Color(0xFFB7C88A), onAccent = Color(0xFF13160F), accentSoft = Color(0xFF2A3320),
    success = Color(0xFF6FD39A), warning = Color(0xFFF2B24C), danger = Color(0xFFFF7A6E), info = Color(0xFF7FBFE3),
    violet = Color(0xFFBFA2EE),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** Inter (SIL OFL, see android/licenses): close to the iPhone's system font, so both apps read the same. */
@OptIn(ExperimentalTextApi::class)
val Inter = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
    Font(R.font.inter, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
})

private fun appTypography(): Typography {
    val base = Typography()
    fun TextStyle.inter() = copy(fontFamily = Inter)
    return Typography(
        displayLarge = base.displayLarge.inter(), displayMedium = base.displayMedium.inter(), displaySmall = base.displaySmall.inter(),
        headlineLarge = base.headlineLarge.inter(), headlineMedium = base.headlineMedium.inter(), headlineSmall = base.headlineSmall.inter(),
        titleLarge = base.titleLarge.inter(), titleMedium = base.titleMedium.inter(), titleSmall = base.titleSmall.inter(),
        bodyLarge = base.bodyLarge.inter(), bodyMedium = base.bodyMedium.inter(), bodySmall = base.bodySmall.inter(),
        labelLarge = base.labelLarge.inter(), labelMedium = base.labelMedium.inter(), labelSmall = base.labelSmall.inter(),
    )
}

object Theme {
    val colors: Palette @Composable get() = LocalPalette.current
}

@Composable
fun AppTheme(biggerText: Boolean, content: @Composable () -> Unit) {
    val palette = if (isSystemInDarkTheme()) DarkPalette else LightPalette
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = palette.accent, onPrimary = palette.onAccent, background = palette.canvas, onBackground = Color(0xFFF1F0E8),
        surface = palette.surface, onSurface = Color(0xFFF1F0E8), surfaceVariant = palette.accentSoft,
        onSurfaceVariant = palette.muted, outline = palette.border, secondaryContainer = palette.accentSoft,
        onSecondaryContainer = palette.accent, error = palette.danger, surfaceContainer = palette.surface,
    ) else lightColorScheme(
        primary = palette.accent, onPrimary = palette.onAccent, background = palette.canvas, onBackground = Color(0xFF1B1D16),
        surface = palette.surface, onSurface = Color(0xFF1B1D16), surfaceVariant = palette.accentSoft,
        onSurfaceVariant = palette.muted, outline = palette.border, secondaryContainer = palette.accentSoft,
        onSecondaryContainer = palette.accent, error = palette.danger, surfaceContainer = palette.surface,
    )
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalDensity provides if (biggerText) Density(density.density, density.fontScale * 1.2f) else density,
    ) {
        MaterialTheme(colorScheme = scheme, typography = appTypography()) {
            androidx.compose.material3.ProvideTextStyle(TextStyle(fontFamily = Inter, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified), content)
        }
    }
}
