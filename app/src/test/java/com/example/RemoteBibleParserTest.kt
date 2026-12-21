package com.example

import com.example.data.bible.TranslationInfo
import com.example.data.bible.remote.BibleLanguageFilter
import com.example.data.bible.remote.BollsBibleService
import com.example.data.bible.remote.EthiopianLanguageMatcher
import com.example.data.bible.remote.GetBibleService
import com.example.data.bible.remote.OpenBibleService
import com.example.data.bible.remote.TwoBibleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(BibleLanguageFilter.AMHARIC, EthiopianLanguageMatcher.classify("amh", "Amharic 1954 Bible", "አማርኛ"))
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
                  "id": "ENG_NIV",
                  "name": "New International Version",
                  "englishName": "New International Version",
                  "shortName": "NIV",
                  "language": "eng",
                  "languageName": "English",
                  "numberOfBooks": 66,
                  "totalNumberOfChapters": 1189
                },
                {
                  "id": "AMH_HAIL",
                  "name": "Amharic Haile Selassie 1954",
                  "englishName": "Amharic 1954",
                  "shortName": "AMH",
                  "language": "amh",
                  "languageName": "Amharic",
                  "numberOfBooks": 66,
                  "totalNumberOfChapters": 1189
                }
              ]
            }
        """.trimIndent()

        val items = OpenBibleService.parseOpenBibleCatalog(catalogJson)
        assertEquals(2, items.size)
        assertEquals("AMH_HAIL", items[0].remoteId)
        assertEquals("ENG_NIV", items[1].remoteId)
    }

    @Test
    fun `getbible catalog books and chapter parser handle amharic 1954 properly`() {
        val catalogJson = """
            {
              "amharic": {
                "abbreviation": "amh",
                "translation": "Amharic Bible 1954",
                "lang": "amh",
                "language": "Amharic"
              },
              "french": {
                "abbreviation": "lsg",
                "translation": "Louis Segond",
                "lang": "fra",
                "language": "French"
              }
            }
        """.trimIndent()
        val items = GetBibleService.parseGetBibleCatalog(catalogJson)
        assertEquals(1, items.size)
        assertEquals("amh", items[0].remoteId)
        assertEquals(BibleLanguageFilter.AMHARIC, items[0].filterGroup)
    }

    @Test
    fun `bolls catalog books and chapter parser handle amharic and strip html tags`() {
        val catalogJson = """
            [
              {
                "language": "English",
                "translations": [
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
    fun `catalog keeps only 1954 Amharic Bible and ignores NASV matches`() {
        assertEquals(1, TwoBibleCatalog.ALL_ITEMS.size)
        assertEquals(listOf(TranslationInfo.ID_AMH_1954), TwoBibleCatalog.ALL_ITEMS.map { it.id })
        assertEquals(setOf(TranslationInfo.ID_AMH_1954), TranslationInfo.ALLOWED_AMHARIC_IDS)

        val getBibleSample = GetBibleService.parseGetBibleCatalog(
            """
            {
              "amharic": { "abbreviation": "amh", "translation": "Amharic Bible 1954", "lang": "amh", "language": "Amharic" }
            }
            """.trimIndent()
        )
        assertEquals("amh", TwoBibleCatalog.pickBest1954(getBibleSample)?.remoteId)
        assertFalse(TwoBibleCatalog.ALL_ITEMS.any { it.shortName.equals("NASV", ignoreCase = true) })
    }

    @Test
    fun `full bible single-file parsers group chapters and saveAllChaptersBatch persists atomically`() {
        val getBibleFull = """
            {
              "translation": "Amharic 1954",
              "books": [
                {
                  "nr": 1,
                  "chapters": [
                    {
                      "chapter": 1,
                      "verses": [
                        { "verse": 1, "text": "በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።" }
                      ]
                    }
                  ]
                },
                {
                  "nr": 40,
                  "chapters": [
                    {
                      "chapter": 1,
                      "verses": [
                        { "verse": 1, "text": "የዳዊት ልጅ የአብርሃም ልጅ የኢየሱስ ክርስቶስ ትውልድ መጽሐፍ።" }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedGetBible = GetBibleService.parseGetBibleFullBible(getBibleFull)
        assertEquals(2, parsedGetBible.size)
        assertTrue(parsedGetBible.containsKey("GEN" to 1))
        assertTrue(parsedGetBible.containsKey("MAT" to 1))

        val bollsFull = """
            [
              { "book": 43, "chapter": 1, "verse": 2, "text": "He was with God." },
              { "book": 43, "chapter": 1, "verse": 1, "text": "In the beginning <b>was</b> the Word." }
            ]
        """.trimIndent()
        val parsedBolls = BollsBibleService.parseBollsFullBible(bollsFull)
        assertEquals(1, parsedBolls.size)
        val jhn1 = parsedBolls["JHN" to 1].orEmpty()
        assertEquals(2, jhn1.size)
        assertEquals(1, jhn1[0].verse)
        assertEquals("In the beginning was the Word.", jhn1[0].text)

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val cache = com.example.data.bible.remote.RemoteBibleCacheStore(context)
        kotlinx.coroutines.runBlocking {
            cache.deleteTranslationCache("test_full_save")
            val saved = cache.saveAllChaptersBatch("test_full_save", parsedGetBible)
            assertEquals(2, saved)
            assertEquals(2, cache.getCachedChapterCount("test_full_save"))
            assertEquals(
                "በመጀመሪያ እግዚአብሔር ሰማይንና ምድርን ፈጠረ።",
                cache.loadChapter("test_full_save", "GEN", 1)?.firstOrNull()?.text,
            )
            cache.deleteTranslationCache("test_full_save")
        }
    }

    @Test
    fun `bundled amh_1954 apk asset loads 66 books chapters and search completely offline`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = com.example.data.bible.BibleDatabaseManager(context)
        kotlinx.coroutines.runBlocking {
            val translations = db.getTranslations()
            val amh = translations.firstOrNull { it.id == TranslationInfo.ID_AMH_1954 }
            assertTrue("Expected bundled amh_1954.db.gz in assets/bibles/", amh != null)
            assertEquals(66, amh!!.bookCount)
            assertEquals(1189, amh.chapterCount)
            assertEquals(31064, amh.verseCount)

            val books = db.getBooks(TranslationInfo.ID_AMH_1954)
            assertEquals(66, books.size)

            val gen1 = db.getChapterVerses(TranslationInfo.ID_AMH_1954, "GEN", 1)
            assertTrue(gen1.isNotEmpty())
            assertTrue(gen1.first().text.contains("እግዚአብሔር"))

            val jhn3 = db.getChapterVerses(TranslationInfo.ID_AMH_1954, "JHN", 3)
            assertTrue(jhn3.any { it.verse == 16 && it.text.contains("ዓለሙን") })

            val hits = db.searchVerses(TranslationInfo.ID_AMH_1954, "እረኛዬ")
            assertTrue(hits.any { it.bookCode == "PSA" && it.chapter == 23 && it.verse == 1 })
        }
    }
}
