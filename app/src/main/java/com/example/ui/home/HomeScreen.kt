package com.example.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.data.preferences.UserPreferences
import com.example.domain.model.Surah
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import java.util.Locale

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenMushaf: (page: Int) -> Unit,
    onOpenRecitation: (surahId: Int?) -> Unit,
    onOpenMemorization: () -> Unit,
    onOpenKhatmah: () -> Unit,
    onOpenIndex: () -> Unit,
    onOpenSearch: () -> Unit,
    onListenLastSurah: (surahId: Int, ayahNumber: Int, reciterId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val prefs by container.userPreferencesRepository.preferencesFlow
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val activeKhatmah by container.khatmahRepository.observeActiveKhatmah()
        .collectAsStateWithLifecycle(initialValue = null)
    val memorizationItems by container.memorizationRepository.observeAllItems()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val audioState by container.audioManager.playbackState.collectAsStateWithLifecycle()

    val lastSurah by produceState<Surah?>(initialValue = null, key1 = prefs.lastSurahId) {
        value = container.quranRepository.getSurahById(prefs.lastSurahId)
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .testTag("home_screen")
    ) {
        // 1. Calm Brand Header: Logo, App Name, Search & Index actions
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mishkah_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .border(1.dp, colors.surahBannerBorder, CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.mushafText
                        )
                        Text(
                            text = "المصحف المدني والتسميع المحلي",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_btn")
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = "البحث في القرآن", tint = colors.accentGreen)
                    }
                    IconButton(
                        onClick = onOpenIndex,
                        modifier = Modifier.testTag("home_index_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = "فهرس المصحف", tint = colors.accentGreen)
                    }
                }
            }
        }

        // 2. Continue Last Reading & Last Position Card
        item {
            val surahLabel = lastSurah?.nameArabic ?: "الفاتحة"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surahBannerBg)
                    .border(1.dp, colors.surahBannerBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
                    .testTag("home_continue_reading_card")
            ) {
                Text(
                    text = "متابعة آخر قراءة",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentGreen
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "سورة $surahLabel",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.mushafText
                        )
                        Text(
                            text = "آخر موضع: صفحة ${prefs.lastPage.toArabicIndicDigits()} • آية ${prefs.lastAyahNumber.toArabicIndicDigits()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                    Button(
                        onClick = { onOpenMushaf(prefs.lastPage) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                        modifier = Modifier.testTag("home_continue_reading_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فتح المصحف")
                    }
                }
            }
        }

        // 3. Last Surah Card (Metadata & Quick Actions)
        item {
            val s = lastSurah
            if (s != null) {
                val place = if (s.revelationPlace == "makkah") "مكية" else "مدنية"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.secondarySurface)
                        .clickable { onOpenMushaf(s.startPage) }
                        .padding(14.dp)
                        .testTag("home_last_surah_card")
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "بطاقة آخر سورة",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText
                        )
                        Text(
                            text = "سورة ${s.nameArabic}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.mushafText
                        )
                        Text(
                            text = "$place • ${s.versesCount.toArabicIndicDigits()} آية • تبدأ ص ${s.startPage.toArabicIndicDigits()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenRecitation(s.id) },
                        modifier = Modifier.testTag("home_last_surah_recite_btn")
                    ) {
                        Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تسميعها")
                    }
                }
            }
        }

        // 4. Primary Action Grid: Open Mushaf, Recitation, Memorization & Review, Listen
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HomeQuickActionCard(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        title = "فتح المصحف",
                        subtitle = "صفحة ${prefs.lastPage.toArabicIndicDigits()} من ٦٠٤",
                        onClick = { onOpenMushaf(prefs.lastPage) },
                        testTag = "home_btn_open_mushaf",
                        modifier = Modifier.weight(1f)
                    )
                    HomeQuickActionCard(
                        icon = Icons.Outlined.Mic,
                        title = "التسميع",
                        subtitle = "تسميع محلي دون إنترنت",
                        onClick = { onOpenRecitation(null) },
                        testTag = "home_btn_recitation",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HomeQuickActionCard(
                        icon = Icons.Outlined.School,
                        title = "الحفظ والمراجعة",
                        subtitle = "${memorizationItems.size.toArabicIndicDigits()} مقاطع محفوظة",
                        onClick = onOpenMemorization,
                        testTag = "home_btn_memorization",
                        modifier = Modifier.weight(1f)
                    )
                    HomeQuickActionCard(
                        icon = Icons.Outlined.Headphones,
                        title = if (audioState.isPlaying) "إيقاف مؤقت" else "الاستماع",
                        subtitle = if (audioState.isActive && audioState.currentSurahName.isNotEmpty()) {
                            "سورة ${audioState.currentSurahName}"
                        } else {
                            "استكمال سورة ${lastSurah?.nameArabic ?: "الفاتحة"}"
                        },
                        onClick = {
                            if (audioState.isActive) {
                                container.audioManager.togglePlayPause()
                            } else {
                                onListenLastSurah(
                                    prefs.lastAudioSurahId,
                                    prefs.lastAudioAyahNumber,
                                    prefs.selectedReciterId
                                )
                            }
                        },
                        testTag = "home_btn_listen",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. Khatmah Completion Percentage Card
        item {
            val khatmah = activeKhatmah
            val pagesDone = khatmah?.completedPagesCount ?: 0
            val pct = (pagesDone / 604f).coerceIn(0f, 1f)
            val pctString = String.format(Locale("ar"), "%.1f%%", pct * 100f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.secondarySurface)
                    .clickable(onClick = onOpenKhatmah)
                    .padding(16.dp)
                    .testTag("home_khatmah_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = colors.accentGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = khatmah?.title ?: "نسبة إنجاز الختمة",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.mushafText
                        )
                    }
                    Text(
                        text = pctString,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.accentGreen
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    color = colors.accentGreen,
                    trackColor = colors.divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (khatmah != null) {
                            "أتممت ${pagesDone.toArabicIndicDigits()} من ٦٠٤ صفحة يدويًا"
                        } else {
                            "لم تبدأ ختمة نشطة بعد — اضغط لبدء ختمة"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                    if (khatmah != null) {
                        Text(
                            text = "متابعة ص ${khatmah.currentPage.toArabicIndicDigits()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentGreen,
                            modifier = Modifier.clickable { onOpenMushaf(khatmah.currentPage) }
                        )
                    }
                }
            }
        }

        // 6. Quick Index & Search Pill Row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onOpenIndex,
                    modifier = Modifier.weight(1f).testTag("home_shortcut_index")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("السور والأجزاء والأحزاب")
                }
                OutlinedButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.weight(1f).testTag("home_shortcut_search")
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("البحث المحلي")
                }
            }
        }
    }
}

@Composable
private fun HomeQuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
            .border(1.dp, colors.divider.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surahBannerBg)
        ) {
            Icon(icon, contentDescription = title, tint = colors.accentGreen, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.mushafText
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mutedText,
            maxLines = 1
        )
    }
}
