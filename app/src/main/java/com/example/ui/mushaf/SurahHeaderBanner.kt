package com.example.ui.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.MushafWord
import com.example.domain.model.Surah
import com.example.ui.theme.LocalMishkahColors

/**
 * Renders the Surah header as a single calligraphic unit ("سورة + الاسم") on one line
 * using QUL's Surah name fonts v4 (surah-name-v4.ttf + ligatures.json), with an identical
 * frame and font size across all 114 surahs.
 */
@Composable
fun SurahHeaderBanner(
    surah: Surah,
    bannerHeightDp: Dp = 40.dp,
    fontSize: TextUnit? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalMishkahColors.current

    val surahFontFamily = remember(context) {
        QpcV2FontManager.getSurahNamesFontFamily(context)
    }
    val (surahIconGlyph, surahNameGlyph) = remember(context, surah.id) {
        QpcV2FontManager.resolveSurahHeaderGlyphs(context, surah.id)
    }

    val resolvedFontSize = fontSize ?: with(density) { (bannerHeightDp.toPx() * 0.70f).toSp() }
    val wordGapDp = with(density) { (resolvedFontSize.toPx() * 0.14f).toDp() }
    val outerShape = RoundedCornerShape(10.dp)
    val innerShape = RoundedCornerShape(8.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(bannerHeightDp)
            .clip(outerShape)
            .background(colors.surahBannerBg)
            .border(width = 1.2.dp, color = colors.surahBannerBorder, shape = outerShape)
            .padding(3.dp)
            .border(width = 0.6.dp, color = colors.surahBannerBorder.copy(alpha = 0.55f), shape = innerShape)
            .semantics { contentDescription = "سورة ${surah.nameArabic}" }
            .testTag("surah_header_${surah.id}")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(wordGapDp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = surahIconGlyph,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    style = TextStyle(
                        fontFamily = surahFontFamily,
                        fontSize = resolvedFontSize,
                        color = colors.mushafText,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    modifier = Modifier.alignByBaseline()
                )
                Text(
                    text = surahNameGlyph,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                    style = TextStyle(
                        fontFamily = surahFontFamily,
                        fontSize = resolvedFontSize,
                        color = colors.mushafText,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
    }
}

/**
 * Renders the calligraphic Basmalah using Ayah 1:1 words (1..4, without the ayah end marker)
 * in QPC V2 font p1.ttf on a centered single line.
 */
@Composable
fun BasmalahLineView(
    words: List<MushafWord>,
    fontSize: TextUnit? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    lineNumber: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalMishkahColors.current

    val p1FontFamily = remember(context) {
        QpcV2FontManager.getPageFontFamily(context, 1)
    }
    val resolvedFontSize = fontSize ?: 20.sp
    val wordGapDp = with(density) { (resolvedFontSize.toPx() * 0.14f).toDp() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "بسم الله الرحمن الرحيم" }
            .testTag("basmalah_line_$lineNumber")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(wordGapDp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (word in words) {
                    Text(
                        text = word.textQpcV2,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        style = TextStyle(
                            fontFamily = p1FontFamily,
                            fontSize = resolvedFontSize,
                            lineHeight = lineHeight,
                            color = colors.mushafText,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }
        }
    }
}
