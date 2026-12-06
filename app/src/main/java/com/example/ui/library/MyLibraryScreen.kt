package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.bookmarks.BookmarksScreen
import com.example.ui.notes.NotesScreen
import com.example.ui.theme.LocalMishkahColors
import java.util.Locale

@Composable
fun MyLibraryScreen(
    container: AppContainer,
    initialSection: Int = 0,
    sectionRequestKey: Int = 0,
    onOpenMushafRange: (page: Int, startAyahId: Int, endAyahId: Int) -> Unit,
    onOpenMushafPage: (page: Int) -> Unit,
    onStartRecitationRange: (surahId: Int, startAyah: Int, endAyah: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    var selectedSection by remember { mutableIntStateOf(initialSection) }

    LaunchedEffect(initialSection, sectionRequestKey) {
        selectedSection = initialSection
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("my_library_screen")
    ) {
        Text(
            text = stringResource(R.string.nav_my_library),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.mushafText
        )
        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            listOf(
                0 to "العلامات",
                1 to "الملاحظات",
                2 to "الحفظ والمراجعة",
                3 to "الختمة",
                4 to "سجل التسميع"
            ).forEach { (idx, title) ->
                FilterChip(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    label = { Text(title) },
                    modifier = Modifier.testTag("library_tab_$idx")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (selectedSection) {
            0 -> BookmarksScreen(
                bookmarkRepository = container.bookmarkRepository,
                onOpenBookmark = onOpenMushafRange,
                modifier = Modifier.weight(1f)
            )
            1 -> NotesScreen(
                noteRepository = container.ayahNoteRepository,
                onOpenNoteLocation = onOpenMushafRange,
                modifier = Modifier.weight(1f)
            )
            2 -> MemorizationPanel(
                container = container,
                onOpenMushaf = onOpenMushafRange,
                onStartRecitation = onStartRecitationRange,
                modifier = Modifier.weight(1f)
            )
            3 -> KhatmahPanel(
                container = container,
                onOpenPage = onOpenMushafPage,
                modifier = Modifier.weight(1f)
            )
            else -> RecitationHistoryPanel(
                container = container,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RecitationHistoryPanel(
    container: AppContainer,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val sessions by container.recitationRepository.observeAllSessions().collectAsStateWithLifecycle(initialValue = emptyList())
    val recentMistakes by container.recitationRepository.observeRecentMistakes(30).collectAsStateWithLifecycle(initialValue = emptyList())

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize().testTag("recitation_history_panel")
    ) {
        item {
            Text("جلسات التسميع السابقة (${sessions.size.toArabicIndicDigits()})", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
        }
        if (sessions.isEmpty()) {
            item {
                Text(
                    text = "لا توجد جلسات تسميع مسجلة بعد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText
                )
            }
        } else {
            items(sessions, key = { it.id }) { s ->
                val pct = String.format(Locale("ar"), "%.1f%%", s.accuracyPercent)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondarySurface)
                        .padding(14.dp)
                ) {
                    Text(
                        text = "سورة ${s.surahName} (${s.startAyahNumber.toArabicIndicDigits()} - ${s.endAyahNumber.toArabicIndicDigits()})",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.mushafText
                    )
                    Text(
                        text = "${s.verdictLabel} • الدقة: $pct • ${s.modeLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentGreen
                    )
                }
            }
        }

        if (recentMistakes.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("أبرز الأخطاء السابقة للمراجعة", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
            }
            items(recentMistakes, key = { "err_${it.id}" }) { err ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.secondarySurface)
                        .padding(12.dp)
                ) {
                    Text(
                        text = "آية ${err.ayahNumber.toArabicIndicDigits()} • ${err.errorType}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentGreen
                    )
                    if (err.expectedWord.isNotBlank()) {
                        Text(
                            text = "الكلمة المتوقعة: ${err.expectedWord}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mushafText
                        )
                    }
                }
            }
        }
    }
}
