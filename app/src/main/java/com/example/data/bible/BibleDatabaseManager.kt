package com.example.data.bible

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Discovers and queries per-translation SQLite databases bundled in assets/bibles
 * (`.db.gz` or `.db`) or dropped into filesDir/bibles. Adding a new translation file
 * requires zero code changes.
 */
class BibleDatabaseManager(private val context: Context) {

    private val initMutex = Mutex()
    @Volatile private var cachedTranslations: List<TranslationInfo>? = null

    private fun biblesDir(): File = File(context.filesDir, "bibles").apply { mkdirs() }

    private suspend fun ensureDatabasesCopied() = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (cachedTranslations != null) return@withContext
            val targetDir = biblesDir()
            val updateStamp = runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
            }.getOrDefault("1")
            val assetList = context.assets.list("bibles").orEmpty()
                .filter { it.endsWith(".db.gz") || it.endsWith(".db") }
                .sorted()
            val expectedStamp = "$updateStamp|${assetList.joinToString(",")}"
            val stampFile = File(targetDir, ".asset_stamp")
            val stampMismatch = !stampFile.exists() || runCatching { stampFile.readText() }.getOrNull() != expectedStamp

            for (assetName in assetList) {
                val isGzipped = assetName.endsWith(".db.gz")
                val targetName = if (isGzipped) assetName.removeSuffix(".gz") else assetName
                val outFile = File(targetDir, targetName)
                val shouldCopy = stampMismatch || !outFile.exists() || outFile.length() == 0L
                if (shouldCopy) {
                    val tmpFile = File(targetDir, "$targetName.tmp")
                    try {
                        context.assets.open("bibles/$assetName").use { rawIn ->
                            val input = if (isGzipped) GZIPInputStream(rawIn) else rawIn
                            input.use { stream ->
                                tmpFile.outputStream().use { output -> stream.copyTo(output) }
                            }
                        }
                        if (outFile.exists()) outFile.delete()
                        if (!tmpFile.renameTo(outFile)) {
                            tmpFile.copyTo(outFile, overwrite = true)
                            tmpFile.delete()
                        }
                    } catch (e: Exception) {
                        tmpFile.delete()
                        throw e
                    }
                }
            }
            if (stampMismatch) {
                val expectedDbNames = assetList.map {
                    if (it.endsWith(".db.gz")) it.removeSuffix(".gz") else it
                }.toSet()
                targetDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
                    ?.filter { it.name !in expectedDbNames }
                    ?.forEach { stale -> runCatching { stale.delete() } }
                runCatching { stampFile.writeText(expectedStamp) }
            }
            val discovered = targetDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
                ?.sortedBy { it.name }
                ?.mapNotNull { readMetadata(it) }
                ?: emptyList()
            cachedTranslations = discovered
        }
    }

    private fun readMetadata(dbFile: File): TranslationInfo? = runCatching {
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val map = mutableMapOf<String, String>()
            db.rawQuery("SELECT key, value FROM metadata", null).use { c ->
                while (c.moveToNext()) {
                    map[c.getString(0)] = c.getString(1)
                }
            }
            val id = map["translation_id"] ?: return@use null
            TranslationInfo(
                id = id,
                dbFileName = dbFile.name,
                name = map["name"] ?: id,
                shortName = map["short_name"] ?: id.uppercase(),
                language = map["language"] ?: "en",
                copyright = map["copyright"] ?: "",
                licenseNotice = map["license_notice"] ?: "",
                testamentCoverage = map["testament_coverage"] ?: "OT_NT",
                bookCount = map["book_count"]?.toIntOrNull() ?: 0,
                chapterCount = map["chapter_count"]?.toIntOrNull() ?: 0,
                verseCount = map["verse_count"]?.toIntOrNull() ?: 0,
            )
        }
    }.getOrNull()

    private suspend fun openReadable(translationId: String): Pair<TranslationInfo, SQLiteDatabase>? {
        ensureDatabasesCopied()
        val info = cachedTranslations?.firstOrNull { it.id == translationId }
            ?: cachedTranslations?.firstOrNull()
            ?: return null
        val file = File(biblesDir(), info.dbFileName)
        if (!file.exists()) return null
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return info to db
    }

    suspend fun getTranslations(): List<TranslationInfo> {
        ensureDatabasesCopied()
        return cachedTranslations.orEmpty()
    }

    suspend fun getBooks(translationId: String): List<BibleBook> = withContext(Dispatchers.IO) {
        val opened = openReadable(translationId) ?: return@withContext emptyList()
        opened.second.use { db ->
            val list = mutableListOf<BibleBook>()
            db.rawQuery(
                "SELECT book_number, usfm_code, testament, name_en, name_am, chapter_count FROM books ORDER BY book_number ASC",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(
                        BibleBook(
                            bookNumber = c.getInt(0),
                            usfmCode = c.getString(1),
                            testament = c.getString(2),
                            nameEn = c.getString(3),
                            nameAm = c.getString(4),
                            chapterCount = c.getInt(5),
                        )
                    )
                }
            }
            list
        }
    }

    suspend fun hasChapter(translationId: String, bookCode: String, chapter: Int): Boolean =
        withContext(Dispatchers.IO) {
            val opened = openReadable(translationId) ?: return@withContext false
            opened.second.use { db ->
                db.rawQuery(
                    "SELECT 1 FROM verses WHERE book_code = ? AND chapter = ? LIMIT 1",
                    arrayOf(bookCode, chapter.toString()),
                ).use { it.moveToFirst() }
            }
        }

    suspend fun getChapterVerses(
        translationId: String,
        bookCode: String,
        chapter: Int,
    ): List<BibleVerse> = withContext(Dispatchers.IO) {
        val opened = openReadable(translationId) ?: return@withContext emptyList()
        opened.second.use { db ->
            val list = mutableListOf<BibleVerse>()
            db.rawQuery(
                "SELECT id, book_code, chapter, verse, verse_label, text, heading FROM verses WHERE book_code = ? AND chapter = ? ORDER BY verse ASC, id ASC",
                arrayOf(bookCode, chapter.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(
                        BibleVerse(
                            id = c.getLong(0),
                            bookCode = c.getString(1),
                            chapter = c.getInt(2),
                            verse = c.getInt(3),
                            verseLabel = c.getString(4),
                            text = c.getString(5),
                            heading = if (c.isNull(6)) null else c.getString(6),
                        )
                    )
                }
            }
            list
        }
    }

    suspend fun searchVerses(
        translationId: String,
        query: String,
        limit: Int = 80,
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().lowercase()
        if (trimmed.length < 2) return@withContext emptyList()
        val opened = openReadable(translationId) ?: return@withContext emptyList()
        val actualId = opened.first.id
        opened.second.use { db ->
            val results = mutableListOf<SearchResult>()
            db.rawQuery(
                """
                SELECT v.book_code, b.name_en, b.name_am, v.chapter, v.verse, v.verse_label, v.text
                FROM verses v
                JOIN books b ON b.usfm_code = v.book_code
                WHERE LOWER(v.text) LIKE ?
                ORDER BY b.book_number ASC, v.chapter ASC, v.verse ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf("%$trimmed%", limit.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    results.add(
                        SearchResult(
                            translationId = actualId,
                            bookCode = c.getString(0),
                            bookNameEn = c.getString(1),
                            bookNameAm = c.getString(2),
                            chapter = c.getInt(3),
                            verse = c.getInt(4),
                            verseLabel = c.getString(5),
                            text = c.getString(6),
                        )
                    )
                }
            }
            results
        }
    }

    suspend fun getVerseAcrossTranslations(
        bookCode: String,
        chapter: Int,
        verse: Int,
    ): List<CrossTranslationVerse> = withContext(Dispatchers.IO) {
        ensureDatabasesCopied()
        val translations = cachedTranslations.orEmpty()
        translations.map { info ->
            val file = File(biblesDir(), info.dbFileName)
            val matchedVerse = if (!file.exists()) {
                null
            } else {
                SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    val chapterVerses = mutableListOf<BibleVerse>()
                    db.rawQuery(
                        "SELECT id, book_code, chapter, verse, verse_label, text, heading FROM verses WHERE book_code = ? AND chapter = ? ORDER BY verse ASC, id ASC",
                        arrayOf(bookCode, chapter.toString()),
                    ).use { c ->
                        while (c.moveToNext()) {
                            chapterVerses.add(
                                BibleVerse(
                                    id = c.getLong(0),
                                    bookCode = c.getString(1),
                                    chapter = c.getInt(2),
                                    verse = c.getInt(3),
                                    verseLabel = c.getString(4),
                                    text = c.getString(5),
                                    heading = if (c.isNull(6)) null else c.getString(6),
                                )
                            )
                        }
                    }
                    chapterVerses.firstOrNull { it.verse == verse }
                        ?: chapterVerses.firstOrNull { v ->
                            val parts = v.verseLabel.split("-")
                            if (parts.size == 2) {
                                val start = parts[0].filter { ch -> ch.isDigit() }.toIntOrNull()
                                val end = parts[1].filter { ch -> ch.isDigit() }.toIntOrNull()
                                start != null && end != null && verse in start..end
                            } else {
                                false
                            }
                        }
                }
            }
            CrossTranslationVerse(translation = info, verse = matchedVerse)
        }
    }
}
