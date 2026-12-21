package com.example.data.bible.remote

import com.example.data.bible.BibleBook
import com.example.data.bible.BibleVerse
import com.example.data.bible.TranslationInfo
import com.example.domain.CanonicalBibleCatalog
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keyless client for GetBible v2 (`api.getbible.net/v2`) surfacing free open-license Bibles
 * including historical Amharic (1954/1962) and other Ethiopian/English versions when indexed.
 */
class GetBibleService(
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun fetchCatalog(): Result<List<RemoteTranslationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = fetchJsonString("$baseUrl/translations.json")
            parseGetBibleCatalog(raw)
        }
    }

    suspend fun fetchChapterVerses(
        abbreviation: String,
        bookCode: String,
        chapter: Int,
    ): Result<List<BibleVerse>> = withContext(Dispatchers.IO) {
        runCatching {
            val bookNumber = CanonicalBibleCatalog.byCode[bookCode.uppercase()]?.bookNumber
                ?: throw IllegalArgumentException("Unknown book code: $bookCode")
            val abbr = URLEncoder.encode(abbreviation.lowercase(), "UTF-8")
            val raw = fetchJsonString("$baseUrl/$abbr/$bookNumber/$chapter.json")
            parseGetBibleChapter(raw, bookCode.uppercase(), chapter)
        }
    }

    /**
     * Downloads the entire translation in a single JSON request (`/{abbr}.json`) so the
     * device saves every book and chapter locally once instead of making 1,189 requests.
     */
    suspend fun fetchFullBible(
        abbreviation: String,
    ): Result<Map<Pair<String, Int>, List<BibleVerse>>> = withContext(Dispatchers.IO) {
        runCatching {
            val abbr = URLEncoder.encode(abbreviation.lowercase(), "UTF-8")
            val raw = fetchJsonString("$baseUrl/$abbr.json", readTimeoutMs = FULL_BIBLE_READ_TIMEOUT_MS)
            parseGetBibleFullBible(raw)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.getbible.net/v2"
        private val BUNDLED_ABBRS = setOf("kjv", "web")

        fun parseGetBibleCatalog(rawJson: String): List<RemoteTranslationItem> {
            val root = JSONObject(rawJson)
            val results = mutableListOf<RemoteTranslationItem>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val abbr = obj.optString("abbreviation", key).trim().lowercase()
                if (abbr.isEmpty() || abbr in BUNDLED_ABBRS) continue
                val name = obj.optString("translation").ifBlank { abbr.uppercase() }.trim()
                val desc = obj.optString("description").trim()
                val langCode = obj.optString("lang").trim().lowercase()
                val langName = obj.optString("language").trim()
                val filterGroup = EthiopianLanguageMatcher.classify(
                    isoCode = langCode,
                    name = "$name $desc $abbr",
                    languageName = langName,
                ) ?: continue
                val item = RemoteTranslationItem(
                    id = "getbible_$abbr",
                    remoteId = abbr,
                    source = TranslationInfo.SOURCE_GET_BIBLE,
                    name = name,
                    localName = name,
                    shortName = abbr.uppercase().take(10),
                    languageCode = if (langCode.isNotEmpty()) langCode else filterGroup.id,
                    languageName = langName.ifBlank { filterGroup.labelEn },
                    filterGroup = filterGroup,
                    description = desc.ifBlank { "Free open-license text (GetBible)" },
                    copyright = "GetBible • Open Access",
                    testamentCoverage = "OT_NT",
                    bookCount = 66,
                    chapterCount = 1189,
                )
                results.add(item.copy(isPriorityMatch = EthiopianLanguageMatcher.isPriorityVersion(item)))
            }
            return EthiopianLanguageMatcher.sortCatalog(results)
        }

        fun parseGetBibleChapter(
            rawJson: String,
            bookCode: String,
            chapter: Int,
        ): List<BibleVerse> {
            val versesArr = JSONObject(rawJson).optJSONArray("verses") ?: return emptyList()
            val results = mutableListOf<BibleVerse>()
            for (i in 0 until versesArr.length()) {
                val obj = versesArr.optJSONObject(i) ?: continue
                val num = obj.optInt("verse", i + 1)
                val text = stripInlineHtml(obj.optString("text", ""))
                if (text.isNotEmpty()) {
                    results.add(
                        BibleVerse(
                            id = (chapter * 10_000L) + (num * 10L) + i,
                            bookCode = bookCode,
                            chapter = chapter,
                            verse = num,
                            verseLabel = num.toString(),
                            text = text,
                            heading = null,
                        )
                    )
                }
            }
            return results
        }

        fun parseGetBibleFullBible(rawJson: String): Map<Pair<String, Int>, List<BibleVerse>> {
            val root = JSONObject(rawJson)
            val booksArr = root.optJSONArray("books") ?: return emptyMap()
            val byNumber = CanonicalBibleCatalog.books.associateBy { it.bookNumber }
            val result = linkedMapOf<Pair<String, Int>, List<BibleVerse>>()
            for (b in 0 until booksArr.length()) {
                val bookObj = booksArr.optJSONObject(b) ?: continue
                val bookNumber = bookObj.optInt("nr", -1)
                val bookCode = byNumber[bookNumber]?.usfmCode ?: continue
                val chaptersArr = bookObj.optJSONArray("chapters") ?: continue
                for (c in 0 until chaptersArr.length()) {
                    val chObj = chaptersArr.optJSONObject(c) ?: continue
                    val chapterNum = chObj.optInt("chapter", -1)
                    if (chapterNum <= 0) continue
                    val versesArr = chObj.optJSONArray("verses") ?: continue
                    val verses = ArrayList<BibleVerse>(versesArr.length())
                    for (v in 0 until versesArr.length()) {
                        val vObj = versesArr.optJSONObject(v) ?: continue
                        val num = vObj.optInt("verse", v + 1)
                        val text = stripInlineHtml(vObj.optString("text", ""))
                        if (text.isNotEmpty()) {
                            verses.add(
                                BibleVerse(
                                    id = (chapterNum * 10_000L) + (num * 10L) + v,
                                    bookCode = bookCode,
                                    chapter = chapterNum,
                                    verse = num,
                                    verseLabel = num.toString(),
                                    text = text,
                                    heading = null,
                                )
                            )
                        }
                    }
                    if (verses.isNotEmpty()) {
                        result[bookCode to chapterNum] = verses
                    }
                }
            }
            return result
        }
    }
}

