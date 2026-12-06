package com.example.ui.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Ayah
import com.example.domain.model.MushafLineItem
import com.example.domain.model.MushafPageData
import com.example.domain.model.MushafWord
import com.example.domain.model.toArabicIndicDigits
import com.example.selection.AyahSelectionHandlesOverlay
import com.example.selection.AyahSelectionHighlightLayer
import com.example.selection.SelectedAyahRange
import com.example.selection.SelectionVisualAnchor
import com.example.selection.WordVisualBounds
import com.example.selection.computeSelectionLineRects
import com.example.selection.computeSelectionVisualAnchor
import com.example.selection.hitTestAyahId
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.UthmaniQuranFamily
import kotlin.math.max
import kotlin.math.min

private data class BuiltLineText(
    val text: String,
    val wordSpans: List<Triple<MushafWord, Int, Int>>
)

private fun buildLineTextAndSpans(words: List<MushafWord>): BuiltLineText {
    val sb = StringBuilder()
    val spans = ArrayList<Triple<MushafWord, Int, Int>>(words.size)
    words.forEachIndexed { idx, w ->
        if (idx > 0) {
            sb.append(if (w.isEndMarker) '\u00A0' else ' ')
        }
        val start = sb.length
        sb.append(w.textQpcHafs)
        val end = sb.length
        spans.add(Triple(w, start, end))
    }
    return BuiltLineText(sb.toString(), spans)
}

