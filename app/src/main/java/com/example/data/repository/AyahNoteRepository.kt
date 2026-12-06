package com.example.data.repository

import com.example.data.local.user.AyahNoteDao
import com.example.data.local.user.AyahNoteEntity
import com.example.selection.SelectedAyahRange
import kotlinx.coroutines.flow.Flow

/**
 * Repository storing personal ayah notes in MishkahUserDatabase (`ayah_notes` table),
 * strictly separated from the read-only Quran text database.
 */
class AyahNoteRepository(private val ayahNoteDao: AyahNoteDao) {

    fun observeAllNotes(): Flow<List<AyahNoteEntity>> = ayahNoteDao.observeAllNotes()

    fun observeNotesForPage(pageNumber: Int): Flow<List<AyahNoteEntity>> =
        ayahNoteDao.observeNotesForPage(pageNumber)

    fun observeNotesForRange(startAyahId: Int, endAyahId: Int): Flow<List<AyahNoteEntity>> =
        ayahNoteDao.observeNotesOverlappingRange(
            minOf(startAyahId, endAyahId),
            maxOf(startAyahId, endAyahId)
        )

    suspend fun getNoteById(noteId: Long): AyahNoteEntity? = ayahNoteDao.getNoteById(noteId)

    suspend fun addNote(range: SelectedAyahRange, noteText: String): Long {
        val trimmed = noteText.trim()
        require(trimmed.isNotEmpty()) { "Note text cannot be empty" }
        val now = System.currentTimeMillis()
        return ayahNoteDao.insertNote(
            AyahNoteEntity(
                surahId = range.startSurahId,
                surahName = range.displaySurahLabel,
                startAyahNumber = range.startAyahNumber,
                endAyahNumber = range.endAyahNumber,
                startAyahId = range.startAyahId,
                endAyahId = range.endAyahId,
                pageNumber = range.startPage,
                verseKeyRange = range.verseKeyRangeLabel,
                noteText = trimmed,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateNote(noteId: Long, newText: String) {
        val existing = ayahNoteDao.getNoteById(noteId) ?: return
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return
        ayahNoteDao.updateNote(
            existing.copy(
                noteText = trimmed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(noteId: Long) {
        ayahNoteDao.deleteNoteById(noteId)
    }
}
