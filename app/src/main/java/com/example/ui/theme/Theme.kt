package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SosiaLightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = CobaltOnPrimaryLight,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = CobaltOnContainerLight,
    secondary = LandmarkTealLight,
    onSecondary = LandmarkOnTealLight,
    secondaryContainer = LandmarkTealContainerLight,
    onSecondaryContainer = LandmarkOnTealContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = AmberOnTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    error = ErrorRedLight,
    onError = OnErrorRedLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = StudioLightBackground,
    onBackground = StudioLightInk,
    surface = StudioLightSurface,
    onSurface = StudioLightInk,
    surfaceVariant = StudioLightSurfaceVariant,
    onSurfaceVariant = StudioLightInkMuted,
    surfaceContainer = StudioLightSurfaceContainer,
    surfaceContainerHigh = StudioLightSurfaceContainerHigh,
    outline = StudioLightOutline,
    outlineVariant = StudioLightSurfaceVariant,
)

private val SosiaDarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = CobaltOnPrimaryDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = CobaltOnContainerDark,
    secondary = LandmarkTealDark,
    onSecondary = LandmarkOnTealDark,
    secondaryContainer = LandmarkTealContainerDark,
    onSecondaryContainer = LandmarkOnTealContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = AmberOnTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberOnContainerDark,
    error = ErrorRedDark,
    onError = OnErrorRedDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = StudioDarkBackground,
    onBackground = StudioDarkIvory,
    surface = StudioDarkSurface,
    onSurface = StudioDarkIvory,
    surfaceVariant = StudioDarkSurfaceVariant,
    onSurfaceVariant = StudioDarkIvoryMuted,
    surfaceContainer = StudioDarkSurfaceContainer,
    surfaceContainerHigh = StudioDarkSurfaceContainerHigh,
    outline = StudioDarkOutline,
    outlineVariant = StudioDarkSurfaceVariant,
)

val SosiaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SosiaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) SosiaDarkColorScheme else SosiaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SosiaTypography,
        shapes = SosiaShapes,
        content = content,
    )
}
