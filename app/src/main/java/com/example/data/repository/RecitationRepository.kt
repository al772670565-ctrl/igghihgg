package com.example.data.repository

import com.example.data.local.user.RecitationDao
import com.example.data.local.user.RecitationMistakeEntity
import com.example.data.local.user.RecitationSessionEntity
import com.example.recitation.RecitationAlignmentSummary
import kotlinx.coroutines.flow.Flow

class RecitationRepository(private val dao: RecitationDao) {

    fun observeAllSessions(): Flow<List<RecitationSessionEntity>> = dao.observeAllSessions()
    fun observeRecentMistakes(limit: Int = 100): Flow<List<RecitationMistakeEntity>> = dao.observeRecentMistakes(limit)

    suspend fun saveSessionReport(
        surahId: Int,
        surahName: String,
        startAyahId: Int,
        endAyahId: Int,
        startAyahNumber: Int,
        endAyahNumber: Int,
        durationMs: Long,
        modeLabel: String,
        summary: RecitationAlignmentSummary
    ): Long {
        val sessionId = dao.insertSession(
            RecitationSessionEntity(
                surahId = surahId,
                surahName = surahName,
                startAyahId = startAyahId,
                endAyahId = endAyahId,
                startAyahNumber = startAyahNumber,
                endAyahNumber = endAyahNumber,
                totalWords = summary.totalWords,
                verifiedWords = summary.verifiedCount,
                errorWords = summary.errorCount,
                uncertainWords = summary.uncertainCount,
                omissionCount = summary.omissionCount,
                substitutionCount = summary.substitutionCount,
                additionCount = summary.additionCount,
                repetitionCount = summary.repetitionCount,
                orderErrorCount = summary.orderErrorCount,
                pauseCount = summary.pauseCount,
                accuracyPercent = summary.accuracyPercent,
                verdictLabel = summary.evaluationVerdict,
                durationMs = durationMs,
                modeLabel = modeLabel
            )
        )
        if (summary.errors.isNotEmpty()) {
            val mistakeEntities = summary.errors.map { err ->
                RecitationMistakeEntity(
                    sessionId = sessionId,
                    ayahId = err.ayahId,
                    ayahNumber = err.ayahNumber,
                    wordPositionInAyah = err.wordPositionInAyah,
                    expectedWord = err.expectedWord,
                    recognizedWord = err.recognizedWord,
                    errorType = err.errorType.name,
                    confidence = err.confidence
                )
            }
            dao.insertMistakes(mistakeEntities)
        }
        return sessionId
    }

    suspend fun getMistakesForSession(sessionId: Long): List<RecitationMistakeEntity> =
        dao.getMistakesForSession(sessionId)

    suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    suspend fun clearHistory() = dao.deleteAllSessions()
}
