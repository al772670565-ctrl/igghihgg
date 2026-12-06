package com.example.recitation

import com.example.domain.model.MushafWord

enum class RecitationWordStatus {
    PENDING_GRAY,
    VERIFIED_GREEN,
    CONFIRMED_ERROR_RED,
    UNCERTAIN_ORANGE
}

enum class RecitationErrorType(val labelArabic: String) {
    OMISSION("حذف كلمة"),
    SUBSTITUTION("تبديل كلمة"),
    ADDITION("زيادة كلمة"),
    REPETITION("تكرار كلمة"),
    ORDER_TRANSPOSITION("تقديم وتأخير"),
    SKIPPED_AYAH("تخطي آية"),
    MID_AYAH_PAUSE("توقف في منتصف الآية")
}

data class ExpectedRecitationWord(
    val globalIndex: Int,
    val ayahId: Int,
    val ayahNumber: Int,
    val positionInAyah: Int,
    val displayTextUthmani: String,
    val normalizedVariants: Set<String>
)

data class RecognizedAsrWord(
    val text: String,
    val confidence: Float,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L
)

data class RecitationErrorRecord(
    val ayahId: Int,
    val ayahNumber: Int,
    val wordPositionInAyah: Int,
    val expectedWord: String,
    val recognizedWord: String,
    val errorType: RecitationErrorType,
    val confidence: Float
)

data class WordAlignmentResult(
    val expectedWord: ExpectedRecitationWord,
    val status: RecitationWordStatus,
    val matchedRecognizedText: String? = null,
    val errorType: RecitationErrorType? = null,
    val similarity: Float = 0f,
    val confidence: Float = 0f
)

data class AyahProgressInfo(
    val ayahId: Int,
    val ayahNumber: Int,
    val totalWords: Int,
    val verifiedWords: Int,
    val errorWords: Int,
    val uncertainWords: Int,
    val isCompleted: Boolean
)

data class RecitationAlignmentSummary(
    val wordResults: List<WordAlignmentResult>,
    val wordStatusByKey: Map<Pair<Int, Int>, RecitationWordStatus>,
    val errors: List<RecitationErrorRecord>,
    val ayahProgress: List<AyahProgressInfo>,
    val activeAyahId: Int?,
    val matchedCursorIndex: Int,
    val totalWords: Int,
    val verifiedCount: Int,
    val errorCount: Int,
    val uncertainCount: Int,
    val omissionCount: Int,
    val substitutionCount: Int,
    val additionCount: Int,
    val repetitionCount: Int,
    val orderErrorCount: Int,
    val pauseCount: Int,
    val accuracyPercent: Float,
    val evaluationVerdict: String,
    val isInconclusive: Boolean,
    val recommendations: List<String>
)

/**
 * Context-aware Quranic recitation aligner handling:
 * - Omissions, substitutions, additions, repetitions, transpositions (taqdim/ta'khir)
 * - Skipped ayahs & mid-ayah pauses
 * - Multi-word Uthmani vs Imla'i contractions (e.g. يأيها -> يا أيها)
 * - Mutashabihat disambiguation via sequential anchor weighting
 * - Honest separation of low-confidence/noisy speech (ORANGE) vs confirmed mistakes (RED)
 */
object QuranRecitationAligner {

    private const val EXACT_THRESHOLD = 0.84f
    private const val FUZZY_GREEN_THRESHOLD = 0.72f
    private const val UNCERTAIN_SIM_FLOOR = 0.45f
    private const val LOW_ASR_CONFIDENCE = 0.48f

    fun buildExpectedWords(
        mushafWords: List<MushafWord>,
        spellingMap: Map<String, String> = emptyMap()
    ): List<ExpectedRecitationWord> {
        return mushafWords
            .filter { !it.isEndMarker && it.textUthmani.isNotBlank() }
            .sortedWith(compareBy<MushafWord> { it.ayahId }.thenBy { it.positionInAyah })
            .mapIndexed { idx, w ->
                ExpectedRecitationWord(
                    globalIndex = idx,
                    ayahId = w.ayahId,
                    ayahNumber = w.ayahNumber,
                    positionInAyah = w.positionInAyah,
                    displayTextUthmani = w.textUthmani,
                    normalizedVariants = QuranTextNormalizer.expectedVariants(w.textUthmani, spellingMap)
                )
            }
    }

