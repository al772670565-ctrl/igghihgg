package com.example.data.repository

import com.example.data.local.user.KhatmahDao
import com.example.data.local.user.KhatmahPageLogEntity
import com.example.data.local.user.KhatmahPlanEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class KhatmahRepository(private val dao: KhatmahDao) {

    fun observeAllKhatmahs(): Flow<List<KhatmahPlanEntity>> = dao.observeAllKhatmahs()

    fun observeActiveKhatmah(): Flow<KhatmahPlanEntity?> = dao.observeActiveKhatmah()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActiveKhatmahMarkedPages(): Flow<Set<Int>> =
        observeActiveKhatmah().flatMapLatest { active ->
            if (active == null) flowOf(emptySet())
            else dao.observeMarkedPages(active.id).map { it.toSet() }
        }

    suspend fun startNewKhatmah(title: String = "ختمة التلاوة", targetDays: Int = 30): Long {
        val cleanTitle = title.trim().ifBlank { "ختمة التلاوة" }
        val newId = dao.insertKhatmah(
            KhatmahPlanEntity(
                title = cleanTitle,
                isActive = true,
                isCompleted = false,
                currentPage = 1,
                completedPagesCount = 0,
                targetDays = targetDays.coerceIn(7, 365)
            )
        )
        dao.deactivateOtherKhatmahs(newId)
        return newId
    }

    /**
     * Marks or unmarks a page manually by explicit user interaction.
     * Never called automatically when merely browsing Mushaf pages.
     */
    suspend fun setPageMarkedRead(khatmahId: Long, pageNumber: Int, read: Boolean) {
        val safePage = pageNumber.coerceIn(1, 604)
        val plan = dao.getActiveKhatmahOnce()?.takeIf { it.id == khatmahId }
            ?: return
        if (read) {
            dao.insertPageLog(KhatmahPageLogEntity(khatmahId = khatmahId, pageNumber = safePage))
        } else {
            dao.deletePageLog(khatmahId = khatmahId, pageNumber = safePage)
        }
        val marked = dao.getMarkedPagesOnce(khatmahId)
        val count = marked.size.coerceIn(0, 604)
        val completed = count >= 604
        val nextCurrentPage = if (read) {
            (1..604).firstOrNull { it !in marked.toSet() } ?: 604
        } else {
            safePage
        }
        dao.updateKhatmah(
            plan.copy(
                currentPage = nextCurrentPage,
                completedPagesCount = count,
                isCompleted = completed,
                isActive = !completed,
                completedAt = if (completed) System.currentTimeMillis() else null
            )
        )
    }

    suspend fun deleteKhatmah(khatmahId: Long) {
        dao.deleteKhatmahById(khatmahId)
    }

    suspend fun clearAllKhatmahs() {
        dao.deleteAllKhatmahs()
    }
}