/**
 * Renders a single authentic 15-line Madani Mushaf page with:
 * - Uncluttered top/bottom metadata matching traditional print & Attachment 1
 * - Fixed line-by-line word placement (zero TextFlow re-wrapping)
 * - Word-level bounds tracking for Smart Ayah Selection, highlights, and handles
 * - Subtle note indicator for ayahs containing local notes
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
    recitationWordStatuses: Map<Pair<Int, Int>, com.example.recitation.RecitationWordStatus> = emptyMap(),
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
    val colors = LocalMishkahColors.current
    val ayahById = remember(pageData.ayahsOnPage) { pageData.ayahsOnPage.associateBy { it.id } }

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
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("mushaf_page_${pageData.pageNumber}")
    ) {
        // Top Mushaf Metadata Row (RTL: Juz on Right, subtle utility icons in Center, Surah on Left)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp)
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

        // Main 15-line Mushaf Body Container with Word-Level Selection Overlay
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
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
            val isFatihaOrBaqarahStart = pageData.pageNumber == 1 || pageData.pageNumber == 2
            val totalSlots = if (isFatihaOrBaqarahStart) 9 else 15
            val slotHeightDp = maxHeight / totalSlots

            // Compute comfortable font size proportional to available width & slot height
            // without reflowing words across lines.
            val widthScaledSp = (maxWidth.value / 17.2f)
            val heightScaledSp = (slotHeightDp.value * 0.56f)
            val baseFontSize: TextUnit = min(widthScaledSp, heightScaledSp).coerceIn(17.5f, 26f).sp
            val lineHeightSp: TextUnit = (slotHeightDp.value * 0.88f).coerceAtLeast(baseFontSize.value * 1.28f).sp

            // Highlight Layer behind Quran text
            AyahSelectionHighlightLayer(
                wordBounds = allWordBounds,
                selectedRange = selectedRange
            )

            // 15 Fixed Mushaf Lines
            Column(
                verticalArrangement = if (isFatihaOrBaqarahStart) Arrangement.Center else Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                for (lineItem in pageData.lines) {
                    when (lineItem) {
                        is MushafLineItem.SurahHeaderLine -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(slotHeightDp)
                            ) {
                                SurahHeaderBanner(surah = lineItem.surah)
                            }
                        }

                        is MushafLineItem.BasmalahLine -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(slotHeightDp)
                            ) {
                                BasmalahLineView()
                            }
                        }

                        is MushafLineItem.WordsLine -> {
                            val hasNoteOnLine = lineItem.words.any { it.isEndMarker && it.ayahId in notedAyahIds }
                            MushafWordsLineRow(
                                lineItem = lineItem,
                                fontSize = baseFontSize,
                                lineHeight = lineHeightSp,
                                showNoteIndicator = hasNoteOnLine,
                                recitationWordStatuses = recitationWordStatuses,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(slotHeightDp),
                                onLineBoundsMeasured = { bounds ->
                                    lineBoundsMap[lineItem.lineNumber] = bounds
                                },
                                pageRootCoordsProvider = { pageRootCoords }
                            )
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

        // Bottom Mushaf Metadata Row (RTL: Hizb on Right, Page Number in Center)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp)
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
    fontSize: TextUnit,
    lineHeight: TextUnit,
    showNoteIndicator: Boolean,
    recitationWordStatuses: Map<Pair<Int, Int>, com.example.recitation.RecitationWordStatus>,
    pageRootCoordsProvider: () -> LayoutCoordinates?,
    onLineBoundsMeasured: (List<WordVisualBounds>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val built = remember(lineItem.words) { buildLineTextAndSpans(lineItem.words) }
    val annotatedLine = remember(built, recitationWordStatuses, colors.mushafText) {
        if (recitationWordStatuses.isEmpty()) {
            AnnotatedString(built.text)
        } else {
            buildAnnotatedString {
                var cursor = 0
                built.wordSpans.forEach { (word, start, end) ->
                    if (start > cursor) {
                        append(built.text.substring(cursor, start))
                    }
                    val status = recitationWordStatuses[word.ayahId to word.positionInAyah]
                    val spanColor = when (status) {
                        com.example.recitation.RecitationWordStatus.VERIFIED_GREEN -> androidx.compose.ui.graphics.Color(0xFF2E7D32)
                        com.example.recitation.RecitationWordStatus.CONFIRMED_ERROR_RED -> androidx.compose.ui.graphics.Color(0xFFC62828)
                        com.example.recitation.RecitationWordStatus.UNCERTAIN_ORANGE -> androidx.compose.ui.graphics.Color(0xFFD97706)
                        else -> colors.mushafText
                    }
                    if (status != null && status != com.example.recitation.RecitationWordStatus.PENDING_GRAY) {
                        withStyle(SpanStyle(color = spanColor)) {
                            append(built.text.substring(start, end))
                        }
                    } else {
                        append(built.text.substring(start, end))
                    }
                    cursor = end
                }
                if (cursor < built.text.length) append(built.text.substring(cursor))
            }
        }
    }
    var textCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    fun recomputeBounds() {
        val layout = lastLayout ?: return
        val tc = textCoords ?: return
        val root = pageRootCoordsProvider() ?: return
        if (!tc.isAttached || !root.isAttached) return
        val offsetInPage = root.localPositionOf(tc, Offset.Zero)
        val lineTop = layout.getLineTop(0)
        val lineBottom = layout.getLineBottom(0)
        val measured = built.wordSpans.mapNotNull { (word, start, end) ->
            if (start >= end || end > built.text.length) return@mapNotNull null
            val x1 = runCatching { layout.getHorizontalPosition(start, usePrimaryDirection = true) }.getOrNull()
                ?: return@mapNotNull null
            val x2 = runCatching { layout.getHorizontalPosition(end, usePrimaryDirection = true) }.getOrNull()
                ?: return@mapNotNull null
            val left = min(x1, x2) + offsetInPage.x
            val right = max(x1, x2) + offsetInPage.x
            val top = lineTop + offsetInPage.y
            val bottom = lineBottom + offsetInPage.y
            WordVisualBounds(
                word = word,
                rect = Rect(left, top, max(left + 4f, right), max(top + 4f, bottom))
            )
        }
        onLineBoundsMeasured(measured)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Text(
            text = annotatedLine,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = UthmaniQuranFamily,
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = colors.mushafText,
                textAlign = TextAlign.Center,
                textDirection = TextDirection.Rtl
            ),
            onTextLayout = { result ->
                lastLayout = result
                recomputeBounds()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (lineItem.isCentered) 10.dp else 2.dp)
                .onGloballyPositioned { coords ->
                    textCoords = coords
                    recomputeBounds()
                }
                .testTag("mushaf_line_${lineItem.lineNumber}")
        )

        if (showNoteIndicator) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = "توجد ملاحظة شخصية",
                tint = colors.noteIndicator,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(14.dp)
                    .background(colors.surahBannerBg, RoundedCornerShape(4.dp))
                    .testTag("ayah_note_indicator_line_${lineItem.lineNumber}")
            )
        }
    }
}
