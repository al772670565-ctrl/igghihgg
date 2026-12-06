package com.example.ui.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.AudioPlaybackState
import com.example.data.local.user.AyahNoteEntity
import com.example.data.local.user.BookmarkFolderEntity
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.toArabicIndicDigits
import com.example.selection.CopyFormatMode
import com.example.selection.SelectedAyahRange
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.UthmaniQuranFamily

@Composable
fun AudioMiniPlayerBar(
    audioState: AudioPlaybackState,
    onTogglePlayPause: () -> Unit,
    onCycleSpeed: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!audioState.isActive) return
    val colors = LocalMishkahColors.current
    val currentAyah = audioState.currentAyah

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.glassSurface,
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, colors.glassBorder, RoundedCornerShape(16.dp))
            .testTag("audio_mini_player")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = audioState.reciter.nameArabic,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mushafText
                )
                if (currentAyah != null) {
                    val iterLabel = if (audioState.totalIterations > 1) {
                        " • تكرار ${audioState.currentIteration.toArabicIndicDigits()}/${audioState.totalIterations.toArabicIndicDigits()}"
                    } else ""
                    val surahPrefix = if (audioState.currentSurahName.isNotEmpty()) "${audioState.currentSurahName} — " else ""
                    Text(
                        text = "${surahPrefix}الآية ${currentAyah.ayahNumber.toArabicIndicDigits()}$iterLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentGreen
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${audioState.playbackSpeed}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentGreen,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surahBannerBg)
                        .clickable(onClick = onCycleSpeed)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("audio_speed_btn")
                )
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("audio_play_pause_btn")) {
                    Icon(
                        imageVector = if (audioState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (audioState.isPlaying) "إيقاف مؤقت" else "تشغيل",
                        tint = colors.accentGreen
                    )
                }
                IconButton(onClick = onStop, modifier = Modifier.testTag("audio_stop_btn")) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "إيقاف",
                        tint = colors.mutedText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatSelectionDialog(
    selectedRange: SelectedAyahRange,
    initialCount: Int,
    initialMoveToNext: Boolean,
    onConfirm: (Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(1, 3, 5, 10, 20)
    var selectedCount by remember { mutableIntStateOf(initialCount) }
    var isCustom by remember { mutableStateOf(initialCount !in presets) }
    var customInput by remember { mutableStateOf(if (initialCount !in presets) initialCount.toString() else "7") }
    var moveToNext by remember { mutableStateOf(initialMoveToNext) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.repeat_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = selectedRange.arabicReferenceLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalMishkahColors.current.accentGreen
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { count ->
                        val label = if (count == 1) stringResource(R.string.repeat_once) else "${count.toArabicIndicDigits()} مرات"
                        FilterChip(
                            selected = !isCustom && selectedCount == count,
                            onClick = {
                                isCustom = false
                                selectedCount = count
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("repeat_chip_$count")
                        )
                    }
                    FilterChip(
                        selected = isCustom,
                        onClick = { isCustom = true },
                        label = { Text(stringResource(R.string.repeat_custom)) },
                        modifier = Modifier.testTag("repeat_chip_custom")
                    )
                }

                if (isCustom) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() }.take(3)
                            customInput = filtered
                            selectedCount = filtered.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        },
                        label = { Text("عدد مرات التكرار") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("repeat_custom_input")
                    )
                }

                HorizontalDivider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moveToNext = true }
                ) {
                    RadioButton(selected = moveToNext, onClick = { moveToNext = true })
                    Text(stringResource(R.string.repeat_next_after), style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moveToNext = false }
                ) {
                    RadioButton(selected = !moveToNext, onClick = { moveToNext = false })
                    Text(stringResource(R.string.repeat_stop_after), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = if (isCustom) (customInput.toIntOrNull()?.coerceAtLeast(1) ?: 1) else selectedCount
                    onConfirm(count, moveToNext)
                },
                modifier = Modifier.testTag("repeat_confirm_btn")
            ) {
                Text(stringResource(R.string.repeat_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TafsirBottomSheet(
    state: ActiveActionSheet.Tafsir,
    selectedRange: SelectedAyahRange,
    onSelectSource: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val activeSource = state.sources.firstOrNull { it.id == state.activeSourceId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.pageBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("tafsir_bottom_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tafsir_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.mushafText
                    )
                    Text(
                        text = selectedRange.arabicReferenceLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentGreen
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Reliable Tafsir Book Switcher
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                state.sources.forEach { source ->
                    FilterChip(
                        selected = source.id == state.activeSourceId,
                        onClick = { onSelectSource(source.id) },
                        label = { Text(source.nameArabic) },
                        modifier = Modifier.testTag("tafsir_source_${source.id}")
                    )
                }
            }

            if (activeSource != null) {
                Text(
                    text = "${stringResource(R.string.tafsir_source_label)}: ${activeSource.nameArabic} — ${activeSource.authorArabic}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedText,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.4f))

            if (state.isLoading) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                ) {
                    CircularProgressIndicator(color = colors.accentGreen)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(vertical = 12.dp)
                ) {
                    items(state.items, key = { it.ayah.id }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondarySurface)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "${item.ayah.textUthmani} ﴿${item.ayah.ayahNumber.toArabicIndicDigits()}﴾",
                                style = TextStyle(
                                    fontFamily = UthmaniQuranFamily,
                                    fontSize = 20.sp,
                                    lineHeight = 34.sp,
                                    color = colors.mushafText
                                )
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.3f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.tafsirText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.mushafText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CopyOptionsDialog(
    selectedRange: SelectedAyahRange,
    onCopy: (CopyFormatMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_copy)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = selectedRange.arabicReferenceLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalMishkahColors.current.accentGreen
                )
                OutlinedButton(
                    onClick = { onCopy(CopyFormatMode.TEXT_ONLY) },
                    modifier = Modifier.fillMaxWidth().testTag("copy_option_text_only")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.copy_text_only))
                }
                Button(
                    onClick = { onCopy(CopyFormatMode.WITH_REFERENCE) },
                    modifier = Modifier.fillMaxWidth().testTag("copy_option_with_ref")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.copy_with_reference))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun SaveBookmarkDialog(
    selectedRange: SelectedAyahRange,
    folders: List<BookmarkFolderEntity>,
    onSave: (folderId: Long?, newFolderName: String?, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember(folders) { mutableStateOf(folders.firstOrNull()?.id) }
    var creatingNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_bookmark_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${selectedRange.arabicReferenceLabel} • صفحة ${selectedRange.startPage.toArabicIndicDigits()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalMishkahColors.current.accentGreen
                )

                folders.forEach { folder ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                creatingNewFolder = false
                                selectedFolderId = folder.id
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = !creatingNewFolder && selectedFolderId == folder.id,
                            onClick = {
                                creatingNewFolder = false
                                selectedFolderId = folder.id
                            }
                        )
                        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(folder.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { creatingNewFolder = true }
                        .padding(vertical = 4.dp)
                        .testTag("bookmark_new_folder_toggle")
                ) {
                    RadioButton(selected = creatingNewFolder, onClick = { creatingNewFolder = true })
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.folder_new), style = MaterialTheme.typography.bodyMedium)
                }

                if (creatingNewFolder) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text(stringResource(R.string.folder_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bookmark_new_folder_input")
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.bookmark_desc_hint)) },
                    modifier = Modifier.fillMaxWidth().testTag("bookmark_description_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        if (creatingNewFolder) null else selectedFolderId,
                        if (creatingNewFolder) newFolderName else null,
                        description
                    )
                },
                enabled = !creatingNewFolder || newFolderName.isNotBlank(),
                modifier = Modifier.testTag("bookmark_confirm_btn")
            ) {
                Icon(Icons.Outlined.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun ShareCardDialog(
    selectedRange: SelectedAyahRange,
    state: ActiveActionSheet.ShareCard,
    onSelectTheme: (ShareCardTheme) -> Unit,
    onShare: (ShareCardTheme) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val previewBg = when (state.selectedTheme) {
        ShareCardTheme.LIGHT -> androidx.compose.ui.graphics.Color(0xFFF8F4E9)
        ShareCardTheme.DARK -> androidx.compose.ui.graphics.Color(0xFF080A08)
        ShareCardTheme.PAPER -> androidx.compose.ui.graphics.Color(0xFFF3EBDC)
        ShareCardTheme.CALM_GREEN -> androidx.compose.ui.graphics.Color(0xFFEBF2E4)
    }
    val previewText = when (state.selectedTheme) {
        ShareCardTheme.DARK -> androidx.compose.ui.graphics.Color(0xFFE9E1D2)
        ShareCardTheme.CALM_GREEN -> androidx.compose.ui.graphics.Color(0xFF213119)
        else -> androidx.compose.ui.graphics.Color(0xFF25251F)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_card_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShareCardTheme.entries.forEach { cardTheme ->
                        FilterChip(
                            selected = state.selectedTheme == cardTheme,
                            onClick = { onSelectTheme(cardTheme) },
                            label = { Text(cardTheme.labelResName, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f).testTag("share_theme_${cardTheme.name}")
                        )
                    }
                }

                // Live Preview of Card Style
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(previewBg)
                        .border(1.5.dp, colors.accentGreen, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = selectedRange.arabicReferenceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentGreen
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = selectedRange.ayahs.joinToString(" ") {
                            "${it.textUthmani} ﴿${it.ayahNumber.toArabicIndicDigits()}﴾"
                        },
                        style = TextStyle(
                            fontFamily = UthmaniQuranFamily,
                            fontSize = 18.sp,
                            lineHeight = 30.sp,
                            color = previewText,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 6
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "تطبيق مشكاة للقرآن الكريم",
                        style = MaterialTheme.typography.labelSmall,
                        color = previewText.copy(alpha = 0.65f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onShare(state.selectedTheme) },
                modifier = Modifier.testTag("share_card_confirm_btn")
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.share_now))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorBottomSheet(
    selectedRange: SelectedAyahRange,
    state: ActiveActionSheet.NoteEditor,
    onSaveNote: (text: String, editingId: Long?) -> Unit,
    onStartEdit: (AyahNoteEntity) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMishkahColors.current
    var noteInput by remember(state.editingNote) {
        mutableStateOf(state.editingNote?.noteText ?: "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.pageBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("note_editor_sheet")
        ) {
            Text(
                text = if (state.editingNote != null) stringResource(R.string.note_title_edit) else stringResource(R.string.note_title_add),
                style = MaterialTheme.typography.titleLarge,
                color = colors.mushafText
            )
            Text(
                text = selectedRange.arabicReferenceLabel,
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentGreen
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text(stringResource(R.string.note_hint)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("note_text_input")
            )

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        onSaveNote(noteInput, state.editingNote?.id)
                        noteInput = ""
                    },
                    enabled = noteInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                    modifier = Modifier.testTag("note_save_btn")
                ) {
                    Text(stringResource(R.string.save))
                }
            }

            if (state.existingNotes.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.4f))
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ملاحظات هذه الآية (${state.existingNotes.size.toArabicIndicDigits()})",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.mushafText
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                ) {
                    items(state.existingNotes, key = { it.id }) { note ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.secondarySurface)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = note.noteText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mushafText,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onStartEdit(note) }, modifier = Modifier.testTag("note_edit_btn_${note.id}")) {
                                Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit), tint = colors.accentGreen)
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }, modifier = Modifier.testTag("note_delete_btn_${note.id}")) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = colors.mutedText)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordMeaningsBottomSheet(
    state: ActiveActionSheet.WordMeanings,
    selectedRange: SelectedAyahRange,
    onDismiss: () -> Unit
) {
    val colors = LocalMishkahColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.pageBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("word_meanings_bottom_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.word_meanings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.mushafText
                    )
                    Text(
                        text = selectedRange.arabicReferenceLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentGreen
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            }

            Text(
                text = "المصدر المعتمد: السراج في بيان غريب القرآن — د. محمد بن عبد العزيز الخضيري",
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedText,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.4f))

            if (state.isLoading) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                ) {
                    CircularProgressIndicator(color = colors.accentGreen)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .padding(vertical = 12.dp)
                ) {
                    items(state.groups, key = { it.ayah.id }) { group ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondarySurface)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "${group.ayah.textUthmani} ﴿${group.ayah.ayahNumber.toArabicIndicDigits()}﴾",
                                style = TextStyle(
                                    fontFamily = UthmaniQuranFamily,
                                    fontSize = 19.sp,
                                    lineHeight = 32.sp,
                                    color = colors.mushafText
                                )
                            )
                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.3f))
                            Spacer(Modifier.height(8.dp))
                            if (group.entries.isEmpty()) {
                                Text(
                                    text = "ألفاظ هذه الآية واضحة الدلالة ولم تُدرج لها مفردات غريبة مستقلة في كتاب السراج.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mutedText
                                )
                            } else {
                                group.entries.forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "«${entry.kalima}»: ",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.accentGreen
                                        )
                                        Text(
                                            text = entry.meaningText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.mushafText,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

