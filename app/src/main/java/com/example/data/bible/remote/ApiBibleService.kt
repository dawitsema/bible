package com.example.data.bible.remote

import com.example.data.bible.BibleBook
import com.example.data.bible.BibleVerse
import com.example.data.bible.TranslationInfo
import com.example.domain.CanonicalBibleCatalog
import com.google.firebase.FirebaseApp
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Abstraction for invoking the App Check-protected Firebase Cloud Functions v2 NASV proxy.
 * Zero API.Bible keys are ever bundled into or sent from the Android client.
 */
interface NasvFunctionsGateway {
    fun isAvailable(): Boolean
    suspend fun call(functionName: String, payload: Map<String, Any> = emptyMap()): Any?
}

class DefaultNasvFunctionsGateway(
    private val region: String = ApiBibleService.DEFAULT_REGION,
) : NasvFunctionsGateway {
    override fun isAvailable(): Boolean = runCatching {
        FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty()
    }.getOrDefault(false)

    override suspend fun call(functionName: String, payload: Map<String, Any>): Any? =
        suspendCancellableCoroutine { cont ->
            val task = FirebaseFunctions.getInstance(region)
                .getHttpsCallable(functionName)
                .call(payload)
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result?.getData())
            }.addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
        }
}

class ApiBibleService(
    private val gateway: NasvFunctionsGateway = DefaultNasvFunctionsGateway(),
) {
    /**
     * Returns true when Firebase is initialized and ready to call the App Check-protected proxy.
     */
    fun isConfigured(): Boolean = gateway.isAvailable()

    data class BooksFetchResult(
        val books: List<BibleBook>,
        val cacheHit: Boolean,
    )

    data class ChapterFetchResult(
        val verses: List<BibleVerse>,
        val cacheHit: Boolean,
    )

    data class BookChapterPayload(
        val chapter: Int,
        val verses: List<BibleVerse>,
        val cacheHit: Boolean,
    )

    data class BookBatchFetchResult(
        val bookCode: String,
        val chapters: List<BookChapterPayload>,
        val missingChapters: List<Int>,
        val cacheHits: Int,
        val upstreamFetches: Int,
        val rateLimited: Boolean,
    )

    class FunctionNotDeployedException(message: String) : IllegalStateException(message)

    suspend fun fetchBooks(
        @Suppress("UNUSED_PARAMETER") remoteBibleId: String = TwoBibleCatalog.NASV_API_BIBLE_ID,
    ): Result<List<BibleBook>> = fetchBooksWithCacheMeta(remoteBibleId).map { it.books }

    suspend fun fetchBooksWithCacheMeta(
        @Suppress("UNUSED_PARAMETER") remoteBibleId: String = TwoBibleCatalog.NASV_API_BIBLE_ID,
    ): Result<BooksFetchResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Firebase NASV proxy is not initialized yet."),
            )
        }
        runCatching {
            val raw = gateway.call(FN_GET_NASV_BOOKS)
            val json = toJsonObject(raw)
            val cacheHit = extractCacheHit(raw)
            BooksFetchResult(
                books = parseApiBibleBooks(json.toString()),
                cacheHit = cacheHit,
            )
        }.recoverCatching { err ->
            throw IllegalStateException(mapFriendlyError(err))
        }
    }

    suspend fun fetchChapterVerses(
        @Suppress("UNUSED_PARAMETER") remoteBibleId: String = TwoBibleCatalog.NASV_API_BIBLE_ID,
        bookCode: String,
        chapter: Int,
    ): Result<List<BibleVerse>> = fetchChapterVersesWithCacheMeta(remoteBibleId, bookCode, chapter).map { it.verses }

    suspend fun fetchChapterVersesWithCacheMeta(
        @Suppress("UNUSED_PARAMETER") remoteBibleId: String = TwoBibleCatalog.NASV_API_BIBLE_ID,
        bookCode: String,
        chapter: Int,
    ): Result<ChapterFetchResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Firebase NASV proxy is not initialized yet."),
            )
        }
        val normalizedBook = bookCode.trim().uppercase()
        if (normalizedBook !in CanonicalBibleCatalog.byCode.keys || chapter !in 1..150) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid Bible chapter reference: $normalizedBook $chapter"),
            )
        }
        runCatching {
            val raw = gateway.call(
                FN_GET_NASV_CHAPTER,
                mapOf(
                    "bookCode" to normalizedBook,
                    "chapter" to chapter,
                ),
            )
            val content = extractChapterContent(raw)
            val cacheHit = extractCacheHit(raw)
            ChapterFetchResult(
                verses = parseApiBibleChapterContent(content, normalizedBook, chapter),
                cacheHit = cacheHit,
            )
        }.recoverCatching { err ->
            throw IllegalStateException(mapFriendlyError(err))
        }
    }

    suspend fun fetchBookChapters(
        bookCode: String,
        chapters: List<Int>? = null,
    ): Result<BookBatchFetchResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Firebase NASV proxy is not initialized yet."),
            )
        }
        val normalizedBook = bookCode.trim().uppercase()
        if (normalizedBook !in CanonicalBibleCatalog.byCode.keys) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid Bible book code: $normalizedBook"),
            )
        }
        val payload = mutableMapOf<String, Any>("bookCode" to normalizedBook)
        if (!chapters.isNullOrEmpty()) {
            payload["chapters"] = chapters.distinct().sorted()
        }
        runCatching {
            val raw = gateway.call(FN_GET_NASV_BOOK, payload)
            parseBookBatchResponse(raw, normalizedBook)
        }.recoverCatching { err ->
            if (err is FirebaseFunctionsException && err.code == FirebaseFunctionsException.Code.NOT_FOUND) {
                throw FunctionNotDeployedException(mapFriendlyError(err))
            }
            throw IllegalStateException(mapFriendlyError(err))
        }
    }

    companion object {
        const val DEFAULT_REGION = "us-central1"
        const val FN_GET_NASV_BOOKS = "getNasvBooks"
        const val FN_GET_NASV_CHAPTER = "getNasvChapter"
        const val FN_GET_NASV_BOOK = "getNasvBook"

        private val HEADING_REGEX = Regex(
            pattern = """<(?:p|div)[^>]*class="[^"]*\bs\d?\b[^"]*"[^>]*>(.*?)</(?:p|div)>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val VERSE_SPAN_REGEX = Regex(
            pattern = """<(?:span[^>]*data-number="([^"]+)"[^>]*>.*?</span|span[^>]*class="[^"]*\bv\b[^"]*"[^>]*>([^<]+)</span|v[^>]*>([^<]+)</v)>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val VERSE_BRACKET_REGEX = Regex("""\[(\d+(?:-\d+)?)]\s*""")
        private val TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun mapFriendlyError(err: Throwable): String {
            if (err is FirebaseFunctionsException) {
                return when (err.code) {
                    FirebaseFunctionsException.Code.NOT_FOUND ->
                        "Firebase NASV service is not deployed yet (or chapter not found). Deploy the Cloud Functions backend or read 1954 Amharic."
                    FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                        "Firebase NASV server key needs to be set in Secret Manager (API_BIBLE_KEY)."
                    FirebaseFunctionsException.Code.UNAUTHENTICATED,
                    FirebaseFunctionsException.Code.PERMISSION_DENIED,
                    -> "App Check verification failed for NASV. Ensure Firebase App Check is enabled."
                    FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ->
                        "NASV rate limit reached. Please try again shortly."
                    FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                        "NASV request timed out. Please retry."
                    else -> err.message?.takeIf { it.isNotBlank() }
                        ?: "Could not reach Firebase NASV service."
                }
            }
            return err.message?.takeIf { it.isNotBlank() } ?: "Could not reach Firebase NASV service."
        }

        fun extractCacheHit(raw: Any?): Boolean = when (raw) {
            is Map<*, *> -> (raw["cacheHit"] as? Boolean) ?: false
            is JSONObject -> raw.optBoolean("cacheHit", false)
            else -> false
        }

        fun parseBookBatchResponse(raw: Any?, fallbackBookCode: String): BookBatchFetchResult {
            val json = toJsonObject(raw)
            val bookCode = json.optString("bookCode", fallbackBookCode).trim().uppercase()
                .ifBlank { fallbackBookCode }
            val chaptersArr = json.optJSONArray("chapters") ?: JSONArray()
            val chapters = mutableListOf<BookChapterPayload>()
            for (i in 0 until chaptersArr.length()) {
                val obj = chaptersArr.optJSONObject(i) ?: continue
                val chNum = obj.optInt("chapter", 0)
                if (chNum !in 1..150) continue
                val content = obj.optString("content", "")
                val verses = parseApiBibleChapterContent(content, bookCode, chNum)
                if (verses.isNotEmpty()) {
                    chapters.add(
                        BookChapterPayload(
                            chapter = chNum,
                            verses = verses,
                            cacheHit = obj.optBoolean("cacheHit", false),
                        )
                    )
                }
            }
            val missingArr = json.optJSONArray("missingChapters") ?: JSONArray()
            val missing = mutableListOf<Int>()
            for (i in 0 until missingArr.length()) {
                val chNum = missingArr.optInt(i, 0)
                if (chNum in 1..150) missing.add(chNum)
            }
            return BookBatchFetchResult(
                bookCode = bookCode,
                chapters = chapters.sortedBy { it.chapter },
                missingChapters = missing.distinct().sorted(),
                cacheHits = json.optInt("cacheHits", chapters.count { it.cacheHit }),
                upstreamFetches = json.optInt("upstreamFetches", chapters.count { !it.cacheHit }),
                rateLimited = json.optBoolean("rateLimited", false),
            )
        }

        fun extractChapterContent(raw: Any?): String = when (raw) {
            is Map<*, *> -> (raw["content"] as? String).orEmpty()
            is JSONObject -> raw.optString("content", "")
            is String -> runCatching {
                val obj = JSONObject(raw)
                obj.optJSONObject("data")?.optString("content")
                    ?: obj.optString("content", raw)
            }.getOrDefault(raw)
            else -> ""
        }

        fun toJsonObject(raw: Any?): JSONObject = when (raw) {
            is JSONObject -> raw
            is Map<*, *> -> mapToJsonObject(raw)
            is String -> runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            else -> JSONObject()
        }

        private fun mapToJsonObject(map: Map<*, *>): JSONObject {
            val obj = JSONObject()
            map.forEach { (k, v) ->
                val key = k as? String ?: return@forEach
                obj.put(key, toJsonValue(v))
            }
            return obj
        }

        private fun toJsonValue(value: Any?): Any = when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> mapToJsonObject(value)
            is List<*> -> JSONArray().apply { value.forEach { put(toJsonValue(it)) } }
            else -> value
        }

        fun parseApiBibleCatalog(rawJson: String): List<RemoteTranslationItem> {
            val root = JSONObject(rawJson)
            val data = root.optJSONArray("data") ?: JSONArray()
            val results = mutableListOf<RemoteTranslationItem>()
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val remoteId = obj.optString("id").trim()
                if (remoteId.isEmpty()) continue
                val name = obj.optString("name").trim()
                val localName = obj.optString("nameLocal").trim()
                val shortName = obj.optString("abbreviationLocal")
                    .ifBlank { obj.optString("abbreviation") }
                    .trim()
                val langObj = obj.optJSONObject("language")
                val isoCode = langObj?.optString("id").orEmpty().trim().lowercase()
                val langName = langObj?.optString("nameLocal")
                    ?.ifBlank { langObj.optString("name") }
                    .orEmpty()
                    .trim()
                val filterGroup = EthiopianLanguageMatcher.classify(
                    isoCode = isoCode,
                    name = "$name $localName $shortName",
                    languageName = langName,
                ) ?: continue
                val desc = obj.optString("descriptionLocal")
                    .ifBlank { obj.optString("description") }
                    .trim()
                val copyright = obj.optString("copyright").trim()
                val isNtOnly = desc.lowercase().contains("new testament only") ||
                    name.lowercase().contains("new testament only")
                val item = RemoteTranslationItem(
                    id = "apibible_$remoteId",
                    remoteId = remoteId,
                    source = TranslationInfo.SOURCE_API_BIBLE,
                    name = name,
                    localName = localName,
                    shortName = shortName.ifBlank { remoteId.take(6).uppercase() },
                    languageCode = if (isoCode.isNotEmpty()) isoCode else filterGroup.id,
                    languageName = langName.ifBlank { filterGroup.labelEn },
                    filterGroup = filterGroup,
                    description = desc,
                    copyright = copyright.ifBlank { "API.Bible" },
                    testamentCoverage = if (isNtOnly) "NT" else "OT_NT",
                    bookCount = if (isNtOnly) 27 else 66,
                    chapterCount = if (isNtOnly) 260 else 1189,
                )
                results.add(item.copy(isPriorityMatch = EthiopianLanguageMatcher.isPriorityVersion(item)))
            }
            return EthiopianLanguageMatcher.sortCatalog(results)
        }

        fun parseApiBibleBooks(rawJson: String): List<BibleBook> {
            val data = JSONObject(rawJson).optJSONArray("data") ?: JSONArray()
            val books = mutableListOf<BibleBook>()
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val code = obj.optString("id").trim().uppercase()
                if (code.isEmpty()) continue
                val canonical = CanonicalBibleCatalog.byCode[code]
                val chaptersArr = obj.optJSONArray("chapters") ?: JSONArray()
                var maxChapter = 0
                for (c in 0 until chaptersArr.length()) {
                    val chObj = chaptersArr.optJSONObject(c) ?: continue
                    val chNum = chObj.optString("number").toIntOrNull() ?: continue
                    if (chNum > maxChapter) maxChapter = chNum
                }
                if (maxChapter == 0) maxChapter = canonical?.chapterCount ?: 0
                if (maxChapter == 0) continue
                val nameEn = canonical?.nameEn ?: obj.optString("name", code)
                val nameAm = canonical?.nameAm ?: obj.optString("nameLocal", nameEn)
                books.add(
                    BibleBook(
                        bookNumber = canonical?.bookNumber ?: (100 + i),
                        usfmCode = code,
                        testament = canonical?.testament ?: if (books.size < 39) "OT" else "NT",
                        nameEn = nameEn,
                        nameAm = nameAm,
                        chapterCount = maxChapter,
                    )
                )
            }
            return books.sortedBy { it.bookNumber }
        }

        fun parseApiBibleChapterContent(
            rawContent: String,
            bookCode: String,
            chapter: Int,
        ): List<BibleVerse> {
            if (rawContent.isBlank()) return emptyList()

            val withHeadingMarkers = HEADING_REGEX.replace(rawContent) { match ->
                val cleanHeading = unescapeHtml(TAG_REGEX.replace(match.groupValues[1], " "))
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
                if (cleanHeading.isNotEmpty()) "\n@@HEADING:$cleanHeading@@\n" else " "
            }

            val htmlMatches = VERSE_SPAN_REGEX.findAll(withHeadingMarkers).toList()
            if (htmlMatches.isNotEmpty()) {
                val results = mutableListOf<BibleVerse>()
                var pendingHeading: String? = null
                val leadSegment = withHeadingMarkers.substring(0, htmlMatches.first().range.first)
                extractLastHeading(leadSegment)?.let { pendingHeading = it }

                for (i in htmlMatches.indices) {
                    val m = htmlMatches[i]
                    val label = (m.groupValues[1]
                        .ifBlank { m.groupValues[2] }
                        .ifBlank { m.groupValues[3] }).trim()
                    val verseNum = label.takeWhile { it.isDigit() }.toIntOrNull() ?: (i + 1)
                    val endPos = if (i + 1 < htmlMatches.size) htmlMatches[i + 1].range.first else withHeadingMarkers.length
                    val rawChunk = withHeadingMarkers.substring(m.range.last + 1, endPos)
                    val nextHeading = extractLastHeading(rawChunk)
                    val cleanedChunk = rawChunk.replace(Regex("@@HEADING:.*?@@"), " ")
                    val verseText = unescapeHtml(TAG_REGEX.replace(cleanedChunk, " "))
                        .replace(WHITESPACE_REGEX, " ")
                        .trim()
                    if (verseText.isNotEmpty()) {
                        results.add(
                            BibleVerse(
                                id = (chapter * 10_000L) + (verseNum * 10L) + i,
                                bookCode = bookCode,
                                chapter = chapter,
                                verse = verseNum,
                                verseLabel = label.ifEmpty { verseNum.toString() },
                                text = verseText,
                                heading = pendingHeading,
                            )
                        )
                    }
                    pendingHeading = nextHeading
                }
                if (results.isNotEmpty()) return results
            }

            val plain = unescapeHtml(TAG_REGEX.replace(rawContent, " "))
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            val bracketMatches = VERSE_BRACKET_REGEX.findAll(plain).toList()
            if (bracketMatches.isNotEmpty()) {
                return bracketMatches.mapIndexedNotNull { idx, m ->
                    val label = m.groupValues[1]
                    val verseNum = label.takeWhile { it.isDigit() }.toIntOrNull() ?: (idx + 1)
                    val endPos = if (idx + 1 < bracketMatches.size) bracketMatches[idx + 1].range.first else plain.length
                    val text = plain.substring(m.range.last + 1, endPos).trim()
                    if (text.isEmpty()) null else BibleVerse(
                        id = (chapter * 10_000L) + (verseNum * 10L) + idx,
                        bookCode = bookCode,
                        chapter = chapter,
                        verse = verseNum,
                        verseLabel = label,
                        text = text,
                        heading = null,
                    )
                }
            }

            return if (plain.isNotEmpty()) {
                listOf(BibleVerse(chapter * 10_000L + 1L, bookCode, chapter, 1, "1", plain, null))
            } else {
                emptyList()
            }
        }

        private fun extractLastHeading(segment: String): String? {
            val matches = Regex("@@HEADING:(.*?)@@").findAll(segment).toList()
            return matches.lastOrNull()?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        }

        private fun unescapeHtml(input: String): String = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#8217;", "’")
            .replace("&#8216;", "‘")
            .replace("&#8220;", "“")
            .replace("&#8221;", "”")
            .replace("¶", "")
    }
}
