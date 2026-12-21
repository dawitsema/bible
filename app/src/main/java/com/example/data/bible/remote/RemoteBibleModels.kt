package com.example.data.bible.remote

import com.example.data.bible.TranslationInfo

enum class BibleLanguageFilter(
    val id: String,
    val labelEn: String,
    val labelAm: String,
) {
    ALL("all", "All", "ሁሉም"),
    AMHARIC("amh", "Amharic", "አማርኛ"),
    OROMO("orm", "Oromo / MacQul", "ኦሮምኛ / MacQul"),
    WOLAYTTA("wal", "Wolaytta", "ወላይትኛ"),
    KAMBAATA("ktb", "Kambaata", "ከምባትኛ"),
    SEBAT_BET("sgw", "Sebat Bet (ሰባትቤት)", "ሰባትቤት ጉራጌኛ"),
    SIDAMO("sid", "Sidamo", "ሲዳምኛ"),
    TIGRIGNA("tir", "Tigrigna", "ትግርኛ"),
    OTHER_LOCAL("other_eth", "Other Ethiopian", "ሌሎች የኢትዮጵያ ቋንቋዎች"),
    ENGLISH("eng", "English (NIV / AMP / KJV)", "እንግሊዝኛ (NIV / AMP / KJV)");

    fun localizedLabel(uiLang: String): String = if (uiLang == "am") labelAm else labelEn
}

data class RemoteTranslationItem(
    val id: String, // e.g., "apibible_<remoteId>" or "openbible_<remoteId>"
    val remoteId: String,
    val source: String, // TranslationInfo.SOURCE_API_BIBLE or SOURCE_OPEN_BIBLE
    val name: String,
    val localName: String,
    val shortName: String,
    val languageCode: String, // normalized e.g. "amh", "orm", "eng"
    val languageName: String,
    val filterGroup: BibleLanguageFilter,
    val description: String,
    val copyright: String,
    val testamentCoverage: String, // "OT_NT" or "NT"
    val bookCount: Int,
    val chapterCount: Int,
    val licenseUrl: String? = null,
    val isPriorityMatch: Boolean = false,
) {
    fun toTranslationInfo(): TranslationInfo = TranslationInfo(
        id = id,
        dbFileName = "",
        name = localName.ifBlank { name },
        shortName = shortName.ifBlank { remoteId.take(6).uppercase() },
        language = if (languageCode == "amh" || languageCode == "am") "am" else languageCode,
        copyright = copyright.ifBlank {
            if (source == TranslationInfo.SOURCE_OPEN_BIBLE) "Open License" else "API.Bible"
        },
        licenseNotice = description.ifBlank { copyright },
        testamentCoverage = testamentCoverage,
        bookCount = bookCount,
        chapterCount = chapterCount,
        verseCount = 0,
        source = source,
        remoteId = remoteId,
        isCachedOffline = false,
        languageName = languageName,
        licenseUrl = licenseUrl,
    )
}

data class BibleDownloadState(
    val translationId: String,
    val isDownloading: Boolean = false,
    val completedChapters: Int = 0,
    val totalChapters: Int = 1_189,
    val currentBookName: String = "",
    val upstreamRequests: Int = 0,
    val cacheHits: Int = 0,
    val errorMessage: String? = null,
    val isComplete: Boolean = false,
) {
    val progressFraction: Float
        get() = if (totalChapters <= 0) 0f else (completedChapters.toFloat() / totalChapters).coerceIn(0f, 1f)
}

data class RemoteBibleCatalogState(
    val isLoading: Boolean = false,
    val apiBibleConfigured: Boolean = false,
    val apiBibleMonthlyUsed: Int = 0,
    val apiBibleMonthlyLimit: Int = API_BIBLE_MONTHLY_LIMIT,
    val apiBibleStatus: String? = null,
    val openBibleStatus: String? = null,
    val items: List<RemoteTranslationItem> = emptyList(),
    val enabledIds: Set<String> = emptySet(),
    val cachedChapterCounts: Map<String, Int> = emptyMap(),
    val downloads: Map<String, BibleDownloadState> = emptyMap(),
    val errorMessage: String? = null,
    val lastUpdatedEpochMs: Long = 0L,
) {
    companion object {
        const val API_BIBLE_MONTHLY_LIMIT = 5_000
    }
}

