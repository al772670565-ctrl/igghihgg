package com.example.data.local.user

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ayah_notes",
    indices = [
        Index(value = ["startAyahId", "endAyahId"]),
        Index(value = ["pageNumber"])
    ]
)
data class AyahNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahId: Int,
    val surahName: String,
    val startAyahNumber: Int,
    val endAyahNumber: Int,
    val startAyahId: Int,
    val endAyahId: Int,
    val pageNumber: Int,
    val verseKeyRange: String,
    val noteText: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmark_folders")
data class BookmarkFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bookmark_items",
    foreignKeys = [
        ForeignKey(
            entity = BookmarkFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["startAyahId", "endAyahId"]),
        Index(value = ["pageNumber"])
    ]
)
data class BookmarkItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val surahId: Int,
    val surahName: String,
    val startAyahNumber: Int,
    val endAyahNumber: Int,
    val startAyahId: Int,
    val endAyahId: Int,
    val pageNumber: Int,
    val verseKeyRange: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audio_cache")
data class AudioCacheEntity(
    @PrimaryKey val cacheKey: String, // e.g. "7_1:1"
    val reciterId: Int,
    val verseKey: String,
    val localFilePath: String,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recitation_models")
data class RecitationModelEntity(
    @PrimaryKey val modelId: String,
    val displayNameArabic: String,
    val version: String,
    val expectedSizeBytes: Long,
    val downloadedBytes: Long,
    val localPath: String?,
    val status: String, // NOT_DOWNLOADED, SCHEDULED, DOWNLOADING, VERIFYING, READY, FAILED
    val sha256: String = "",
    val selfTestPassed: Boolean = false,
    val errorMessage: String? = null
)

@Entity(tableName = "khatmah_plans")
data class KhatmahPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val isActive: Boolean = true,
    val isCompleted: Boolean = false,
    val currentPage: Int = 1,
    val completedPagesCount: Int = 0,
    val targetDays: Int = 30,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "khatmah_page_logs",
    primaryKeys = ["khatmahId", "pageNumber"],
    foreignKeys = [
        ForeignKey(
            entity = KhatmahPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["khatmahId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["khatmahId"])]
)
data class KhatmahPageLogEntity(
    val khatmahId: Long,
    val pageNumber: Int,
    val markedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "memorization_items",
    indices = [Index(value = ["surahId"])]
)
data class MemorizationItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemType: String, // SURAH or AYAH_RANGE
    val surahId: Int,
    val surahName: String,
    val startAyahNumber: Int,
    val endAyahNumber: Int,
    val startAyahId: Int,
    val endAyahId: Int,
    val pageNumber: Int,
    val masteryLevel: Int = 1, // 1..5
    val repeatTarget: Int = 5,
    val reviewCount: Int = 0,
    val lastReviewedAt: Long? = null,
    val nextReviewAt: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memorization_plans")
data class MemorizationPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val planType: String, // MEMORIZATION or REVIEW
    val dailyPagesOrAyahs: Int = 10,
    val startSurahId: Int = 1,
    val currentSurahId: Int = 1,
    val currentAyahNumber: Int = 1,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recitation_sessions",
    indices = [Index(value = ["surahId"])]
)
data class RecitationSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahId: Int,
    val surahName: String,
    val startAyahId: Int,
    val endAyahId: Int,
    val startAyahNumber: Int,
    val endAyahNumber: Int,
    val totalWords: Int,
    val verifiedWords: Int,
    val errorWords: Int,
    val uncertainWords: Int,
    val omissionCount: Int,
    val substitutionCount: Int,
    val additionCount: Int,
    val repetitionCount: Int,
    val orderErrorCount: Int,
    val pauseCount: Int,
    val accuracyPercent: Float,
    val verdictLabel: String,
    val durationMs: Long,
    val modeLabel: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recitation_mistakes",
    foreignKeys = [
        ForeignKey(
            entity = RecitationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class RecitationMistakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val ayahId: Int,
    val ayahNumber: Int,
    val wordPositionInAyah: Int,
    val expectedWord: String,
    val recognizedWord: String,
    val errorType: String,
    val confidence: Float,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "surah_audio_downloads")
data class SurahAudioDownloadEntity(
    @PrimaryKey val downloadKey: String, // e.g. "7_1"
    val reciterId: Int,
    val surahId: Int,
    val downloadedAyahs: Int,
    val totalAyahs: Int,
    val sizeBytes: Long,
    val status: String, // NOT_DOWNLOADED, DOWNLOADING, READY, FAILED
    val updatedAt: Long = System.currentTimeMillis()
)
