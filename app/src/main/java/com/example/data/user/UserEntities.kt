package com.example.data.user

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val isBlocked: Boolean,
    val isKnownSocial: Boolean,
)

@Entity(tableName = "reading_plan_state")
data class ReadingPlanStateEntity(
    @PrimaryKey val planId: String,
    val currentChapterIndex: Int,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "daily_completions")
data class DailyCompletionEntity(
    @PrimaryKey val logicalDate: String, // ISO-8601 YYYY-MM-DD
    val planId: String,
    val chaptersCompleted: Int,
    val readingSeconds: Int,
    val passageSummary: String,
    val completedAtEpochMs: Long,
)

@Entity(tableName = "read_chapters", primaryKeys = ["bookCode", "chapter"])
data class ReadChapterEntity(
    val bookCode: String,
    val chapter: Int,
    val translationId: String,
    val lastReadVerse: Int,
    val readDateIso: String, // Last logical day this chapter was read
    val readAtEpochMs: Long,
    val readCount: Int = 1,
)

@Entity(tableName = "bookmarks", primaryKeys = ["translationId", "bookCode", "chapter", "verse"])
data class BookmarkEntity(
    val translationId: String,
    val bookCode: String,
    val chapter: Int,
    val verse: Int,
    val verseLabel: String,
    val snippet: String,
    val createdAtEpochMs: Long,
    val isFavorite: Boolean = false,
)

@Entity(tableName = "highlights", primaryKeys = ["translationId", "bookCode", "chapter", "verse"])
data class HighlightEntity(
    val translationId: String,
    val bookCode: String,
    val chapter: Int,
    val verse: Int,
    val colorIndex: Int, // 0..3 warm parchment highlighter inks
    val createdAtEpochMs: Long,
)
