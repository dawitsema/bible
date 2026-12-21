package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.data.bible.BibleVerse

data class FocusGradientPalette(
    val topLight: Color,
    val bottomLight: Color,
    val topDark: Color,
    val bottomDark: Color,
    @DrawableRes val imageResId: Int? = null,
)

data class ReelVerseItem(
    val translationId: String,
    val translationLanguage: String,
    val bookCode: String,
    val bookNameEn: String,
    val bookNameAm: String,
    val chapter: Int,
    val isFallbackTranslation: Boolean,
    val verse: BibleVerse,
    val globalIndex: Int,
    val totalCount: Int,
    val backgroundPalette: FocusGradientPalette,
)

object FocusBackgrounds {
    /**
     * 8 curated atmospheric scenic photo backgrounds paired with soft tint palettes
     * so Scripture stays calm, luminous, and effortlessly legible across Light, Sepia, and Dark themes.
     */
    val all: List<FocusGradientPalette> = listOf(
        // Highlands Dawn
        FocusGradientPalette(
            topLight = Color(0xFFEBD9C5),
            bottomLight = Color(0xFFF6EFE6),
            topDark = Color(0xFF28201B),
            bottomDark = Color(0xFF171311),
            imageResId = R.drawable.img_bg_highlands_dawn,
        ),
        // Still Lake
        FocusGradientPalette(
            topLight = Color(0xFFD5E1E4),
            bottomLight = Color(0xFFF3EFE8),
            topDark = Color(0xFF1A2528),
            bottomDark = Color(0xFF121618),
            imageResId = R.drawable.img_bg_still_lake,
        ),
        // Olive Grove
        FocusGradientPalette(
            topLight = Color(0xFFDDE3D2),
            bottomLight = Color(0xFFF5F1E8),
            topDark = Color(0xFF1F261A),
            bottomDark = Color(0xFF141712),
            imageResId = R.drawable.img_bg_olive_grove,
        ),
        // Forest Canopy
        FocusGradientPalette(
            topLight = Color(0xFFD0DDD3),
            bottomLight = Color(0xFFF2EFE7),
            topDark = Color(0xFF18241C),
            bottomDark = Color(0xFF111613),
            imageResId = R.drawable.img_bg_forest_canopy,
        ),
        // Ocean Sunrise
        FocusGradientPalette(
            topLight = Color(0xFFE6D6CF),
            bottomLight = Color(0xFFF7F1E9),
            topDark = Color(0xFF2A2120),
            bottomDark = Color(0xFF161314),
            imageResId = R.drawable.img_bg_ocean_sunrise,
        ),
        // Desert Dusk
        FocusGradientPalette(
            topLight = Color(0xFFE8D5BE),
            bottomLight = Color(0xFFF6EFE4),
            topDark = Color(0xFF2B2016),
            bottomDark = Color(0xFF17120E),
            imageResId = R.drawable.img_bg_desert_dusk,
        ),
        // Starry Hills
        FocusGradientPalette(
            topLight = Color(0xFFD8DAE6),
            bottomLight = Color(0xFFF3EFEA),
            topDark = Color(0xFF1B1D29),
            bottomDark = Color(0xFF111218),
            imageResId = R.drawable.img_bg_starry_hills,
        ),
        // Golden Meadow
        FocusGradientPalette(
            topLight = Color(0xFFECE2C4),
            bottomLight = Color(0xFFF7F3E8),
            topDark = Color(0xFF272216),
            bottomDark = Color(0xFF16140F),
            imageResId = R.drawable.img_bg_golden_meadow,
        ),
    )

    /**
     * Rotates through all 8 curated palettes using step=3 (coprime to 8),
     * guaranteeing consecutive verses never display the same backdrop back-to-back.
     */
    fun forVerse(bookCode: String, chapter: Int, globalIndex: Int): FocusGradientPalette {
        val seed = (bookCode.hashCode() * 31 + chapter * 7) and 0x7fffffff
        val idx = (seed + globalIndex * 3) % all.size
        return all[idx]
    }
}
