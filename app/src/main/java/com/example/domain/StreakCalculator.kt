package com.example.domain

import com.example.data.user.DailyCompletionEntity
import com.example.data.user.ReadChapterEntity
import kotlin.math.roundToInt

data class DayStatus(
    val date: LogicalDate,
    val completed: Boolean,
    val chaptersCompleted: Int,
)

data class StreakSummary(
    val currentStreak: Int,
    val longestStreak: Int,
    val totalDaysCompleted: Int,
    val totalChaptersRead: Int,
    val isTodayCompleted: Boolean,
    val last7Days: List<DayStatus>,
    val uniqueChaptersRead: Int = totalChaptersRead,
    val daysReadLast7: Int = last7Days.count { it.completed },
    val daysReadLast30: Int = 0,
    val consistency7DayPct: Int = if (last7Days.isEmpty()) 0 else ((last7Days.count { it.completed } * 100f) / last7Days.size).roundToInt(),
    val consistency30DayPct: Int = 0,
    val chaptersThisWeek: Int = last7Days.sumOf { it.chaptersCompleted },
    val last30Days: List<DayStatus> = emptyList(),
)

object StreakCalculator {

    fun calculate(
        completions: List<DailyCompletionEntity>,
        today: LogicalDate,
        readChapters: List<ReadChapterEntity> = emptyList(),
    ): StreakSummary {
        val byDate = completions.mapNotNull { entry ->
            LogicalDate.parse(entry.logicalDate)?.let { it to entry }
        }.toMap()

        val completedDates = byDate.keys
        val isTodayDone = today in completedDates

        var current = 0
        var cursor = if (isTodayDone) today else today.minusDays(1)
        while (cursor in completedDates) {
            current++
            cursor = cursor.minusDays(1)
        }

        val sortedDates = completedDates.sorted()
        var longest = 0
        var run = 0
        var prev: LogicalDate? = null
        for (d in sortedDates) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > longest) longest = run
            prev = d
        }

        val last7 = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val entry = byDate[d]
            DayStatus(
                date = d,
                completed = entry != null,
                chaptersCompleted = entry?.chaptersCompleted ?: 0,
            )
        }

        val last30 = (29 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val entry = byDate[d]
            DayStatus(
                date = d,
                completed = entry != null,
                chaptersCompleted = entry?.chaptersCompleted ?: 0,
            )
        }

        val daysRead7 = last7.count { it.completed }
        val daysRead30 = last30.count { it.completed }
        val pct7 = ((daysRead7 * 100f) / 7f).roundToInt().coerceIn(0, 100)
        val pct30 = ((daysRead30 * 100f) / 30f).roundToInt().coerceIn(0, 100)
        val totalChaptersFromDays = completions.sumOf { it.chaptersCompleted }
        val totalChapters = maxOf(totalChaptersFromDays, readChapters.size)
        val uniqueChapters = maxOf(readChapters.size, if (readChapters.isEmpty()) totalChaptersFromDays else readChapters.size)

        return StreakSummary(
            currentStreak = current,
            longestStreak = longest,
            totalDaysCompleted = completedDates.size,
            totalChaptersRead = totalChapters,
            isTodayCompleted = isTodayDone,
            last7Days = last7,
            uniqueChaptersRead = uniqueChapters,
            daysReadLast7 = daysRead7,
            daysReadLast30 = daysRead30,
            consistency7DayPct = pct7,
            consistency30DayPct = pct30,
            chaptersThisWeek = last7.sumOf { it.chaptersCompleted },
            last30Days = last30,
        )
    }
}
