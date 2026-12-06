package com.example.ui.mushaf

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.MushafPageData
import com.example.domain.model.toArabicIndicDigits
import com.example.selection.FloatingAyahToolbar
import com.example.selection.SelectionVisualAnchor
import com.example.ui.theme.LocalMishkahColors

@Composable
fun MushafScreen(
    viewModel: MushafViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenIndex: () -> Unit = {},
    onStartRecitationForSurah: (surahId: Int, startAyahNumber: Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val selectionState by viewModel.selectionState.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val activeSheet by viewModel.activeSheet.collectAsStateWithLifecycle()
    val bookmarkFolders by viewModel.bookmarkFolders.collectAsStateWithLifecycle()
    val allNotes by viewModel.allNotes.collectAsStateWithLifecycle()
    val activeKhatmah by viewModel.activeKhatmah.collectAsStateWithLifecycle()
    val khatmahMarkedPages by viewModel.khatmahMarkedPages.collectAsStateWithLifecycle()

    val view = LocalView.current
    DisposableEffect(prefs.keepScreenOn, view) {
        val window = (view.context as? Activity)?.window
        if (prefs.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val pagerState = rememberPagerState(
        initialPage = (currentPage - 1).coerceIn(0, 603),
        pageCount = { 604 }
    )

    LaunchedEffect(currentPage) {
        val targetIdx = (currentPage - 1).coerceIn(0, 603)
        if (pagerState.currentPage != targetIdx) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        viewModel.onPageVisible(pagerState.currentPage + 1)
    }

    val notedAyahIds = remember(allNotes, prefs.showReadingIndicators) {
        if (!prefs.showReadingIndicators) emptySet()
        else buildSet {
            allNotes.forEach { n ->
                for (id in n.startAyahId..n.endAyahId) add(id)
            }
        }
    }

    var mushafContainerSize by remember { mutableStateOf(IntSize.Zero) }
    var selectionAnchor by remember { mutableStateOf<SelectionVisualAnchor?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // Subtle compact utility strip for Index, Search, and Page Recitation
        val colors = LocalMishkahColors.current
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.pageBackground)
                .padding(horizontal = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenIndex,
                    modifier = Modifier.size(40.dp).testTag("mushaf_open_index_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.FormatListBulleted,
                        contentDescription = "فهرس المصحف",
                        tint = colors.accentGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.size(40.dp).testTag("mushaf_open_search_btn")
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = "البحث",
                        tint = colors.accentGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = "صفحة ${currentPage.toArabicIndicDigits()}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedText
            )

            IconButton(
                onClick = {
                    val range = selectionState.activeRange
                    if (range != null) {
                        onStartRecitationForSurah(range.ayahs.first().surahId, range.ayahs.first().ayahNumber)
                    } else {
                        onStartRecitationForSurah(prefs.lastSurahId, prefs.lastAyahNumber)
                    }
                },
                modifier = Modifier.size(40.dp).testTag("mushaf_start_recitation_btn")
            ) {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = "تسميع هذا الموضع",
                    tint = colors.accentGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AudioMiniPlayerBar(
            audioState = audioState,
            onTogglePlayPause = viewModel::toggleAudioPlayPause,
            onCycleSpeed = viewModel::cycleAudioSpeed,
            onStop = viewModel::stopAudio
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { mushafContainerSize = it }
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !selectionState.isDraggingSelection,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("mushaf_horizontal_pager")
            ) { pageIndex ->
                val pageNumber = pageIndex + 1
                val pageData by produceState<MushafPageData?>(initialValue = null, key1 = pageNumber) {
                    value = viewModel.loadPage(pageNumber)
                }

                val data = pageData
                if (data == null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CircularProgressIndicator(color = LocalMishkahColors.current.accentGreen)
                    }
                } else {
                    MushafPageCanvas(
                        pageData = data,
                        selectedRange = selectionState.activeRange,
                        notedAyahIds = notedAyahIds,
                        isPageBookmarked = false,
                        showKhatmahToggle = activeKhatmah != null,
                        isPageKhatmahRead = pageNumber in khatmahMarkedPages,
                        onToggleKhatmahRead = { viewModel.toggleKhatmahPageRead(pageNumber) },
                        onOpenSearch = onOpenSearch,
                        onOpenIndex = onOpenIndex,
                        onTogglePageBookmark = {
                            val firstAyah = data.ayahsOnPage.firstOrNull()
                            if (firstAyah != null) {
                                viewModel.selectionManager.startLongPressSelection(firstAyah)
                                viewModel.onSaveBookmarkClicked()
                            }
                        },
                        onLongPressAyah = { ayah ->
                            viewModel.selectionManager.startLongPressSelection(ayah)
                        },
                        onDragToAyahId = { targetId ->
                            viewModel.selectionManager.updateDragFocusAyah(targetId)
                        },
                        onDragStartHandleToAyahId = { newStartId ->
                            viewModel.selectionManager.adjustStartAyah(newStartId)
                        },
                        onDragEndHandleToAyahId = { newEndId ->
                            viewModel.selectionManager.adjustEndAyah(newEndId)
                        },
                        onDragFinished = {
                            viewModel.selectionManager.finishDrag()
                        },
                        onTapOutsideSelection = {
                            viewModel.selectionManager.clearSelection()
                        },
                        onSelectionAnchorChanged = { anchor ->
                            if (pageIndex == pagerState.currentPage) {
                                selectionAnchor = anchor
                            }
                        }
                    )
                }
            }

            FloatingAyahToolbar(
                visible = selectionState.isToolbarVisible && selectionState.activeRange != null,
                selectedRange = selectionState.activeRange,
                anchor = selectionAnchor,
                containerSize = mushafContainerSize,
                onListenClick = viewModel::onListenClicked,
                onRepeatClick = viewModel::onRepeatClicked,
                onTafsirClick = viewModel::onTafsirClicked,
                onWordMeaningsClick = viewModel::onWordMeaningsClicked,
                onSaveClick = viewModel::onSaveBookmarkClicked,
                onReviewClick = viewModel::onReviewClicked,
                onCopyClick = viewModel::onCopyClicked,
                onShareClick = viewModel::onShareClicked,
                onAddNoteClick = viewModel::onAddNoteClicked,
                onExpandNextClick = { viewModel.selectionManager.expandToNextAyah() },
                onShrinkClick = { viewModel.selectionManager.shrinkFromEndAyah() }
            )
        }
    }

    val activeRange = selectionState.activeRange
    if (activeRange != null) {
        when (val sheet = activeSheet) {
            ActiveActionSheet.None -> Unit
            ActiveActionSheet.Repeat -> {
                RepeatSelectionDialog(
                    selectedRange = activeRange,
                    initialCount = prefs.defaultRepeatCount,
                    initialMoveToNext = prefs.moveToNextAfterRepeat,
                    onConfirm = viewModel::startRepeatPlayback,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            is ActiveActionSheet.Tafsir -> {
                TafsirBottomSheet(
                    state = sheet,
                    selectedRange = activeRange,
                    onSelectSource = viewModel::switchTafsirSource,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            is ActiveActionSheet.WordMeanings -> {
                WordMeaningsBottomSheet(
                    state = sheet,
                    selectedRange = activeRange,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            ActiveActionSheet.SaveBookmark -> {
                SaveBookmarkDialog(
                    selectedRange = activeRange,
                    folders = bookmarkFolders,
                    onSave = viewModel::saveBookmark,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            ActiveActionSheet.CopyOptions -> {
                CopyOptionsDialog(
                    selectedRange = activeRange,
                    onCopy = viewModel::copySelection,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            is ActiveActionSheet.ShareCard -> {
                ShareCardDialog(
                    selectedRange = activeRange,
                    state = sheet,
                    onSelectTheme = viewModel::selectShareCardTheme,
                    onShare = viewModel::executeShareCard,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
            is ActiveActionSheet.NoteEditor -> {
                NoteEditorBottomSheet(
                    selectedRange = activeRange,
                    state = sheet,
                    onSaveNote = viewModel::saveNote,
                    onStartEdit = viewModel::startEditingNote,
                    onDeleteNote = viewModel::deleteNote,
                    onDismiss = viewModel::dismissSheetPreserveSelection
                )
            }
        }
    }
}
