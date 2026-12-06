package com.example.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.example.data.local.user.AyahNoteEntity
import com.example.data.repository.AyahNoteRepository
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import kotlinx.coroutines.launch

@Composable
fun NotesScreen(
    noteRepository: AyahNoteRepository,
    onOpenNoteLocation: (pageNumber: Int, startAyahId: Int, endAyahId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val notes by noteRepository.observeAllNotes().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var editingNote by remember { mutableStateOf<AyahNoteEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("notes_screen")
    ) {
        Text(
            text = stringResource(R.string.nav_notes),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.mushafText
        )
        Spacer(Modifier.height(10.dp))

        if (notes.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = colors.mutedText,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "لا توجد ملاحظات شخصية بعد.\nحدد أي آية أو مجموعة آيات واختر «إضافة ملاحظة».",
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
                items(notes, key = { it.id }) { note ->
                    val rangeLabel = if (note.startAyahId == note.endAyahId) {
                        "آية ${note.startAyahNumber.toArabicIndicDigits()}"
                    } else {
                        "الآيات ${note.startAyahNumber.toArabicIndicDigits()} - ${note.endAyahNumber.toArabicIndicDigits()}"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondarySurface)
                            .clickable {
                                onOpenNoteLocation(note.pageNumber, note.startAyahId, note.endAyahId)
                            }
                            .padding(14.dp)
                            .testTag("note_card_${note.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "سورة ${note.surahName} • $rangeLabel (ص ${note.pageNumber.toArabicIndicDigits()})",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accentGreen,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { editingNote = note }) {
                                Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit), tint = colors.accentGreen)
                            }
                            IconButton(onClick = { scope.launch { noteRepository.deleteNote(note.id) } }) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = colors.mutedText)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = note.noteText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.mushafText
                        )
                    }
                }
            }
        }
    }

    val target = editingNote
    if (target != null) {
        var text by remember(target.id) { mutableStateOf(target.noteText) }
        AlertDialog(
            onDismissRequest = { editingNote = null },
            title = { Text(stringResource(R.string.note_title_edit)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch { noteRepository.updateNote(target.id, text) }
                        editingNote = null
                    },
                    enabled = text.isNotBlank()
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
