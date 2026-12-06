package com.example.ui.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.user.BookmarkItemEntity
import com.example.data.repository.BookmarkRepository
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import kotlinx.coroutines.launch

@Composable
fun BookmarksScreen(
    bookmarkRepository: BookmarkRepository,
    onOpenBookmark: (pageNumber: Int, startAyahId: Int, endAyahId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val folders by bookmarkRepository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
    val bookmarks by bookmarkRepository.observeAllBookmarks().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    val visibleBookmarks = remember(bookmarks, selectedFolderId) {
        val fid = selectedFolderId
        if (fid == null) bookmarks else bookmarks.filter { it.folderId == fid }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("bookmarks_screen")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.nav_bookmarks),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.mushafText
            )
            IconButton(
                onClick = { showCreateFolderDialog = true },
                modifier = Modifier.testTag("create_folder_btn")
            ) {
                Icon(
                    Icons.Outlined.CreateNewFolder,
                    contentDescription = stringResource(R.string.folder_new),
                    tint = colors.accentGreen
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            FilterChip(
                selected = selectedFolderId == null,
                onClick = { selectedFolderId = null },
                label = { Text("الكل (${bookmarks.size.toArabicIndicDigits()})") }
            )
            folders.forEach { folder ->
                FilterChip(
                    selected = selectedFolderId == folder.id,
                    onClick = { selectedFolderId = folder.id },
                    label = { Text(folder.name) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (visibleBookmarks.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.Bookmarks,
                        contentDescription = null,
                        tint = colors.mutedText,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "لا توجد محفوظات في هذا المجلد بعد.\nاضغط مطولًا على أي آية في المصحف لحفظها.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleBookmarks, key = { it.id }) { item ->
                    BookmarkItemCard(
                        item = item,
                        onOpen = { onOpenBookmark(item.pageNumber, item.startAyahId, item.endAyahId) },
                        onDelete = { scope.launch { bookmarkRepository.deleteBookmark(item.id) } }
                    )
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text(stringResource(R.string.folder_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.folder_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text(stringResource(R.string.bookmark_desc_hint)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch { bookmarkRepository.createFolder(name, desc) }
                        showCreateFolderDialog = false
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun BookmarkItemCard(
    item: BookmarkItemEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val rangeText = if (item.startAyahId == item.endAyahId) {
        "آية ${item.startAyahNumber.toArabicIndicDigits()}"
    } else {
        "الآيات ${item.startAyahNumber.toArabicIndicDigits()} - ${item.endAyahNumber.toArabicIndicDigits()}"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.secondarySurface)
            .clickable(onClick = onOpen)
            .padding(14.dp)
            .testTag("bookmark_card_${item.id}")
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "سورة ${item.surahName} • $rangeText",
                style = MaterialTheme.typography.titleMedium,
                color = colors.mushafText
            )
            Text(
                text = "صفحة ${item.pageNumber.toArabicIndicDigits()}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentGreen
            )
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("bookmark_delete_${item.id}")) {
            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = colors.mutedText)
        }
    }
}