/**
 * Keyless client for Bolls Life (`bolls.life`) surfacing Amharic (incl. 1954/1962 editions),
 * Oromo, Tigrigna, and other free translations. Fetches only the single chapter requested
 * by the user and caches locally so each chapter is downloaded at most once.
 */
class BollsBibleService(
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun fetchCatalog(): Result<List<RemoteTranslationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = fetchJsonString("$baseUrl/static/bolls/app/views/languages.json")
            parseBollsCatalog(raw)
        }
    }

    suspend fun fetchBooks(slug: String): Result<List<BibleBook>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(slug, "UTF-8")
            val raw = fetchJsonString("$baseUrl/get-books/$encoded/")
            parseBollsBooks(raw)
        }
    }

    suspend fun fetchChapterVerses(
        slug: String,
        bookCode: String,
        chapter: Int,
    ): Result<List<BibleVerse>> = withContext(Dispatchers.IO) {
        runCatching {
            val bookNumber = CanonicalBibleCatalog.byCode[bookCode.uppercase()]?.bookNumber
                ?: throw IllegalArgumentException("Unknown book code: $bookCode")
            val encoded = URLEncoder.encode(slug, "UTF-8")
            val raw = fetchJsonString("$baseUrl/get-text/$encoded/$bookNumber/$chapter/")
            parseBollsChapter(raw, bookCode.uppercase(), chapter)
        }
    }

    /**
     * Downloads the entire translation in a single JSON request
     * (`/static/translations/{SLUG}.json`) so every chapter is stored locally once.
     */
    suspend fun fetchFullBible(
        slug: String,
    ): Result<Map<Pair<String, Int>, List<BibleVerse>>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(slug, "UTF-8")
            val raw = fetchJsonString(
                "$baseUrl/static/translations/$encoded.json",
                readTimeoutMs = FULL_BIBLE_READ_TIMEOUT_MS,
            )
            parseBollsFullBible(raw)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://bolls.life"
        private val BUNDLED_SLUGS = setOf("kjv", "web")

        fun parseBollsCatalog(rawJson: String): List<RemoteTranslationItem> {
            val groups = JSONArray(rawJson)
            val results = mutableListOf<RemoteTranslationItem>()
            for (g in 0 until groups.length()) {
                val groupObj = groups.optJSONObject(g) ?: continue
                val languageName = groupObj.optString("language").trim()
                val transArr = groupObj.optJSONArray("translations") ?: continue
                for (t in 0 until transArr.length()) {
                    val obj = transArr.optJSONObject(t) ?: continue
                    val shortName = obj.optString("short_name").trim()
                    if (shortName.isEmpty() || shortName.lowercase() in BUNDLED_SLUGS) continue
                    val fullName = obj.optString("full_name").ifBlank { shortName }.trim()
                    val inferredIso = when {
                        languageName.equals("english", ignoreCase = true) -> "eng"
                        else -> ""
                    }
                    val filterGroup = EthiopianLanguageMatcher.classify(
                        isoCode = inferredIso,
                        name = "$fullName $shortName",
                        languageName = languageName,
                    ) ?: continue
                    val langCode = when (filterGroup) {
                        BibleLanguageFilter.AMHARIC -> "amh"
                        BibleLanguageFilter.OROMO -> "orm"
                        BibleLanguageFilter.WOLAYTTA -> "wal"
                        BibleLanguageFilter.KAMBAATA -> "ktb"
                        BibleLanguageFilter.SEBAT_BET -> "sgw"
                        BibleLanguageFilter.SIDAMO -> "sid"
                        BibleLanguageFilter.TIGRIGNA -> "tir"
                        BibleLanguageFilter.ENGLISH -> "eng"
                        else -> "eth"
                    }
                    val item = RemoteTranslationItem(
                        id = "bolls_${shortName.lowercase()}",
                        remoteId = shortName,
                        source = TranslationInfo.SOURCE_BOLLS_LIFE,
                        name = fullName,
                        localName = fullName,
                        shortName = shortName.take(10),
                        languageCode = langCode,
                        languageName = languageName.ifBlank { filterGroup.labelEn },
                        filterGroup = filterGroup,
                        description = "Free online edition (Bolls Life)",
                        copyright = "Bolls Life • Free Access",
                        testamentCoverage = "OT_NT",
                        bookCount = 66,
                        chapterCount = 1189,
                    )
                    results.add(item.copy(isPriorityMatch = EthiopianLanguageMatcher.isPriorityVersion(item)))
                }
            }
            return EthiopianLanguageMatcher.sortCatalog(results)
        }

        fun parseBollsBooks(rawJson: String): List<BibleBook> {
            val arr = JSONArray(rawJson)
            val books = mutableListOf<BibleBook>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val bookId = obj.optInt("bookid", i + 1)
                val canonical = CanonicalBibleCatalog.books.firstOrNull { it.bookNumber == bookId }
                val chapters = obj.optInt("chapters", canonical?.chapterCount ?: 0)
                if (chapters <= 0) continue
                val nameEn = canonical?.nameEn ?: obj.optString("name", "Book $bookId")
                val nameAm = canonical?.nameAm ?: nameEn
                books.add(
                    BibleBook(
                        bookNumber = bookId,
                        usfmCode = canonical?.usfmCode ?: "B$bookId",
                        testament = canonical?.testament ?: if (bookId <= 39) "OT" else "NT",
                        nameEn = nameEn,
                        nameAm = nameAm,
                        chapterCount = chapters,
                    )
                )
            }
            return books.sortedBy { it.bookNumber }
        }

        fun parseBollsChapter(
            rawJson: String,
            bookCode: String,
            chapter: Int,
        ): List<BibleVerse> {
            val arr = JSONArray(rawJson)
            val results = mutableListOf<BibleVerse>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val num = obj.optInt("verse", i + 1)
                val text = stripInlineHtml(obj.optString("text", ""))
                if (text.isNotEmpty()) {
                    results.add(
                        BibleVerse(
                            id = (chapter * 10_000L) + (num * 10L) + i,
                            bookCode = bookCode,
                            chapter = chapter,
                            verse = num,
                            verseLabel = num.toString(),
                            text = text,
                            heading = null,
                        )
                    )
                }
            }
            return results
        }

        fun parseBollsFullBible(rawJson: String): Map<Pair<String, Int>, List<BibleVerse>> {
            val arr = JSONArray(rawJson)
            val byNumber = CanonicalBibleCatalog.books.associateBy { it.bookNumber }
            val grouped = linkedMapOf<Pair<String, Int>, MutableList<BibleVerse>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val bookNumber = obj.optInt("book", -1)
                val bookCode = byNumber[bookNumber]?.usfmCode ?: continue
                val chapterNum = obj.optInt("chapter", -1)
                if (chapterNum <= 0) continue
                val num = obj.optInt("verse", 1)
                val text = stripInlineHtml(obj.optString("text", ""))
                if (text.isEmpty()) continue
                val key = bookCode to chapterNum
                val list = grouped.getOrPut(key) { mutableListOf() }
                list.add(
                    BibleVerse(
                        id = (chapterNum * 10_000L) + (num * 10L) + list.size,
                        bookCode = bookCode,
                        chapter = chapterNum,
                        verse = num,
                        verseLabel = num.toString(),
                        text = text,
                        heading = null,
                    )
                )
            }
            grouped.values.forEach { list -> list.sortBy { it.verse } }
            return grouped
        }
    }
}

private const val FULL_BIBLE_READ_TIMEOUT_MS = 90_000

private fun fetchJsonString(
    urlString: String,
    connectTimeoutMs: Int = 12_000,
    readTimeoutMs: Int = 18_000,
): String {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }
            .orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("Remote Bible API returned HTTP $code")
        }
        return body
    } finally {
        conn.disconnect()
    }
}

private fun stripInlineHtml(raw: String): String = raw
    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("<[^>]+>"), "")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace(Regex("\\s+"), " ")
    .trim()
