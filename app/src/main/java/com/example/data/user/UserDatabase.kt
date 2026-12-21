package com.example.data.user

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BlockedAppEntity::class,
        ReadingPlanStateEntity::class,
        DailyCompletionEntity::class,
        ReadChapterEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun readingPlanDao(): ReadingPlanDao
    abstract fun dailyCompletionDao(): DailyCompletionDao
    abstract fun readChapterDao(): ReadChapterDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun highlightDao(): HighlightDao

    companion object {
        @Volatile private var instance: UserDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `read_chapters` (
                        `bookCode` TEXT NOT NULL,
                        `chapter` INTEGER NOT NULL,
                        `translationId` TEXT NOT NULL,
                        `lastReadVerse` INTEGER NOT NULL,
                        `readDateIso` TEXT NOT NULL,
                        `readAtEpochMs` INTEGER NOT NULL,
                        `readCount` INTEGER NOT NULL,
                        PRIMARY KEY(`bookCode`, `chapter`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): UserDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    UserDatabase::class.java,
                    "tik_bible_user.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
