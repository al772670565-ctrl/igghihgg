package com.example.ui.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.example.domain.model.Ayah
import com.example.domain.model.MushafLineItem
import com.example.domain.model.MushafPageData
import com.example.domain.model.toArabicIndicDigits
import com.example.recitation.RecitationWordStatus
import com.example.selection.AyahSelectionHandlesOverlay
import com.example.selection.AyahSelectionHighlightLayer
import com.example.selection.SelectedAyahRange
import com.example.selection.SelectionVisualAnchor
import com.example.selection.WordVisualBounds
import com.example.selection.computeSelectionLineRects
import com.example.selection.computeSelectionVisualAnchor
import com.example.selection.hitTestAyahId
import com.example.ui.theme.LocalMishkahColors

/**
 * Renders a single KFGQPC V2 (1421H) Mushaf page:
 * - Every line strictly built from QUL layout rows (page_number, line_number, line_type, is_centered, first_word_id, last_word_id)
 * - Dedicated QPC V2 glyph font per page (p1.ttf..p604.ttf)
 * - Non-centered lines stretch edge-to-edge with 8.dp horizontal margins
 * - Font size calculated from widest line + available height (no clipping, no wrapping, no scrolling, no letter spacing)
 * - Pages 1 & 2 centered and closely spaced in the vertical middle
 * - Surah headers rendered from surah-name-v4.ttf + ligatures.json with uniform frame & size
 * - Basmalah rendered from Ayah 1:1 words in p1.ttf without ayah number
 */
