package com.example.data.repository

import com.example.data.local.user.MemorizationDao
import com.example.data.local.user.MemorizationItemEntity
import com.example.data.local.user.MemorizationPlanEntity
import com.example.selection.SelectedAyahRange
import kotlinx.coroutines.flow.Flow

class MemorizationRepository(private val dao: MemorizationDao) {

    fun observeAllItems(): Flow<List<MemorizationItemEntity>> = dao.observeAllItems()
    fun observeReviewQueue(): Flow<List<MemorizationItemEntity>> = dao.observeReviewQueue()
    fun observeAllPlans(): Flow<List<MemorizationPlanEntity>> = dao.observeAllPlans()

    suspend fun addAyahRangeToMemorization(
        range: SelectedAyahRange,
        isForReview: Boolean,
        repeatTarget: Int = 5
    ): Long {
        val now = System.currentTimeMillis()
        val firstSurahId = range.ayahs.first().surahId
        val startSurahName = range.surahNamesById[firstSurahId] ?: range.displaySurahLabel
        val itemType = "AYAH_RANGE"
        val nextReviewDelayMs = if (isForReview) 0L else 24L * 60 * 60 * 1000
        return dao.insertItem(
            MemorizationItemEntity(
                itemType = itemType,
                surahId = firstSurahId,
                surahName = startSurahName,
                startAyahNumber = range.ayahs.first().ayahNumber,
                endAyahNumber = range.ayahs.last().ayahNumber,
                startAyahId = range.startAyahId,
                endAyahId = range.endAyahId,
                pageNumber = range.startPage,
                masteryLevel = if (isForReview) 2 else 1,
                repeatTarget = repeatTarget.coerceIn(1, 50),
                reviewCount = 0,
                lastReviewedAt = null,
                nextReviewAt = now + nextReviewDelayMs
            )
        )
    }

    suspend fun addSurahToMemorization(
        surahId: Int,
        surahName: String,
        versesCount: Int,
        startAyahId: Int,
        endAyahId: Int,
        startPage: Int
    ): Long {
        val now = System.currentTimeMillis()
        return dao.insertItem(
            MemorizationItemEntity(
                itemType = "SURAH",
                surahId = surahId,
                surahName = surahName,
                startAyahNumber = 1,
                endAyahNumber = versesCount,
                startAyahId = startAyahId,
                endAyahId = endAyahId,
                pageNumber = startPage,
                masteryLevel = 1,
                repeatTarget = 5,
                reviewCount = 0,
                nextReviewAt = now
            )
        )
    }

    suspend fun markReviewed(item: MemorizationItemEntity, passed: Boolean) {
        val now = System.currentTimeMillis()
        val newMastery = if (passed) (item.masteryLevel + 1).coerceAtMost(5) else (item.masteryLevel - 1).coerceAtLeast(1)
        val daysInterval = when (newMastery) {
            1 -> 1L
            2 -> 2L
            3 -> 4L
            4 -> 7L
            else -> 14L
        }
        dao.updateItem(
            item.copy(
                masteryLevel = newMastery,
                reviewCount = item.reviewCount + 1,
                lastReviewedAt = now,
                nextReviewAt = now + daysInterval * 24L * 60 * 60 * 1000
            )
        )
    }

    suspend fun deleteItem(id: Long) = dao.deleteItemById(id)

    suspend fun createPlan(
        title: String,
        planType: String,
        dailyAmount: Int,
        startSurahId: Int
    ): Long {
        return dao.insertPlan(
            MemorizationPlanEntity(
                title = title.trim().ifBlank { if (planType == "REVIEW") "خطة المراجعة" else "خطة الحفظ" },
                planType = planType,
                dailyPagesOrAyahs = dailyAmount.coerceIn(1, 50),
                startSurahId = startSurahId,
                currentSurahId = startSurahId,
                currentAyahNumber = 1,
                isActive = true
            )
        )
    }

    suspend fun deletePlan(id: Long) = dao.deletePlanById(id)

    suspend fun clearAllMemorizationData() {
        dao.deleteAllItems()
        dao.deleteAllPlans()
    }
}
