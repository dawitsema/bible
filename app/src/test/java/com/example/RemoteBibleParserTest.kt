package com.example

import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.ApiBibleService
import com.example.data.bible.remote.BibleLanguageFilter
import com.example.data.bible.remote.BollsBibleService
import com.example.data.bible.remote.EthiopianLanguageMatcher
import com.example.data.bible.remote.GetBibleService
import com.example.data.bible.remote.NasvFunctionsGateway
import com.example.data.bible.remote.OpenBibleService
import com.example.data.bible.remote.TwoBibleCatalog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteBibleParserTest {

    @Test
    fun `ethiopian language matcher classifies requested Ethiopian versions and NIV KJV`() {
        assertEquals(BibleLanguageFilter.AMHARIC, EthiopianLanguageMatcher.classify("amh", "New Amharic Standard Version (NASV)", "አማርኛ"))
        assertEquals(BibleLanguageFilter.AMHARIC, EthiopianLanguageMatcher.classify("amh", "Amharic 1994 66 Books", "Amharic"))
        assertEquals(BibleLanguageFilter.OROMO, EthiopianLanguageMatcher.classify("orm", "Macaafa Qulqulluu (MacQul)", "Afaan Oromoo"))
        assertEquals(BibleLanguageFilter.WOLAYTTA, EthiopianLanguageMatcher.classify("wal", "Wolaytta Bible", "Wolayttatto"))
        assertEquals(BibleLanguageFilter.KAMBAATA, EthiopianLanguageMatcher.classify("ktb", "Kambaata New Testament", "Kambaatissa"))
        assertEquals(BibleLanguageFilter.SEBAT_BET, EthiopianLanguageMatcher.classify("sgw", "ሰባትቤት ጉራጌኛ", "Sebat Bet Gurage"))
        assertEquals(BibleLanguageFilter.SIDAMO, EthiopianLanguageMatcher.classify("sid", "Sidaamu Afoo", "Sidamo"))
        assertEquals(BibleLanguageFilter.TIGRIGNA, EthiopianLanguageMatcher.classify("tir", "Tigrigna Bible", "ትግርኛ"))
        assertEquals(BibleLanguageFilter.OTHER_LOCAL, EthiopianLanguageMatcher.classify("hdy", "Hadiyya", "Hadiyya"))
        assertEquals(BibleLanguageFilter.ENGLISH, EthiopianLanguageMatcher.classify("eng", "New International Version", "English"))
        assertEquals(BibleLanguageFilter.ENGLISH, EthiopianLanguageMatcher.classify("eng", "King James Version", "English"))
        assertNull(EthiopianLanguageMatcher.classify("fra", "Louis Segond", "French"))
        assertNull(EthiopianLanguageMatcher.classify("eng", "Some Random Commentary", "English"))
    }

    @Test
    fun `api bible catalog parser filters Ethiopian and NIV KJV and sorts priority first`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "fr_1",
                  "name": "French Bible",
                  "abbreviation": "LSG",
                  "language": { "id": "fra", "name": "French" }
                },
                {
                  "id": "niv_1",
                  "name": "New International Version",
                  "abbreviation": "NIV",
                  "language": { "id": "eng", "name": "English" },
                  "copyright": "Biblica"
                },
                {
                  "id": "amh_nasv",
                  "name": "New Amharic Standard Version",
                  "nameLocal": "አዲሱ መደበኛ ትርጕም (NASV)",
                  "abbreviationLocal": "NASV",
                  "language": { "id": "amh", "name": "Amharic", "nameLocal": "አማርኛ" },
                  "copyright": "Biblica"
                }
              ]
            }
        """.trimIndent()

        val items = ApiBibleService.parseApiBibleCatalog(sampleJson)
        assertEquals(2, items.size)
        assertEquals("amh_nasv", items[0].remoteId)
        assertEquals(BibleLanguageFilter.AMHARIC, items[0].filterGroup)
        assertTrue(items[0].isPriorityMatch)
        assertEquals("niv_1", items[1].remoteId)
        assertEquals(BibleLanguageFilter.ENGLISH, items[1].filterGroup)
    }

    @Test
    fun `api bible chapter parser handles html spans with headings and plain bracket fallback`() {
        val html = """
            <p class="s1">The Beginning</p>
            <p class="p">
              <span data-number="1" data-sid="GEN 1:1" class="v">1</span>In the beginning God created the heavens &amp; the earth.
              <span data-number="2" data-sid="GEN 1:2" class="v">2</span>And the earth was without form.
            </p>
        """.trimIndent()

        val verses = ApiBibleService.parseApiBibleChapterContent(html, "GEN", 1)
        assertEquals(2, verses.size)
        assertEquals("The Beginning", verses[0].heading)
        assertEquals("In the beginning God created the heavens & the earth.", verses[0].text)
        assertEquals(2, verses[1].verse)
        assertEquals("And the earth was without form.", verses[1].text)

        val plain = "[1] For God so loved the world [2] For God did not send his Son"
        val plainVerses = ApiBibleService.parseApiBibleChapterContent(plain, "JHN", 3)
        assertEquals(2, plainVerses.size)
        assertEquals("For God so loved the world", plainVerses[0].text)
        assertEquals(2, plainVerses[1].verse)
    }

    @Test
    fun `open bible catalog and chapter parser handle headings inline strings and exclude bundled ids`() {
        val catalogJson = """
            {
              "translations": [
                {
                  "id": "BSB",
                  "name": "Berean Standard Bible",
                  "englishName": "Berean Standard Bible",
                  "shortName": "BSB",
                  "language": "eng",
                  "languageName": "English",
                  "numberOfBooks": 66,
                  "totalNumberOfChapters": 1189
                },
                {
                  "id": "orm_open",
                  "name": "Macaafa Qulqulluu",
                  "englishName": "Oromo Open Bible",
                  "shortName": "MacQul",
                  "language": "orm",
                  "languageName": "Oromo",
                  "numberOfBooks": 66,
                  "totalNumberOfChapters": 1189,
                  "licenseUrl": "https://creativecommons.org/licenses/by-sa/4.0/"
                }
              ]
            }
        """.trimIndent()

        val parsed = OpenBibleService.parseOpenBibleCatalog(catalogJson)
        assertEquals(1, parsed.size)
        assertEquals("orm_open", parsed[0].remoteId)
        assertEquals(BibleLanguageFilter.OROMO, parsed[0].filterGroup)
        assertNotNull(parsed[0].licenseUrl)

        val chapterJson = """
            {
              "chapter": {
                "number": 1,
                "content": [
                  { "type": "heading", "content": ["The Word"] },
                  { "type": "verse", "number": 1, "content": ["In the beginning was the Word,", { "noteId": 0 }, "and the Word was with God."] },
                  { "type": "verse", "number": 2, "content": ["He was with God in the beginning."] }
                ]
              }
            }
        """.trimIndent()

        val verses = OpenBibleService.parseOpenBibleChapter(chapterJson, "JHN", 1)
        assertEquals(2, verses.size)
        assertEquals("The Word", verses[0].heading)
        assertTrue(verses[0].text.contains("and the Word was with God."))
        assertFalse(verses[0].text.contains("noteId"))
        assertNull(verses[1].heading)
    }

    @Test
    fun `firebase nasv proxy gateway checks availability validates chapter refs and parses callable response`() = runTest {
        val unavailableService = ApiBibleService(
            gateway = object : NasvFunctionsGateway {
                override fun isAvailable(): Boolean = false
                override suspend fun call(functionName: String, payload: Map<String, Any>): Any? = null
            }
        )
        assertFalse(unavailableService.isConfigured())
        assertTrue(unavailableService.fetchChapterVerses(bookCode = "GEN", chapter = 1).isFailure)

        val recordedCalls = mutableListOf<Pair<String, Map<String, Any>>>()
        val liveService = ApiBibleService(
            gateway = object : NasvFunctionsGateway {
                override fun isAvailable(): Boolean = true
                override suspend fun call(functionName: String, payload: Map<String, Any>): Any? {
                    recordedCalls += functionName to payload
                    return when (functionName) {
                        ApiBibleService.FN_GET_NASV_BOOKS -> mapOf(
                            "bibleId" to TwoBibleCatalog.NASV_API_BIBLE_ID,
                            "data" to listOf(
                                mapOf(
                                    "id" to "GEN",
                                    "name" to "Genesis",
                                    "chapters" to listOf(mapOf("number" to "50")),
                                )
                            ),
                        )
                        ApiBibleService.FN_GET_NASV_CHAPTER -> mapOf(
                            "bibleId" to TwoBibleCatalog.NASV_API_BIBLE_ID,
                            "bookCode" to "GEN",
                            "chapter" to 1,
                            "contentType" to "html",
                            "cacheHit" to true,
                            "content" to """<p class="p"><span class="v">1</span>በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።</p>""",
                        )
                        else -> null
                    }
                }
            }
        )

        assertTrue(liveService.isConfigured())
        assertTrue(liveService.fetchChapterVerses(bookCode = "../bad", chapter = 1).isFailure)
        assertTrue(liveService.fetchChapterVerses(bookCode = "GEN", chapter = 0).isFailure)
        assertTrue(liveService.fetchChapterVerses(bookCode = "GEN", chapter = 151).isFailure)
        assertTrue(recordedCalls.isEmpty())

        val books = liveService.fetchBooks().getOrThrow()
        assertEquals(1, books.size)
        assertEquals("GEN", books[0].usfmCode)
        assertEquals(50, books[0].chapterCount)

        val chapterRes = liveService.fetchChapterVersesWithCacheMeta(bookCode = "gen", chapter = 1).getOrThrow()
        assertTrue(chapterRes.cacheHit)
        assertEquals(1, chapterRes.verses.size)
        assertEquals("በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።", chapterRes.verses[0].text)
        assertEquals(ApiBibleService.FN_GET_NASV_BOOKS, recordedCalls[0].first)
        assertEquals(ApiBibleService.FN_GET_NASV_CHAPTER, recordedCalls[1].first)
        assertEquals("GEN", recordedCalls[1].second["bookCode"])
        assertEquals(1, recordedCalls[1].second["chapter"])
    }

    @Test
    fun `matcher classifies AMP and prioritizes Amharic 1954 and Haile Selassie editions`() {
        assertEquals(
            BibleLanguageFilter.ENGLISH,
            EthiopianLanguageMatcher.classify("eng", "Amplified Bible (AMP)", "English"),
        )
        val ampCatalog = """
            {
              "data": [
                { "id": "amp_1", "name": "Amplified Bible", "abbreviation": "AMP", "language": { "id": "eng", "name": "English" } },
                { "id": "amh_1954", "name": "Amharic Haile Selassie 1954 Bible", "abbreviation": "HSAB", "language": { "id": "amh", "name": "Amharic" } }
              ]
            }
        """.trimIndent()
        val parsed = ApiBibleService.parseApiBibleCatalog(ampCatalog)
        assertEquals(2, parsed.size)
        assertEquals("amh_1954", parsed[0].remoteId)
        assertTrue(parsed[0].isPriorityMatch)
        assertEquals("amp_1", parsed[1].remoteId)
        assertTrue(parsed[1].isPriorityMatch)
    }

    @Test
    fun `get bible catalog and chapter parsers handle Amharic 1954 and skip bundled kjv web`() {
        val catalogJson = """
            {
              "kjv": { "abbreviation": "kjv", "translation": "King James Version", "lang": "eng", "language": "English" },
              "amh": { "abbreviation": "amh", "translation": "Amharic Bible 1954", "lang": "amh", "language": "Amharic" },
              "fra": { "abbreviation": "lsg", "translation": "Louis Segond", "lang": "fra", "language": "French" }
            }
        """.trimIndent()
        val items = GetBibleService.parseGetBibleCatalog(catalogJson)
        assertEquals(1, items.size)
        assertEquals("getbible_amh", items[0].id)
        assertEquals(BibleLanguageFilter.AMHARIC, items[0].filterGroup)
        assertTrue(items[0].isPriorityMatch)

        val chapterJson = """
            {
              "verses": [
                { "verse": 1, "text": "በመጀመሪያ <b>እግዚአብሔር</b> ሰማይንና ምድርን ፈጠረ።" },
                { "verse": 2, "text": "ምድርም ባዶ ነበረች።" }
              ]
            }
        """.trimIndent()
        val verses = GetBibleService.parseGetBibleChapter(chapterJson, "GEN", 1)
        assertEquals(2, verses.size)
        assertEquals("በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።", verses[0].text)
        assertEquals(2, verses[1].verse)
    }

    @Test
    fun `bolls life catalog books and chapter parsers handle html tags and skip bundled slugs`() {
        val catalogJson = """
            [
              {
                "language": "English",
                "translations": [
                  { "short_name": "KJV", "full_name": "King James Version" },
                  { "short_name": "AMP", "full_name": "Amplified Bible" }
                ]
              },
              {
                "language": "Amharic",
                "translations": [
                  { "short_name": "AMH1954", "full_name": "Amharic Haile Selassie 1954" }
                ]
              }
            ]
        """.trimIndent()
        val items = BollsBibleService.parseBollsCatalog(catalogJson)
        assertEquals(2, items.size)
        assertEquals("bolls_amh1954", items[0].id)
        assertEquals(BibleLanguageFilter.AMHARIC, items[0].filterGroup)
        assertEquals("bolls_amp", items[1].id)
        assertEquals(BibleLanguageFilter.ENGLISH, items[1].filterGroup)

        val booksJson = """
            [
              { "bookid": 1, "name": "Genesis", "chapters": 50 },
              { "bookid": 43, "name": "John", "chapters": 21 }
            ]
        """.trimIndent()
        val books = BollsBibleService.parseBollsBooks(booksJson)
        assertEquals(2, books.size)
        assertEquals("GEN", books[0].usfmCode)
        assertEquals(50, books[0].chapterCount)
        assertEquals("JHN", books[1].usfmCode)

        val chapterJson = """
            [
              { "pk": 1, "verse": 1, "text": "In the beginning <i>was</i> the Word &amp; the Word was with God." },
              { "pk": 2, "verse": 2, "text": "He was with God.<br/>" }
            ]
        """.trimIndent()
        val verses = BollsBibleService.parseBollsChapter(chapterJson, "JHN", 1)
        assertEquals(2, verses.size)
        assertEquals("In the beginning was the Word & the Word was with God.", verses[0].text)
        assertEquals("He was with God.", verses[1].text)
    }

    @Test
    fun `pinned matcher keeps AMH 1954 and NASV pinned above Oromo and English translations`() {
        val sampleJson = """
            {
              "data": [
                { "id": "niv_1", "name": "New International Version", "abbreviation": "NIV", "language": { "id": "eng", "name": "English" } },
                { "id": "orm_1", "name": "Macaafa Qulqulluu", "abbreviation": "MacQul", "language": { "id": "orm", "name": "Oromo" } },
                { "id": "amh_1954", "name": "Amharic Haile Selassie 1954", "abbreviation": "AMH1954", "language": { "id": "amh", "name": "Amharic" } },
                { "id": "amh_nasv", "name": "New Amharic Standard Version", "abbreviation": "NASV", "language": { "id": "amh", "name": "Amharic" } }
              ]
            }
        """.trimIndent()
        val sorted = ApiBibleService.parseApiBibleCatalog(sampleJson)
        assertEquals(listOf("amh_1954", "amh_nasv", "orm_1", "niv_1"), sorted.map { it.remoteId })
        assertTrue(EthiopianLanguageMatcher.isPinned(sorted[0]))
        assertTrue(EthiopianLanguageMatcher.isPinned(sorted[1]))
        assertFalse(EthiopianLanguageMatcher.isPinned(sorted[2]))
        assertFalse(EthiopianLanguageMatcher.isPinned(sorted[3]))
    }

    @Test
    fun `two bible catalog selects 1954 and NASV cleanly and parses span class v markup`() {
        assertEquals(2, TwoBibleCatalog.ALL_ITEMS.size)
        assertEquals(
            listOf(TranslationInfo.ID_AMH_1954, TranslationInfo.ID_AMH_NASV),
            TwoBibleCatalog.ALL_ITEMS.map { it.id },
        )
        assertEquals("1e917eb2e5eb39ef-01", TwoBibleCatalog.NASV_API_BIBLE_ID)
        assertEquals("1e917eb2e5eb39ef-01", TwoBibleCatalog.AMH_NASV_ITEM.remoteId)

        val apiSample = ApiBibleService.parseApiBibleCatalog(
            """
            {
              "data": [
                { "id": "niv_id", "name": "New International Version", "abbreviation": "NIV", "language": { "id": "eng", "name": "English" } },
                { "id": "nasv_live", "name": "New Amharic Standard Version", "abbreviation": "NASV", "language": { "id": "amh", "name": "Amharic" } }
              ]
            }
            """.trimIndent()
        )
        assertEquals("nasv_live", TwoBibleCatalog.findBestNasv(apiSample)?.remoteId)

        val getBibleSample = GetBibleService.parseGetBibleCatalog(
            """
            {
              "amharic": { "abbreviation": "amh", "translation": "Amharic Bible 1954", "lang": "amh", "language": "Amharic" }
            }
            """.trimIndent()
        )
        assertEquals("amh", TwoBibleCatalog.pickBest1954(getBibleSample)?.remoteId)

        val classVHtml = """<p class="p"><span class="v">1</span>በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ። <span class="v">2</span>ምድርም ባዶ ነበረች።</p>"""
        val parsed = ApiBibleService.parseApiBibleChapterContent(classVHtml, "GEN", 1)
        assertEquals(2, parsed.size)
        assertEquals("በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።", parsed[0].text)
        assertEquals(2, parsed[1].verse)
    }

    @Test
    fun `nasv book batch downloader parses cached and live chapters with missing list`() = runTest {
        val fakeGateway = object : NasvFunctionsGateway {
            override fun isAvailable(): Boolean = true
            override suspend fun call(functionName: String, payload: Map<String, Any>): Any {
                assertEquals(ApiBibleService.FN_GET_NASV_BOOK, functionName)
                assertEquals("JHN", payload["bookCode"])
                return mapOf(
                    "bibleId" to TwoBibleCatalog.NASV_API_BIBLE_ID,
                    "bookCode" to "JHN",
                    "chapters" to listOf(
                        mapOf(
                            "chapter" to 1,
                            "contentType" to "html",
                            "content" to """<p class="p"><span class="v">1</span>በመጀመሪያ ቃል ነበረ።</p>""",
                            "cacheHit" to true,
                        ),
                        mapOf(
                            "chapter" to 2,
                            "contentType" to "text",
                            "content" to "[1] በሦስተኛውም ቀን በገሊላ ቃና ሰርግ ነበረ።",
                            "cacheHit" to false,
                        ),
                    ),
                    "missingChapters" to listOf(3, 4),
                    "cacheHits" to 1,
                    "upstreamFetches" to 1,
                    "rateLimited" to false,
                )
            }
        }

        val service = ApiBibleService(gateway = fakeGateway)
        val result = service.fetchBookChapters("JHN", listOf(1, 2, 3, 4)).getOrThrow()
        assertEquals("JHN", result.bookCode)
        assertEquals(2, result.chapters.size)
        assertTrue(result.chapters[0].cacheHit)
        assertFalse(result.chapters[1].cacheHit)
        assertEquals(listOf(3, 4), result.missingChapters)
        assertEquals(1, result.cacheHits)
        assertEquals(1, result.upstreamFetches)
        assertFalse(result.rateLimited)
    }
}