@Composable
fun MushafPageCanvas(
    pageData: MushafPageData,
    selectedRange: SelectedAyahRange?,
    notedAyahIds: Set<Int>,
    isPageBookmarked: Boolean,
    showKhatmahToggle: Boolean = false,
    isPageKhatmahRead: Boolean = false,
    onToggleKhatmahRead: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenIndex: () -> Unit = {},
    recitationWordStatuses: Map<Pair<Int, Int>, RecitationWordStatus> = emptyMap(),
    onTogglePageBookmark: () -> Unit,
    onLongPressAyah: (Ayah) -> Unit,
    onDragToAyahId: (Int) -> Unit,
    onDragStartHandleToAyahId: (Int) -> Unit,
    onDragEndHandleToAyahId: (Int) -> Unit,
    onDragFinished: () -> Unit,
    onTapOutsideSelection: () -> Unit,
    onSelectionAnchorChanged: (SelectionVisualAnchor?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalMishkahColors.current
    val ayahById = remember(pageData.ayahsOnPage) { pageData.ayahsOnPage.associateBy { it.id } }

    val pageTypeface = remember(context, pageData.pageNumber) {
        QpcV2FontManager.getPageTypeface(context, pageData.pageNumber)
    }
    val pageFontFamily = remember(context, pageData.pageNumber) {
        QpcV2FontManager.getPageFontFamily(context, pageData.pageNumber)
    }
    val p1Typeface = remember(context) {
        QpcV2FontManager.getPageTypeface(context, 1)
    }
    val surahTypeface = remember(context) {
        QpcV2FontManager.getSurahNamesTypeface(context)
    }
    val ligatureChars = remember(context) {
        QpcV2FontManager.getLigatureCharsMap(context)
    }

    var pageRootCoords by remember(pageData.pageNumber) { mutableStateOf<LayoutCoordinates?>(null) }
    val lineBoundsMap = remember(pageData.pageNumber) { mutableStateMapOf<Int, List<WordVisualBounds>>() }

    val allWordBounds = remember(lineBoundsMap.toMap()) {
        lineBoundsMap.entries
            .sortedBy { it.key }
            .flatMap { it.value }
    }

    val currentAnchor = remember(allWordBounds, selectedRange) {
        val rects = computeSelectionLineRects(allWordBounds, selectedRange)
        computeSelectionVisualAnchor(rects)
    }
    onSelectionAnchorChanged(currentAnchor)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(vertical = 4.dp)
            .testTag("mushaf_page_${pageData.pageNumber}")
    ) {
        // Top Mushaf Metadata Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "الجزء ${pageData.juzNumber.toArabicIndicDigits()}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedText
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isPageBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "حفظ الصفحة",
                    tint = if (isPageBookmarked) colors.accentGreen else colors.mutedText,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePageBookmark)
                        .padding(3.dp)
                        .testTag("page_bookmark_icon")
                )
                if (showKhatmahToggle) {
                    Text(
                        text = if (isPageKhatmahRead) "✓ مقروءة" else "تحديد مقروءة",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPageKhatmahRead) colors.accentGreen else colors.mutedText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPageKhatmahRead) colors.surahBannerBg else colors.secondarySurface)
                            .clickable(onClick = onToggleKhatmahRead)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("page_khatmah_toggle")
                    )
                }
            }

            Text(
                text = pageData.primarySurah?.nameArabic ?: "",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedText
            )
        }

        // Main Mushaf Lines Body with 8.dp edge-to-edge horizontal margin
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .onGloballyPositioned { pageRootCoords = it }
                .pointerInput(pageData.pageNumber, selectedRange) {
                    detectTapGestures(
                        onTap = {
                            if (selectedRange != null) {
                                onTapOutsideSelection()
                            }
                        }
                    )
                }
                .pointerInput(pageData.pageNumber, allWordBounds) {
                    var activeDragPos = Offset.Zero
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            activeDragPos = startOffset
                            val hitId = hitTestAyahId(startOffset, allWordBounds)
                            val hitAyah = hitId?.let { ayahById[it] }
                            if (hitAyah != null) {
                                onLongPressAyah(hitAyah)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            activeDragPos += dragAmount
                            val hitId = hitTestAyahId(activeDragPos, allWordBounds)
                            if (hitId != null) {
                                onDragToAyahId(hitId)
                            }
                        },
                        onDragEnd = { onDragFinished() },
                        onDragCancel = { onDragFinished() }
                    )
                }
        ) {
            val availableWidthPx = with(density) { maxWidth.toPx() }
            val availableHeightPx = with(density) { maxHeight.toPx() }
            val typo = remember(
                pageData.pageNumber,
                pageData.lines,
                availableWidthPx,
                availableHeightPx,
                density.density
            ) {
                QpcV2FontManager.computePageTypographyPx(
                    pageNumber = pageData.pageNumber,
                    lines = pageData.lines,
                    availableWidthPx = availableWidthPx,
                    availableHeightPx = availableHeightPx,
                    density = density.density,
                    pageTypeface = pageTypeface,
                    p1Typeface = p1Typeface,
                    surahTypeface = surahTypeface,
                    ligatureChars = ligatureChars
                )
            }

            val fontSizeSp = with(density) { typo.fontSizePx.toSp() }
            val lineHeightSp = with(density) { typo.lineHeightPx.toSp() }
            val slotHeightDp = with(density) { typo.slotHeightPx.toDp() }
            val fixedGapDp = with(density) { typo.fixedLineGapPx.toDp() }
            val surahHeaderHeightDp = with(density) { typo.surahHeaderHeightPx.toDp() }
            val surahHeaderFontSp = with(density) { typo.surahHeaderFontSizePx.toSp() }
            val basmalahFontSp = with(density) { typo.basmalahFontSizePx.toSp() }
            val centeredWordGapDp = with(density) { (typo.fontSizePx * 0.14f).toDp() }

            // Highlight Layer behind Quran text
            AyahSelectionHighlightLayer(
                wordBounds = allWordBounds,
                selectedRange = selectedRange
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    verticalArrangement = if (typo.isCenteredGroupedPage) {
                        Arrangement.spacedBy(fixedGapDp, Alignment.CenterVertically)
                    } else {
                        Arrangement.Top
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    for (lineItem in pageData.lines) {
                        when (lineItem) {
                            is MushafLineItem.SurahHeaderLine -> {
                                val rowH = if (typo.isCenteredGroupedPage) surahHeaderHeightDp else slotHeightDp
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(rowH)
                                ) {
                                    SurahHeaderBanner(
                                        surah = lineItem.surah,
                                        bannerHeightDp = surahHeaderHeightDp,
                                        fontSize = surahHeaderFontSp
                                    )
                                }
                            }

                            is MushafLineItem.BasmalahLine -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(slotHeightDp)
                                ) {
                                    BasmalahLineView(
                                        words = lineItem.words,
                                        fontSize = basmalahFontSp,
                                        lineHeight = lineHeightSp,
                                        lineNumber = lineItem.lineNumber
                                    )
                                }
                            }

                            is MushafLineItem.WordsLine -> {
                                val hasNoteOnLine = lineItem.words.any { it.isEndMarker && it.ayahId in notedAyahIds }
                                MushafWordsLineRow(
                                    lineItem = lineItem,
                                    pageFontFamily = pageFontFamily,
                                    fontSize = fontSizeSp,
                                    lineHeight = lineHeightSp,
                                    centeredWordGapDp = centeredWordGapDp,
                                    showNoteIndicator = hasNoteOnLine,
                                    recitationWordStatuses = recitationWordStatuses,
                                    pageRootCoords = pageRootCoords,
                                    onLineBoundsMeasured = { bounds ->
                                        lineBoundsMap[lineItem.lineNumber] = bounds
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(slotHeightDp)
                                )
                            }
                        }
                    }
                }
            }

            // Draggable Start/End Selection Handles on top
            AyahSelectionHandlesOverlay(
                wordBounds = allWordBounds,
                selectedRange = selectedRange,
                onDragStartHandleToPoint = { pt ->
                    hitTestAyahId(pt, allWordBounds)?.let(onDragStartHandleToAyahId)
                },
                onDragEndHandleToPoint = { pt ->
                    hitTestAyahId(pt, allWordBounds)?.let(onDragEndHandleToAyahId)
                },
                onHandleDragFinished = onDragFinished
            )
        }

        // Bottom Mushaf Metadata Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "الحزب ${pageData.hizbNumber.toArabicIndicDigits()}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedText
            )
            Text(
                text = pageData.pageNumber.toArabicIndicDigits(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.mushafText
            )
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

@Composable
private fun MushafWordsLineRow(
    lineItem: MushafLineItem.WordsLine,
    pageFontFamily: androidx.compose.ui.text.font.FontFamily,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    centeredWordGapDp: androidx.compose.ui.unit.Dp,
    showNoteIndicator: Boolean,
    recitationWordStatuses: Map<Pair<Int, Int>, RecitationWordStatus>,
    pageRootCoords: LayoutCoordinates?,
    onLineBoundsMeasured: (List<WordVisualBounds>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val recordedCoords = remember(lineItem.lineNumber, lineItem.words) { HashMap<Int, LayoutCoordinates>(lineItem.words.size) }
    val lastPublishedRects = remember(lineItem.lineNumber, lineItem.words) { HashMap<Int, Rect>(lineItem.words.size) }

    fun recomputeLineBounds() {
        val root = pageRootCoords ?: return
        if (!root.isAttached || recordedCoords.size < lineItem.words.size) return
        var changed = false
        val measured = ArrayList<WordVisualBounds>(lineItem.words.size)
        for (w in lineItem.words) {
            val coords = recordedCoords[w.id] ?: return
            if (!coords.isAttached) return
            val topLeft = root.localPositionOf(coords, Offset.Zero)
            val sz = coords.size
            val rect = Rect(
                left = topLeft.x,
                top = topLeft.y,
                right = topLeft.x + sz.width.toFloat().coerceAtLeast(4f),
                bottom = topLeft.y + sz.height.toFloat().coerceAtLeast(4f)
            )
            if (lastPublishedRects[w.id] != rect) {
                lastPublishedRects[w.id] = rect
                changed = true
            }
            measured.add(WordVisualBounds(w, rect))
        }
        if (changed) {
            onLineBoundsMeasured(measured)
        }
    }

    SideEffect {
        recomputeLineBounds()
    }

    val arrangement = when {
        lineItem.isCentered -> Arrangement.spacedBy(centeredWordGapDp, Alignment.CenterHorizontally)
        lineItem.words.size > 1 -> Arrangement.SpaceBetween
        else -> Arrangement.Start
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = arrangement,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mushaf_line_${lineItem.lineNumber}")
        ) {
            for (word in lineItem.words) {
                val status = recitationWordStatuses[word.ayahId to word.positionInAyah]
                val wordColor = when (status) {
                    RecitationWordStatus.VERIFIED_GREEN -> Color(0xFF2E7D32)
                    RecitationWordStatus.CONFIRMED_ERROR_RED -> Color(0xFFC62828)
                    RecitationWordStatus.UNCERTAIN_ORANGE -> Color(0xFFD97706)
                    else -> colors.mushafText
                }

                Text(
                    text = word.textQpcV2,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    style = TextStyle(
                        fontFamily = pageFontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = wordColor,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    modifier = Modifier
                        .alignByBaseline()
                        .onGloballyPositioned { coords ->
                            recordedCoords[word.id] = coords
                            recomputeLineBounds()
                        }
                )
            }
        }

        if (showNoteIndicator) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = "توجد ملاحظة شخصية",
                tint = colors.noteIndicator,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(12.dp)
                    .background(colors.surahBannerBg, RoundedCornerShape(3.dp))
                    .testTag("ayah_note_indicator_line_${lineItem.lineNumber}")
            )
        }
    }
}
