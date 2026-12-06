package com.example.selection

import com.example.domain.model.Ayah
import com.example.domain.model.toArabicIndicDigits

/**
 * Immutable representation of an ordered selection of one or more consecutive Quranic ayahs,
 * including across line wraps and page boundaries.
 */
data class SelectedAyahRange(
    val anchorAyahId: Int,
    val focusAyahId: Int,
    val ayahs: List<Ayah>,
    val surahNamesById: Map<Int, String>
) {
    val startAyahId: Int get() = ayahs.first().id
    val endAyahId: Int get() = ayahs.last().id
    val startAyah: Ayah get() = ayahs.first()
    val endAyah: Ayah get() = ayahs.last()
    val startSurahId: Int get() = startAyah.surahId
    val endSurahId: Int get() = endAyah.surahId
    val startAyahNumber: Int get() = startAyah.ayahNumber
    val endAyahNumber: Int get() = endAyah.ayahNumber
    val startPage: Int get() = startAyah.pageNumber
    val endPage: Int get() = endAyah.pageNumber
    val ayahCount: Int get() = ayahs.size
    val ayahIds: Set<Int> get() = ayahs.map { it.id }.toSet()

    fun containsAyah(ayahId: Int): Boolean = ayahId in startAyahId..endAyahId

    val displaySurahLabel: String
        get() {
            val firstSurah = surahNamesById[startSurahId] ?: "سورة $startSurahId"
            return if (startSurahId == endSurahId) {
                firstSurah
            } else {
                val lastSurah = surahNamesById[endSurahId] ?: "سورة $endSurahId"
                "$firstSurah — $lastSurah"
            }
        }

    val verseKeyRangeLabel: String
        get() = if (startAyahId == endAyahId) {
            startAyah.verseKey
        } else {
            "${startAyah.verseKey}..${endAyah.verseKey}"
        }

    val arabicReferenceLabel: String
        get() = if (startAyahId == endAyahId) {
            "سورة $displaySurahLabel • آية ${startAyahNumber.toArabicIndicDigits()}"
        } else if (startSurahId == endSurahId) {
            "سورة $displaySurahLabel • الآيات ${startAyahNumber.toArabicIndicDigits()} - ${endAyahNumber.toArabicIndicDigits()}"
        } else {
            val s1 = surahNamesById[startSurahId] ?: ""
            val s2 = surahNamesById[endSurahId] ?: ""
            "$s1 (${startAyahNumber.toArabicIndicDigits()}) — $s2 (${endAyahNumber.toArabicIndicDigits()})"
        }
}
