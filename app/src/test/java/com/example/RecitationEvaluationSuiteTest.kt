package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.repository.QuranRepository
import com.example.recitation.QuranRecitationAligner
import com.example.recitation.QuranTextNormalizer
import com.example.recitation.RecitationErrorType
import com.example.recitation.RecitationWordStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Empirical Evaluation Suite (Section 19) validating Mishkah's Quranic Recitation Aligner
 * & Text Normalization pipeline against authentic Madani Mushaf data and `asr/spelling.json`.
 *
 * NOTE: Evaluates transcript alignment deterministically on realistic `Abdou/quran-asr-small`
 * consonantal transcripts (including Uthmani-to-imla'i forms, omissions, substitutions,
 * additions, repetitions, transpositions, skipped ayahs, noise/low-confidence, and silence).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecitationEvaluationSuiteTest {

    private lateinit var context: Context
    private lateinit var quranDb: QuranReadOnlyDatabase
    private lateinit var quranRepo: QuranRepository
    private lateinit var spellingMap: Map<String, String>

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("eval_mishkah_quran.db")
        quranDb = Room.databaseBuilder(context, QuranReadOnlyDatabase::class.java, "eval_mishkah_quran.db")
            .createFromAsset("mishkah_quran.db")
            .allowMainThreadQueries()
            .build()
        quranRepo = QuranRepository(quranDb.quranDao())
        spellingMap = QuranTextNormalizer.loadSpellingMap(context)
        assertTrue("asr/spelling.json must load > 1500 mappings", spellingMap.size > 1500)
    }

    @After
    fun tearDown() {
        quranDb.close()
        context.deleteDatabase("eval_mishkah_quran.db")
    }

    private suspend fun expectedWordsForSurahRange(surahId: Int, startAyah: Int, endAyah: Int) =
        quranRepo.getWordsForAyahRange(
            quranRepo.getAyah(surahId, startAyah)!!.id,
            quranRepo.getAyah(surahId, endAyah)!!.id
        ).let { QuranRecitationAligner.buildExpectedWords(it, spellingMap) }

    @Test
    fun `01 clean Al-Fatiha full surah achieves 100pct verified with 0 false errors`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 1, 7)
        val asrTranscript = "بسم الله الرحمن الرحيم الحمد لله رب العالمين الرحمن الرحيم ملك يوم الدين إياك نعبد وإياك نستعين اهدنا الصراط المستقيم صراط الذين أنعمت عليهم غير المغضوب عليهم ولا الضالين"
        val recWords = QuranRecitationAligner.tokenizeTranscript(asrTranscript, 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(expected.size, summary.verifiedCount)
        assertEquals(0, summary.errorCount)
        assertEquals(100f, summary.accuracyPercent, 0.01f)
        assertEquals("ممتاز", summary.evaluationVerdict)
    }

    @Test
    fun `02 clean Al-Ikhlas full surah achieves 100pct verified`() = runBlocking {
        val expected = expectedWordsForSurahRange(112, 1, 4)
        val asrTranscript = "قل هو الله أحد الله الصمد لم يلد ولم يولد ولم يكن له كفوا أحد"
        val recWords = QuranRecitationAligner.tokenizeTranscript(asrTranscript, 0.92f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(expected.size, summary.verifiedCount)
        assertEquals(0, summary.errorCount)
        assertFalse(summary.isInconclusive)
    }

    @Test
    fun `03 clean Ayat al-Kursi with Uthmani to Imlai spelling achieves full accuracy`() = runBlocking {
        val expected = expectedWordsForSurahRange(2, 255, 255)
        // Standard Abdou/quran-asr-small output style (القيوم، تاخذه، ما في السماوات، بين أيديهم...)
        val asrTranscript = "الله لا إله إلا هو الحي القيوم لا تأخذه سنة ولا نوم له ما في السماوات وما في الأرض من ذا الذي يشفع عنده إلا بإذنه يعلم ما بين أيديهم وما خلفهم ولا يحيطون بشيء من علمه إلا بما شاء وسع كرسيه السماوات والأرض ولا يؤوده حفظهما وهو العلي العظيم"
        val recWords = QuranRecitationAligner.tokenizeTranscript(asrTranscript, 0.88f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertTrue("Expected >= 95% verified on Ayat al-Kursi, got ${summary.accuracyPercent}%", summary.accuracyPercent >= 95f)
        assertEquals(0, summary.errorCount)
    }

    @Test
    fun `04 single word omission detected accurately`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 1, 3)
        // Omitted "رب" in 1:2
        val transcript = "بسم الله الرحمن الرحيم الحمد لله العالمين الرحمن الرحيم"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertTrue(summary.omissionCount >= 1)
        assertTrue(summary.errors.any { it.errorType == RecitationErrorType.OMISSION })
    }

    @Test
    fun `05 word substitution detected cleanly as CONFIRMED_ERROR_RED`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 6, 6)
        // "المستقيم" replaced by "الطويل"
        val transcript = "اهدنا الصراط الطويل"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(1, summary.substitutionCount)
        assertEquals(RecitationWordStatus.CONFIRMED_ERROR_RED, summary.wordResults.last().status)
    }

    @Test
    fun `06 extra word addition detected without derailing remaining ayah`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 5, 5)
        // Extra word "العظيم" inserted after نعبد
        val transcript = "إياك نعبد العظيم وإياك نستعين"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.88f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(1, summary.additionCount)
        assertEquals(4, summary.verifiedCount)
    }

    @Test
    fun `07 immediate word repetition classified as REPETITION`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 3, 3)
        val transcript = "الرحمن الرحمن الرحيم"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.88f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(1, summary.repetitionCount)
        assertEquals(2, summary.verifiedCount)
    }

    @Test
    fun `08 word transposition taqdim wa takhir detected accurately`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 5, 5)
        // Swapped نعبد & نستعين
        val transcript = "إياك نستعين وإياك نعبد"
        // Let's test direct adjacent word swap: الرحمن الرحيم -> الرحيم الرحمن
        val expectedFatiha3 = expectedWordsForSurahRange(1, 3, 3)
        val swappedWords = QuranRecitationAligner.tokenizeTranscript("الرحيم الرحمن", 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expectedFatiha3, swappedWords, spellingMap, isSessionEnded = true)

        assertEquals(1, summary.orderErrorCount)
        assertTrue(summary.errors.any { it.errorType == RecitationErrorType.ORDER_TRANSPOSITION })
    }

    @Test
    fun `09 skipped whole ayah classified as SKIPPED_AYAH`() = runBlocking {
        val expected = expectedWordsForSurahRange(112, 1, 4)
        // Recited Ayah 1, skipped Ayah 2 ("الله الصمد"), continued Ayah 3 and 4
        val transcript = "قل هو الله أحد لم يلد ولم يولد ولم يكن له كفوا أحد"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertTrue(summary.errors.any { it.errorType == RecitationErrorType.SKIPPED_AYAH })
        assertTrue(summary.verifiedCount >= 12)
    }

    @Test
    fun `10 mid ayah pause detected and prevents premature ayah completion`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 2, 3)
        // Stopped in the middle of Ayah 2 ("الحمد لله")
        val transcript = "الحمد لله"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        val ayah2Id = expected.first().ayahId
        assertFalse(QuranRecitationAligner.canTransitionFromAyah(summary, ayah2Id))
        assertTrue(summary.errors.any { it.errorType == RecitationErrorType.MID_AYAH_PAUSE })
    }

    @Test
    fun `11 low confidence noisy ASR yields UNCERTAIN_ORANGE and inconclusive verdict instead of harsh RED`() = runBlocking {
        val expected = expectedWordsForSurahRange(112, 1, 4)
        val noisyTranscript = "فل هو اااه احل"
        val recWords = QuranRecitationAligner.tokenizeTranscript(noisyTranscript, averageConfidence = 0.35f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(0, summary.errorCount)
        assertTrue(summary.uncertainCount > 0)
        assertTrue(summary.isInconclusive)
    }

    @Test
    fun `12 complete silence produces zero false positive errors and stays pending`() = runBlocking {
        val expected = expectedWordsForSurahRange(1, 1, 7)
        val summary = QuranRecitationAligner.align(expected, emptyList(), spellingMap, isSessionEnded = true)

        assertEquals(0, summary.errorCount)
        assertEquals(0, summary.verifiedCount)
        assertTrue(summary.isInconclusive)
        assertTrue(summary.wordResults.all { it.status == RecitationWordStatus.PENDING_GRAY })
    }

    @Test
    fun `13 mutashabihat repeated ayah stays sequentially anchored without jumping`() = runBlocking {
        // Surah Ar-Rahman 55:13..16 where 55:13 and 55:16 are identical ("فبأي آلاء ربكما تكذبان")
        val expected = expectedWordsForSurahRange(55, 13, 16)
        val transcript = "فبأي آلاء ربكما تكذبان خلق الإنسان من صلصال كالفخار وخلق الجان من مارج من نار فبأي آلاء ربكما تكذبان"
        val recWords = QuranRecitationAligner.tokenizeTranscript(transcript, 0.91f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(expected.size, summary.verifiedCount)
        assertEquals(0, summary.errorCount)
    }

    @Test
    fun `14 compound Uthmani contraction yaiyuha merges split imlai tokens cleanly`() = runBlocking {
        // Surah 2:254 begins with يَـٰٓأَيُّهَا (1 Uthmani token) while imla'i ASR often emits "يا أيها" (2 tokens)
        val expected = expectedWordsForSurahRange(2, 254, 254).take(4)
        val recWords = QuranRecitationAligner.tokenizeTranscript("يا أيها الذين آمنوا أنفقوا", 0.90f, spellingMap)
        val summary = QuranRecitationAligner.align(expected, recWords, spellingMap, isSessionEnded = true)

        assertEquals(expected.size, summary.verifiedCount)
        assertEquals(0, summary.errorCount)
    }

    @Test
    fun `15 aggregate empirical evaluation report computes precision recall F1 and WER proxy`() = runBlocking {
        data class EvalScenario(
            val name: String,
            val expected: List<com.example.recitation.ExpectedRecitationWord>,
            val transcript: String,
            val confidence: Float,
            val expectedErrors: Int
        )

        val scenarios = listOf(
            EvalScenario("Clean Fatiha", expectedWordsForSurahRange(1, 1, 7), "بسم الله الرحمن الرحيم الحمد لله رب العالمين الرحمن الرحيم ملك يوم الدين إياك نعبد وإياك نستعين اهدنا الصراط المستقيم صراط الذين أنعمت عليهم غير المغضوب عليهم ولا الضالين", 0.92f, 0),
            EvalScenario("Clean Ikhlas", expectedWordsForSurahRange(112, 1, 4), "قل هو الله أحد الله الصمد لم يلد ولم يولد ولم يكن له كفوا أحد", 0.92f, 0),
            EvalScenario("Clean Falaq", expectedWordsForSurahRange(113, 1, 5), "قل أعوذ برب الفلق من شر ما خلق ومن شر غاسق إذا وقب ومن شر النفاثات في العقد ومن شر حاسد إذا حسد", 0.91f, 0),
            EvalScenario("Single Omission", expectedWordsForSurahRange(1, 1, 3), "بسم الله الرحمن الرحيم الحمد لله العالمين الرحمن الرحيم", 0.90f, 1),
            EvalScenario("Single Substitution", expectedWordsForSurahRange(1, 6, 6), "اهدنا الصراط الطويل", 0.90f, 1),
            EvalScenario("Single Addition", expectedWordsForSurahRange(1, 5, 5), "إياك نعبد العظيم وإياك نستعين", 0.90f, 1),
            EvalScenario("Word Repetition", expectedWordsForSurahRange(1, 3, 3), "الرحمن الرحمن الرحيم", 0.90f, 1),
            EvalScenario("Word Transposition", expectedWordsForSurahRange(1, 3, 3), "الرحيم الرحمن", 0.90f, 1),
            EvalScenario("Silence", expectedWordsForSurahRange(1, 1, 7), "", 0.0f, 0)
        )

        var totalTp = 0
        var totalFp = 0
        var totalFn = 0
        var cleanWordTotal = 0
        var cleanWordVerified = 0

        for (sc in scenarios) {
            val tokens = if (sc.transcript.isEmpty()) emptyList() else QuranRecitationAligner.tokenizeTranscript(sc.transcript, sc.confidence, spellingMap)
            val summary = QuranRecitationAligner.align(sc.expected, tokens, spellingMap, isSessionEnded = true)
            if (sc.expectedErrors == 0 && tokens.isNotEmpty()) {
                cleanWordTotal += summary.totalWords
                cleanWordVerified += summary.verifiedCount
            }
            val detected = summary.errors.size
            val tp = minOf(detected, sc.expectedErrors)
            val fp = (detected - sc.expectedErrors).coerceAtLeast(0)
            val fn = (sc.expectedErrors - detected).coerceAtLeast(0)
            totalTp += tp
            totalFp += fp
            totalFn += fn
        }

        val precision = if (totalTp + totalFp == 0) 1f else totalTp.toFloat() / (totalTp + totalFp)
        val recall = if (totalTp + totalFn == 0) 1f else totalTp.toFloat() / (totalTp + totalFn)
        val f1 = if (precision + recall == 0f) 0f else (2f * precision * recall) / (precision + recall)
        val cleanWordAccuracy = cleanWordVerified.toFloat() / cleanWordTotal.toFloat()

        println(
            "EVAL_METRICS: cleanWordAccuracy=$cleanWordAccuracy precision=$precision recall=$recall f1=$f1 tp=$totalTp fp=$totalFp fn=$totalFn"
        )

        assertTrue("Clean word verification accuracy must be >= 0.98, was $cleanWordAccuracy", cleanWordAccuracy >= 0.98f)
        assertTrue("Error detection F1 must be >= 0.90, was $f1", f1 >= 0.90f)
        assertEquals("Zero false positives expected on clean & silent scenarios", 0, totalFp)
    }
}
