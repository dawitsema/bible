package com.example.data.user

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {
    @Query("SELECT * FROM blocked_apps ORDER BY isBlocked DESC, label ASC")
    fun observeAll(): Flow<List<BlockedAppEntity>>

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1")
    suspend fun getBlockedAppsOnce(): List<BlockedAppEntity>

    @Query("SELECT * FROM blocked_apps")
    suspend fun getAllOnce(): List<BlockedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<BlockedAppEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: BlockedAppEntity)

    @Query("UPDATE blocked_apps SET isBlocked = :blocked WHERE packageName = :packageName")
    suspend fun setBlocked(packageName: String, blocked: Boolean)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM blocked_apps")
    suspend fun deleteAll()
}

@Dao
interface ReadingPlanDao {
    @Query("SELECT * FROM reading_plan_state")
    fun observeAll(): Flow<List<ReadingPlanStateEntity>>

    @Query("SELECT * FROM reading_plan_state")
    suspend fun getAllOnce(): List<ReadingPlanStateEntity>

    @Query("SELECT * FROM reading_plan_state WHERE planId = :planId LIMIT 1")
    suspend fun getByPlanId(planId: String): ReadingPlanStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: ReadingPlanStateEntity)

    @Query("DELETE FROM reading_plan_state")
    suspend fun deleteAll()
}

@Dao
interface DailyCompletionDao {
    @Query("SELECT * FROM daily_completions ORDER BY logicalDate DESC")
    fun observeAll(): Flow<List<DailyCompletionEntity>>

    @Query("SELECT * FROM daily_completions ORDER BY logicalDate DESC")
    suspend fun getAllOnce(): List<DailyCompletionEntity>

    @Query("SELECT * FROM daily_completions WHERE logicalDate = :logicalDate LIMIT 1")
    suspend fun getByDate(logicalDate: String): DailyCompletionEntity?

    @Query("SELECT * FROM daily_completions WHERE logicalDate = :logicalDate LIMIT 1")
    fun observeByDate(logicalDate: String): Flow<DailyCompletionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(completion: DailyCompletionEntity)

    @Query("DELETE FROM daily_completions")
    suspend fun deleteAll()
}

@Dao
interface ReadChapterDao {
    @Query("SELECT * FROM read_chapters ORDER BY readAtEpochMs DESC")
    fun observeAll(): Flow<List<ReadChapterEntity>>

    @Query("SELECT * FROM read_chapters ORDER BY readAtEpochMs DESC")
    suspend fun getAllOnce(): List<ReadChapterEntity>

    @Query("SELECT * FROM read_chapters WHERE bookCode = :bookCode AND chapter = :chapter LIMIT 1")
    suspend fun getByChapter(bookCode: String, chapter: Int): ReadChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ReadChapterEntity)

    @Query("DELETE FROM read_chapters")
    suspend fun deleteAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAtEpochMs DESC")
    suspend fun getAllOnce(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE translationId = :translationId AND bookCode = :bookCode AND chapter = :chapter AND verse = :verse")
    suspend fun delete(translationId: String, bookCode: String, chapter: Int, verse: Int)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE translationId = :translationId AND bookCode = :bookCode AND chapter = :chapter")
    fun observeForChapter(translationId: String, bookCode: String, chapter: Int): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAtEpochMs DESC")
    suspend fun getAllOnce(): List<HighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(highlight: HighlightEntity)

    @Query("DELETE FROM highlights WHERE translationId = :translationId AND bookCode = :bookCode AND chapter = :chapter AND verse = :verse")
    suspend fun delete(translationId: String, bookCode: String, chapter: Int, verse: Int)

    @Query("DELETE FROM highlights")
    suspend fun deleteAll()
}
