package com.example.selection

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.domain.model.MushafWord
import com.example.ui.theme.LocalMishkahColors
import kotlin.math.abs
import kotlin.math.roundToInt

data class WordVisualBounds(
    val word: MushafWord,
    val rect: Rect
)

data class SelectionVisualAnchor(
    val unionTop: Float,
    val unionBottom: Float,
    val centerX: Float
)

/**
 * Resolves which Ayah ID sits under a given page coordinate using real word layout bounds.
 */
fun hitTestAyahId(
    point: Offset,
    wordBounds: List<WordVisualBounds>
): Int? {
    if (wordBounds.isEmpty()) return null

    // Direct word hit with slight vertical/horizontal breathing room
    wordBounds.firstOrNull { wb ->
        val padded = wb.rect.inflate(6f)
        padded.contains(point)
    }?.let { return it.word.ayahId }

    // Same-line nearest word fallback (handles inter-word gaps cleanly without jumping lines)
    val sameLineCandidates = wordBounds.filter { wb ->
        point.y >= wb.rect.top - 14f && point.y <= wb.rect.bottom + 14f
    }
    if (sameLineCandidates.isNotEmpty()) {
        return sameLineCandidates.minByOrNull { wb ->
            val cx = (wb.rect.left + wb.rect.right) / 2f
            abs(point.x - cx)
        }?.word?.ayahId
    }

    return null
}

/**
 * Computes per-line highlight rectangles for the active selection by merging consecutive
 * selected words on the same line, preserving exact word & ayah boundaries without drawing
 * oversized full-width rectangles.
 */
fun computeSelectionLineRects(
    wordBounds: List<WordVisualBounds>,
    selectedRange: SelectedAyahRange?
): List<Rect> {
    if (selectedRange == null) return emptyList()
    val selectedWords = wordBounds.filter { selectedRange.containsAyah(it.word.ayahId) }
    if (selectedWords.isEmpty()) return emptyList()

    return selectedWords
        .groupBy { it.word.lineNumber }
        .values
        .map { lineWords ->
            val minLeft = lineWords.minOf { it.rect.left }
            val maxRight = lineWords.maxOf { it.rect.right }
            val minTop = lineWords.minOf { it.rect.top }
            val maxBottom = lineWords.maxOf { it.rect.bottom }
            Rect(
                left = (minLeft - 6f).coerceAtLeast(0f),
                top = (minTop + 2f).coerceAtLeast(0f),
                right = maxRight + 6f,
                bottom = maxBottom - 2f
            )
        }
}

fun computeSelectionVisualAnchor(rects: List<Rect>): SelectionVisualAnchor? {
    if (rects.isEmpty()) return null
    val top = rects.minOf { it.top }
    val bottom = rects.maxOf { it.bottom }
    val left = rects.minOf { it.left }
    val right = rects.maxOf { it.right }
    return SelectionVisualAnchor(
        unionTop = top,
        unionBottom = bottom,
        centerX = (left + right) / 2f
    )
}

/**
 * Renders translucent apple-green highlights strictly behind selected words/ayahs (without
 * changing Quran text color) plus interactive Start/End drag handles.
 */
@Composable
fun AyahSelectionHighlightLayer(
    wordBounds: List<WordVisualBounds>,
    selectedRange: SelectedAyahRange?,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val highlightRects = computeSelectionLineRects(wordBounds, selectedRange)

    Canvas(modifier = modifier.fillMaxSize()) {
        val corner = CornerRadius(14f, 14f)
        for (rect in highlightRects) {
            drawRoundRect(
                color = colors.selectionHighlight,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width.coerceAtLeast(0f), rect.height.coerceAtLeast(0f)),
                cornerRadius = corner
            )
        }
    }
}

/**
 * Overlay rendering draggable Start and End handles (>= 48.dp touch targets) at the true
 * RTL start (right edge of first selected word) and RTL end (left edge of last selected word).
 */
@Composable
fun AyahSelectionHandlesOverlay(
    wordBounds: List<WordVisualBounds>,
    selectedRange: SelectedAyahRange?,
    onDragStartHandleToPoint: (Offset) -> Unit,
    onDragEndHandleToPoint: (Offset) -> Unit,
    onHandleDragFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedRange == null) return
    val selectedWords = wordBounds.filter { selectedRange.containsAyah(it.word.ayahId) }
    if (selectedWords.isEmpty()) return

    val colors = LocalMishkahColors.current
    val firstWordRect = selectedWords.first().rect
    val lastWordRect = selectedWords.last().rect

    // In RTL, the start of an ayah is on the RIGHT edge of the first word; the end is on the LEFT edge of the last word.
    val startHandlePos = Offset(firstWordRect.right, firstWordRect.bottom)
    val endHandlePos = Offset(lastWordRect.left, lastWordRect.bottom)

    Box(modifier = modifier.fillMaxSize()) {
        SelectionHandleKnob(
            position = startHandlePos,
            accentColor = colors.accentGreen,
            surfaceColor = colors.pageBackground,
            testTag = "selection_start_handle",
            onDragTo = onDragStartHandleToPoint,
            onDragEnd = onHandleDragFinished
        )
        SelectionHandleKnob(
            position = endHandlePos,
            accentColor = colors.accentGreen,
            surfaceColor = colors.pageBackground,
            testTag = "selection_end_handle",
            onDragTo = onDragEndHandleToPoint,
            onDragEnd = onHandleDragFinished
        )
    }
}

@Composable
private fun SelectionHandleKnob(
    position: Offset,
    accentColor: androidx.compose.ui.graphics.Color,
    surfaceColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onDragTo: (Offset) -> Unit,
    onDragEnd: () -> Unit
) {
    // 48.dp touch target centered horizontally on handle x
    val touchSizeDp = 48.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (position.x - 24.dp.toPx()).roundToInt(),
                    y = (position.y - 14.dp.toPx()).roundToInt()
                )
            }
            .size(touchSizeDp)
            .testTag(testTag)
            .pointerInput(position) {
                var current = position
                detectDragGestures(
                    onDragStart = { current = position },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        current = Offset(current.x + dragAmount.x, current.y + dragAmount.y)
                        onDragTo(current)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd
                )
            }
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .background(accentColor, CircleShape)
                .border(2.dp, surfaceColor, CircleShape)
        )
    }
}
