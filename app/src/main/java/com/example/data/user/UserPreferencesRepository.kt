package com.example.data.user

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiUsageQuota
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tikBiblePrefs: DataStore<Preferences> by preferencesDataStore(name = "tik_bible_prefs")

enum class ReaderTheme(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    SEPIA("sepia");

    companion object {
        fun fromKey(key: String?): ReaderTheme = entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

enum class ReaderMode(val key: String) {
    REEL("reel"),
    LIST("list");

    companion object {
        fun fromKey(key: String?): ReaderMode = entries.firstOrNull { it.key == key } ?: REEL
    }
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val readerGuideSeen: Boolean = false,
    val uiLanguage: String = "en", // "en" or "am"
    val selectedTranslationId: String = "amh_1954",
    val dailyGoalChapters: Int = 1,
    val activePlanId: String = "new_testament",
    val customPlanBookCodes: List<String> = listOf("JHN"),
    val resetHour: Int = 4,
    val resetMinute: Int = 0,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 8,
    val reminderMinute: Int = 0,
    val pauseUntilEpochMs: Long = 0L,
    val readerTheme: ReaderTheme = ReaderTheme.LIGHT,
    val readerMode: ReaderMode = ReaderMode.REEL,
    val readerFontSizeSp: Float = 19f,
    val readerFontStyle: String = "noto_sans",
    val lastReadTranslationId: String = "amh_1954",
    val lastReadBookCode: String = "MAT",
    val lastReadChapter: Int = 1,
    val lastReadVerse: Int = 1,
    val lastAnchorWallMs: Long = 0L,
    val lastAnchorElapsedMs: Long = 0L,
    val maxLogicalDateSeen: String = "",
    val aiUsageDate: String = "",
    val aiUsageCount: Int = 0,
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val READER_GUIDE_SEEN = booleanPreferencesKey("reader_guide_seen")
        val UI_LANGUAGE = stringPreferencesKey("ui_language")
        val SELECTED_TRANSLATION_ID = stringPreferencesKey("selected_translation_id")
        val DAILY_GOAL_CHAPTERS = intPreferencesKey("daily_goal_chapters")
        val ACTIVE_PLAN_ID = stringPreferencesKey("active_plan_id")
        val CUSTOM_PLAN_BOOK_CODES = stringPreferencesKey("custom_plan_book_codes")
        val RESET_HOUR = intPreferencesKey("reset_hour")
        val RESET_MINUTE = intPreferencesKey("reset_minute")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val PAUSE_UNTIL_EPOCH_MS = longPreferencesKey("pause_until_epoch_ms")
        val READER_THEME = stringPreferencesKey("reader_theme")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val READER_FONT_SIZE_SP = floatPreferencesKey("reader_font_size_sp")
        val READER_FONT_STYLE = stringPreferencesKey("reader_font_style")
        val LAST_READ_TRANSLATION_ID = stringPreferencesKey("last_read_translation_id")
        val LAST_READ_BOOK_CODE = stringPreferencesKey("last_read_book_code")
        val LAST_READ_CHAPTER = intPreferencesKey("last_read_chapter")
        val LAST_READ_VERSE = intPreferencesKey("last_read_verse")
        val LAST_ANCHOR_WALL_MS = longPreferencesKey("last_anchor_wall_ms")
        val LAST_ANCHOR_ELAPSED_MS = longPreferencesKey("last_anchor_elapsed_ms")
        val MAX_LOGICAL_DATE_SEEN = stringPreferencesKey("max_logical_date_seen")
        val AI_USAGE_DATE = stringPreferencesKey("ai_usage_date")
        val AI_USAGE_COUNT = intPreferencesKey("ai_usage_count")
    }

    val settingsFlow: Flow<UserSettings> = context.tikBiblePrefs.data.map { p ->
        UserSettings(
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            readerGuideSeen = p[Keys.READER_GUIDE_SEEN] ?: false,
            uiLanguage = p[Keys.UI_LANGUAGE] ?: "en",
            selectedTranslationId = p[Keys.SELECTED_TRANSLATION_ID] ?: "amh_1954",
            dailyGoalChapters = p[Keys.DAILY_GOAL_CHAPTERS] ?: 1,
            activePlanId = p[Keys.ACTIVE_PLAN_ID] ?: "new_testament",
            customPlanBookCodes = p[Keys.CUSTOM_PLAN_BOOK_CODES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
                ?: listOf("JHN"),
            resetHour = p[Keys.RESET_HOUR] ?: 4,
            resetMinute = p[Keys.RESET_MINUTE] ?: 0,
            reminderEnabled = p[Keys.REMINDER_ENABLED] ?: true,
            reminderHour = p[Keys.REMINDER_HOUR] ?: 8,
            reminderMinute = p[Keys.REMINDER_MINUTE] ?: 0,
            pauseUntilEpochMs = p[Keys.PAUSE_UNTIL_EPOCH_MS] ?: 0L,
            readerTheme = ReaderTheme.fromKey(p[Keys.READER_THEME]),
            readerMode = ReaderMode.fromKey(p[Keys.READER_MODE]),
            readerFontSizeSp = p[Keys.READER_FONT_SIZE_SP] ?: 19f,
            readerFontStyle = p[Keys.READER_FONT_STYLE] ?: "noto_sans",
            lastReadTranslationId = p[Keys.LAST_READ_TRANSLATION_ID] ?: "amh_1954",
            lastReadBookCode = p[Keys.LAST_READ_BOOK_CODE] ?: "MAT",
            lastReadChapter = p[Keys.LAST_READ_CHAPTER] ?: 1,
            lastReadVerse = p[Keys.LAST_READ_VERSE] ?: 1,
            lastAnchorWallMs = p[Keys.LAST_ANCHOR_WALL_MS] ?: 0L,
            lastAnchorElapsedMs = p[Keys.LAST_ANCHOR_ELAPSED_MS] ?: 0L,
            maxLogicalDateSeen = p[Keys.MAX_LOGICAL_DATE_SEEN] ?: "",
            aiUsageDate = p[Keys.AI_USAGE_DATE] ?: "",
            aiUsageCount = p[Keys.AI_USAGE_COUNT] ?: 0,
        )
    }

    suspend fun getSettingsOnce(): UserSettings = settingsFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.tikBiblePrefs.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setReaderGuideSeen(seen: Boolean) {
        context.tikBiblePrefs.edit { it[Keys.READER_GUIDE_SEEN] = seen }
    }

    suspend fun setUiLanguage(lang: String) {
        context.tikBiblePrefs.edit { it[Keys.UI_LANGUAGE] = lang }
    }

    suspend fun setSelectedTranslation(translationId: String) {
        context.tikBiblePrefs.edit { it[Keys.SELECTED_TRANSLATION_ID] = translationId }
    }

    suspend fun setDailyGoalChapters(chapters: Int) {
        context.tikBiblePrefs.edit { it[Keys.DAILY_GOAL_CHAPTERS] = chapters.coerceIn(1, 10) }
    }

    suspend fun setActivePlanId(planId: String) {
        context.tikBiblePrefs.edit { it[Keys.ACTIVE_PLAN_ID] = planId }
    }

    suspend fun setCustomPlanBookCodes(bookCodes: List<String>) {
        val cleaned = bookCodes.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        context.tikBiblePrefs.edit {
            it[Keys.CUSTOM_PLAN_BOOK_CODES] = if (cleaned.isEmpty()) "JHN" else cleaned.joinToString(",")
        }
    }

    suspend fun setResetTime(hour: Int, minute: Int) {
        context.tikBiblePrefs.edit {
            it[Keys.RESET_HOUR] = hour.coerceIn(0, 23)
            it[Keys.RESET_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.tikBiblePrefs.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setPauseUntil(epochMs: Long) {
        context.tikBiblePrefs.edit { it[Keys.PAUSE_UNTIL_EPOCH_MS] = epochMs }
    }

    suspend fun setReaderTheme(theme: ReaderTheme) {
        context.tikBiblePrefs.edit { it[Keys.READER_THEME] = theme.key }
    }

    suspend fun setReaderMode(mode: ReaderMode) {
        context.tikBiblePrefs.edit { it[Keys.READER_MODE] = mode.key }
    }

    suspend fun setReaderFontSize(sp: Float) {
        context.tikBiblePrefs.edit { it[Keys.READER_FONT_SIZE_SP] = sp.coerceIn(14f, 30f) }
    }

    suspend fun setReaderFontStyle(styleKey: String) {
        context.tikBiblePrefs.edit { it[Keys.READER_FONT_STYLE] = styleKey }
    }

    suspend fun setLastReadPosition(translationId: String, bookCode: String, chapter: Int, verse: Int) {
        context.tikBiblePrefs.edit {
            it[Keys.LAST_READ_TRANSLATION_ID] = translationId
            it[Keys.LAST_READ_BOOK_CODE] = bookCode
            it[Keys.LAST_READ_CHAPTER] = chapter
            it[Keys.LAST_READ_VERSE] = verse
        }
    }

    suspend fun updateClockAnchor(wallMs: Long, elapsedMs: Long, maxLogicalDateIso: String) {
        context.tikBiblePrefs.edit {
            it[Keys.LAST_ANCHOR_WALL_MS] = wallMs
            it[Keys.LAST_ANCHOR_ELAPSED_MS] = elapsedMs
            it[Keys.MAX_LOGICAL_DATE_SEEN] = maxLogicalDateIso
        }
    }

    suspend fun recordAiMessageSent(
        logicalDate: String,
        dailyLimit: Int = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
    ): Int {
        var updatedCount = 0
        context.tikBiblePrefs.edit { prefs ->
            val currentCount = AiUsageQuota.usedCountForDate(
                storedDate = prefs[Keys.AI_USAGE_DATE] ?: "",
                storedCount = prefs[Keys.AI_USAGE_COUNT] ?: 0,
                todayIso = logicalDate,
                dailyLimit = dailyLimit,
            )
            updatedCount = (currentCount + 1).coerceAtMost(dailyLimit)
            prefs[Keys.AI_USAGE_DATE] = logicalDate
            prefs[Keys.AI_USAGE_COUNT] = updatedCount
        }
        return updatedCount
    }

    suspend fun reconcileAiUsageFromCloud(
        logicalDate: String,
        remoteCount: Int,
        dailyLimit: Int = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
    ) {
        val clampedRemote = remoteCount.coerceIn(0, dailyLimit)
        context.tikBiblePrefs.edit { prefs ->
            val localForDate = AiUsageQuota.usedCountForDate(
                storedDate = prefs[Keys.AI_USAGE_DATE] ?: "",
                storedCount = prefs[Keys.AI_USAGE_COUNT] ?: 0,
                todayIso = logicalDate,
                dailyLimit = dailyLimit,
            )
            if (clampedRemote > localForDate) {
                prefs[Keys.AI_USAGE_DATE] = logicalDate
                prefs[Keys.AI_USAGE_COUNT] = clampedRemote
            }
        }
    }

    suspend fun resetAllPreferences() {
        context.tikBiblePrefs.edit { prefs ->
            val savedAiDate = prefs[Keys.AI_USAGE_DATE]
            val savedAiCount = prefs[Keys.AI_USAGE_COUNT]
            prefs.clear()
            if (!savedAiDate.isNullOrBlank() && savedAiCount != null && savedAiCount > 0) {
                prefs[Keys.AI_USAGE_DATE] = savedAiDate
                prefs[Keys.AI_USAGE_COUNT] = savedAiCount
            }
        }
    }
}
