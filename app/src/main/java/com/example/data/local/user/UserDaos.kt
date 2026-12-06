package com.example.data.local.user

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AyahNoteDao {
    @Query("SELECT * FROM ayah_notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<AyahNoteEntity>>

    @Query("SELECT * FROM ayah_notes WHERE pageNumber = :pageNumber ORDER BY startAyahId ASC")
    fun observeNotesForPage(pageNumber: Int): Flow<List<AyahNoteEntity>>

    @Query("SELECT * FROM ayah_notes WHERE startAyahId <= :endAyahId AND endAyahId >= :startAyahId ORDER BY updatedAt DESC")
    fun observeNotesOverlappingRange(startAyahId: Int, endAyahId: Int): Flow<List<AyahNoteEntity>>

    @Query("SELECT * FROM ayah_notes WHERE id = :noteId LIMIT 1")
    suspend fun getNoteById(noteId: Long): AyahNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: AyahNoteEntity): Long

    @Update
    suspend fun updateNote(note: AyahNoteEntity)

    @Query("DELETE FROM ayah_notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: Long)

    @Query("DELETE FROM ayah_notes")
    suspend fun deleteAllNotes()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark_folders ORDER BY isDefault DESC, createdAt ASC")
    fun observeAllFolders(): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT * FROM bookmark_folders ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getAllFoldersOnce(): List<BookmarkFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: BookmarkFolderEntity): Long

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId AND isDefault = 0")
    suspend fun deleteFolderById(folderId: Long)

    @Query("SELECT * FROM bookmark_items ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkItemEntity>>

    @Query("SELECT * FROM bookmark_items WHERE folderId = :folderId ORDER BY createdAt DESC")
    fun observeBookmarksInFolder(folderId: Long): Flow<List<BookmarkItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(item: BookmarkItemEntity): Long

    @Query("DELETE FROM bookmark_items WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: Long)

    @Query("DELETE FROM bookmark_items")
    suspend fun deleteAllBookmarks()
}

@Dao
interface DownloadMetadataDao {
    @Query("SELECT * FROM audio_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getAudioCache(cacheKey: String): AudioCacheEntity?

    @Query("SELECT * FROM audio_cache")
    suspend fun getAllAudioCacheOnce(): List<AudioCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAudioCache(entity: AudioCacheEntity)

    @Query("DELETE FROM audio_cache")
    suspend fun clearAllAudioCache()

    @Query("SELECT * FROM surah_audio_downloads ORDER BY surahId ASC")
    fun observeSurahDownloads(): Flow<List<SurahAudioDownloadEntity>>

    @Query("SELECT * FROM surah_audio_downloads WHERE downloadKey = :key LIMIT 1")
    suspend fun getSurahDownload(key: String): SurahAudioDownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSurahDownload(entity: SurahAudioDownloadEntity)

    @Query("DELETE FROM surah_audio_downloads")
    suspend fun clearAllSurahDownloads()

    @Query("SELECT * FROM recitation_models ORDER BY modelId ASC")
    fun observeRecitationModels(): Flow<List<RecitationModelEntity>>

    @Query("SELECT * FROM recitation_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getRecitationModel(modelId: String): RecitationModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecitationModel(entity: RecitationModelEntity)
}

@Dao
interface KhatmahDao {
    @Query("SELECT * FROM khatmah_plans ORDER BY isActive DESC, createdAt DESC")
    fun observeAllKhatmahs(): Flow<List<KhatmahPlanEntity>>

    @Query("SELECT * FROM khatmah_plans WHERE isActive = 1 AND isCompleted = 0 ORDER BY createdAt DESC LIMIT 1")
    fun observeActiveKhatmah(): Flow<KhatmahPlanEntity?>

    @Query("SELECT * FROM khatmah_plans WHERE isActive = 1 AND isCompleted = 0 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getActiveKhatmahOnce(): KhatmahPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKhatmah(plan: KhatmahPlanEntity): Long

    @Update
    suspend fun updateKhatmah(plan: KhatmahPlanEntity)

    @Query("UPDATE khatmah_plans SET isActive = 0 WHERE id != :activeId AND isCompleted = 0")
    suspend fun deactivateOtherKhatmahs(activeId: Long)

    @Query("SELECT pageNumber FROM khatmah_page_logs WHERE khatmahId = :khatmahId ORDER BY pageNumber ASC")
    fun observeMarkedPages(khatmahId: Long): Flow<List<Int>>

    @Query("SELECT pageNumber FROM khatmah_page_logs WHERE khatmahId = :khatmahId")
    suspend fun getMarkedPagesOnce(khatmahId: Long): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPageLog(log: KhatmahPageLogEntity)

    @Query("DELETE FROM khatmah_page_logs WHERE khatmahId = :khatmahId AND pageNumber = :pageNumber")
    suspend fun deletePageLog(khatmahId: Long, pageNumber: Int)

    @Query("DELETE FROM khatmah_plans WHERE id = :id")
    suspend fun deleteKhatmahById(id: Long)

    @Query("DELETE FROM khatmah_plans")
    suspend fun deleteAllKhatmahs()
}

@Dao
interface MemorizationDao {
    @Query("SELECT * FROM memorization_items ORDER BY createdAt DESC")
    fun observeAllItems(): Flow<List<MemorizationItemEntity>>

    @Query("SELECT * FROM memorization_items WHERE nextReviewAt IS NOT NULL ORDER BY nextReviewAt ASC")
    fun observeReviewQueue(): Flow<List<MemorizationItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: MemorizationItemEntity): Long

    @Update
    suspend fun updateItem(item: MemorizationItemEntity)

    @Query("DELETE FROM memorization_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("SELECT * FROM memorization_plans ORDER BY createdAt DESC")
    fun observeAllPlans(): Flow<List<MemorizationPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: MemorizationPlanEntity): Long

    @Update
    suspend fun updatePlan(plan: MemorizationPlanEntity)

    @Query("DELETE FROM memorization_plans WHERE id = :id")
    suspend fun deletePlanById(id: Long)

    @Query("DELETE FROM memorization_items")
    suspend fun deleteAllItems()

    @Query("DELETE FROM memorization_plans")
    suspend fun deleteAllPlans()
}

@Dao
interface RecitationDao {
    @Query("SELECT * FROM recitation_sessions ORDER BY createdAt DESC")
    fun observeAllSessions(): Flow<List<RecitationSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: RecitationSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMistakes(mistakes: List<RecitationMistakeEntity>)

    @Query("SELECT * FROM recitation_mistakes ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecentMistakes(limit: Int = 100): Flow<List<RecitationMistakeEntity>>

    @Query("SELECT * FROM recitation_mistakes WHERE sessionId = :sessionId ORDER BY ayahId ASC, wordPositionInAyah ASC")
    suspend fun getMistakesForSession(sessionId: Long): List<RecitationMistakeEntity>

    @Query("DELETE FROM recitation_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM recitation_sessions")
    suspend fun deleteAllSessions()
}