object EthiopianLanguageMatcher {

    val AMHARIC_CODES = setOf("amh", "am")
    val OROMO_CODES = setOf("orm", "om", "gaz", "hae", "gax", "orc")
    val WOLAYTTA_CODES = setOf("wal")
    val KAMBAATA_CODES = setOf("ktb")
    val SEBAT_BET_CODES = setOf("sgw", "gru", "zay", "stv")
    val SIDAMO_CODES = setOf("sid")
    val TIGRIGNA_CODES = setOf("tir", "ti")
    val ENGLISH_CODES = setOf("eng", "en")

    val OTHER_ETHIOPIAN_CODES = setOf(
        "som", "so", "aar", "aa", "hdy", "gmv", "gof", "drs", "kbr",
        "bcq", "dwr", "kxc", "guk", "bji", "amf", "mym", "muz", "nus",
        "anu", "wti", "bwo", "mdy", "mdx", "bst", "kqy", "mpe", "myf",
        "aiw", "suq", "gez", "bej", "ssy", "xan", "awn", "byn", "tig",
        "kxh", "gdl", "lgg", "nrb", "she", "alw", "kqz", "oyb", "doz",
        "mgw", "tsb", "dsh", "yar", "xom", "kzc", "muh", "gmz", "nwb",
    )

    val ALL_ETHIOPIAN_CODES: Set<String> = AMHARIC_CODES +
        OROMO_CODES +
        WOLAYTTA_CODES +
        KAMBAATA_CODES +
        SEBAT_BET_CODES +
        SIDAMO_CODES +
        TIGRIGNA_CODES +
        OTHER_ETHIOPIAN_CODES

    private val PRIORITY_ENGLISH_TOKENS = listOf(
        "new international version",
        "niv",
        "amplified",
        "amp",
        "king james",
        "kjv",
        "world english bible",
        "american standard",
    )

