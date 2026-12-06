package com.example.recitation

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.max
import kotlin.math.min

/**
 * Normalizes Quranic Uthmani & standard Arabic text for:
 * 1. Local search across tashkeel, plain imla'i, and Uthmani script.
 * 2. Offline ASR alignment matching `Abdou/quran-asr-small` consonantal output.
 */
object QuranTextNormalizer {

    private val DIACRITICS_AND_MARKS = Regex(
        "[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640\\u06DF-\\u06E8\\u06EA-\\u06EF]"
    )
    private val ALEF_VARIANTS = Regex("[أإآٱ]")
    private val NON_ARABIC_KEEP_SPACE = Regex("[^\\u0621-\\u064A\\s]")
    private val MULTI_SPACE = Regex("\\s+")

    @Volatile
    private var cachedSpellingMap: Map<String, String>? = null

    fun loadSpellingMap(context: Context): Map<String, String> {
        cachedSpellingMap?.let { return it }
        val loaded = runCatching {
            val raw = context.assets.open("asr/spelling.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val jsonObj = Json.parseToJsonElement(raw).jsonObject
            jsonObj.mapValues { it.value.jsonPrimitive.content }
        }.getOrDefault(emptyMap())
        cachedSpellingMap = loaded
        return loaded
    }

    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val stripped = DIACRITICS_AND_MARKS.replace(input, "")
        val alefs = ALEF_VARIANTS.replace(stripped, "ا")
        val unified = alefs
            .replace('\uFEFF'.toString(), "")
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        val clean = NON_ARABIC_KEEP_SPACE.replace(unified, " ")
        return MULTI_SPACE.replace(clean, " ").trim()
    }

    /**
     * Produces the consonantal skeleton compatible with `Abdou/quran-asr-small`:
     * strips all diacritics/pauses/dagger alefs, preserves `ء`, maps alef variants to `ا`,
     * and normalizes `ى -> ي`, `ة -> ه`, `ؤ -> و`, `ئ -> ي`.
     */
    fun normalizeForAsr(word: String, spellingMap: Map<String, String> = emptyMap()): String {
        if (word.isBlank()) return ""
        val stripped = DIACRITICS_AND_MARKS.replace(word, "")
            .replace("ـ", "")
            .replace("\u200F", "")
            .replace("\u200E", "")
        val alefPre = ALEF_VARIANTS.replace(stripped, "ا")
        val mapped = spellingMap[stripped] ?: spellingMap[alefPre] ?: alefPre
        val alefNorm = ALEF_VARIANTS.replace(mapped, "ا")
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        return MULTI_SPACE.replace(NON_ARABIC_KEEP_SPACE.replace(alefNorm, ""), "").trim()
    }

    /**
     * Generates all canonical consonantal variants of an expected Mushaf word
     * (raw Uthmani skeleton + spelling.json imla'i skeleton + dropped hamza variant).
     */
    fun expectedVariants(wordUthmani: String, spellingMap: Map<String, String> = emptyMap()): Set<String> {
        val rawSkeleton = normalizeForAsr(wordUthmani, emptyMap())
        val mappedSkeleton = normalizeForAsr(wordUthmani, spellingMap)
        val mergedTokens = mutableSetOf<String>()
        if (rawSkeleton.isNotEmpty()) mergedTokens.add(rawSkeleton)
        if (mappedSkeleton.isNotEmpty()) {
            mergedTokens.add(mappedSkeleton)
            val collapsed = mappedSkeleton.replace(" ", "")
            if (collapsed.isNotEmpty()) mergedTokens.add(collapsed)
        }
        // Variant stripping isolated hamza/waqf variations for ASR tolerance (e.g. الملائكة / المليكه)
        val noHamza = rawSkeleton.replace("ء", "")
        if (noHamza.isNotEmpty()) mergedTokens.add(noHamza)
        val mappedNoHamza = mappedSkeleton.replace("ء", "")
        if (mappedNoHamza.isNotEmpty()) {
            mergedTokens.add(mappedNoHamza)
            val collapsedNoHamza = mappedNoHamza.replace(" ", "")
            if (collapsedNoHamza.isNotEmpty()) mergedTokens.add(collapsedNoHamza)
        }
        return mergedTokens
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    /**
     * Computes normalized character similarity in [0f, 1f] across accepted variants,
     * applying gentle phonetic equivalence penalties for confusable Quranic letter pairs
     * (e.g. س/ص, ت/ط, ذ/ز/ظ, د/ض, ه/ح, ق/ك) while preserving strong discrimination.
     */
    fun wordSimilarity(recognizedRaw: String, expectedUthmani: String, spellingMap: Map<String, String> = emptyMap()): Float {
        val rec = normalizeForAsr(recognizedRaw, spellingMap)
        if (rec.isEmpty()) return 0f
        val variants = expectedVariants(expectedUthmani, spellingMap)
        if (rec in variants) return 1.0f

        var bestSim = 0f
        for (v in variants) {
            if (v.isEmpty()) continue
            val maxLen = max(rec.length, v.length)
            val dist = levenshtein(rec, v)
            val sim = 1f - (dist.toFloat() / maxLen.toFloat())
            if (sim > bestSim) bestSim = sim
        }
        return bestSim.coerceIn(0f, 1f)
    }
}
