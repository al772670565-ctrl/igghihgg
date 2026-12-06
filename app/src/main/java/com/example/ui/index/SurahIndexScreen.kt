package com.example.ui.index

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.data.local.user.SurahAudioDownloadEntity
import com.example.data.preferences.UserPreferences
import com.example.data.work.SurahAudioDownloadWorker
import com.example.domain.model.Surah
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import kotlinx.coroutines.launch

@Composable
fun SurahIndexScreen(
    container: AppContainer,
    onNavigateToPage: (Int) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val colors = LocalMishkahColors.current
    val surahs by container.quranRepository.observeAllSurahs().collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by container.userPreferencesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val surahDownloads by container.userDatabase.downloadMetadataDao().observeSurahDownloads()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    val downloadsBySurah = remember(surahDownloads, prefs.selectedReciterId) {
        surahDownloads.filter { it.reciterId == prefs.selectedReciterId }.associateBy { it.surahId }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Surahs, 1 = Juz, 2 = Hizb
    var searchQuery by remember { mutableStateOf("") }

    val filteredSurahs = remember(surahs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) surahs
        else surahs.filter {
            it.nameArabic.contains(q) ||
                it.id.toString() == q ||
                it.startPage.toString() == q
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("surah_index_screen")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("index_back_btn")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = colors.mushafText)
                }
            }
            Text(
                text = "فهرس المصحف الشريف",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.mushafText
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                label = { Text("السور (${114.toArabicIndicDigits()})") },
                modifier = Modifier.testTag("index_tab_surahs")
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                label = { Text("الأجزاء (${30.toArabicIndicDigits()})") },
                modifier = Modifier.testTag("index_tab_juz")
            )
            FilterChip(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                label = { Text("الأحزاب (${60.toArabicIndicDigits()})") },
                modifier = Modifier.testTag("index_tab_hizb")
            )
        }

        when (selectedTab) {
            0 -> {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "بحث") },
                    placeholder = { Text("ابحث باسم السورة أو رقمها أو رقم الصفحة…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("index_search_input")
                )
                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredSurahs, key = { it.id }) { surah ->
                        SurahIndexRow(
                            surah = surah,
                            downloadState = downloadsBySurah[surah.id],
                            onClick = { onNavigateToPage(surah.startPage) },
                            onDownloadClick = {
                                SurahAudioDownloadWorker.enqueueSurahDownload(
                                    context = context,
                                    reciterId = prefs.selectedReciterId,
                                    surahId = surah.id,
                                    wifiOnly = prefs.modelDownloadWifiOnly
                                )
                            }
                        )
                    }
                }
            }
            1 -> {
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items((1..30).toList(), key = { it }) { juz ->
                        IndexSectionRow(
                            label = "الجزء ${juz.toArabicIndicDigits()}",
                            testTag = "juz_row_$juz",
                            onClick = {
                                scope.launch {
                                    val page = container.quranRepository.getFirstPageOfJuz(juz)
                                    onNavigateToPage(page)
                                }
                            }
                        )
                    }
                }
            }
            else -> {
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items((1..60).toList(), key = { it }) { hizb ->
                        IndexSectionRow(
                            label = "الحزب ${hizb.toArabicIndicDigits()}",
                            testTag = "hizb_row_$hizb",
                            onClick = {
                                scope.launch {
                                    val page = container.quranRepository.getFirstPageOfHizb(hizb)
                                    onNavigateToPage(page)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexSectionRow(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalMishkahColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.secondarySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = colors.mushafText
        )
        Text(
            text = "انتقال",
            style = MaterialTheme.typography.labelLarge,
            color = colors.accentGreen
        )
    }
}

@Composable
private fun SurahIndexRow(
    surah: Surah,
    downloadState: SurahAudioDownloadEntity?,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val typeLabel = if (surah.revelationPlace == "makkah") "مكية" else "مدنية"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.secondarySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("surah_row_${surah.id}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surahBannerBg)
                .border(1.dp, colors.surahBannerBorder, CircleShape)
        ) {
            Text(
                text = surah.id.toArabicIndicDigits(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentGreen,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "سورة ${surah.nameArabic}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.mushafText
            )
            Text(
                text = "$typeLabel • ${surah.versesCount.toArabicIndicDigits()} آية • ص ${surah.startPage.toArabicIndicDigits()}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText
            )
        }
        IconButton(
            onClick = onDownloadClick,
            modifier = Modifier.testTag("surah_download_audio_${surah.id}")
        ) {
            val icon = when (downloadState?.status) {
                "READY" -> Icons.Outlined.DownloadDone
                "DOWNLOADING" -> Icons.Outlined.CheckCircle
                else -> Icons.Outlined.CloudDownload
            }
            val desc = when (downloadState?.status) {
                "READY" -> "محملة محليًا"
                "DOWNLOADING" -> "جاري التحميل ${downloadState.downloadedAyahs}/${downloadState.totalAyahs}"
                else -> "تنزيل التلاوة محليًا"
            }
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = if (downloadState?.status == "READY") colors.accentGreen else colors.mutedText
            )
        }
    }
}
