package com.example.selection

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.domain.model.toArabicIndicDigits

enum class CopyFormatMode {
    TEXT_ONLY,
    WITH_REFERENCE
}

/**
 * Copies authentic Uthmani Quranic text directly from the trusted source records
 * in SelectedAyahRange, preserving diacritics, waqf signs, and verse ordering without
 * including rendered UI elements or page numbers.
 */
class AyahCopyManager(private val context: Context? = null) {

    fun formatForCopy(range: SelectedAyahRange, mode: CopyFormatMode): String {
        val ayahs = range.ayahs
        if (ayahs.isEmpty()) return ""

        val pureBody = if (ayahs.size == 1) {
            ayahs.first().textUthmani
        } else {
            ayahs.joinToString(separator = " ") { ayah ->
                "${ayah.textUthmani} ﴿${ayah.ayahNumber.toArabicIndicDigits()}﴾"
            }
        }

        return when (mode) {
            CopyFormatMode.TEXT_ONLY -> pureBody
            CopyFormatMode.WITH_REFERENCE -> buildString {
                append("﴿")
                append(pureBody)
                append("﴾\n")
                append("[")
                append(range.arabicReferenceLabel)
                append("]")
            }
        }
    }

    fun copyToClipboard(range: SelectedAyahRange, mode: CopyFormatMode): String {
        val formatted = formatForCopy(range, mode)
        val appContext = context ?: return formatted
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Quran Ayah", formatted))
        return formatted
    }
}
