package com.example.ui.mushaf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.Surah
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.SurahNamesCalligraphyFamily

/**
 * Refined, translucent light apple-green glassmorphic Surah header displaying the unified
 * calligraphic title (e.g., "سورة الفاتحة") via the authentic sura_names font without
 * duplicating the Surah name or using the old heavy green decorative strip.
 */
@Composable
fun SurahHeaderBanner(
    surah: Surah,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val paddedId = surah.id.toString().padStart(3, '0')
    val shape = RoundedCornerShape(14.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(shape)
            .background(colors.surahBannerBg)
            .border(width = 1.dp, color = colors.surahBannerBorder, shape = shape)
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .semantics { contentDescription = "سورة ${surah.nameArabic}" }
    ) {
        // In RTL LayoutDirection: "surah" appears on the right, paddedId ("001") appears on the left,
        // both rendered at identical size & calligraphic typeface ("سورة الفاتحة").
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "surah",
                fontFamily = SurahNamesCalligraphyFamily,
                fontSize = 24.sp,
                color = colors.mushafText
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = paddedId,
                fontFamily = SurahNamesCalligraphyFamily,
                fontSize = 24.sp,
                color = colors.mushafText
            )
        }
    }
}

/**
 * Authentic calligraphic Basmalah vector drawable tinted dynamically to match Light/Dark Mushaf theme.
 */
@Composable
fun BasmalahLineView(
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_bismillah),
            contentDescription = "بسم الله الرحمن الرحيم",
            colorFilter = ColorFilter.tint(colors.mushafText),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(26.dp)
                .fillMaxWidth(0.62f)
        )
    }
}
