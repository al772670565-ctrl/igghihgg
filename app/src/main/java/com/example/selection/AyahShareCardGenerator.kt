package com.example.selection

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.Ayah
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.toArabicIndicDigits
import java.io.File

/**
 * Generates high-resolution Arabic Quranic share card bitmaps with full Uthmani diacritics,
 * selectable themes (Light, Dark, Paper, Calm Green), subtle ornament frame, and automatic
 * multi-card splitting for long multi-ayah selections without truncating any ayah.
 */
class AyahShareCardGenerator(private val context: Context) {

    data class CardPalette(
        val bg: Int,
        val cardSurface: Int,
        val border: Int,
        val textPrimary: Int,
        val accent: Int,
        val muted: Int
    )

    private fun paletteFor(theme: ShareCardTheme): CardPalette = when (theme) {
        ShareCardTheme.LIGHT -> CardPalette(
            bg = Color.parseColor("#F8F4E9"),
            cardSurface = Color.parseColor("#FFFDF8"),
            border = Color.parseColor("#A9C58E"),
            textPrimary = Color.parseColor("#25251F"),
            accent = Color.parseColor("#526B3D"),
            muted = Color.parseColor("#6B6B5C")
        )
        ShareCardTheme.DARK -> CardPalette(
            bg = Color.parseColor("#080A08"),
            cardSurface = Color.parseColor("#131914"),
            border = Color.parseColor("#526B3D"),
            textPrimary = Color.parseColor("#E9E1D2"),
            accent = Color.parseColor("#A8C58C"),
            muted = Color.parseColor("#B5AE9F")
        )
        ShareCardTheme.PAPER -> CardPalette(
            bg = Color.parseColor("#EFE9DA"),
            cardSurface = Color.parseColor("#F8F2E4"),
            border = Color.parseColor("#B8A88A"),
            textPrimary = Color.parseColor("#2B261D"),
            accent = Color.parseColor("#526B3D"),
            muted = Color.parseColor("#6E6555")
        )
        ShareCardTheme.CALM_GREEN -> CardPalette(
            bg = Color.parseColor("#EBF2E4"),
            cardSurface = Color.parseColor("#F5F9F0"),
            border = Color.parseColor("#88AC6B"),
            textPrimary = Color.parseColor("#213119"),
            accent = Color.parseColor("#3E572C"),
            muted = Color.parseColor("#556B47")
        )
    }

