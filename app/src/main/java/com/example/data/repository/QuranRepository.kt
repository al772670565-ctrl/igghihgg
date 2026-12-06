package com.example.data.repository

import com.example.data.local.quran.QuranDao
import com.example.domain.model.Ayah
import com.example.domain.model.AyahSearchResult
import com.example.domain.model.MushafLineItem
import com.example.domain.model.MushafPageData
import com.example.domain.model.MushafWord
import com.example.domain.model.Surah
import com.example.domain.model.TafsirItem
import com.example.domain.model.TafsirSource
import com.example.domain.model.WordMeaningEntry
import com.example.domain.model.WordMeaningsAyahGroup
import com.example.recitation.QuranTextNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class QuranRepository(private val quranDao: QuranDao) {

    fun observeAllSurahs(): Flow<List<Surah>> =
        quranDao.observeAllSurahs().map { list -> list.map { it.toDomain() } }

    suspend fun getAllSurahs(): List<Surah> =
        quranDao.getAllSurahs().map { it.toDomain() }

    suspend fun getSurahById(surahId: Int): Surah? =
        quranDao.getSurahById(surahId)?.toDomain()

    suspend fun getAyahsForSurah(surahId: Int): List<Ayah> =
        quranDao.getAyahsForSurah(surahId).map { it.toDomain() }

    suspend fun getAyahsInRange(startAyahId: Int, endAyahId: Int): List<Ayah> {
        val lo = minOf(startAyahId, endAyahId)
        val hi = maxOf(startAyahId, endAyahId)
        return quranDao.getAyahsInRange(lo, hi).map { it.toDomain() }
    }

    suspend fun getWordsForAyahRange(startAyahId: Int, endAyahId: Int): List<MushafWord> {
        val lo = minOf(startAyahId, endAyahId)
        val hi = maxOf(startAyahId, endAyahId)
        return quranDao.getWordsForAyahRange(lo, hi).map { it.toDomain() }
    }

    suspend fun getAyahById(ayahId: Int): Ayah? =
        quranDao.getAyahById(ayahId)?.toDomain()

    suspend fun getAyah(surahId: Int, ayahNumber: Int): Ayah? =
        quranDao.getAyah(surahId, ayahNumber)?.toDomain()

    suspend fun getFirstPageOfJuz(juzNumber: Int): Int =
        quranDao.getFirstAyahOfJuz(juzNumber)?.pageNumber ?: 1

    suspend fun getFirstPageOfHizb(hizbNumber: Int): Int =
        quranDao.getFirstAyahOfHizb(hizbNumber)?.pageNumber ?: 1

    suspend fun getTafsirSources(): List<TafsirSource> =
        quranDao.getTafsirSources().map { it.toDomain() }

    suspend fun getTafsirForAyahIds(tafsirId: Int, ayahIds: List<Int>): List<TafsirItem> {
        if (ayahIds.isEmpty()) return emptyList()
        val ayahs = getAyahsInRange(ayahIds.min(), ayahIds.max()).associateBy { it.id }
        val surahs = getAllSurahs().associateBy { it.id }
        val entries = quranDao.getTafsirForAyahIds(tafsirId, ayahIds).associateBy { it.ayahId }
        return ayahIds.mapNotNull { aid ->
            val ayah = ayahs[aid] ?: return@mapNotNull null
            val surahName = surahs[ayah.surahId]?.nameArabic ?: ""
            val tafsirText = entries[aid]?.text?.takeIf { it.isNotBlank() }
                ?: "لم يرد نص مستقل لهذا الموضع في هذا التفسير (راجع الآية السابقة أو التالية)."
            TafsirItem(ayah = ayah, surahName = surahName, tafsirText = tafsirText)
        }
    }

    suspend fun getWordMeaningsForAyahIds(ayahIds: List<Int>): List<WordMeaningsAyahGroup> {
        if (ayahIds.isEmpty()) return emptyList()
        val ayahs = getAyahsInRange(ayahIds.min(), ayahIds.max()).associateBy { it.id }
        val surahs = getAllSurahs().associateBy { it.id }
        val grouped = quranDao.getWordMeaningsForAyahIds(ayahIds)
            .map {
                WordMeaningEntry(
                    id = it.id,
                    ayahId = it.ayahId,
                    surahId = it.surahId,
                    ayahNumber = it.ayahNumber,
                    wordNo = it.wordNo,
                    span = it.span,
                    kalima = it.kalima,
                    meaningText = it.meaningText,
                    sourceName = it.sourceName
                )
            }
            .groupBy { it.ayahId }

        return ayahIds.mapNotNull { aid ->
            val ayah = ayahs[aid] ?: return@mapNotNull null
            val surahName = surahs[ayah.surahId]?.nameArabic ?: ""
            WordMeaningsAyahGroup(
                ayah = ayah,
                surahName = surahName,
                entries = grouped[aid].orEmpty()
            )
        }
    }

    suspend fun searchQuran(rawQuery: String, limit: Int = 120): List<AyahSearchResult> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return emptyList()
        val normalized = QuranTextNormalizer.normalizeForSearch(trimmed)
        if (normalized.isEmpty()) return emptyList()
        val surahs = getAllSurahs().associateBy { it.id }
        return quranDao.searchAyahs(normalizedQuery = normalized, rawQuery = trimmed, limit = limit)
            .map { entity ->
                val ayah = entity.toDomain()
                AyahSearchResult(
                    ayah = ayah,
                    surahName = surahs[ayah.surahId]?.nameArabic ?: ""
                )
            }
    }

    suspend fun getMushafPage(pageNumber: Int): MushafPageData {
        val safePage = pageNumber.coerceIn(1, 604)
        val words = quranDao.getWordsForPage(safePage).map { it.toDomain() }
        val ayahs = quranDao.getAyahsForPage(safePage).map { it.toDomain() }
        val surahsById = getAllSurahs().associateBy { it.id }

        val wordsByLine: Map<Int, List<MushafWord>> = words.groupBy { it.lineNumber }
        val headerLines = mutableMapOf<Int, MushafLineItem.SurahHeaderLine>()
        val basmalahLines = mutableMapOf<Int, MushafLineItem.BasmalahLine>()

        val surahStartsOnPage = words
            .filter { it.ayahNumber == 1 && it.positionInAyah == 1 && !it.isEndMarker }
            .distinctBy { it.surahId }

        for (startWord in surahStartsOnPage) {
            val surah = surahsById[startWord.surahId] ?: continue
            val firstLine = startWord.lineNumber
            if (surah.bismillahPre) {
                if (firstLine == 2) {
                    basmalahLines[1] = MushafLineItem.BasmalahLine(lineNumber = 1, surahId = surah.id)
                } else {
                    if (firstLine - 2 >= 1) {
                        headerLines[firstLine - 2] = MushafLineItem.SurahHeaderLine(firstLine - 2, surah)
                    }
                    if (firstLine - 1 >= 1) {
                        basmalahLines[firstLine - 1] = MushafLineItem.BasmalahLine(firstLine - 1, surah.id)
                    }
                }
            } else {
                if (firstLine - 1 >= 1) {
                    headerLines[firstLine - 1] = MushafLineItem.SurahHeaderLine(firstLine - 1, surah)
                }
            }
        }

        if (safePage < 604 && 15 !in wordsByLine && 15 !in headerLines && 15 !in basmalahLines) {
            val nextPageWords = quranDao.getWordsForPage(safePage + 1)
            val nextStart = nextPageWords.firstOrNull { it.ayahNumber == 1 && it.positionInAyah == 1 && it.lineNumber == 2 }
            if (nextStart != null) {
                val nextSurah = surahsById[nextStart.surahId]
                if (nextSurah != null && nextSurah.bismillahPre) {
                    headerLines[15] = MushafLineItem.SurahHeaderLine(15, nextSurah)
                }
            }
        }

        val isCenteredPage = safePage == 1 || safePage == 2
        val maxLine = if (isCenteredPage) 8 else 15

        val lineItems = buildList {
            for (ln in 1..maxLine) {
                when {
                    ln in headerLines -> add(headerLines.getValue(ln))
                    ln in basmalahLines -> add(basmalahLines.getValue(ln))
                    ln in wordsByLine -> add(
                        MushafLineItem.WordsLine(
                            lineNumber = ln,
                            words = wordsByLine.getValue(ln),
                            isCentered = isCenteredPage
                        )
                    )
                }
            }
        }

        val firstAyah = ayahs.firstOrNull()
        val primarySurah = firstAyah?.let { surahsById[it.surahId] }

        return MushafPageData(
            pageNumber = safePage,
            primarySurah = primarySurah,
            juzNumber = firstAyah?.juzNumber ?: 1,
            hizbNumber = firstAyah?.hizbNumber ?: 1,
            rubElHizbNumber = firstAyah?.rubElHizbNumber ?: 1,
            lines = lineItems,
            ayahsOnPage = ayahs
        )
    }
}
