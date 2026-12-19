package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class SunkitaSemanticColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val accent: Color,
    val border: Color,
    val borderSubtle: Color,
    val textMuted: Color,
    val surfaceDim: Color,
    val surfaceContainer: Color,
)

private val LightSemanticColors = SunkitaSemanticColors(
    success = ClinicalSuccess,
    successContainer = ClinicalSuccessContainer,
    warning = ClinicalWarning,
    warningContainer = ClinicalWarningContainer,
    error = ClinicalError,
    errorContainer = ClinicalErrorContainer,
    accent = SageAccent,
    border = BorderColor,
    borderSubtle = BorderSubtle,
    textMuted = TextMuted,
    surfaceDim = SoftBackground,
    surfaceContainer = SurfaceContainer,
)

private val DarkSemanticColors = SunkitaSemanticColors(
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF14331F),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF33260C),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF3B1515),
    accent = Color(0xFF9FB85C),
    border = DarkOutline,
    borderSubtle = Color(0xFF282E20),
    textMuted = Color(0xFF8C9482),
    surfaceDim = DarkBackground,
    surfaceContainer = DarkSurfaceContainer,
)

val LocalSunkitaColors = staticCompositionLocalOf { LightSemanticColors }

private val SunkitaLightColorScheme = lightColorScheme(
    primary = OlivePrimary,
    onPrimary = PureSurface,
    primaryContainer = OlivePrimaryContainer,
    onPrimaryContainer = OliveOnPrimaryContainer,
    secondary = SageSecondary,
    onSecondary = PureSurface,
    secondaryContainer = SurfaceContainer,
    onSecondaryContainer = InkNeutral,
    tertiary = SageAccent,
    onTertiary = PureSurface,
    background = SoftBackground,
    onBackground = InkNeutral,
    surface = PureSurface,
    onSurface = InkNeutral,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = SoftBackground,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = Color(0xFFE8ECE1),
    outline = OutlineSage,
    outlineVariant = BorderColor,
    error = ClinicalError,
    onError = PureSurface,
    errorContainer = ClinicalErrorContainer,
    onErrorContainer = ClinicalError,
)

private val SunkitaDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = Color(0xFFA2AD97),
    onSecondary = Color(0xFF242B1E),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2B3124),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3B1515),
    onErrorContainer = Color(0xFFFECACA),
)

val SunkitaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun SunkitaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SunkitaDarkColorScheme
        else -> SunkitaLightColorScheme
    }
    val baseSemantic = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val semanticColors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        baseSemantic.copy(
            border = colorScheme.outlineVariant,
            borderSubtle = colorScheme.surfaceVariant,
            surfaceDim = colorScheme.background,
            surfaceContainer = colorScheme.surfaceVariant,
            accent = colorScheme.tertiary,
        )
    } else {
        baseSemantic
    }

    CompositionLocalProvider(LocalSunkitaColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SunkitaTypography,
            shapes = SunkitaShapes,
            content = content,
        )
    }
}

object SunkitaColors {
    val semantic: SunkitaSemanticColors
        @Composable get() = LocalSunkitaColors.current
}
