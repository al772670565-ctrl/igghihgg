package com.example.ui.recitation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.user.RecitationModelEntity
import com.example.data.preferences.UserPreferences
import com.example.domain.model.Ayah
import com.example.domain.model.RepeatConfig
import com.example.domain.model.Surah
import com.example.recitation.AsrEngineState
import com.example.recitation.ExpectedRecitationWord
import com.example.recitation.QuranRecitationAligner
import com.example.recitation.QuranTextNormalizer
import com.example.recitation.RecitationAlignmentSummary
import com.example.recitation.RecitationErrorRecord
import com.example.recitation.RecitationWordStatus
import com.example.recitation.RecognizedAsrWord
import com.example.recitation.TajweedCapabilityState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RecitationPhase {
    SETUP,
    LISTENING,
    PAUSED,
    REPORT
}

data class RecitationUiState(
    val phase: RecitationPhase = RecitationPhase.SETUP,
    val selectedSurah: Surah? = null,
    val surahAyahs: List<Ayah> = emptyList(),
    val startAyahNumber: Int = 1,
    val endAyahNumber: Int = 7,
    val hideTextMode: Boolean = false,
    val expectedWords: List<ExpectedRecitationWord> = emptyList(),
    val alignmentSummary: RecitationAlignmentSummary? = null,
    val activeAyahId: Int? = null,
    val currentSpeechEnergy: Float = 0f,
    val isSpeechActiveNow: Boolean = false,
    val silenceElapsedMs: Long = 0L,
    val silencePauseWarning: String? = null,
    val latestError: RecitationErrorRecord? = null,
    val lastRawTranscript: String = "",
    val asrEngineState: AsrEngineState = AsrEngineState.Uninitialized,
    val statusMessage: String? = null,
    val sessionDurationMs: Long = 0L,
    val tajweedCapability: TajweedCapabilityState = TajweedCapabilityState.Unavailable()
)

