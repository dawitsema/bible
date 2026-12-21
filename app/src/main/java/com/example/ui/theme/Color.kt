package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light ("Parchment")
val ParchmentBg = Color(0xFFFAF6EE)
val ParchmentSurface = Color(0xFFF3ECE0)
val ParchmentSurfaceHigh = Color(0xFFEBE2D2)
val DeepLapisPrimary = Color(0xFF1E3A5F)
val OnDeepLapis = Color(0xFFFFFFFF)
val DeepLapisContainer = Color(0xFFD6E3F5)
val OnDeepLapisContainer = Color(0xFF0E223B)
val EthiopianGold = Color(0xFFC27D2C)
val OnEthiopianGold = Color(0xFFFFFFFF)
val EthiopianGoldContainer = Color(0xFFF9E5C8)
val OnEthiopianGoldContainer = Color(0xFF3E2404)
val InkPrimary = Color(0xFF1F1B16)
val InkSecondary = Color(0xFF5A5247)
val OutlineWarm = Color(0xFFD4C9B8)

// Dark ("Night Watch")
val NightBg = Color(0xFF111418)
val NightSurface = Color(0xFF1A1F26)
val NightSurfaceHigh = Color(0xFF232A34)
val NightPrimary = Color(0xFF8FB3DF)
val OnNightPrimary = Color(0xFF0A223D)
val NightPrimaryContainer = Color(0xFF1E3A5F)
val OnNightPrimaryContainer = Color(0xFFD6E3F5)
val NightGold = Color(0xFFE0A352)
val NightGoldContainer = Color(0xFF4A3110)
val NightInk = Color(0xFFEDE7DC)
val NightInkSecondary = Color(0xFFB5ACA0)
val NightOutline = Color(0xFF38404B)

// Semantic & Reader Themes
val OliveUnlocked = Color(0xFF2E6F4E)
val OliveUnlockedBg = Color(0xFFDDF0E5)
val TerracottaLocked = Color(0xFF9E3B33)
val TerracottaLockedBg = Color(0xFFF9DFDC)

val SepiaBg = Color(0xFFF4EAD5)
val SepiaInk = Color(0xFF3B2F23)
val SepiaInkMuted = Color(0xFF705F4C)

val HighlightTintsLight = listOf(
    Color(0xFFFDF0B5), // Soft Saffron
    Color(0xFFDDF1D8), // Sage Wash
    Color(0xFFDCEAFB), // Sky Mist
    Color(0xFFF9DCD9), // Rose Clay
)

val HighlightTintsDark = listOf(
    Color(0xFF4D4219),
    Color(0xFF1E4027),
    Color(0xFF1D354F),
    Color(0xFF4E2321),
)

data class StreakStageStyle(
    val container: Color,
    val accent: Color,
    val onContainer: Color,
    val stageIndex: Int,
    val totalStages: Int,
    val progressFraction: Float = 0f,
)

object StreakPalette {
    val lightStops: List<Triple<Color, Color, Color>> = listOf(
        // 0: Soft Yellow (start)
        Triple(Color(0xFFFFF3B0), Color(0xFFB8860B), Color(0xFF4A3700)),
        // 1: Sunlit Gold
        Triple(Color(0xFFFFE28A), Color(0xFFD48806), Color(0xFF4A2E00)),
        // 2: Warm Amber
        Triple(Color(0xFFFFD07B), Color(0xFFE06D10), Color(0xFF4D2200)),
        // 3: Flame Orange
        Triple(Color(0xFFFFBA82), Color(0xFFD94E1F), Color(0xFF4F1704)),
        // 4: Blaze Coral Red
        Triple(Color(0xFFFFA9A3), Color(0xFFC62F2F), Color(0xFF4D0D0D)),
        // 5: Deep Crimson
        Triple(Color(0xFFF3B0C8), Color(0xFFA31B5B), Color(0xFF470826)),
        // 6: Royal Violet (end stage)
        Triple(Color(0xFFD9C2F5), Color(0xFF5B2D9E), Color(0xFF240D4A)),
    )

    val darkStops: List<Triple<Color, Color, Color>> = listOf(
        // 0: Soft Yellow (start)
        Triple(Color(0xFF3D3410), Color(0xFFFFE066), Color(0xFFFFF3B0)),
        // 1: Sunlit Gold
        Triple(Color(0xFF47330E), Color(0xFFFFC53D), Color(0xFFFFE7A3)),
        // 2: Warm Amber
        Triple(Color(0xFF4F2B0E), Color(0xFFFF9E3D), Color(0xFFFFD8A8)),
        // 3: Flame Orange
        Triple(Color(0xFF54210F), Color(0xFFFF7A45), Color(0xFFFFCBB5)),
        // 4: Blaze Coral Red
        Triple(Color(0xFF561A1A), Color(0xFFFF5C5C), Color(0xFFFFC4C4)),
        // 5: Deep Crimson
        Triple(Color(0xFF4F1432), Color(0xFFF25C9B), Color(0xFFFFD0E4)),
        // 6: Royal Violet (end stage)
        Triple(Color(0xFF321B57), Color(0xFFB78CFF), Color(0xFFE9DBFF)),
    )

    fun stageIndexFor(streakDays: Int): Int = when {
        streakDays <= 0 -> 0
        streakDays <= 2 -> 1
        streakDays <= 6 -> 2
        streakDays <= 13 -> 3
        streakDays <= 20 -> 4
        streakDays <= 29 -> 5
        else -> 6
    }

    fun accentColors(isDark: Boolean): List<Color> =
        (if (isDark) darkStops else lightStops).map { it.second }

    fun styleFor(streakDays: Int, isDark: Boolean): StreakStageStyle {
        val stops = if (isDark) darkStops else lightStops
        val lastIdx = stops.lastIndex
        val clamped = streakDays.coerceIn(0, 30)
        val progress = clamped / 30f
        val scaled = progress * lastIdx
        val lowIdx = scaled.toInt().coerceIn(0, lastIdx)
        val highIdx = (lowIdx + 1).coerceIn(0, lastIdx)
        val frac = (scaled - lowIdx).coerceIn(0f, 1f)

        val low = stops[lowIdx]
        val high = stops[highIdx]
        return StreakStageStyle(
            container = androidx.compose.ui.graphics.lerp(low.first, high.first, frac),
            accent = androidx.compose.ui.graphics.lerp(low.second, high.second, frac),
            onContainer = androidx.compose.ui.graphics.lerp(low.third, high.third, frac),
            stageIndex = stageIndexFor(streakDays),
            totalStages = stops.size,
            progressFraction = progress,
        )
    }
}


