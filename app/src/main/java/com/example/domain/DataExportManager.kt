package com.example.domain

import android.content.Context
import android.net.Uri
import com.example.data.user.UserDatabase
import com.example.data.user.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object DataExportManager {

    suspend fun buildExportJson(
        settings: UserSettings,
        db: UserDatabase,
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "Tik-Bible")
        root.put("schemaVersion", 1)
        root.put("exportedAtEpochMs", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("uiLanguage", settings.uiLanguage)
            put("selectedTranslationId", settings.selectedTranslationId)
            put("dailyGoalChapters", settings.dailyGoalChapters)
            put("activePlanId", settings.activePlanId)
            put("customPlanBookCodes", JSONArray(settings.customPlanBookCodes))
            put("resetHour", settings.resetHour)
            put("resetMinute", settings.resetMinute)
            put("reminderEnabled", settings.reminderEnabled)
            put("reminderHour", settings.reminderHour)
            put("reminderMinute", settings.reminderMinute)
            put("readerTheme", settings.readerTheme.key)
            put("readerMode", settings.readerMode.key)
            put("readerFontSizeSp", settings.readerFontSizeSp.toDouble())
            put("readerFontStyle", settings.readerFontStyle)
        }
        root.put("settings", settingsObj)

        val completionsArr = JSONArray()
        for (c in db.dailyCompletionDao().getAllOnce()) {
            completionsArr.put(
                JSONObject().apply {
                    put("logicalDate", c.logicalDate)
                    put("planId", c.planId)
                    put("chaptersCompleted", c.chaptersCompleted)
                    put("readingSeconds", c.readingSeconds)
                    put("passageSummary", c.passageSummary)
                    put("completedAtEpochMs", c.completedAtEpochMs)
                }
            )
        }
        root.put("dailyCompletions", completionsArr)

        val readChaptersArr = JSONArray()
        for (r in db.readChapterDao().getAllOnce()) {
            readChaptersArr.put(
                JSONObject().apply {
                    put("bookCode", r.bookCode)
                    put("chapter", r.chapter)
                    put("translationId", r.translationId)
                    put("lastReadVerse", r.lastReadVerse)
                    put("readDateIso", r.readDateIso)
                    put("readAtEpochMs", r.readAtEpochMs)
                    put("readCount", r.readCount)
                }
            )
        }
        root.put("readChapters", readChaptersArr)

        val bookmarksArr = JSONArray()
        for (b in db.bookmarkDao().getAllOnce()) {
            bookmarksArr.put(
                JSONObject().apply {
                    put("translationId", b.translationId)
                    put("bookCode", b.bookCode)
                    put("chapter", b.chapter)
                    put("verse", b.verse)
                    put("verseLabel", b.verseLabel)
                    put("snippet", b.snippet)
                    put("createdAtEpochMs", b.createdAtEpochMs)
                    put("isFavorite", b.isFavorite)
                }
            )
        }
        root.put("bookmarks", bookmarksArr)

        val highlightsArr = JSONArray()
        for (h in db.highlightDao().getAllOnce()) {
            highlightsArr.put(
                JSONObject().apply {
                    put("translationId", h.translationId)
                    put("bookCode", h.bookCode)
                    put("chapter", h.chapter)
                    put("verse", h.verse)
                    put("colorIndex", h.colorIndex)
                    put("createdAtEpochMs", h.createdAtEpochMs)
                }
            )
        }
        root.put("highlights", highlightsArr)

        val appsArr = JSONArray()
        for (a in db.blockedAppDao().getAllOnce()) {
            appsArr.put(
                JSONObject().apply {
                    put("packageName", a.packageName)
                    put("label", a.label)
                    put("isBlocked", a.isBlocked)
                }
            )
        }
        root.put("blockedApps", appsArr)

        root.toString(2)
    }

    suspend fun writeToUri(context: Context, uri: Uri, json: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open output stream for export.")
                Unit
            }
        }
}
