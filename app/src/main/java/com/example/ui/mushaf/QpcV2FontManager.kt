package com.example.ui.mushaf

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import com.example.domain.model.MushafLineItem
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

data class PageTypographySpec(
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val slotHeightPx: Float,
    val fixedLineGapPx: Float,
    val surahHeaderHeightPx: Float,
    val surahHeaderFontSizePx: Float,
    val basmalahFontSizePx: Float,
    val widestLineNumber: Int,
    val isCenteredGroupedPage: Boolean
)

object QpcV2FontManager {
    private val typefaceCache = LruCache<Int, Typeface>(32)
    private val fontFamilyCache = LruCache<Int, FontFamily>(32)

    @Volatile
    private var surahTypeface: Typeface? = null

    @Volatile
    private var surahFontFamily: FontFamily? = null

    @Volatile
    private var ligatureCharsMap: Map<String, String>? = null

    fun getPageTypeface(context: Context, pageNumber: Int): Typeface {
        val safePage = pageNumber.coerceIn(1, 604)
        typefaceCache.get(safePage)?.let { return it }
        val loaded = Typeface.createFromAsset(context.applicationContext.assets, "fonts/qpc_v2/p$safePage.ttf")
        typefaceCache.put(safePage, loaded)
        return loaded
    }

    fun getPageFontFamily(context: Context, pageNumber: Int): FontFamily {
        val safePage = pageNumber.coerceIn(1, 604)
        fontFamilyCache.get(safePage)?.let { return it }
        val tf = getPageTypeface(context, safePage)
        val family = FontFamily(ComposeTypeface(tf))
        fontFamilyCache.put(safePage, family)
        return family
    }

    fun getSurahNamesTypeface(context: Context): Typeface {
        surahTypeface?.let { return it }
        return synchronized(this) {
            surahTypeface ?: Typeface.createFromAsset(
                context.applicationContext.assets,
                "fonts/surah-name-v4.ttf"
            ).also { surahTypeface = it }
        }
    }

    fun getSurahNamesFontFamily(context: Context): FontFamily {
        surahFontFamily?.let { return it }
        return synchronized(this) {
            surahFontFamily ?: FontFamily(ComposeTypeface(getSurahNamesTypeface(context)))
                .also { surahFontFamily = it }
        }
    }

    fun getLigatureCharsMap(context: Context): Map<String, String> {
        ligatureCharsMap?.let { return it }
        return synchronized(this) {
            ligatureCharsMap ?: run {
                val jsonText = context.applicationContext.assets
                    .open("fonts/ligatures.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val root = JSONObject(jsonText)
                buildMap {
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val entry = root.optJSONObject(key)
                        val ch = entry?.optString("char")
                        if (!ch.isNullOrEmpty()) {
                            put(key, ch)
                        }
                    }
                }
            }.also { ligatureCharsMap = it }
        }
    }

    /**
     * Resolves ("surah-icon", "surahNNN") glyph strings from QUL's ligatures.json
     * so "سورة + الاسم" renders as a single unified calligraphic unit in surah-name-v4.ttf.
     */
    fun resolveSurahHeaderGlyphs(context: Context, surahId: Int): Pair<String, String> {
        val map = getLigatureCharsMap(context)
        val iconGlyph = map["surah-icon"] ?: "surah-icon"
        val padded = surahId.coerceIn(1, 114).toString().padStart(3, '0')
        val nameGlyph = map["surah$padded"] ?: "surah$padded"
        return iconGlyph to nameGlyph
    }

