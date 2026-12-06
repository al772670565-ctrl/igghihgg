package com.example.data.repository

import com.example.data.local.user.BookmarkDao
import com.example.data.local.user.BookmarkFolderEntity
import com.example.data.local.user.BookmarkItemEntity
import com.example.selection.SelectedAyahRange
import kotlinx.coroutines.flow.Flow

class BookmarkRepository(private val bookmarkDao: BookmarkDao) {

    fun observeFolders(): Flow<List<BookmarkFolderEntity>> = bookmarkDao.observeAllFolders()

    fun observeAllBookmarks(): Flow<List<BookmarkItemEntity>> = bookmarkDao.observeAllBookmarks()

    fun observeBookmarksInFolder(folderId: Long): Flow<List<BookmarkItemEntity>> =
        bookmarkDao.observeBookmarksInFolder(folderId)

    suspend fun ensureDefaultFolder(): Long {
        val existing = bookmarkDao.getAllFoldersOnce()
        val defaultFolder = existing.firstOrNull { it.isDefault }
        if (defaultFolder != null) return defaultFolder.id
        return bookmarkDao.insertFolder(
            BookmarkFolderEntity(
                name = "المحفوظات العامة",
                description = "مجلد المحفوظات الافتراضي",
                isDefault = true
            )
        )
    }

    suspend fun createFolder(name: String, description: String = ""): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Folder name cannot be empty" }
        return bookmarkDao.insertFolder(
            BookmarkFolderEntity(
                name = trimmed,
                description = description.trim(),
                isDefault = false
            )
        )
    }

    suspend fun deleteFolder(folderId: Long) = bookmarkDao.deleteFolderById(folderId)

    suspend fun saveBookmark(
        range: SelectedAyahRange,
        folderId: Long? = null,
        description: String = ""
    ): Long {
        val targetFolderId = folderId ?: ensureDefaultFolder()
        return bookmarkDao.insertBookmark(
            BookmarkItemEntity(
                folderId = targetFolderId,
                surahId = range.startSurahId,
                surahName = range.displaySurahLabel,
                startAyahNumber = range.startAyahNumber,
                endAyahNumber = range.endAyahNumber,
                startAyahId = range.startAyahId,
                endAyahId = range.endAyahId,
                pageNumber = range.startPage,
                verseKeyRange = range.verseKeyRangeLabel,
                description = description.trim()
            )
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) = bookmarkDao.deleteBookmarkById(bookmarkId)
}
