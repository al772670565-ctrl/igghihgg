package com.example.selection

import com.example.data.repository.QuranRepository
import com.example.domain.model.Ayah
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SelectionUiState(
    val activeRange: SelectedAyahRange? = null,
    val isDraggingSelection: Boolean = false,
    val isToolbarVisible: Boolean = false
) {
    val hasSelection: Boolean get() = activeRange != null
}

/**
 * Independent state manager for Smart Ayah Selection:
 * - Long press starts single-ayah selection
 * - Dragging extends/shrinks consecutive ayahs across lines and across pages
 * - Start/End handle dragging adjusts boundaries
 * - Preserves selection when opening Tafsir/Notes/Share/Repeat sheets
 */
class SelectionManager(
    private val quranRepository: QuranRepository,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(SelectionUiState())
    val state: StateFlow<SelectionUiState> = _state.asStateFlow()

    private var surahNameCache: Map<Int, String> = emptyMap()
    private var updateJob: Job? = null

    private suspend fun ensureSurahNames(): Map<Int, String> {
        if (surahNameCache.isEmpty()) {
            surahNameCache = quranRepository.getAllSurahs().associate { it.id to it.nameArabic }
        }
        return surahNameCache
    }

    fun startLongPressSelection(ayah: Ayah) {
        updateJob?.cancel()
        updateJob = scope.launch {
            val names = ensureSurahNames()
            val range = SelectedAyahRange(
                anchorAyahId = ayah.id,
                focusAyahId = ayah.id,
                ayahs = listOf(ayah),
                surahNamesById = names
            )
            _state.value = SelectionUiState(
                activeRange = range,
                isDraggingSelection = true,
                isToolbarVisible = true
            )
        }
    }

    fun updateDragFocusAyah(targetAyahId: Int) {
        val current = _state.value.activeRange ?: return
        if (current.focusAyahId == targetAyahId) return
        applyBounds(anchorId = current.anchorAyahId, focusId = targetAyahId, dragging = true)
    }

    fun adjustStartAyah(newStartAyahId: Int) {
        val current = _state.value.activeRange ?: return
        val clampedStart = newStartAyahId.coerceIn(1, current.endAyahId)
        applyBounds(anchorId = current.endAyahId, focusId = clampedStart, dragging = true)
    }

    fun adjustEndAyah(newEndAyahId: Int) {
        val current = _state.value.activeRange ?: return
        val clampedEnd = newEndAyahId.coerceIn(current.startAyahId, 6236)
        applyBounds(anchorId = current.startAyahId, focusId = clampedEnd, dragging = true)
    }

    fun expandToNextAyah() {
        val current = _state.value.activeRange ?: return
        val nextId = (current.endAyahId + 1).coerceAtMost(6236)
        applyBounds(anchorId = current.startAyahId, focusId = nextId, dragging = false)
    }

    fun shrinkFromEndAyah() {
        val current = _state.value.activeRange ?: return
        if (current.ayahCount <= 1) return
        val prevId = (current.endAyahId - 1).coerceAtLeast(current.startAyahId)
        applyBounds(anchorId = current.startAyahId, focusId = prevId, dragging = false)
    }

    fun finishDrag() {
        _state.update { current ->
            if (current.activeRange != null) {
                current.copy(isDraggingSelection = false, isToolbarVisible = true)
            } else {
                current
            }
        }
    }

    fun hideToolbarTemporarily() {
        _state.update { it.copy(isToolbarVisible = false) }
    }

    fun restoreToolbarIfSelected() {
        _state.update { current ->
            if (current.activeRange != null) {
                current.copy(isToolbarVisible = true, isDraggingSelection = false)
            } else {
                current
            }
        }
    }

    fun clearSelection() {
        updateJob?.cancel()
        _state.value = SelectionUiState()
    }

    private fun applyBounds(anchorId: Int, focusId: Int, dragging: Boolean) {
        updateJob?.cancel()
        updateJob = scope.launch {
            val names = ensureSurahNames()
            val lo = minOf(anchorId, focusId).coerceIn(1, 6236)
            val hi = maxOf(anchorId, focusId).coerceIn(1, 6236)
            val ayahs = quranRepository.getAyahsInRange(lo, hi)
            if (ayahs.isNotEmpty()) {
                _state.value = SelectionUiState(
                    activeRange = SelectedAyahRange(
                        anchorAyahId = anchorId,
                        focusAyahId = focusId,
                        ayahs = ayahs,
                        surahNamesById = names
                    ),
                    isDraggingSelection = dragging,
                    isToolbarVisible = true
                )
            }
        }
    }
}
