package com.example.recitation

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineZipformerCtcModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AsrRecognitionOutput(
    val text: String,
    val words: List<RecognizedAsrWord>,
    val inferenceTimeMs: Long
)

sealed interface AsrEngineState {
    data object Uninitialized : AsrEngineState
    data object Ready : AsrEngineState
    data class Unavailable(val reasonArabic: String) : AsrEngineState
}

/**
 * Wrapper around Sherpa-ONNX `OfflineRecognizer` configured for `Abdou/quran-asr-small`
 * (Zipformer-CTC int8 ONNX, 16kHz mono float PCM, 80-dim fbank, greedy search).
 * Runs all JNI calls off the main thread on `Dispatchers.Default`.
 */
class SherpaQuranAsrEngine(private val context: Context) {

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    @Volatile
    private var loadedModelPath: String? = null

    private val tokensFile: File by lazy {
        File(context.filesDir, "models/quran-asr-small/tokens.txt")
    }

    suspend fun ensureAssetsExtracted(): File = withContext(Dispatchers.IO) {
        val modelDir = tokensFile.parentFile!!
        if (!modelDir.exists()) modelDir.mkdirs()
        if (!tokensFile.exists() || tokensFile.length() == 0L) {
            context.assets.open("asr/tokens.txt").use { input ->
                tokensFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        tokensFile
    }

    suspend fun initialize(modelFile: File): AsrEngineState = withContext(Dispatchers.Default) {
        if (!modelFile.exists() || modelFile.length() < 1_000_000L) {
            return@withContext AsrEngineState.Unavailable("ملف النموذج الصوتي غير مكتمل أو غير موجود محليًا.")
        }
        if (recognizer != null && loadedModelPath == modelFile.absolutePath) {
            return@withContext AsrEngineState.Ready
        }
        return@withContext try {
            ensureAssetsExtracted()
            recognizer?.release()
            recognizer = null

            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = 16000,
                    featureDim = 80,
                    dither = 0f
                ),
                modelConfig = OfflineModelConfig(
                    zipformerCtc = OfflineZipformerCtcModelConfig(model = modelFile.absolutePath),
                    tokens = tokensFile.absolutePath,
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                decodingMethod = "greedy_search"
            )
            recognizer = OfflineRecognizer(assetManager = null, config = config)
            loadedModelPath = modelFile.absolutePath
            AsrEngineState.Ready
        } catch (t: Throwable) {
            AsrEngineState.Unavailable("تعذر تهيئة محرك Sherpa-ONNX على هذا الجهاز: ${t.message ?: "خطأ غير معروف"}")
        }
    }

    /**
     * Self-test verifying the model loads and executes inference on a short 0.5s buffer without crashing.
     */
    suspend fun runSelfTest(modelFile: File): Boolean = withContext(Dispatchers.Default) {
        val initResult = initialize(modelFile)
        if (initResult !is AsrEngineState.Ready) return@withContext false
        val rec = recognizer ?: return@withContext false
        return@withContext try {
            val stream = rec.createStream()
            try {
                val silentSamples = FloatArray(8000) { 0f }
                stream.acceptWaveform(silentSamples, 16000)
                rec.decode(stream)
                rec.getResult(stream)
            } finally {
                stream.release()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Recognizes speech from 16kHz normalized float PCM samples [-1f, 1f] on a background thread.
     */
    suspend fun recognizeSamples(
        samples: FloatArray,
        sampleRate: Int = 16000,
        spellingMap: Map<String, String> = emptyMap(),
        estimatedConfidence: Float = 0.85f
    ): AsrRecognitionOutput = withContext(Dispatchers.Default) {
        val rec = recognizer ?: return@withContext AsrRecognitionOutput("", emptyList(), 0L)
        if (samples.isEmpty()) return@withContext AsrRecognitionOutput("", emptyList(), 0L)

        val startMs = System.currentTimeMillis()
        val stream = rec.createStream()
        val result = try {
            stream.acceptWaveform(samples, sampleRate)
            rec.decode(stream)
            rec.getResult(stream)
        } finally {
            stream.release()
        }
        val elapsed = System.currentTimeMillis() - startMs

        val rawText = result.text.trim()
        val words = if (rawText.isEmpty()) {
            emptyList()
        } else {
            val timestamps = result.timestamps
            val tokens = result.tokens
            // Estimate confidence cleanly from token density vs audio duration
            val durationSec = samples.size / sampleRate.toFloat()
            val wordsRaw = rawText.split(Regex("\\s+")).filter { it.isNotBlank() }
            val densityFactor = if (durationSec > 0.3f && wordsRaw.isNotEmpty()) {
                val wordsPerSec = wordsRaw.size / durationSec
                if (wordsPerSec in 0.4f..6.5f) 1.0f else 0.72f
            } else 0.8f
            val finalConf = (estimatedConfidence * densityFactor).coerceIn(0.25f, 0.98f)

            wordsRaw.mapIndexed { idx, w ->
                val approxStart = if (timestamps.isNotEmpty()) {
                    val tIdx = (idx * tokens.size / wordsRaw.size.coerceAtLeast(1)).coerceIn(0, timestamps.lastIndex)
                    (timestamps[tIdx] * 1000f).toLong()
                } else 0L
                RecognizedAsrWord(
                    text = QuranTextNormalizer.normalizeForAsr(w, spellingMap),
                    confidence = finalConf,
                    startTimeMs = approxStart,
                    endTimeMs = approxStart + 350L
                )
            }
        }
        AsrRecognitionOutput(text = rawText, words = words, inferenceTimeMs = elapsed)
    }

    fun release() {
        recognizer?.release()
        recognizer = null
        loadedModelPath = null
    }
}
