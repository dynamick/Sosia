package com.example.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.DESIGN_SYSTEM_MATCHA
import com.example.data.DESIGN_SYSTEM_SOSIA_EDITORIAL
import com.example.data.DESIGN_SYSTEM_TINDER
import java.util.Locale

enum class SosiaDesignSystem(val wireValue: String) {
    SOSIA_EDITORIAL(DESIGN_SYSTEM_SOSIA_EDITORIAL),
    TINDER(DESIGN_SYSTEM_TINDER),
    MATCHA(DESIGN_SYSTEM_MATCHA),
    ;

    companion object {
        fun fromWireValue(raw: String?): SosiaDesignSystem =
            when (raw?.trim()?.lowercase(Locale.US)) {
                DESIGN_SYSTEM_TINDER -> TINDER
                DESIGN_SYSTEM_MATCHA -> MATCHA
                else -> SOSIA_EDITORIAL
            }
    }
}

@Immutable
data class SosiaDesignTokens(
    val designSystem: SosiaDesignSystem,
    val ctaGradientStart: Color,
    val ctaGradientEnd: Color,
    val ctaCornerRadius: Dp,
    val darkCardStart: Color,
    val darkCardEnd: Color,
    val darkOverlaySurface: Color,
    val canvasAccent: Color,
    val canvasSecondaryAccent: Color,
    val canvasLandFill: Color,
    val canvasLandStroke: Color,
    val darkCardInk: Color,
    val darkCardInkMuted: Color,
)

private val EditorialDesignTokens = SosiaDesignTokens(
    designSystem = SosiaDesignSystem.SOSIA_EDITORIAL,
    ctaGradientStart = CobaltPrimaryLight,
    ctaGradientEnd = CobaltPrimaryDark,
    ctaCornerRadius = 18.dp,
    darkCardStart = Color(0xFF151822),
    darkCardEnd = Color(0xFF202534),
    darkOverlaySurface = Color(0xFF0E1118),
    canvasAccent = LandmarkTealDark,
    canvasSecondaryAccent = AmberTertiaryDark,
    canvasLandFill = Color(0xFF283145),
    canvasLandStroke = Color(0xFF475573),
    darkCardInk = StudioDarkIvory,
    darkCardInkMuted = StudioDarkIvoryMuted,
)

private val TinderDesignTokens = SosiaDesignTokens(
    designSystem = SosiaDesignSystem.TINDER,
    ctaGradientStart = TinderFlameStart,
    ctaGradientEnd = TinderFlameEnd,
    ctaCornerRadius = 999.dp,
    darkCardStart = Color(0xFF111418),
    darkCardEnd = Color(0xFF1D222B),
    darkOverlaySurface = Color(0xFF111418),
    canvasAccent = TinderPrimaryDark,
    canvasSecondaryAccent = TinderGoldDark,
    canvasLandFill = Color(0xFF242A35),
    canvasLandStroke = Color(0xFF485163),
    darkCardInk = TinderDarkInk,
    darkCardInkMuted = TinderDarkInkMuted,
)

private val MatchaDesignTokens = SosiaDesignTokens(
    designSystem = SosiaDesignSystem.MATCHA,
    ctaGradientStart = MatchaOliveBrand,
    ctaGradientEnd = MatchaSecondaryLight,
    ctaCornerRadius = 12.dp,
    darkCardStart = Color(0xFF1A2012),
    darkCardEnd = Color(0xFF28311B),
    darkOverlaySurface = Color(0xFF14180E),
    canvasAccent = MatchaLeafHighlight,
    canvasSecondaryAccent = MatchaTertiaryDark,
    canvasLandFill = Color(0xFF313C21),
    canvasLandStroke = Color(0xFF56663C),
    darkCardInk = Color(0xFFEFF4E6),
    darkCardInkMuted = Color(0xFFA9B692),
)

val LocalSosiaDesignTokens = staticCompositionLocalOf { EditorialDesignTokens }

object DesignSystemPreferenceStore {
    private const val PREFS_NAME = "sosia_theme_prefs"
    private const val KEY_THEME = "design_system_theme"

    fun loadCached(context: Context): SosiaDesignSystem {
        val raw = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME, DESIGN_SYSTEM_SOSIA_EDITORIAL)
        }.getOrNull()
        return SosiaDesignSystem.fromWireValue(raw)
    }

    fun saveCached(context: Context, designSystem: SosiaDesignSystem) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, designSystem.wireValue)
                .apply()
        }
    }
}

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

private val TinderLightColorScheme = lightColorScheme(
    primary = TinderPrimaryLight,
    onPrimary = TinderOnPrimaryLight,
    primaryContainer = TinderPrimaryContainerLight,
    onPrimaryContainer = TinderOnPrimaryContainerLight,
    secondary = TinderSecondaryLight,
    onSecondary = TinderOnSecondaryLight,
    secondaryContainer = TinderSecondaryContainerLight,
    onSecondaryContainer = TinderOnSecondaryContainerLight,
    tertiary = TinderGoldLight,
    onTertiary = TinderOnGoldLight,
    tertiaryContainer = TinderGoldContainerLight,
    onTertiaryContainer = TinderOnGoldContainerLight,
    error = ErrorRedLight,
    onError = OnErrorRedLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = TinderLightBackground,
    onBackground = TinderLightInk,
    surface = TinderLightSurface,
    onSurface = TinderLightInk,
    surfaceVariant = TinderLightSurfaceVariant,
    onSurfaceVariant = TinderLightInkMuted,
    surfaceContainer = TinderLightSurfaceContainer,
    surfaceContainerHigh = TinderLightSurfaceContainerHigh,
    outline = TinderLightOutline,
    outlineVariant = TinderLightSurfaceVariant,
)