    fun generateCardBitmaps(
        range: SelectedAyahRange,
        theme: ShareCardTheme
    ): List<Bitmap> {
        val palette = paletteFor(theme)
        val uthmaniTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.uthmanic_hafs)
        }.getOrNull() ?: Typeface.SERIF
        val uiTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic_semibold)
        }.getOrNull() ?: Typeface.SANS_SERIF

        val cardWidth = 1080
        val horizontalPadding = 96f
        val textMaxWidth = (cardWidth - horizontalPadding * 2).toInt()

        val quranPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = 52f
            typeface = uthmaniTypeface
        }

        // Chunk ayahs across multiple cards when text height exceeds 900px so cards stay crisp and balanced
        val chunks = splitAyahsIntoCards(range.ayahs, quranPaint, textMaxWidth, maxTextHeightPx = 900)
        val totalCards = chunks.size

        return chunks.mapIndexed { index, chunkAyahs ->
            renderSingleCard(
                chunkAyahs = chunkAyahs,
                range = range,
                cardIndex = index,
                totalCards = totalCards,
                palette = palette,
                quranPaint = quranPaint,
                uiTypeface = uiTypeface,
                cardWidth = cardWidth,
                textMaxWidth = textMaxWidth
            )
        }
    }

    private fun buildFormattedChunkText(ayahs: List<Ayah>): String {
        return ayahs.joinToString("  ") { ayah ->
            "${ayah.textUthmani} ﴿${ayah.ayahNumber.toArabicIndicDigits()}﴾"
        }
    }

    private fun measureStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(18f, 1.25f)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .build()
    }

    private fun splitAyahsIntoCards(
        ayahs: List<Ayah>,
        paint: TextPaint,
        textMaxWidth: Int,
        maxTextHeightPx: Int
    ): List<List<Ayah>> {
        if (ayahs.size <= 1) return listOf(ayahs)
        val result = mutableListOf<List<Ayah>>()
        var current = mutableListOf<Ayah>()
        for (ayah in ayahs) {
            val candidate = current + ayah
            val formatted = buildFormattedChunkText(candidate)
            val layout = measureStaticLayout(formatted, paint, textMaxWidth)
            if (current.isNotEmpty() && (layout.height > maxTextHeightPx || formatted.length > 480)) {
                result.add(current)
                current = mutableListOf(ayah)
            } else {
                current.add(ayah)
            }
        }
        if (current.isNotEmpty()) result.add(current)
        return result
    }

    private fun renderSingleCard(
        chunkAyahs: List<Ayah>,
        range: SelectedAyahRange,
        cardIndex: Int,
        totalCards: Int,
        palette: CardPalette,
        quranPaint: TextPaint,
        uiTypeface: Typeface,
        cardWidth: Int,
        textMaxWidth: Int
    ): Bitmap {
        val text = buildFormattedChunkText(chunkAyahs)
        val textLayout = measureStaticLayout(text, quranPaint, textMaxWidth)

        val headerHeight = 140f
        val footerHeight = 140f
        val verticalMargin = 80f
        val cardHeight = (verticalMargin * 2 + headerHeight + textLayout.height + footerHeight)
            .toInt()
            .coerceAtLeast(720)

        val bitmap = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.bg)

        val frameInset = 36f
        val frameRect = RectF(frameInset, frameInset, cardWidth - frameInset, cardHeight - frameInset)
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardSurface
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            alpha = 110
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }

        canvas.drawRoundRect(frameRect, 36f, 36f, surfacePaint)
        canvas.drawRoundRect(frameRect, 36f, 36f, borderPaint)
        canvas.drawRoundRect(
            RectF(frameInset + 12f, frameInset + 12f, cardWidth - frameInset - 12f, cardHeight - frameInset - 12f),
            28f,
            28f,
            innerBorderPaint
        )

        // Top Surah reference pill
        val refPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            textSize = 30f
            typeface = uiTypeface
            textAlign = Paint.Align.CENTER
        }
        val refTitle = if (totalCards > 1) {
            "${range.arabicReferenceLabel}  (${(cardIndex + 1).toArabicIndicDigits()}/${totalCards.toArabicIndicDigits()})"
        } else {
            range.arabicReferenceLabel
        }
        canvas.drawText(refTitle, cardWidth / 2f, frameInset + 82f, refPaint)

        // Subtle divider line under reference
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            alpha = 130
            strokeWidth = 2f
        }
        canvas.drawLine(cardWidth * 0.25f, frameInset + 106f, cardWidth * 0.75f, frameInset + 106f, linePaint)

        // Draw authentic Uthmani Quranic text
        canvas.save()
        val textStartY = frameInset + headerHeight + ((cardHeight - frameInset * 2 - headerHeight - footerHeight - textLayout.height) / 2f).coerceAtLeast(0f)
        canvas.translate((cardWidth - textMaxWidth) / 2f, textStartY)
        textLayout.draw(canvas)
        canvas.restore()

        // Footer with small subtle Mishkah logo & name
        val footerY = cardHeight - frameInset - 54f
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 24f
            typeface = uiTypeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("تطبيق مشكاة للقرآن الكريم", cardWidth / 2f, footerY, brandPaint)

        runCatching {
            val logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.ic_mishkah_logo)
            if (logoBmp != null) {
                val logoSize = 42
                val scaled = Bitmap.createScaledBitmap(logoBmp, logoSize, logoSize, true)
                canvas.drawBitmap(scaled, frameInset + 38f, footerY - 32f, null)
            }
        }

        return bitmap
    }

    fun saveAndShareCards(range: SelectedAyahRange, theme: ShareCardTheme): List<Uri> {
        val bitmaps = generateCardBitmaps(range, theme)
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        val uris = ArrayList<Uri>(bitmaps.size)
        val authority = "${context.packageName}.fileprovider"

        bitmaps.forEachIndexed { idx, bmp ->
            val file = File(dir, "mishkah_ayah_${System.currentTimeMillis()}_$idx.png")
            file.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            uris.add(FileProvider.getUriForFile(context, authority, file))
        }

        val shareIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_TEXT, AyahCopyManager().formatForCopy(range, CopyFormatMode.WITH_REFERENCE))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/png"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, AyahCopyManager().formatForCopy(range, CopyFormatMode.WITH_REFERENCE))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(shareIntent, "مشاركة البطاقة القرآنية").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return uris
    }
}
