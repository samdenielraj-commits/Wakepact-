package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class SemanticColors(
    val awake: Color,
    val awakeContainer: Color,
    val alert: Color,
    val alertContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardBorder: Color,
    val isDark: Boolean,
)

private val DarkSemanticColors = SemanticColors(
    awake = AwakeMint,
    awakeContainer = AwakeMintDark,
    alert = AlertCrimson,
    alertContainer = AlertCrimsonDark,
    warning = WarningAmber,
    warningContainer = WarningAmberDark,
    cardBorder = ObsidianBorder,
    isDark = true,
)

private val LightSemanticColors = SemanticColors(
    awake = MintLightPrimary,
    awakeContainer = MintLightContainer,
    alert = CrimsonLight,
    alertContainer = CrimsonLightContainer,
    warning = WarningLight,
    warningContainer = WarningLightContainer,
    cardBorder = DawnBorder,
    isDark = false,
)

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

private val WakePactDarkColorScheme = darkColorScheme(
    primary = SunriseAmber,
    onPrimary = Color(0xFF1A0A00),
    primaryContainer = Color(0xFF3E1E0A),
    onPrimaryContainer = Color(0xFFFFD8C2),
    secondary = SunriseGold,
    onSecondary = Color(0xFF231500),
    secondaryContainer = Color(0xFF38270D),
    onSecondaryContainer = Color(0xFFFFE5B8),
    tertiary = AwakeMint,
    onTertiary = Color(0xFF002116),
    tertiaryContainer = AwakeMintDark,
    onTertiaryContainer = Color(0xFFA7F3D8),
    background = ObsidianNight,
    onBackground = StarlightText,
    surface = ObsidianNight,
    onSurface = StarlightText,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TwilightMuted,
    surfaceContainerLowest = Color(0xFF090B12),
    surfaceContainerLow = Color(0xFF111521),
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF272E42),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1E2436),
    error = AlertCrimson,
    onError = Color(0xFF2C0004),
    errorContainer = AlertCrimsonDark,
    onErrorContainer = Color(0xFFFFCDD2),
)

private val WakePactLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D6),
    onPrimaryContainer = Color(0xFF471500),
    secondary = AmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFECCE),
    onSecondaryContainer = Color(0xFF3F2300),
    tertiary = MintLightPrimary,
    onTertiary = Color.White,
    tertiaryContainer = MintLightContainer,
    onTertiaryContainer = Color(0xFF043827),
    background = DawnBackground,
    onBackground = InkDark,
    surface = DawnBackground,
    onSurface = InkDark,
    surfaceVariant = DawnSurfaceHigh,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = DawnSurface,
    surfaceContainerLow = Color(0xFFFCFBF9),
    surfaceContainer = DawnSurface,
    surfaceContainerHigh = DawnSurfaceHigh,
    surfaceContainerHighest = Color(0xFFE3DFD7),
    outline = DawnBorder,
    outlineVariant = Color(0xFFE9E5DD),
    error = CrimsonLight,
    onError = Color.White,
    errorContainer = CrimsonLightContainer,
    onErrorContainer = Color(0xFF5F0A0A),
)

private val WakePactShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

@Composable
fun WakePactTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) WakePactDarkColorScheme else WakePactLightColorScheme
    val semanticColors = if (useDark) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WakePactTypography,
            shapes = WakePactShapes,
            content = content,
        )
    }
}