private val TinderDarkColorScheme = darkColorScheme(
    primary = TinderPrimaryDark,
    onPrimary = TinderOnPrimaryDark,
    primaryContainer = TinderPrimaryContainerDark,
    onPrimaryContainer = TinderOnPrimaryContainerDark,
    secondary = TinderSecondaryDark,
    onSecondary = TinderOnSecondaryDark,
    secondaryContainer = TinderSecondaryContainerDark,
    onSecondaryContainer = TinderOnSecondaryContainerDark,
    tertiary = TinderGoldDark,
    onTertiary = TinderOnGoldDark,
    tertiaryContainer = TinderGoldContainerDark,
    onTertiaryContainer = TinderOnGoldContainerDark,
    error = ErrorRedDark,
    onError = OnErrorRedDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = TinderDarkBackground,
    onBackground = TinderDarkInk,
    surface = TinderDarkSurface,
    onSurface = TinderDarkInk,
    surfaceVariant = TinderDarkSurfaceVariant,
    onSurfaceVariant = TinderDarkInkMuted,
    surfaceContainer = TinderDarkSurfaceContainer,
    surfaceContainerHigh = TinderDarkSurfaceContainerHigh,
    outline = TinderDarkOutline,
    outlineVariant = TinderDarkSurfaceVariant,
)

private val MatchaLightColorScheme = lightColorScheme(
    primary = MatchaPrimaryLight,
    onPrimary = MatchaOnPrimaryLight,
    primaryContainer = MatchaPrimaryContainerLight,
    onPrimaryContainer = MatchaOnPrimaryContainerLight,
    secondary = MatchaSecondaryLight,
    onSecondary = MatchaOnSecondaryLight,
    secondaryContainer = MatchaSecondaryContainerLight,
    onSecondaryContainer = MatchaOnSecondaryContainerLight,
    tertiary = MatchaTertiaryLight,
    onTertiary = MatchaOnTertiaryLight,
    tertiaryContainer = MatchaTertiaryContainerLight,
    onTertiaryContainer = MatchaOnTertiaryContainerLight,
    error = ErrorRedLight,
    onError = OnErrorRedLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = MatchaLightBackground,
    onBackground = MatchaLightInk,
    surface = MatchaLightSurface,
    onSurface = MatchaLightInk,
    surfaceVariant = MatchaLightSurfaceVariant,
    onSurfaceVariant = MatchaLightInkMuted,
    surfaceContainer = MatchaLightSurfaceContainer,
    surfaceContainerHigh = MatchaLightSurfaceContainerHigh,
    outline = MatchaLightOutline,
    outlineVariant = MatchaLightSurfaceVariant,
)

private val MatchaDarkColorScheme = darkColorScheme(
    primary = MatchaPrimaryDark,
    onPrimary = MatchaOnPrimaryDark,
    primaryContainer = MatchaPrimaryContainerDark,
    onPrimaryContainer = MatchaOnPrimaryContainerDark,
    secondary = MatchaSecondaryDark,
    onSecondary = MatchaOnSecondaryDark,
    secondaryContainer = MatchaSecondaryContainerDark,
    onSecondaryContainer = MatchaOnSecondaryContainerDark,
    tertiary = MatchaTertiaryDark,
    onTertiary = MatchaOnTertiaryDark,
    tertiaryContainer = MatchaTertiaryContainerDark,
    onTertiaryContainer = MatchaOnTertiaryContainerDark,
    error = ErrorRedDark,
    onError = OnErrorRedDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = MatchaDarkBackground,
    onBackground = MatchaDarkInk,
    surface = MatchaDarkSurface,
    onSurface = MatchaDarkInk,
    surfaceVariant = MatchaDarkSurfaceVariant,
    onSurfaceVariant = MatchaDarkInkMuted,
    surfaceContainer = MatchaDarkSurfaceContainer,
    surfaceContainerHigh = MatchaDarkSurfaceContainerHigh,
    outline = MatchaDarkOutline,
    outlineVariant = MatchaDarkSurfaceVariant,
)

val SosiaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val TinderShapes = Shapes(
    small = RoundedCornerShape(999.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

// Astryx Matcha geometry (--radius-inner: 6px, --radius-element: 12px, --radius-container: 16px)
val MatchaShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun SosiaTheme(
    designSystem: SosiaDesignSystem = SosiaDesignSystem.SOSIA_EDITORIAL,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = when (designSystem) {
        SosiaDesignSystem.TINDER -> if (darkTheme) TinderDarkColorScheme else TinderLightColorScheme
        SosiaDesignSystem.MATCHA -> if (darkTheme) MatchaDarkColorScheme else MatchaLightColorScheme
        SosiaDesignSystem.SOSIA_EDITORIAL -> if (darkTheme) SosiaDarkColorScheme else SosiaLightColorScheme
    }
    val typography = when (designSystem) {
        SosiaDesignSystem.TINDER -> TinderTypography
        SosiaDesignSystem.MATCHA -> MatchaTypography
        SosiaDesignSystem.SOSIA_EDITORIAL -> SosiaTypography
    }
    val shapes = when (designSystem) {
        SosiaDesignSystem.TINDER -> TinderShapes
        SosiaDesignSystem.MATCHA -> MatchaShapes
        SosiaDesignSystem.SOSIA_EDITORIAL -> SosiaShapes
    }
    val tokens = when (designSystem) {
        SosiaDesignSystem.TINDER -> TinderDesignTokens
        SosiaDesignSystem.MATCHA -> MatchaDesignTokens
        SosiaDesignSystem.SOSIA_EDITORIAL -> EditorialDesignTokens
    }

    CompositionLocalProvider(LocalSosiaDesignTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}