    /**
     * Computes exact pixel font sizing for the page from:
     * 1) The widest line measured using the page's dedicated QPC V2 font (p{N}.ttf)
     *    and p1.ttf for any Basmalah line, with zero letter spacing.
     * 2) The available vertical height so all lines fit cleanly with zero clipping and zero scrolling.
     * 3) Identical uniform Surah header height & font size across all 114 surahs.
     */
    fun computePageTypographyPx(
        pageNumber: Int,
        lines: List<MushafLineItem>,
        availableWidthPx: Float,
        availableHeightPx: Float,
        density: Float,
        pageTypeface: Typeface,
        p1Typeface: Typeface,
        surahTypeface: Typeface,
        ligatureChars: Map<String, String>
    ): PageTypographySpec {
        val safeWidth = availableWidthPx.coerceAtLeast(100f)
        val safeHeight = availableHeightPx.coerceAtLeast(120f)

        val refSize = 100f
        val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = pageTypeface
            textSize = refSize
        }
        val p1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = p1Typeface
            textSize = refSize
        }
        val surahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = surahTypeface
            textSize = refSize
        }

        val isCenteredGrouped = pageNumber == 1 || pageNumber == 2

        // Uniform Surah header frame height & font size for ALL 114 surahs on this screen size:
        val uniformHeaderHeightPx = (safeHeight / 15f).coerceIn(22f * density, 54f * density)
        val iconGlyph = ligatureChars["surah-icon"] ?: "\uE000"
        // Measure widest surah across 1..114 (or 109 Al-Kafirun) so all 114 surahs share the exact same font size
        var maxSurahEm = 0f
        for (sId in 1..114) {
            val nameGlyph = ligatureChars["surah${sId.toString().padStart(3, '0')}"] ?: ""
            if (nameGlyph.isNotEmpty()) {
                val w = (surahPaint.measureText(iconGlyph) + surahPaint.measureText(nameGlyph)) / refSize
                if (w > maxSurahEm) maxSurahEm = w
            }
        }
        if (maxSurahEm <= 0f) maxSurahEm = 3.1f
        val surahInnerWidthPx = (safeWidth - 32f * density).coerceAtLeast(60f)
        val maxSurahFontByWidth = (surahInnerWidthPx * 0.85f) / (maxSurahEm + 0.25f)
        val maxSurahFontByHeight = uniformHeaderHeightPx * 0.72f
        val uniformSurahFontPx = min(maxSurahFontByWidth, maxSurahFontByHeight).coerceAtLeast(12f)

        // Find the widest text/basmalah line on this page
        var minFontByWidth = Float.MAX_VALUE
        var widestLineNumber = lines.firstOrNull()?.lineNumber ?: 1
        val usableLineWidthPx = (safeWidth - 4f).coerceAtLeast(60f)

        var basmalahMaxFontByWidth = Float.MAX_VALUE

        for (line in lines) {
            when (line) {
                is MushafLineItem.WordsLine -> {
                    if (line.words.isEmpty()) continue
                    val sumWordEm = line.words.sumOf {
                        pagePaint.measureText(it.textQpcV2).toDouble()
                    }.toFloat() / refSize
                    val gapCount = max(0, line.words.size - 1)
                    val gapRatio = if (line.isCentered) 0.14f else 0.11f
                    val effectiveEm = (sumWordEm + gapCount * gapRatio).coerceAtLeast(1f)
                    val lineFitPx = usableLineWidthPx / effectiveEm
                    if (lineFitPx < minFontByWidth) {
                        minFontByWidth = lineFitPx
                        widestLineNumber = line.lineNumber
                    }
                }

                is MushafLineItem.BasmalahLine -> {
                    if (line.words.isNotEmpty()) {
                        val sumWordEm = line.words.sumOf {
                            p1Paint.measureText(it.textQpcV2).toDouble()
                        }.toFloat() / refSize
                        val gapCount = max(0, line.words.size - 1)
                        val effectiveEm = (sumWordEm + gapCount * 0.15f).coerceAtLeast(1f)
                        val fitPx = usableLineWidthPx / effectiveEm
                        if (fitPx < basmalahMaxFontByWidth) {
                            basmalahMaxFontByWidth = fitPx
                        }
                    }
                }

                is MushafLineItem.SurahHeaderLine -> Unit
            }
        }

        if (minFontByWidth == Float.MAX_VALUE) {
            minFontByWidth = 20f * density
        }

        return if (isCenteredGrouped) {
            val fixedGapPx = (safeHeight * 0.012f).coerceIn(4f * density, 10f * density)
            val textLineCount = lines.count { it !is MushafLineItem.SurahHeaderLine }.coerceAtLeast(1)
            val gapsCount = (lines.size - 1).coerceAtLeast(1)
            val remainingHeight = (safeHeight - uniformHeaderHeightPx - fixedGapPx * gapsCount).coerceAtLeast(textLineCount * 16f)
            val slotH = remainingHeight / textLineCount.toFloat()
            // Grouped tightly in center like printed Fatiha & Baqarah start
            val maxFontByHeight = slotH / 1.44f
            val finalFont = min(minFontByWidth, maxFontByHeight).coerceAtLeast(10f)
            val lineHeight = (finalFont * 1.38f).coerceAtMost(slotH)
            val basmalahFont = min(finalFont * 0.96f, basmalahMaxFontByWidth).coerceAtLeast(10f)
            PageTypographySpec(
                fontSizePx = finalFont,
                lineHeightPx = lineHeight,
                slotHeightPx = lineHeight,
                fixedLineGapPx = fixedGapPx,
                surahHeaderHeightPx = uniformHeaderHeightPx,
                surahHeaderFontSizePx = uniformSurahFontPx,
                basmalahFontSizePx = basmalahFont,
                widestLineNumber = widestLineNumber,
                isCenteredGroupedPage = true
            )
        } else {
            val totalSlots = lines.size.coerceAtLeast(15)
            val slotH = safeHeight / totalSlots.toFloat()
            val maxFontByHeight = slotH / 1.44f
            val finalFont = min(minFontByWidth, maxFontByHeight).coerceAtLeast(9f)
            val lineHeight = (finalFont * 1.40f).coerceAtMost(slotH)
            val basmalahFont = min(min(finalFont, slotH / 1.44f), basmalahMaxFontByWidth).coerceAtLeast(9f)
            PageTypographySpec(
                fontSizePx = finalFont,
                lineHeightPx = lineHeight,
                slotHeightPx = slotH,
                fixedLineGapPx = 0f,
                surahHeaderHeightPx = uniformHeaderHeightPx,
                surahHeaderFontSizePx = uniformSurahFontPx,
                basmalahFontSizePx = basmalahFont,
                widestLineNumber = widestLineNumber,
                isCenteredGroupedPage = false
            )
        }
    }
}
