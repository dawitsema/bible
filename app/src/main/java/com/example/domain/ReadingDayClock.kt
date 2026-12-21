package com.example.domain

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Immutable calendar date (YYYY-MM-DD) compatible with minSdk 24+ without desugaring.
 * Uses Gregorian proleptic / Julian Day Number arithmetic for exact day offsets.
 */
data class LogicalDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
) : Comparable<LogicalDate> {

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toEpochDay(): Long {
        val a = (14L - month) / 12L
        val y = year + 4800L - a
        val m = month + 12L * a - 3L
        val jdn = day + (153L * m + 2L) / 5L + 365L * y + y / 4L - y / 100L + y / 400L - 32045L
        return jdn - 2440588L // Unix epoch 1970-01-01
    }

    fun plusDays(days: Long): LogicalDate = fromEpochDay(toEpochDay() + days)

    fun minusDays(days: Long): LogicalDate = plusDays(-days)

    /** 1 = Monday .. 7 = Sunday (ISO-8601) */
    fun dayOfWeekIso(): Int {
        // 1970-01-01 was Thursday (4)
        val mod = ((toEpochDay() + 3L) % 7L + 7L) % 7L
        return (mod + 1L).toInt()
    }

    fun lengthOfMonth(): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }

    override fun compareTo(other: LogicalDate): Int =
        toEpochDay().compareTo(other.toEpochDay())

    companion object {
        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun fromEpochDay(epochDay: Long): LogicalDate {
            val jdn = epochDay + 2440588L
            val f = jdn + 1401L + (((4L * jdn + 274277L) / 146097L) * 3L) / 4L - 38L
            val e = 4L * f + 3L
            val g = (e % 1461L) / 4L
            val h = 5L * g + 2L
            val day = ((h % 153L) / 5L + 1L).toInt()
            val month = (((h / 153L + 2L) % 12L) + 1L).toInt()
            val year = (e / 1461L - 4716L + (12L + 2L - month) / 12L).toInt()
            return LogicalDate(year, month, day)
        }

        fun parse(iso: String): LogicalDate? {
            val parts = iso.trim().split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            return LogicalDate(y, m, d)
        }
    }
}

data class ClockEvaluation(
    val logicalDate: LogicalDate,
    val isBackwardTamperDetected: Boolean,
)

/**
 * Computes logical reading days, next reset triggers, and detects manual backward clock
 * rollbacks while tolerating legitimate timezone travel.
 */
object ReadingDayClock {

    /**
     * Returns the logical reading date for [nowEpochMs] in [timeZone].
     * If the local clock is before [resetHour]:[resetMinute], the reading day still belongs
     * to the previous calendar day.
     */
    fun logicalDateAt(
        nowEpochMs: Long,
        timeZone: TimeZone,
        resetHour: Int,
        resetMinute: Int,
    ): LogicalDate {
        val cal = GregorianCalendar(timeZone).apply { timeInMillis = nowEpochMs }
        val calendarDate = LogicalDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val resetMinutes = resetHour.coerceIn(0, 23) * 60 + resetMinute.coerceIn(0, 59)
        return if (nowMinutes < resetMinutes) {
            calendarDate.minusDays(1)
        } else {
            calendarDate
        }
    }

    /**
     * Evaluates the logical date while guarding against manual backward clock tampering.
     * Legitimate timezone changes can shift local wall time by at most ~26 hours relative to
     * monotonic [nowElapsedMs]; if wall clock jumped backward significantly while monotonic
     * uptime moved forward, or logical date regressed more than 1 day behind [maxLogicalDateSeen],
     * we clamp to [maxLogicalDateSeen] so apps cannot be unlocked by rewinding the device clock.
     */
    fun evaluateWithTamperGuard(
        nowWallMs: Long,
        nowElapsedMs: Long,
        timeZone: TimeZone,
        resetHour: Int,
        resetMinute: Int,
        lastAnchorWallMs: Long,
        lastAnchorElapsedMs: Long,
        maxLogicalDateSeenIso: String,
    ): ClockEvaluation {
        val rawLogical = logicalDateAt(nowWallMs, timeZone, resetHour, resetMinute)
        val maxSeen = LogicalDate.parse(maxLogicalDateSeenIso)

        val elapsedDeltaMs = if (lastAnchorElapsedMs > 0L && nowElapsedMs >= lastAnchorElapsedMs) {
            nowElapsedMs - lastAnchorElapsedMs
        } else {
            0L
        }
        val expectedMinWallMs = if (lastAnchorWallMs > 0L && lastAnchorElapsedMs > 0L && nowElapsedMs >= lastAnchorElapsedMs) {
            // Allow 2 minutes NTP jitter
            lastAnchorWallMs + elapsedDeltaMs - 120_000L
        } else {
            0L
        }

        val wallRolledBack = expectedMinWallMs > 0L && nowWallMs < expectedMinWallMs
        val dateRegressedTooFar = maxSeen != null && rawLogical < maxSeen.minusDays(1)

        return if ((wallRolledBack || dateRegressedTooFar) && maxSeen != null && rawLogical < maxSeen) {
            ClockEvaluation(logicalDate = maxSeen, isBackwardTamperDetected = true)
        } else {
            ClockEvaluation(logicalDate = rawLogical, isBackwardTamperDetected = false)
        }
    }

    /**
     * Computes the exact epoch milliseconds of the NEXT occurrence of [resetHour]:[resetMinute]
     * strictly after [nowEpochMs] in [timeZone].
     */
    fun nextResetEpochMs(
        nowEpochMs: Long,
        timeZone: TimeZone,
        resetHour: Int,
        resetMinute: Int,
    ): Long {
        val cal = GregorianCalendar(timeZone).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, resetHour.coerceIn(0, 23))
            set(Calendar.MINUTE, resetMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowEpochMs) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Computes the next occurrence of reminder time [reminderHour]:[reminderMinute] strictly after [nowEpochMs].
     */
    fun nextReminderEpochMs(
        nowEpochMs: Long,
        timeZone: TimeZone,
        reminderHour: Int,
        reminderMinute: Int,
    ): Long = nextResetEpochMs(nowEpochMs, timeZone, reminderHour, reminderMinute)
}
