package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = DeepLapisPrimary,
    onPrimary = OnDeepLapis,
    primaryContainer = DeepLapisContainer,
    onPrimaryContainer = OnDeepLapisContainer,
    secondary = EthiopianGold,
    onSecondary = OnEthiopianGold,
    secondaryContainer = EthiopianGoldContainer,
    onSecondaryContainer = OnEthiopianGoldContainer,
    background = ParchmentBg,
    onBackground = InkPrimary,
    surface = ParchmentSurface,
    onSurface = InkPrimary,
    surfaceVariant = ParchmentSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    outline = OutlineWarm,
)

private val DarkColorScheme = darkColorScheme(
    primary = NightPrimary,
    onPrimary = OnNightPrimary,
    primaryContainer = NightPrimaryContainer,
    onPrimaryContainer = OnNightPrimaryContainer,
    secondary = NightGold,
    onSecondary = OnNightPrimary,
    secondaryContainer = NightGoldContainer,
    onSecondaryContainer = NightInk,
    background = NightBg,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = NightInkSecondary,
    outline = NightOutline,
)

@Composable
fun TikBibleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    uiLanguage: String = "en",
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(uiLanguage),
        content = content,
    )
}