    fun classify(isoCode: String, name: String, languageName: String): BibleLanguageFilter? {
        val code = isoCode.trim().lowercase()
        val haystack = "$name $languageName".lowercase()
        return when {
            code in AMHARIC_CODES || haystack.contains("amharic") || haystack.contains("አማርኛ") ->
                BibleLanguageFilter.AMHARIC
            code in OROMO_CODES || haystack.contains("oromo") || haystack.contains("macaafa") ||
                haystack.contains("macqul") || haystack.contains("ኦሮም") ->
                BibleLanguageFilter.OROMO
            code in WOLAYTTA_CODES || haystack.contains("wolaytt") || haystack.contains("wolaitta") ||
                haystack.contains("welayta") || haystack.contains("ወላይት") ->
                BibleLanguageFilter.WOLAYTTA
            code in KAMBAATA_CODES || haystack.contains("kambaat") || haystack.contains("kambata") ||
                haystack.contains("ከምባት") ->
                BibleLanguageFilter.KAMBAATA
            code in SEBAT_BET_CODES || haystack.contains("sebat bet") || haystack.contains("sebatbet") ||
                haystack.contains("gurage") || haystack.contains("ሰባት") || haystack.contains("ጉራጌ") ->
                BibleLanguageFilter.SEBAT_BET
            code in SIDAMO_CODES || haystack.contains("sidamo") || haystack.contains("sidaam") ||
                haystack.contains("ሲዳም") ->
                BibleLanguageFilter.SIDAMO
            code in TIGRIGNA_CODES || haystack.contains("tigrigna") || haystack.contains("tigrinya") ||
                haystack.contains("ትግር") ->
                BibleLanguageFilter.TIGRIGNA
            code in OTHER_ETHIOPIAN_CODES || haystack.contains("ethiop") || haystack.contains("hadiyya") ||
                haystack.contains("gamo") || haystack.contains("gofa") || haystack.contains("gedeo") ||
                haystack.contains("dawro") || haystack.contains("kafa") || haystack.contains("afar") ||
                haystack.contains("silte") || haystack.contains("ge'ez") || haystack.contains("geez") ->
                BibleLanguageFilter.OTHER_LOCAL
            code in ENGLISH_CODES -> {
                if (PRIORITY_ENGLISH_TOKENS.any { haystack.contains(it) }) {
                    BibleLanguageFilter.ENGLISH
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun isPriorityVersion(item: RemoteTranslationItem): Boolean {
        val text = "${item.name} ${item.localName} ${item.shortName} ${item.description}".lowercase()
        return when (item.filterGroup) {
            BibleLanguageFilter.AMHARIC ->
                text.contains("1954") || text.contains("1962") || text.contains("1994") ||
                    text.contains("haile") || text.contains("hsab") ||
                    text.contains("nasv") || text.contains("standard") ||
                    text.contains("መደበኛ") || item.bookCount >= 66
            BibleLanguageFilter.ENGLISH ->
                text.contains("niv") || text.contains("new international") ||
                    text.contains("amp") || text.contains("amplified") ||
                    text.contains("kjv") || text.contains("king james")
            BibleLanguageFilter.OROMO ->
                text.contains("macaafa") || text.contains("macqul") || text.contains("qulqulluu") ||
                    text.contains("oromo")
            BibleLanguageFilter.WOLAYTTA,
            BibleLanguageFilter.KAMBAATA,
            BibleLanguageFilter.SEBAT_BET,
            BibleLanguageFilter.SIDAMO,
            -> true
            else -> false
        }
    }

    fun isPinned(item: RemoteTranslationItem): Boolean {
        if (item.filterGroup == BibleLanguageFilter.AMHARIC) return true
        val text = "${item.name} ${item.localName} ${item.shortName} ${item.remoteId} ${item.description}".lowercase()
        return text.contains("nasv") ||
            text.contains("amh1954") ||
            text.contains("amh1962") ||
            text.contains("hsab") ||
            text.contains("amharic") ||
            text.contains("አማርኛ")
    }

    private fun pinnedSubRank(item: RemoteTranslationItem): Int {
        if (!isPinned(item)) return 10
        val text = "${item.shortName} ${item.name} ${item.localName} ${item.remoteId} ${item.id}".lowercase()
        return when {
            item.id == TranslationInfo.ID_AMH_1954 ||
                text.contains("1954") || text.contains("hsab") || text.contains("haile") -> 0
            item.id == TranslationInfo.ID_AMH_NASV ||
                text.contains("nasv") || text.contains("መደበኛ") -> 1
            text.contains("1962") || text.contains("amh") -> 2
            else -> 3
        }
    }

    fun sortCatalog(items: List<RemoteTranslationItem>): List<RemoteTranslationItem> {
        val groupRank = mapOf(
            BibleLanguageFilter.AMHARIC to 0,
            BibleLanguageFilter.OROMO to 1,
            BibleLanguageFilter.WOLAYTTA to 2,
            BibleLanguageFilter.KAMBAATA to 3,
            BibleLanguageFilter.SEBAT_BET to 4,
            BibleLanguageFilter.SIDAMO to 5,
            BibleLanguageFilter.TIGRIGNA to 6,
            BibleLanguageFilter.OTHER_LOCAL to 7,
            BibleLanguageFilter.ENGLISH to 8,
            BibleLanguageFilter.ALL to 9,
        )
        return items.sortedWith(
            compareBy<RemoteTranslationItem>(
                { if (isPinned(it)) 0 else 1 },
                { pinnedSubRank(it) },
                { groupRank[it.filterGroup] ?: 99 },
                { if (it.source == TranslationInfo.SOURCE_API_BIBLE) 1 else 0 },
                { if (it.isPriorityMatch) 0 else 1 },
                { -it.bookCount },
                { it.name.lowercase() },
            )
        )
    }
}

/**
 * The app's two curated, permanently pinned Amharic Bibles:
 *  1) 1954 Amharic Bible (keyless open sources: GetBible v2 -> Bolls Life -> HelloAO)
 *  2) NASV — New Amharic Standard Version (API.Bible)
 */
object TwoBibleCatalog {
    val AMH_1954_ITEM = RemoteTranslationItem(
        id = TranslationInfo.ID_AMH_1954,
        remoteId = "amharic",
        source = TranslationInfo.SOURCE_GET_BIBLE,
        name = "1954 Amharic Bible",
        localName = "1954 የአማርኛ መጽሐፍ ቅዱስ",
        shortName = "1954",
        languageCode = "amh",
        languageName = "Amharic",
        filterGroup = BibleLanguageFilter.AMHARIC,
        description = "Full 66-book 1954 Amharic edition • Free open sources (GetBible / Bolls Life / Open License)",
        copyright = "1954 Amharic • Open Access",
        testamentCoverage = "OT_NT",
        bookCount = 66,
        chapterCount = 1189,
        isPriorityMatch = true,
    )

    const val NASV_API_BIBLE_ID = "1e917eb2e5eb39ef-01"

    val AMH_NASV_ITEM = RemoteTranslationItem(
        id = TranslationInfo.ID_AMH_NASV,
        remoteId = NASV_API_BIBLE_ID,
        source = TranslationInfo.SOURCE_API_BIBLE,
        name = "New Amharic Standard Version (NASV)",
        localName = "አዲሱ መደበኛ ትርጉም (NASV)",
        shortName = "NASV",
        languageCode = "amh",
        languageName = "Amharic",
        filterGroup = BibleLanguageFilter.AMHARIC,
        description = "Full 66-book New Amharic Standard Version (ID: $NASV_API_BIBLE_ID) • Cached once on Firebase + offline JSON",
        copyright = "Biblica / API.Bible",
        testamentCoverage = "OT_NT",
        bookCount = 66,
        chapterCount = 1189,
        isPriorityMatch = true,
    )

    val ALL_ITEMS: List<RemoteTranslationItem> = listOf(AMH_1954_ITEM, AMH_NASV_ITEM)

    fun toTranslationInfos(
        cachedCounts: Map<String, Int> = emptyMap(),
    ): List<TranslationInfo> = ALL_ITEMS.map { item ->
        item.toTranslationInfo().copy(
            isCachedOffline = (cachedCounts[item.id] ?: 0) > 0,
        )
    }

    fun isNasvMatch(item: RemoteTranslationItem): Boolean {
        val hay = "${item.id} ${item.remoteId} ${item.name} ${item.localName} ${item.shortName} ${item.description}".lowercase()
        return hay.contains("nasv") ||
            hay.contains("new amharic standard") ||
            hay.contains("አዲሱ መደበኛ") ||
            (item.filterGroup == BibleLanguageFilter.AMHARIC && hay.contains("standard"))
    }

    fun findBestNasv(apiItems: List<RemoteTranslationItem>): RemoteTranslationItem? {
        val amharic = apiItems.filter { it.filterGroup == BibleLanguageFilter.AMHARIC }
        return amharic.firstOrNull { isNasvMatch(it) }
            ?: apiItems.firstOrNull { isNasvMatch(it) }
            ?: amharic.maxByOrNull { it.bookCount }
    }

    fun isAmharic1954Match(item: RemoteTranslationItem): Boolean {
        val hay = "${item.id} ${item.remoteId} ${item.name} ${item.localName} ${item.shortName} ${item.description}".lowercase()
        if (item.filterGroup != BibleLanguageFilter.AMHARIC) return false
        if (isNasvMatch(item)) return false
        return hay.contains("1954") ||
            hay.contains("1962") ||
            hay.contains("hsab") ||
            hay.contains("haile") ||
            hay.contains("amharic") ||
            hay.contains("አማርኛ")
    }

    fun pickBest1954(candidates: List<RemoteTranslationItem>): RemoteTranslationItem? {
        val matches = candidates.filter { isAmharic1954Match(it) }
        return matches.sortedWith(
            compareBy<RemoteTranslationItem>(
                {
                    val hay = "${it.name} ${it.localName} ${it.shortName} ${it.remoteId} ${it.description}".lowercase()
                    when {
                        hay.contains("1954") || hay.contains("hsab") || hay.contains("haile") -> 0
                        hay.contains("1962") -> 1
                        else -> 2
                    }
                },
                { -it.bookCount },
                {
                    when (it.source) {
                        TranslationInfo.SOURCE_GET_BIBLE -> 0
                        TranslationInfo.SOURCE_BOLLS_LIFE -> 1
                        TranslationInfo.SOURCE_OPEN_BIBLE -> 2
                        else -> 3
                    }
                },
            )
        ).firstOrNull()
    }
}

