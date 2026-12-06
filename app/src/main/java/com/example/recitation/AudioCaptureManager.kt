package com.example.recitation

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.sqrt

data class AudioFrameChunk(
    val samples: FloatArray,
    val rmsEnergy: Float,
    val isSpeechDetected: Boolean,
    val timestampMs: Long
)

/**
 * Captures live 16kHz Mono 16-bit PCM microphone audio and performs lightweight energy VAD
 * to track speech presence and trailing silence duration for verse transition & pause handling.
 */
class AudioCaptureManager {

    companion object {
        const val SAMPLE_RATE = 16000
        private const val CHUNK_SAMPLES = 1600 // 100ms chunks at 16kHz
    }

    /**
     * Caller MUST ensure RECORD_AUDIO permission is granted before collecting.
     */
    @SuppressLint("MissingPermission")
    fun capturePcmStream(vadSensitivity: Float = 0.55f): Flow<AudioFrameChunk> = flow {
        val minBufBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 4)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBufBytes
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("تعذر فتح الميكروفون للتسجيل الصوتي (AudioRecord not initialized).")
        }

        val shortBuffer = ShortArray(CHUNK_SAMPLES)
        // Map sensitivity [0.2..0.9] -> RMS threshold (higher sensitivity = lower energy threshold)
        val rmsThreshold = (0.045f - (vadSensitivity.coerceIn(0.2f, 0.9f) * 0.036f)).coerceAtLeast(0.006f)

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(shortBuffer, 0, CHUNK_SAMPLES)
                if (read > 0) {
                    val floats = FloatArray(read)
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val f = shortBuffer[i] / 32768.0f
                        floats[i] = f
                        sumSq += f * f
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    emit(
                        AudioFrameChunk(
                            samples = floats,
                            rmsEnergy = rms,
                            isSpeechDetected = rms >= rmsThreshold,
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        } finally {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO)
}
