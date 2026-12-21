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
 * Keyless client for the Free Use Bible API (`bible.helloao.org`), surfacing open-license
 * and public-domain Ethiopian and English translations with zero API key required.
 */
class OpenBibleService(
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun fetchCatalog(): Result<List<RemoteTranslationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = getJson("$baseUrl/available_translations.json")
            parseOpenBibleCatalog(raw)
        }
    }

    suspend fun fetchBooks(remoteTranslationId: String): Result<List<BibleBook>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(remoteTranslationId, "UTF-8")
            val raw = getJson("$baseUrl/$encodedId/books.json")
            parseOpenBibleBooks(raw)
        }
    }

    suspend fun fetchChapterVerses(
        remoteTranslationId: String,
        bookCode: String,
        chapter: Int,
    ): Result<List<BibleVerse>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(remoteTranslationId, "UTF-8")
            val encodedBook = URLEncoder.encode(bookCode.uppercase(), "UTF-8")
            val raw = getJson("$baseUrl/$encodedId/$encodedBook/$chapter.json")
            parseOpenBibleChapter(raw, bookCode.uppercase(), chapter)
        }
    }

    private fun getJson(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }
                .orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Open Bible API returned HTTP $code")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://bible.helloao.org/api"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 18_000

        // Skip translations already bundled inside assets/bibles so users don't see duplicates
        private val BUNDLED_IDS = setOf("eng_kjv", "eng_web", "kjv", "web")

        fun parseOpenBibleCatalog(rawJson: String): List<RemoteTranslationItem> {
            val translations = JSONObject(rawJson).optJSONArray("translations") ?: JSONArray()
            val results = mutableListOf<RemoteTranslationItem>()
            for (i in 0 until translations.length()) {
                val obj = translations.optJSONObject(i) ?: continue
                val remoteId = obj.optString("id").trim()
                if (remoteId.isEmpty() || remoteId.lowercase() in BUNDLED_IDS) continue
                val name = obj.optString("name").trim()
                val englishName = obj.optString("englishName").ifBlank { name }.trim()
                val shortName = obj.optString("shortName").ifBlank { remoteId }.trim()
                val isoCode = obj.optString("language").trim().lowercase()
                val langName = obj.optString("languageName")
                    .ifBlank { obj.optString("languageEnglishName") }
                    .trim()
                val filterGroup = EthiopianLanguageMatcher.classify(
                    isoCode = isoCode,
                    name = "$name $englishName $shortName",
                    languageName = "$langName ${obj.optString("languageEnglishName")}",
                ) ?: continue
                val bookCount = obj.optInt("numberOfBooks", 0)
                val chapterCount = obj.optInt("totalNumberOfChapters", 0)
                val licenseUrl = obj.optString("licenseUrl").trim().takeIf { it.isNotEmpty() }
                val website = obj.optString("website").trim()
                val copyright = if (licenseUrl != null) {
                    "Open License"
                } else if (website.isNotEmpty()) {
                    "Open License • $website"
                } else {
                    "Free & Open License"
                }
                val item = RemoteTranslationItem(
                    id = "openbible_$remoteId",
                    remoteId = remoteId,
                    source = TranslationInfo.SOURCE_OPEN_BIBLE,
                    name = englishName,
                    localName = name,
                    shortName = shortName.take(10),
                    languageCode = if (isoCode.isNotEmpty()) isoCode else filterGroup.id,
                    languageName = langName.ifBlank { filterGroup.labelEn },
                    filterGroup = filterGroup,
                    description = if (bookCount >= 66) "Full Bible ($bookCount books) • Free open license"
                    else "$bookCount books • Free open license",
                    copyright = copyright,
                    testamentCoverage = if (bookCount in 1..30) "NT" else "OT_NT",
                    bookCount = bookCount.coerceAtLeast(0),
                    chapterCount = chapterCount.coerceAtLeast(0),
                    licenseUrl = licenseUrl,
                )
                results.add(item.copy(isPriorityMatch = EthiopianLanguageMatcher.isPriorityVersion(item)))
            }
            return EthiopianLanguageMatcher.sortCatalog(results)
        }

        fun parseOpenBibleBooks(rawJson: String): List<BibleBook> {
            val arr = JSONObject(rawJson).optJSONArray("books") ?: JSONArray()
            val books = mutableListOf<BibleBook>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString("id").trim().uppercase()
                if (code.isEmpty()) continue
                val canonical = CanonicalBibleCatalog.byCode[code]
                val chapters = obj.optInt("numberOfChapters", canonical?.chapterCount ?: 0)
                if (chapters <= 0) continue
                val nameEn = canonical?.nameEn ?: obj.optString("commonName", obj.optString("name", code))
                val nameAm = canonical?.nameAm ?: obj.optString("name", nameEn)
                books.add(
                    BibleBook(
                        bookNumber = canonical?.bookNumber ?: obj.optInt("order", 100 + i),
                        usfmCode = code,
                        testament = canonical?.testament ?: if (i < 39) "OT" else "NT",
                        nameEn = nameEn,
                        nameAm = nameAm,
                        chapterCount = chapters,
                    )
                )
            }
            return books.sortedBy { it.bookNumber }
        }

        fun parseOpenBibleChapter(
            rawJson: String,
            bookCode: String,
            chapter: Int,
        ): List<BibleVerse> {
            val chapterObj = JSONObject(rawJson).optJSONObject("chapter") ?: return emptyList()
            val contentArr = chapterObj.optJSONArray("content") ?: return emptyList()
            val verses = mutableListOf<BibleVerse>()
            var pendingHeading: String? = null
            for (i in 0 until contentArr.length()) {
                val entry = contentArr.optJSONObject(i) ?: continue
                when (entry.optString("type")) {
                    "heading" -> {
                        val h = extractInlineText(entry.optJSONArray("content"))
                        if (h.isNotEmpty()) pendingHeading = h
                    }
                    "verse" -> {
                        val num = entry.optInt("number", i + 1)
                        val text = extractInlineText(entry.optJSONArray("content"))
                        if (text.isNotEmpty()) {
                            verses.add(
                                BibleVerse(
                                    id = (chapter * 10_000L) + (num * 10L) + i,
                                    bookCode = bookCode,
                                    chapter = chapter,
                                    verse = num,
                                    verseLabel = num.toString(),
                                    text = text,
                                    heading = pendingHeading,
                                )
                            )
                            pendingHeading = null
                        }
                    }
                }
            }
            return verses
        }

        private fun extractInlineText(array: JSONArray?): String {
            if (array == null) return ""
            val sb = StringBuilder()
            for (i in 0 until array.length()) {
                when (val item = array.opt(i)) {
                    is String -> {
                        if (sb.isNotEmpty() && !sb.last().isWhitespace() && item.isNotEmpty() && !item.first().isWhitespace()) {
                            val first = item.first()
                            if (first !in listOf(',', '.', ';', ':', '!', '?', ')', ']', '’', '”', '፣', '።', '፤', '፥')) {
                                sb.append(' ')
                            }
                        }
                        sb.append(item)
                    }
                    is JSONObject -> {
                        val nestedText = item.optString("text", "")
                        if (nestedText.isNotEmpty()) {
                            if (sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
                            sb.append(nestedText)
                        }
                    }
                }
            }
            return sb.toString().replace(Regex("\\s+"), " ").trim()
        }
    }
}
