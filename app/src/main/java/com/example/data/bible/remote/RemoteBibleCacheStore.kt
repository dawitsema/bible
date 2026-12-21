package com.example.data.bible.remote

import android.content.Context
import com.example.data.bible.BibleBook
import com.example.data.bible.BibleVerse
import com.example.data.bible.TranslationInfo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local on-device JSON cache for enabled remote translations (API.Bible & Free Use Bible API)
 * and previously opened chapters so read Scripture remains available offline.
 */
class RemoteBibleCacheStore(context: Context) {

    private val rootDir = File(context.filesDir, "remote_bibles").apply { mkdirs() }
    private val enabledFile = File(rootDir, "enabled_translations.json")
    private val catalogFile = File(rootDir, "catalog_cache.json")
    private val apiQuotaFile = File(rootDir, "api_bible_quota.json")
    private val chaptersDir = File(rootDir, "chapters").apply { mkdirs() }
    private val booksDir = File(rootDir, "books").apply { mkdirs() }

    private fun currentMonthKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d".format(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1)
    }

    suspend fun loadApiBibleMonthlyUsed(): Int = withContext(Dispatchers.IO) {
        if (!apiQuotaFile.exists()) return@withContext 0
        runCatching {
            val obj = JSONObject(apiQuotaFile.readText(Charsets.UTF_8))
            if (obj.optString("month") == currentMonthKey()) obj.optInt("count", 0) else 0
        }.getOrDefault(0)
    }

    suspend fun recordApiBibleRequest(): Int = recordApiBibleRequests(1)

    suspend fun recordApiBibleRequests(delta: Int): Int = withContext(Dispatchers.IO) {
        if (delta <= 0) return@withContext loadApiBibleMonthlyUsed()
        val month = currentMonthKey()
        val next = loadApiBibleMonthlyUsed() + delta
        runCatching {
            apiQuotaFile.writeText(
                JSONObject().apply {
                    put("month", month)
                    put("count", next)
                }.toString(),
                Charsets.UTF_8,
            )
        }
        next
    }

    private fun safeId(id: String): String = id.replace(Regex("[^A-Za-z0-9_.-]"), "_")

    suspend fun loadEnabledTranslations(): List<TranslationInfo> = withContext(Dispatchers.IO) {
        if (!enabledFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(enabledFile.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                TranslationInfo(
                    id = id,
                    dbFileName = "",
                    name = obj.optString("name", id),
                    shortName = obj.optString("shortName", id),
                    language = obj.optString("language", "en"),
                    copyright = obj.optString("copyright", ""),
                    licenseNotice = obj.optString("licenseNotice", ""),
                    testamentCoverage = obj.optString("testamentCoverage", "OT_NT"),
                    bookCount = obj.optInt("bookCount", 66),
                    chapterCount = obj.optInt("chapterCount", 0),
                    verseCount = 0,
                    source = obj.optString("source", TranslationInfo.SOURCE_OPEN_BIBLE),
                    remoteId = obj.optString("remoteId").takeIf { it.isNotEmpty() },
                    isCachedOffline = hasAnyCachedChapter(id),
                    languageName = obj.optString("languageName", ""),
                    licenseUrl = obj.optString("licenseUrl").takeIf { it.isNotEmpty() },
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveEnabledTranslations(list: List<TranslationInfo>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        list.filter { it.isRemote }.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("shortName", t.shortName)
                    put("language", t.language)
                    put("copyright", t.copyright)
                    put("licenseNotice", t.licenseNotice)
                    put("testamentCoverage", t.testamentCoverage)
                    put("bookCount", t.bookCount)
                    put("chapterCount", t.chapterCount)
                    put("source", t.source)
                    put("remoteId", t.remoteId.orEmpty())
                    put("languageName", t.languageName)
                    put("licenseUrl", t.licenseUrl.orEmpty())
                }
            )
        }
        writeTextAtomic(enabledFile, arr.toString())
    }

    suspend fun loadCatalogCache(): List<RemoteTranslationItem> = withContext(Dispatchers.IO) {
        if (!catalogFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(catalogFile.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val group = BibleLanguageFilter.entries.firstOrNull {
                    it.id == obj.optString("filterGroup")
                } ?: BibleLanguageFilter.OTHER_LOCAL
                RemoteTranslationItem(
                    id = id,
                    remoteId = obj.optString("remoteId"),
                    source = obj.optString("source"),
                    name = obj.optString("name"),
                    localName = obj.optString("localName"),
                    shortName = obj.optString("shortName"),
                    languageCode = obj.optString("languageCode"),
                    languageName = obj.optString("languageName"),
                    filterGroup = group,
                    description = obj.optString("description"),
                    copyright = obj.optString("copyright"),
                    testamentCoverage = obj.optString("testamentCoverage", "OT_NT"),
                    bookCount = obj.optInt("bookCount", 0),
                    chapterCount = obj.optInt("chapterCount", 0),
                    licenseUrl = obj.optString("licenseUrl").takeIf { it.isNotEmpty() },
                    isPriorityMatch = obj.optBoolean("isPriorityMatch", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveCatalogCache(items: List<RemoteTranslationItem>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("remoteId", item.remoteId)
                    put("source", item.source)
                    put("name", item.name)
                    put("localName", item.localName)
                    put("shortName", item.shortName)
                    put("languageCode", item.languageCode)
                    put("languageName", item.languageName)
                    put("filterGroup", item.filterGroup.id)
                    put("description", item.description)
                    put("copyright", item.copyright)
                    put("testamentCoverage", item.testamentCoverage)
                    put("bookCount", item.bookCount)
                    put("chapterCount", item.chapterCount)
                    put("licenseUrl", item.licenseUrl.orEmpty())
                    put("isPriorityMatch", item.isPriorityMatch)
                }
            )
        }
        writeTextAtomic(catalogFile, arr.toString())
    }

    suspend fun loadBooks(translationId: String): List<BibleBook>? = withContext(Dispatchers.IO) {
        val file = File(booksDir, "${safeId(translationId)}.json")
        if (!file.exists()) return@withContext null
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                BibleBook(
                    bookNumber = obj.optInt("bookNumber"),
                    usfmCode = obj.optString("usfmCode"),
                    testament = obj.optString("testament"),
                    nameEn = obj.optString("nameEn"),
                    nameAm = obj.optString("nameAm"),
                    chapterCount = obj.optInt("chapterCount"),
                )
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun saveBooks(translationId: String, books: List<BibleBook>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        books.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("bookNumber", b.bookNumber)
                    put("usfmCode", b.usfmCode)
                    put("testament", b.testament)
                    put("nameEn", b.nameEn)
                    put("nameAm", b.nameAm)
                    put("chapterCount", b.chapterCount)
                }
            )
        }
        writeTextAtomic(File(booksDir, "${safeId(translationId)}.json"), arr.toString())
    }

    suspend fun loadChapter(
        translationId: String,
        bookCode: String,
        chapter: Int,
    ): List<BibleVerse>? = withContext(Dispatchers.IO) {
        val file = chapterFile(translationId, bookCode, chapter)
        if (!file.exists()) return@withContext null
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                BibleVerse(
                    id = obj.optLong("id"),
                    bookCode = obj.optString("bookCode"),
                    chapter = obj.optInt("chapter"),
                    verse = obj.optInt("verse"),
                    verseLabel = obj.optString("verseLabel"),
                    text = obj.optString("text"),
                    heading = obj.optString("heading").takeIf { it.isNotEmpty() },
                )
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun saveChapter(
        translationId: String,
        bookCode: String,
        chapter: Int,
        verses: List<BibleVerse>,
    ) = withContext(Dispatchers.IO) {
        if (verses.isEmpty()) return@withContext
        val dir = File(chaptersDir, safeId(translationId)).apply { mkdirs() }
        writeChapterFile(dir, bookCode, chapter, verses)
    }

    /**
     * Atomically saves an entire downloaded Bible's chapters into on-device storage in one pass
     * and invokes [onProgress] periodically so the UI updates smoothly.
     */
    suspend fun saveAllChaptersBatch(
        translationId: String,
        chapters: Map<Pair<String, Int>, List<BibleVerse>>,
        onProgress: ((savedCount: Int, totalCount: Int) -> Unit)? = null,
    ): Int = withContext(Dispatchers.IO) {
        if (chapters.isEmpty()) return@withContext 0
        val dir = File(chaptersDir, safeId(translationId)).apply { mkdirs() }
        val total = chapters.size
        var saved = 0
        for ((key, verses) in chapters) {
            if (verses.isEmpty()) continue
            writeChapterFile(dir, key.first, key.second, verses)
            saved++
            if (onProgress != null && (saved % 25 == 0 || saved == total)) {
                onProgress(saved, total)
            }
        }
        saved
    }

    private fun writeChapterFile(
        dir: File,
        bookCode: String,
        chapter: Int,
        verses: List<BibleVerse>,
    ) {
        val file = File(dir, "${safeId(bookCode.uppercase())}_$chapter.json")
        val arr = JSONArray()
        verses.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("bookCode", v.bookCode)
                    put("chapter", v.chapter)
                    put("verse", v.verse)
                    put("verseLabel", v.verseLabel)
                    put("text", v.text)
                    put("heading", v.heading.orEmpty())
                }
            )
        }
        writeTextAtomic(file, arr.toString())
    }

    private fun writeTextAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            tmp.writeText(content, Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private fun endpointFile(): File = File(rootDir, "resolved_endpoints.json")

    suspend fun saveResolvedEndpoint(canonicalId: String, source: String, remoteId: String) =
        withContext(Dispatchers.IO) {
            runCatching {
                val obj = if (endpointFile().exists()) {
                    runCatching { JSONObject(endpointFile().readText(Charsets.UTF_8)) }.getOrElse { JSONObject() }
                } else {
                    JSONObject()
                }
                obj.put(
                    canonicalId,
                    JSONObject().apply {
                        put("source", source)
                        put("remoteId", remoteId)
                    },
                )
                writeTextAtomic(endpointFile(), obj.toString())
            }
        }

    suspend fun loadResolvedEndpoint(canonicalId: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            val file = endpointFile()
            if (!file.exists()) return@withContext null
            runCatching {
                val entry = JSONObject(file.readText(Charsets.UTF_8)).optJSONObject(canonicalId)
                    ?: return@withContext null
                val source = entry.optString("source").takeIf { it.isNotBlank() } ?: return@withContext null
                val remoteId = entry.optString("remoteId").takeIf { it.isNotBlank() } ?: return@withContext null
                source to remoteId
            }.getOrNull()
        }

    fun getCachedChapterCount(translationId: String): Int {
        val dir = File(chaptersDir, safeId(translationId))
        return if (dir.exists()) {
            dir.listFiles()?.count { it.isFile && it.name.endsWith(".json") && it.length() > 2L } ?: 0
        } else {
            0
        }
    }

    suspend fun getCachedChapterKeys(translationId: String): Set<String> = withContext(Dispatchers.IO) {
        val dir = File(chaptersDir, safeId(translationId))
        if (!dir.exists()) return@withContext emptySet()
        dir.listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.name.endsWith(".json") && it.length() > 2L }
            ?.map { it.name.removeSuffix(".json") }
            ?.toSet()
            ?: emptySet()
    }

    suspend fun searchCachedChapters(
        translationId: String,
        query: String,
        limit: Int = 80,
    ): List<com.example.data.bible.SearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().lowercase()
        if (trimmed.length < 2) return@withContext emptyList()
        val dir = File(chaptersDir, safeId(translationId))
        if (!dir.exists()) return@withContext emptyList()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            ?: return@withContext emptyList()
        val results = mutableListOf<com.example.data.bible.SearchResult>()
        for (file in files) {
            if (results.size >= limit) break
            val parsed = runCatching { JSONArray(file.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            for (i in 0 until parsed.length()) {
                if (results.size >= limit) break
                val obj = parsed.optJSONObject(i) ?: continue
                val text = obj.optString("text")
                if (!text.lowercase().contains(trimmed)) continue
                val bookCode = obj.optString("bookCode")
                val meta = com.example.domain.CanonicalBibleCatalog.byCode[bookCode]
                results.add(
                    com.example.data.bible.SearchResult(
                        translationId = translationId,
                        bookCode = bookCode,
                        bookNameEn = meta?.nameEn ?: bookCode,
                        bookNameAm = meta?.nameAm ?: bookCode,
                        chapter = obj.optInt("chapter"),
                        verse = obj.optInt("verse"),
                        verseLabel = obj.optString("verseLabel"),
                        text = text,
                    )
                )
            }
        }
        results
    }

    fun hasAnyCachedChapter(translationId: String): Boolean =
        getCachedChapterCount(translationId) > 0

    private fun chapterFile(translationId: String, bookCode: String, chapter: Int): File =
        File(File(chaptersDir, safeId(translationId)), "${safeId(bookCode.uppercase())}_$chapter.json")

    suspend fun deleteTranslationCache(translationId: String) = withContext(Dispatchers.IO) {
        File(chaptersDir, safeId(translationId)).deleteRecursively()
        File(booksDir, "${safeId(translationId)}.json").delete()
    }
}
