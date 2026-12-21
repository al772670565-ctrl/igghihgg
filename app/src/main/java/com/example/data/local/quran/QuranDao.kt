package com.example.data.local.quran

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {
    @Query("SELECT * FROM surahs ORDER BY id ASC")
    fun observeAllSurahs(): Flow<List<SurahEntity>>

    @Query("SELECT * FROM surahs ORDER BY id ASC")
    suspend fun getAllSurahs(): List<SurahEntity>

    @Query("SELECT * FROM surahs WHERE id = :surahId LIMIT 1")
    suspend fun getSurahById(surahId: Int): SurahEntity?

    @Query("SELECT * FROM mushaf_words WHERE pageNumber = :pageNumber ORDER BY lineNumber ASC, wordIndexInPage ASC")
    suspend fun getWordsForPage(pageNumber: Int): List<MushafWordEntity>

    @Query("SELECT * FROM ayahs WHERE pageNumber = :pageNumber ORDER BY id ASC")
    suspend fun getAyahsForPage(pageNumber: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE id BETWEEN :startAyahId AND :endAyahId ORDER BY id ASC")
    suspend fun getAyahsInRange(startAyahId: Int, endAyahId: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE surahId = :surahId AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getAyah(surahId: Int, ayahNumber: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE id = :ayahId LIMIT 1")
    suspend fun getAyahById(ayahId: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE juzNumber = :juzNumber ORDER BY id ASC LIMIT 1")
    suspend fun getFirstAyahOfJuz(juzNumber: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE hizbNumber = :hizbNumber ORDER BY id ASC LIMIT 1")
    suspend fun getFirstAyahOfHizb(hizbNumber: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE surahId = :surahId ORDER BY id ASC")
    suspend fun getAyahsForSurah(surahId: Int): List<AyahEntity>

    @Query("SELECT * FROM mushaf_words WHERE ayahId BETWEEN :startAyahId AND :endAyahId ORDER BY ayahId ASC, positionInAyah ASC")
    suspend fun getWordsForAyahRange(startAyahId: Int, endAyahId: Int): List<MushafWordEntity>

    @Query("SELECT * FROM tafsir_sources ORDER BY id ASC")
    suspend fun getTafsirSources(): List<TafsirSourceEntity>

    @Query("SELECT * FROM tafsir_entries WHERE tafsirId = :tafsirId AND ayahId IN (:ayahIds) ORDER BY ayahId ASC")
    suspend fun getTafsirForAyahIds(tafsirId: Int, ayahIds: List<Int>): List<TafsirEntryEntity>

    @Query("SELECT * FROM word_meanings WHERE ayahId IN (:ayahIds) ORDER BY ayahId ASC, wordNo ASC")
    suspend fun getWordMeaningsForAyahIds(ayahIds: List<Int>): List<WordMeaningEntity>

    @Query(
        """
        SELECT a.* FROM ayahs a
        INNER JOIN ayah_search_index s ON a.id = s.ayahId
        WHERE s.textNormalized LIKE '%' || :normalizedQuery || '%'
           OR a.textUthmani LIKE '%' || :rawQuery || '%'
        ORDER BY a.id ASC
        LIMIT :limit
        """
    )
    suspend fun searchAyahs(normalizedQuery: String, rawQuery: String, limit: Int = 120): List<AyahEntity>

    @Query("SELECT COUNT(*) FROM ayahs")
    suspend fun getTotalAyahCount(): Int

    @Query("SELECT COUNT(*) FROM surahs")
    suspend fun getTotalSurahCount(): Int

    @Query("SELECT COUNT(*) FROM word_meanings")
    suspend fun getTotalWordMeaningsCount(): Int

    @Query("SELECT * FROM mushaf_v2_layout WHERE pageNumber = :pageNumber ORDER BY lineNumber ASC")
    suspend fun getV2LayoutForPage(pageNumber: Int): List<MushafV2LayoutEntity>

    @Query("SELECT * FROM mushaf_v2_words WHERE id BETWEEN :firstWordId AND :lastWordId ORDER BY id ASC")
    suspend fun getV2WordsInIdRange(firstWordId: Int, lastWordId: Int): List<MushafV2WordEntity>

    @Query("SELECT * FROM mushaf_v2_words WHERE pageNumber = :pageNumber ORDER BY id ASC")
    suspend fun getV2WordsForPage(pageNumber: Int): List<MushafV2WordEntity>

    @Query("SELECT * FROM mushaf_v2_words WHERE ayahId = 1 AND positionInAyah <= 4 ORDER BY positionInAyah ASC")
    suspend fun getBasmalahV2Words(): List<MushafV2WordEntity>

    @Query("SELECT * FROM ayahs WHERE id IN (:ayahIds) ORDER BY id ASC")
    suspend fun getAyahsByIds(ayahIds: List<Int>): List<AyahEntity>

    @Query("SELECT COUNT(DISTINCT pageNumber) FROM mushaf_v2_layout")
    suspend fun getV2DistinctPageCount(): Int

    @Query("SELECT surahNumber FROM mushaf_v2_layout WHERE lineType = 'surah_name' ORDER BY pageNumber ASC, lineNumber ASC")
    suspend fun getAllV2SurahHeaderNumbers(): List<Int>
}