class RecitationViewModel(
    private val container: AppContainer
) : ViewModel() {

    val allSurahs: StateFlow<List<Surah>> = container.quranRepository.observeAllSurahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modelStates: StateFlow<List<RecitationModelEntity>> = container.userDatabase.downloadMetadataDao()
        .observeRecitationModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = container.userPreferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _uiState = MutableStateFlow(
        RecitationUiState(tajweedCapability = container.tajweedAnalyzer.capabilityState)
    )
    val uiState: StateFlow<RecitationUiState> = _uiState.asStateFlow()

    private val spellingMap: Map<String, String> by lazy {
        QuranTextNormalizer.loadSpellingMap(container.appContext)
    }

    private var captureJob: Job? = null
    private var recognizedWordsAccumulator = mutableListOf<RecognizedAsrWord>()
    private var sessionStartTimeMs: Long = 0L
    private var pauseCount: Int = 0
    private var completedUtteranceSpeech = false
    private val activeAudioChunkSamples = mutableListOf<Float>()

    init {
        viewModelScope.launch {
            val prefs = container.userPreferencesRepository.preferencesFlow.first()
            _uiState.update { it.copy(hideTextMode = prefs.recitationHideTextByDefault) }
            selectSurahAndRange(prefs.lastSurahId, 1, null)
        }
    }

    fun selectSurahAndRange(surahId: Int, startAyah: Int = 1, endAyah: Int? = null) {
        viewModelScope.launch {
            val surah = container.quranRepository.getSurahById(surahId) ?: return@launch
            val ayahs = container.quranRepository.getAyahsForSurah(surahId)
            val safeStart = startAyah.coerceIn(1, surah.versesCount)
            val safeEnd = (endAyah ?: minOf(surah.versesCount, safeStart + 6)).coerceIn(safeStart, surah.versesCount)
            loadExpectedWordsForRange(surah, ayahs, safeStart, safeEnd)
        }
    }

    fun updateAyahRange(startAyah: Int, endAyah: Int) {
        val state = _uiState.value
        val surah = state.selectedSurah ?: return
        val safeStart = startAyah.coerceIn(1, surah.versesCount)
        val safeEnd = endAyah.coerceIn(safeStart, surah.versesCount)
        viewModelScope.launch {
            loadExpectedWordsForRange(surah, state.surahAyahs, safeStart, safeEnd)
        }
    }

    fun toggleHideTextMode(hide: Boolean) {
        _uiState.update { it.copy(hideTextMode = hide) }
    }

    private suspend fun loadExpectedWordsForRange(
        surah: Surah,
        ayahs: List<Ayah>,
        startAyah: Int,
        endAyah: Int
    ) {
        val rangeAyahs = ayahs.filter { it.ayahNumber in startAyah..endAyah }
        if (rangeAyahs.isEmpty()) return
        val mushafWords = container.quranRepository.getWordsForAyahRange(
            rangeAyahs.first().id,
            rangeAyahs.last().id
        )
        val expected = QuranRecitationAligner.buildExpectedWords(mushafWords, spellingMap)
        val initialSummary = QuranRecitationAligner.align(expected, emptyList(), spellingMap)
        _uiState.update {
            it.copy(
                selectedSurah = surah,
                surahAyahs = ayahs,
                startAyahNumber = startAyah,
                endAyahNumber = endAyah,
                expectedWords = expected,
                alignmentSummary = initialSummary,
                activeAyahId = rangeAyahs.first().id
            )
        }
    }

    // --- Model Management ---

    fun downloadOrResumeModel() {
        val wifiOnly = preferences.value.modelDownloadWifiOnly
        container.recitationModelPlanManager.scheduleDownload(wifiOnly = wifiOnly, replaceExisting = true)
    }

    fun verifyModelIntegrity() {
        viewModelScope.launch {
            val (_, msg) = container.recitationModelPlanManager.verifyLocalModelIntegrity()
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    // --- Live Microphone Recitation ---

    fun startRecitation() {
        val expected = _uiState.value.expectedWords
        if (expected.isEmpty()) return
        val modelFile = container.recitationModelPlanManager.modelFile()
        if (!modelFile.exists()) {
            _uiState.update {
                it.copy(statusMessage = "يرجى تنزيل نموذج التسميع المحلي أولًا لبدء التسميع المباشر.")
            }
            return
        }

        viewModelScope.launch {
            val engineState = container.sherpaAsrEngine.initialize(modelFile)
            _uiState.update { it.copy(asrEngineState = engineState) }
            if (engineState !is AsrEngineState.Ready) {
                val msg = (engineState as? AsrEngineState.Unavailable)?.reasonArabic ?: "المحرك غير جاهز"
                _uiState.update { it.copy(statusMessage = msg) }
                return@launch
            }

            recognizedWordsAccumulator.clear()
            activeAudioChunkSamples.clear()
            pauseCount = 0
            completedUtteranceSpeech = false
            sessionStartTimeMs = System.currentTimeMillis()
            val freshSummary = QuranRecitationAligner.align(expected, emptyList(), spellingMap)

            _uiState.update {
                it.copy(
                    phase = RecitationPhase.LISTENING,
                    alignmentSummary = freshSummary,
                    activeAyahId = expected.firstOrNull()?.ayahId,
                    latestError = null,
                    silencePauseWarning = null,
                    silenceElapsedMs = 0L,
                    lastRawTranscript = "",
                    statusMessage = null
                )
            }
            launchAudioCaptureLoop()
        }
    }

    fun resumeRecitation() {
        if (_uiState.value.phase != RecitationPhase.PAUSED) return
        _uiState.update { it.copy(phase = RecitationPhase.LISTENING, silencePauseWarning = null, silenceElapsedMs = 0L) }
        launchAudioCaptureLoop()
    }

    fun pauseRecitation() {
        captureJob?.cancel()
        captureJob = null
        pauseCount += 1
        _uiState.update { it.copy(phase = RecitationPhase.PAUSED, isSpeechActiveNow = false, currentSpeechEnergy = 0f) }
    }

    fun stopAndFinishRecitation() {
        val jobToStop = captureJob
        captureJob = null
        viewModelScope.launch {
            jobToStop?.cancelAndJoin()
            if (activeAudioChunkSamples.size >= 4000) {
                runChunkAsrAndAlign()
            }
            val state = _uiState.value
            val duration = if (sessionStartTimeMs > 0L) System.currentTimeMillis() - sessionStartTimeMs else 0L
            val finalSummary = QuranRecitationAligner.align(
                expectedWords = state.expectedWords,
                recognizedWords = recognizedWordsAccumulator.toList(),
                spellingMap = spellingMap,
                isSessionEnded = true,
                pauseCount = pauseCount
            )
            _uiState.update {
                it.copy(
                    phase = RecitationPhase.REPORT,
                    alignmentSummary = finalSummary,
                    sessionDurationMs = duration,
                    isSpeechActiveNow = false,
                    currentSpeechEnergy = 0f
                )
            }
            val surah = state.selectedSurah
            val firstAyah = state.expectedWords.firstOrNull()
            val lastAyah = state.expectedWords.lastOrNull()
            if (surah != null && firstAyah != null && lastAyah != null) {
                container.recitationRepository.saveSessionReport(
                    surahId = surah.id,
                    surahName = surah.nameArabic,
                    startAyahId = firstAyah.ayahId,
                    endAyahId = lastAyah.ayahId,
                    startAyahNumber = state.startAyahNumber,
                    endAyahNumber = state.endAyahNumber,
                    durationMs = duration,
                    modeLabel = if (state.hideTextMode) "تسميع غيبًا (إخفاء النص)" else "تسميع تفاعلي",
                    summary = finalSummary
                )
            }
        }
    }

    fun backToSetup() {
        captureJob?.cancel()
        captureJob = null
        _uiState.update { it.copy(phase = RecitationPhase.SETUP, statusMessage = null) }
    }

    fun retryCurrentAyah() {
        val activeId = _uiState.value.activeAyahId ?: return
        val expected = _uiState.value.expectedWords
        val cutIndex = expected.indexOfFirst { it.ayahId == activeId }.coerceAtLeast(0)
        // Keep only words already verified BEFORE the retry ayah cleanly
        val wordsBefore = _uiState.value.alignmentSummary?.wordResults
            ?.take(cutIndex)
            ?.mapNotNull { res ->
                res.matchedRecognizedText?.let { txt ->
                    RecognizedAsrWord(text = txt, confidence = res.confidence)
                }
            }
            ?: emptyList()
        recognizedWordsAccumulator = wordsBefore.toMutableList()
        activeAudioChunkSamples.clear()
        val updated = QuranRecitationAligner.align(expected, recognizedWordsAccumulator, spellingMap)
        _uiState.update {
            it.copy(
                alignmentSummary = updated,
                latestError = null,
                silencePauseWarning = null,
                statusMessage = "يمكنك الآن إعادة قراءة الآية من بدايتها"
            )
        }
    }

    fun playCorrectAyahAudio(ayahId: Int) {
        viewModelScope.launch {
            val ayah = container.quranRepository.getAyahById(ayahId) ?: return@launch
            val reciterId = preferences.value.selectedReciterId
            container.audioManager.playAyahs(listOf(ayah), reciterId, RepeatConfig(repeatCount = 1))
        }
    }

    private fun launchAudioCaptureLoop() {
        captureJob?.cancel()
        captureJob = viewModelScope.launch {
            val vadSens = preferences.value.vadSensitivity
            val timeoutMs = preferences.value.silenceTimeoutMs.toLong()
            var lastSpeechTimestamp = System.currentTimeMillis()
            var speechSeenInUtterance = false
            var silenceWarnedForPause = false

            try {
                container.audioCaptureManager.capturePcmStream(vadSens).collect { chunk ->
                    _uiState.update {
                        it.copy(
                            currentSpeechEnergy = chunk.rmsEnergy,
                            isSpeechActiveNow = chunk.isSpeechDetected
                        )
                    }

                    if (chunk.isSpeechDetected) {
                        lastSpeechTimestamp = chunk.timestampMs
                        speechSeenInUtterance = true
                        completedUtteranceSpeech = true
                        silenceWarnedForPause = false
                        for (s in chunk.samples) activeAudioChunkSamples.add(s)

                        _uiState.update { it.copy(silenceElapsedMs = 0L, silencePauseWarning = null) }

                        // Max continuous utterance window ~9 seconds to keep live feedback responsive
                        if (activeAudioChunkSamples.size >= 16000 * 9) {
                            runChunkAsrAndAlign()
                            speechSeenInUtterance = false
                        }
                    } else {
                        val silenceMs = chunk.timestampMs - lastSpeechTimestamp
                        if (speechSeenInUtterance) {
                            for (s in chunk.samples) activeAudioChunkSamples.add(s)
                            if (silenceMs >= 750L && activeAudioChunkSamples.size >= 4000) {
                                runChunkAsrAndAlign()
                                speechSeenInUtterance = false
                            }
                        }

                        if (completedUtteranceSpeech) {
                            _uiState.update { it.copy(silenceElapsedMs = silenceMs) }
                            val currentSummary = _uiState.value.alignmentSummary
                            val activeId = _uiState.value.activeAyahId
                            if (silenceMs >= timeoutMs && !silenceWarnedForPause && currentSummary != null && activeId != null) {
                                val ayahDone = QuranRecitationAligner.canTransitionFromAyah(currentSummary, activeId)
                                if (!ayahDone) {
                                    silenceWarnedForPause = true
                                    pauseCount += 1
                                    _uiState.update {
                                        it.copy(
                                            silencePauseWarning = "توقفت أثناء الآية — أكمل القراءة أو اضغط «استمع للآية» للمساعدة"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        phase = RecitationPhase.PAUSED,
                        statusMessage = e.localizedMessage ?: "تعذر الوصول إلى الميكروفون"
                    )
                }
            }
        }
    }

    private suspend fun runChunkAsrAndAlign() {
        val samples = activeAudioChunkSamples.toFloatArray()
        activeAudioChunkSamples.clear()
        if (samples.size < 3200) return

        val output = container.sherpaAsrEngine.recognizeSamples(
            samples = samples,
            sampleRate = 16000,
            spellingMap = spellingMap
        )
        if (output.words.isEmpty()) return

        recognizedWordsAccumulator.addAll(output.words)
        val expected = _uiState.value.expectedWords
        val summary = withContext(Dispatchers.Default) {
            QuranRecitationAligner.align(
                expectedWords = expected,
                recognizedWords = recognizedWordsAccumulator.toList(),
                spellingMap = spellingMap,
                isSessionEnded = false,
                pauseCount = pauseCount
            )
        }
        val latestErr = summary.errors.lastOrNull()
        _uiState.update {
            it.copy(
                alignmentSummary = summary,
                activeAyahId = summary.activeAyahId,
                latestError = latestErr,
                lastRawTranscript = (it.lastRawTranscript + " " + output.text).trim()
            )
        }

        // Auto-complete session cleanly when all expected words are completed
        if (summary.matchedCursorIndex >= expected.size && expected.isNotEmpty()) {
            stopAndFinishRecitation()
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        captureJob?.cancel()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecitationViewModel(container) as T
        }
    }
}
