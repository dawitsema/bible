package com.example

import com.example.ai.AiUsageQuota
import com.example.ai.VerseStudyContext
import com.example.ai.VerseStudyPromptBuilder
import com.example.data.bible.BibleBook
import com.example.data.bible.BibleVerse
import com.example.data.bible.ChapterRef
import com.example.data.cloud.CloudAiUsage
import com.example.data.user.DailyCompletionEntity
import com.example.data.user.ReadChapterEntity
import com.example.data.user.ReaderMode
import com.example.domain.CanonicalBibleCatalog
import com.example.domain.CompletionRuleEngine
import com.example.domain.LogicalDate
import com.example.domain.ReadingDayClock
import com.example.domain.ReadingPlanEngine
import com.example.domain.ReadingPlanType
import com.example.domain.StreakCalculator
import com.example.ui.screens.FocusBackgrounds
import com.example.ui.theme.StreakPalette
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikBibleDomainTest {

    private fun epochMs(tz: TimeZone, y: Int, m: Int, d: Int, hr: Int, min: Int): Long {
        return GregorianCalendar(tz).apply {
            set(y, m - 1, d, hr, min, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `logical date respects midnight and custom reset time`() {
        val tz = TimeZone.getTimeZone("Africa/Addis_Ababa")
        val beforeReset = epochMs(tz, 2026, 5, 10, 3, 59)
        val atReset = epochMs(tz, 2026, 5, 10, 4, 0)
        val lateNight = epochMs(tz, 2026, 5, 10, 23, 55)
        val afterMidnight = epochMs(tz, 2026, 5, 11, 0, 15)

        assertEquals(LogicalDate(2026, 5, 9), ReadingDayClock.logicalDateAt(beforeReset, tz, 4, 0))
        assertEquals(LogicalDate(2026, 5, 10), ReadingDayClock.logicalDateAt(atReset, tz, 4, 0))
        assertEquals(LogicalDate(2026, 5, 10), ReadingDayClock.logicalDateAt(lateNight, tz, 4, 0))
        assertEquals(LogicalDate(2026, 5, 10), ReadingDayClock.logicalDateAt(afterMidnight, tz, 4, 0))
    }

    @Test
    fun `tamper guard blocks backward manual clock rollback while allowing timezone shifts`() {
        val addisTz = TimeZone.getTimeZone("Africa/Addis_Ababa")
        val anchorWall = epochMs(addisTz, 2026, 5, 10, 10, 0)
        val anchorElapsed = 1_000_000L

        // User rolls clock back 2 days manually while uptime advanced by 1 hour
        val rolledBackWall = epochMs(addisTz, 2026, 5, 8, 10, 0)
        val evalTamper = ReadingDayClock.evaluateWithTamperGuard(
            nowWallMs = rolledBackWall,
            nowElapsedMs = anchorElapsed + 3_600_000L,
            timeZone = addisTz,
            resetHour = 4,
            resetMinute = 0,
            lastAnchorWallMs = anchorWall,
            lastAnchorElapsedMs = anchorElapsed,
            maxLogicalDateSeenIso = "2026-05-10",
        )
        assertTrue(evalTamper.isBackwardTamperDetected)
        assertEquals(LogicalDate(2026, 5, 10), evalTamper.logicalDate)

        // Legitimate forward day progression
        val nextDayWall = epochMs(addisTz, 2026, 5, 11, 9, 0)
        val evalLegit = ReadingDayClock.evaluateWithTamperGuard(
            nowWallMs = nextDayWall,
            nowElapsedMs = anchorElapsed + 23 * 3_600_000L,
            timeZone = addisTz,
            resetHour = 4,
            resetMinute = 0,
            lastAnchorWallMs = anchorWall,
            lastAnchorElapsedMs = anchorElapsed,
            maxLogicalDateSeenIso = "2026-05-10",
        )
        assertFalse(evalLegit.isBackwardTamperDetected)
        assertEquals(LogicalDate(2026, 5, 11), evalLegit.logicalDate)
    }

    @Test
    fun `next reset alarm targets tomorrow when past today reset`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = epochMs(tz, 2026, 5, 10, 8, 30)
        val expected = epochMs(tz, 2026, 5, 11, 4, 0)
        assertEquals(expected, ReadingDayClock.nextResetEpochMs(now, tz, 4, 0))
    }

    @Test
    fun `streak calculator computes current, longest, and mid-day grace`() {
        val completions = listOf(
            DailyCompletionEntity("2026-05-01", "new_testament", 1, 60, "Matthew 1", 1L),
            DailyCompletionEntity("2026-05-02", "new_testament", 1, 60, "Matthew 2", 2L),
            DailyCompletionEntity("2026-05-03", "new_testament", 3, 120, "Matthew 3-5", 3L),
            // Gap on May 4
            DailyCompletionEntity("2026-05-05", "new_testament", 1, 60, "Matthew 6", 4L),
            DailyCompletionEntity("2026-05-06", "new_testament", 2, 90, "Matthew 7-8", 5L),
        )
        // On May 7 before completing today's reading: current streak is 2 (May 5 & 6), longest is 3
        val summaryBeforeToday = StreakCalculator.calculate(completions, LogicalDate(2026, 5, 7))
        assertEquals(2, summaryBeforeToday.currentStreak)
        assertEquals(3, summaryBeforeToday.longestStreak)
        assertFalse(summaryBeforeToday.isTodayCompleted)
        assertEquals(8, summaryBeforeToday.totalChaptersRead)
    }

    @Test
    fun `reading plan chapter counts and wrap-around advancement are exact`() {
        assertEquals(1189, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.WHOLE_BIBLE).size)
        assertEquals(260, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.NEW_TESTAMENT).size)
        assertEquals(89, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.GOSPELS).size)
        assertEquals(181, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.PSALMS_PROVERBS).size)

        val today = ReadingPlanEngine.getTodaysChapters(ReadingPlanType.GOSPELS, 88, 3)
        assertEquals("JHN", today[0].bookCode)
        assertEquals(21, today[0].chapter)
        assertEquals("MAT", today[1].bookCode)
        assertEquals(1, today[1].chapter)

        val nextIdx = ReadingPlanEngine.advanceIndex(ReadingPlanType.GOSPELS, 88, 3)
        assertEquals(2, nextIdx)
    }

    @Test
    fun `reading plan categories and custom book selections calculate exact chapters and state keys`() {
        assertEquals(929, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.OLD_TESTAMENT).size)
        assertEquals(87, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.PAUL_LETTERS).size)
        assertEquals(34, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.GENERAL_LETTERS).size)
        assertEquals(187, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.LAW_TORAH).size)
        assertEquals(249, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.HISTORY).size)
        assertEquals(243, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.WISDOM_POETRY).size)
        assertEquals(250, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.PROPHETS).size)

        // Single book mode
        assertEquals(21, ReadingPlanEngine.chaptersForPlan(ReadingPlanType.BY_BOOK, listOf("JHN")).size)
        assertEquals("by_book_JHN", ReadingPlanEngine.stateKey(ReadingPlanType.BY_BOOK, listOf("JHN")))
        assertEquals("John", ReadingPlanEngine.localizedPlanLabel(ReadingPlanType.BY_BOOK, listOf("JHN"), "en"))

        // Custom books mode preserves canonical Bible order regardless of selection order
        val customCodes = listOf("ROM", "PSA")
        val customChapters = ReadingPlanEngine.chaptersForPlan(ReadingPlanType.CUSTOM_BOOKS, customCodes)
        assertEquals(166, customChapters.size)
        assertEquals("PSA", customChapters.first().bookCode)
        assertEquals("ROM", customChapters.last().bookCode)
        assertEquals("Custom (2 books)", ReadingPlanEngine.localizedPlanLabel(ReadingPlanType.CUSTOM_BOOKS, customCodes, "en"))
        assertTrue(ReadingPlanEngine.stateKey(ReadingPlanType.CUSTOM_BOOKS, customCodes).startsWith("custom_"))
        assertEquals(
            ReadingPlanEngine.stateKey(ReadingPlanType.CUSTOM_BOOKS, listOf("PSA", "ROM")),
            ReadingPlanEngine.stateKey(ReadingPlanType.CUSTOM_BOOKS, listOf("ROM", "PSA")),
        )

        // Estimate days and up to 10 chapters per day
        assertEquals(26, ReadingPlanEngine.estimateDays(260, 10))
        assertEquals(9, ReadingPlanEngine.estimateDays(89, 10))
        assertEquals(10, ReadingPlanEngine.getTodaysChapters(ReadingPlanType.NEW_TESTAMENT, 0, 10).size)
    }

    @Test
    fun `completion rule requires both scroll end and minimum text-length duration`() {
        val shortReq = CompletionRuleEngine.requiredReadingSeconds(listOf("Short verse text."))
        assertEquals(15, shortReq)

        val longWords = (1..450).joinToString(" ") { "word" }
        val longReq = CompletionRuleEngine.requiredReadingSeconds(listOf(longWords))
        assertEquals(100, longReq)

        assertFalse(CompletionRuleEngine.canComplete(reachedEnd = false, elapsedReadingSeconds = 120, requiredReadingSeconds = 100))
        assertFalse(CompletionRuleEngine.canComplete(reachedEnd = true, elapsedReadingSeconds = 99, requiredReadingSeconds = 100))
        assertTrue(CompletionRuleEngine.canComplete(reachedEnd = true, elapsedReadingSeconds = 100, requiredReadingSeconds = 100))
    }

    @Test
    fun `focus backgrounds include 8 images and never repeat consecutively`() {
        assertEquals(8, FocusBackgrounds.all.size)
        val picks = (0 until 32).map { idx -> FocusBackgrounds.forVerse("JHN", 3, idx) }
        for (i in 1 until picks.size) {
            assertNotEquals("Consecutive verses repeated background at index $i", picks[i - 1], picks[i])
        }
        assertEquals(FocusBackgrounds.all.toSet(), picks.take(8).toSet())
    }

    @Test
    fun `reader mode defaults to reel and parses list and reel keys`() {
        assertEquals(ReaderMode.REEL, ReaderMode.fromKey(null))
        assertEquals(ReaderMode.REEL, ReaderMode.fromKey("unknown"))
        assertEquals(ReaderMode.REEL, ReaderMode.fromKey("reel"))
        assertEquals(ReaderMode.LIST, ReaderMode.fromKey("list"))
    }

    @Test
    fun `adjacentChapter crosses books and respects NT-only and Bible boundaries`() {
        assertNull(CanonicalBibleCatalog.adjacentChapter("GEN", 1, -1))
        assertEquals(ChapterRef("GEN", 2), CanonicalBibleCatalog.adjacentChapter("GEN", 1, +1))
        assertEquals(ChapterRef("EXO", 1), CanonicalBibleCatalog.adjacentChapter("GEN", 50, +1))
        assertEquals(ChapterRef("GEN", 50), CanonicalBibleCatalog.adjacentChapter("EXO", 1, -1))
        assertNull(CanonicalBibleCatalog.adjacentChapter("REV", 22, +1))

        val ntOnlyBooks: List<BibleBook> = CanonicalBibleCatalog.books.filter { it.testament == "NT" }
        assertNull(CanonicalBibleCatalog.adjacentChapter("MAT", 1, -1, ntOnlyBooks))
        assertEquals(ChapterRef("MRK", 1), CanonicalBibleCatalog.adjacentChapter("MAT", 28, +1, ntOnlyBooks))
    }

    @Test
    fun `streak palette converts step-by-step from yellow at 0 days to final stage at 30 plus`() {
        val day0 = StreakPalette.styleFor(0, isDark = false)
        val day5 = StreakPalette.styleFor(5, isDark = false)
        val day15 = StreakPalette.styleFor(15, isDark = false)
        val day30 = StreakPalette.styleFor(30, isDark = false)

        assertEquals(0, day0.stageIndex)
        assertEquals(StreakPalette.lightStops.first().first, day0.container)
        assertEquals(StreakPalette.lightStops.lastIndex, day30.stageIndex)
        assertEquals(StreakPalette.lightStops.last().first, day30.container)

        assertTrue(day0.stageIndex < day5.stageIndex)
        assertTrue(day5.stageIndex < day15.stageIndex)
        assertTrue(day15.stageIndex < day30.stageIndex)
        assertNotEquals(day0.container, day5.container)
        assertNotEquals(day5.container, day15.container)
        assertNotEquals(day15.container, day30.container)
    }

    @Test
    fun `verse study prompt builder enforces verse-scoped guardrails and chapter excerpt`() {
        val verses = (1..25).map { num ->
            BibleVerse(num.toLong(), "JHN", 3, num, num.toString(), "Sample verse $num text", null)
        }
        val excerpt = VerseStudyPromptBuilder.buildChapterExcerpt(verses, targetVerseNumber = 16)
        assertTrue(excerpt.contains(">>> 16. Sample verse 16 text"))
        assertTrue(excerpt.contains("10. Sample verse 10 text"))
        assertTrue(excerpt.contains("22. Sample verse 22 text"))
        assertFalse(excerpt.contains("9. Sample verse 9 text"))

        val targetVerse = verses[15]
        val ctx = VerseStudyContext(
            translationId = "web",
            translationName = "World English Bible",
            language = "en",
            bookCode = "JHN",
            bookName = "John",
            chapter = 3,
            verse = targetVerse,
            chapterExcerpt = excerpt,
        )
        val systemInstruction = VerseStudyPromptBuilder.buildSystemInstruction(ctx)
        assertTrue(systemInstruction.contains("John 3:16"))
        assertTrue(systemInstruction.contains("historical and cultural relevance"))
        assertTrue(systemInstruction.contains("John chapter 3"))
        assertTrue(systemInstruction.contains("ONLY answer questions directly about studying John 3:16"))
        assertTrue(systemInstruction.contains("politely refuse"))

        val overviewPrompt = VerseStudyPromptBuilder.buildOverviewPrompt(ctx)
        assertTrue(overviewPrompt.contains("historical relevance"))
        assertTrue(overviewPrompt.contains("John chapter 3"))
        assertTrue(overviewPrompt.contains("understand and apply it"))

        val amharicInstruction = VerseStudyPromptBuilder.buildSystemInstruction(ctx.copy(language = "am"))
        assertTrue(amharicInstruction.contains("Amharic"))
    }

    @Test
    fun `firestore ai_usage serializer stores only messageCount clamped to 15 and updatedAt`() {
        val aiUsagePayload = CloudAiUsage.toWriteMap(20)
        assertEquals(setOf("messageCount", "updatedAt"), aiUsagePayload.keys)
        assertEquals(15, aiUsagePayload["messageCount"])
        assertTrue(aiUsagePayload.containsKey("updatedAt"))

        val aiUsageClampedLow = CloudAiUsage.toWriteMap(-3)
        assertEquals(0, aiUsageClampedLow["messageCount"])
    }

    @Test
    fun `ai usage quota enforces 15 messages per day and resets on a new logical day`() {
        assertEquals(15, AiUsageQuota.DAILY_AI_MESSAGE_LIMIT)
        assertEquals(0, AiUsageQuota.usedCountForDate("", 0, "2026-12-16"))
        assertEquals(14, AiUsageQuota.usedCountForDate("2026-12-16", 14, "2026-12-16"))
        assertEquals(15, AiUsageQuota.usedCountForDate("2026-12-16", 25, "2026-12-16"))
        // Automatic reset when the logical date rolls over
        assertEquals(0, AiUsageQuota.usedCountForDate("2026-12-15", 15, "2026-12-16"))

        assertEquals(1, AiUsageQuota.remainingCount(14))
        assertEquals(0, AiUsageQuota.remainingCount(15))
        assertTrue(AiUsageQuota.canSendMessage("2026-12-16", 14, "2026-12-16"))
        assertFalse(AiUsageQuota.canSendMessage("2026-12-16", 15, "2026-12-16"))
        assertTrue(AiUsageQuota.canSendMessage("2026-12-15", 15, "2026-12-16"))
    }

    @Test
    fun `streak calculator tracks 7-day and 30-day consistency and unique read chapters locally`() {
        val today = LogicalDate(2026, 12, 18)
        val completions = listOf(0L, 1L, 3L, 10L, 15L, 29L).map { offset ->
            DailyCompletionEntity(
                logicalDate = today.minusDays(offset).toIsoString(),
                planId = "new_testament",
                chaptersCompleted = 2,
                readingSeconds = 120,
                passageSummary = "John 3",
                completedAtEpochMs = 1000L,
            )
        }
        val readChapters = listOf(
            ReadChapterEntity("JHN", 3, "web", 36, today.toIsoString(), 2000L, 1),
            ReadChapterEntity("PSA", 23, "web", 6, today.minusDays(1).toIsoString(), 1500L, 2),
        )
        val summary = StreakCalculator.calculate(completions, today, readChapters)
        assertEquals(2, summary.currentStreak)
        assertEquals(3, summary.daysReadLast7)
        assertEquals(6, summary.daysReadLast30)
        assertEquals(43, summary.consistency7DayPct)
        assertEquals(20, summary.consistency30DayPct)
        assertEquals(12, summary.totalChaptersRead)
        assertEquals(2, summary.uniqueChaptersRead)
        assertEquals(6, summary.chaptersThisWeek)
        assertEquals(30, summary.last30Days.size)
    }

    @Test
    fun `streak palette interpolates smoothly day by day across 0 to 30 days`() {
        val styles = (0..30).map { day -> StreakPalette.styleFor(day, isDark = false) }
        assertEquals(0f, styles.first().progressFraction, 0.001f)
        assertEquals(1f, styles.last().progressFraction, 0.001f)
        for (day in 1..30) {
            assertTrue(styles[day].progressFraction > styles[day - 1].progressFraction)
            assertNotEquals(
                "Day $day should blend smoothly from day ${day - 1}",
                styles[day - 1].accent,
                styles[day].accent,
            )
        }
    }
}
