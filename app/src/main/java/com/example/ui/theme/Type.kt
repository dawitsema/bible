package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
)

val LiterataFamily = FontFamily(
    Font(R.font.literata, FontWeight.Normal),
)

val NotoSansEthiopicFamily = FontFamily(
    Font(R.font.noto_sans_ethiopic, FontWeight.Normal),
)

val NotoSerifEthiopicFamily = FontFamily(
    Font(R.font.noto_serif_ethiopic, FontWeight.Normal),
)

val AbyssinicaSilFamily = FontFamily(
    Font(R.font.abyssinica_sil, FontWeight.Normal),
)

val PlayfairDisplayFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
)

val LoraFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
)

val RobotoMonoFamily = FontFamily(
    Font(R.font.roboto_mono, FontWeight.Normal),
)

/**
 * Curated reading font options combining full Ethiopic (Ge'ez) typefaces for Amharic
 * Scripture with matching editorial/classic Latin typefaces for numbers & English text.
 */
enum class ReaderFontStyle(
    val key: String,
    val labelEn: String,
    val labelAm: String,
    val sampleText: String,
    @FontRes val ethiopicFontRes: Int,
    @FontRes val latinFontRes: Int,
    val ethiopicFamily: FontFamily,
    val latinFamily: FontFamily,
) {
    NOTO_SANS(
        key = "noto_sans",
        labelEn = "Sans",
        labelAm = "ሳንስ",
        sampleText = "አአ",
        ethiopicFontRes = R.font.noto_sans_ethiopic,
        latinFontRes = R.font.plus_jakarta_sans,
        ethiopicFamily = NotoSansEthiopicFamily,
        latinFamily = PlusJakartaSansFamily,
    ),
    NOTO_SERIF(
        key = "noto_serif",
        labelEn = "Serif",
        labelAm = "ሴሪፍ",
        sampleText = "አአ",
        ethiopicFontRes = R.font.noto_serif_ethiopic,
        latinFontRes = R.font.literata,
        ethiopicFamily = NotoSerifEthiopicFamily,
        latinFamily = LiterataFamily,
    ),
    ABYSSINICA(
        key = "abyssinica",
        labelEn = "Abyssinica",
        labelAm = "አቢሲኒካ",
        sampleText = "አአ",
        ethiopicFontRes = R.font.abyssinica_sil,
        latinFontRes = R.font.abyssinica_sil,
        ethiopicFamily = AbyssinicaSilFamily,
        latinFamily = AbyssinicaSilFamily,
    ),
    LORA(
        key = "lora",
        labelEn = "Lora",
        labelAm = "ሎራ",
        sampleText = "Aa",
        ethiopicFontRes = R.font.noto_serif_ethiopic,
        latinFontRes = R.font.lora,
        ethiopicFamily = NotoSerifEthiopicFamily,
        latinFamily = LoraFamily,
    ),
    PLAYFAIR(
        key = "playfair",
        labelEn = "Playfair",
        labelAm = "ፕሌይፌር",
        sampleText = "Aa",
        ethiopicFontRes = R.font.abyssinica_sil,
        latinFontRes = R.font.playfair_display,
        ethiopicFamily = AbyssinicaSilFamily,
        latinFamily = PlayfairDisplayFamily,
    ),
    MONO(
        key = "mono",
        labelEn = "Mono",
        labelAm = "ሞኖ",
        sampleText = "Aa",
        ethiopicFontRes = R.font.noto_sans_ethiopic,
        latinFontRes = R.font.roboto_mono,
        ethiopicFamily = NotoSansEthiopicFamily,
        latinFamily = RobotoMonoFamily,
    );

    fun localizedLabel(uiLanguage: String): String = if (uiLanguage == "am") labelAm else labelEn

    companion object {
        fun fromKey(key: String?): ReaderFontStyle =
            entries.firstOrNull { it.key == key } ?: NOTO_SANS
    }
}

fun containsEthiopic(text: String): Boolean =
    text.any { ch -> ch in '\u1200'..'\u137F' }

fun scriptureFontFor(
    languageOrText: String,
    fontStyle: ReaderFontStyle = ReaderFontStyle.NOTO_SANS,
): FontFamily =
    if (languageOrText == "am" || containsEthiopic(languageOrText)) {
        fontStyle.ethiopicFamily
    } else {
        fontStyle.latinFamily
    }

@FontRes
fun scriptureFontResFor(
    languageOrText: String,
    fontStyle: ReaderFontStyle = ReaderFontStyle.NOTO_SANS,
): Int =
    if (languageOrText == "am" || containsEthiopic(languageOrText)) {
        fontStyle.ethiopicFontRes
    } else {
        fontStyle.latinFontRes
    }

fun uiFontFor(uiLanguage: String): FontFamily =
    if (uiLanguage == "am") NotoSansEthiopicFamily else PlusJakartaSansFamily

fun buildAppTypography(uiLanguage: String): Typography {
    val uiFont = uiFontFor(uiLanguage)
    val displayFont = if (uiLanguage == "am") NotoSansEthiopicFamily else LiterataFamily
    return Typography(
        headlineMedium = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 34.sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 29.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 28.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = uiFont,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        ),
    )
}
