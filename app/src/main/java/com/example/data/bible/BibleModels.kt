package com.example.data.bible

data class TranslationInfo(
    val id: String,
    val dbFileName: String,
    val name: String,
    val shortName: String,
    val language: String,
    val copyright: String,
    val licenseNotice: String,
    val testamentCoverage: String, // "NT" or "OT_NT"
    val bookCount: Int,
    val chapterCount: Int,
    val verseCount: Int,
    val source: String = SOURCE_BUNDLED, // "BUNDLED", "API_BIBLE", "OPEN_BIBLE"
    val remoteId: String? = null,
    val isCachedOffline: Boolean = true,
    val languageName: String = "",
    val licenseUrl: String? = null,
) {
    val isRemote: Boolean get() = source != SOURCE_BUNDLED

    val isPinnedPriority: Boolean
        get() = id == ID_AMH_1954 || id == ID_AMH_NASV || run {
            val hay = "$id ${remoteId.orEmpty()} $name $shortName $languageName".lowercase()
            language == "am" ||
                hay.contains("nasv") ||
                hay.contains("amh") ||
                hay.contains("amharic") ||
                hay.contains("አማርኛ") ||
                hay.contains("1954") ||
                hay.contains("1962") ||
                hay.contains("hsab")
        }

    fun pinnedRank(): Int {
        if (id == ID_AMH_1954) return 0
        if (id == ID_AMH_NASV) return 1
        if (!isPinnedPriority) return 10
        val hay = "$shortName $name ${remoteId.orEmpty()} $id".lowercase()
        return when {
            hay.contains("1954") || hay.contains("hsab") || hay.contains("haile") -> 0
            hay.contains("nasv") || hay.contains("መደበኛ") -> 1
            hay.contains("1962") || hay.contains("amh") -> 2
            else -> 3
        }
    }

    companion object {
        const val ID_AMH_1954 = "amh_1954"
        const val ID_AMH_NASV = "apibible_nasv"
        val ALLOWED_AMHARIC_IDS: Set<String> = setOf(ID_AMH_1954, ID_AMH_NASV)

        const val SOURCE_BUNDLED = "BUNDLED"
        const val SOURCE_API_BIBLE = "API_BIBLE"
        const val SOURCE_OPEN_BIBLE = "OPEN_BIBLE"
        const val SOURCE_GET_BIBLE = "GET_BIBLE"
        const val SOURCE_BOLLS_LIFE = "BOLLS_LIFE"

        fun sortPinnedFirst(list: List<TranslationInfo>): List<TranslationInfo> =
            list.sortedWith(
                compareBy<TranslationInfo>(
                    { it.pinnedRank() },
                    { if (it.source == SOURCE_API_BIBLE) 1 else 0 },
                    { -it.bookCount },
                    { it.name.lowercase() },
                )
            )
    }
}

data class BibleBook(
    val bookNumber: Int,
    val usfmCode: String,
    val testament: String, // "OT" or "NT"
    val nameEn: String,
    val nameAm: String,
    val chapterCount: Int,
) {
    fun localizedName(uiLanguage: String): String =
        if (uiLanguage == "am") nameAm else nameEn
}

data class BibleVerse(
    val id: Long,
    val bookCode: String,
    val chapter: Int,
    val verse: Int,
    val verseLabel: String,
    val text: String,
    val heading: String?,
)

data class SearchResult(
    val translationId: String,
    val bookCode: String,
    val bookNameEn: String,
    val bookNameAm: String,
    val chapter: Int,
    val verse: Int,
    val verseLabel: String,
    val text: String,
)

data class ChapterRef(
    val bookCode: String,
    val chapter: Int,
)

data class CrossTranslationVerse(
    val translation: TranslationInfo,
    val verse: BibleVerse?,
)
