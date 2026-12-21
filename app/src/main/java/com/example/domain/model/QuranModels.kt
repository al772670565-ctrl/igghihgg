package com.example.domain.model

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM
}

enum class ShareCardTheme(val labelResName: String) {
    LIGHT("فاتح"),
    DARK("داكن"),
    PAPER("ورقي"),
    CALM_GREEN("أخضر هادئ")
}

data class Surah(
    val id: Int,
    val nameArabic: String,
    val nameSimple: String,
    val revelationPlace: String,
    val revelationOrder: Int,
    val versesCount: Int,
    val bismillahPre: Boolean,
    val startPage: Int,
    val endPage: Int
)

data class Ayah(
    val id: Int,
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
)

data class MushafWord(
    val id: Int,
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
    val textQpcHafs: String,
    val textQpcV2: String = textQpcHafs
) {
    val isEndMarker: Boolean get() = charType == "end"
}

sealed interface MushafLineItem {
    val lineNumber: Int

    data class SurahHeaderLine(
        override val lineNumber: Int,
        val surah: Surah
    ) : MushafLineItem

    data class BasmalahLine(
        override val lineNumber: Int,
        val words: List<MushafWord> = emptyList(),
        val surahId: Int = 0
    ) : MushafLineItem

    data class WordsLine(
        override val lineNumber: Int,
        val words: List<MushafWord>,
        val isCentered: Boolean,
        val firstWordId: Int = 0,
        val lastWordId: Int = 0
    ) : MushafLineItem
}

data class MushafPageData(
    val pageNumber: Int,
    val primarySurah: Surah?,
    val juzNumber: Int,
    val hizbNumber: Int,
    val rubElHizbNumber: Int,
    val lines: List<MushafLineItem>,
    val ayahsOnPage: List<Ayah>
)

data class TafsirSource(
    val id: Int,
    val nameArabic: String,
    val authorArabic: String,
    val slug: String
)

data class TafsirItem(
    val ayah: Ayah,
    val surahName: String,
    val tafsirText: String
)

data class WordMeaningEntry(
    val id: Int,
    val ayahId: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val wordNo: Int,
    val span: Int,
    val kalima: String,
    val meaningText: String,
    val sourceName: String
)

data class WordMeaningsAyahGroup(
    val ayah: Ayah,
    val surahName: String,
    val entries: List<WordMeaningEntry>
)

data class AyahSearchResult(
    val ayah: Ayah,
    val surahName: String
)

data class ReciterInfo(
    val id: Int,
    val nameArabic: String,
    val styleArabic: String,
    val basePath: String
) {
    fun buildAyahAudioUrl(surahId: Int, ayahNumber: Int): String {
        val s = surahId.toString().padStart(3, '0')
        val a = ayahNumber.toString().padStart(3, '0')
        return "https://verses.quran.foundation/$basePath/$s$a.mp3"
    }
}

data class RepeatConfig(
    val repeatCount: Int = 1,
    val moveToNextAfterFinish: Boolean = false
)

object ReciterCatalog {
    val reciters = listOf(
        ReciterInfo(
            id = 7,
            nameArabic = "مشاري بن راشد العفاسي",
            styleArabic = "مرتل — حفص عن عاصم",
            basePath = "Alafasy/mp3"
        ),
        ReciterInfo(
            id = 6,
            nameArabic = "محمود خليل الحصري",
            styleArabic = "مرتل — حفص عن عاصم",
            basePath = "Husary/mp3"
        ),
        ReciterInfo(
            id = 2,
            nameArabic = "عبد الباسط عبد الصمد",
            styleArabic = "مرتل — حفص عن عاصم",
            basePath = "AbdulBaset/Murattal/mp3"
        ),
        ReciterInfo(
            id = 9,
            nameArabic = "محمد صديق المنشاوي",
            styleArabic = "مرتل — حفص عن عاصم",
            basePath = "Minshawi/Murattal/mp3"
        )
    )

    fun findById(id: Int): ReciterInfo = reciters.firstOrNull { it.id == id } ?: reciters.first()
}

fun Int.toArabicIndicDigits(): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return this.toString().map { ch ->
        if (ch in '0'..'9') digits[ch - '0'] else ch
    }.joinToString("")
}
