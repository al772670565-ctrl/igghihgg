package com.example.data.local.quran

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Ayah
import com.example.domain.model.MushafWord
import com.example.domain.model.Surah
import com.example.domain.model.TafsirSource

@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val id: Int,
    val nameArabic: String,
    val nameSimple: String,
    val revelationPlace: String,
    val revelationOrder: Int,
    val versesCount: Int,
    val bismillahPre: Int,
    val startPage: Int,
    val endPage: Int
) {
    fun toDomain() = Surah(
        id = id,
        nameArabic = nameArabic,
        nameSimple = nameSimple,
        revelationPlace = revelationPlace,
        revelationOrder = revelationOrder,
        versesCount = versesCount,
        bismillahPre = bismillahPre == 1,
        startPage = startPage,
        endPage = endPage
    )
}

@Entity(
    tableName = "ayahs",
    indices = [
        Index(value = ["surahId"]),
        Index(value = ["verseKey"]),
        Index(value = ["pageNumber"])
    ]
)
data class AyahEntity(
    @PrimaryKey val id: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val verseKey: String,
    val pageNumber: Int,
    val juzNumber: Int,
    val hizbNumber: Int,
    val rubElHizbNumber: Int,
    val sajdahNumber: Int?,
    val textUthmani: String,
    val textQpcHafs: String
) {
    fun toDomain() = Ayah(
        id = id,
        surahId = surahId,
        ayahNumber = ayahNumber,
        verseKey = verseKey,
        pageNumber = pageNumber,
        juzNumber = juzNumber,
        hizbNumber = hizbNumber,
        rubElHizbNumber = rubElHizbNumber,
        sajdahNumber = sajdahNumber,
        textUthmani = textUthmani,
        textQpcHafs = textQpcHafs
    )
}

@Entity(
    tableName = "mushaf_words",
    indices = [
        Index(value = ["pageNumber"]),
        Index(value = ["surahId"]),
        Index(value = ["verseKey"]),
        Index(value = ["ayahId"])
    ]
)
data class MushafWordEntity(
    @PrimaryKey val id: Int,
    val pageNumber: Int,
    val lineNumber: Int,
    val wordIndexInPage: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val verseKey: String,
    val ayahId: Int,
    val positionInAyah: Int,
    val charType: String,
    val textUthmani: String,
    val textQpcHafs: String
) {
    fun toDomain() = MushafWord(
        id = id,
        pageNumber = pageNumber,
        lineNumber = lineNumber,
        wordIndexInPage = wordIndexInPage,
        surahId = surahId,
        ayahNumber = ayahNumber,
        verseKey = verseKey,
        ayahId = ayahId,
        positionInAyah = positionInAyah,
        charType = charType,
        textUthmani = textUthmani,
        textQpcHafs = textQpcHafs
    )
}

@Entity(tableName = "tafsir_sources")
data class TafsirSourceEntity(
    @PrimaryKey val id: Int,
    val nameArabic: String,
    val authorArabic: String,
    val slug: String
) {
    fun toDomain() = TafsirSource(
        id = id,
        nameArabic = nameArabic,
        authorArabic = authorArabic,
        slug = slug
    )
}

@Entity(
    tableName = "tafsir_entries",
    primaryKeys = ["tafsirId", "ayahId"],
    indices = [Index(value = ["ayahId"])]
)
data class TafsirEntryEntity(
    val tafsirId: Int,
    val ayahId: Int,
    val verseKey: String,
    val text: String
)

@Entity(
    tableName = "word_meanings",
    indices = [Index(value = ["ayahId"])]
)
data class WordMeaningEntity(
    @PrimaryKey val id: Int,
    val ayahId: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val wordNo: Int,
    val span: Int,
    val kalima: String,
    val meaningText: String,
    val sourceName: String
)

@Entity(
    tableName = "ayah_search_index",
    indices = [
        Index(value = ["textPlain"]),
        Index(value = ["textNormalized"])
    ]
)
data class AyahSearchIndexEntity(
    @PrimaryKey val ayahId: Int,
    val textPlain: String,
    val textNormalized: String
)

@Entity(
    tableName = "mushaf_v2_layout",
    indices = [Index(value = ["pageNumber"])]
)
data class MushafV2LayoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val pageNumber: Int,
    val lineNumber: Int,
    val lineType: String,
    val isCentered: Int,
    val firstWordId: Int?,
    val lastWordId: Int?,
    val surahNumber: Int?
)

@Entity(
    tableName = "mushaf_v2_words",
    indices = [
        Index(value = ["pageNumber"]),
        Index(value = ["ayahId"])
    ]
)
data class MushafV2WordEntity(
    @PrimaryKey val id: Int,
    val pageNumber: Int,
    val lineNumber: Int,
    val positionInLine: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val ayahId: Int,
    val verseKey: String,
    val positionInAyah: Int,
    val charType: String,
    val textQpcV2: String
) {
    fun toDomain() = MushafWord(
        id = id,
        pageNumber = pageNumber,
        lineNumber = lineNumber,
        wordIndexInPage = positionInLine,
        surahId = surahId,
        ayahNumber = ayahNumber,
        verseKey = verseKey,
        ayahId = ayahId,
        positionInAyah = positionInAyah,
        charType = charType,
        textUthmani = textQpcV2,
        textQpcHafs = textQpcV2,
        textQpcV2 = textQpcV2
    )
}