    fun tokenizeTranscript(
        transcript: String,
        averageConfidence: Float = 0.85f,
        spellingMap: Map<String, String> = emptyMap()
    ): List<RecognizedAsrWord> {
        return transcript
            .trim()
            .split(Regex("\\s+"))
            .map { QuranTextNormalizer.normalizeForAsr(it, spellingMap) }
            .filter { it.isNotBlank() }
            .map { RecognizedAsrWord(text = it, confidence = averageConfidence) }
    }

    fun align(
        expectedWords: List<ExpectedRecitationWord>,
        recognizedWords: List<RecognizedAsrWord>,
        spellingMap: Map<String, String> = emptyMap(),
        isSessionEnded: Boolean = false,
        pauseCount: Int = 0
    ): RecitationAlignmentSummary {
        if (expectedWords.isEmpty()) {
            return RecitationAlignmentSummary(
                wordResults = emptyList(),
                wordStatusByKey = emptyMap(),
                errors = emptyList(),
                ayahProgress = emptyList(),
                activeAyahId = null,
                matchedCursorIndex = 0,
                totalWords = 0,
                verifiedCount = 0,
                errorCount = 0,
                uncertainCount = 0,
                omissionCount = 0,
                substitutionCount = 0,
                additionCount = 0,
                repetitionCount = 0,
                orderErrorCount = 0,
                pauseCount = pauseCount,
                accuracyPercent = 0f,
                evaluationVerdict = "لا توجد كلمات متوقعة",
                isInconclusive = true,
                recommendations = emptyList()
            )
        }

        // Handle silence / empty transcript honestly: do NOT mark words red!
        if (recognizedWords.isEmpty()) {
            val results = expectedWords.map {
                WordAlignmentResult(expectedWord = it, status = RecitationWordStatus.PENDING_GRAY)
            }
            return buildSummary(
                expectedWords = expectedWords,
                wordResults = results,
                extraErrors = emptyList(),
                matchedCursor = 0,
                pauseCount = pauseCount,
                isSessionEnded = isSessionEnded
            )
        }

        val results = expectedWords.map {
            WordAlignmentResult(expectedWord = it, status = RecitationWordStatus.PENDING_GRAY)
        }.toMutableList()
        val errors = mutableListOf<RecitationErrorRecord>()

        var expIdx = 0
        var recIdx = 0
        val ayahIdsOrdered = expectedWords.map { it.ayahId }.distinct()

        while (recIdx < recognizedWords.size && expIdx < expectedWords.size) {
            val recWord = recognizedWords[recIdx]
            val expWord = expectedWords[expIdx]

            // 1. Check merged compound split e.g. يايها -> يا ايها (two consecutive ASR words match 1 expected word)
            if (recIdx + 1 < recognizedWords.size) {
                val mergedTwo = recognizedWords[recIdx].text + recognizedWords[recIdx + 1].text
                val mergedSim = QuranTextNormalizer.wordSimilarity(mergedTwo, expWord.displayTextUthmani, spellingMap)
                if (mergedSim >= EXACT_THRESHOLD &&
                    QuranTextNormalizer.wordSimilarity(recognizedWords[recIdx].text, expWord.displayTextUthmani, spellingMap) < EXACT_THRESHOLD
                ) {
                    val avgConf = (recognizedWords[recIdx].confidence + recognizedWords[recIdx + 1].confidence) / 2f
                    val status = if (avgConf < LOW_ASR_CONFIDENCE) RecitationWordStatus.UNCERTAIN_ORANGE else RecitationWordStatus.VERIFIED_GREEN
                    results[expIdx] = WordAlignmentResult(expWord, status, mergedTwo, null, mergedSim, avgConf)
                    expIdx++
                    recIdx += 2
                    continue
                }
            }

            val simCurrent = QuranTextNormalizer.wordSimilarity(recWord.text, expWord.displayTextUthmani, spellingMap)

            // 2. Direct match on current expected word
            if (simCurrent >= FUZZY_GREEN_THRESHOLD) {
                val status = if (recWord.confidence < LOW_ASR_CONFIDENCE || simCurrent < EXACT_THRESHOLD - 0.08f) {
                    if (recWord.confidence < LOW_ASR_CONFIDENCE) RecitationWordStatus.UNCERTAIN_ORANGE else RecitationWordStatus.VERIFIED_GREEN
                } else {
                    RecitationWordStatus.VERIFIED_GREEN
                }
                results[expIdx] = WordAlignmentResult(
                    expectedWord = expWord,
                    status = status,
                    matchedRecognizedText = recWord.text,
                    errorType = null,
                    similarity = simCurrent,
                    confidence = recWord.confidence
                )
                expIdx++
                recIdx++
                continue
            }

            // 3. Check immediate repetition of previous verified word (e.g. reciter repeated "الرحمن الرحمن")
            if (expIdx > 0 && recIdx > 0) {
                val prevExp = expectedWords[expIdx - 1]
                val simPrev = QuranTextNormalizer.wordSimilarity(recWord.text, prevExp.displayTextUthmani, spellingMap)
                if (simPrev >= EXACT_THRESHOLD) {
                    errors.add(
                        RecitationErrorRecord(
                            ayahId = prevExp.ayahId,
                            ayahNumber = prevExp.ayahNumber,
                            wordPositionInAyah = prevExp.positionInAyah,
                            expectedWord = prevExp.displayTextUthmani,
                            recognizedWord = recWord.text,
                            errorType = RecitationErrorType.REPETITION,
                            confidence = recWord.confidence
                        )
                    )
                    recIdx++
                    continue
                }
            }

            // 4. Check transposition (taqdim/ta'khir): (rec_k matches exp_{j+1}) AND (rec_{k+1} matches exp_j)
            if (expIdx + 1 < expectedWords.size && recIdx + 1 < recognizedWords.size) {
                val nextExp = expectedWords[expIdx + 1]
                val nextRec = recognizedWords[recIdx + 1]
                val simRecCurrToExpNext = QuranTextNormalizer.wordSimilarity(recWord.text, nextExp.displayTextUthmani, spellingMap)
                val simRecNextToExpCurr = QuranTextNormalizer.wordSimilarity(nextRec.text, expWord.displayTextUthmani, spellingMap)
                if (simRecCurrToExpNext >= FUZZY_GREEN_THRESHOLD && simRecNextToExpCurr >= FUZZY_GREEN_THRESHOLD) {
                    results[expIdx] = WordAlignmentResult(
                        expectedWord = expWord,
                        status = RecitationWordStatus.CONFIRMED_ERROR_RED,
                        matchedRecognizedText = nextRec.text,
                        errorType = RecitationErrorType.ORDER_TRANSPOSITION,
                        similarity = simRecNextToExpCurr,
                        confidence = nextRec.confidence
                    )
                    results[expIdx + 1] = WordAlignmentResult(
                        expectedWord = nextExp,
                        status = RecitationWordStatus.CONFIRMED_ERROR_RED,
                        matchedRecognizedText = recWord.text,
                        errorType = RecitationErrorType.ORDER_TRANSPOSITION,
                        similarity = simRecCurrToExpNext,
                        confidence = recWord.confidence
                    )
                    errors.add(
                        RecitationErrorRecord(
                            ayahId = expWord.ayahId,
                            ayahNumber = expWord.ayahNumber,
                            wordPositionInAyah = expWord.positionInAyah,
                            expectedWord = "${expWord.displayTextUthmani} ${nextExp.displayTextUthmani}",
                            recognizedWord = "${recWord.text} ${nextRec.text}",
                            errorType = RecitationErrorType.ORDER_TRANSPOSITION,
                            confidence = minOf(recWord.confidence, nextRec.confidence)
                        )
                    )
                    expIdx += 2
                    recIdx += 2
                    continue
                }
            }

            // 5. Lookahead in expected words (detect Omission or Skipped Ayah)
            // Sequential anchor preference: search modest window ahead (up to 14 words or next ayah)
            val lookaheadLimit = minOf(expectedWords.size - 1, expIdx + 14)
            var matchedLookaheadExp = -1
            for (cand in (expIdx + 1)..lookaheadLimit) {
                val candSim = QuranTextNormalizer.wordSimilarity(recWord.text, expectedWords[cand].displayTextUthmani, spellingMap)
                if (candSim >= EXACT_THRESHOLD) {
                    // Mutashabihat protection: verify next word also aligns or distance <= 3 words
                    val dist = cand - expIdx
                    val confirmsSequence = if (dist <= 2) {
                        true
                    } else if (recIdx + 1 < recognizedWords.size && cand + 1 < expectedWords.size) {
                        val nextPairSim = QuranTextNormalizer.wordSimilarity(
                            recognizedWords[recIdx + 1].text,
                            expectedWords[cand + 1].displayTextUthmani,
                            spellingMap
                        )
                        nextPairSim >= FUZZY_GREEN_THRESHOLD
                    } else {
                        false
                    }
                    if (confirmsSequence) {
                        matchedLookaheadExp = cand
                        break
                    }
                }
            }

            // Also check if recWord was an extra inserted word (Addition): rec_{k+1} matches exp_j
            val nextRecMatchesCurrentExp = if (recIdx + 1 < recognizedWords.size) {
                QuranTextNormalizer.wordSimilarity(recognizedWords[recIdx + 1].text, expWord.displayTextUthmani, spellingMap) >= EXACT_THRESHOLD
            } else {
                false
            }

            if (nextRecMatchesCurrentExp && (matchedLookaheadExp == -1 || matchedLookaheadExp - expIdx > 1)) {
                errors.add(
                    RecitationErrorRecord(
                        ayahId = expWord.ayahId,
                        ayahNumber = expWord.ayahNumber,
                        wordPositionInAyah = expWord.positionInAyah,
                        expectedWord = expWord.displayTextUthmani,
                        recognizedWord = recWord.text,
                        errorType = RecitationErrorType.ADDITION,
                        confidence = recWord.confidence
                    )
                )
                recIdx++
                continue
            }

            if (matchedLookaheadExp != -1) {
                // Check if entire ayah(s) between expIdx and matchedLookaheadExp were skipped
                val jumpedAyahs = expectedWords.subList(expIdx, matchedLookaheadExp).map { it.ayahId }.distinct()
                val isSkippedWholeAyah = jumpedAyahs.size >= 2 ||
                    (jumpedAyahs.first() != expectedWords[matchedLookaheadExp].ayahId &&
                        results.none { it.expectedWord.ayahId == jumpedAyahs.first() && it.status == RecitationWordStatus.VERIFIED_GREEN })

                for (skippedIdx in expIdx until matchedLookaheadExp) {
                    val skippedWord = expectedWords[skippedIdx]
                    val type = if (isSkippedWholeAyah) RecitationErrorType.SKIPPED_AYAH else RecitationErrorType.OMISSION
                    results[skippedIdx] = WordAlignmentResult(
                        expectedWord = skippedWord,
                        status = RecitationWordStatus.CONFIRMED_ERROR_RED,
                        matchedRecognizedText = null,
                        errorType = type,
                        similarity = 0f,
                        confidence = recWord.confidence
                    )
                    errors.add(
                        RecitationErrorRecord(
                            ayahId = skippedWord.ayahId,
                            ayahNumber = skippedWord.ayahNumber,
                            wordPositionInAyah = skippedWord.positionInAyah,
                            expectedWord = skippedWord.displayTextUthmani,
                            recognizedWord = "",
                            errorType = type,
                            confidence = recWord.confidence
                        )
                    )
                }
                expIdx = matchedLookaheadExp
                continue
            }

            // 6. Neither omission nor addition — classify as Substitution (RED) if confident, or Uncertain (ORANGE) if low confidence / partial phonetic match
            val isUncertain = recWord.confidence < LOW_ASR_CONFIDENCE || simCurrent >= UNCERTAIN_SIM_FLOOR
            val status = if (isUncertain) RecitationWordStatus.UNCERTAIN_ORANGE else RecitationWordStatus.CONFIRMED_ERROR_RED
            val errType = if (isUncertain) null else RecitationErrorType.SUBSTITUTION
            results[expIdx] = WordAlignmentResult(
                expectedWord = expWord,
                status = status,
                matchedRecognizedText = recWord.text,
                errorType = errType,
                similarity = simCurrent,
                confidence = recWord.confidence
            )
            if (errType != null) {
                errors.add(
                    RecitationErrorRecord(
                        ayahId = expWord.ayahId,
                        ayahNumber = expWord.ayahNumber,
                        wordPositionInAyah = expWord.positionInAyah,
                        expectedWord = expWord.displayTextUthmani,
                        recognizedWord = recWord.text,
                        errorType = errType,
                        confidence = recWord.confidence
                    )
                )
            }
            expIdx++
            recIdx++
        }

        // Trailing extra recognized words after expected range ended
        while (recIdx < recognizedWords.size && expectedWords.isNotEmpty()) {
            val extraRec = recognizedWords[recIdx]
            val lastExp = expectedWords.last()
            errors.add(
                RecitationErrorRecord(
                    ayahId = lastExp.ayahId,
                    ayahNumber = lastExp.ayahNumber,
                    wordPositionInAyah = lastExp.positionInAyah,
                    expectedWord = "",
                    recognizedWord = extraRec.text,
                    errorType = RecitationErrorType.ADDITION,
                    confidence = extraRec.confidence
                )
            )
            recIdx++
        }

        // If session ended while active ayah was started but unfinished (Mid-ayah pause)
        if (isSessionEnded && expIdx < expectedWords.size && expIdx > 0) {
            val stoppedWord = expectedWords[expIdx]
            val ayahStarted = results.any {
                it.expectedWord.ayahId == stoppedWord.ayahId && it.status != RecitationWordStatus.PENDING_GRAY
            }
            if (ayahStarted) {
                errors.add(
                    RecitationErrorRecord(
                        ayahId = stoppedWord.ayahId,
                        ayahNumber = stoppedWord.ayahNumber,
                        wordPositionInAyah = stoppedWord.positionInAyah,
                        expectedWord = stoppedWord.displayTextUthmani,
                        recognizedWord = "",
                        errorType = RecitationErrorType.MID_AYAH_PAUSE,
                        confidence = 1f
                    )
                )
            }
        }

        return buildSummary(
            expectedWords = expectedWords,
            wordResults = results,
            extraErrors = errors,
            matchedCursor = expIdx,
            pauseCount = pauseCount,
            isSessionEnded = isSessionEnded
        )
    }

