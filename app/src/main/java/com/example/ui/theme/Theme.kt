package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

@Immutable
data class ExtendedColors(
    val themeMode: AppThemeMode,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val cardBorder: Color,
    val mutedText: Color,
    val heroTint: Color
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        themeMode = AppThemeMode.BLACK_WHITE,
        success = SemanticSuccess,
        successContainer = SemanticSuccessContainer,
        warning = SemanticWarning,
        warningContainer = SemanticWarningContainer,
        danger = SemanticDanger,
        dangerContainer = SemanticDangerContainer,
        info = SemanticInfo,
        infoContainer = SemanticInfoContainer,
        cardBorder = BWOutline,
        mutedText = BWOnSurfaceMuted,
        heroTint = Color(0x33FFFFFF)
    )
}

private val BlackWhiteColorScheme = darkColorScheme(
    primary = BWPrimary,
    onPrimary = BWOnPrimary,
    primaryContainer = BWPrimaryContainer,
    onPrimaryContainer = BWOnPrimaryContainer,
    secondary = BWSecondary,
    onSecondary = BWOnSecondary,
    secondaryContainer = BWSurfaceHigh,
    onSecondaryContainer = BWOnSurface,
    tertiary = BWPrimary,
    onTertiary = BWOnPrimary,
    background = BWBackground,
    onBackground = BWOnSurface,
    surface = BWSurface,
    onSurface = BWOnSurface,
    surfaceVariant = BWSurfaceVariant,
    onSurfaceVariant = BWOnSurfaceMuted,
    surfaceContainerLowest = BWBackground,
    surfaceContainerLow = BWSurface,
    surfaceContainer = BWSurfaceVariant,
    surfaceContainerHigh = BWSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2C2C36),
    outline = BWOutline,
    outlineVariant = Color(0xFF202028),
    error = SemanticDanger,
    onError = Color(0xFF33060E),
    errorContainer = SemanticDangerContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val BlackLavenderColorScheme = darkColorScheme(
    primary = LavPrimary,
    onPrimary = LavOnPrimary,
    primaryContainer = LavPrimaryContainer,
    onPrimaryContainer = LavOnPrimaryContainer,
    secondary = LavSecondary,
    onSecondary = LavOnSecondary,
    secondaryContainer = LavSurfaceHigh,
    onSecondaryContainer = LavOnSurface,
    tertiary = LavTertiary,
    onTertiary = LavOnPrimary,
    background = LavBackground,
    onBackground = LavOnSurface,
    surface = LavSurface,
    onSurface = LavOnSurface,
    surfaceVariant = LavSurfaceVariant,
    onSurfaceVariant = LavOnSurfaceMuted,
    surfaceContainerLowest = LavBackground,
    surfaceContainerLow = LavSurface,
    surfaceContainer = LavSurfaceVariant,
    surfaceContainerHigh = LavSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2F274A),
    outline = LavOutline,
    outlineVariant = Color(0xFF231C38),
    error = SemanticDanger,
    onError = Color(0xFF33060E),
    errorContainer = SemanticDangerContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val DarkBabyPinkColorScheme = darkColorScheme(
    primary = PinkPrimary,
    onPrimary = PinkOnPrimary,
    primaryContainer = PinkPrimaryContainer,
    onPrimaryContainer = PinkOnPrimaryContainer,
    secondary = PinkSecondary,
    onSecondary = PinkOnSecondary,
    secondaryContainer = PinkSurfaceHigh,
    onSecondaryContainer = PinkOnSurface,
    tertiary = PinkTertiary,
    onTertiary = PinkOnPrimary,
    background = PinkBackground,
    onBackground = PinkOnSurface,
    surface = PinkSurface,
    onSurface = PinkOnSurface,
    surfaceVariant = PinkSurfaceVariant,
    onSurfaceVariant = PinkOnSurfaceMuted,
    surfaceContainerLowest = PinkBackground,
    surfaceContainerLow = PinkSurface,
    surfaceContainer = PinkSurfaceVariant,
    surfaceContainerHigh = PinkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF3B2631),
    outline = PinkOutline,
    outlineVariant = Color(0xFF2B1A23),
    error = SemanticDanger,
    onError = Color(0xFF33060E),
    errorContainer = SemanticDangerContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TestYourselfTheme(
    themeMode: AppThemeMode = AppThemeMode.BLACK_WHITE,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.BLACK_WHITE -> BlackWhiteColorScheme
        AppThemeMode.BLACK_LAVENDER -> BlackLavenderColorScheme
        AppThemeMode.DARK_BABY_PINK -> DarkBabyPinkColorScheme
    }

    val extended = when (themeMode) {
        AppThemeMode.BLACK_WHITE -> ExtendedColors(
            themeMode = themeMode,
            success = SemanticSuccess,
            successContainer = SemanticSuccessContainer,
            warning = SemanticWarning,
            warningContainer = SemanticWarningContainer,
            danger = SemanticDanger,
            dangerContainer = SemanticDangerContainer,
            info = SemanticInfo,
            infoContainer = SemanticInfoContainer,
            cardBorder = BWOutline,
            mutedText = BWOnSurfaceMuted,
            heroTint = Color(0x33F5F5F7)
        )
        AppThemeMode.BLACK_LAVENDER -> ExtendedColors(
            themeMode = themeMode,
            success = SemanticSuccess,
            successContainer = SemanticSuccessContainer,
            warning = SemanticWarning,
            warningContainer = SemanticWarningContainer,
            danger = SemanticDanger,
            dangerContainer = SemanticDangerContainer,
            info = SemanticInfo,
            infoContainer = SemanticInfoContainer,
            cardBorder = LavOutline,
            mutedText = LavOnSurfaceMuted,
            heroTint = Color(0x448B5CF6)
        )
        AppThemeMode.DARK_BABY_PINK -> ExtendedColors(
            themeMode = themeMode,
            success = SemanticSuccess,
            successContainer = SemanticSuccessContainer,
            warning = SemanticWarning,
            warningContainer = SemanticWarningContainer,
            danger = SemanticDanger,
            dangerContainer = SemanticDangerContainer,
            info = SemanticInfo,
            infoContainer = SemanticInfoContainer,
            cardBorder = PinkOutline,
            mutedText = PinkOnSurfaceMuted,
            heroTint = Color(0x44F472B6)
        )
    }

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}

object TestYourselfColors {
    val extended: ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current
}

// Keep legacy wrapper so template previews compile seamlessly if referenced
@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    TestYourselfTheme(themeMode = AppThemeMode.BLACK_WHITE, content = content)
}
