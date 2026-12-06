package com.example.selection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalMishkahColors
import kotlin.math.roundToInt

/**
 * Two-row Glassmorphism Floating Toolbar with all 9 Quranic ayah actions
 * anchored intelligently above or below the selected ayah(s) without covering the ayah.
 */
@Composable
fun FloatingAyahToolbar(
    visible: Boolean,
    selectedRange: SelectedAyahRange?,
    anchor: SelectionVisualAnchor?,
    containerSize: IntSize,
    onListenClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onTafsirClick: () -> Unit,
    onWordMeaningsClick: () -> Unit = {},
    onSaveClick: () -> Unit,
    onReviewClick: () -> Unit = {},
    onCopyClick: () -> Unit,
    onShareClick: () -> Unit,
    onAddNoteClick: () -> Unit,
    onExpandNextClick: () -> Unit,
    onShrinkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedRange == null) return
    val colors = LocalMishkahColors.current
    var toolbarWidthPx by remember { mutableIntStateOf(0) }
    var toolbarHeightPx by remember { mutableIntStateOf(0) }

    val marginPx = 24
    val gapPx = 28

    val offset = remember(anchor, containerSize, toolbarWidthPx, toolbarHeightPx) {
        if (anchor == null || containerSize.width == 0 || containerSize.height == 0) {
            IntOffset(0, 48)
        } else {
            val w = toolbarWidthPx.coerceAtLeast(1)
            val h = toolbarHeightPx.coerceAtLeast(1)
            val desiredX = (anchor.centerX - w / 2f).roundToInt()
            val clampedX = desiredX.coerceIn(
                marginPx,
                (containerSize.width - w - marginPx).coerceAtLeast(marginPx)
            )
            val spaceAbove = anchor.unionTop - marginPx
            val spaceBelow = containerSize.height - anchor.unionBottom - marginPx
            val placeAbove = spaceAbove >= h + gapPx || spaceAbove >= spaceBelow
            val desiredY = if (placeAbove) {
                (anchor.unionTop - h - gapPx).roundToInt()
            } else {
                (anchor.unionBottom + gapPx).roundToInt()
            }
            val clampedY = desiredY.coerceIn(
                marginPx,
                (containerSize.height - h - marginPx).coerceAtLeast(marginPx)
            )
            IntOffset(clampedX, clampedY)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f),
        modifier = modifier
            .offset { offset }
            .onSizeChanged {
                toolbarWidthPx = it.width
                toolbarHeightPx = it.height
            }
    ) {
        val shape = RoundedCornerShape(22.dp)
        Surface(
            shape = shape,
            color = colors.glassSurface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(min = 260.dp, max = 388.dp)
                .shadow(elevation = 14.dp, shape = shape, clip = false)
                .border(width = 1.dp, color = colors.glassBorder, shape = shape)
                .testTag("floating_ayah_toolbar")
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = selectedRange.arabicReferenceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "+ آية",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accentGreen,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surahBannerBg)
                                .clickable(onClick = onExpandNextClick)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("toolbar_expand_ayah")
                        )
                        if (selectedRange.ayahCount > 1) {
                            Text(
                                text = "- آية",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedText,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.secondarySurface)
                                    .clickable(onClick = onShrinkClick)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("toolbar_shrink_ayah")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = colors.glassBorder.copy(alpha = 0.45f))
                Spacer(modifier = Modifier.height(4.dp))

                // Row 1: Listen, Repeat, Tafsir, Word Meanings
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    ToolbarActionButton(
                        icon = Icons.Outlined.PlayArrow,
                        label = stringResource(R.string.action_listen),
                        testTag = "toolbar_btn_listen",
                        onClick = onListenClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.Repeat,
                        label = stringResource(R.string.action_repeat),
                        testTag = "toolbar_btn_repeat",
                        onClick = onRepeatClick
                    )
                    ToolbarActionButton(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        label = stringResource(R.string.action_tafsir),
                        testTag = "toolbar_btn_tafsir",
                        onClick = onTafsirClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.Translate,
                        label = stringResource(R.string.action_word_meanings),
                        testTag = "toolbar_btn_word_meanings",
                        onClick = onWordMeaningsClick
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Row 2: Save, Review, Copy, Share, Note
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    ToolbarActionButton(
                        icon = Icons.Outlined.BookmarkAdd,
                        label = stringResource(R.string.action_save),
                        testTag = "toolbar_btn_save",
                        onClick = onSaveClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.School,
                        label = stringResource(R.string.action_review),
                        testTag = "toolbar_btn_review",
                        onClick = onReviewClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.ContentCopy,
                        label = stringResource(R.string.action_copy),
                        testTag = "toolbar_btn_copy",
                        onClick = onCopyClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.action_share),
                        testTag = "toolbar_btn_share",
                        onClick = onShareClick
                    )
                    ToolbarActionButton(
                        icon = Icons.Outlined.EditNote,
                        label = stringResource(R.string.action_add_note),
                        testTag = "toolbar_btn_add_note",
                        onClick = onAddNoteClick
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarActionButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalMishkahColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .widthIn(min = 56.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.accentGreen,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mushafText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
