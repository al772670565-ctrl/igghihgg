package com.example.ui.mushaf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.AudioPlaybackState
import com.example.data.local.user.AyahNoteEntity
import com.example.data.local.user.BookmarkFolderEntity
import com.example.data.local.user.KhatmahPlanEntity
import com.example.data.preferences.UserPreferences
import com.example.domain.model.MushafPageData
import com.example.domain.model.RepeatConfig
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.TafsirItem
import com.example.domain.model.TafsirSource
import com.example.domain.model.ThemeMode
import com.example.domain.model.WordMeaningsAyahGroup
import com.example.selection.CopyFormatMode
import com.example.selection.SelectionManager
import com.example.selection.SelectionUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

sealed interface ActiveActionSheet {
    data object None : ActiveActionSheet
    data object Repeat : ActiveActionSheet
    data class Tafsir(
        val sources: List<TafsirSource>,
        val activeSourceId: Int,
        val items: List<TafsirItem>,
        val isLoading: Boolean
    ) : ActiveActionSheet
    data class WordMeanings(
        val groups: List<WordMeaningsAyahGroup>,
        val isLoading: Boolean
    ) : ActiveActionSheet
    data object SaveBookmark : ActiveActionSheet
    data object CopyOptions : ActiveActionSheet
    data class ShareCard(val selectedTheme: ShareCardTheme) : ActiveActionSheet
    data class NoteEditor(
        val existingNotes: List<AyahNoteEntity>,
        val editingNote: AyahNoteEntity? = null
    ) : ActiveActionSheet
}

