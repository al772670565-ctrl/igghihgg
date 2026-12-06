package com.example.data.local.user

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AyahNoteEntity::class,
        BookmarkFolderEntity::class,
        BookmarkItemEntity::class,
        AudioCacheEntity::class,
        RecitationModelEntity::class,
        KhatmahPlanEntity::class,
        KhatmahPageLogEntity::class,
        MemorizationItemEntity::class,
        MemorizationPlanEntity::class,
        RecitationSessionEntity::class,
        RecitationMistakeEntity::class,
        SurahAudioDownloadEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MishkahUserDatabase : RoomDatabase() {
    abstract fun ayahNoteDao(): AyahNoteDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun downloadMetadataDao(): DownloadMetadataDao
    abstract fun khatmahDao(): KhatmahDao
    abstract fun memorizationDao(): MemorizationDao
    abstract fun recitationDao(): RecitationDao

    companion object {
        @Volatile
        private var INSTANCE: MishkahUserDatabase? = null

        /**
         * Safe non-destructive migration preserving existing Phase 1 bookmarks, notes, and audio caches.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recitation_models ADD COLUMN sha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recitation_models ADD COLUMN selfTestPassed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recitation_models ADD COLUMN errorMessage TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS khatmah_plans (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        currentPage INTEGER NOT NULL,
                        completedPagesCount INTEGER NOT NULL,
                        targetDays INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        completedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS khatmah_page_logs (
                        khatmahId INTEGER NOT NULL,
                        pageNumber INTEGER NOT NULL,
                        markedAt INTEGER NOT NULL,
                        PRIMARY KEY(khatmahId, pageNumber),
                        FOREIGN KEY(khatmahId) REFERENCES khatmah_plans(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_khatmah_page_logs_khatmahId ON khatmah_page_logs(khatmahId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS memorization_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        itemType TEXT NOT NULL,
                        surahId INTEGER NOT NULL,
                        surahName TEXT NOT NULL,
                        startAyahNumber INTEGER NOT NULL,
                        endAyahNumber INTEGER NOT NULL,
                        startAyahId INTEGER NOT NULL,
                        endAyahId INTEGER NOT NULL,
                        pageNumber INTEGER NOT NULL,
                        masteryLevel INTEGER NOT NULL,
                        repeatTarget INTEGER NOT NULL,
                        reviewCount INTEGER NOT NULL,
                        lastReviewedAt INTEGER,
                        nextReviewAt INTEGER,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memorization_items_surahId ON memorization_items(surahId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS memorization_plans (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        planType TEXT NOT NULL,
                        dailyPagesOrAyahs INTEGER NOT NULL,
                        startSurahId INTEGER NOT NULL,
                        currentSurahId INTEGER NOT NULL,
                        currentAyahNumber INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recitation_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        surahId INTEGER NOT NULL,
                        surahName TEXT NOT NULL,
                        startAyahId INTEGER NOT NULL,
                        endAyahId INTEGER NOT NULL,
                        startAyahNumber INTEGER NOT NULL,
                        endAyahNumber INTEGER NOT NULL,
                        totalWords INTEGER NOT NULL,
                        verifiedWords INTEGER NOT NULL,
                        errorWords INTEGER NOT NULL,
                        uncertainWords INTEGER NOT NULL,
                        omissionCount INTEGER NOT NULL,
                        substitutionCount INTEGER NOT NULL,
                        additionCount INTEGER NOT NULL,
                        repetitionCount INTEGER NOT NULL,
                        orderErrorCount INTEGER NOT NULL,
                        pauseCount INTEGER NOT NULL,
                        accuracyPercent REAL NOT NULL,
                        verdictLabel TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        modeLabel TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recitation_sessions_surahId ON recitation_sessions(surahId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recitation_mistakes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sessionId INTEGER NOT NULL,
                        ayahId INTEGER NOT NULL,
                        ayahNumber INTEGER NOT NULL,
                        wordPositionInAyah INTEGER NOT NULL,
                        expectedWord TEXT NOT NULL,
                        recognizedWord TEXT NOT NULL,
                        errorType TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(sessionId) REFERENCES recitation_sessions(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recitation_mistakes_sessionId ON recitation_mistakes(sessionId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS surah_audio_downloads (
                        downloadKey TEXT NOT NULL PRIMARY KEY,
                        reciterId INTEGER NOT NULL,
                        surahId INTEGER NOT NULL,
                        downloadedAyahs INTEGER NOT NULL,
                        totalAyahs INTEGER NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): MishkahUserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MishkahUserDatabase::class.java,
                    "mishkah_user.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