    /**
     * Checks whether the current active ayah is genuinely completed before allowing ayah transition.
     * Prevents premature ayah switching during brief breathing pauses.
     */
    fun canTransitionFromAyah(summary: RecitationAlignmentSummary, currentAyahId: Int): Boolean {
        val progress = summary.ayahProgress.firstOrNull { it.ayahId == currentAyahId } ?: return false
        return progress.isCompleted
    }

    private fun buildSummary(
        expectedWords: List<ExpectedRecitationWord>,
        wordResults: List<WordAlignmentResult>,
        extraErrors: List<RecitationErrorRecord>,
        matchedCursor: Int,
        pauseCount: Int,
        isSessionEnded: Boolean
    ): RecitationAlignmentSummary {
        val statusMap = HashMap<Pair<Int, Int>, RecitationWordStatus>(wordResults.size)
        for (wr in wordResults) {
            statusMap[wr.expectedWord.ayahId to wr.expectedWord.positionInAyah] = wr.status
        }

        val ayahGroups = wordResults.groupBy { it.expectedWord.ayahId }
        val ayahProgress = ayahGroups.entries.map { (ayahId, list) ->
            val verified = list.count { it.status == RecitationWordStatus.VERIFIED_GREEN }
            val err = list.count { it.status == RecitationWordStatus.CONFIRMED_ERROR_RED }
            val unc = list.count { it.status == RecitationWordStatus.UNCERTAIN_ORANGE }
            val pending = list.count { it.status == RecitationWordStatus.PENDING_GRAY }
            val lastWordHandled = list.lastOrNull()?.status != RecitationWordStatus.PENDING_GRAY
            val completed = pending == 0 || (lastWordHandled && (verified + err + unc) >= (list.size * 0.7f))
            AyahProgressInfo(
                ayahId = ayahId,
                ayahNumber = list.first().expectedWord.ayahNumber,
                totalWords = list.size,
                verifiedWords = verified,
                errorWords = err,
                uncertainWords = unc,
                isCompleted = completed
            )
        }

        val activeAyahId = ayahProgress.firstOrNull { !it.isCompleted }?.ayahId
            ?: ayahProgress.lastOrNull()?.ayahId

        val verifiedCount = wordResults.count { it.status == RecitationWordStatus.VERIFIED_GREEN }
        val errorWordCount = wordResults.count { it.status == RecitationWordStatus.CONFIRMED_ERROR_RED }
        val uncertainCount = wordResults.count { it.status == RecitationWordStatus.UNCERTAIN_ORANGE }
        val addressedWords = verifiedCount + errorWordCount + uncertainCount

        val omissionCount = extraErrors.count { it.errorType == RecitationErrorType.OMISSION || it.errorType == RecitationErrorType.SKIPPED_AYAH }
        val substitutionCount = extraErrors.count { it.errorType == RecitationErrorType.SUBSTITUTION }
        val additionCount = extraErrors.count { it.errorType == RecitationErrorType.ADDITION }
        val repetitionCount = extraErrors.count { it.errorType == RecitationErrorType.REPETITION }
        val orderErrorCount = extraErrors.count { it.errorType == RecitationErrorType.ORDER_TRANSPOSITION }
        val totalPauseCount = pauseCount + extraErrors.count { it.errorType == RecitationErrorType.MID_AYAH_PAUSE }

        // Honest evaluation: never report misleading 100% if insufficient words or mostly uncertain
        val denominator = maxOf(addressedWords, 1)
        val accuracy = if (addressedWords == 0) 0f else ((verifiedCount.toFloat() / denominator.toFloat()) * 100f).coerceIn(0f, 100f)

        val isInconclusive = addressedWords == 0 ||
            (isSessionEnded && addressedWords < maxOf(1, (expectedWords.size * 0.25f).toInt())) ||
            (uncertainCount > verifiedCount && addressedWords > 0)

        val verdict = when {
            isInconclusive -> "غير حاسم — أعد التسميع بصوت أوضح"
            accuracy >= 95f && extraErrors.isEmpty() -> "ممتاز"
            accuracy >= 85f -> "جيد جدًا"
            accuracy >= 65f -> "يحتاج مراجعة"
            else -> "أعد التسميع"
        }

        val recs = buildList {
            if (isInconclusive) {
                add("لم تُلتقط كلمات كافية أو كانت جودة الصوت غير واضحة؛ يُنصح بالتسميع في مكان هادئ وبوضوح.")
            }
            if (omissionCount > 0) {
                add("ركّز على ربط الكلمات المتجاورة لتفادي الحذف ($omissionCount مواضع).")
            }
            if (substitutionCount > 0) {
                add("استمع لتلاوة القارئ في الكلمات المشتبهة أو المبدّلة ($substitutionCount مواضع) ثم أعد المحاولة.")
            }
            if (orderErrorCount > 0) {
                add("انتبه لترتيب الكلمات في الآية ($orderErrorCount مواضع تقديم وتأخير).")
            }
            if (extraErrors.any { it.errorType == RecitationErrorType.SKIPPED_AYAH }) {
                add("تم رصد تخطي آية كاملة؛ راجع الربط بين نهايات الآيات وبدايات الآيات التالية.")
            }
            if (totalPauseCount > 0) {
                add("توقفت في منتصف آية ($totalPauseCount مرة)؛ كرر مقطع الآية ٥ مرات لتثبيت الاسترسال.")
            }
            if (isEmpty()) {
                add("أداء متقن، استمر في المراجعة الدورية لتثبيت الحفظ.")
            }
        }

        return RecitationAlignmentSummary(
            wordResults = wordResults,
            wordStatusByKey = statusMap,
            errors = extraErrors,
            ayahProgress = ayahProgress,
            activeAyahId = activeAyahId,
            matchedCursorIndex = matchedCursor,
            totalWords = expectedWords.size,
            verifiedCount = verifiedCount,
            errorCount = extraErrors.size.coerceAtLeast(errorWordCount),
            uncertainCount = uncertainCount,
            omissionCount = omissionCount,
            substitutionCount = substitutionCount,
            additionCount = additionCount,
            repetitionCount = repetitionCount,
            orderErrorCount = orderErrorCount,
            pauseCount = totalPauseCount,
            accuracyPercent = accuracy,
            evaluationVerdict = verdict,
            isInconclusive = isInconclusive,
            recommendations = recs
        )
    }
}