class MushafViewModel(
    private val container: AppContainer
) : ViewModel() {

    val selectionManager = SelectionManager(container.quranRepository, viewModelScope)

    val selectionState: StateFlow<SelectionUiState> = selectionManager.state
    val audioState: StateFlow<AudioPlaybackState> = container.audioManager.playbackState
    val preferences: StateFlow<UserPreferences> = container.userPreferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val bookmarkFolders: StateFlow<List<BookmarkFolderEntity>> = container.bookmarkRepository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allNotes: StateFlow<List<AyahNoteEntity>> = container.ayahNoteRepository.observeAllNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeKhatmah: StateFlow<KhatmahPlanEntity?> = container.khatmahRepository.observeActiveKhatmah()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val khatmahMarkedPages: StateFlow<Set<Int>> = container.khatmahRepository.observeActiveKhatmahMarkedPages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _activeSheet = MutableStateFlow<ActiveActionSheet>(ActiveActionSheet.None)
    val activeSheet: StateFlow<ActiveActionSheet> = _activeSheet.asStateFlow()

    private val _currentPage = MutableStateFlow(1)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val pageCache = ConcurrentHashMap<Int, MushafPageData>()

    init {
        viewModelScope.launch {
            val savedPage = container.userPreferencesRepository.preferencesFlow.first().lastPage
            _currentPage.value = savedPage
        }
    }

    fun onPageVisible(pageNumber: Int) {
        val safePage = pageNumber.coerceIn(1, 604)
        _currentPage.value = safePage
        viewModelScope.launch {
            val pageData = loadPage(safePage)
            val firstAyah = pageData.ayahsOnPage.firstOrNull()
            container.userPreferencesRepository.setLastPosition(
                pageNumber = safePage,
                surahId = firstAyah?.surahId,
                ayahNumber = firstAyah?.ayahNumber
            )
        }
    }

    suspend fun loadPage(pageNumber: Int): MushafPageData {
        val safePage = pageNumber.coerceIn(1, 604)
        pageCache[safePage]?.let { return it }
        val loaded = container.quranRepository.getMushafPage(safePage)
        pageCache[safePage] = loaded
        return loaded
    }

    fun toggleKhatmahPageRead(pageNumber: Int) {
        val khatmah = activeKhatmah.value ?: run {
            _snackbarMessage.value = "ابدأ ختمة من تبويب محفوظاتي لتتبع الصفحات"
            return
        }
        val alreadyRead = pageNumber in khatmahMarkedPages.value
        viewModelScope.launch {
            container.khatmahRepository.setPageMarkedRead(khatmah.id, pageNumber, !alreadyRead)
            _snackbarMessage.value = if (!alreadyRead) {
                "تم تسجيل قراءة صفحة $pageNumber في الختمة"
            } else {
                "تم إلغاء تحديد صفحة $pageNumber من الختمة"
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // --- Audio Actions ---

    fun onListenClicked() {
        val range = selectionState.value.activeRange ?: return
        val reciterId = preferences.value.selectedReciterId
        val continuous = preferences.value.continuousAutoAdvanceAudio
        container.audioManager.playAyahs(
            range.ayahs,
            reciterId,
            RepeatConfig(repeatCount = 1, moveToNextAfterFinish = continuous)
        )
        selectionManager.hideToolbarTemporarily()
    }

    fun toggleAudioPlayPause() = container.audioManager.togglePlayPause()
    fun stopAudio() = container.audioManager.stop()
    fun cycleAudioSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
        val curr = audioState.value.playbackSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - curr) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        container.audioManager.setPlaybackSpeed(next)
    }

    // --- Toolbar Actions ---

    fun onRepeatClicked() {
        if (selectionState.value.activeRange == null) return
        selectionManager.hideToolbarTemporarily()
        _activeSheet.value = ActiveActionSheet.Repeat
    }

    fun startRepeatPlayback(repeatCount: Int, moveToNext: Boolean) {
        val range = selectionState.value.activeRange ?: return
        val reciterId = preferences.value.selectedReciterId
        viewModelScope.launch {
            container.userPreferencesRepository.setRepeatSettings(repeatCount, moveToNext)
        }
        container.audioManager.playAyahs(
            ayahs = range.ayahs,
            reciterId = reciterId,
            repeatConfig = RepeatConfig(repeatCount = repeatCount, moveToNextAfterFinish = moveToNext)
        )
        _activeSheet.value = ActiveActionSheet.None
    }

    fun onTafsirClicked() {
        val range = selectionState.value.activeRange ?: return
        selectionManager.hideToolbarTemporarily()
        viewModelScope.launch {
            val sources = container.quranRepository.getTafsirSources()
            val prefSourceId = preferences.value.selectedTafsirId
            val activeSourceId = sources.firstOrNull { it.id == prefSourceId }?.id
                ?: sources.firstOrNull()?.id ?: 16
            _activeSheet.value = ActiveActionSheet.Tafsir(
                sources = sources,
                activeSourceId = activeSourceId,
                items = emptyList(),
                isLoading = true
            )
            val items = container.quranRepository.getTafsirForAyahIds(
                tafsirId = activeSourceId,
                ayahIds = range.ayahs.map { it.id }
            )
            _activeSheet.value = ActiveActionSheet.Tafsir(
                sources = sources,
                activeSourceId = activeSourceId,
                items = items,
                isLoading = false
            )
        }
    }

    fun onWordMeaningsClicked() {
        val range = selectionState.value.activeRange ?: return
        selectionManager.hideToolbarTemporarily()
        viewModelScope.launch {
            _activeSheet.value = ActiveActionSheet.WordMeanings(groups = emptyList(), isLoading = true)
            val groups = container.quranRepository.getWordMeaningsForAyahIds(range.ayahs.map { it.id })
            _activeSheet.value = ActiveActionSheet.WordMeanings(groups = groups, isLoading = false)
        }
    }

    fun switchTafsirSource(newSourceId: Int) {
        val range = selectionState.value.activeRange ?: return
        val current = _activeSheet.value as? ActiveActionSheet.Tafsir ?: return
        viewModelScope.launch {
            container.userPreferencesRepository.setSelectedTafsirId(newSourceId)
            _activeSheet.value = current.copy(activeSourceId = newSourceId, isLoading = true)
            val items = container.quranRepository.getTafsirForAyahIds(
                tafsirId = newSourceId,
                ayahIds = range.ayahs.map { it.id }
            )
            _activeSheet.value = current.copy(
                activeSourceId = newSourceId,
                items = items,
                isLoading = false
            )
        }
    }

    fun onSaveBookmarkClicked() {
        if (selectionState.value.activeRange == null) return
        selectionManager.hideToolbarTemporarily()
        _activeSheet.value = ActiveActionSheet.SaveBookmark
    }

    fun onReviewClicked() {
        val range = selectionState.value.activeRange ?: return
        viewModelScope.launch {
            container.memorizationRepository.addAyahRangeToMemorization(
                range = range,
                isForReview = true
            )
            selectionManager.restoreToolbarIfSelected()
            _snackbarMessage.value = "أُضيف المقطع إلى قائمة الحفظ والمراجعة"
        }
    }

    fun saveBookmark(folderId: Long?, newFolderName: String?, description: String) {
        val range = selectionState.value.activeRange ?: return
        viewModelScope.launch {
            val targetFolderId = if (!newFolderName.isNullOrBlank()) {
                container.bookmarkRepository.createFolder(newFolderName, "")
            } else {
                folderId
            }
            container.bookmarkRepository.saveBookmark(range, targetFolderId, description)
            _activeSheet.value = ActiveActionSheet.None
            selectionManager.restoreToolbarIfSelected()
            _snackbarMessage.value = "تم الحفظ في المحفوظات"
        }
    }

    fun onCopyClicked() {
        if (selectionState.value.activeRange == null) return
        selectionManager.hideToolbarTemporarily()
        _activeSheet.value = ActiveActionSheet.CopyOptions
    }

    fun copySelection(mode: CopyFormatMode) {
        val range = selectionState.value.activeRange ?: return
        container.copyManager.copyToClipboard(range, mode)
        _activeSheet.value = ActiveActionSheet.None
        selectionManager.restoreToolbarIfSelected()
        _snackbarMessage.value = "تم نسخ الآيات بالرسم العثماني"
    }

    fun onShareClicked() {
        if (selectionState.value.activeRange == null) return
        selectionManager.hideToolbarTemporarily()
        val defaultTheme = if (preferences.value.themeMode == ThemeMode.DARK) {
            ShareCardTheme.DARK
        } else {
            ShareCardTheme.LIGHT
        }
        _activeSheet.value = ActiveActionSheet.ShareCard(defaultTheme)
    }

    fun selectShareCardTheme(theme: ShareCardTheme) {
        _activeSheet.update {
            if (it is ActiveActionSheet.ShareCard) it.copy(selectedTheme = theme) else it
        }
    }

    fun executeShareCard(theme: ShareCardTheme) {
        val range = selectionState.value.activeRange ?: return
        container.shareCardGenerator.saveAndShareCards(range, theme)
        _activeSheet.value = ActiveActionSheet.None
        selectionManager.restoreToolbarIfSelected()
    }

    fun onAddNoteClicked() {
        val range = selectionState.value.activeRange ?: return
        selectionManager.hideToolbarTemporarily()
        viewModelScope.launch {
            val existing = container.ayahNoteRepository
                .observeNotesForRange(range.startAyahId, range.endAyahId)
                .first()
            _activeSheet.value = ActiveActionSheet.NoteEditor(existingNotes = existing)
        }
    }

    fun saveNote(noteText: String, editingNoteId: Long?) {
        val range = selectionState.value.activeRange ?: return
        if (noteText.isBlank()) return
        viewModelScope.launch {
            if (editingNoteId != null) {
                container.ayahNoteRepository.updateNote(editingNoteId, noteText)
            } else {
                container.ayahNoteRepository.addNote(range, noteText)
            }
            val updated = container.ayahNoteRepository
                .observeNotesForRange(range.startAyahId, range.endAyahId)
                .first()
            _activeSheet.value = ActiveActionSheet.NoteEditor(existingNotes = updated, editingNote = null)
            _snackbarMessage.value = "تم حفظ الملاحظة محليًا"
        }
    }

    fun startEditingNote(note: AyahNoteEntity) {
        _activeSheet.update {
            if (it is ActiveActionSheet.NoteEditor) it.copy(editingNote = note) else it
        }
    }

    fun deleteNote(noteId: Long) {
        val range = selectionState.value.activeRange
        viewModelScope.launch {
            container.ayahNoteRepository.deleteNote(noteId)
            if (range != null && _activeSheet.value is ActiveActionSheet.NoteEditor) {
                val updated = container.ayahNoteRepository
                    .observeNotesForRange(range.startAyahId, range.endAyahId)
                    .first()
                _activeSheet.value = ActiveActionSheet.NoteEditor(existingNotes = updated, editingNote = null)
            }
            _snackbarMessage.value = "تم حذف الملاحظة"
        }
    }

    fun dismissSheetPreserveSelection() {
        _activeSheet.value = ActiveActionSheet.None
        selectionManager.restoreToolbarIfSelected()
    }

    fun jumpToPageAndOptionalSelect(pageNumber: Int, selectRangeStartEnd: Pair<Int, Int>? = null) {
        val safePage = pageNumber.coerceIn(1, 604)
        _currentPage.value = safePage
        viewModelScope.launch {
            val pageData = loadPage(safePage)
            val firstAyah = pageData.ayahsOnPage.firstOrNull()
            container.userPreferencesRepository.setLastPosition(
                pageNumber = safePage,
                surahId = firstAyah?.surahId,
                ayahNumber = firstAyah?.ayahNumber
            )
            if (selectRangeStartEnd != null) {
                val (startId, endId) = selectRangeStartEnd
                val ayahs = container.quranRepository.getAyahsInRange(startId, endId)
                if (ayahs.isNotEmpty()) {
                    selectionManager.startLongPressSelection(ayahs.first())
                    if (ayahs.size > 1) {
                        selectionManager.updateDragFocusAyah(ayahs.last().id)
                    }
                    selectionManager.finishDrag()
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MushafViewModel(container) as T
        }
    }
}
